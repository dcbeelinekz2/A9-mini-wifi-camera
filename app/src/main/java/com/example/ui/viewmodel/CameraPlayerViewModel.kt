package com.example.ui.viewmodel

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppPreferences
import com.example.data.local.CameraEntity
import com.example.data.local.SettingsDataStore
import com.example.data.model.AspectMode
import com.example.data.model.FlipMode
import com.example.data.model.LogDirection
import com.example.data.model.MotionState
import com.example.data.model.PortProbeResult
import com.example.data.model.ProtocolLogEntry
import com.example.data.model.StreamState
import com.example.data.model.StreamTelemetry
import com.example.data.repository.CameraRepository
import com.example.network.A9ProtocolEngine
import com.example.network.MotionDetector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

data class PlayerUiState(
    val camera: CameraEntity? = null,
    val streamState: StreamState = StreamState.Idle,
    val frame: Bitmap? = null,
    val telemetry: StreamTelemetry = StreamTelemetry(),
    val motionState: MotionState = MotionState(),
    val aspectMode: AspectMode = AspectMode.FIT,
    val isRecordingBurst: Boolean = false,
    val burstFramesSaved: Int = 0,
    val burstElapsedSec: Int = 0,
    val isSendingCommand: Boolean = false,
    val isProbingPorts: Boolean = false,
    val portProbeResults: List<PortProbeResult> = emptyList(),
    val logs: List<ProtocolLogEntry> = emptyList(),
    val brightnessBoost: Float = 1f, // 0.6 .. 1.6 local preview adjustment
    val contrastBoost: Float = 1f,   // 0.7 .. 1.5
    val localFlipOverride: FlipMode? = null,
    val isFullscreen: Boolean = false,
)

class CameraPlayerViewModel(
    private val cameraId: Long,
    private val repository: CameraRepository,
    private val settingsStore: SettingsDataStore,
    private val engine: A9ProtocolEngine,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    val preferences: StateFlow<AppPreferences> = settingsStore.preferences.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AppPreferences(),
    )

    private val _toast = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toast = _toast.asSharedFlow()

    private val motionDetector = MotionDetector()
    private val logSeq = AtomicLong(0L)

    private var streamJob: Job? = null
    private var burstJob: Job? = null
    private var lastMotionSnapshotMs = 0L
    private var lastThumbSavedMs = 0L
    private var fpsWindowStartMs = 0L
    private var fpsWindowFrames = 0
    private var fpsWindowBytes = 0L

    init {
        viewModelScope.launch {
            repository.observeCamera(cameraId).collect { entity ->
                val wasNull = _uiState.value.camera == null
                _uiState.update { it.copy(camera = entity) }
                if (wasNull && entity != null) {
                    startStream()
                    refreshBridgeMetaIfApplicable(entity)
                }
            }
        }
    }

    private fun appendLog(dir: LogDirection, summary: String, payload: String = "") {
        val entry = ProtocolLogEntry(
            id = logSeq.incrementAndGet(),
            timestampMs = System.currentTimeMillis(),
            direction = dir,
            summary = summary,
            payload = payload,
        )
        _uiState.update { it.copy(logs = (listOf(entry) + it.logs).take(120)) }
    }

    private suspend fun refreshBridgeMetaIfApplicable(camera: CameraEntity) {
        if (camera.protocolEnum().name != "NAXCLOW_BRIDGE" || camera.cameraId.isBlank()) return
        val res = engine.fetchBridgeDeviceList(camera.host, camera.port) { d, s, p -> appendLog(d, s, p) }
        val info = res.getOrNull()?.find { it.cameraId == camera.cameraId } ?: return
        _uiState.update {
            it.copy(
                telemetry = it.telemetry.copy(
                    batteryPercent = info.battery,
                    rssiDbm = info.rssi,
                ),
            )
        }
    }

    fun startStream() {
        val camera = _uiState.value.camera ?: return
        streamJob?.cancel()
        motionDetector.reset()
        fpsWindowStartMs = System.currentTimeMillis()
        fpsWindowFrames = 0
        fpsWindowBytes = 0L

        streamJob = viewModelScope.launch {
            while (isActive) {
                val prefs = settingsStore.preferences.first()
                _uiState.update { it.copy(streamState = StreamState.Connecting("Подключение к ${camera.host}:${camera.port}...")) }
                try {
                    engine.streamFrames(
                        camera = _uiState.value.camera ?: camera,
                        snapshotPollingMs = prefs.snapshotPollingMs,
                        onLog = { d, s, p -> appendLog(d, s, p) },
                        onFrame = { packet -> handleIncomingFrame(packet.bitmap, packet.bytesSize, packet.latencyMs, packet.width, packet.height) },
                    )
                } catch (_: CancellationException) {
                    return@launch
                } catch (e: Exception) {
                    val msg = e.message ?: "Не удалось подключиться к камере"
                    appendLog(LogDirection.ERROR, "Поток остановлен", msg)
                    val retrySec = prefs.autoReconnectSec
                    if (retrySec <= 0) {
                        _uiState.update { it.copy(streamState = StreamState.Error(msg, null)) }
                        return@launch
                    }
                    for (remaining in retrySec downTo 1) {
                        _uiState.update { it.copy(streamState = StreamState.Error(msg, remaining)) }
                        delay(1000L)
                    }
                }
            }
        }
    }

    fun pauseStream() {
        streamJob?.cancel()
        _uiState.update { it.copy(streamState = StreamState.Paused) }
        appendLog(LogDirection.INFO, "Поток поставлен на паузу")
    }

    fun togglePlayPause() {
        when (_uiState.value.streamState) {
            is StreamState.Live, is StreamState.Connecting -> pauseStream()
            else -> startStream()
        }
    }

    private fun handleIncomingFrame(
        rawBitmap: Bitmap,
        bytesSize: Int,
        latencyMs: Long,
        width: Int,
        height: Int,
    ) {
        val now = System.currentTimeMillis()
        fpsWindowFrames++
        fpsWindowBytes += bytesSize
        val elapsed = now - fpsWindowStartMs
        var curFps = _uiState.value.telemetry.fps
        var curKbps = _uiState.value.telemetry.kbps
        if (elapsed >= 1000L) {
            curFps = (fpsWindowFrames * 1000f) / elapsed.toFloat()
            curKbps = (fpsWindowBytes * 8f) / elapsed.toFloat()
            fpsWindowFrames = 0
            fpsWindowBytes = 0L
            fpsWindowStartMs = now
        }

        val currentMotion = _uiState.value.motionState
        val prefs = preferences.value
        var updatedMotion = currentMotion
        if (currentMotion.enabled) {
            val (detected, score) = motionDetector.analyze(rawBitmap, prefs.motionSensitivity)
            val newCount = if (detected && !currentMotion.detected) currentMotion.triggerCount + 1 else currentMotion.triggerCount
            val lastTrig = if (detected) now else currentMotion.lastTriggeredMs
            updatedMotion = currentMotion.copy(
                detected = detected,
                scorePercent = score,
                lastTriggeredMs = lastTrig,
                triggerCount = newCount,
            )
            if (detected && prefs.motionAutoSnapshot && now - lastMotionSnapshotMs > 8000L) {
                lastMotionSnapshotMs = now
                val cam = _uiState.value.camera
                if (cam != null) {
                    val copyBmp = rawBitmap.copy(Bitmap.Config.ARGB_8888, false)
                    viewModelScope.launch {
                        repository.saveSnapshot(cam, applyLocalTransform(copyBmp), kind = "MOTION", exportToGallery = prefs.saveToGallery)
                        appendLog(LogDirection.INFO, "Авто-снимок по движению", "${score.toInt()}% изменённой области")
                        _toast.tryEmit("Зафиксировано движение — снимок сохранён")
                    }
                }
            }
        }

        val camId = _uiState.value.camera?.id
        if (camId != null && now - lastThumbSavedMs > 25_000L) {
            lastThumbSavedMs = now
            val copy = rawBitmap.copy(Bitmap.Config.ARGB_8888, false)
            viewModelScope.launch { repository.saveThumbnailOnly(camId, copy) }
        }

        _uiState.update { state ->
            state.copy(
                streamState = StreamState.Live,
                frame = rawBitmap,
                motionState = updatedMotion,
                telemetry = state.telemetry.copy(
                    fps = curFps,
                    kbps = curKbps,
                    frameWidth = width,
                    frameHeight = height,
                    latencyMs = latencyMs,
                    totalFrames = state.telemetry.totalFrames + 1,
                    lastFrameTimeMs = now,
                ),
            )
        }
    }

    private fun applyLocalTransform(source: Bitmap): Bitmap {
        val flip = _uiState.value.localFlipOverride ?: return source
        if (flip == FlipMode.NORMAL) return source
        val matrix = Matrix().apply {
            postScale(
                if (flip.flipH) -1f else 1f,
                if (flip.flipV) -1f else 1f,
            )
        }
        return runCatching {
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        }.getOrDefault(source)
    }

    fun takeSnapshot() {
        val camera = _uiState.value.camera ?: return
        val bmp = _uiState.value.frame
        viewModelScope.launch {
            val prefs = settingsStore.preferences.first()
            val targetBmp = if (bmp != null) {
                bmp
            } else {
                val fetched = engine.fetchSingleSnapshot(camera) { d, s, p -> appendLog(d, s, p) }
                fetched.getOrNull()?.bitmap ?: run {
                    _toast.tryEmit(fetched.exceptionOrNull()?.message ?: "Нет активного кадра для снимка")
                    return@launch
                }
            }
            val finalBmp = applyLocalTransform(targetBmp)
            repository.saveSnapshot(camera, finalBmp, kind = "SNAPSHOT", exportToGallery = prefs.saveToGallery)
            if (bmp == null) {
                _uiState.update { it.copy(frame = targetBmp) }
            }
            appendLog(LogDirection.INFO, "Снимок сохранён", "${finalBmp.width}×${finalBmp.height}")
            _toast.tryEmit(if (prefs.saveToGallery) "Снимок сохранён в галерею" else "Снимок сохранён в приложении")
        }
    }

    fun toggleBurstRecording() {
        if (_uiState.value.isRecordingBurst) {
            burstJob?.cancel()
            val saved = _uiState.value.burstFramesSaved
            _uiState.update { it.copy(isRecordingBurst = false) }
            _toast.tryEmit("Запись серии остановлена (сохранено кадров: $saved)")
            return
        }
        if (_uiState.value.frame == null) {
            _toast.tryEmit("Запустите поток перед записью серии")
            return
        }
        burstJob = viewModelScope.launch {
            val prefs = settingsStore.preferences.first()
            val intervalMs = prefs.burstIntervalMs.toLong()
            val startedAt = System.currentTimeMillis()
            var count = 0
            _uiState.update { it.copy(isRecordingBurst = true, burstFramesSaved = 0, burstElapsedSec = 0) }
            appendLog(LogDirection.INFO, "Старт серийной записи", "Интервал ${intervalMs} мс")
            while (isActive) {
                val cam = _uiState.value.camera
                val bmp = _uiState.value.frame
                if (cam != null && bmp != null) {
                    repository.saveSnapshot(cam, applyLocalTransform(bmp), kind = "BURST", exportToGallery = false)
                    count++
                }
                val elapsedSec = ((System.currentTimeMillis() - startedAt) / 1000L).toInt()
                _uiState.update { it.copy(burstFramesSaved = count, burstElapsedSec = elapsedSec) }
                delay(intervalMs)
            }
        }
    }

    fun toggleIrLed() {
        val camera = _uiState.value.camera ?: return
        val next = !camera.irEnabled
        viewModelScope.launch {
            _uiState.update { it.copy(isSendingCommand = true) }
            val res = engine.setIrLed(camera, next) { d, s, p -> appendLog(d, s, p) }
            if (res.success) {
                repository.updateIrState(camera.id, next)
                _toast.tryEmit(if (next) "ИК-подсветка включена" else "ИК-подсветка выключена")
            } else {
                _toast.tryEmit(res.message)
            }
            _uiState.update { it.copy(isSendingCommand = false) }
        }
    }

    fun toggleStatusLed() {
        val camera = _uiState.value.camera ?: return
        val next = !camera.ledEnabled
        viewModelScope.launch {
            _uiState.update { it.copy(isSendingCommand = true) }
            val res = engine.setStatusLed(camera, next) { d, s, p -> appendLog(d, s, p) }
            if (res.success) {
                repository.updateLedState(camera.id, next)
                _toast.tryEmit(if (next) "Индикатор камеры включён" else "Индикатор камеры выключен")
            } else {
                _toast.tryEmit(res.message)
            }
            _uiState.update { it.copy(isSendingCommand = false) }
        }
    }

    fun cycleFlipMode(sendToHardware: Boolean = true) {
        val camera = _uiState.value.camera ?: return
        val current = _uiState.value.localFlipOverride ?: camera.flipEnum()
        val next = current.next()
        _uiState.update { it.copy(localFlipOverride = next) }
        if (sendToHardware) {
            viewModelScope.launch {
                _uiState.update { it.copy(isSendingCommand = true) }
                val res = engine.setFlipMode(camera, next) { d, s, p -> appendLog(d, s, p) }
                repository.updateFlipState(camera.id, next.code)
                if (res.success) {
                    _uiState.update { it.copy(localFlipOverride = null) }
                }
                _toast.tryEmit("Ориентация: ${next.label}")
                _uiState.update { it.copy(isSendingCommand = false) }
            }
        } else {
            _toast.tryEmit("Локальный поворот: ${next.label}")
        }
    }

    fun rebootCamera() {
        val camera = _uiState.value.camera ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSendingCommand = true) }
            val res = engine.rebootCamera(camera) { d, s, p -> appendLog(d, s, p) }
            _toast.tryEmit(res.message)
            _uiState.update { it.copy(isSendingCommand = false) }
        }
    }

    fun sendRawCommand(rawText: String) {
        val camera = _uiState.value.camera ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSendingCommand = true) }
            val res = engine.sendRawCustomCommand(camera, rawText) { d, s, p -> appendLog(d, s, p) }
            _toast.tryEmit(res.message)
            _uiState.update { it.copy(isSendingCommand = false) }
        }
    }

    fun toggleMotionDetector() {
        val next = !_uiState.value.motionState.enabled
        motionDetector.reset()
        _uiState.update {
            it.copy(
                motionState = it.motionState.copy(
                    enabled = next,
                    detected = false,
                    scorePercent = 0f,
                ),
            )
        }
        appendLog(LogDirection.INFO, if (next) "Детектор движения включён" else "Детектор движения выключен")
        _toast.tryEmit(if (next) "Локальный детектор движения активен" else "Детектор движения отключён")
    }

    fun setAspectMode(mode: AspectMode) {
        _uiState.update { it.copy(aspectMode = mode) }
    }

    fun setImageAdjustments(brightness: Float, contrast: Float) {
        _uiState.update { it.copy(brightnessBoost = brightness, contrastBoost = contrast) }
    }

    fun resetImageAdjustments() {
        _uiState.update { it.copy(brightnessBoost = 1f, contrastBoost = 1f) }
    }

    fun setFullscreen(fullscreen: Boolean) {
        _uiState.update { it.copy(isFullscreen = fullscreen) }
    }

    fun runPortDiagnostics() {
        val camera = _uiState.value.camera ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isProbingPorts = true) }
            appendLog(LogDirection.INFO, "Диагностика портов", camera.host)
            val results = engine.probeCommonPorts(camera.host)
            val openList = results.filter { it.isOpen }.joinToString { "${it.port}" }.ifBlank { "нет" }
            appendLog(LogDirection.RX, "Открытые TCP порты", openList)
            _uiState.update { it.copy(isProbingPorts = false, portProbeResults = results) }
        }
    }

    fun clearLogs() {
        _uiState.update { it.copy(logs = emptyList()) }
    }

    override fun onCleared() {
        streamJob?.cancel()
        burstJob?.cancel()
        super.onCleared()
    }

    class Factory(
        private val cameraId: Long,
        private val repository: CameraRepository,
        private val settingsStore: SettingsDataStore,
        private val engine: A9ProtocolEngine,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            CameraPlayerViewModel(cameraId, repository, settingsStore, engine) as T
    }
}
