package com.househunt.app.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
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
    val floor: String,
    val address: String,
    val city: String,
    val ownerName: String,
    val phone: String,
    val description: String,
    val images: List<String>,
) {
    val isEmpty: Boolean
        get() = price == null && rooms.isBlank() && size.isBlank() && floor.isBlank() && address.isBlank() &&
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
                floor = o.optString("floor").trim(),
                address = o.optString("address").trim(),
                city = o.optString("city").trim(),
                ownerName = o.optString("ownerName").trim(),
                phone = o.optString("phone").trim(),
                description = o.optString("description").trim(),
                images = if (imgs == null) emptyList() else (0 until imgs.length()).map { imgs.optString(it) }.filter { it.isNotBlank() },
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

/** Shows what was found and lets the user choose how to apply it. */
@Composable
fun ImportReviewDialog(
    data: ListingData,
    quickSave: Boolean,
    onApply: (overwrite: Boolean, downloadPhotos: Boolean, saveNow: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var overwrite by remember { mutableStateOf(false) }
    var photos by remember { mutableStateOf(true) }
    val rows = listOf(
        "שם" to data.title,
        "מחיר" to (data.price?.let { formatPrice(it) } ?: ""),
        "חדרים" to data.rooms,
        "גודל" to data.size.takeIf { it.isNotBlank() }?.let { "$it מ״ר" }.orEmpty(),
        "קומה" to data.floor,
        "כתובת" to data.address,
        "עיר" to data.city,
        "איש קשר" to data.ownerName,
        "טלפון" to data.phone,
        "תיאור" to data.description.take(140).let { if (data.description.length > 140) "$it…" else it },
    ).filter { it.second.isNotBlank() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("מה מצאנו בעמוד") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                rows.forEach { (label, value) ->
                    Row {
                        Text("$label: ", fontWeight = FontWeight.SemiBold)
                        Text(value)
                    }
                }
                if (data.images.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().clickable { photos = !photos },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = photos, onCheckedChange = { photos = it })
                        Text("להוריד ${data.images.size} תמונות")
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
                Button(onClick = { onApply(overwrite, photos, true) }) { Text("הוספה לרשימה") }
            } else {
                TextButton(onClick = { onApply(overwrite, photos, false) }) { Text("מילוי") }
            }
        },
        dismissButton = {
            if (quickSave) {
                TextButton(onClick = { onApply(overwrite, photos, false) }) { Text("מילוי ועריכה") }
            } else {
                TextButton(onClick = onDismiss) { Text("ביטול") }
            }
        },
    )
}
