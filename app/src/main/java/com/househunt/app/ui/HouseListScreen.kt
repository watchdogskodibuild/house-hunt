package com.househunt.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.househunt.app.HouseViewModel
import com.househunt.app.data.House
import com.househunt.app.data.HouseStatus

private enum class SortOrder(val label: String) {
    NEWEST("Newest first"),
    PRICE_LOW("Price: low to high"),
    PRICE_HIGH("Price: high to low"),
    RATING("Best rated"),
    NAME("Name A–Z"),
}

private const val FILTER_ALL = "ALL"
private const val FILTER_FAV = "FAV"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HouseListScreen(
    vm: HouseViewModel,
    onOpen: (String) -> Unit,
    onAdd: () -> Unit,
) {
    val houses by vm.houses.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(FILTER_ALL) }
    var sort by rememberSaveable { mutableStateOf(SortOrder.NEWEST) }
    var sortMenu by remember { mutableStateOf(false) }

    val shown = remember(houses, query, filter, sort) {
        val q = query.trim().lowercase()
        houses
            .filter { h ->
                when (filter) {
                    FILTER_ALL -> true
                    FILTER_FAV -> h.favorite
                    else -> h.status.name == filter
                }
            }
            .filter { h ->
                q.isEmpty() || listOf(h.title, h.address, h.city, h.ownerName, h.ownerPhone, h.notes)
                    .any { it.lowercase().contains(q) }
            }
            .let { list ->
                when (sort) {
                    SortOrder.NEWEST -> list.sortedByDescending { it.createdAt }
                    SortOrder.PRICE_LOW -> list.sortedWith(compareBy<House, Long?>(nullsLast(naturalOrder<Long>())) { it.price })
                    SortOrder.PRICE_HIGH -> list.sortedWith(compareByDescending<House, Long?>(nullsFirst(naturalOrder<Long>())) { it.price })
                    SortOrder.RATING -> list.sortedByDescending { it.rating }
                    SortOrder.NAME -> list.sortedBy { it.displayName.lowercase() }
                }
            }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("House Hunt", fontWeight = FontWeight.Bold) },
                actions = {
                    Box {
                        IconButton(onClick = { sortMenu = true }) {
                            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Sort")
                        }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            SortOrder.entries.forEach { s ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            s.label,
                                            fontWeight = if (s == sort) FontWeight.Bold else FontWeight.Normal,
                                        )
                                    },
                                    onClick = { sort = s; sortMenu = false },
                                )
                            }
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAdd,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Add house") },
            )
        },
    ) { inner ->
        Column(Modifier.padding(inner).fillMaxSize()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search address, city, owner, notes…") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Clear, contentDescription = "Clear") }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    FilterChip(
                        selected = filter == FILTER_ALL,
                        onClick = { filter = FILTER_ALL },
                        label = { Text("All (${houses.size})") },
                    )
                }
                item {
                    FilterChip(
                        selected = filter == FILTER_FAV,
                        onClick = { filter = FILTER_FAV },
                        label = { Text("Favorites") },
                        leadingIcon = { Icon(Icons.Filled.Favorite, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    )
                }
                items(HouseStatus.entries) { s ->
                    val count = houses.count { it.status == s }
                    FilterChip(
                        selected = filter == s.name,
                        onClick = { filter = s.name },
                        label = { Text("${s.label} ($count)") },
                    )
                }
            }

            if (shown.isEmpty()) {
                EmptyState(hasAny = houses.isNotEmpty(), loaded = vm.loaded)
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(shown, key = { it.id }) { house ->
                        HouseCard(
                            house = house,
                            vm = vm,
                            onClick = { onOpen(house.id) },
                            onFavorite = { vm.toggleFavorite(house) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyState(hasAny: Boolean, loaded: Boolean) {
    if (!loaded) return
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Filled.Home,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(72.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            if (hasAny) "No houses match" else "No houses yet",
            style = MaterialTheme.typography.titleLarge,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            if (hasAny) "Try a different search or filter."
            else "Tap “Add house” to save the first place you're interested in — photos, price, owner, links and notes.",
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun HouseCard(house: House, vm: HouseViewModel, onClick: () -> Unit, onFavorite: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            val thumbMod = Modifier.size(92.dp).clip(RoundedCornerShape(12.dp))
            val first = house.photos.firstOrNull()
            if (first != null) PhotoImage(vm.photoFile(first), thumbMod, maxPx = 300) else HousePlaceholder(thumbMod)

            Spacer(Modifier.width(12.dp))

            Column(Modifier.weight(1f)) {
                Text(
                    house.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (house.fullAddress.isNotBlank() && house.fullAddress != house.displayName) {
                    Text(
                        house.fullAddress,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    formatPrice(house.price),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
                val facts = listOfNotNull(
                    house.rooms.takeIf { it.isNotBlank() }?.let { "$it rooms" },
                    house.sizeSqm.takeIf { it.isNotBlank() }?.let { "$it m²" },
                ).joinToString(" · ")
                if (facts.isNotEmpty()) {
                    Text(facts, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(house.status)
                    Spacer(Modifier.width(8.dp))
                    if (house.rating > 0) RatingStars(house.rating, size = 14.dp)
                }
            }

            IconButton(onClick = onFavorite) {
                Icon(
                    if (house.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = "Favorite",
                    tint = if (house.favorite) Color(0xFFE0245E) else MaterialTheme.colorScheme.outline,
                )
            }
        }
    }
}

@Composable
fun StatusPill(status: HouseStatus) {
    val c = statusColor(status)
    Surface(color = c.copy(alpha = 0.15f), shape = RoundedCornerShape(50)) {
        Text(
            status.label,
            color = c,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}
