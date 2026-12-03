package com.househunt.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/**
 * Stores all houses in a JSON file inside the app's private storage,
 * and photos as compressed JPEGs in a private "photos" folder.
 */
class HouseRepository(private val context: Context) {

    private val dataFile = File(context.filesDir, "houses.json")
    val photoDir: File = File(context.filesDir, "photos").apply { mkdirs() }

    private val _houses = MutableStateFlow<List<House>>(emptyList())
    val houses: StateFlow<List<House>> = _houses.asStateFlow()

    private val mutex = Mutex()

    suspend fun load() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!dataFile.exists()) {
                _houses.value = emptyList()
                return@withLock
            }
            val parsed = runCatching {
                val arr = JSONArray(dataFile.readText())
                (0 until arr.length()).map { House.fromJson(arr.getJSONObject(it)) }
            }
            if (parsed.isSuccess) {
                val list = parsed.getOrThrow()
                _houses.value = list
                deleteUnusedPhotos(list)
            } else {
                // Never silently lose data: keep the unreadable file aside.
                dataFile.copyTo(File(context.filesDir, "houses-unreadable-${System.currentTimeMillis()}.json"), overwrite = true)
                _houses.value = emptyList()
            }
        }
    }

    suspend fun upsert(house: House) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = _houses.value
            val old = current.firstOrNull { it.id == house.id }
            val updated = house.copy(updatedAt = System.currentTimeMillis())
            val list = if (old == null) current + updated else current.map { if (it.id == house.id) updated else it }
            persist(list)
            // Remove photo files that were taken out of this house.
            old?.photos?.filterNot { it in updated.photos }?.forEach { File(photoDir, it).delete() }
        }
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val house = _houses.value.firstOrNull { it.id == id } ?: return@withLock
            persist(_houses.value.filterNot { it.id == id })
            house.photos.forEach { File(photoDir, it).delete() }
        }
    }

    private fun persist(list: List<House>) {
        val json = JSONArray().apply { list.forEach { put(it.toJson()) } }.toString()
        val tmp = File(context.filesDir, "houses.json.tmp")
        tmp.writeText(json)
        if (!tmp.renameTo(dataFile)) {
            dataFile.writeText(json)
            tmp.delete()
        }
        _houses.value = list
    }

    private fun deleteUnusedPhotos(list: List<House>) {
        val used = list.flatMap { it.photos }.toSet()
        photoDir.listFiles()?.forEach { if (it.name !in used) it.delete() }
    }

    /** Copies a picked/taken image into private storage, shrunk and rotated upright. Returns the file name. */
    suspend fun importPhoto(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            var sample = 1
            while (bounds.outWidth / (sample * 2) >= MAX_DIM && bounds.outHeight / (sample * 2) >= MAX_DIM) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            var bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                ?: return@runCatching null

            val orientation = runCatching {
                resolver.openInputStream(uri)?.use {
                    ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                }
            }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
            val degrees = when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }

            val scale = MAX_DIM.toFloat() / maxOf(bitmap.width, bitmap.height)
            val matrix = Matrix()
            if (scale < 1f) matrix.postScale(scale, scale)
            if (degrees != 0f) matrix.postRotate(degrees)
            if (!matrix.isIdentity) {
                val transformed = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                if (transformed !== bitmap) bitmap.recycle()
                bitmap = transformed
            }

            val name = "${UUID.randomUUID()}.jpg"
            FileOutputStream(File(photoDir, name)).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            bitmap.recycle()
            name
        }.getOrNull()
    }

    /** Downloads an image from the web and stores it like a picked photo. Returns the file name. */
    suspend fun importPhotoFromUrl(url: String, userAgent: String, referer: String?, cookies: String?): String? =
        withContext(Dispatchers.IO) {
            val tmp = File(context.cacheDir, "download-${UUID.randomUUID()}")
            try {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", userAgent)
                    setRequestProperty("Accept", "image/avif,image/webp,image/jpeg,image/png,image/*;q=0.8")
                    if (!referer.isNullOrBlank()) setRequestProperty("Referer", referer)
                    if (!cookies.isNullOrBlank()) setRequestProperty("Cookie", cookies)
                }
                try {
                    if (conn.responseCode !in 200..299) return@withContext null
                    conn.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
                } finally {
                    conn.disconnect()
                }
                importPhoto(Uri.fromFile(tmp))
            } catch (e: Exception) {
                null
            } finally {
                tmp.delete()
            }
        }

    companion object {
        private const val MAX_DIM = 1920
    }
}
