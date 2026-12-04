package com.househunt.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.househunt.app.HouseViewModel
import com.househunt.app.data.Place
import kotlinx.coroutines.launch
import java.util.UUID

/** Places that matter (work, parents, school), shared with the hunt, for distances. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlacesScreen(vm: HouseViewModel, onBack: () -> Unit) {
    val places by vm.places.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var where by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("המקומות שלנו") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "חזרה") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { inner ->
        Column(
            Modifier.padding(inner).consumeWindowInsets(inner).imePadding().fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                "מקומות שחשוב לכם להיות קרובים אליהם. כל בית יציג את המרחק אליהם, ואפשר למיין ולסנן לפי מרחק. משותף לכל מי שבחיפוש.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (places.isNotEmpty()) {
                HousesMap(emptyList(), Modifier.fillMaxWidth().height(200.dp).clip(MaterialTheme.shapes.medium), interactive = true, extraPins = places)
            }
            places.forEach { p ->
                Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = cardColor) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(36.dp).clip(CircleShape).background(Palette.BrassSoft), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Place, contentDescription = null, tint = Palette.Brass)
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(p.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        IconButton(onClick = { vm.savePlaces(places.filterNot { it.id == p.id }) }) {
                            Icon(Icons.Filled.Close, contentDescription = "הסרה")
                        }
                    }
                }
            }
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = cardColor) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("הוספת מקום", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(value = name, onValueChange = { name = it; message = null }, label = { Text("שם (למשל ״העבודה של דנה״)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = where, onValueChange = { where = it; message = null }, label = { Text("כתובת, או קישור מגוגל מפות") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    Button(
                        onClick = {
                            busy = true
                            scope.launch {
                                val point = vm.findAddress(where) ?: vm.resolveMapsLink(where)
                                busy = false
                                if (point == null) {
                                    message = "לא מצאנו את המקום. נסו כתובת מלאה עם עיר, או קישור מגוגל מפות."
                                } else {
                                    vm.savePlaces(places + Place(UUID.randomUUID().toString(), name.trim(), point.first, point.second))
                                    name = ""
                                    where = ""
                                }
                            }
                        },
                        enabled = name.isNotBlank() && where.isNotBlank() && !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = Palette.Ink, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(if (busy) "מחפשים…" else "הוספה") }
                }
            }
        }
    }
}
