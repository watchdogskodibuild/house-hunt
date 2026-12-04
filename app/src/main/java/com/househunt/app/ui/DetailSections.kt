package com.househunt.app.ui

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.provider.CalendarContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.househunt.app.HouseViewModel
import com.househunt.app.data.Costs
import com.househunt.app.data.CostSettings
import com.househunt.app.data.CustomFeature
import com.househunt.app.data.Features
import com.househunt.app.data.House
import com.househunt.app.data.HouseStatus
import com.househunt.app.notify.Notify
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val Green = Color(0xFF2E9D5B)
private val Red = Color(0xFFC0392B)

/** A card with a title, used by all sections of the house page. */
@Composable
fun DetailCard(title: String, action: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = cardColor) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                action?.invoke()
            }
            content()
        }
    }
}

// ---------- 1. Features and visit checklist ----------

/** Tap a chip to cycle: unknown → yes → no → unknown. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FeaturesSection(house: House, vm: HouseViewModel) {
    val custom by vm.custom.collectAsStateWithLifecycle()
    var addTo by remember { mutableStateOf<String?>(null) }
    var toRemove by remember { mutableStateOf<com.househunt.app.data.CustomFeature?>(null) }
    DetailCard("מאפיינים ובדיקות") {
        Text(
            "לחיצה מסמנת ✓ יש, לחיצה נוספת ✗ אין, ושלישית מבטלת. ב־+ מוסיפים משהו משלכם, והוא יופיע בכל הבתים.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FeatureGroup("הנכס", Features.property(custom), house, vm, custom, onAdd = { addTo = CustomFeature.PROPERTY }, onRemove = { toRemove = it })
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        FeatureGroup("מה בדקנו בביקור", Features.checks(custom), house, vm, custom, onAdd = { addTo = CustomFeature.CHECKS }, onRemove = { toRemove = it })
    }
    addTo?.let { group ->
        AddFeatureDialog(
            group = group,
            onAdd = { label, mark ->
                val key = vm.addCustomFeature(label, group)
                // Mark it on this house right away (as "yes" by default).
                if (mark != null) {
                    val current = vm.house(house.id) ?: house
                    vm.save(current.copy(features = current.features + (key to mark)))
                }
                addTo = null
            },
            onDismiss = { addTo = null },
        )
    }
    toRemove?.let { f ->
        AlertDialog(
            onDismissRequest = { toRemove = null },
            title = { Text("להסיר את ״${f.label}״?") },
            text = { Text("האפשרות תוסר מכל הבתים ולכל מי שבחיפוש. אפשר להוסיף אותה שוב בכל זמן.") },
            confirmButton = { TextButton(onClick = { vm.removeCustomFeature(f.key); toRemove = null }) { Text("הסרה", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { toRemove = null }) { Text("ביטול") } },
        )
    }
}

@Composable
private fun AddFeatureDialog(group: String, onAdd: (String, String?) -> Unit, onDismiss: () -> Unit) {
    var label by remember { mutableStateOf("") }
    var mark by remember { mutableStateOf<String?>("yes") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (group == CustomFeature.CHECKS) "בדיקה חדשה לביקור" else "מאפיין חדש") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text(if (group == CustomFeature.CHECKS) "למשל ״אין ריח של עובש בממ״ד״" else "למשל ״יחידת הורים״, ״בריכה״") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("בבית הזה:", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("yes" to "✓ יש", "no" to "✗ אין", null to "לא סימנתי").forEach { (v, t) ->
                        Surface(
                            onClick = { mark = v },
                            shape = RoundedCornerShape(50),
                            color = if (mark == v) Palette.Ink else Color.Transparent,
                            contentColor = if (mark == v) Color.White else MaterialTheme.colorScheme.onSurface,
                            border = BorderStroke(1.dp, if (mark == v) Palette.Ink else MaterialTheme.colorScheme.outlineVariant),
                        ) { Text(t, Modifier.padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.labelLarge) }
                    }
                }
                Text("האפשרות תופיע בכל הבתים, אצל כל מי שבחיפוש.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = { onAdd(label, mark) }, enabled = label.isNotBlank()) { Text("הוספה") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("ביטול") } },
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun FeatureGroup(
    title: String,
    items: List<Pair<String, String>>,
    house: House,
    vm: HouseViewModel,
    custom: List<com.househunt.app.data.CustomFeature>,
    onAdd: () -> Unit,
    onRemove: (com.househunt.app.data.CustomFeature) -> Unit,
) {
    val yes = items.count { house.features[it.first] == "yes" }
    val no = items.count { house.features[it.first] == "no" }
    Text("$title  ($yes ✓, $no ✗)", style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { (key, label) ->
            val v = house.features[key]
            val next = when (v) { null -> "yes"; "yes" -> "no"; else -> null }
            val mine = custom.firstOrNull { it.key == key }
            Surface(
                shape = RoundedCornerShape(50),
                color = when (v) { "yes" -> Green.copy(alpha = 0.14f); "no" -> Red.copy(alpha = 0.10f); else -> Color.Transparent },
                border = BorderStroke(1.dp, when (v) { "yes" -> Green; "no" -> Red.copy(alpha = 0.6f); else -> MaterialTheme.colorScheme.outlineVariant }),
                modifier = Modifier.clip(RoundedCornerShape(50)).combinedClickable(
                    onClick = {
                        val f = house.features.toMutableMap()
                        if (next == null) f.remove(key) else f[key] = next
                        vm.save(house.copy(features = f))
                    },
                    // Our own options can be removed with a long press.
                    onLongClick = { if (mine != null) onRemove(mine) },
                ),
            ) {
                Text(
                    when (v) { "yes" -> "✓ $label"; "no" -> "✗ $label"; else -> label },
                    color = when (v) { "yes" -> Green; "no" -> Red; else -> MaterialTheme.colorScheme.onSurface },
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }
        // "+" adds our own item to this group
        Surface(
            onClick = onAdd,
            shape = RoundedCornerShape(50),
            color = Palette.Ink.copy(alpha = 0.08f),
            contentColor = Palette.Ink,
            border = BorderStroke(1.dp, Palette.Ink.copy(alpha = 0.4f)),
        ) {
            Text("+ הוספה", Modifier.padding(horizontal = 12.dp, vertical = 7.dp), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }
    }
    if (custom.any { c -> items.any { it.first == c.key } }) {
        Text("לחיצה ארוכה על אפשרות שהוספתם מסירה אותה.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---------- 3. Visit + reminder + calendar ----------

private val visitFormat = SimpleDateFormat("EEEE, d בMMMM, HH:mm", Locale("iw", "IL"))

fun formatVisit(at: Long): String = visitFormat.format(Date(at))

@Composable
fun VisitSection(house: House, vm: HouseViewModel) {
    val context = LocalContext.current
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    fun pick() {
        val c = Calendar.getInstance().apply { house.visitAt?.let { timeInMillis = it } }
        DatePickerDialog(context, { _, y, m, d ->
            TimePickerDialog(context, { _, hh, mm ->
                val at = Calendar.getInstance().apply { set(y, m, d, hh, mm, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
                val status = if (house.status == HouseStatus.INTERESTED) HouseStatus.VISIT_PLANNED else house.status
                vm.save(house.copy(visitAt = at, status = status))
                if (Build.VERSION.SDK_INT >= 33 && !Notify.allowed(context)) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
            }, c.get(Calendar.HOUR_OF_DAY).takeIf { house.visitAt != null } ?: 18, c.get(Calendar.MINUTE).takeIf { house.visitAt != null } ?: 0, true).show()
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
    }

    DetailCard("ביקור") {
        val at = house.visitAt
        if (at == null) {
            Text("עוד לא נקבע ביקור.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = { pick() }) {
                Icon(Icons.Filled.Event, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("  קביעת ביקור")
            }
        } else {
            val past = at < System.currentTimeMillis()
            Text(formatVisit(at), style = MaterialTheme.typography.titleMedium)
            Text(
                if (past) "הביקור כבר עבר." else "תקבלו תזכורת שעה לפני.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    val i = Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI)
                        .putExtra(CalendarContract.Events.TITLE, "ביקור: ${house.displayName}")
                        .putExtra(CalendarContract.Events.EVENT_LOCATION, house.fullAddress)
                        .putExtra(CalendarContract.Events.DESCRIPTION, listOf(house.ownerName, house.ownerPhone).filter { it.isNotBlank() }.joinToString(" "))
                        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, at)
                        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, at + 60 * 60 * 1000L)
                    try { context.startActivity(i) } catch (e: ActivityNotFoundException) {
                        Toast.makeText(context, "לא נמצאה אפליקציית יומן", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("הוספה ליומן") }
                TextButton(onClick = { pick() }) { Text("שינוי") }
                TextButton(onClick = { vm.save(house.copy(visitAt = null)) }) { Text("ביטול", color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

// ---------- 4. Costs and mortgage ----------

@Composable
fun CostSection(house: House, vm: HouseViewModel) {
    val settings by vm.cost.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf(false) }
    DetailCard("עלויות ומשכנתא", action = { TextButton(onClick = { editing = true }) { Text("הנחות") } }) {
        val price = house.price
        if (price == null) {
            Text("הוסיפו מחיר כדי לראות כמה הבית יעלה בפועל.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            val b = Costs.breakdown(price, house.renovation, settings)
            CostRow("מחיר", b.price)
            CostRow(if (settings.singleHome) "מס רכישה (דירה יחידה)" else "מס רכישה (דירה נוספת)", b.tax)
            CostRow("עו״ד (${settings.lawyerPct}% + מע״מ)", b.lawyer)
            if (settings.brokerPct > 0) CostRow("תיווך (${settings.brokerPct}% + מע״מ)", b.broker)
            if (b.renovation > 0) CostRow("שיפוץ", b.renovation)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            CostRow("עלות כוללת", b.total, bold = true)
            if (settings.equity > 0) {
                CostRow("משכנתא נדרשת", b.loan)
                Row {
                    Text("החזר חודשי משוער (${settings.years} שנה, ${settings.rate}%)", modifier = Modifier.weight(1f))
                    Text(formatPrice(b.monthly), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
                Text(
                    "מימון ${(b.ltv * 100).toInt()}% מהמחיר" +
                        if (b.equityShort > 0) ". מעל המותר (${(b.maxLtv * 100).toInt()}%): חסר הון עצמי של ${formatPrice(b.equityShort)}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (b.equityShort > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text("הוסיפו את ההון העצמי ב״הנחות״ כדי לחשב משכנתא והחזר חודשי.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                "הערכה בלבד, לפי מדרגות מס הרכישה של ${Costs.BRACKETS_YEAR}. הסכום המדויק נקבע ברשות המסים ובבנק.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (editing) CostSettingsDialog(settings, onSave = { vm.saveCost(it); editing = false }, onDismiss = { editing = false })
}

@Composable
private fun CostRow(label: String, value: Long, bold: Boolean = false) {
    Row {
        Text(label, modifier = Modifier.weight(1f), fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
        Text(formatPrice(value), fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
fun CostSettingsDialog(s: CostSettings, onSave: (CostSettings) -> Unit, onDismiss: () -> Unit) {
    var equity by remember { mutableStateOf(if (s.equity > 0) s.equity.toString() else "") }
    var rate by remember { mutableStateOf(s.rate.toString()) }
    var years by remember { mutableStateOf(s.years.toString()) }
    var lawyer by remember { mutableStateOf(s.lawyerPct.toString()) }
    var broker by remember { mutableStateOf(s.brokerPct.toString()) }
    var single by remember { mutableStateOf(s.singleHome) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("הנחות לחישוב") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("משותף לכל הבתים ולכל מי שבחיפוש.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                NumField(equity, { equity = it.filter(Char::isDigit) }, "הון עצמי (₪)", KeyboardType.Number)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumField(rate, { rate = it }, "ריבית שנתית %", KeyboardType.Decimal, Modifier.weight(1f))
                    NumField(years, { years = it.filter(Char::isDigit) }, "שנים", KeyboardType.Number, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumField(lawyer, { lawyer = it }, "עו״ד %", KeyboardType.Decimal, Modifier.weight(1f))
                    NumField(broker, { broker = it }, "תיווך %", KeyboardType.Decimal, Modifier.weight(1f))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("זו תהיה הדירה היחידה שלנו", modifier = Modifier.weight(1f))
                    Switch(checked = single, onCheckedChange = { single = it })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    CostSettings(
                        equity = equity.toLongOrNull() ?: 0,
                        rate = rate.toDoubleOrNull() ?: s.rate,
                        years = years.toIntOrNull()?.coerceIn(1, 40) ?: s.years,
                        singleHome = single,
                        lawyerPct = lawyer.toDoubleOrNull() ?: s.lawyerPct,
                        brokerPct = broker.toDoubleOrNull() ?: s.brokerPct,
                    ),
                )
            }) { Text("שמירה") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("ביטול") } },
    )
}

@Composable
private fun NumField(value: String, onChange: (String) -> Unit, label: String, type: KeyboardType, modifier: Modifier = Modifier.fillMaxWidth()) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = type),
        modifier = modifier,
    )
}

// ---------- 5. Price history ----------

@Composable
fun PriceHistorySection(house: House, onRecheck: (() -> Unit)?) {
    val points = house.priceHistory
    if (points.size < 2 && onRecheck == null) return
    val df = remember { SimpleDateFormat("d.M.yy", Locale.US) }
    DetailCard(
        "היסטוריית מחיר",
        action = if (onRecheck != null) {
            { TextButton(onClick = onRecheck) { Text("בדיקה במודעה") } }
        } else {
            null
        },
    ) {
        if (points.size < 2) {
            Text("המחיר לא השתנה מאז שהבית נוסף.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            points.asReversed().forEachIndexed { i, p ->
                val prev = points.asReversed().getOrNull(i + 1)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(df.format(Date(p.at)), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(72.dp))
                    Text(formatPrice(p.price), fontWeight = if (i == 0) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
                    if (prev != null) {
                        val diff = p.price - prev.price
                        Icon(
                            if (diff < 0) Icons.Filled.TrendingDown else Icons.Filled.TrendingUp,
                            contentDescription = null,
                            tint = if (diff < 0) Green else Red,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(" ${if (diff < 0) "ירד" else "עלה"} ${formatPrice(kotlin.math.abs(diff))}", color = if (diff < 0) Green else Red, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

// ---------- 6. Distances ----------

@Composable
fun DistancesSection(house: House, vm: HouseViewModel, onPlaces: () -> Unit) {
    val places by vm.places.collectAsStateWithLifecycle()
    DetailCard("מרחקים", action = { TextButton(onClick = onPlaces) { Text(if (places.isEmpty()) "הוספת מקומות" else "עריכה") } }) {
        val lat = house.lat
        val lng = house.lng
        when {
            places.isEmpty() -> Text("הוסיפו מקומות חשובים (עבודה, הורים, בית ספר) כדי לראות כמה הבית רחוק מהם.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            lat == null || lng == null -> Text("צריך מיקום של הבית כדי לחשב מרחקים.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> places.forEach { p ->
                val km = Costs.distanceKm(lat, lng, p.lat, p.lng)
                Row {
                    Text(p.name, modifier = Modifier.weight(1f))
                    Text(formatKm(km), fontWeight = FontWeight.SemiBold)
                }
            }
        }
        if (places.isNotEmpty()) Text("מרחק בקו אווירי.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

fun formatKm(km: Double): String = if (km < 1) "${(km * 1000).toInt()} מ׳" else String.format(Locale.US, "%.1f ק״מ", km)

// ---------- 7. Comments ----------

private val commentTime = SimpleDateFormat("d.M HH:mm", Locale.US)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CommentsSection(house: House, vm: HouseViewModel) {
    val all by vm.comments.collectAsStateWithLifecycle()
    val list = all.filter { it.house == house.id }.sortedBy { it.at }
    var text by remember { mutableStateOf("") }
    var toDelete by remember { mutableStateOf<com.househunt.app.data.Comment?>(null) }
    DetailCard("תגובות${if (list.isNotEmpty()) " (${list.size})" else ""}") {
        if (list.isEmpty()) Text("עוד אין תגובות. כתבו רשמים מהביקור, שאלות או מחשבות.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        list.forEach { c ->
            Row(
                Modifier.fillMaxWidth().combinedClickable(onClick = {}, onLongClick = { if (c.by == vm.userName) toDelete = c }),
                verticalAlignment = Alignment.Top,
            ) {
                Avatar(c.by.ifBlank { "?" }, size = 30.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Row {
                        Text(c.by.ifBlank { "מישהו" }, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                        Text("  ${commentTime.format(Date(c.at))}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                    Text(c.text, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("כתבו תגובה…") },
                modifier = Modifier.weight(1f),
                maxLines = 4,
            )
            IconButton(onClick = { vm.addComment(house.id, text); text = "" }, enabled = text.isNotBlank()) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "שליחה", tint = if (text.isNotBlank()) Palette.Ink else MaterialTheme.colorScheme.outline)
            }
        }
        if (list.any { it.by == vm.userName }) {
            Text("לחיצה ארוכה על תגובה שלכם מוחקת אותה.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    toDelete?.let { c ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("למחוק את התגובה?") },
            text = { Text(c.text) },
            confirmButton = { TextButton(onClick = { vm.deleteComment(c); toDelete = null }) { Text("מחיקה", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("ביטול") } },
        )
    }
}

// ---------- 10. Documents ----------

@Composable
fun DocumentsSection(house: House, vm: HouseViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf<String?>(null) }
    var toRemove by remember { mutableStateOf<com.househunt.app.data.HouseFile?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = "add"
        scope.launch {
            val f = vm.importDoc(uri)
            busy = null
            if (f == null) {
                Toast.makeText(context, "לא הצלחנו לצרף את הקובץ (עד 20MB)", Toast.LENGTH_LONG).show()
            } else {
                val current = vm.house(house.id) ?: house
                vm.save(current.copy(files = current.files + f))
            }
        }
    }
    DetailCard("מסמכים", action = {
        TextButton(onClick = { pick.launch(arrayOf("application/pdf", "image/*", "*/*")) }, enabled = busy == null) { Text("צירוף") }
    }) {
        if (house.files.isEmpty()) {
            Text("נסח טאבו, תוכניות, היתרים, חוזה… עד 20MB לקובץ.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        house.files.forEach { f ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).combinedClickableCompat(
                    onClick = {
                        busy = f.id
                        scope.launch {
                            val ok = vm.ensureDoc(f)
                            busy = null
                            if (!ok) {
                                Toast.makeText(context, "הקובץ עוד לא הגיע מהטלפון השני", Toast.LENGTH_SHORT).show()
                                return@launch
                            }
                            val i = Intent(Intent.ACTION_VIEW).setDataAndType(vm.docShareUri(f), f.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            try { context.startActivity(Intent.createChooser(i, f.name)) } catch (e: ActivityNotFoundException) {
                                Toast.makeText(context, "אין אפליקציה שפותחת את הקובץ", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                ).padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                    if (busy == f.id) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Filled.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(f.name, maxLines = 1)
                    Text(formatSize(f.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { toRemove = f }) { Icon(Icons.Filled.Close, contentDescription = "הסרה", modifier = Modifier.size(18.dp)) }
            }
        }
        if (busy == "add") Text("מצרפים…", style = MaterialTheme.typography.bodySmall)
    }
    toRemove?.let { f ->
        AlertDialog(
            onDismissRequest = { toRemove = null },
            title = { Text("להסיר את המסמך?") },
            text = { Text("״${f.name}״ יוסר אצל כל המשתתפים בחיפוש.") },
            confirmButton = {
                TextButton(onClick = {
                    val current = vm.house(house.id) ?: house
                    vm.save(current.copy(files = current.files.filterNot { it.id == f.id }))
                    toRemove = null
                }) { Text("הסרה", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { toRemove = null }) { Text("ביטול") } },
        )
    }
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> String.format(Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0)
    bytes >= 1024 -> "${bytes / 1024} KB"
    else -> "$bytes B"
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.combinedClickableCompat(onClick: () -> Unit): Modifier = this.combinedClickable(onClick = onClick)
