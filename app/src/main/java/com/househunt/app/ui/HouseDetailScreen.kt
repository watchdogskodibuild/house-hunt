package com.househunt.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bed
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SquareFoot
import androidx.compose.material.icons.filled.Stairs
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.househunt.app.HouseViewModel
import com.househunt.app.data.House
import com.househunt.app.data.HouseStatus
import java.text.DateFormat
import java.util.Date

@Composable
fun HouseDetailScreen(
    vm: HouseViewModel,
    id: String,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onPlaces: () -> Unit = {},
) {
    val houses by vm.houses.collectAsStateWithLifecycle()
    val house = houses.firstOrNull { it.id == id }
    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    var viewerStart by remember { mutableStateOf<Int?>(null) }
    var shareMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var fixLocation by remember { mutableStateOf(false) }
    var recheckUrl by remember { mutableStateOf<String?>(null) }
    var recheckResult by remember { mutableStateOf<String?>(null) }

    if (house == null) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("הבית הזה נמחק.", style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = onBack) { Text("חזרה לרשימה") }
            }
        }
        return
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 32.dp),
        ) {
            Hero(house, vm, onOpen = { viewerStart = it })

            // Content sheet overlapping the photo
            Surface(
                modifier = Modifier.fillMaxWidth().offset(y = (-28).dp),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = MaterialTheme.colorScheme.background,
            ) {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 22.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        KeyTag(house.price, large = true)
                        Text(house.displayName, style = MaterialTheme.typography.headlineMedium)
                        if (house.fullAddress.isNotBlank()) {
                            Row(
                                Modifier.clip(RoundedCornerShape(8.dp)).clickable { context.openGoogleMaps(house) }.padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Filled.Place, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(house.fullAddress, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
                                Spacer(Modifier.width(6.dp))
                                Text("מפה", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }

                    // Facts
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FactTile(Icons.Filled.SquareFoot, house.sizeSqm.takeIf { it.isNotBlank() }?.let { "$it מ״ר" }.orEmpty(), "גודל הבית", Modifier.weight(1f))
                            FactTile(Icons.Filled.Landscape, house.landSqm.takeIf { it.isNotBlank() }?.let { "$it מ״ר" }.orEmpty(), "גודל המגרש", Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FactTile(Icons.Filled.Bed, house.rooms, "חדרים", Modifier.weight(1f))
                            FactTile(Icons.Filled.Stairs, house.floor, "קומה", Modifier.weight(1f))
                        }
                    }
                    val size = house.sizeSqm.toDoubleOrNull()
                    if (house.price != null && size != null && size > 0) {
                        Text(
                            "${formatPrice((house.price / size).toLong())} למ״ר בנוי",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.offset(y = (-8).dp),
                        )
                    }

                    // Location: small map + navigation
                    Section("מיקום") {
                        if (house.lat != null && house.lng != null) {
                            Box(Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(12.dp))) {
                                HousesMap(listOf(house), Modifier.fillMaxSize(), interactive = false)
                                // Tap the map to open it full size in Google Maps.
                                Box(Modifier.fillMaxSize().clickable { context.openGoogleMaps(house) })
                            }
                        } else {
                            Text(
                                if (house.fullAddress.isBlank()) "הוסיפו כתובת כדי לראות את הבית על המפה."
                                else "מחפשים את המיקום לפי הכתובת…",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (house.lat != null) {
                            val (label, good) = when (house.geoSource) {
                                "listing" -> "המיקום נלקח מהמודעה" to true
                                "manual" -> "המיקום סומן ידנית" to true
                                "exact" -> "מיקום מדויק לפי הכתובת" to true
                                "street" -> "מיקום לפי הרחוב. אם הסיכה לא על הבית, תקנו" to false
                                else -> "מיקום משוער בלבד. כדאי לתקן" to false
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(if (good) Color(0xFF2E9D5B) else Palette.Brass))
                                Spacer(Modifier.width(8.dp))
                                Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            }
                        }
                        TextButton(onClick = { fixLocation = true }) {
                            Text(if (house.lat == null) "סימון הבית על המפה" else "תיקון המיקום")
                        }
                        if (house.fullAddress.isNotBlank() || house.lat != null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                ContactButton("Google Maps", Icons.Filled.Map, Color(0xFF3D5A73), Modifier.weight(1f)) { context.openGoogleMaps(house) }
                                ContactButton("Waze", Icons.Filled.Navigation, Color(0xFF1F7A8C), Modifier.weight(1f)) { context.openWaze(house) }
                            }
                        }
                    }

                    // Status + rating, editable in place
                    Section("איפה אנחנו עומדים") {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 2.dp)) {
                            items(HouseStatus.entries) { s ->
                                val selected = s == house.status
                                val c = statusColor(s)
                                Surface(
                                    onClick = { if (!selected) vm.save(house.copy(status = s)) },
                                    shape = RoundedCornerShape(50),
                                    color = if (selected) c else Color.Transparent,
                                    contentColor = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                    border = if (selected) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                ) {
                                    Text(s.label, Modifier.padding(horizontal = 14.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("הדירוג שלנו", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            RatingStars(house.rating, size = 30.dp, onChange = { vm.save(house.copy(rating = it)) })
                        }
                    }

                    VisitSection(house, vm)
                    FeaturesSection(house, vm)

                    // Contact
                    if (house.ownerName.isNotBlank() || house.ownerPhone.isNotBlank()) {
                        Section("איש קשר") {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Avatar(house.ownerName.ifBlank { "?" }, size = 44.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    if (house.ownerName.isNotBlank()) Text(house.ownerName, style = MaterialTheme.typography.titleMedium)
                                    if (house.ownerPhone.isNotBlank()) {
                                        Text(house.ownerPhone, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                            if (house.ownerPhone.isNotBlank()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    ContactButton("חיוג", Icons.Filled.Call, Palette.Ink, Modifier.weight(1f)) { context.dial(house.ownerPhone) }
                                    ContactButton("וואטסאפ", Icons.Filled.Forum, Color(0xFF1C8C4E), Modifier.weight(1f)) { context.whatsapp(house.ownerPhone) }
                                    ContactButton("הודעה", Icons.Filled.Sms, Color(0xFF3D5A73), Modifier.weight(1f)) { context.sms(house.ownerPhone) }
                                }
                            }
                        }
                    }

                    // Links
                    if (house.links.isNotEmpty()) {
                        Section("קישורים למודעה") {
                            house.links.forEach { link ->
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { context.openLink(link) }.padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        link.removePrefix("https://").removePrefix("http://").removePrefix("www."),
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "פתיחה", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    CommentsSection(house, vm)
                    CostSection(house, vm)
                    PriceHistorySection(house, onRecheck = house.links.firstOrNull()?.let { link -> { recheckUrl = link } })
                    DistancesSection(house, vm, onPlaces)
                    DocumentsSection(house, vm)

                    if (house.notes.isNotBlank()) {
                        Section("הערות") { Text(house.notes, style = MaterialTheme.typography.bodyLarge) }
                    }

                    Text(
                        historyLine(house),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Floating top controls over the photo
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundButton(Icons.AutoMirrored.Filled.ArrowBack, "חזרה", onBack)
            Spacer(Modifier.weight(1f))
            RoundButton(
                if (house.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                if (house.favorite) "הסרה מהמועדפים" else "הוספה למועדפים",
                tint = if (house.favorite) Palette.Heart else Palette.Text,
            ) { vm.toggleFavorite(house) }
            Spacer(Modifier.width(8.dp))
            Box {
                RoundButton(Icons.Filled.Share, "שיתוף") { shareMenu = true }
                DropdownMenu(expanded = shareMenu, onDismissRequest = { shareMenu = false }) {
                    DropdownMenuItem(
                        text = { Text("שיתוף עם תמונות") },
                        leadingIcon = { Icon(Icons.Filled.PhotoLibrary, contentDescription = null) },
                        enabled = house.photos.isNotEmpty(),
                        onClick = { shareMenu = false; context.shareHouse(house, vm, withPhotos = true) },
                    )
                    DropdownMenuItem(
                        text = { Text("שיתוף פרטים בלבד") },
                        leadingIcon = { Icon(Icons.Filled.TextSnippet, contentDescription = null) },
                        onClick = { shareMenu = false; context.shareHouse(house, vm, withPhotos = false) },
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            RoundButton(Icons.Filled.Edit, "עריכה", onClick = onEdit)
            Spacer(Modifier.width(8.dp))
            Box {
                RoundButton(Icons.Filled.MoreVert, "עוד") { moreMenu = true }
                DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                    if (house.fullAddress.isNotBlank()) {
                        DropdownMenuItem(
                            text = { Text("פתיחה במפות") },
                            leadingIcon = { Icon(Icons.Filled.Map, contentDescription = null) },
                            onClick = { moreMenu = false; context.openGoogleMaps(house) },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("מחיקת הבית", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                        onClick = { moreMenu = false; confirmDelete = true },
                    )
                }
            }
        }
    }

    recheckUrl?.let { url ->
        ListingImportDialog(
            url = url,
            onResult = { data ->
                recheckUrl = null
                val now = data.price
                recheckResult = when {
                    now == null -> "לא מצאנו מחיר במודעה. אולי היא הוסרה."
                    now == house.price -> "המחיר לא השתנה: ${formatPrice(now)}."
                    else -> {
                        vm.save(house.copy(price = now))
                        val diff = now - (house.price ?: now)
                        "המחיר עודכן ל־${formatPrice(now)}" + if (house.price != null) " (${if (diff < 0) "ירד" else "עלה"} ב־${formatPrice(kotlin.math.abs(diff))})." else "."
                    }
                }
            },
            onDismiss = { recheckUrl = null },
        )
    }
    recheckResult?.let { msg ->
        AlertDialog(
            onDismissRequest = { recheckResult = null },
            title = { Text("בדיקת מחיר") },
            text = { Text(msg) },
            confirmButton = { TextButton(onClick = { recheckResult = null }) { Text("סגירה") } },
        )
    }

    if (fixLocation) {
        LocationPickerDialog(house, vm) { fixLocation = false }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("למחוק את הבית?") },
            text = {
                Text(
                    "״${house.displayName}״ ו־${house.photos.size} התמונות שלו יימחקו" +
                        (if (vm.syncState.value.code != null) " אצל כל המשתתפים בחיפוש" else "") + ". אי אפשר לבטל את זה.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onBack()
                    vm.delete(house.id)
                }) { Text("מחיקה", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("להשאיר") } },
        )
    }

    val start = viewerStart
    if (start != null && house.photos.isNotEmpty()) {
        PhotoViewer(house, vm, start) { viewerStart = null }
    }
}

private fun historyLine(h: House): String {
    val df = DateFormat.getDateInstance(DateFormat.MEDIUM)
    val added = "נוסף ${df.format(Date(h.createdAt))}" + if (h.addedBy.isNotBlank()) " על ידי ${h.addedBy}" else ""
    val edited = if (h.updatedAt - h.createdAt > 60_000) {
        ". נערך לאחרונה ${df.format(Date(h.updatedAt))}" + if (h.updatedBy.isNotBlank()) " על ידי ${h.updatedBy}" else ""
    } else {
        ""
    }
    return "$added$edited."
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Hero(house: House, vm: HouseViewModel, onOpen: (Int) -> Unit) {
    val heroHeight = 380.dp
    if (house.photos.isEmpty()) {
        HousePlaceholder(Modifier.fillMaxWidth().height(260.dp))
        return
    }
    val pager = rememberPagerState { house.photos.size }
    Box(Modifier.fillMaxWidth().height(heroHeight)) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
            PhotoImage(
                vm.photoFile(house.photos[page]),
                Modifier.fillMaxSize().clickable { onOpen(page) },
                maxPx = 1400,
            )
        }
        // Shade under the floating buttons
        Box(
            Modifier.fillMaxWidth().height(120.dp)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.35f), Color.Transparent))),
        )
        if (house.photos.size > 1) {
            Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 40.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val count = house.photos.size.coerceAtMost(10)
                repeat(count) { i ->
                    val active = i == pager.currentPage.coerceAtMost(count - 1)
                    Box(
                        Modifier.size(width = if (active) 18.dp else 7.dp, height = 7.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = if (active) 1f else 0.6f)),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhotoViewer(house: House, vm: HouseViewModel, start: Int, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val pager = rememberPagerState(initialPage = start.coerceIn(0, house.photos.lastIndex)) { house.photos.size }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
                PhotoImage(
                    vm.photoFile(house.photos[page]),
                    Modifier.fillMaxSize(),
                    maxPx = 2000,
                    contentScale = ContentScale.Fit,
                    placeholderColor = Color.Black,
                )
            }
            IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp)) {
                Icon(Icons.Filled.Close, contentDescription = "סגירה", tint = Color.White)
            }
            Text(
                "${pager.currentPage + 1} מתוך ${house.photos.size}",
                color = Color.White,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(24.dp),
            )
        }
    }
}

@Composable
private fun RoundButton(icon: ImageVector, label: String, onClick: () -> Unit) =
    RoundButton(icon, label, Palette.Text, onClick)

@Composable
private fun RoundButton(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = CircleShape, color = Color.White.copy(alpha = 0.94f), shadowElevation = 2.dp, modifier = Modifier.size(42.dp)) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = cardColor) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun FactTile(icon: ImageVector, value: String, label: String, modifier: Modifier = Modifier) {
    Surface(modifier, shape = MaterialTheme.shapes.medium, color = cardColor) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.height(6.dp))
            Text(value.ifBlank { "—" }, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ContactButton(label: String, icon: ImageVector, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(14.dp), color = color, contentColor = Color.White) {
        Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.height(3.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}
