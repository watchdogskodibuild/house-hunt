package com.househunt.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.househunt.app.HouseViewModel
import com.househunt.app.data.House
import kotlinx.coroutines.launch

/** Full-screen map to put the house's pin exactly where it is. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocationPickerDialog(house: House, vm: HouseViewModel, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var point by remember { mutableStateOf(if (house.lat != null && house.lng != null) house.lat to house.lng else null) }
    var focus by remember { mutableIntStateOf(0) }
    var link by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDone, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().imePadding()) {
                TopAppBar(
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    title = { Text("תיקון המיקום") },
                    navigationIcon = { IconButton(onClick = onDone) { Icon(Icons.Filled.Close, contentDescription = "סגירה") } },
                )
                Text(
                    "לחצו על המפה בדיוק במקום שבו נמצא הבית. אפשר להגדיל בשתי אצבעות.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                PickerMap(
                    point = point,
                    focus = focus,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    onPick = { lat, lng -> point = lat to lng; message = null },
                )
                Column(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = link,
                            onValueChange = { link = it; message = null },
                            placeholder = { Text("או הדביקו קישור מגוגל מפות") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(
                            onClick = {
                                busy = true
                                scope.launch {
                                    val p = vm.resolveMapsLink(link)
                                    busy = false
                                    if (p != null) {
                                        point = p
                                        focus++
                                        message = "המיקום מהקישור סומן על המפה. בדקו ושמרו."
                                    } else {
                                        message = "לא מצאנו מיקום בקישור. בגוגל מפות: לחיצה ארוכה על הבית ← שיתוף ← העתקת קישור."
                                    }
                                }
                            },
                            enabled = link.isNotBlank() && !busy,
                            modifier = Modifier.height(56.dp),
                        ) { Text("שימוש") }
                    }
                    message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Button(
                        onClick = {
                            point?.let { (lat, lng) -> vm.setManualLocation(house, lat, lng) }
                            onDone()
                        },
                        enabled = point != null,
                        colors = ButtonDefaults.buttonColors(containerColor = Palette.Ink, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                    ) { Text("שמירת המיקום") }
                }
            }
        }
    }
}
