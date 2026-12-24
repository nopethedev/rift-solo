package com.nopethedev.riftsolo.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.nopethedev.riftsolo.core.sync.ServerProfile
import com.nopethedev.riftsolo.core.watch.WatchProfiles
import com.nopethedev.riftsolo.desktop.DesktopState

/** The website's avatar colours. */
private val COLORS = linkedMapOf(
    "violet" to Color(0xFF8B5CF6), "rose" to Color(0xFFFB7185), "amber" to Color(0xFFFBBF24), "emerald" to Color(0xFF34D399),
    "sky" to Color(0xFF38BDF8), "fuchsia" to Color(0xFFE879F9), "orange" to Color(0xFFFB923C), "teal" to Color(0xFF2DD4BF),
)

/** Your own Rift's profiles: use, add, rename, recolour and delete. */
@Composable
fun ProfilesDialog(app: DesktopState) {
    val list = app.managed.collectAsState().value ?: return
    val account by app.accounts.account.collectAsState()
    val state by app.profilePick.collectAsState()
    /** The profile being edited; a blank id for a new one. */
    var editing by remember { mutableStateOf<ServerProfile?>(null) }
    var name by remember { mutableStateOf("") }
    var color by remember { mutableStateOf("violet") }
    var pin by remember { mutableStateOf("") }
    fun edit(p: ServerProfile) { editing = p; name = p.name; color = p.avatar.substringAfter(':', "violet"); pin = "" }
    fun close() { editing = null; app.managed.value = null }

    AlertDialog(::close, containerColor = Rift.Surface,
        title = { Text(editing?.let { if (it.id.isEmpty()) "Add profile" else "Edit profile" } ?: "Profiles") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.width(360.dp)) {
                val p = editing
                if (p == null) {
                    list.all.forEach { item ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(28.dp).clip(CircleShape).background(COLORS[item.avatar.substringAfter(':')] ?: COLORS.getValue("violet")), contentAlignment = Alignment.Center) {
                                Text(item.name.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold)
                            }
                            Text("  " + item.name + (if (item.isKids) " · Kids" else "") + (if (item.id == account.profileId) " · in use" else ""), Modifier.weight(1f))
                            if (item.id != account.profileId) TextButton({
                                // One with a PIN asks for it first.
                                if (item.hasPin) edit(item) else app.chooseProfile(item, null)
                            }, enabled = !state.busy) { Text("Use") }
                            if (list.max != null) TextButton({ edit(item) }) { Text("Edit") }
                        }
                    }
                    if (list.max == null && !state.busy && state.error == null) Text("Update your Rift to add or change profiles here.", color = Rift.Muted)
                } else {
                    OutlinedTextField(name, { name = it.take(WatchProfiles.NAME_MAX) }, label = { Text("Name") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        COLORS.forEach { (key, c) ->
                            Box(Modifier.size(28.dp).clip(CircleShape).background(c).then(if (key == color) Modifier.border(3.dp, Rift.Text, CircleShape) else Modifier).clickable(onClickLabel = key) { color = key })
                        }
                    }
                    if (p.hasPin) OutlinedTextField(pin, { v -> pin = v.filter(Char::isDigit).take(4) }, label = { Text("Its PIN") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                    Row {
                        if (p.hasPin && p.id != account.profileId) TextButton({ app.chooseProfile(p, pin); editing = null }, enabled = pin.length == 4 && !state.busy) { Text("Use") }
                        if (p.id.isNotEmpty() && p.id != account.profileId) TextButton({ app.changeProfiles { app.sync.removeProfile(p.id, pin) }; editing = null }, enabled = (!p.hasPin || pin.length == 4) && !state.busy) { Text("Delete", color = Rift.Danger) }
                    }
                }
                if (state.busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                state.error?.let { Text(it, color = Rift.Danger) }
            }
        },
        confirmButton = {
            val p = editing
            if (p != null) Button({
                val avatar = p.avatar.substringBefore(':').ifEmpty { "smile" } + ":" + color
                app.changeProfiles { if (p.id.isEmpty()) app.sync.addProfile(name, avatar) else app.sync.editProfile(p.id, name, avatar, pin) }
                editing = null
            }, enabled = name.isNotBlank() && (!p.hasPin || pin.length == 4) && !state.busy, colors = ButtonDefaults.buttonColors(containerColor = Rift.Accent)) { Text("Save") }
            else if (list.max != null && list.all.size < list.max!!) Button({ edit(ServerProfile("", "")) }, colors = ButtonDefaults.buttonColors(containerColor = Rift.Accent)) { Text("Add profile") }
        },
        dismissButton = { TextButton({ if (editing != null) editing = null else close() }) { Text(if (editing != null) "Back" else "Close") } })
}
