package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppPreferences
import com.example.data.local.CameraEntity
import com.example.data.local.MediaItemEntity
import com.example.data.local.SettingsDataStore
import com.example.data.model.CameraProtocol
import com.example.data.model.DiscoveredDevice
import com.example.data.model.LogDirection
import com.example.data.model.ProtocolLogEntry
import com.example.data.repository.CameraRepository
import com.example.network.A9ProtocolEngine
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

data class DiscoveryUiState(
    val isScanning: Boolean = false,
    val localIp: String = "",
    val bridgeHost: String = "192.168.1.100",
    val bridgePort: String = "8557",
    val discoveredDevices: List<DiscoveredDevice> = emptyList(),
    val scanStatus: String = "",
    val logs: List<ProtocolLogEntry> = emptyList(),
)

class MainViewModel(
    private val repository: CameraRepository,
    private val settingsStore: SettingsDataStore,
    private val engine: A9ProtocolEngine,
) : ViewModel() {

    val cameras: StateFlow<List<CameraEntity>> = repository.cameras.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    val mediaItems: StateFlow<List<MediaItemEntity>> = repository.mediaItems.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    val preferences: StateFlow<AppPreferences> = settingsStore.preferences.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AppPreferences(),
    )

    private val logSeq = AtomicLong(0L)
    private val _discoveryState = MutableStateFlow(
        DiscoveryUiState(localIp = engine.getLocalIpv4Address().orEmpty()),
    )
    val discoveryState: StateFlow<DiscoveryUiState> = _discoveryState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    private var scanJob: Job? = null

    init {
        refreshLocalIp()
    }

    fun refreshLocalIp() {
        val ip = engine.getLocalIpv4Address().orEmpty()
        val subnet = ip.substringBeforeLast('.', missingDelimiterValue = "")
        _discoveryState.update { cur ->
            val updatedHost = if (cur.bridgeHost == "192.168.1.100" && subnet.isNotBlank()) {
                "$subnet.100"
            } else {
                cur.bridgeHost
            }
            cur.copy(localIp = ip, bridgeHost = updatedHost)
        }
    }

    fun updateBridgeTarget(host: String, port: String) {
        _discoveryState.update { it.copy(bridgeHost = host, bridgePort = port) }
    }

    private fun appendScanLog(dir: LogDirection, summary: String, payload: String) {
        val entry = ProtocolLogEntry(
            id = logSeq.incrementAndGet(),
            timestampMs = System.currentTimeMillis(),
            direction = dir,
            summary = summary,
            payload = payload,
        )
        _discoveryState.update { it.copy(logs = (listOf(entry) + it.logs).take(60)) }
    }

    fun startFullScan() {
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            refreshLocalIp()
            val existingHosts = repository.getAllCamerasOnce().map { it.host }.toSet()
            val existingIds = repository.getAllCamerasOnce().map { it.cameraId }.filter { it.isNotBlank() }.toSet()

            _discoveryState.update {
                it.copy(
                    isScanning = true,
                    discoveredDevices = emptyList(),
                    scanStatus = "Поиск AP-шлюзов и PPPP камер...",
                )
            }

            val foundAll = mutableListOf<DiscoveredDevice>()

            // 1. Check direct AP gateways (192.168.4.1 / 192.168.169.1)
            val apDevices = engine.probeApGateways(existingHosts)
            foundAll.addAll(apDevices)
            if (apDevices.isNotEmpty()) {
                appendScanLog(LogDirection.RX, "AP-шлюз обнаружен", apDevices.joinToString { it.host })
                _discoveryState.update { it.copy(discoveredDevices = foundAll.toList()) }
            }

            // 2. Check HA Add-on V720/Naxclow bridge if host provided
            val state = _discoveryState.value
            val portInt = state.bridgePort.toIntOrNull() ?: 8557
            if (state.bridgeHost.isNotBlank()) {
                _discoveryState.update { it.copy(scanStatus = "Опрос V720/HA моста ${state.bridgeHost}:$portInt...") }
                val bridgeRes = engine.fetchBridgeDeviceList(state.bridgeHost, portInt) { d, s, p ->
                    appendScanLog(d, s, p)
                }
                bridgeRes.getOrNull()?.forEach { info ->
                    val detail = buildString {
                        append(if (info.online) "Онлайн" else "Оффлайн")
                        info.battery?.let { append(" • АКБ $it%") }
                        info.rssi?.let { append(" • $it дБм") }
                    }
                    foundAll.add(
                        DiscoveredDevice(
                            key = "v720:${state.bridgeHost}:$portInt:${info.cameraId}",
                            name = info.name,
                            host = state.bridgeHost,
                            port = portInt,
                            protocol = CameraProtocol.NAXCLOW_BRIDGE,
                            cameraId = info.cameraId,
                            detail = detail,
                            alreadyAdded = existingIds.contains(info.cameraId),
                        ),
                    )
                }
                _discoveryState.update { it.copy(discoveredDevices = foundAll.toList()) }
            }

            // 3. PPPP UDP broadcast discovery on port 32108
            _discoveryState.update { it.copy(scanStatus = "Broadcast PPPP MSG_LAN_SEARCH (:32108)...") }
            val ppppDevices = engine.discoverPpppDevices(
                timeoutMs = 2800,
                existingHosts = existingHosts,
            ) { d, s, p -> appendScanLog(d, s, p) }
            foundAll.addAll(ppppDevices)

            val summary = if (foundAll.isEmpty()) {
                "Камеры не найдены. Проверьте Wi-Fi или добавьте камеру вручную."
            } else {
                "Поиск завершён: найдено ${foundAll.size}"
            }
            _discoveryState.update {
                it.copy(
                    isScanning = false,
                    discoveredDevices = foundAll.distinctBy { d -> d.key },
                    scanStatus = summary,
                )
            }
        }
    }

    fun scanBridgeOnly() {
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            val host = _discoveryState.value.bridgeHost.trim()
            val port = _discoveryState.value.bridgePort.toIntOrNull() ?: 8557
            if (host.isBlank()) {
                _messages.tryEmit("Введите IP-адрес сервера Home Assistant")
                return@launch
            }
            _discoveryState.update { it.copy(isScanning = true, scanStatus = "Опрос http://$host:$port/dev/list...") }
            val existingIds = repository.getAllCamerasOnce().map { it.cameraId }.filter { it.isNotBlank() }.toSet()
            val res = engine.fetchBridgeDeviceList(host, port) { d, s, p -> appendScanLog(d, s, p) }
            res.onSuccess { list ->
                val devices = list.map { info ->
                    val detail = buildString {
                        append(if (info.online) "Онлайн" else "Оффлайн")
                        info.battery?.let { append(" • АКБ $it%") }
                        info.rssi?.let { append(" • $it дБм") }
                    }
                    DiscoveredDevice(
                        key = "v720:$host:$port:${info.cameraId}",
                        name = info.name,
                        host = host,
                        port = port,
                        protocol = CameraProtocol.NAXCLOW_BRIDGE,
                        cameraId = info.cameraId,
                        detail = detail,
                        alreadyAdded = existingIds.contains(info.cameraId),
                    )
                }
                _discoveryState.update {
                    it.copy(
                        isScanning = false,
                        discoveredDevices = (devices + it.discoveredDevices).distinctBy { d -> d.key },
                        scanStatus = if (devices.isEmpty()) "Мост ответил, но список камер пуст" else "Найдено камер на мосте: ${devices.size}",
                    )
                }
            }.onFailure { e ->
                _discoveryState.update {
                    it.copy(
                        isScanning = false,
                        scanStatus = "Нет ответа от $host:$port (${e.message ?: "timeout"})",
                    )
                }
            }
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        _discoveryState.update { it.copy(isScanning = false, scanStatus = "Поиск остановлен") }
    }

    fun clearDiscoveryLogs() {
        _discoveryState.update { it.copy(logs = emptyList()) }
    }

    fun importDiscoveredDevice(device: DiscoveredDevice) {
        viewModelScope.launch {
            val entity = CameraEntity(
                name = device.name,
                host = device.host,
                port = device.port,
                auxPort = if (device.protocol == CameraProtocol.AP_UDP_DIRECT) 8070 else device.port,
                protocol = device.protocol.name,
                cameraId = device.cameraId,
                uid = device.uid,
            )
            repository.saveCamera(entity)
            _discoveryState.update { cur ->
                cur.copy(
                    discoveredDevices = cur.discoveredDevices.map {
                        if (it.key == device.key) it.copy(alreadyAdded = true) else it
                    },
                )
            }
            _messages.tryEmit("Камера «${device.name}» добавлена")
        }
    }

    fun saveCamera(camera: CameraEntity, onDone: (Long) -> Unit = {}) {
        viewModelScope.launch {
            val id = if (camera.id == 0L) {
                repository.saveCamera(camera)
            } else {
                repository.updateCamera(camera)
                camera.id
            }
            _messages.tryEmit(if (camera.id == 0L) "Камера «${camera.name}» добавлена" else "Настройки камеры сохранены")
            onDone(id)
        }
    }

    fun deleteCamera(id: Long) {
        viewModelScope.launch {
            repository.deleteCamera(id)
            _messages.tryEmit("Камера удалена")
        }
    }

    fun deleteMedia(item: MediaItemEntity) {
        viewModelScope.launch {
            repository.deleteMedia(item)
            _messages.tryEmit("Снимок удалён")
        }
    }

    fun clearAllMedia() {
        viewModelScope.launch {
            repository.clearAllMedia(mediaItems.value)
            _messages.tryEmit("Галерея очищена")
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { settingsStore.setThemeMode(mode) }
    }

    fun setShowOsd(show: Boolean) {
        viewModelScope.launch { settingsStore.setShowOsd(show) }
    }

    fun setShowTimestamp(show: Boolean) {
        viewModelScope.launch { settingsStore.setShowTimestamp(show) }
    }

    fun setKeepScreenOn(keep: Boolean) {
        viewModelScope.launch { settingsStore.setKeepScreenOn(keep) }
    }

    fun setAutoReconnectSec(sec: Int) {
        viewModelScope.launch { settingsStore.setAutoReconnectSec(sec) }
    }

    fun setMotionSensitivity(value: Float) {
        viewModelScope.launch { settingsStore.setMotionSensitivity(value) }
    }

    fun setMotionAutoSnapshot(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setMotionAutoSnapshot(enabled) }
    }

    fun setSaveToGallery(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setSaveToGallery(enabled) }
    }

    fun setBurstIntervalMs(ms: Int) {
        viewModelScope.launch { settingsStore.setBurstIntervalMs(ms) }
    }

    fun setSnapshotPollingMs(ms: Int) {
        viewModelScope.launch { settingsStore.setSnapshotPollingMs(ms) }
    }

    fun setDefaultBridgePort(port: Int) {
        viewModelScope.launch { settingsStore.setDefaultBridgePort(port) }
    }

    fun getShareUri(filePath: String) = repository.getShareUri(filePath)

    class Factory(
        private val repository: CameraRepository,
        private val settingsStore: SettingsDataStore,
        private val engine: A9ProtocolEngine,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            MainViewModel(repository, settingsStore, engine) as T
    }
}
