package com.househunt.app.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.Surface
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import android.widget.Toast
import com.househunt.app.HouseViewModel
import com.househunt.app.data.House
import com.househunt.app.data.HouseStatus
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HouseEditScreen(
    vm: HouseViewModel,
    id: String?,
    importUrl: String? = null,
    onDone: () -> Unit,
) {
    val original = remember(id) { id?.let { vm.house(it) } ?: House() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var title by rememberSaveable { mutableStateOf(original.title) }
    var address by rememberSaveable { mutableStateOf(original.address) }
    var city by rememberSaveable { mutableStateOf(original.city) }
    var price by rememberSaveable { mutableStateOf(original.price?.toString() ?: "") }
    var rooms by rememberSaveable { mutableStateOf(original.rooms) }
    var size by rememberSaveable { mutableStateOf(original.sizeSqm) }
    var floor by rememberSaveable { mutableStateOf(original.floor) }
    var status by rememberSaveable { mutableStateOf(original.status) }
    var rating by rememberSaveable { mutableIntStateOf(original.rating) }
    var ownerName by rememberSaveable { mutableStateOf(original.ownerName) }
    var ownerPhone by rememberSaveable { mutableStateOf(original.ownerPhone) }
    var links by rememberSaveable { mutableStateOf(original.links.joinToString("\n")) }
    var notes by rememberSaveable { mutableStateOf(original.notes) }
    val photos = rememberSaveable(
        saver = listSaver<SnapshotStateList<String>, String>(
            save = { it.toList() },
            restore = { it.toMutableStateList() },
        ),
    ) { original.photos.toMutableStateList() }
    var cameraUri by rememberSaveable { mutableStateOf<String?>(null) }
    var importing by remember { mutableIntStateOf(0) }
    var confirmDiscard by remember { mutableStateOf(false) }

    // Import-from-link flow: prompt for URL -> browse page -> review -> fill in.
    var askUrl by remember { mutableStateOf(false) }
    var browseUrl by rememberSaveable { mutableStateOf(importUrl) }
    var found by remember { mutableStateOf<ListingData?>(null) }

    fun build(): House = original.copy(
        title = title.trim(),
        address = address.trim(),
        city = city.trim(),
        price = price.filter { it.isDigit() }.toLongOrNull(),
        rooms = rooms.trim(),
        sizeSqm = size.trim(),
        floor = floor.trim(),
        status = status,
        rating = rating,
        ownerName = ownerName.trim(),
        ownerPhone = ownerPhone.trim(),
        links = links.lines().map { it.trim() }.filter { it.isNotEmpty() },
        notes = notes.trim(),
        photos = photos.toList(),
    )

    val dirty = build().copy(updatedAt = original.updatedAt) != original

    fun addPhotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        importing += uris.size
        scope.launch {
            var failed = 0
            for (uri in uris) {
                val name = vm.importPhoto(uri)
                if (name != null) photos.add(name) else failed++
                importing--
            }
            vm.clearCameraTemp()
            if (failed > 0) Toast.makeText(context, "$failed photo(s) couldn't be added", Toast.LENGTH_SHORT).show()
        }
    }

    fun downloadPhotos(urls: List<String>, pageUrl: String) {
        if (urls.isEmpty()) return
        importing += urls.size
        scope.launch {
            var failed = 0
            for (u in urls) {
                val name = vm.importPhotoFromUrl(u, pageUrl)
                if (name != null) photos.add(name) else failed++
                importing--
            }
            if (failed > 0) Toast.makeText(context, "$failed photo(s) couldn't be downloaded", Toast.LENGTH_SHORT).show()
        }
    }

    fun applyImport(d: ListingData, overwrite: Boolean, withPhotos: Boolean) {
        fun take(current: String, new: String): String = if (new.isNotBlank() && (overwrite || current.isBlank())) new else current
        title = take(title, d.title)
        address = take(address, d.address)
        city = take(city, d.city)
        if (d.price != null && (overwrite || price.isBlank())) price = d.price.toString()
        rooms = take(rooms, d.rooms)
        size = take(size, d.size)
        floor = take(floor, d.floor)
        ownerName = take(ownerName, d.ownerName)
        ownerPhone = take(ownerPhone, d.phone)
        val link = d.url.ifBlank { browseUrl.orEmpty() }
        if (link.isNotBlank() && link !in links.lines().map { it.trim() }) {
            links = (links.lines().map { it.trim() }.filter { it.isNotEmpty() } + link).joinToString("\n")
        }
        if (d.description.isNotBlank() && !notes.contains(d.description.take(40))) {
            notes = if (notes.isBlank()) d.description else notes.trimEnd() + "\n\n" + d.description
        }
        if (withPhotos) downloadPhotos(d.images, link)
    }

    val pickPhotos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(30)) { uris ->
        addPhotos(uris)
    }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = cameraUri
        if (ok && uri != null) addPhotos(listOf(Uri.parse(uri)))
        cameraUri = null
    }

    fun save() {
        val house = build()
        if (house.title.isBlank() && house.address.isBlank()) {
            Toast.makeText(context, "Add a name or an address first", Toast.LENGTH_SHORT).show()
            return
        }
        vm.save(house)
        onDone()
    }

    BackHandler(enabled = dirty) { confirmDiscard = true }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(if (id == null) "New house" else "Edit house") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = { if (dirty) confirmDiscard = true else onDone() }) {
                        Icon(Icons.Filled.Close, contentDescription = "Cancel")
                    }
                },
                actions = {
                    TextButton(onClick = { save() }, enabled = importing == 0) {
                        Icon(Icons.Filled.Check, contentDescription = null)
                        Text(" Save")
                    }
                },
            )
        },
    ) { inner ->
        Column(
            Modifier
                .padding(inner)
                .consumeWindowInsets(inner)
                .imePadding()
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // ---- Import ----
            Surface(
                onClick = { askUrl = true },
                shape = MaterialTheme.shapes.large,
                color = Palette.Ink,
                contentColor = Color.White,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(40.dp).background(Color.White.copy(alpha = 0.14f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Filled.Link, contentDescription = null) }
                    Column(Modifier.padding(start = 14.dp)) {
                        Text("Fill in from a listing link", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Yad2, Madlan, an agent's site. We read the details for you.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.8f),
                        )
                    }
                }
            }

            // ---- Photos ----
            SectionLabel("Photos")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 2.dp)) {
                items(photos.toList(), key = { it }) { name ->
                    Box(Modifier.size(110.dp)) {
                        PhotoImage(
                            vm.photoFile(name),
                            Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)),
                            maxPx = 300,
                        )
                        IconButton(
                            onClick = { photos.remove(name) },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(28.dp)
                                .background(Color.Black.copy(alpha = 0.6f), CircleShape),
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Remove photo", tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                if (importing > 0) {
                    item {
                        Box(Modifier.size(110.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        pickPhotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null)
                    Text(" Gallery")
                }
                OutlinedButton(
                    onClick = {
                        val uri = vm.newCameraUri()
                        cameraUri = uri.toString()
                        try {
                            takePhoto.launch(uri)
                        } catch (e: Exception) {
                            Toast.makeText(context, "No camera app found", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.CameraAlt, contentDescription = null)
                    Text(" Camera")
                }
            }

            // ---- Basics ----
            SectionLabel("The basics")
            Field(title, { title = it }, "Name (e.g. “Sunny 4-room in Ramat Gan”)", caps = KeyboardCapitalization.Sentences)
            Field(address, { address = it }, "Street address", caps = KeyboardCapitalization.Words)
            Field(city, { city = it }, "City / neighborhood", caps = KeyboardCapitalization.Words)
            Field(
                price,
                { v -> price = v.filter { it.isDigit() } },
                "Price ($CURRENCY)",
                keyboard = KeyboardType.Number,
                supporting = price.toLongOrNull()?.let { formatPrice(it) },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(rooms, { rooms = it }, "Rooms", Modifier.weight(1f), keyboard = KeyboardType.Decimal)
                Field(size, { size = it }, "Size m²", Modifier.weight(1f), keyboard = KeyboardType.Decimal)
                Field(floor, { floor = it }, "Floor", Modifier.weight(1f))
            }

            SectionLabel("Where we are")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(HouseStatus.entries) { s ->
                    FilterChip(selected = status == s, onClick = { status = s }, label = { Text(s.label) })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("My rating  ", style = MaterialTheme.typography.bodyLarge)
                RatingStars(rating, size = 32.dp, onChange = { rating = it })
            }

            // ---- Owner ----
            SectionLabel("Owner / contact")
            Field(ownerName, { ownerName = it }, "Name", caps = KeyboardCapitalization.Words)
            Field(ownerPhone, { ownerPhone = it }, "Phone", keyboard = KeyboardType.Phone)

            // ---- Links & notes ----
            SectionLabel("Links")
            Field(
                links,
                { links = it },
                "Listing links (one per line)",
                keyboard = KeyboardType.Uri,
                singleLine = false,
                minLines = 2,
            )
            SectionLabel("Notes")
            Field(
                notes,
                { notes = it },
                "Pros, cons, questions to ask, visit dates…",
                caps = KeyboardCapitalization.Sentences,
                singleLine = false,
                minLines = 4,
            )
        }
    }

    if (askUrl) {
        val firstLink = links.lines().map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
        ImportUrlPrompt(
            initial = firstLink,
            onGo = { askUrl = false; browseUrl = it },
            onDismiss = { askUrl = false },
        )
    }

    browseUrl?.let { url ->
        ListingImportDialog(
            url = url,
            onResult = { data ->
                found = data.copy(url = data.url.ifBlank { url })
                browseUrl = null
            },
            onDismiss = { browseUrl = null },
        )
    }

    found?.let { data ->
        ImportReviewDialog(
            data = data,
            onApply = { overwrite, withPhotos ->
                found = null
                applyImport(data, overwrite, withPhotos)
            },
            onDismiss = { found = null },
        )
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard changes?") },
            text = { Text("You have unsaved changes.") },
            confirmButton = {
                TextButton(onClick = { confirmDiscard = false; onDone() }) { Text("Discard") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false; save() }) { Text("Save") }
            },
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    keyboard: KeyboardType = KeyboardType.Text,
    caps: KeyboardCapitalization = KeyboardCapitalization.None,
    singleLine: Boolean = true,
    minLines: Int = 1,
    supporting: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = singleLine,
        minLines = minLines,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, capitalization = caps),
        supportingText = if (supporting != null) {
            { Text(supporting) }
        } else {
            null
        },
        modifier = modifier,
    )
}
