package com.househunt.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.compose.runtime.mutableIntStateOf
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/** Bumped whenever a photo file appears on disk, so images waiting for a download refresh. */
object PhotoEvents {
    val tick = mutableIntStateOf(0)
}

/** A change made on this phone that the sync should send out. */
sealed interface LocalChange {
    data class Saved(val house: House, val removedPhotos: List<String>, val removedFiles: List<HouseFile> = emptyList()) : LocalChange
    data class Deleted(val house: House) : LocalChange
    data class CommentAdded(val comment: Comment) : LocalChange
    data class CommentDeleted(val comment: Comment) : LocalChange
    data class MetaChanged(val places: List<Place>, val cost: CostSettings, val custom: List<CustomFeature>, val at: Long) : LocalChange
}

/**
 * Stores all houses in a JSON file inside the app's private storage,
 * and photos as compressed JPEGs in a private "photos" folder.
 */
class HouseRepository(private val context: Context) {

    private val dataFile = File(context.filesDir, "houses.json")
    val photoDir: File = File(context.filesDir, "photos").apply { mkdirs() }
    val docDir: File = File(context.filesDir, "docs").apply { mkdirs() }
    private val commentsFile = File(context.filesDir, "comments.json")
    private val metaFile = File(context.filesDir, "meta.json")

    private val _comments = MutableStateFlow<List<Comment>>(emptyList())
    val comments: StateFlow<List<Comment>> = _comments.asStateFlow()

    private val _places = MutableStateFlow<List<Place>>(emptyList())
    val places: StateFlow<List<Place>> = _places.asStateFlow()

    private val _cost = MutableStateFlow(CostSettings())
    val cost: StateFlow<CostSettings> = _cost.asStateFlow()

    private val _custom = MutableStateFlow<List<CustomFeature>>(emptyList())
    val custom: StateFlow<List<CustomFeature>> = _custom.asStateFlow()

    /** When places/cost settings last changed, to settle which side wins when syncing. */
    var metaAt: Long = 0L
        private set

    private val _houses = MutableStateFlow<List<House>>(emptyList())
    val houses: StateFlow<List<House>> = _houses.asStateFlow()

    private val mutex = Mutex()

    /** Name written into "added by / edited by". */
    var userName: String = ""

    /** Called after every change made on this phone (not for changes that came from sync). */
    var onLocalChange: ((LocalChange) -> Unit)? = null

    fun find(id: String): House? = _houses.value.firstOrNull { it.id == id }

    suspend fun load() = withContext(Dispatchers.IO) {
        runCatching {
            if (commentsFile.exists()) {
                val a = JSONArray(commentsFile.readText())
                _comments.value = (0 until a.length()).map { Comment.fromJson(a.getJSONObject(it)) }
            }
        }
        runCatching {
            if (metaFile.exists()) {
                val o = org.json.JSONObject(metaFile.readText())
                val a = o.optJSONArray("places") ?: JSONArray()
                _places.value = (0 until a.length()).map { Place.fromJson(a.getJSONObject(it)) }
                _cost.value = CostSettings.fromJson(o.optJSONObject("cost"))
                val c = o.optJSONArray("custom") ?: JSONArray()
                _custom.value = (0 until c.length()).map { CustomFeature.fromJson(c.getJSONObject(it)) }
                metaAt = o.optLong("at")
            }
        }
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

    /** Saves a house edited on this phone. */
    suspend fun upsert(house: House) {
        val change = withContext(Dispatchers.IO) {
            mutex.withLock {
                val old = _houses.value.firstOrNull { it.id == house.id }
                val now = System.currentTimeMillis()
                // Keep a record of every price the house has had.
                val history = when {
                    house.price == null -> house.priceHistory
                    old == null -> house.priceHistory.ifEmpty { listOf(PricePoint(house.price, now)) }
                    old.price != house.price -> {
                        val base = old.priceHistory.ifEmpty { old.price?.let { listOf(PricePoint(it, old.createdAt)) }.orEmpty() }
                        base + PricePoint(house.price, now)
                    }
                    else -> house.priceHistory.ifEmpty { listOf(PricePoint(house.price, old.createdAt)) }
                }
                val updated = house.copy(
                    updatedAt = now,
                    updatedBy = userName,
                    addedBy = house.addedBy.ifBlank { old?.addedBy?.ifBlank { userName } ?: userName },
                    priceHistory = history,
                )
                val removed = old?.photos?.filterNot { it in updated.photos }.orEmpty()
                val removedFiles = old?.files?.filterNot { f -> updated.files.any { it.id == f.id } }.orEmpty()
                write(updated, removed)
                removedFiles.forEach { docFile(it).delete() }
                LocalChange.Saved(updated, removed, removedFiles)
            }
        }
        onLocalChange?.invoke(change)
    }

    /** Applies a house that arrived from the shared hunt, exactly as it is. */
    suspend fun applyRemote(house: House) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val old = _houses.value.firstOrNull { it.id == house.id }
            write(house, old?.photos?.filterNot { it in house.photos }.orEmpty())
        }
    }

    private fun write(house: House, removedPhotos: List<String>) {
        val current = _houses.value
        val list = if (current.any { it.id == house.id }) current.map { if (it.id == house.id) house else it } else current + house
        persist(list)
        removedPhotos.forEach { File(photoDir, it).delete() }
    }

    /** Stores where a house is on the map. Not an edit: who/when edited stays the same. */
    suspend fun setLocation(id: String, lat: Double?, lng: Double?, key: String, source: String): House? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val old = _houses.value.firstOrNull { it.id == id }
            if (old == null) {
                null
            } else {
                val updated = old.copy(lat = lat, lng = lng, geoKey = key, geoSource = source)
                write(updated, emptyList())
                updated
            }
        }
    }

    suspend fun delete(id: String, fromRemote: Boolean = false) {
        val removed = withContext(Dispatchers.IO) {
            mutex.withLock {
                val house = _houses.value.firstOrNull { it.id == id }
                if (house != null) {
                    persist(_houses.value.filterNot { it.id == id })
                    house.photos.forEach { File(photoDir, it).delete() }
                    house.files.forEach { docFile(it).delete() }
                }
                house
            }
        }
        if (removed != null && !fromRemote) onLocalChange?.invoke(LocalChange.Deleted(removed))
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
        val usedDocs = list.flatMap { h -> h.files.map { it.id } }.toSet()
        docDir.listFiles()?.forEach { if (it.name !in usedDocs) it.delete() }
    }

    // ---------- Comments ----------

    suspend fun addComment(houseId: String, text: String) {
        val c = Comment(UUID.randomUUID().toString(), houseId, userName, System.currentTimeMillis(), text.trim())
        withContext(Dispatchers.IO) { mutex.withLock { saveComments(_comments.value + c) } }
        onLocalChange?.invoke(LocalChange.CommentAdded(c))
    }

    suspend fun deleteComment(c: Comment) {
        withContext(Dispatchers.IO) { mutex.withLock { saveComments(_comments.value.filterNot { it.id == c.id }) } }
        onLocalChange?.invoke(LocalChange.CommentDeleted(c))
    }

    /** Comments that came from the shared hunt. */
    suspend fun applyRemoteComments(upserts: List<Comment>, removedIds: Set<String>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val map = _comments.value.associateBy { it.id }.toMutableMap()
            upserts.forEach { map[it.id] = it }
            removedIds.forEach { map.remove(it) }
            saveComments(map.values.sortedBy { it.at })
        }
    }

    private fun saveComments(list: List<Comment>) {
        commentsFile.writeText(JSONArray(list.map { it.toJson() }).toString())
        _comments.value = list
    }

    // ---------- Places + cost settings ----------

    suspend fun setMeta(places: List<Place> = _places.value, cost: CostSettings = _cost.value, custom: List<CustomFeature> = _custom.value) {
        val at = System.currentTimeMillis()
        withContext(Dispatchers.IO) { mutex.withLock { saveMeta(places, cost, custom, at) } }
        onLocalChange?.invoke(LocalChange.MetaChanged(places, cost, custom, at))
    }

    suspend fun applyRemoteMeta(places: List<Place>, cost: CostSettings, custom: List<CustomFeature>, at: Long) = withContext(Dispatchers.IO) {
        mutex.withLock { if (at > metaAt) saveMeta(places, cost, custom, at) }
    }

    private fun saveMeta(places: List<Place>, cost: CostSettings, custom: List<CustomFeature>, at: Long) {
        metaFile.writeText(
            org.json.JSONObject().put("places", JSONArray(places.map { it.toJson() })).put("cost", cost.toJson())
                .put("custom", JSONArray(custom.map { it.toJson() })).put("at", at).toString(),
        )
        _places.value = places
        _cost.value = cost
        _custom.value = custom
        metaAt = at
    }

    // ---------- Documents ----------

    fun docFile(f: HouseFile): File = File(docDir, f.id)

    /** Copies a picked document into private storage. */
    suspend fun importDoc(uri: Uri): HouseFile? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            var name = "מסמך"
            resolver.query(uri, null, null, null, null)?.use { c ->
                val i = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (i >= 0 && c.moveToFirst()) name = c.getString(i) ?: name
            }
            val mime = resolver.getType(uri) ?: "application/octet-stream"
            val f = HouseFile(UUID.randomUUID().toString(), name, mime, 0)
            resolver.openInputStream(uri)?.use { input -> docFile(f).outputStream().use { input.copyTo(it) } } ?: return@runCatching null
            val size = docFile(f).length()
            if (size > MAX_DOC) {
                docFile(f).delete()
                return@runCatching null
            }
            f.copy(size = size)
        }.getOrNull()
    }

    suspend fun saveDocBytes(f: HouseFile, bytes: ByteArray) = withContext(Dispatchers.IO) {
        val tmp = File(docDir, f.id + ".part")
        tmp.writeBytes(bytes)
        tmp.renameTo(docFile(f))
    }

    // ---------- Restore ----------

    suspend fun restoreBackup(uri: Uri): Int {
        val changed = withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(uri)?.use { Backup.unpack(it, context.filesDir) } ?: return@withContext (emptyList<House>() to emptyList<Comment>())
            val read = { name: String -> File(context.filesDir, "restore-$name").let { f -> if (f.exists()) f.readText().also { f.delete() } else null } }
            val houses = read("houses.json")?.let { t -> JSONArray(t).let { a -> (0 until a.length()).map { House.fromJson(a.getJSONObject(it)) } } }.orEmpty()
            val comments = read("comments.json")?.let { t -> JSONArray(t).let { a -> (0 until a.length()).map { Comment.fromJson(a.getJSONObject(it)) } } }.orEmpty()
            val meta = read("meta.json")
            mutex.withLock {
                val changed = houses.filter { h -> val local = _houses.value.firstOrNull { it.id == h.id }; local == null || h.updatedAt > local.updatedAt }
                changed.forEach { write(it, emptyList()) }
                val newComments = comments.filter { c -> _comments.value.none { it.id == c.id } }
                if (newComments.isNotEmpty()) saveComments((_comments.value + newComments).sortedBy { it.at })
                if (meta != null && _places.value.isEmpty() && _custom.value.isEmpty()) {
                    runCatching {
                        val o = org.json.JSONObject(meta)
                        val a = o.optJSONArray("places") ?: JSONArray()
                        val c = o.optJSONArray("custom") ?: JSONArray()
                        saveMeta(
                            (0 until a.length()).map { Place.fromJson(a.getJSONObject(it)) },
                            CostSettings.fromJson(o.optJSONObject("cost")),
                            (0 until c.length()).map { CustomFeature.fromJson(c.getJSONObject(it)) },
                            System.currentTimeMillis(),
                        )
                    }
                }
                changed to newComments
            }
        }
        // Share restored items with the hunt.
        changed.first.forEach { onLocalChange?.invoke(LocalChange.Saved(it, emptyList())) }
        changed.second.forEach { onLocalChange?.invoke(LocalChange.CommentAdded(it)) }
        if (_places.value.isNotEmpty() || _custom.value.isNotEmpty()) onLocalChange?.invoke(LocalChange.MetaChanged(_places.value, _cost.value, _custom.value, metaAt))
        return changed.first.size
    }

    // ---------- Photo files ----------

    fun hasPhoto(name: String): Boolean = File(photoDir, name).let { it.exists() && it.length() > 0 }

    /** JPEG bytes small enough for the shared hunt (under ~900 KB). */
    suspend fun photoBytesForSync(name: String): ByteArray? = withContext(Dispatchers.IO) {
        val file = File(photoDir, name)
        if (!file.exists()) return@withContext null
        val bytes = file.readBytes()
        if (bytes.size <= SYNC_LIMIT) return@withContext bytes
        var bitmap = BitmapFactory.decodeFile(file.path) ?: return@withContext null
        var quality = 75
        var out: ByteArray
        while (true) {
            val bos = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, bos)
            out = bos.toByteArray()
            if (out.size <= SYNC_LIMIT) break
            if (quality > 45) {
                quality -= 15
            } else {
                val smaller = Bitmap.createScaledBitmap(bitmap, bitmap.width * 3 / 4, bitmap.height * 3 / 4, true)
                if (smaller !== bitmap) bitmap.recycle()
                bitmap = smaller
            }
        }
        bitmap.recycle()
        out
    }

    suspend fun savePhotoBytes(name: String, bytes: ByteArray) {
        withContext(Dispatchers.IO) {
            val tmp = File(photoDir, "$name.part")
            tmp.writeBytes(bytes)
            tmp.renameTo(File(photoDir, name))
        }
        withContext(Dispatchers.Main) { PhotoEvents.tick.intValue++ }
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
            FileOutputStream(File(photoDir, name)).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 82, it) }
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
        // 1600px keeps photos sharp on a phone and small enough to share quickly.
        private const val MAX_DIM = 1600
        private const val SYNC_LIMIT = 900_000
        const val MAX_DOC = 20L * 1024 * 1024
    }
}
