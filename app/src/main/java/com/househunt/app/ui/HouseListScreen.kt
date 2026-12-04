package com.househunt.app.ui

import androidx.compose.foundation.BorderStroke
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberCoroutineScope
import com.househunt.app.data.Costs
import kotlinx.coroutines.launch
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.res.painterResource
import com.househunt.app.R
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bed
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SquareFoot
import androidx.compose.material.icons.filled.Stairs
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.househunt.app.HouseViewModel
import com.househunt.app.data.House
import com.househunt.app.data.HouseStatus
import com.househunt.app.sync.SyncStatus

private enum class SortOrder(val label: String) {
    NEWEST("החדשות קודם"),
    PRICE_LOW("המחיר הנמוך"),
    PRICE_HIGH("המחיר הגבוה"),
    RATING("הדירוג הגבוה"),
    NAME("שם"),
    DISTANCE("הכי קרוב למקום שלנו"),
}

private const val FILTER_ALL = "ALL"
private const val FILTER_FAV = "FAV"

@Composable
fun HouseListScreen(
    vm: HouseViewModel,
    onOpen: (String) -> Unit,
    onAdd: () -> Unit,
    onHunt: () -> Unit,
    onPlaces: () -> Unit = {},
    onCompare: (List<String>) -> Unit = {},
) {
    val houses by vm.houses.collectAsStateWithLifecycle()
    val sync by vm.syncState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(FILTER_ALL) }
    var sort by rememberSaveable { mutableStateOf(SortOrder.NEWEST) }
    var sortMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var cityFilter by rememberSaveable { mutableStateOf("") }
    var hoodFilter by rememberSaveable { mutableStateOf("") }
    var mapMode by rememberSaveable { mutableStateOf(false) }
    val places by vm.places.collectAsStateWithLifecycle()
    val custom by vm.custom.collectAsStateWithLifecycle()
    // Extra filters: required features (comma separated keys) and max distance from one of our places.
    var featureFilter by rememberSaveable { mutableStateOf("") }
    var distPlaceId by rememberSaveable { mutableStateOf("") }
    var distMax by rememberSaveable { mutableStateOf(0) }
    var filtersOpen by remember { mutableStateOf(false) }
    var compareMode by rememberSaveable { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<String>() }
    val scope = rememberCoroutineScope()
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val n = runCatching { vm.restoreBackup(uri) }.getOrElse { -1 }
            Toast.makeText(
                context,
                if (n < 0) "לא הצלחנו לקרוא את קובץ הגיבוי" else if (n == 0) "הכול כבר היה כאן, לא נוסף שום דבר" else "שוחזרו $n בתים",
                Toast.LENGTH_LONG,
            ).show()
        }
    }
    val requiredFeatures = featureFilter.split(',').filter { it.isNotBlank() }
    val distPlace = places.firstOrNull { it.id == distPlaceId } ?: places.firstOrNull()
    fun distanceTo(h: House, p: com.househunt.app.data.Place?): Double? {
        val lat = h.lat
        val lng = h.lng
        return if (p == null || lat == null || lng == null) null else Costs.distanceKm(lat, lng, p.lat, p.lng)
    }

    // Cities and neighborhoods that appear in the list, most common first.
    val cities = remember(houses) {
        houses.map { it.cityName }.filter { it.isNotBlank() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
    }
    val hoods = remember(houses, cityFilter) {
        houses.filter { it.cityName == cityFilter }.map { it.neighborhood }.filter { it.isNotBlank() }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
    }

    val shown = remember(houses, query, filter, sort, cityFilter, hoodFilter, featureFilter, distPlace, distMax) {
        val q = query.trim().lowercase()
        houses
            .filter { h ->
                // "Not for us" houses live in the archive and only show when it's selected.
                when (filter) {
                    FILTER_ALL -> h.status != HouseStatus.NOT_FOR_ME
                    FILTER_FAV -> h.favorite && h.status != HouseStatus.NOT_FOR_ME
                    else -> h.status.name == filter
                }
            }
            .filter { h -> requiredFeatures.all { h.has(it) } }
            .filter { h -> distMax <= 0 || (distanceTo(h, distPlace)?.let { it <= distMax } ?: false) }
            .filter { h -> cityFilter.isEmpty() || h.cityName == cityFilter }
            .filter { h -> hoodFilter.isEmpty() || h.neighborhood == hoodFilter }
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
                    SortOrder.DISTANCE -> list.sortedBy { distanceTo(it, distPlace) ?: Double.MAX_VALUE }
                }
            }
    }

    // Header, search and filters are shared by the list and the map view.
    val top: @Composable () -> Unit = {
                Column(Modifier.statusBarsPadding().padding(start = 20.dp, end = 8.dp, top = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // The Halloween "hunt" mark, same artwork as the launcher icon.
                        Box(
                            Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF24123A)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painterResource(R.drawable.ic_launcher_foreground),
                                contentDescription = null,
                                modifier = Modifier.requiredSize(70.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("House Hunt", style = MaterialTheme.typography.headlineLarge)
                            Text(
                                huntLine(houses.size, sync.status, sync.members, vm.userName),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        HuntButton(sync.status, sync.members, onHunt)
                        Box {
                            IconButton(onClick = { moreMenu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "עוד") }
                            DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text("שיתוף הרשימה") },
                                    leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                                    enabled = shown.isNotEmpty(),
                                    onClick = {
                                        moreMenu = false
                                        context.shareText("ציד הבתים שלנו", listSummary(shown))
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("השוואת בתים") },
                                    leadingIcon = { Icon(Icons.Filled.CompareArrows, contentDescription = null) },
                                    onClick = { moreMenu = false; compareMode = true; selected.clear() },
                                )
                                DropdownMenuItem(
                                    text = { Text("המקומות שלנו") },
                                    leadingIcon = { Icon(Icons.Filled.Place, contentDescription = null) },
                                    onClick = { moreMenu = false; onPlaces() },
                                )
                                DropdownMenuItem(
                                    text = { Text("ייצוא לאקסל") },
                                    leadingIcon = { Icon(Icons.Filled.TableChart, contentDescription = null) },
                                    onClick = {
                                        moreMenu = false
                                        scope.launch { context.shareFile(vm.exportCsv(), "text/csv", "House Hunt - טבלה") }
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("גיבוי מלא") },
                                    leadingIcon = { Icon(Icons.Filled.Backup, contentDescription = null) },
                                    onClick = {
                                        moreMenu = false
                                        Toast.makeText(context, "מכינים את קובץ הגיבוי…", Toast.LENGTH_SHORT).show()
                                        scope.launch { context.shareFile(vm.exportBackup(), "application/zip", "House Hunt - גיבוי") }
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("שחזור מגיבוי") },
                                    leadingIcon = { Icon(Icons.Filled.Restore, contentDescription = null) },
                                    onClick = { moreMenu = false; restore.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
                                )
                                DropdownMenuItem(
                                    text = { Text("מחפשים ביחד") },
                                    leadingIcon = { Icon(Icons.Filled.PersonAdd, contentDescription = null) },
                                    onClick = { moreMenu = false; onHunt() },
                                )
                            }
                        }
                    }
                }
                }
    val searchRow: @Composable () -> Unit = {
                Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    SearchField(query, { query = it }, Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        onClick = { mapMode = !mapMode },
                        shape = CircleShape,
                        color = if (mapMode) Palette.Ink else cardColor,
                        contentColor = if (mapMode) Color.White else MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(1.dp, if (mapMode) Palette.Ink else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.size(48.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                if (mapMode) Icons.AutoMirrored.Filled.List else Icons.Filled.Map,
                                contentDescription = if (mapMode) "תצוגת רשימה" else "תצוגת מפה",
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Box {
                        Surface(
                            onClick = { sortMenu = true },
                            shape = CircleShape,
                            color = cardColor,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.size(48.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "מיון: ${sort.label}")
                            }
                        }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            SortOrder.entries.forEach { s ->
                                DropdownMenuItem(
                                    text = { Text(s.label, fontWeight = if (s == sort) FontWeight.Bold else FontWeight.Normal) },
                                    onClick = { sort = s; sortMenu = false },
                                )
                            }
                        }
                    }
                }
                }
    val filterRows: @Composable () -> Unit = {
        Column {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item { Chip("הכול", houses.size, filter == FILTER_ALL) { filter = FILTER_ALL } }
                    item {
                        Chip("מועדפים", houses.count { it.favorite }, filter == FILTER_FAV, icon = true) { filter = FILTER_FAV }
                    }
                    items(HouseStatus.entries.filter { s -> s != HouseStatus.NOT_FOR_ME && (houses.any { it.status == s } || filter == s.name) }) { s ->
                        Chip(s.label, houses.count { it.status == s }, filter == s.name) { filter = s.name }
                    }
                    item {
                        val active = requiredFeatures.size + if (distMax > 0) 1 else 0
                        FilterChip(
                            selected = active > 0,
                            onClick = { filtersOpen = true },
                            label = { Text(if (active > 0) "סינון ($active)" else "סינון") },
                            leadingIcon = { Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            shape = RoundedCornerShape(50),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = cardColor,
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                        )
                    }
                    val archived = houses.count { it.status == HouseStatus.NOT_FOR_ME }
                    if (archived > 0 || filter == HouseStatus.NOT_FOR_ME.name) {
                        item { Chip("ארכיון", archived, filter == HouseStatus.NOT_FOR_ME.name) { filter = HouseStatus.NOT_FOR_ME.name } }
                    }
                }
            
                if (cities.size >= 2 || cityFilter.isNotEmpty()) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 8.dp),
                    ) {
                        item {
                            PlaceChip("כל הערים", cityFilter.isEmpty()) { cityFilter = ""; hoodFilter = "" }
                        }
                        items(cities, key = { it.key }) { (name, count) ->
                            PlaceChip("$name  $count", cityFilter == name) {
                                if (cityFilter == name) {
                                    cityFilter = ""
                                } else {
                                    cityFilter = name
                                }
                                hoodFilter = ""
                            }
                        }
                    }
                }
                if (cityFilter.isNotEmpty() && hoods.size >= 2) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 8.dp),
                    ) {
                        item { PlaceChip("כל השכונות", hoodFilter.isEmpty(), small = true) { hoodFilter = "" } }
                        items(hoods, key = { it.key }) { (name, count) ->
                            PlaceChip("$name  $count", hoodFilter == name, small = true) { hoodFilter = if (hoodFilter == name) "" else name }
                        }
                    }
                }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (compareMode) {
                Surface(color = cardColor, shadowElevation = 8.dp) {
                    Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (selected.isEmpty()) "בחרו 2 או 3 בתים להשוואה" else "נבחרו ${selected.size} מתוך 3",
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { compareMode = false; selected.clear() }) { Text("ביטול") }
                        Surface(
                            onClick = { if (selected.size >= 2) { onCompare(selected.toList()); compareMode = false } },
                            shape = RoundedCornerShape(50),
                            color = if (selected.size >= 2) Palette.Ink else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (selected.size >= 2) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        ) { Text("השוואה", Modifier.padding(horizontal = 20.dp, vertical = 10.dp), fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
        },
        floatingActionButton = {
            if (!compareMode) ExtendedFloatingActionButton(
                onClick = onAdd,
                containerColor = Palette.Ink,
                contentColor = Color.White,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("הוספת בית", fontWeight = FontWeight.SemiBold) },
            )
        },
    ) { inner ->
        if (mapMode) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                top()
                searchRow()
                filterRows()
                val missing = shown.count { it.lat == null || it.lng == null }
                if (missing > 0) {
                    Text(
                        if (missing == 1) "בית אחד עוד בלי מיקום על המפה (צריך כתובת)" else "$missing בתים עוד בלי מיקום על המפה (צריך כתובת)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                }
                HousesMap(
                    shown,
                    extraPins = places,
                    modifier = Modifier
                        .padding(start = 16.dp, end = 16.dp, bottom = inner.calculateBottomPadding() + 16.dp)
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(MaterialTheme.shapes.large),
                    onOpen = onOpen,
                )
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = inner.calculateBottomPadding() + 96.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item { top() }
                item { searchRow() }
                item { filterRows() }
                val now = System.currentTimeMillis()
                val upcoming = houses.filter { it.visitAt != null && it.visitAt > now - 2 * 3600_000 && it.visitAt < now + 21L * 86_400_000 }
                    .sortedBy { it.visitAt }
                if (upcoming.isNotEmpty() && !compareMode) {
                    item { UpcomingVisits(upcoming, onOpen) }
                }
                if (shown.isEmpty()) {
                    item { EmptyState(hasAny = houses.isNotEmpty(), loaded = vm.loaded, onAdd = onAdd) }
                } else {
                    items(shown, key = { it.id }) { house ->
                        val d = distanceTo(house, distPlace)
                        HouseCard(
                            house = house,
                            vm = vm,
                            onClick = {
                                if (compareMode) {
                                    if (house.id in selected) selected.remove(house.id)
                                    else if (selected.size < 3) selected.add(house.id)
                                    else Toast.makeText(context, "אפשר להשוות עד 3 בתים", Toast.LENGTH_SHORT).show()
                                } else {
                                    onOpen(house.id)
                                }
                            },
                            onFavorite = { vm.toggleFavorite(house) },
                            modifier = Modifier.padding(horizontal = 16.dp),
                            distance = if (d != null && distPlace != null) "${formatKm(d)} מ${distPlace.name}" else null,
                            selected = if (compareMode) house.id in selected else null,
                        )
                    }
                }
            }
        }
    }

    if (filtersOpen) {
        FiltersDialog(
            required = requiredFeatures,
            options = com.househunt.app.data.Features.property(custom) + com.househunt.app.data.Features.checks(custom),
            places = places,
            placeId = distPlaceId,
            maxKm = distMax,
            onApply = { f, pid, km ->
                featureFilter = f.joinToString(",")
                distPlaceId = pid
                distMax = km
                filtersOpen = false
            },
            onPlaces = { filtersOpen = false; onPlaces() },
            onDismiss = { filtersOpen = false },
        )
    }
}

@Composable
private fun UpcomingVisits(list: List<House>, onOpen: (String) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        Text("ביקורים קרובים", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(list, key = { it.id }) { h ->
                Surface(onClick = { onOpen(h.id) }, shape = MaterialTheme.shapes.medium, color = Palette.Ink, contentColor = Color.White) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp).width(200.dp)) {
                        Text(formatVisit(h.visitAt ?: 0L), style = MaterialTheme.typography.labelLarge, color = Palette.BrassSoft)
                        Text(h.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (h.fullAddress.isNotBlank()) {
                            Text(h.fullAddress, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FiltersDialog(
    required: List<String>,
    options: List<Pair<String, String>>,
    places: List<com.househunt.app.data.Place>,
    placeId: String,
    maxKm: Int,
    onApply: (List<String>, String, Int) -> Unit,
    onPlaces: () -> Unit,
    onDismiss: () -> Unit,
) {
    val chosen = remember { mutableStateListOf<String>().apply { addAll(required) } }
    var pid by remember { mutableStateOf(placeId.ifBlank { places.firstOrNull()?.id.orEmpty() }) }
    var km by remember { mutableStateOf(maxKm) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("סינון") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("רק בתים שסימנתם בהם ✓:", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    options.forEach { (key, label) ->
                        val on = key in chosen
                        FilterChip(selected = on, onClick = { if (on) chosen.remove(key) else chosen.add(key) }, label = { Text(label) })
                    }
                }
                HorizontalDivider()
                Text("מרחק מקסימלי", style = MaterialTheme.typography.titleSmall)
                if (places.isEmpty()) {
                    Text("הוסיפו מקומות חשובים כדי לסנן לפי מרחק.", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = onPlaces) { Text("הוספת מקומות") }
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        places.forEach { p -> FilterChip(selected = pid == p.id, onClick = { pid = p.id }, label = { Text("מ${p.name}") }) }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0, 3, 5, 10, 20, 30, 50).forEach { k ->
                            FilterChip(selected = km == k, onClick = { km = k }, label = { Text(if (k == 0) "בלי הגבלה" else "עד $k ק״מ") })
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onApply(chosen.toList(), pid, km) }) { Text("הצגה") } },
        dismissButton = { TextButton(onClick = { onApply(emptyList(), pid, 0) }) { Text("ניקוי") } },
    )
}

@Composable
private fun PlaceChip(label: String, selected: Boolean, small: Boolean = false, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(Modifier.padding(horizontal = if (small) 12.dp else 14.dp, vertical = if (small) 5.dp else 7.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!small) {
                Icon(Icons.Filled.Place, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(label, style = if (small) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge)
        }
    }
}

private fun huntLine(count: Int, status: SyncStatus, members: List<String>, me: String): String {
    val houses = when (count) {
        0 -> "עדיין אין בתים"
        1 -> "בית אחד"
        else -> "$count בתים"
    }
    val others = members.filter { it != me }
    val inHunt = status == SyncStatus.SYNCED || status == SyncStatus.OFFLINE || status == SyncStatus.CONNECTING
    return when {
        !inHunt -> houses
        others.isEmpty() -> "$houses, חיפוש משותף"
        else -> "$houses, משותף עם ${others.joinToString(" ו")}"
    }
}

@Composable
private fun HuntButton(status: SyncStatus, members: List<String>, onClick: () -> Unit) {
    val inHunt = status != SyncStatus.OFF && status != SyncStatus.NOT_CONFIGURED
    if (inHunt && members.isNotEmpty()) {
        Box(Modifier.clip(CircleShape).clickable(onClick = onClick).padding(6.dp)) {
            Row {
                members.take(3).forEachIndexed { i, name ->
                    Avatar(
                        name,
                        size = 32.dp,
                        modifier = Modifier
                            .offset(x = (-10 * i).dp)
                            .background(MaterialTheme.colorScheme.background, CircleShape)
                            .padding(2.dp),
                    )
                }
            }
            if (status == SyncStatus.OFFLINE || status == SyncStatus.ERROR) {
                Box(
                    Modifier.align(Alignment.BottomEnd).size(10.dp).clip(CircleShape)
                        .background(if (status == SyncStatus.ERROR) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline),
                )
            }
        }
    } else {
        IconButton(onClick = onClick) { Icon(Icons.Filled.Groups, contentDescription = "מחפשים ביחד") }
    }
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(24.dp),
        color = cardColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) {
                    Text(
                        "חיפוש כתובת, בעלים, הערות",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (value.isNotEmpty()) {
                IconButton(onClick = { onChange("") }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Filled.Clear, contentDescription = "ניקוי החיפוש", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun Chip(label: String, count: Int, selected: Boolean, icon: Boolean = false, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text("$label  $count") },
        leadingIcon = if (icon) {
            {
                Icon(
                    Icons.Filled.Favorite,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = if (selected) Color.White else Palette.Heart,
                )
            }
        } else {
            null
        },
        shape = RoundedCornerShape(50),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = cardColor,
            selectedContainerColor = Palette.Ink,
            selectedLabelColor = Color.White,
            selectedLeadingIconColor = Color.White,
        ),
    )
}

@Composable
private fun EmptyState(hasAny: Boolean, loaded: Boolean, onAdd: () -> Unit) {
    if (!loaded) return
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(96.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Home, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
        }
        Spacer(Modifier.height(20.dp))
        Text(if (hasAny) "לא נמצאו בתים" else "מתחילים את הרשימה", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(
            if (hasAny) "נסו חיפוש או סינון אחר."
            else "הוסיפו בית שמעניין אתכם, או שתפו מודעה מיד2 או ממדלן ישירות ל־House Hunt.",
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!hasAny) {
            Spacer(Modifier.height(20.dp))
            Surface(onClick = onAdd, shape = RoundedCornerShape(50), color = Palette.Ink, contentColor = Color.White) {
                Text("הוספת הבית הראשון", Modifier.padding(horizontal = 20.dp, vertical = 12.dp), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun HouseCard(
    house: House,
    vm: HouseViewModel,
    onClick: () -> Unit,
    onFavorite: () -> Unit,
    modifier: Modifier = Modifier,
    distance: String? = null,
    selected: Boolean? = null,
) {
    val dim = house.status == HouseStatus.NOT_FOR_ME
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = cardColor,
        shadowElevation = 1.dp,
    ) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 10f)) {
                val first = house.photos.firstOrNull()
                if (first != null) {
                    PhotoImage(vm.photoFile(first), Modifier.fillMaxSize(), maxPx = 900)
                } else {
                    HousePlaceholder(Modifier.fillMaxSize())
                }
                // Soft shade at the bottom so the tag reads on bright photos.
                Box(
                    Modifier.fillMaxWidth().height(80.dp).align(Alignment.BottomCenter)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.35f)))),
                )
                StatusPill(house.status, Modifier.align(Alignment.TopStart).padding(12.dp), onPhoto = true)
                Surface(
                    onClick = onFavorite,
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).size(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (house.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = if (house.favorite) "הסרה מהמועדפים" else "הוספה למועדפים",
                            tint = if (house.favorite) Palette.Heart else Palette.Muted,
                        )
                    }
                }
                KeyTag(house.price, Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 12.dp))
                // Price dropped since we added it
                val change = house.lastPriceChange
                if (change != null && change < 0) {
                    Surface(
                        color = Color(0xFF2E9D5B),
                        contentColor = Color.White,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 46.dp),
                    ) {
                        Text("↓ ירד ${shortPrice(-change)}", Modifier.padding(horizontal = 10.dp, vertical = 3.dp), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (selected != null) {
                    Box(Modifier.fillMaxSize().background(if (selected) Palette.Ink.copy(alpha = 0.35f) else Color.Transparent))
                    Box(
                        Modifier.align(Alignment.Center).size(48.dp).clip(CircleShape)
                            .background(if (selected) Palette.Ink else Color.White.copy(alpha = 0.9f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) Icon(Icons.Filled.Check, contentDescription = "נבחר", tint = Color.White)
                    }
                }
                if (house.photos.size > 1) {
                    Text(
                        "${house.photos.size} תמונות",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(14.dp),
                    )
                }
            }
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        house.displayName,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                        color = if (dim) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    )
                    if (house.rating > 0) {
                        Spacer(Modifier.width(8.dp))
                        RatingStars(house.rating, size = 15.dp)
                    }
                }
                if (house.fullAddress.isNotBlank() && house.fullAddress != house.displayName) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                        Icon(
                            Icons.Filled.Place,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            house.fullAddress,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                val visit = house.visitAt
                if (visit != null && visit > System.currentTimeMillis() - 2 * 3600_000) {
                    Text("📅 ביקור: ${formatVisit(visit)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 2.dp))
                }
                if (distance != null) {
                    Text("📍 $distance", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
                }
                if (house.rooms.isNotBlank() || house.sizeSqm.isNotBlank() || house.landSqm.isNotBlank() || house.floor.isNotBlank()) {
                    HorizontalDivider(Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        if (house.rooms.isNotBlank()) Fact(Icons.Filled.Bed, "${house.rooms} חד׳")
                        if (house.sizeSqm.isNotBlank()) Fact(Icons.Filled.SquareFoot, "${house.sizeSqm} מ״ר")
                        if (house.landSqm.isNotBlank()) Fact(Icons.Filled.Landscape, "מגרש ${house.landSqm}")
                        if (house.floor.isNotBlank()) Fact(Icons.Filled.Stairs, "קומה ${house.floor}")
                    }
                }
            }
        }
    }
}
