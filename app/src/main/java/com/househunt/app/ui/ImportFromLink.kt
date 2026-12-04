package com.househunt.app.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.produceState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.json.JSONObject
import org.json.JSONTokener

/** What the extractor found on a listing page. */
data class ListingData(
    val url: String,
    val title: String,
    val price: Long?,
    val rooms: String,
    val size: String,
    val land: String,
    val floor: String,
    val address: String,
    val city: String,
    val ownerName: String,
    val phone: String,
    val description: String,
    val images: List<String>,
    val lat: Double? = null,
    val lng: Double? = null,
    val features: Map<String, String> = emptyMap(),
) {
    val isEmpty: Boolean
        get() = price == null && rooms.isBlank() && size.isBlank() && land.isBlank() && floor.isBlank() && address.isBlank() &&
            city.isBlank() && ownerName.isBlank() && phone.isBlank() && images.isEmpty() && description.isBlank()

    companion object {
        /** [raw] is what WebView.evaluateJavascript hands back: a JSON-encoded string containing JSON. */
        fun fromJsResult(raw: String?): ListingData? = runCatching {
            val str = JSONTokener(raw ?: "null").nextValue() as? String ?: return null
            val o = JSONObject(str)
            val imgs = o.optJSONArray("images")
            ListingData(
                url = o.optString("url"),
                title = o.optString("title").trim(),
                price = if (o.isNull("price")) null else o.optDouble("price", 0.0).toLong().takeIf { it > 0 },
                rooms = o.optString("rooms").trim(),
                size = o.optString("size").trim(),
                land = o.optString("land").trim(),
                floor = o.optString("floor").trim(),
                address = o.optString("address").trim(),
                city = o.optString("city").trim(),
                ownerName = o.optString("ownerName").trim(),
                phone = o.optString("phone").trim(),
                description = o.optString("description").trim(),
                images = if (imgs == null) emptyList() else (0 until imgs.length()).map { imgs.optString(it) }.filter { it.isNotBlank() },
                lat = if (o.isNull("lat")) null else o.optDouble("lat").takeIf { !it.isNaN() },
                lng = if (o.isNull("lng")) null else o.optDouble("lng").takeIf { !it.isNaN() },
                features = o.optJSONObject("features")?.let { f -> f.keys().asSequence().associateWith { f.optString(it) } }.orEmpty(),
            )
        }.getOrNull()
    }
}

fun normalizeUrl(input: String): String? {
    val found = Regex("""https?://\S+""").find(input)?.value
    val candidate = (found ?: input.trim()).trimEnd('.', ',', ')', '"', '\'')
    if (candidate.isBlank() || candidate.contains(' ')) return null
    return if (candidate.startsWith("http://") || candidate.startsWith("https://")) candidate else "https://$candidate"
}

/** Asks for the listing link. */
@Composable
fun ImportUrlPrompt(initial: String, onGo: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    val url = normalizeUrl(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("מילוי מקישור למודעה") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "הדביקו את הקישור למודעה (יד2, מדלן, פייסבוק, אתר של מתווך…). " +
                        "העמוד נפתח בתוך האפליקציה, והיא אוספת את המחיר, החדרים, הגודל, הקומה, הכתובת, איש הקשר והתמונות שאפשר למצוא.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("קישור") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { url?.let(onGo) }, enabled = url != null) { Text("פתיחת העמוד") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("ביטול") } },
    )
}

/** Full-screen browser: shows the listing, then reads the data out of it. */
@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListingImportDialog(url: String, onResult: (ListingData) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val script = remember { context.assets.open("extract.js").bufferedReader().use { it.readText() } }
    var progress by remember { mutableIntStateOf(0) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var pageTitle by remember { mutableStateOf(url) }
    var autoTried by remember { mutableStateOf(false) }

    fun extract(silent: Boolean) {
        val wv = webView ?: return
        busy = true
        wv.evaluateJavascript(script) { raw ->
            busy = false
            val data = ListingData.fromJsResult(raw)
            when {
                data != null && !data.isEmpty && (data.price != null || data.rooms.isNotBlank() || data.images.size >= 2 || data.address.isNotBlank()) ->
                    onResult(data)
                silent -> Unit
                data == null -> message = "לא הצלחנו לקרוא את העמוד. חכו שייטען עד הסוף ונסו שוב."
                data.isEmpty -> message = "עדיין לא נמצאו פרטי מודעה בעמוד. פתחו את המודעה עצמה ונסו שוב."
                else -> onResult(data)
            }
        }
    }

    // Read the page by itself once it has finished loading (sites fill in details a moment later).
    LaunchedEffect(progress) {
        if (progress >= 100 && !autoTried) {
            delay(2500)
            autoTried = true
            extract(silent = true)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                TopAppBar(
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    title = {
                        Column {
                            Text("ייבוא ממודעה", style = MaterialTheme.typography.titleMedium)
                            Text(
                                pageTitle,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "סגירה") }
                    },
                )
                if (progress < 100) {
                    LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                } else {
                    Spacer4()
                }
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                    val scheme = request.url.scheme
                                    // Stay in the browser for web pages; ignore app links like intent:// or market://
                                    return scheme != "http" && scheme != "https"
                                }

                                override fun onPageStarted(view: WebView, pageUrl: String?, favicon: Bitmap?) {
                                    message = null
                                }
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView, newProgress: Int) {
                                    progress = newProgress
                                }

                                override fun onReceivedTitle(view: WebView, title: String?) {
                                    if (!title.isNullOrBlank()) pageTitle = title
                                }
                            }
                            loadUrl(url)
                            webView = this
                        }
                    },
                    onRelease = { it.destroy() },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
                Column(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        message ?: "הפרטים נקראים אוטומטית כשהמודעה נטענת. אם זה לא קורה, לחצו על הכפתור. " +
                            "אם האתר מבקש לאשר שאתם לא רובוט, או שהטלפון מוסתר מאחורי \"הצגת מספר\", לחצו על זה קודם.",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (message != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = { extract(silent = false) },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (busy) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.Download, contentDescription = null)
                            Text("  קריאת הפרטים מהעמוד")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Spacer4() {
    androidx.compose.foundation.layout.Spacer(Modifier.height(4.dp))
}

// ---------- Thumbnails straight from the listing site ----------

private object RemoteThumbs {
    val cache = android.util.LruCache<String, Bitmap>(24 * 1024 * 1024)
}

private fun loadRemoteThumb(url: String, referer: String?): Bitmap? = runCatching {
    val conn = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 15_000
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36")
        if (!referer.isNullOrBlank()) setRequestProperty("Referer", referer)
    }
    try {
        if (conn.responseCode !in 200..299) return@runCatching null
        val bytes = conn.inputStream.use { it.readBytes() }
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 320 && bounds.outHeight / (sample * 2) >= 320) sample *= 2
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
    } finally {
        conn.disconnect()
    }
}.getOrNull()

@Composable
private fun RemoteThumb(url: String, referer: String?, selected: Boolean, index: Int, onClick: () -> Unit) {
    val bitmap by produceState<Bitmap?>(RemoteThumbs.cache.get(url), url) {
        if (value == null) {
            value = withContext(Dispatchers.IO) { loadRemoteThumb(url, referer)?.also { RemoteThumbs.cache.put(url, it) } }
        }
    }
    Box(
        Modifier
            .size(104.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(if (selected) 3.dp else 0.dp, if (selected) Palette.Ink else Color.Transparent, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        val b = bitmap
        if (b != null) {
            Image(b.asImageBitmap(), contentDescription = "תמונה ${index + 1}", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text("${index + 1}", Modifier.align(Alignment.Center), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!selected && b != null) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.45f)))
        Box(
            Modifier
                .align(Alignment.TopStart)
                .padding(6.dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(if (selected) Palette.Ink else Color.White.copy(alpha = 0.9f))
                .border(1.5.dp, if (selected) Palette.Ink else Palette.Muted, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        }
    }
}

/** Shows what was found and lets the user choose how to apply it. */
@Composable
fun ImportReviewDialog(
    data: ListingData,
    quickSave: Boolean,
    onApply: (overwrite: Boolean, images: List<String>, withNotes: Boolean, saveNow: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("import", android.content.Context.MODE_PRIVATE) }
    var overwrite by remember { mutableStateOf(false) }
    // Remember whether the user wants listing descriptions in their notes.
    var withNotes by remember { mutableStateOf(prefs.getBoolean("notes", true)) }
    // Start with just the main photo; tap others to add them.
    val selected = remember { mutableStateListOf<String>().apply { data.images.firstOrNull()?.let { add(it) } } }
    val rows = listOf(
        "שם" to data.title,
        "מחיר" to (data.price?.let { formatPrice(it) } ?: ""),
        "חדרים" to data.rooms,
        "גודל הבית" to data.size.takeIf { it.isNotBlank() }?.let { "$it מ״ר" }.orEmpty(),
        "גודל המגרש" to data.land.takeIf { it.isNotBlank() }?.let { "$it מ״ר" }.orEmpty(),
        "קומה" to data.floor,
        "כתובת" to data.address,
        "עיר" to data.city,
        "איש קשר" to data.ownerName,
        "טלפון" to data.phone,
        "מיקום" to if (data.lat != null) "נמצא מיקום מדויק במודעה" else "",
        "מאפיינים" to data.features.filterValues { it == "yes" }.keys.joinToString(", ") { com.househunt.app.data.Features.label(it) },
    ).filter { it.second.isNotBlank() }

    fun apply(save: Boolean) {
        prefs.edit().putBoolean("notes", withNotes).apply()
        // Keep the listing's order for the chosen photos.
        onApply(overwrite, data.images.filter { it in selected }, withNotes, save)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("מה מצאנו בעמוד") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rows.forEach { (label, value) ->
                    Row {
                        Text("$label: ", fontWeight = FontWeight.SemiBold)
                        Text(value)
                    }
                }

                if (data.images.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                        Text(
                            "תמונות: נבחרו ${selected.size} מתוך ${data.images.size}",
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        if (selected.size < data.images.size) {
                            TextButton(onClick = { selected.clear(); selected.addAll(data.images) }) { Text("הכול") }
                        } else {
                            TextButton(onClick = { selected.clear() }) { Text("ניקוי") }
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(data.images) { i, url ->
                            val on = url in selected
                            RemoteThumb(url, data.url, on, i) { if (on) selected.remove(url) else selected.add(url) }
                        }
                    }
                    Text(
                        "לחצו על תמונה כדי לבחור או לבטל אותה.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (data.description.isNotBlank()) {
                    Row(
                        Modifier.fillMaxWidth().clickable { withNotes = !withNotes },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = withNotes, onCheckedChange = { withNotes = it })
                        Column {
                            Text("להעתיק את תיאור המודעה להערות")
                            Text(
                                data.description.take(90) + if (data.description.length > 90) "…" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                            )
                        }
                    }
                }
                if (!quickSave) {
                    Row(
                        Modifier.fillMaxWidth().clickable { overwrite = !overwrite },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = overwrite, onCheckedChange = { overwrite = it })
                        Text("להחליף את מה שכבר הקלדתי")
                    }
                }
                Text(
                    "כדאי לבדוק את הפרטים אחרי הייבוא. כל אתר בנוי אחרת, וחלק מהפרטים (כמו מספר טלפון מוסתר) עלולים לחסור.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            if (quickSave) {
                Button(onClick = { apply(true) }) { Text("הוספה לרשימה") }
            } else {
                TextButton(onClick = { apply(false) }) { Text("מילוי") }
            }
        },
        dismissButton = {
            if (quickSave) {
                TextButton(onClick = { apply(false) }) { Text("מילוי ועריכה") }
            } else {
                TextButton(onClick = onDismiss) { Text("ביטול") }
            }
        },
    )
}
