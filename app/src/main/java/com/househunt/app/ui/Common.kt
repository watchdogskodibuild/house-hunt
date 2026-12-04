package com.househunt.app.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.househunt.app.HouseViewModel
import com.househunt.app.data.House
import com.househunt.app.data.HouseStatus
import com.househunt.app.data.PhotoEvents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.NumberFormat

const val CURRENCY = "₪"
const val APK_LINK = "https://github.com/watchdogskodibuild/house-hunt/releases/latest/download/HouseHunt.apk"

fun formatPrice(price: Long?): String =
    if (price == null) "עוד אין מחיר" else "${NumberFormat.getIntegerInstance(java.util.Locale.US).format(price)} $CURRENCY"

/** 2,450,000 -> "2.45M ₪" ; 950,000 -> "950K ₪". For tight spaces like map pins. */
fun shortPrice(price: Long?): String {
    if (price == null) return "?"
    return when {
        price >= 1_000_000 -> String.format(java.util.Locale.US, "%.2f", price / 1_000_000.0).trimEnd('0').trimEnd('.') + "M " + CURRENCY
        price >= 10_000 -> "${price / 1000}K $CURRENCY"
        else -> formatPrice(price)
    }
}

/** Finds coordinates in a Google Maps / Waze link or plain "32.08, 34.81" text. Only places in Israel count. */
fun parseCoordinates(text: String): Pair<Double, Double>? {
    val patterns = listOf(
        Regex("""!3d(-?\d+\.\d+)!4d(-?\d+\.\d+)"""),
        Regex("""[?&](?:q|ll|query|destination|center|daddr)=(-?\d+\.\d+)\s*,\s*(-?\d+\.\d+)"""),
        Regex("""@(-?\d+\.\d+),(-?\d+\.\d+)"""),
        Regex("""^\s*(-?\d{2}\.\d+)\s*,\s*(-?\d{2}\.\d+)\s*$"""),
    )
    for (p in patterns) {
        val m = p.find(text) ?: continue
        val lat = m.groupValues[1].toDoubleOrNull() ?: continue
        val lng = m.groupValues[2].toDoubleOrNull() ?: continue
        if (lat in 29.3..33.5 && lng in 34.2..35.95) return lat to lng
    }
    return null
}

/** The city part of "neighborhood, city" (the last part). */
val House.cityName: String
    get() = city.split(',').map { it.trim() }.lastOrNull { it.isNotEmpty() }.orEmpty()

/** The neighborhood part of "neighborhood, city" (everything before the city). */
val House.neighborhood: String
    get() = city.split(',').map { it.trim() }.filter { it.isNotEmpty() }.dropLast(1).joinToString(", ")

fun Context.openGoogleMaps(h: House) {
    val uri = if (h.lat != null && h.lng != null) {
        Uri.parse("geo:${h.lat},${h.lng}?q=${h.lat},${h.lng}(${Uri.encode(h.displayName)})")
    } else {
        Uri.parse("geo:0,0?q=${Uri.encode(h.fullAddress)}")
    }
    val maps = Intent(Intent.ACTION_VIEW, uri).setPackage("com.google.android.apps.maps")
    try {
        startActivity(maps)
    } catch (e: ActivityNotFoundException) {
        launch(Intent(Intent.ACTION_VIEW, uri), "לא נמצאה אפליקציית מפות")
    }
}

fun Context.openWaze(h: House) {
    val url = if (h.lat != null && h.lng != null) "https://waze.com/ul?ll=${h.lat},${h.lng}&navigate=yes"
    else "https://waze.com/ul?q=${Uri.encode(h.fullAddress)}&navigate=yes"
    launch(Intent(Intent.ACTION_VIEW, Uri.parse(url)), "לא הצלחנו לפתוח את Waze")
}

// ---------- The key tag: the app's signature price label ----------

/** Price shown as a key tag: ink-blue tag with a brass ring hole. */
@Composable
fun KeyTag(price: Long?, modifier: Modifier = Modifier, large: Boolean = false) {
    val height = if (large) 44.dp else 34.dp
    val fontSize: TextUnit = if (large) 22.sp else 17.sp
    Surface(
        modifier = modifier,
        color = Palette.Ink,
        contentColor = Color.White,
        shape = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = height / 2, bottomEnd = height / 2),
        shadowElevation = 3.dp,
    ) {
        Row(
            Modifier.padding(start = 10.dp, end = if (large) 20.dp else 16.dp).height(height),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The ring hole
            Box(
                Modifier
                    .size(if (large) 12.dp else 10.dp)
                    .clip(CircleShape)
                    .background(Palette.Brass)
                    .padding(2.5.dp)
                    .clip(CircleShape)
                    .background(Palette.InkDeep),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                formatPrice(price),
                fontFamily = Rubik,
                fontWeight = FontWeight.Bold,
                fontSize = fontSize,
                letterSpacing = 0.2.sp,
            )
        }
    }
}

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

/** Shows a photo from app storage, decoded off the main thread and cached. Waits for synced photos to arrive. */
@Composable
fun PhotoImage(
    file: File,
    modifier: Modifier = Modifier,
    maxPx: Int = 600,
    contentScale: ContentScale = ContentScale.Crop,
    placeholderColor: Color = MaterialTheme.colorScheme.surfaceVariant,
) {
    val key = "${file.path}@$maxPx"
    val tick = PhotoEvents.tick.intValue
    val image by produceState<ImageBitmap?>(BitmapCache.cache.get(key)?.asImageBitmap(), key, tick) {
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
        } else {
            Icon(
                Icons.Filled.Home,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                modifier = Modifier.size(32.dp),
            )
        }
    }
}

@Composable
fun HousePlaceholder(modifier: Modifier = Modifier) {
    Box(modifier.background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
        Icon(
            Icons.Filled.Home,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f),
            modifier = Modifier.size(48.dp),
        )
    }
}

// ---------- Small parts ----------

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
                contentDescription = if (onChange != null) "$i כוכבים" else null,
                tint = if (filled) Palette.Brass else MaterialTheme.colorScheme.outline,
                modifier = mod,
            )
        }
    }
}

@Composable
fun statusColor(status: HouseStatus): Color = when (status) {
    HouseStatus.INTERESTED -> MaterialTheme.colorScheme.primary
    HouseStatus.VISIT_PLANNED -> Color(0xFF1F7A8C)
    HouseStatus.VISITED -> Color(0xFF6A55A8)
    HouseStatus.OFFER_MADE -> Color(0xFFB8621B)
    HouseStatus.NOT_FOR_ME -> MaterialTheme.colorScheme.outline
}

@Composable
fun StatusPill(status: HouseStatus, modifier: Modifier = Modifier, onPhoto: Boolean = false) {
    val c = statusColor(status)
    Surface(
        modifier = modifier,
        color = if (onPhoto) Color.White.copy(alpha = 0.92f) else c.copy(alpha = 0.14f),
        shape = RoundedCornerShape(50),
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(c))
            Spacer(Modifier.width(6.dp))
            Text(status.label, color = if (onPhoto) Palette.Text else c, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
        }
    }
}

/** A round initial for a person. */
@Composable
fun Avatar(name: String, size: Dp = 32.dp, modifier: Modifier = Modifier) {
    val initial = name.trim().firstOrNull()?.uppercase() ?: "?"
    val colors = listOf(Palette.Ink, Color(0xFF1F7A8C), Color(0xFF6A55A8), Color(0xFFB8621B), Color(0xFF3D6B3A))
    val bg = colors[(name.trim().hashCode() and 0x7fffffff) % colors.size]
    Box(modifier.size(size).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
        Text(initial, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = (size.value * 0.42f).sp)
    }
}

/** Icon + value pair for rooms / size / floor. */
@Composable
fun Fact(icon: ImageVector, value: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(17.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

// ---------- Intents (call, sms, whatsapp, maps, web, share) ----------

private fun Context.launch(intent: Intent, failMessage: String) {
    try {
        startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(this, failMessage, Toast.LENGTH_SHORT).show()
    }
}

fun Context.dial(phone: String) =
    launch(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(phone.trim())}")), "לא נמצאה אפליקציית טלפון")

fun Context.sms(phone: String) =
    launch(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(phone.trim())}")), "לא נמצאה אפליקציית הודעות")

/** WhatsApp needs an international number. Local Israeli numbers (05x…) get the 972 prefix. */
fun Context.whatsapp(phone: String) {
    val trimmed = phone.trim()
    var digits = trimmed.filter { it.isDigit() }
    if (!trimmed.startsWith("+")) {
        if (digits.startsWith("00")) digits = digits.drop(2)
        else if (digits.startsWith("0")) digits = "972" + digits.drop(1)
    }
    launch(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits")), "לא הצלחנו לפתוח את וואטסאפ")
}

fun Context.openMap(address: String) =
    launch(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(address)}")), "לא נמצאה אפליקציית מפות")

fun Context.openLink(link: String) {
    val url = link.trim().let { if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it" }
    launch(Intent(Intent.ACTION_VIEW, Uri.parse(url)), "לא הצלחנו לפתוח את הקישור")
}

fun Context.shareText(subject: String, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    launch(Intent.createChooser(send, subject), "אין אפליקציה לשיתוף")
}

/** Opens the share sheet for a file we created (spreadsheet, backup). */
fun Context.shareFile(uri: Uri, mime: String, title: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, title)
        clipData = ClipData.newRawUri(null, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    launch(Intent.createChooser(send, title), "אין אפליקציה לשיתוף")
}

/** Shares a house's details, optionally with its photos (e.g. into a WhatsApp chat). */
fun Context.shareHouse(house: House, vm: HouseViewModel, withPhotos: Boolean) {
    val text = houseSummary(house)
    val uris = if (withPhotos) house.photos.filter { vm.photoFile(it).exists() }.map { vm.photoShareUri(it) } else emptyList()
    if (uris.isEmpty()) {
        shareText(house.displayName, text)
        return
    }
    val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = "image/jpeg"
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        putExtra(Intent.EXTRA_TEXT, text)
        putExtra(Intent.EXTRA_SUBJECT, house.displayName)
        clipData = ClipData.newRawUri(null, uris.first()).also { clip ->
            uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
        }
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    launch(Intent.createChooser(send, "שיתוף בית"), "אין אפליקציה לשיתוף")
}

fun houseSummary(h: House): String = buildString {
    appendLine("🏠 ${h.displayName}")
    if (h.fullAddress.isNotBlank() && h.fullAddress != h.displayName) appendLine("📍 ${h.fullAddress}")
    appendLine("💰 ${formatPrice(h.price)}")
    val facts = listOfNotNull(
        h.rooms.takeIf { it.isNotBlank() }?.let { "$it חדרים" },
        h.sizeSqm.takeIf { it.isNotBlank() }?.let { "$it מ״ר בנוי" },
        h.landSqm.takeIf { it.isNotBlank() }?.let { "מגרש $it מ״ר" },
        h.floor.takeIf { it.isNotBlank() }?.let { "קומה $it" },
    )
    if (facts.isNotEmpty()) appendLine("📐 ${facts.joinToString(", ")}")
    appendLine("סטטוס: ${h.status.label}" + if (h.rating > 0) ", ${"★".repeat(h.rating)}" else "")
    if (h.ownerName.isNotBlank() || h.ownerPhone.isNotBlank()) {
        appendLine("📞 ${listOf(h.ownerName, h.ownerPhone).filter { it.isNotBlank() }.joinToString(" ")}")
    }
    h.links.forEach { appendLine(it) }
    if (h.notes.isNotBlank()) {
        appendLine()
        appendLine(h.notes)
    }
}.trim()

fun listSummary(houses: List<House>): String = buildString {
    appendLine("ציד הבתים שלנו: ${if (houses.size == 1) "בית אחד" else "${houses.size} בתים"}")
    houses.forEachIndexed { i, h ->
        appendLine()
        append("${i + 1}. ${h.displayName}")
        if (h.fullAddress.isNotBlank() && h.fullAddress != h.displayName) append(", ${h.fullAddress}")
        appendLine()
        val bits = listOfNotNull(
            h.price?.let { formatPrice(it) },
            h.rooms.takeIf { it.isNotBlank() }?.let { "$it חדרים" },
            h.sizeSqm.takeIf { it.isNotBlank() }?.let { "$it מ״ר" },
            h.landSqm.takeIf { it.isNotBlank() }?.let { "מגרש $it מ״ר" },
            h.status.label,
        )
        appendLine("   " + bits.joinToString(", "))
        h.links.firstOrNull()?.let { appendLine("   $it") }
    }
}.trim()
