package com.househunt.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.househunt.app.HouseViewModel
import com.househunt.app.sync.HuntSync
import com.househunt.app.sync.SyncState
import com.househunt.app.sync.SyncStatus
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HuntScreen(vm: HouseViewModel, initialCode: String?, onBack: () -> Unit) {
    val state by vm.syncState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf(vm.userName) }
    var joinCode by rememberSaveable { mutableStateOf(initialCode.orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmLeave by remember { mutableStateOf(false) }

    fun saveName(): Boolean {
        if (name.isBlank()) {
            error = "קודם כתבו את השם שלכם, כדי שיהיה ברור מי הוסיף מה."
            return false
        }
        if (name.trim() != vm.userName) vm.updateUserName(name)
        return true
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("מחפשים ביחד") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "חזרה") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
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
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                "רשימה אחת משותפת עם בן או בת הזוג. דירות, תמונות, דירוגים והערות מתעדכנים בשני הטלפונים.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // ---- Your name ----
            Card {
                Text("השם שלך", style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(name.ifBlank { "?" }, size = 44.dp)
                    Spacer(Modifier.width(12.dp))
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it; error = null },
                        placeholder = { Text("למשל דנה") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        modifier = Modifier.weight(1f),
                    )
                }
                if (name.isNotBlank() && name.trim() != vm.userName) {
                    TextButton(onClick = { saveName() }) { Text("שמירת השם") }
                }
            }

            when {
                state.status == SyncStatus.NOT_CONFIGURED -> Card {
                    Text("השיתוף כמעט מוכן", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "בגרסה הזאת שירות השיתוף עוד לא מחובר. העדכון הבא יפעיל אותו. בינתיים הדירות שמורות בטלפון.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                state.code == null -> {
                    // ---- Start ----
                    Card {
                        Text("פתיחת חיפוש משותף", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "הדירות שכבר שמורות יעברו לחיפוש המשותף, ותקבלו קוד לשלוח לבן או בת הזוג.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = {
                                if (!saveName()) return@Button
                                busy = true
                                error = null
                                scope.launch {
                                    vm.sync.createHunt().onFailure { error = friendly(it) }
                                    busy = false
                                }
                            },
                            enabled = !busy,
                            colors = ButtonDefaults.buttonColors(containerColor = Palette.Ink, contentColor = Color.White),
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                        ) { Text("פתיחת חיפוש משותף") }
                    }

                    // ---- Join ----
                    Card {
                        Text("הצטרפות לחיפוש של בן או בת הזוג", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "הקלידו את הקוד שקיבלתם. דירות שכבר שמורות בטלפון יתווספו לחיפוש המשותף.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = joinCode,
                            onValueChange = { joinCode = it.uppercase(); error = null },
                            placeholder = { Text("XXXX-XXXX-XXXX") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.titleLarge.copy(letterSpacing = 2.sp),
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedButton(
                            onClick = {
                                if (!saveName()) return@OutlinedButton
                                busy = true
                                error = null
                                scope.launch {
                                    vm.sync.joinHunt(joinCode).onFailure { error = friendly(it) }
                                    busy = false
                                }
                            },
                            enabled = !busy && HuntSync.normalizeCode(joinCode) != null,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                        ) { Text("הצטרפות") }
                    }
                }

                else -> InHunt(state, vm.userName, context, onLeave = { confirmLeave = true })
            }

            if (busy) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("מתחבר…")
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("לצאת מהחיפוש המשותף?") },
            text = { Text("הטלפון יפסיק לסנכרן. הדירות שכבר כאן יישארו, והרשימה המשותפת תישאר אצל בן או בת הזוג.") },
            confirmButton = {
                TextButton(onClick = { confirmLeave = false; vm.sync.leaveHunt() }) {
                    Text("יציאה", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("להישאר") } },
        )
    }
}

@Composable
private fun InHunt(state: SyncState, me: String, context: Context, onLeave: () -> Unit) {
    val code = HuntSync.prettyCode(state.code.orEmpty())
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(statusDot(state.status)))
            Spacer(Modifier.width(8.dp))
            Text(statusText(state), style = MaterialTheme.typography.titleMedium)
        }
        state.message?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
        if (state.pendingPhotos > 0) {
            Text(
                "מחכים ל־${state.pendingPhotos} תמונות מהטלפון השני.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text("משתתפים", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        state.members.forEach { m ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(m, size = 36.dp)
                Spacer(Modifier.width(12.dp))
                Text(if (m == me) "$m (את/ה)" else m, style = MaterialTheme.typography.bodyLarge)
            }
        }
        if (state.members.size < 2) {
            Text("בן או בת הזוג עוד לא הצטרפו. שלחו להם את הקוד שלמטה.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    Card {
        Text("קוד הזמנה", style = MaterialTheme.typography.titleMedium)
        Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
            Text(
                code,
                fontFamily = Rubik,
                fontWeight = FontWeight.Bold,
                fontSize = 26.sp,
                letterSpacing = 3.sp,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(vertical = 14.dp, horizontal = 16.dp),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = { context.shareText("הצטרפות לציד הדירות שלנו", inviteText(code)) },
                colors = ButtonDefaults.buttonColors(containerColor = Palette.Ink, contentColor = Color.White),
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("  שליחת הזמנה")
            }
            OutlinedButton(onClick = { copy(context, code) }, modifier = Modifier.height(48.dp)) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("  העתקה")
            }
        }
        Text(
            "כל מי שיש לו את הקוד יכול לראות ולערוך את החיפוש, אז שלחו אותו רק למי שאתם סומכים עליו.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    TextButton(onClick = onLeave) { Text("יציאה מהחיפוש המשותף", color = MaterialTheme.colorScheme.error) }
}

fun inviteText(code: String) = buildString {
    appendLine("בואו לחפש איתי דירה באפליקציית ציד דירות 🏠")
    appendLine("קוד: $code")
    appendLine()
    appendLine("1. התקנת האפליקציה: $APK_LINK")
    appendLine("2. פותחים, לוחצים על סמל האנשים, ובוחרים הצטרפות לחיפוש.")
    append("או שתפו את ההודעה הזאת לאפליקציה והקוד יתמלא לבד.")
}

private fun copy(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("קוד ציד דירות", text))
    Toast.makeText(context, "הקוד הועתק", Toast.LENGTH_SHORT).show()
}

private fun statusText(s: SyncState) = when (s.status) {
    SyncStatus.SYNCED -> "מסונכרן"
    SyncStatus.CONNECTING -> "מתחבר…"
    SyncStatus.OFFLINE -> "אין חיבור. השינויים יסונכרנו כשהאינטרנט יחזור"
    SyncStatus.ERROR -> "בעיה בסנכרון"
    else -> "לא מסנכרן"
}

@Composable
private fun statusDot(s: SyncStatus): Color = when (s) {
    SyncStatus.SYNCED -> Color(0xFF2E9D5B)
    SyncStatus.ERROR -> MaterialTheme.colorScheme.error
    SyncStatus.CONNECTING -> Palette.Brass
    else -> MaterialTheme.colorScheme.outline
}

private fun friendly(t: Throwable): String {
    val msg = t.message.orEmpty()
    return when {
        msg.contains("PERMISSION_DENIED", true) -> "שירות השיתוף סירב לגישה. בדקו שכללי Firestore פורסמו."
        msg.contains("UNAVAILABLE", true) || msg.contains("network", true) -> "אין חיבור לאינטרנט. התחברו ונסו שוב."
        msg.contains("CONFIGURATION_NOT_FOUND", true) || msg.contains("ADMIN_ONLY_OPERATION", true) ->
            "הכניסה האנונימית כבויה ב־Firebase. הפעילו אותה ב־Authentication → Sign-in method."
        msg.isNotBlank() -> msg
        else -> "משהו השתבש. נסו שוב."
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = cardColor) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
    }
}
