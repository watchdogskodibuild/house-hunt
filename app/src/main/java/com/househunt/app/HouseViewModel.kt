package com.househunt.app

import android.app.Application
import android.location.Geocoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebSettings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.househunt.app.data.Backup
import com.househunt.app.data.Comment
import com.househunt.app.data.CostSettings
import com.househunt.app.data.CustomFeature
import com.househunt.app.data.House
import com.househunt.app.data.HouseFile
import com.househunt.app.data.Place
import com.househunt.app.notify.NewItemsWorker
import com.househunt.app.notify.Notify
import com.househunt.app.notify.VisitAlarms
import com.househunt.app.data.HouseRepository
import com.househunt.app.sync.HuntSync
import com.househunt.app.sync.SyncState
import com.househunt.app.ui.cityName
import com.househunt.app.ui.neighborhood
import com.househunt.app.ui.parseCoordinates
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

class HouseViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = HouseRepository(app)
    val sync = HuntSync(app, repo, viewModelScope)

    val houses: StateFlow<List<House>> = repo.houses
    val comments: StateFlow<List<Comment>> = repo.comments
    val places: StateFlow<List<Place>> = repo.places
    val cost: StateFlow<CostSettings> = repo.cost
    val custom: StateFlow<List<CustomFeature>> = repo.custom
    val syncState: StateFlow<SyncState> = sync.state

    var loaded by mutableStateOf(false)
        private set

    var userName by mutableStateOf(sync.userName)
        private set

    init {
        viewModelScope.launch {
            repo.load()
            loaded = true
            sync.start()
        }
        // Find map positions for houses whose address is new or changed; keep visit reminders in step.
        viewModelScope.launch {
            houses.collect { list ->
                VisitAlarms.sync(getApplication(), list)
                locateMissing(list)
            }
        }
        Notify.ensureChannels(app)
        if (sync.state.value.code != null) NewItemsWorker.schedule(app)
        viewModelScope.launch {
            sync.state.collect { if (it.code != null) NewItemsWorker.schedule(getApplication()) }
        }
    }

    private val geoTried = mutableSetOf<String>()
    private var locating = false

    private suspend fun locateMissing(list: List<House>) {
        if (locating || !Geocoder.isPresent()) return
        locating = true
        try {
            for (h in list) {
                val key = h.fullAddress
                // Look up new or changed addresses, and redo positions found by the older, less careful lookup.
                val needed = key.isNotBlank() && (key != h.geoKey || h.geoSource.isBlank())
                if (!needed || !geoTried.add("${h.id}|$key")) continue
                val found = geocode(h) ?: continue
                repo.setLocation(h.id, found.lat, found.lng, key, found.precision)?.let { sync.pushLocation(it) }
            }
        } finally {
            locating = false
        }
    }

    private data class GeoHit(val lat: Double, val lng: Double, val precision: String) {
        val rank get() = when (precision) { "exact" -> 3; "street" -> 2; else -> 1 }
    }

    /**
     * Finds a house on the map. Tries "street, city" first (the neighborhood often confuses the lookup),
     * then adds the neighborhood, then falls back to the neighborhood or city. Results are limited to Israel
     * and graded: exact (house number matched), street, or approx (area only).
     */
    @Suppress("DEPRECATION")
    private suspend fun geocode(h: House): GeoHit? = withContext(Dispatchers.IO) {
        runCatching {
            val geocoder = Geocoder(getApplication(), Locale("iw", "IL"))
            val street = h.address.trim()
            val city = h.cityName
            val hood = h.neighborhood
            val queries = listOfNotNull(
                if (street.isNotBlank() && city.isNotBlank()) "$street, $city" else null,
                if (street.isNotBlank() && hood.isNotBlank() && city.isNotBlank()) "$street, $hood, $city" else null,
                if (street.isNotBlank() && city.isBlank()) street else null,
                if (hood.isNotBlank() && city.isNotBlank()) "$hood, $city" else null,
                city.ifBlank { null },
            ).distinct()
            val houseNo = Regex("""\d+""").find(street)?.value
            var best: GeoHit? = null
            for (q in queries) {
                val results = geocoder.getFromLocationName(q, 5, 29.4, 34.2, 33.4, 35.95).orEmpty()
                for (a in results) {
                    // Skip results in another town with a street of the same name.
                    val locality = a.locality.orEmpty()
                    if (city.isNotBlank() && locality.isNotBlank() && !locality.contains(city) && !city.contains(locality)) continue
                    val precision = when {
                        a.thoroughfare != null && houseNo != null && (a.subThoroughfare == houseNo || a.featureName == houseNo) -> "exact"
                        a.thoroughfare != null && street.isNotBlank() -> "street"
                        else -> "approx"
                    }
                    val hit = GeoHit(a.latitude, a.longitude, precision)
                    if (best == null || hit.rank > best.rank) best = hit
                    if (precision == "exact") return@runCatching hit
                }
                if (best != null && best.rank >= 2) break
            }
            best
        }.getOrNull()
    }

    // ---------- Comments ----------

    fun addComment(houseId: String, text: String) {
        if (text.isBlank()) return
        viewModelScope.launch { repo.addComment(houseId, text) }
    }

    fun deleteComment(c: Comment) {
        viewModelScope.launch { repo.deleteComment(c) }
    }

    // ---------- Places and cost assumptions ----------

    fun savePlaces(list: List<Place>) {
        viewModelScope.launch { repo.setMeta(places = list) }
    }

    fun saveCost(c: CostSettings) {
        viewModelScope.launch { repo.setMeta(cost = c) }
    }

    /** Adds our own feature/check; it shows as an option on every house. Returns its key. */
    fun addCustomFeature(label: String, group: String): String {
        val existing = (com.househunt.app.data.Features.all.map { it.first to it.second } + repo.custom.value.map { it.key to it.label })
            .firstOrNull { it.second.trim() == label.trim() }
        if (existing != null) return existing.first
        val f = CustomFeature("c_" + java.util.UUID.randomUUID().toString().take(8), label.trim(), group)
        viewModelScope.launch { repo.setMeta(custom = repo.custom.value + f) }
        return f.key
    }

    /** Removes one of our own options from the list (houses keep their marks, they're just hidden). */
    fun removeCustomFeature(key: String) {
        viewModelScope.launch { repo.setMeta(custom = repo.custom.value.filterNot { it.key == key }) }
    }

    /** Finds an address for a new place. */
    @Suppress("DEPRECATION")
    suspend fun findAddress(text: String): Pair<Double, Double>? = withContext(Dispatchers.IO) {
        parseCoordinates(text)?.let { return@withContext it }
        if (!Geocoder.isPresent()) return@withContext null
        runCatching {
            Geocoder(getApplication(), Locale("iw", "IL")).getFromLocationName(text, 1, 29.4, 34.2, 33.4, 35.95)
                ?.firstOrNull()?.let { it.latitude to it.longitude }
        }.getOrNull()
    }

    // ---------- Documents ----------

    fun docFile(f: HouseFile): File = repo.docFile(f)

    suspend fun importDoc(uri: Uri): HouseFile? = repo.importDoc(uri)

    /** Makes sure the document is on this phone (downloading it if a partner attached it). */
    suspend fun ensureDoc(f: HouseFile): Boolean = repo.docFile(f).exists() || sync.downloadDoc(f)

    fun docShareUri(f: HouseFile): Uri {
        val app = getApplication<Application>()
        return FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", repo.docFile(f))
    }

    // ---------- Export and backup ----------

    /** A spreadsheet of all houses (opens in Excel / Google Sheets). */
    suspend fun exportCsv(): Uri = withContext(Dispatchers.IO) {
        val app = getApplication<Application>()
        val dir = File(app.cacheDir, "exports").apply { mkdirs() }
        val f = File(dir, "House-Hunt.csv")
        f.writeText("\uFEFF" + Backup.csv(houses.value, places.value, custom.value), Charsets.UTF_8)
        FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", f)
    }

    /** One file with everything: houses, photos, documents, comments, places. */
    suspend fun exportBackup(): Uri = withContext(Dispatchers.IO) {
        val app = getApplication<Application>()
        val dir = File(app.cacheDir, "exports").apply { mkdirs() }
        val date = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date())
        val f = File(dir, "House-Hunt-backup-$date.zip")
        Backup.write(app.filesDir, f)
        FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", f)
    }

    /** Adds what's in a backup file. Nothing here is removed; newer versions win. Returns how many houses were added or updated. */
    suspend fun restoreBackup(uri: Uri): Int = repo.restoreBackup(uri)

    /** Saves a position the user picked by hand. It stays until the address changes. */
    fun setManualLocation(house: House, lat: Double, lng: Double) {
        viewModelScope.launch {
            repo.setLocation(house.id, lat, lng, house.fullAddress, "manual")?.let { sync.pushLocation(it) }
        }
    }

    /**
     * Reads a position from a Google Maps link or "lat, lng" text.
     * Short links (maps.app.goo.gl) are followed to the full address first.
     */
    suspend fun resolveMapsLink(text: String): Pair<Double, Double>? = withContext(Dispatchers.IO) {
        parseCoordinates(text)?.let { return@withContext it }
        var url = Regex("""https?://\S+""").find(text)?.value ?: return@withContext null
        repeat(6) {
            val next = runCatching {
                val conn = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) Mobile")
                }
                try {
                    conn.responseCode
                    conn.getHeaderField("Location")
                } finally {
                    conn.disconnect()
                }
            }.getOrNull() ?: return@withContext null
            url = java.net.URL(java.net.URL(url), next).toString()
            parseCoordinates(java.net.URLDecoder.decode(url, "UTF-8"))?.let { return@withContext it }
        }
        null
    }

    fun updateUserName(name: String) {
        sync.userName = name
        userName = name.trim()
    }

    fun house(id: String): House? = repo.find(id)

    fun save(house: House) {
        viewModelScope.launch { repo.upsert(house) }
    }

    fun delete(id: String) {
        viewModelScope.launch { repo.delete(id) }
    }

    fun toggleFavorite(house: House) = save(house.copy(favorite = !house.favorite))

    fun photoFile(name: String): File = File(repo.photoDir, name)

    /** A content:// link other apps can read, for sharing a photo. */
    fun photoShareUri(name: String): Uri {
        val app = getApplication<Application>()
        return FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", photoFile(name))
    }

    suspend fun importPhoto(uri: Uri): String? = repo.importPhoto(uri)

    suspend fun importPhotoFromUrl(url: String, pageUrl: String?): String? {
        val app = getApplication<Application>()
        val ua = runCatching { WebSettings.getDefaultUserAgent(app) }.getOrDefault("Mozilla/5.0 (Linux; Android) Mobile")
        val cookies = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
        return repo.importPhotoFromUrl(url, ua, pageUrl, cookies)
    }

    /** A temporary file the camera app can write into. */
    fun newCameraUri(): Uri {
        val app = getApplication<Application>()
        val dir = File(app.cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "capture-${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
    }

    fun clearCameraTemp() {
        File(getApplication<Application>().cacheDir, "camera").listFiles()?.forEach { it.delete() }
    }
}
