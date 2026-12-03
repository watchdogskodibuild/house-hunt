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
        title = { Text("Fill in from a listing link") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Paste the link to the listing (Yad2, Madlan, Facebook, an agent's site…). " +
                        "The page opens inside the app and House Hunt collects the price, rooms, size, floor, address, contact and photos it can find.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Link") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { url?.let(onGo) }, enabled = url != null) { Text("Open page") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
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
                            Text("Import from listing", style = MaterialTheme.typography.titleMedium)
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
                        IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Close") }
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
                        message ?: "When the listing has loaded, tap the button. If the site asks you to prove you're not a robot, do that first. " +
                            "If the phone number is hidden behind a \"show number\" button, tap it first.",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (message != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = {
                            val wv = webView
                            if (wv != null) {
                            busy = true
                            wv.evaluateJavascript(script) { raw ->
                                busy = false
                                val data = ListingData.fromJsResult(raw)
                                when {
                                    data == null -> message = "Couldn't read this page. Wait for it to finish loading and try again."
                                    data.isEmpty -> message = "No listing details found on this page yet. Open the listing itself and try again."
                                    else -> onResult(data)
                                }
                            }
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (busy) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.Download, contentDescription = null)
                            Text("  Get details from this page")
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
    onApply: (overwrite: Boolean, downloadPhotos: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var overwrite by remember { mutableStateOf(false) }
    var photos by remember { mutableStateOf(true) }
    val rows = listOf(
        "Name" to data.title,
        "Price" to (data.price?.let { formatPrice(it) } ?: ""),
        "Rooms" to data.rooms,
        "Size" to data.size.takeIf { it.isNotBlank() }?.let { "$it m²" }.orEmpty(),
        "Floor" to data.floor,
        "Address" to data.address,
        "City" to data.city,
        "Contact" to data.ownerName,
        "Phone" to data.phone,
        "Description" to data.description.take(140).let { if (data.description.length > 140) "$it…" else it },
    ).filter { it.second.isNotBlank() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Found on the page") },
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
                        Text("Download ${data.images.size} photo(s)")
                    }
                }
                Row(
                    Modifier.fillMaxWidth().clickable { overwrite = !overwrite },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = overwrite, onCheckedChange = { overwrite = it })
                    Text("Replace what I've already typed")
                }
                Text(
                    "Check the values after importing. Websites differ, and some details (like a hidden phone number) may be missing.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = { onApply(overwrite, photos) }) { Text("Fill in") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
