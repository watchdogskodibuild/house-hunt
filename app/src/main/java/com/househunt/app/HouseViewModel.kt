package com.househunt.app

import android.app.Application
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
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

class HouseViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = HouseRepository(app)
    val houses: StateFlow<List<House>> = repo.houses

    var loaded by mutableStateOf(false)
        private set

    init {
        viewModelScope.launch {
            repo.load()
            loaded = true
        }
    }

    fun house(id: String): House? = houses.value.firstOrNull { it.id == id }

    fun save(house: House) {
        viewModelScope.launch { repo.upsert(house) }
    }

    fun delete(id: String) {
        viewModelScope.launch { repo.delete(id) }
    }

    fun toggleFavorite(house: House) = save(house.copy(favorite = !house.favorite))

    fun photoFile(name: String): File = File(repo.photoDir, name)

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
