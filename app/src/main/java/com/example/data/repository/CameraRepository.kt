package com.example.data.repository

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.data.local.CameraDao
import com.example.data.local.CameraEntity
import com.example.data.local.MediaDao
import com.example.data.local.MediaItemEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CameraRepository(
    private val context: Context,
    private val cameraDao: CameraDao,
    private val mediaDao: MediaDao,
) {
    private val snapshotsDir: File
        get() = File(context.filesDir, "snapshots").apply { if (!exists()) mkdirs() }

    val cameras: Flow<List<CameraEntity>> = cameraDao.observeCameras()
    val mediaItems: Flow<List<MediaItemEntity>> = mediaDao.observeAllMedia()

    fun observeCamera(id: Long): Flow<CameraEntity?> = cameraDao.observeCameraById(id)

    fun observeMediaForCamera(cameraId: Long): Flow<List<MediaItemEntity>> =
        mediaDao.observeMediaForCamera(cameraId)

    suspend fun getCameraById(id: Long): CameraEntity? = cameraDao.getCameraById(id)

    suspend fun getAllCamerasOnce(): List<CameraEntity> = cameraDao.getAllCamerasOnce()

    suspend fun saveCamera(camera: CameraEntity): Long = cameraDao.insertCamera(camera)

    suspend fun updateCamera(camera: CameraEntity) = cameraDao.updateCamera(camera)

    suspend fun deleteCamera(id: Long) = cameraDao.deleteCameraById(id)

    suspend fun updateIrState(id: Long, enabled: Boolean) = cameraDao.updateIrState(id, enabled)

    suspend fun updateLedState(id: Long, enabled: Boolean) = cameraDao.updateLedState(id, enabled)

    suspend fun updateFlipState(id: Long, flipCode: Int) = cameraDao.updateFlipState(id, flipCode)

    suspend fun updateLastSeen(id: Long, timestampMs: Long) = cameraDao.updateLastSeen(id, timestampMs)

    suspend fun saveSnapshot(
        camera: CameraEntity,
        bitmap: Bitmap,
        kind: String = "SNAPSHOT",
        exportToGallery: Boolean = true,
    ): MediaItemEntity = withContext(Dispatchers.IO) {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        val safeName = camera.name.replace(Regex("[^a-zA-Z0-9а-яА-Я_-]"), "_").take(20)
        val fileName = "A9_${safeName}_${kind.lowercase()}_$stamp.jpg"
        val file = File(snapshotsDir, fileName)

        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }

        val thumbFile = File(snapshotsDir, "thumb_cam_${camera.id}.jpg")
        FileOutputStream(thumbFile).use { out ->
            val targetW = 480
            val scale = (targetW.toFloat() / bitmap.width.coerceAtLeast(1)).coerceAtMost(1f)
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * scale).toInt().coerceAtLeast(1),
                    (bitmap.height * scale).toInt().coerceAtLeast(1),
                    true,
                )
            } else {
                bitmap
            }
            scaled.compress(Bitmap.CompressFormat.JPEG, 78, out)
            if (scaled !== bitmap) scaled.recycle()
        }
        cameraDao.updateLastSeenAndThumb(camera.id, System.currentTimeMillis(), thumbFile.absolutePath)

        if (exportToGallery && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { exportJpegToMediaStore(file, fileName) }
        }

        val entity = MediaItemEntity(
            cameraId = camera.id,
            cameraName = camera.name,
            filePath = file.absolutePath,
            mimeType = "image/jpeg",
            kind = kind,
            width = bitmap.width,
            height = bitmap.height,
            sizeBytes = file.length(),
        )
        val insertedId = mediaDao.insertMedia(entity)
        entity.copy(id = insertedId)
    }

    suspend fun saveThumbnailOnly(cameraId: Long, bitmap: Bitmap) = withContext(Dispatchers.IO) {
        runCatching {
            val thumbFile = File(snapshotsDir, "thumb_cam_$cameraId.jpg")
            FileOutputStream(thumbFile).use { out ->
                val targetW = 480
                val scale = (targetW.toFloat() / bitmap.width.coerceAtLeast(1)).coerceAtMost(1f)
                val scaled = if (scale < 1f) {
                    Bitmap.createScaledBitmap(
                        bitmap,
                        (bitmap.width * scale).toInt().coerceAtLeast(1),
                        (bitmap.height * scale).toInt().coerceAtLeast(1),
                        true,
                    )
                } else {
                    bitmap
                }
                scaled.compress(Bitmap.CompressFormat.JPEG, 75, out)
                if (scaled !== bitmap) scaled.recycle()
            }
            cameraDao.updateLastSeenAndThumb(cameraId, System.currentTimeMillis(), thumbFile.absolutePath)
        }
    }

    private fun exportJpegToMediaStore(sourceFile: File, displayName: String) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/A9Camera")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return
        resolver.openOutputStream(uri)?.use { out ->
            sourceFile.inputStream().use { input -> input.copyTo(out) }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
    }

    suspend fun deleteMedia(item: MediaItemEntity) = withContext(Dispatchers.IO) {
        runCatching { File(item.filePath).delete() }
        mediaDao.deleteMediaById(item.id)
    }

    suspend fun clearAllMedia(items: List<MediaItemEntity>) = withContext(Dispatchers.IO) {
        items.forEach { runCatching { File(it.filePath).delete() } }
        mediaDao.deleteAllMedia()
    }

    fun getShareUri(filePath: String): Uri? {
        val file = File(filePath)
        if (!file.exists()) return null
        return runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull()
    }
}
