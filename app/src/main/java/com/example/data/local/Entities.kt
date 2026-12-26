package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.CameraProtocol
import com.example.data.model.FlipMode

@Entity(tableName = "cameras")
data class CameraEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val host: String,
    val port: Int,
    val auxPort: Int = 8070,
    val protocol: String = CameraProtocol.NAXCLOW_BRIDGE.name,
    val cameraId: String = "",
    val uid: String = "",
    val streamUrl: String = "",
    val snapshotUrl: String = "",
    val username: String = "",
    val password: String = "",
    val irEnabled: Boolean = false,
    val ledEnabled: Boolean = true,
    val flipMode: Int = FlipMode.NORMAL.code,
    val localMirrorFix: Boolean = false,
    val notes: String = "",
    val lastSeenMs: Long = 0L,
    val lastThumbnailPath: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
) {
    fun protocolEnum(): CameraProtocol =
        runCatching { CameraProtocol.valueOf(protocol) }.getOrDefault(CameraProtocol.NAXCLOW_BRIDGE)

    fun flipEnum(): FlipMode = FlipMode.fromCode(flipMode)

    fun resolvedStreamUrl(): String {
        if (streamUrl.isNotBlank()) return streamUrl.trim()
        return when (protocolEnum()) {
            CameraProtocol.NAXCLOW_BRIDGE -> {
                val base = "http://$host:$port"
                if (cameraId.isNotBlank()) "$base/dev/${cameraId.trim()}/live" else "$base/live"
            }
            CameraProtocol.HTTP_MJPEG -> "http://$host:$port/stream"
            CameraProtocol.AP_UDP_DIRECT -> "udp://$host:$port"
            CameraProtocol.PPPP_LAN -> "pppp://$host:$port"
        }
    }

    fun resolvedSnapshotUrl(): String {
        if (snapshotUrl.isNotBlank()) return snapshotUrl.trim()
        return when (protocolEnum()) {
            CameraProtocol.NAXCLOW_BRIDGE -> {
                val base = "http://$host:$port"
                if (cameraId.isNotBlank()) "$base/dev/${cameraId.trim()}/snapshot" else "$base/snapshot"
            }
            CameraProtocol.HTTP_MJPEG -> "http://$host:$port/snapshot"
            else -> ""
        }
    }

    fun endpointDisplay(): String = when (protocolEnum()) {
        CameraProtocol.NAXCLOW_BRIDGE -> "$host:$port${if (cameraId.isNotBlank()) " / $cameraId" else ""}"
        CameraProtocol.HTTP_MJPEG -> if (streamUrl.isNotBlank()) streamUrl else "http://$host:$port"
        CameraProtocol.AP_UDP_DIRECT -> "$host:$port / $auxPort"
        CameraProtocol.PPPP_LAN -> "$host:$port${if (uid.isNotBlank()) " ($uid)" else ""}"
    }
}

@Entity(tableName = "media_items")
data class MediaItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val cameraId: Long,
    val cameraName: String,
    val filePath: String,
    val mimeType: String = "image/jpeg",
    val kind: String = "SNAPSHOT", // SNAPSHOT, MOTION, BURST
    val width: Int = 0,
    val height: Int = 0,
    val sizeBytes: Long = 0L,
    val createdAtMs: Long = System.currentTimeMillis(),
)
