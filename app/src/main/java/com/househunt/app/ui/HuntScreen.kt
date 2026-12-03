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
            error = "Add your name first, so your partner sees who added what."
            return false
        }
        if (name.trim() != vm.userName) vm.updateUserName(name)
        return true
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Hunt together") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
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
                "Share one list with your partner. Houses, photos, ratings and notes update on both phones as you go.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // ---- Your name ----
            Card {
                Text("Your name", style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(name.ifBlank { "?" }, size = 44.dp)
                    Spacer(Modifier.width(12.dp))
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it; error = null },
                        placeholder = { Text("e.g. Dana") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        modifier = Modifier.weight(1f),
                    )
                }
                if (name.isNotBlank() && name.trim() != vm.userName) {
                    TextButton(onClick = { saveName() }) { Text("Save name") }
                }
            }

            when {
                state.status == SyncStatus.NOT_CONFIGURED -> Card {
                    Text("Sharing is almost ready", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "This version of the app doesn't have its sharing service connected yet. The next update turns it on. Your houses are safe on this phone in the meantime.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                state.code == null -> {
                    // ---- Start ----
                    Card {
                        Text("Start a shared hunt", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Your current houses move into the shared hunt. You'll get a code to send to your partner.",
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
                        ) { Text("Start a shared hunt") }
                    }

                    // ---- Join ----
                    Card {
                        Text("Join your partner's hunt", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Enter the code they sent you. Houses already on this phone are added to the shared hunt.",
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
                        ) { Text("Join hunt") }
                    }
                }

                else -> InHunt(state, vm.userName, context, onLeave = { confirmLeave = true })
            }

            if (busy) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Connecting…")
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Leave the shared hunt?") },
            text = { Text("This phone stops syncing. The houses already here stay, and your partner keeps the shared list.") },
            confirmButton = {
                TextButton(onClick = { confirmLeave = false; vm.sync.leaveHunt() }) {
                    Text("Leave hunt", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Stay") } },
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
                "Waiting for ${state.pendingPhotos} photo(s) from the other phone.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text("In this hunt", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        state.members.forEach { m ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(m, size = 36.dp)
                Spacer(Modifier.width(12.dp))
                Text(if (m == me) "$m (you)" else m, style = MaterialTheme.typography.bodyLarge)
            }
        }
        if (state.members.size < 2) {
            Text("Your partner hasn't joined yet. Send them the code below.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    Card {
        Text("Invite code", style = MaterialTheme.typography.titleMedium)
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
                onClick = { context.shareText("Join our house hunt", inviteText(code)) },
                colors = ButtonDefaults.buttonColors(containerColor = Palette.Ink, contentColor = Color.White),
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("  Send invite")
            }
            OutlinedButton(onClick = { copy(context, code) }, modifier = Modifier.height(48.dp)) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("  Copy")
            }
        }
        Text(
            "Anyone with this code can see and edit the hunt, so only send it to people you trust.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    TextButton(onClick = onLeave) { Text("Leave shared hunt", color = MaterialTheme.colorScheme.error) }
}

fun inviteText(code: String) = buildString {
    appendLine("Join our house hunt in House Hunt 🏠")
    appendLine("Code: $code")
    appendLine()
    appendLine("1. Install the app: $APK_LINK")
    appendLine("2. Open it, tap the people icon, then Join your partner's hunt.")
    append("Or share this message to House Hunt and it fills in the code for you.")
}

private fun copy(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("House Hunt code", text))
    Toast.makeText(context, "Code copied", Toast.LENGTH_SHORT).show()
}

private fun statusText(s: SyncState) = when (s.status) {
    SyncStatus.SYNCED -> "Synced"
    SyncStatus.CONNECTING -> "Connecting…"
    SyncStatus.OFFLINE -> "Offline. Changes will sync when you're back online"
    SyncStatus.ERROR -> "Sync problem"
    else -> "Not syncing"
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
        msg.contains("PERMISSION_DENIED", true) -> "The sharing service refused access. Check the Firestore rules were published."
        msg.contains("UNAVAILABLE", true) || msg.contains("network", true) -> "No internet connection. Connect and try again."
        msg.contains("CONFIGURATION_NOT_FOUND", true) || msg.contains("ADMIN_ONLY_OPERATION", true) ->
            "Anonymous sign-in is turned off in Firebase. Turn it on under Authentication → Sign-in method."
        msg.isNotBlank() -> msg
        else -> "Something went wrong. Try again."
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = cardColor) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
    }
}
