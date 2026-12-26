package com.example.data.model

import android.graphics.Bitmap

enum class CameraProtocol(
    val displayName: String,
    val shortLabel: String,
    val defaultPort: Int,
    val description: String,
) {
    NAXCLOW_BRIDGE(
        displayName = "V720 / Naxclow (HA Add-on)",
        shortLabel = "V720",
        defaultPort = 8557,
        description = "Локальный прокси-сервер a9-camera-ha-add-on (порт 8557): живой поток MJPEG, снимки и команды code=202/210/216/299.",
    ),
    AP_UDP_DIRECT(
        displayName = "Прямой Wi-Fi AP (Little Stars)",
        shortLabel = "AP UDP",
        defaultPort = 8080,
        description = "Прямое подключение к точке доступа камеры (обычно 192.168.4.1). Команды UDP «Bv» (8080) и «0f» (8070).",
    ),
    HTTP_MJPEG(
        displayName = "HTTP MJPEG / Снимки",
        shortLabel = "HTTP",
        defaultPort = 8081,
        description = "Прямой поток MJPEG или JPEG-снимков с cam-reverse, go2rtc, OpenTXW81X или другой прошивки.",
    ),
    PPPP_LAN(
        displayName = "PPPP / iLnkP2P (LAN)",
        shortLabel = "PPPP",
        defaultPort = 32108,
        description = "Камеры HDWiFiCamPro / iMiniCam на порту UDP 32108: поиск MSG_LAN_SEARCH (0xF1 0x30) и JSON-команды.",
    ),
}

enum class FlipMode(
    val code: Int,
    val label: String,
    val flipH: Boolean,
    val flipV: Boolean,
) {
    NORMAL(0, "Обычный", false, false),
    HORIZONTAL(1, "Зеркало ↔", true, false),
    VERTICAL(2, "Вверх ногами ↕", false, true),
    ROTATE_180(4, "Поворот 180°", true, true);

    fun next(): FlipMode = when (this) {
        NORMAL -> HORIZONTAL
        HORIZONTAL -> VERTICAL
        VERTICAL -> ROTATE_180
        ROTATE_180 -> NORMAL
    }

    companion object {
        fun fromCode(code: Int): FlipMode = entries.find { it.code == code } ?: NORMAL
    }
}

enum class AspectMode(val label: String) {
    FIT("Вписать"),
    FILL("Заполнить"),
    RATIO_16_9("16:9"),
    RATIO_4_3("4:3"),
}

sealed interface StreamState {
    data object Idle : StreamState
    data class Connecting(val detail: String = "Подключение...") : StreamState
    data object Live : StreamState
    data object Paused : StreamState
    data class Error(val message: String, val retryInSec: Int? = null) : StreamState
}

data class StreamTelemetry(
    val fps: Float = 0f,
    val kbps: Float = 0f,
    val frameWidth: Int = 0,
    val frameHeight: Int = 0,
    val latencyMs: Long = 0L,
    val totalFrames: Long = 0L,
    val droppedPackets: Long = 0L,
    val lastFrameTimeMs: Long = 0L,
    val batteryPercent: Int? = null,
    val rssiDbm: Int? = null,
    val sdCardState: String? = null,
)

data class MotionState(
    val enabled: Boolean = false,
    val detected: Boolean = false,
    val scorePercent: Float = 0f,
    val lastTriggeredMs: Long = 0L,
    val triggerCount: Int = 0,
)

enum class LogDirection { TX, RX, INFO, ERROR }

data class ProtocolLogEntry(
    val id: Long,
    val timestampMs: Long,
    val direction: LogDirection,
    val summary: String,
    val payload: String = "",
)

data class DiscoveredDevice(
    val key: String,
    val name: String,
    val host: String,
    val port: Int,
    val protocol: CameraProtocol,
    val cameraId: String = "",
    val uid: String = "",
    val detail: String = "",
    val alreadyAdded: Boolean = false,
)

data class PortProbeResult(
    val port: Int,
    val label: String,
    val isOpen: Boolean,
    val latencyMs: Long,
)
