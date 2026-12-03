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
import com.househunt.app.data.House
import com.househunt.app.data.HouseRepository
import com.househunt.app.sync.HuntSync
import com.househunt.app.sync.SyncState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

class HouseViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = HouseRepository(app)
    val sync = HuntSync(app, repo, viewModelScope)

    val houses: StateFlow<List<House>> = repo.houses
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
        // Find map positions for houses whose address is new or changed.
        viewModelScope.launch {
            houses.collect { list -> locateMissing(list) }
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
                if (key.isBlank() || key == h.geoKey || !geoTried.add("${h.id}|$key")) continue
                val point = geocode(key) ?: continue
                repo.setLocation(h.id, point.first, point.second, key)?.let { sync.pushLocation(it) }
            }
        } finally {
            locating = false
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun geocode(address: String): Pair<Double, Double>? = withContext(Dispatchers.IO) {
        runCatching {
            val geocoder = Geocoder(getApplication(), Locale("iw", "IL"))
            val hit = geocoder.getFromLocationName("$address, ישראל", 1)?.firstOrNull()
                ?: geocoder.getFromLocationName(address, 1)?.firstOrNull()
            hit?.let { it.latitude to it.longitude }
        }.getOrNull()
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
