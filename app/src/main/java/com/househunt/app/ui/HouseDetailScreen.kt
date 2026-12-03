package com.househunt.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.househunt.app.HouseViewModel
import com.househunt.app.data.House
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HouseDetailScreen(
    vm: HouseViewModel,
    id: String,
    onBack: () -> Unit,
    onEdit: () -> Unit,
) {
    val houses by vm.houses.collectAsStateWithLifecycle()
    val house = houses.firstOrNull { it.id == id }
    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    var viewerStart by remember { mutableStateOf<Int?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(house?.displayName ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    if (house != null) {
                        IconButton(onClick = { vm.toggleFavorite(house) }) {
                            Icon(
                                if (house.favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = "Favorite",
                                tint = if (house.favorite) Color(0xFFE0245E) else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        IconButton(onClick = { context.shareText(house.displayName, summary(house)) }) {
                            Icon(Icons.Filled.Share, contentDescription = "Share")
                        }
                        IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, contentDescription = "Edit") }
                        IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, contentDescription = "Delete") }
                    }
                },
            )
        },
    ) { inner ->
        if (house == null) {
            Box(Modifier.padding(inner).fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("This house was deleted.")
            }
            return@Scaffold
        }

        Column(
            Modifier
                .padding(inner)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            PhotoPager(house, vm, onOpen = { viewerStart = it })

            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column {
                    Text(
                        formatPrice(house.price),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusPill(house.status)
                        Spacer(Modifier.width(10.dp))
                        RatingStars(house.rating, size = 20.dp, onChange = { vm.save(house.copy(rating = it)) })
                    }
                }

                // Property
                Section("Property") {
                    if (house.fullAddress.isNotBlank()) {
                        Row(
                            Modifier.fillMaxWidth().clickable { context.openMap(house.fullAddress) }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.Place, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(house.fullAddress, modifier = Modifier.weight(1f))
                            Icon(Icons.Filled.Map, contentDescription = "Open in maps", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Fact("Rooms", house.rooms, Modifier.weight(1f))
                        Fact("Size", house.sizeSqm.takeIf { it.isNotBlank() }?.let { "$it m²" } ?: "", Modifier.weight(1f))
                        Fact("Floor", house.floor, Modifier.weight(1f))
                    }
                    if (house.price != null && house.sizeSqm.toDoubleOrNull()?.let { it > 0 } == true) {
                        val perM = house.price / house.sizeSqm.toDouble()
                        Text(
                            "${formatPrice(perM.toLong())} per m²",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Owner
                if (house.ownerName.isNotBlank() || house.ownerPhone.isNotBlank()) {
                    Section("Owner / contact") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                if (house.ownerName.isNotBlank()) Text(house.ownerName, fontWeight = FontWeight.SemiBold)
                                if (house.ownerPhone.isNotBlank()) {
                                    Text(house.ownerPhone, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        if (house.ownerPhone.isNotBlank()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ActionButton("Call", Icons.Filled.Call, Modifier.weight(1f)) { context.dial(house.ownerPhone) }
                                ActionButton("SMS", Icons.AutoMirrored.Filled.Message, Modifier.weight(1f)) { context.sms(house.ownerPhone) }
                                ActionButton("WhatsApp", Icons.Filled.Chat, Modifier.weight(1f)) { context.whatsapp(house.ownerPhone) }
                            }
                        }
                    }
                }

                // Links
                if (house.links.isNotEmpty()) {
                    Section("Links") {
                        house.links.forEach { link ->
                            Row(
                                Modifier.fillMaxWidth().clickable { context.openLink(link) }.padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    link,
                                    color = MaterialTheme.colorScheme.primary,
                                    textDecoration = TextDecoration.Underline,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }

                // Notes
                if (house.notes.isNotBlank()) {
                    Section("Notes") { Text(house.notes) }
                }

                val df = DateFormat.getDateInstance(DateFormat.MEDIUM)
                Text(
                    "Added ${df.format(Date(house.createdAt))} · Updated ${df.format(Date(house.updatedAt))}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (confirmDelete && house != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this house?") },
            text = { Text("“${house.displayName}” and its ${house.photos.size} photo(s) will be removed. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onBack()
                    vm.delete(house.id)
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }

    val start = viewerStart
    if (start != null && house != null && house.photos.isNotEmpty()) {
        PhotoViewer(house, vm, start) { viewerStart = null }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhotoPager(house: House, vm: HouseViewModel, onOpen: (Int) -> Unit) {
    if (house.photos.isEmpty()) {
        HousePlaceholder(Modifier.fillMaxWidth().height(180.dp))
        return
    }
    val pager = rememberPagerState { house.photos.size }
    Box {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth().height(280.dp)) { page ->
            PhotoImage(
                vm.photoFile(house.photos[page]),
                Modifier.fillMaxSize().clickable { onOpen(page) },
                maxPx = 1200,
            )
        }
        if (house.photos.size > 1) {
            Text(
                "${pager.currentPage + 1} / ${house.photos.size}",
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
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
                Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
            }
            Text(
                "${pager.currentPage + 1} / ${house.photos.size}",
                color = Color.White,
                modifier = Modifier.align(Alignment.BottomCenter).padding(24.dp),
            )
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            HorizontalDivider()
            content()
        }
    }
}

@Composable
private fun Fact(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value.ifBlank { "—" }, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun ActionButton(label: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, modifier = modifier) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, maxLines = 1)
    }
}

private fun summary(h: House): String = buildString {
    appendLine(h.displayName)
    if (h.fullAddress.isNotBlank() && h.fullAddress != h.displayName) appendLine(h.fullAddress)
    appendLine("Price: ${formatPrice(h.price)}")
    if (h.rooms.isNotBlank()) appendLine("Rooms: ${h.rooms}")
    if (h.sizeSqm.isNotBlank()) appendLine("Size: ${h.sizeSqm} m²")
    if (h.floor.isNotBlank()) appendLine("Floor: ${h.floor}")
    appendLine("Status: ${h.status.label}")
    if (h.ownerName.isNotBlank() || h.ownerPhone.isNotBlank()) {
        appendLine("Contact: ${listOf(h.ownerName, h.ownerPhone).filter { it.isNotBlank() }.joinToString(" – ")}")
    }
    h.links.forEach { appendLine(it) }
    if (h.notes.isNotBlank()) {
        appendLine()
        appendLine(h.notes)
    }
}.trim()
