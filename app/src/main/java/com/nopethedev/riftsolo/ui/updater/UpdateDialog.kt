package com.nopethedev.riftsolo.ui.updater

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nopethedev.riftsolo.ui.theme.Rift
import com.nopethedev.riftsolo.ui.tv.tvFocus
import com.nopethedev.riftsolo.updater.UpdateState

/**
 * Update prompt. Works with a phone touch screen and an Android TV remote: buttons carry the TV focus ring and the
 * primary button takes focus when the dialog opens. Back / dismiss chooses "Later".
 */
@Composable
fun UpdateDialog(state: UpdateState, onUpdate: () -> Unit, onLater: () -> Unit, onDismiss: () -> Unit) {
    when (state) {
        UpdateState.None -> Unit
        is UpdateState.Available -> {
            val c = state.candidate
            val focus = remember { FocusRequester() }
            LaunchedEffect(c.version) { runCatching { focus.requestFocus() } }
            AlertDialog(
                onDismissRequest = onLater,
                containerColor = Rift.Surface,
                title = { Text("Update available") },
                text = {
                    Column {
                        Text("Rift Solo ${c.version}", fontWeight = FontWeight.Bold, color = Rift.Text)
                        if (c.name.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(c.name, color = Rift.Muted)
                        }
                        if (c.notes.isNotBlank()) {
                            Spacer(Modifier.height(10.dp))
                            Text(c.notes, color = Rift.Text)
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = onUpdate,
                        modifier = Modifier.focusRequester(focus).tvFocus(RoundedCornerShape(12.dp), tag = "update-now", register = true),
                    ) { Text("Update", color = Rift.AccentLight, fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    TextButton(
                        onClick = onLater,
                        modifier = Modifier.tvFocus(RoundedCornerShape(12.dp), tag = "update-later", register = true),
                    ) { Text("Later", color = Rift.Muted) }
                },
            )
        }
        is UpdateState.NeedsPermission -> {
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            AlertDialog(
                onDismissRequest = onLater,
                containerColor = Rift.Surface,
                title = { Text("Allow installs") },
                text = { Text("Rift Solo needs permission to install apps. Allow it in Settings, then tap Try again.") },
                confirmButton = {
                    TextButton(
                        onClick = onUpdate,
                        modifier = Modifier.focusRequester(focus).tvFocus(RoundedCornerShape(12.dp), tag = "update-retry-perm", register = true),
                    ) { Text("Try again", color = Rift.AccentLight, fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    TextButton(
                        onClick = onLater,
                        modifier = Modifier.tvFocus(RoundedCornerShape(12.dp), tag = "update-later", register = true),
                    ) { Text("Later", color = Rift.Muted) }
                },
            )
        }
        is UpdateState.Downloading -> {
            val p = state.progress
            AlertDialog(
                onDismissRequest = {},
                containerColor = Rift.Surface,
                title = { Text("Downloading update") },
                text = {
                    Column {
                        Text(if (p != null) "Rift Solo ${state.candidate.version} · ${(p * 100).toInt()}%" else "Rift Solo ${state.candidate.version}")
                        Spacer(Modifier.height(12.dp))
                        if (p != null) LinearProgressIndicator(progress = { p.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth(), color = Rift.Accent)
                        else LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = Rift.Accent)
                    }
                },
                confirmButton = {},
            )
        }
        is UpdateState.Failed -> {
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            AlertDialog(
                onDismissRequest = onLater,
                containerColor = Rift.Surface,
                title = { Text("Update failed") },
                text = { Text(state.message) },
                confirmButton = {
                    TextButton(
                        onClick = onUpdate,
                        modifier = Modifier.focusRequester(focus).tvFocus(RoundedCornerShape(12.dp), tag = "update-retry", register = true),
                    ) { Text("Try again", color = Rift.AccentLight, fontWeight = FontWeight.Bold) }
                },
                dismissButton = {
                    TextButton(
                        onClick = onLater,
                        modifier = Modifier.tvFocus(RoundedCornerShape(12.dp), tag = "update-later", register = true),
                    ) { Text("Later", color = Rift.Muted) }
                },
            )
        }
    }
}
