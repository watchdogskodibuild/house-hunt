package com.househunt.app.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.househunt.app.data.HouseStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.NumberFormat

const val CURRENCY = "₪"

fun formatPrice(price: Long?): String =
    if (price == null) "No price" else "$CURRENCY${NumberFormat.getIntegerInstance().format(price)}"

// ---------- Images ----------

private object BitmapCache {
    val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8).toInt()) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
}

private fun decodeSampled(file: File, maxPx: Int): Bitmap? {
    if (!file.exists()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    if (bounds.outWidth <= 0) return null
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= maxPx && bounds.outHeight / (sample * 2) >= maxPx) sample *= 2
    return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
}

/** Shows a photo from app storage, decoded off the main thread and cached. */
@Composable
fun PhotoImage(
    file: File,
    modifier: Modifier = Modifier,
    maxPx: Int = 600,
    contentScale: ContentScale = ContentScale.Crop,
    placeholderColor: Color = MaterialTheme.colorScheme.surfaceVariant,
) {
    val key = "${file.path}@$maxPx"
    val image by produceState<ImageBitmap?>(BitmapCache.cache.get(key)?.asImageBitmap(), key) {
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                decodeSampled(file, maxPx)?.also { BitmapCache.cache.put(key, it) }?.asImageBitmap()
            }
        }
    }
    Box(modifier.background(placeholderColor), contentAlignment = Alignment.Center) {
        val img = image
        if (img != null) {
            Image(img, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = contentScale)
        }
    }
}

@Composable
fun HousePlaceholder(modifier: Modifier = Modifier) {
    Box(modifier.background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
        Icon(
            Icons.Filled.Home,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(36.dp),
        )
    }
}

// ---------- Rating ----------

@Composable
fun RatingStars(rating: Int, size: Dp = 16.dp, onChange: ((Int) -> Unit)? = null) {
    Row {
        for (i in 1..5) {
            val filled = i <= rating
            val mod = if (onChange != null) {
                Modifier.size(size).clickable { onChange(if (rating == i) 0 else i) }
            } else {
                Modifier.size(size)
            }
            Icon(
                if (filled) Icons.Filled.Star else Icons.Filled.StarBorder,
                contentDescription = if (onChange != null) "$i stars" else null,
                tint = if (filled) Color(0xFFF5A623) else MaterialTheme.colorScheme.outline,
                modifier = mod,
            )
        }
    }
}

// ---------- Status colours ----------

@Composable
fun statusColor(status: HouseStatus): Color = when (status) {
    HouseStatus.INTERESTED -> MaterialTheme.colorScheme.primary
    HouseStatus.VISIT_PLANNED -> Color(0xFF3B6FD8)
    HouseStatus.VISITED -> Color(0xFF7A4FC2)
    HouseStatus.OFFER_MADE -> Color(0xFFC77700)
    HouseStatus.NOT_FOR_ME -> MaterialTheme.colorScheme.outline
}

// ---------- Intents (call, sms, whatsapp, maps, web) ----------

private fun Context.launch(intent: Intent, failMessage: String) {
    try {
        startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(this, failMessage, Toast.LENGTH_SHORT).show()
    }
}

fun Context.dial(phone: String) =
    launch(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(phone.trim())}")), "No phone app found")

fun Context.sms(phone: String) =
    launch(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(phone.trim())}")), "No messaging app found")

/** WhatsApp needs an international number. Local Israeli numbers (05x…) get the 972 prefix. */
fun Context.whatsapp(phone: String) {
    val trimmed = phone.trim()
    var digits = trimmed.filter { it.isDigit() }
    if (!trimmed.startsWith("+")) {
        if (digits.startsWith("00")) digits = digits.drop(2)
        else if (digits.startsWith("0")) digits = "972" + digits.drop(1)
    }
    launch(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits")), "Couldn't open WhatsApp")
}

fun Context.openMap(address: String) =
    launch(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(address)}")), "No maps app found")

fun Context.openLink(link: String) {
    val url = link.trim().let { if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it" }
    launch(Intent(Intent.ACTION_VIEW, Uri.parse(url)), "Couldn't open link")
}

fun Context.shareText(subject: String, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    launch(Intent.createChooser(send, "Share house"), "Nothing to share with")
}
