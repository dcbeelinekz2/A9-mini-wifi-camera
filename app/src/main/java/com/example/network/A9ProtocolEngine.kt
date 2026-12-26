package com.example.network

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.example.data.local.CameraEntity
import com.example.data.model.CameraProtocol
import com.example.data.model.DiscoveredDevice
import com.example.data.model.FlipMode
import com.example.data.model.LogDirection
import com.example.data.model.PortProbeResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

data class FramePacket(
    val bitmap: Bitmap,
    val bytesSize: Int,
    val latencyMs: Long,
    val width: Int,
    val height: Int,
)

data class CommandResult(
    val success: Boolean,
    val message: String,
    val rawResponse: String = "",
)

data class BridgeCameraInfo(
    val cameraId: String,
    val name: String,
    val battery: Int? = null,
    val rssi: Int? = null,
    val online: Boolean = true,
)

class A9ProtocolEngine(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build(),
) {
    private val shortClient: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(2500, TimeUnit.MILLISECONDS)
        .readTimeout(4000, TimeUnit.MILLISECONDS)
        .build()

    // region Local network helpers

    fun getLocalIpv4Address(): String? = runCatching {
        val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
        var fallback: String? = null
        for (nif in interfaces) {
            if (!nif.isUp || nif.isLoopback) continue
            for (addr in nif.inetAddresses) {
                if (addr is Inet4Address && !addr.isLoopbackAddress) {
                    val ip = addr.hostAddress ?: continue
                    if (nif.name.startsWith("wlan") || nif.name.startsWith("eth")) {
                        return ip
                    }
                    if (fallback == null) fallback = ip
                }
            }
        }
        fallback
    }.getOrNull()

    fun getSubnetPrefix(): String? {
        val ip = getLocalIpv4Address() ?: return null
        val lastDot = ip.lastIndexOf('.')
        return if (lastDot > 0) ip.substring(0, lastDot) else null
    }

    // endregion

    // region V720 / Naxclow Bridge HTTP API (a9-camera-ha-add-on)

    suspend fun fetchBridgeDeviceList(
        host: String,
        port: Int = 8557,
        onLog: (LogDirection, String, String) -> Unit = { _, _, _ -> },
    ): Result<List<BridgeCameraInfo>> = withContext(Dispatchers.IO) {
        val url = "http://${host.trim()}:$port/dev/list"
        onLog(LogDirection.TX, "GET /dev/list", url)
        runCatching {
            val req = Request.Builder().url(url).get().build()
            shortClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    onLog(LogDirection.ERROR, "HTTP ${resp.code}", body.take(200))
                    error("HTTP ${resp.code}: ${resp.message}")
                }
                val parsed = parseBridgeList(body)
                onLog(LogDirection.RX, "Найдено устройств: ${parsed.size}", body.take(240))
                parsed
            }
        }.onFailure { e ->
            onLog(LogDirection.ERROR, "Ошибка /dev/list", e.message ?: "Нет ответа")
        }
    }

    private fun parseBridgeList(body: String): List<BridgeCameraInfo> {
        val trimmed = body.trim()
        val result = mutableListOf<BridgeCameraInfo>()
        if (trimmed.startsWith("[")) {
            val arr = JSONArray(trimmed)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                result.add(parseBridgeItem(obj, i))
            }
        } else if (trimmed.startsWith("{")) {
            val obj = JSONObject(trimmed)
            val arr = obj.optJSONArray("devices") ?: obj.optJSONArray("list") ?: obj.optJSONArray("data")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    result.add(parseBridgeItem(item, i))
                }
            } else {
                // Map of id -> info
                val keys = obj.keys()
                var idx = 0
                while (keys.hasNext()) {
                    val key = keys.next()
                    val inner = obj.optJSONObject(key)
                    if (inner != null) {
                        result.add(parseBridgeItem(inner, idx++, fallbackId = key))
                    }
                }
            }
        }
        return result
    }

    private fun parseBridgeItem(obj: JSONObject, index: Int, fallbackId: String = ""): BridgeCameraInfo {
        val id = obj.optString("id")
            .ifBlank { obj.optString("devId") }
            .ifBlank { obj.optString("uid") }
            .ifBlank { fallbackId }
            .ifBlank { "cam_${index + 1}" }
        val name = obj.optString("name")
            .ifBlank { obj.optString("alias") }
            .ifBlank { "A9 ${id.takeLast(6)}" }
        val battery = when {
            obj.has("battery") && !obj.isNull("battery") -> obj.optInt("battery").takeIf { it in 0..100 }
            obj.has("bat") && !obj.isNull("bat") -> obj.optInt("bat").takeIf { it in 0..100 }
            else -> null
        }
        val rssi = when {
            obj.has("rssi") && !obj.isNull("rssi") -> obj.optInt("rssi")
            obj.has("signal") && !obj.isNull("signal") -> obj.optInt("signal")
            else -> null
        }
        val online = if (obj.has("online")) obj.optBoolean("online", true) else true
        return BridgeCameraInfo(cameraId = id, name = name, battery = battery, rssi = rssi, online = online)
    }

    suspend fun sendCommand(
        camera: CameraEntity,
        code: Int,
        params: Map<String, String> = emptyMap(),
        onLog: (LogDirection, String, String) -> Unit = { _, _, _ -> },
    ): CommandResult = withContext(Dispatchers.IO) {
        when (camera.protocolEnum()) {
            CameraProtocol.NAXCLOW_BRIDGE -> sendNaxclowCommand(camera, code, params, onLog)
            CameraProtocol.PPPP_LAN -> sendPpppJsonCommand(camera, code, params, onLog)
            CameraProtocol.AP_UDP_DIRECT -> sendApUdpRawCommand(camera, code, params, onLog)
            CameraProtocol.HTTP_MJPEG -> sendHttpGenericCommand(camera, code, params, onLog)
        }
    }

    suspend fun setIrLed(
        camera: CameraEntity,
        enabled: Boolean,
        onLog: (LogDirection, String, String) -> Unit,
    ): CommandResult = sendCommand(
        camera = camera,
        code = 202,
        params = mapOf("IrLed" to if (enabled) "1" else "0"),
        onLog = onLog,
    )

    suspend fun setStatusLed(
        camera: CameraEntity,
        enabled: Boolean,
        onLog: (LogDirection, String, String) -> Unit,
    ): CommandResult = sendCommand(
        camera = camera,
        code = 210,
        params = mapOf("instLed" to if (enabled) "1" else "0"),
        onLog = onLog,
    )

    suspend fun setFlipMode(
        camera: CameraEntity,
        flipMode: FlipMode,
        onLog: (LogDirection, String, String) -> Unit,
    ): CommandResult = sendCommand(
        camera = camera,
        code = 216,
        params = mapOf("mirrorFlip" to flipMode.code.toString()),
        onLog = onLog,
    )

    suspend fun rebootCamera(
        camera: CameraEntity,
        onLog: (LogDirection, String, String) -> Unit,
    ): CommandResult = sendCommand(
        camera = camera,
        code = 299,
        params = mapOf("reboot" to "1"),
        onLog = onLog,
    )

    private fun sendNaxclowCommand(
        camera: CameraEntity,
        code: Int,
        params: Map<String, String>,
        onLog: (LogDirection, String, String) -> Unit,
    ): CommandResult {
        val devId = camera.cameraId.trim()
        if (devId.isBlank()) {
            val msg = "Не указан ID камеры (cameraId) для V720/Naxclow"
            onLog(LogDirection.ERROR, "cmd=$code", msg)
            return CommandResult(false, msg)
        }
        val query = buildString {
            append("code=").append(code)
            params.forEach { (k, v) -> append('&').append(k).append('=').append(v) }
        }
        val url = "http://${camera.host.trim()}:${camera.port}/dev/$devId/cmd?$query"
        onLog(LogDirection.TX, "CMD $code", url)
        return runCatching {
            val req = Request.Builder().url(url).get().build()
            shortClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    onLog(LogDirection.RX, "OK (${resp.code})", body.ifBlank { "пустой ответ" }.take(200))
                    CommandResult(true, "Команда code=$code отправлена", body)
                } else {
                    onLog(LogDirection.ERROR, "HTTP ${resp.code}", body.take(200))
                    CommandResult(false, "Ответ сервера HTTP ${resp.code}", body)
                }
            }
        }.getOrElse { e ->
            onLog(LogDirection.ERROR, "Сбой CMD $code", e.message ?: "Нет связи")
            CommandResult(false, "Нет связи с ${camera.host}:${camera.port} (${e.message ?: "timeout"})")
        }
    }

    private fun sendPpppJsonCommand(
        camera: CameraEntity,
        code: Int,
        params: Map<String, String>,
        onLog: (LogDirection, String, String) -> Unit,
    ): CommandResult {
        val json = JSONObject().apply {
            put("cmd", code)
            params.forEach { (k, v) -> put(k, v.toIntOrNull() ?: v) }
        }
        val jsonBytes = json.toString().toByteArray(Charsets.UTF_8)
        // PPPP MSG_DRW packet header: 0xF1 0xD0 + 2-byte big-endian length + channel(0xD1 0x00) + seq(0x00 0x00)
        val payloadLen = jsonBytes.size + 4
        val packet = ByteArray(4 + payloadLen)
        packet[0] = 0xF1.toByte()
        packet[1] = 0xD0.toByte()
        packet[2] = ((payloadLen shr 8) and 0xFF).toByte()
        packet[3] = (payloadLen and 0xFF).toByte()
        packet[4] = 0xD1.toByte()
        packet[5] = 0x00
        packet[6] = 0x00
        packet[7] = 0x00
        System.arraycopy(jsonBytes, 0, packet, 8, jsonBytes.size)

        onLog(LogDirection.TX, "PPPP DRW cmd=$code", json.toString())
        return runCatching {
            DatagramSocket().use { socket ->
                socket.soTimeout = 2000
                val addr = InetAddress.getByName(camera.host.trim())
                socket.send(DatagramPacket(packet, packet.size, addr, camera.port))
                val rxBuf = ByteArray(1024)
                val rxPkt = DatagramPacket(rxBuf, rxBuf.size)
                try {
                    socket.receive(rxPkt)
                    val hex = rxBuf.copyOf(rxPkt.length).take(24).joinToString(" ") { "%02X".format(it) }
                    onLog(LogDirection.RX, "PPPP ACK (${rxPkt.length} Б)", hex)
                    CommandResult(true, "Ответ PPPP получен (${rxPkt.length} байт)", hex)
                } catch (_: SocketTimeoutException) {
                    onLog(LogDirection.INFO, "PPPP отправлено", "Таймаут подтверждения от ${camera.host}:${camera.port}")
                    CommandResult(true, "Пакет PPPP отправлен (ответ не получен)")
                }
            }
        }.getOrElse { e ->
            onLog(LogDirection.ERROR, "Ошибка PPPP UDP", e.message ?: "Сбой сокета")
            CommandResult(false, "Ошибка отправки PPPP: ${e.message}")
        }
    }

    private fun sendApUdpRawCommand(
        camera: CameraEntity,
        code: Int,
        params: Map<String, String>,
        onLog: (LogDirection, String, String) -> Unit,
    ): CommandResult {
        val rawBytes = when (code) {
            202 -> byteArrayOf(0x30, if (params["IrLed"] == "1") 0x01 else 0x00)
            216 -> byteArrayOf(0x46, (params["mirrorFlip"]?.toIntOrNull() ?: 0).toByte())
            210 -> byteArrayOf(0x31, if (params["instLed"] == "1") 0x01 else 0x00)
            1 -> "Bv".toByteArray(Charsets.US_ASCII)
            2 -> "0f".toByteArray(Charsets.US_ASCII)
            else -> byteArrayOf((code and 0xFF).toByte())
        }
        val targetPort = if (code == 2) camera.auxPort else camera.port
        val hex = rawBytes.joinToString(" ") { "%02X".format(it) }
        onLog(LogDirection.TX, "AP UDP → :$targetPort", hex)
        return runCatching {
            DatagramSocket().use { socket ->
                val addr = InetAddress.getByName(camera.host.trim())
                socket.send(DatagramPacket(rawBytes, rawBytes.size, addr, targetPort))
            }
            CommandResult(true, "UDP пакет отправлен на ${camera.host}:$targetPort ($hex)", hex)
        }.getOrElse { e ->
            onLog(LogDirection.ERROR, "Ошибка AP UDP", e.message ?: "Сбой")
            CommandResult(false, "Не удалось отправить UDP: ${e.message}")
        }
    }

    private fun sendHttpGenericCommand(
        camera: CameraEntity,
        code: Int,
        params: Map<String, String>,
        onLog: (LogDirection, String, String) -> Unit,
    ): CommandResult {
        val query = buildString {
            append("code=").append(code)
            params.forEach { (k, v) -> append('&').append(k).append('=').append(v) }
        }
        val url = "http://${camera.host.trim()}:${camera.port}/cmd?$query"
        onLog(LogDirection.TX, "HTTP CMD $code", url)
        return runCatching {
            val req = attachAuth(Request.Builder().url(url).get(), camera).build()
            shortClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    onLog(LogDirection.RX, "HTTP ${resp.code}", body.take(200))
                    CommandResult(true, "HTTP команда выполнена (${resp.code})", body)
                } else {
                    onLog(LogDirection.ERROR, "HTTP ${resp.code}", "Камера не поддерживает /cmd")
                    CommandResult(false, "Камера вернула HTTP ${resp.code}", body)
                }
            }
        }.getOrElse { e ->
            onLog(LogDirection.ERROR, "Сбой HTTP CMD", e.message ?: "Нет ответа")
            CommandResult(false, "Ошибка HTTP команды: ${e.message}")
        }
    }

    suspend fun fetchSingleSnapshot(
        camera: CameraEntity,
        onLog: (LogDirection, String, String) -> Unit = { _, _, _ -> },
    ): Result<FramePacket> = withContext(Dispatchers.IO) {
        val snapUrl = camera.resolvedSnapshotUrl()
        if (snapUrl.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Для этого протокола нет прямого HTTP URL снимка"))
        }
        onLog(LogDirection.TX, "SNAPSHOT GET", snapUrl)
        val start = System.currentTimeMillis()
        runCatching {
            val req = attachAuth(Request.Builder().url(snapUrl).get(), camera).build()
            shortClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}: ${resp.message}")
                val bytes = resp.body?.bytes() ?: error("Пустой ответ снимка")
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: error("Ответ не является корректным JPEG")
                val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                onLog(LogDirection.RX, "Снимок получен", "${bmp.width}×${bmp.height}, ${bytes.size / 1024} КБ (${latency} мс)")
                FramePacket(
                    bitmap = bmp,
                    bytesSize = bytes.size,
                    latencyMs = latency,
                    width = bmp.width,
                    height = bmp.height,
                )
            }
        }.onFailure { e ->
            onLog(LogDirection.ERROR, "Ошибка снимка", e.message ?: "Нет связи")
        }
    }

    suspend fun sendRawCustomCommand(
        camera: CameraEntity,
        rawText: String,
        onLog: (LogDirection, String, String) -> Unit,
    ): CommandResult = withContext(Dispatchers.IO) {
        val trimmed = rawText.trim()
        if (trimmed.isBlank()) return@withContext CommandResult(false, "Пустая команда")

        if (camera.protocolEnum() == CameraProtocol.NAXCLOW_BRIDGE) {
            val devId = camera.cameraId.trim()
            val query = trimmed.removePrefix("?").removePrefix("/cmd?")
            val url = "http://${camera.host.trim()}:${camera.port}/dev/$devId/cmd?$query"
            onLog(LogDirection.TX, "RAW HTTP", url)
            return@withContext runCatching {
                shortClient.newCall(Request.Builder().url(url).get().build()).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    onLog(if (resp.isSuccessful) LogDirection.RX else LogDirection.ERROR, "HTTP ${resp.code}", body.take(240))
                    CommandResult(resp.isSuccessful, "Ответ HTTP ${resp.code}", body)
                }
            }.getOrElse { e ->
                onLog(LogDirection.ERROR, "RAW ошибка", e.message ?: "Сбой")
                CommandResult(false, "Ошибка: ${e.message}")
            }
        }

        // For UDP/PPPP: send hex bytes if prefixed with 0x or looks like hex pairs, else UTF-8
        val bytes = parseHexOrAscii(trimmed)
        val hex = bytes.joinToString(" ") { "%02X".format(it) }
        onLog(LogDirection.TX, "RAW UDP → ${camera.host}:${camera.port}", hex)
        runCatching {
            DatagramSocket().use { socket ->
                val addr = InetAddress.getByName(camera.host.trim())
                socket.send(DatagramPacket(bytes, bytes.size, addr, camera.port))
            }
            CommandResult(true, "Отправлено ${bytes.size} байт ($hex)", hex)
        }.getOrElse { e ->
            onLog(LogDirection.ERROR, "RAW UDP ошибка", e.message ?: "Сбой")
            CommandResult(false, "Ошибка UDP: ${e.message}")
        }
    }

    private fun parseHexOrAscii(input: String): ByteArray {
        val tokens = input.split(Regex("[\\s,:]+")).filter { it.isNotBlank() }
        val allHex = tokens.isNotEmpty() && tokens.all { t ->
            val clean = t.removePrefix("0x").removePrefix("0X")
            clean.length in 1..2 && clean.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
        }
        return if (allHex) {
            tokens.map { it.removePrefix("0x").removePrefix("0X").toInt(16).toByte() }.toByteArray()
        } else {
            input.toByteArray(Charsets.UTF_8)
        }
    }

    // endregion

    // region Live streaming engines

    /**
     * Connects to the camera according to its protocol and delivers decoded JPEG frames via [onFrame].
     * Automatically cleans up sockets/streams on coroutine cancellation.
     */
    suspend fun streamFrames(
        camera: CameraEntity,
        snapshotPollingMs: Int,
        onLog: (LogDirection, String, String) -> Unit,
        onFrame: (FramePacket) -> Unit,
    ) = withContext(Dispatchers.IO) {
        when (camera.protocolEnum()) {
            CameraProtocol.NAXCLOW_BRIDGE, CameraProtocol.HTTP_MJPEG -> {
                streamHttpMjpegWithSnapshotFallback(camera, snapshotPollingMs, onLog, onFrame)
            }
            CameraProtocol.AP_UDP_DIRECT -> {
                streamApUdpMjpeg(camera, onLog, onFrame)
            }
            CameraProtocol.PPPP_LAN -> {
                streamPpppUdp(camera, onLog, onFrame)
            }
        }
    }

    private suspend fun streamHttpMjpegWithSnapshotFallback(
        camera: CameraEntity,
        snapshotPollingMs: Int,
        onLog: (LogDirection, String, String) -> Unit,
        onFrame: (FramePacket) -> Unit,
    ) {
        val url = camera.resolvedStreamUrl()
        onLog(LogDirection.TX, "MJPEG GET", url)
        val req = attachAuth(Request.Builder().url(url).get(), camera).build()
        val call = httpClient.newCall(req)
        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) {
                    val snapUrl = camera.resolvedSnapshotUrl()
                    if (snapUrl.isNotBlank() && snapUrl != url) {
                        onLog(LogDirection.INFO, "Переход на снимки", "MJPEG HTTP ${resp.code}, опрос $snapUrl")
                        pollHttpSnapshots(camera, snapUrl, snapshotPollingMs, onLog, onFrame)
                        return
                    }
                    error("HTTP ${resp.code}: ${resp.message}")
                }

                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                val bodyStream = resp.body?.byteStream() ?: error("Пустой поток ответа")
                if (contentType.contains("image/jpeg") && !contentType.contains("multipart")) {
                    // Single JPEG returned -> poll snapshot loop
                    val bytes = bodyStream.readBytes()
                    decodeAndEmit(bytes, 0L, onFrame)
                    val snapUrl = camera.resolvedSnapshotUrl().ifBlank { url }
                    pollHttpSnapshots(camera, snapUrl, snapshotPollingMs, onLog, onFrame)
                    return
                }

                onLog(LogDirection.RX, "Поток открыт", contentType.ifBlank { "multipart/x-mixed-replace" })
                readMjpegJpegMarkers(bodyStream, onFrame)
            }
        } catch (e: CancellationException) {
            call.cancel()
            throw e
        } finally {
            call.cancel()
        }
    }

    private suspend fun readMjpegJpegMarkers(
        input: InputStream,
        onFrame: (FramePacket) -> Unit,
    ) {
        val chunk = ByteArray(16 * 1024)
        val frameBuffer = ByteArrayOutputStream(64 * 1024)
        var inFrame = false
        var prevByte = -1
        var frameStartMs = System.currentTimeMillis()
        val ctx = currentCoroutineContext()

        while (ctx.isActive) {
            val read = input.read(chunk)
            if (read == -1) error("Поток завершён камерой")
            for (i in 0 until read) {
                val b = chunk[i].toInt() and 0xFF
                if (!inFrame) {
                    if (prevByte == 0xFF && b == 0xD8) {
                        frameBuffer.reset()
                        frameBuffer.write(0xFF)
                        frameBuffer.write(0xD8)
                        inFrame = true
                        frameStartMs = System.currentTimeMillis()
                    }
                } else {
                    frameBuffer.write(b)
                    if (prevByte == 0xFF && b == 0xD9) {
                        val jpeg = frameBuffer.toByteArray()
                        val latency = (System.currentTimeMillis() - frameStartMs).coerceAtLeast(1L)
                        decodeAndEmit(jpeg, latency, onFrame)
                        inFrame = false
                        frameBuffer.reset()
                    } else if (frameBuffer.size() > 2 * 1024 * 1024) {
                        // Guard against malformed stream without EOI
                        inFrame = false
                        frameBuffer.reset()
                    }
                }
                prevByte = b
            }
        }
    }

    private suspend fun pollHttpSnapshots(
        camera: CameraEntity,
        snapUrl: String,
        intervalMs: Int,
        onLog: (LogDirection, String, String) -> Unit,
        onFrame: (FramePacket) -> Unit,
    ) {
        val ctx = currentCoroutineContext()
        var consecutiveErrors = 0
        while (ctx.isActive) {
            val start = System.currentTimeMillis()
            try {
                val req = attachAuth(Request.Builder().url(snapUrl).get(), camera).build()
                shortClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    val bytes = resp.body?.bytes() ?: error("Пустой снимок")
                    val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                    if (decodeAndEmit(bytes, latency, onFrame)) {
                        consecutiveErrors = 0
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                consecutiveErrors++
                if (consecutiveErrors >= 3) {
                    onLog(LogDirection.ERROR, "Опрос снимков прерван", e.message ?: "Нет ответа")
                    throw e
                }
            }
            val elapsed = System.currentTimeMillis() - start
            val waitMs = (intervalMs - elapsed).coerceAtLeast(40L)
            delay(waitMs)
        }
    }

    /**
     * Direct AP mode for A9 / Little Stars / HDWiFiCam cameras (default 192.168.4.1).
     * Sends "Bv" trigger to UDP video port (8080) and periodic "0f" heartbeat to aux port (8070).
     */
    private suspend fun streamApUdpMjpeg(
        camera: CameraEntity,
        onLog: (LogDirection, String, String) -> Unit,
        onFrame: (FramePacket) -> Unit,
    ) {
        val ctx = currentCoroutineContext()
        val hostAddr = InetAddress.getByName(camera.host.trim())
        val triggerBytes = "Bv".toByteArray(Charsets.US_ASCII) // 0x42 0x76
        val keepAliveBytes = "0f".toByteArray(Charsets.US_ASCII) // 0x30 0x66

        DatagramSocket().use { socket ->
            socket.soTimeout = 1500
            socket.receiveBufferSize = 256 * 1024

            onLog(LogDirection.TX, "AP UDP старт «Bv»", "${camera.host}:${camera.port}")
            socket.send(DatagramPacket(triggerBytes, triggerBytes.size, hostAddr, camera.port))
            socket.send(DatagramPacket(keepAliveBytes, keepAliveBytes.size, hostAddr, camera.auxPort))

            val rxBuf = ByteArray(65_507)
            val frameBuf = ByteArrayOutputStream(64 * 1024)
            var inFrame = false
            var lastHeartbeat = System.currentTimeMillis()
            var lastFrameAt = System.currentTimeMillis()
            var frameStartMs = System.currentTimeMillis()
            var timeoutCount = 0

            while (ctx.isActive) {
                val now = System.currentTimeMillis()
                if (now - lastHeartbeat > 1800L) {
                    runCatching {
                        socket.send(DatagramPacket(keepAliveBytes, keepAliveBytes.size, hostAddr, camera.auxPort))
                        socket.send(DatagramPacket(triggerBytes, triggerBytes.size, hostAddr, camera.port))
                    }
                    lastHeartbeat = now
                }

                try {
                    val pkt = DatagramPacket(rxBuf, rxBuf.size)
                    socket.receive(pkt)
                    timeoutCount = 0
                    val len = pkt.length
                    if (len <= 0) continue

                    // Search JPEG SOI (FF D8) / EOI (FF D9) skipping small proprietary UDP header
                    var i = 0
                    while (i < len) {
                        val b = rxBuf[i].toInt() and 0xFF
                        val next = if (i + 1 < len) rxBuf[i + 1].toInt() and 0xFF else -1
                        if (!inFrame && b == 0xFF && next == 0xD8) {
                            frameBuf.reset()
                            frameBuf.write(0xFF)
                            frameBuf.write(0xD8)
                            inFrame = true
                            frameStartMs = System.currentTimeMillis()
                            i += 2
                            continue
                        }
                        if (inFrame) {
                            frameBuf.write(b)
                            if (b == 0xFF && next == 0xD9) {
                                frameBuf.write(0xD9)
                                val jpeg = frameBuf.toByteArray()
                                val latency = (System.currentTimeMillis() - frameStartMs).coerceAtLeast(1L)
                                if (decodeAndEmit(jpeg, latency, onFrame)) {
                                    lastFrameAt = System.currentTimeMillis()
                                }
                                inFrame = false
                                frameBuf.reset()
                                i += 2
                                continue
                            } else if (frameBuf.size() > 512 * 1024) {
                                inFrame = false
                                frameBuf.reset()
                            }
                        }
                        i++
                    }
                } catch (_: SocketTimeoutException) {
                    timeoutCount++
                    if (timeoutCount >= 5 && System.currentTimeMillis() - lastFrameAt > 7500L) {
                        onLog(
                            LogDirection.ERROR,
                            "Нет UDP-кадров",
                            "Камера ${camera.host}:${camera.port} не отвечает на «Bv»/«0f»",
                        )
                        error("Нет UDP-потока от ${camera.host}:${camera.port}. Проверьте подключение к Wi-Fi камеры.")
                    }
                }
            }
        }
    }

    /**
     * Minimal PPPP LAN stream starter (sends MSG_PUNCH_PKT + JSON start stream cmd 111 and extracts JPEG frames).
     */
    private suspend fun streamPpppUdp(
        camera: CameraEntity,
        onLog: (LogDirection, String, String) -> Unit,
        onFrame: (FramePacket) -> Unit,
    ) {
        val ctx = currentCoroutineContext()
        val hostAddr = InetAddress.getByName(camera.host.trim())

        DatagramSocket().use { socket ->
            socket.soTimeout = 2000
            socket.receiveBufferSize = 256 * 1024

            // MSG_LAN_SEARCH wake-up
            val searchPkt = byteArrayOf(0xF1.toByte(), 0x30, 0x00, 0x00)
            onLog(LogDirection.TX, "PPPP LAN_SEARCH", "${camera.host}:${camera.port}")
            socket.send(DatagramPacket(searchPkt, searchPkt.size, hostAddr, camera.port))

            // Request stream via JSON cmd=111
            val json = JSONObject().put("cmd", 111).put("stream", 1).toString().toByteArray()
            val payloadLen = json.size + 4
            val drwPkt = ByteArray(4 + payloadLen).apply {
                this[0] = 0xF1.toByte()
                this[1] = 0xD0.toByte()
                this[2] = ((payloadLen shr 8) and 0xFF).toByte()
                this[3] = (payloadLen and 0xFF).toByte()
                this[4] = 0xD1.toByte()
                this[5] = 0x00
                this[6] = 0x00
                this[7] = 0x00
                System.arraycopy(json, 0, this, 8, json.size)
            }
            socket.send(DatagramPacket(drwPkt, drwPkt.size, hostAddr, camera.port))
            onLog(LogDirection.TX, "PPPP cmd=111 (stream)", "Запрос видеоканала")

            val rxBuf = ByteArray(65_507)
            val frameBuf = ByteArrayOutputStream(64 * 1024)
            var inFrame = false
            var timeoutCount = 0
            var receivedAny = false
            var frameStart = System.currentTimeMillis()

            while (ctx.isActive) {
                try {
                    val pkt = DatagramPacket(rxBuf, rxBuf.size)
                    socket.receive(pkt)
                    receivedAny = true
                    timeoutCount = 0
                    val len = pkt.length
                    // PPPP MSG_DRW video packets usually start with 0xF1 0xD0 (4B) + channel 0xD1 0x01 (4B)
                    val startOffset = if (len > 8 && (rxBuf[0].toInt() and 0xFF) == 0xF1) 8 else 0
                    var i = startOffset
                    while (i < len) {
                        val b = rxBuf[i].toInt() and 0xFF
                        val next = if (i + 1 < len) rxBuf[i + 1].toInt() and 0xFF else -1
                        if (!inFrame && b == 0xFF && next == 0xD8) {
                            frameBuf.reset()
                            frameBuf.write(0xFF)
                            frameBuf.write(0xD8)
                            inFrame = true
                            frameStart = System.currentTimeMillis()
                            i += 2
                            continue
                        }
                        if (inFrame) {
                            frameBuf.write(b)
                            if (b == 0xFF && next == 0xD9) {
                                frameBuf.write(0xD9)
                                decodeAndEmit(
                                    frameBuf.toByteArray(),
                                    (System.currentTimeMillis() - frameStart).coerceAtLeast(1L),
                                    onFrame,
                                )
                                inFrame = false
                                frameBuf.reset()
                                i += 2
                                continue
                            } else if (frameBuf.size() > 512 * 1024) {
                                inFrame = false
                                frameBuf.reset()
                            }
                        }
                        i++
                    }
                } catch (_: SocketTimeoutException) {
                    timeoutCount++
                    if (timeoutCount >= 4) {
                        val msg = if (!receivedAny) {
                            "Камера ${camera.host}:${camera.port} не ответила по PPPP"
                        } else {
                            "Камера отвечает, но поток не в формате открытого MJPEG (возможно, требуется PSK-дешифровка через cam-reverse)"
                        }
                        onLog(LogDirection.ERROR, "PPPP таймаут", msg)
                        error(msg)
                    }
                }
            }
        }
    }

    private fun decodeAndEmit(
        jpegBytes: ByteArray,
        latencyMs: Long,
        onFrame: (FramePacket) -> Unit,
    ): Boolean {
        if (jpegBytes.size < 128) return false
        val bmp = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size) ?: return false
        onFrame(
            FramePacket(
                bitmap = bmp,
                bytesSize = jpegBytes.size,
                latencyMs = latencyMs,
                width = bmp.width,
                height = bmp.height,
            ),
        )
        return true
    }

    private fun attachAuth(builder: Request.Builder, camera: CameraEntity): Request.Builder {
        if (camera.username.isNotBlank() || camera.password.isNotBlank()) {
            val raw = "${camera.username}:${camera.password}".toByteArray(Charsets.UTF_8)
            val encoded = Base64.encodeToString(raw, Base64.NO_WRAP)
            builder.header("Authorization", "Basic $encoded")
        }
        return builder
    }

    // endregion

    // region Discovery & Port Probing

    suspend fun discoverPpppDevices(
        timeoutMs: Int = 2800,
        existingHosts: Set<String> = emptySet(),
        onLog: (LogDirection, String, String) -> Unit = { _, _, _ -> },
    ): List<DiscoveredDevice> = withContext(Dispatchers.IO) {
        val found = linkedMapOf<String, DiscoveredDevice>()
        val searchPkt = byteArrayOf(0xF1.toByte(), 0x30, 0x00, 0x00) // MSG_LAN_SEARCH
        val targets = mutableListOf("255.255.255.255", "192.168.4.1", "192.168.169.1")
        getSubnetPrefix()?.let { prefix -> targets.add("$prefix.255") }

        runCatching {
            DatagramSocket().use { socket ->
                socket.broadcast = true
                socket.soTimeout = 700
                targets.distinct().forEach { ip ->
                    runCatching {
                        val addr = InetAddress.getByName(ip)
                        socket.send(DatagramPacket(searchPkt, searchPkt.size, addr, 32108))
                    }
                }
                onLog(LogDirection.TX, "PPPP Broadcast", "MSG_LAN_SEARCH (F1 30 00 00) → :32108")

                val rxBuf = ByteArray(1024)
                val deadline = System.currentTimeMillis() + timeoutMs
                while (System.currentTimeMillis() < deadline && currentCoroutineContext().isActive) {
                    try {
                        val pkt = DatagramPacket(rxBuf, rxBuf.size)
                        socket.receive(pkt)
                        val senderIp = pkt.address.hostAddress ?: continue
                        val raw = rxBuf.copyOf(pkt.length)
                        val uid = extractPrintableUid(raw)
                        val key = "pppp:$senderIp:${pkt.port}"
                        if (!found.containsKey(key)) {
                            found[key] = DiscoveredDevice(
                                key = key,
                                name = if (uid.isNotBlank()) "A9 ($uid)" else "A9 PPPP ($senderIp)",
                                host = senderIp,
                                port = pkt.port,
                                protocol = CameraProtocol.PPPP_LAN,
                                uid = uid,
                                detail = "Ответ PPPP ${raw.size} Б (порт ${pkt.port})",
                                alreadyAdded = existingHosts.contains(senderIp),
                            )
                            onLog(LogDirection.RX, "Найдена PPPP камера", "$senderIp:${pkt.port} $uid")
                        }
                    } catch (_: SocketTimeoutException) {
                        // continue listening until deadline
                    }
                }
            }
        }.onFailure { e ->
            onLog(LogDirection.ERROR, "Ошибка PPPP-сканера", e.message ?: "Сбой")
        }
        found.values.toList()
    }

    private fun extractPrintableUid(data: ByteArray): String {
        val sb = StringBuilder()
        var best = ""
        for (b in data) {
            val c = (b.toInt() and 0xFF).toChar()
            if (c in 'A'..'Z' || c in '0'..'9' || c == '-') {
                sb.append(c)
            } else {
                if (sb.length >= 6 && sb.length > best.length) best = sb.toString()
                sb.clear()
            }
        }
        if (sb.length >= 6 && sb.length > best.length) best = sb.toString()
        return best.take(24)
    }

    suspend fun probeCommonPorts(host: String): List<PortProbeResult> = withContext(Dispatchers.IO) {
        val ports = listOf(
            8557 to "V720 / HA HTTP API",
            8556 to "V720 / HA RTSP",
            8080 to "AP Video (Little Stars)",
            8070 to "AP Keep-Alive",
            8081 to "HTTP MJPEG (cam-reverse)",
            32108 to "PPPP Discovery (UDP)",
            554 to "RTSP (прошивка/мост)",
            80 to "HTTP Web UI",
        )
        ports.map { (port, label) ->
            val start = System.currentTimeMillis()
            val open = if (port == 32108) {
                false // UDP port probe isn't TCP connectable; PPPP uses broadcast discovery
            } else {
                runCatching {
                    Socket().use { s ->
                        s.connect(InetSocketAddress(host.trim(), port), 900)
                        true
                    }
                }.getOrDefault(false)
            }
            PortProbeResult(
                port = port,
                label = label,
                isOpen = open,
                latencyMs = (System.currentTimeMillis() - start).coerceAtLeast(1L),
            )
        }
    }

    suspend fun probeApGateways(
        existingHosts: Set<String> = emptySet(),
    ): List<DiscoveredDevice> = withContext(Dispatchers.IO) {
        val candidates = listOf(
            Triple("192.168.4.1", 8080, "A9 AP (Little Stars / BK7252)"),
            Triple("192.168.169.1", 8080, "A9 AP (V720 / Naxclow)"),
        )
        candidates.mapNotNull { (host, port, label) ->
            val reachable = runCatching {
                InetAddress.getByName(host).isReachable(700)
            }.getOrDefault(false) || runCatching {
                Socket().use { s ->
                    s.connect(InetSocketAddress(host, 80), 600)
                    true
                }
            }.getOrDefault(false)
            if (reachable) {
                DiscoveredDevice(
                    key = "ap:$host:$port",
                    name = label,
                    host = host,
                    port = port,
                    protocol = CameraProtocol.AP_UDP_DIRECT,
                    detail = "Доступен шлюз точки доступа камеры",
                    alreadyAdded = existingHosts.contains(host),
                )
            } else {
                null
            }
        }
    }

    // endregion
}
