package com.househunt.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.househunt.app.HouseViewModel
import com.househunt.app.data.Costs
import com.househunt.app.data.Features
import com.househunt.app.data.House

/** Two or three houses side by side. The best value in each row is highlighted. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompareScreen(vm: HouseViewModel, ids: List<String>, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val all by vm.houses.collectAsStateWithLifecycle()
    val places by vm.places.collectAsStateWithLifecycle()
    val cost by vm.cost.collectAsStateWithLifecycle()
    val custom by vm.custom.collectAsStateWithLifecycle()
    val houses = ids.mapNotNull { id -> all.firstOrNull { it.id == id } }
    val colW = if (houses.size >= 3) 150.dp else 190.dp

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("השוואת בתים") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "חזרה") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { inner ->
        if (houses.size < 2) {
            Box(Modifier.padding(inner).fillMaxSize(), contentAlignment = Alignment.Center) { Text("צריך לפחות שני בתים להשוואה.") }
            return@Scaffold
        }
        Column(Modifier.padding(inner).fillMaxSize().verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState()).padding(12.dp)) {
            // Photos + names
            Row {
                Spacer(110)
                houses.forEach { h ->
                    Surface(onClick = { onOpen(h.id) }, color = Color.Transparent, modifier = Modifier.width(colW).padding(horizontal = 4.dp)) {
                        Column {
                            val first = h.photos.firstOrNull()
                            val m = Modifier.fillMaxWidth().height(100.dp).clip(RoundedCornerShape(12.dp))
                            if (first != null) PhotoImage(vm.photoFile(first), m, maxPx = 400) else HousePlaceholder(m)
                            Text(h.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }
            }
            Group("מחיר ועלות")
            NumRow("מחיר", houses, colW, lowerIsBetter = true) { it.price?.toDouble() to formatPrice(it.price) }
            NumRow("מחיר למ״ר בנוי", houses, colW, lowerIsBetter = true) { h ->
                val s = h.sizeSqm.toDoubleOrNull()
                val p = h.price
                if (p != null && s != null && s > 0) (p / s) to formatPrice((p / s).toLong()) else null to "—"
            }
            NumRow("עלות כוללת", houses, colW, lowerIsBetter = true) { h ->
                h.price?.let { Costs.breakdown(it, h.renovation, cost).total.toDouble() } to (h.price?.let { formatPrice(Costs.breakdown(it, h.renovation, cost).total) } ?: "—")
            }
            if (cost.equity > 0) {
                NumRow("החזר חודשי", houses, colW, lowerIsBetter = true) { h ->
                    val m = h.price?.let { Costs.breakdown(it, h.renovation, cost).monthly }
                    m?.toDouble() to (m?.let { formatPrice(it) } ?: "—")
                }
            }
            Group("הבית")
            NumRow("חדרים", houses, colW, lowerIsBetter = false) { it.rooms.toDoubleOrNull() to it.rooms.ifBlank { "—" } }
            NumRow("מ״ר בנוי", houses, colW, lowerIsBetter = false) { it.sizeSqm.toDoubleOrNull() to it.sizeSqm.ifBlank { "—" } }
            NumRow("מגרש מ״ר", houses, colW, lowerIsBetter = false) { it.landSqm.toDoubleOrNull() to it.landSqm.ifBlank { "—" } }
            TextRow("קומה", houses, colW) { it.floor.ifBlank { "—" } }
            TextRow("עיר", houses, colW) { it.city.ifBlank { "—" } }
            TextRow("סטטוס", houses, colW) { it.status.label }
            NumRow("הדירוג שלנו", houses, colW, lowerIsBetter = false) { h -> (if (h.rating > 0) h.rating.toDouble() else null) to (if (h.rating > 0) "★".repeat(h.rating) else "—") }
            if (places.isNotEmpty()) {
                Group("מרחקים")
                places.forEach { p ->
                    NumRow("מ${p.name}", houses, colW, lowerIsBetter = true) { h ->
                        val lat = h.lat
                        val lng = h.lng
                        if (lat != null && lng != null) Costs.distanceKm(lat, lng, p.lat, p.lng).let { it to formatKm(it) } else null to "—"
                    }
                }
            }
            Group("מאפיינים")
            Features.property(custom).forEach { (key, label) ->
                if (houses.any { it.features.containsKey(key) }) TextRow(label, houses, colW, good = { it.features[key] == "yes" }) { featureText(it, key) }
            }
            if (houses.any { h -> Features.checks(custom).any { h.features.containsKey(it.first) } }) {
                Group("מה ראינו בביקור")
                Features.checks(custom).forEach { (key, label) ->
                    if (houses.any { it.features.containsKey(key) }) TextRow(label, houses, colW, good = { it.features[key] == "yes" }) { featureText(it, key) }
                }
            }
        }
    }
}

private fun featureText(h: House, key: String) = when (h.features[key]) { "yes" -> "✓ יש"; "no" -> "✗ אין"; else -> "—" }

@Composable
private fun Spacer(w: Int) = Box(Modifier.width(w.dp))

@Composable
private fun Group(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 18.dp, bottom = 4.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun Label(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(110.dp))

@Composable
private fun Cell(text: String, best: Boolean, width: androidx.compose.ui.unit.Dp) {
    Box(Modifier.width(width).padding(horizontal = 4.dp)) {
        Text(
            text,
            fontWeight = if (best) FontWeight.Bold else FontWeight.Normal,
            color = if (best) Color(0xFF2E9D5B) else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .then(if (best) Modifier.background(Color(0xFF2E9D5B).copy(alpha = 0.10f), RoundedCornerShape(6.dp)) else Modifier)
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

/** A row of numbers where the best one (lowest or highest) is highlighted. */
@Composable
private fun NumRow(label: String, houses: List<House>, w: androidx.compose.ui.unit.Dp, lowerIsBetter: Boolean, value: (House) -> Pair<Double?, String>) {
    val vals = houses.map(value)
    val nums = vals.mapNotNull { it.first }
    val best = if (nums.size >= 2 && nums.distinct().size > 1) (if (lowerIsBetter) nums.min() else nums.max()) else null
    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Label(label)
        vals.forEach { (n, t) -> Cell(t, best != null && n == best, w) }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
}

@Composable
private fun TextRow(label: String, houses: List<House>, w: androidx.compose.ui.unit.Dp, good: (House) -> Boolean = { false }, value: (House) -> String) {
    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Start) {
        Label(label)
        houses.forEach { Cell(value(it), good(it), w) }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
}
