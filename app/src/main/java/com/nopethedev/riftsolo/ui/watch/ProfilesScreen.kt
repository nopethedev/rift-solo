package com.nopethedev.riftsolo.ui.watch

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nopethedev.riftsolo.core.watch.WatchProfiles
import com.nopethedev.riftsolo.ui.components.AVATAR_COLORS
import com.nopethedev.riftsolo.ui.components.AVATAR_ICONS
import com.nopethedev.riftsolo.ui.components.Avatar
import com.nopethedev.riftsolo.ui.components.Spinner
import com.nopethedev.riftsolo.ui.onboarding.fieldColors
import com.nopethedev.riftsolo.ui.theme.Rift
import com.nopethedev.riftsolo.ui.tv.LocalIsTv
import com.nopethedev.riftsolo.ui.tv.TvKeyboard
import com.nopethedev.riftsolo.ui.tv.tvFocus

data class WatchProfileUi(val id: String, val name: String, val avatar: String, val kids: Boolean = false, val locked: Boolean = false, val removable: Boolean = false)

data class ProfilesUi(
    val open: Boolean = false,
    val profiles: List<WatchProfileUi> = emptyList(),
    val current: String? = null,
    val currentName: String? = null,
    /** From your own Rift. */
    val fromServer: Boolean = false,
    /** Signed in but no profile chosen yet: one has to be. */
    val mustPick: Boolean = false,
    val canAdd: Boolean = false,
    /** False for a Rift too old to change profiles from here. */
    val canEdit: Boolean = false,
    val dismissable: Boolean = true,
    val loading: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
) {
    val active: WatchProfileUi? get() = profiles.firstOrNull { it.id == current }
}

class ProfilesActions(
    val pick: (id: String, pin: String?) -> Unit = { _, _ -> },
    val add: (name: String, avatar: String) -> Unit = { _, _ -> },
    /** [pin] is the profile's own, when it has one. */
    val edit: (id: String, name: String, avatar: String, pin: String?) -> Unit = { _, _, _, _ -> },
    val remove: (id: String, pin: String?) -> Unit = { _, _ -> },
    val retry: () -> Unit = {},
    val close: () -> Unit = {},
    val settings: () -> Unit = {},
    val signOut: () -> Unit = {},
)

private const val NEW = ""
private val WEB_ICONS = setOf("smile", "ghost", "rocket", "cat", "bot", "crown", "flame", "gamepad", "heart", "star")

/** "Who's watching?", full screen, as on Netflix; used on TVs at launch and from the avatar in Watch. */
@Composable
fun ProfilesScreen(ui: ProfilesUi, actions: ProfilesActions) {
    var managing by remember { mutableStateOf(false) }
    /** The profile being edited; [NEW] for a new one. */
    var editing by remember { mutableStateOf<String?>(null) }
    var locked by remember { mutableStateOf<WatchProfileUi?>(null) }
    /** The PIN typed to edit a locked profile; the server checks it when the change is saved. */
    var editPin by remember { mutableStateOf<String?>(null) }
    BackHandler(ui.dismissable) { actions.close() }
    BackHandler(managing && editing == null) { managing = false }
    BackHandler(editing != null) { editing = null }
    BackHandler(locked != null) { locked = null }

    Box(Modifier.fillMaxSize().background(Rift.Bg).systemBarsPadding().imePadding(), contentAlignment = Alignment.Center) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val pinFor = locked
            val editId = editing
            when {
                pinFor != null -> PinPad(pinFor, ui.busy, ui.error, onPin = {
                    if (managing) { editPin = it; editing = pinFor.id; locked = null } else actions.pick(pinFor.id, it)
                }, onCancel = { locked = null })
                editId != null -> Editor(
                    ui.profiles.firstOrNull { it.id == editId },
                    onSave = { name, avatar -> if (editId == NEW) actions.add(name, avatar) else actions.edit(editId, name, avatar, editPin); editing = null },
                    onDelete = { actions.remove(editId, editPin); editing = null },
                    onCancel = { editing = null },
                    // Rift's website only draws these.
                    icons = if (ui.fromServer) AVATAR_ICONS.keys.filter { it in WEB_ICONS } else AVATAR_ICONS.keys.toList(),
                )
                else -> Tiles(ui, actions, managing, onManage = { managing = !managing }, onEdit = { editPin = null; editing = it }, onLocked = { locked = it })
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Tiles(ui: ProfilesUi, actions: ProfilesActions, managing: Boolean, onManage: () -> Unit, onEdit: (String) -> Unit, onLocked: (WatchProfileUi) -> Unit) {
    val tv = LocalIsTv.current
    val tile = if (tv) 112.dp else 96.dp
    val start = remember { FocusRequester() }
    val first = ui.active?.id ?: ui.profiles.firstOrNull()?.id
    // On a TV the remote starts on whoever watched last.
    if (tv && first != null) LaunchedEffect(first, managing) { kotlinx.coroutines.delay(100); runCatching { start.requestFocus() } }

    Text(if (managing) "Manage profiles" else "Who's watching?", fontSize = if (tv) 30.sp else 28.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    Spacer(Modifier.height(32.dp))
    if (ui.profiles.isEmpty() && ui.loading) Spinner(Modifier.size(40.dp))
    else if (ui.profiles.isEmpty() && ui.mustPick) Text("There are only Kids profiles here, and Watch isn't available for Kids yet.", color = Rift.Muted, fontSize = 14.sp, textAlign = TextAlign.Center)
    else FlowRow(
        Modifier.widthIn(max = if (tv) 820.dp else 360.dp),
        horizontalArrangement = Arrangement.spacedBy(if (tv) 24.dp else 20.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        ui.profiles.forEach { p ->
            Tile(tile, p.name, if (p.id == first) Modifier.focusRequester(start) else Modifier, label = if (p.kids) "Kids · music only" else null, enabled = !ui.busy, onClick = {
                when {
                    p.locked -> onLocked(p)
                    managing -> onEdit(p.id)
                    else -> actions.pick(p.id, null)
                }
            }) {
                Avatar(p.avatar, tile)
                if (managing) Box(Modifier.size(tile).background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Edit, "Edit", Modifier.size(32.dp), tint = Color.White) }
                if (p.locked) Box(Modifier.align(Alignment.BottomEnd).padding(6.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.7f)).padding(4.dp)) { Icon(Icons.Rounded.Lock, "PIN", Modifier.size(14.dp), tint = Color.White) }
            }
        }
        if (ui.canAdd) Tile(tile, "Add profile", onClick = { onEdit(NEW) }) {
            Box(Modifier.size(tile).border(2.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(tile * 0.28f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Add, null, Modifier.size(40.dp), tint = Rift.Muted)
            }
        }
    }
    Spacer(Modifier.height(28.dp))
    if (ui.busy) { Spinner(Modifier.size(24.dp)); Spacer(Modifier.height(12.dp)) }
    ui.error?.let { Text(it, color = Rift.Danger, fontSize = 14.sp, textAlign = TextAlign.Center); Spacer(Modifier.height(12.dp)) }
    if (ui.fromServer && !ui.canEdit && !ui.loading && ui.error == null) { Text("Update your Rift to add or change profiles here.", color = Rift.Muted, fontSize = 12.sp, textAlign = TextAlign.Center); Spacer(Modifier.height(16.dp)) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (ui.fromServer && ui.error != null) {
            Action("Try again", actions.retry)
            // The server is away: carry on as before rather than being stuck here.
            if (ui.profiles.isEmpty() && !ui.mustPick) Action("Continue as ${ui.currentName ?: "before"}", actions.close)
        }
        if (ui.canEdit) Action(if (managing) "Done" else "Manage profiles", onManage)
        if (ui.mustPick) Action("Sign out", actions.signOut) else Action("Settings", actions.settings)
    }
}

/** A square avatar with a name under it; it grows and gets a white ring when selected. */
@Composable
private fun Tile(size: Dp, name: String, modifier: Modifier = Modifier, label: String? = null, enabled: Boolean = true, onClick: () -> Unit, art: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.1f else 1f, spring(dampingRatio = 0.7f), label = "tile")
    val shape = RoundedCornerShape(size * 0.28f)
    Column(
        modifier.width(size + 8.dp).onFocusChanged { focused = it.isFocused }
            .clickable(remember { MutableInteractionSource() }, indication = null, enabled = enabled, onClickLabel = name, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.scale(scale).then(if (focused) Modifier.border(2.5.dp, Color.White, shape) else Modifier).clip(shape), content = art)
        Spacer(Modifier.height(12.dp))
        Text(name, color = if (focused || !LocalIsTv.current) Rift.Text else Rift.Muted, fontSize = 14.sp, fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (label != null) Text(label, color = Rift.Muted, fontSize = 10.sp, maxLines = 1)
    }
}

@Composable
private fun Action(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = false, enabled: Boolean = true) {
    var focused by remember { mutableStateOf(false) }
    val lit = focused || primary
    Box(
        modifier.onFocusChanged { focused = it.isFocused }.clip(CircleShape)
            .background(if (lit) Color.White.copy(alpha = if (enabled) 1f else 0.4f) else Color.Transparent)
            .border(1.dp, Color.White.copy(alpha = if (lit) 0f else 0.35f), CircleShape)
            // The primary button is white already, so it takes a ring to show the remote is on it.
            .then(if (primary) Modifier.tvFocus(CircleShape) else Modifier)
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 20.dp, vertical = 10.dp),
    ) { Text(label, color = if (lit) Color.Black else Rift.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
}

/** Four digits, typed with the remote or a finger; it goes off by itself after the fourth. */
@Composable
private fun PinPad(profile: WatchProfileUi, busy: Boolean, error: String?, onPin: (String) -> Unit, onCancel: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    val start = remember { FocusRequester() }
    val tv = LocalIsTv.current
    if (tv) LaunchedEffect(Unit) { kotlinx.coroutines.delay(100); runCatching { start.requestFocus() } }
    // A wrong PIN clears the dots for another go.
    LaunchedEffect(error) { if (error != null) pin = "" }

    Avatar(profile.avatar, 64.dp)
    Spacer(Modifier.height(12.dp))
    Text("Enter the PIN for ${profile.name}", fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    Spacer(Modifier.height(16.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(4) { i -> Box(Modifier.size(14.dp).clip(CircleShape).background(if (i < pin.length) Color.White else Color.White.copy(alpha = 0.2f))) }
    }
    Spacer(Modifier.height(10.dp))
    Box(Modifier.heightIn(min = 24.dp), contentAlignment = Alignment.Center) {
        if (busy) Spinner(Modifier.size(20.dp)) else if (error != null) Text(error, color = Rift.Danger, fontSize = 13.sp, textAlign = TextAlign.Center)
    }
    Spacer(Modifier.height(10.dp))
    val press = { d: String -> if (!busy && pin.length < 4) { pin += d; if (pin.length == 4) onPin(pin) } }
    listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("", "0", "<")).forEach { row ->
        Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { k ->
                if (k.isEmpty()) Spacer(Modifier.size(52.dp))
                else Box(
                    Modifier.size(52.dp).then(if (k == "1") Modifier.focusRequester(start) else Modifier).tvFocus(CircleShape).clip(CircleShape).background(Rift.Surface2)
                        .clickable(onClickLabel = if (k == "<") "Delete" else k) { if (k == "<") pin = pin.dropLast(1) else press(k) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (k == "<") Icon(Icons.AutoMirrored.Rounded.Backspace, "Delete", Modifier.size(20.dp), tint = Rift.Text)
                    else Text(k, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    Spacer(Modifier.height(4.dp))
    Action("Back", onCancel)
}

/** Name and picture of a profile. [profile] is null for a new one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Editor(profile: WatchProfileUi?, onSave: (String, String) -> Unit, onDelete: () -> Unit, onCancel: () -> Unit, icons: List<String>) {
    val tv = LocalIsTv.current
    var name by remember { mutableStateOf(profile?.name.orEmpty()) }
    val parts = (profile?.avatar ?: "star:rose").split(":")
    var icon by remember { mutableStateOf(parts.getOrElse(0) { "star" }) }
    var color by remember { mutableStateOf(parts.getOrElse(1) { "rose" }) }
    var deleting by remember { mutableStateOf(false) }
    val start = remember { FocusRequester() }
    if (tv) LaunchedEffect(Unit) { kotlinx.coroutines.delay(100); runCatching { start.requestFocus() } }

    val avatar = "$icon:$color"
    val pictures: @Composable () -> Unit = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            FlowRow(Modifier.widthIn(max = if (tv) 260.dp else 360.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                icons.forEach { k ->
                    Box(Modifier.tvFocus(RoundedCornerShape(12.dp)).clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = k) { icon = k }.alphaUnless(k == icon)) { Avatar("$k:$color", 40.dp) }
                }
            }
            Spacer(Modifier.height(14.dp))
            FlowRow(Modifier.widthIn(max = if (tv) 260.dp else 360.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AVATAR_COLORS.forEach { (k, c) ->
                    Box(
                        Modifier.tvFocus(CircleShape).size(30.dp).clip(CircleShape).background(c.first)
                            .then(if (k == color) Modifier.border(3.dp, Rift.Text, CircleShape) else Modifier).clickable(onClickLabel = k) { color = k },
                    )
                }
            }
        }
    }

    Text(if (profile == null) "Add profile" else "Edit profile", fontSize = 24.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(16.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Avatar(avatar, 64.dp)
        Spacer(Modifier.width(16.dp))
        if (tv) Text(name.ifBlank { "Name" }, Modifier.width(280.dp), color = if (name.isBlank()) Rift.Muted else Rift.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        else OutlinedTextField(name, { name = it.take(WatchProfiles.NAME_MAX) }, Modifier.width(220.dp), label = { Text("Name") }, singleLine = true, shape = RoundedCornerShape(12.dp), colors = fieldColors())
    }
    Spacer(Modifier.height(16.dp))
    // A TV is wide and short: the keyboard and the pictures go side by side.
    if (tv) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        TvKeyboard(
            // The keys are lower-case; each word of a name starts with a capital.
            onKey = { k -> name = (name + if (name.isEmpty() || name.endsWith(" ")) k.uppercase() else k).take(WatchProfiles.NAME_MAX) },
            onBackspace = { name = name.dropLast(1) }, onClear = { name = "" },
            focusRequester = start, done = "Save", onDone = { if (name.isNotBlank()) onSave(name, avatar) },
        )
        pictures()
    } else pictures()
    Spacer(Modifier.height(20.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        // The TV keyboard has its own Save key.
        if (!tv) Action("Save", { onSave(name, avatar) }, primary = name.isNotBlank(), enabled = name.isNotBlank())
        Action("Cancel", onCancel)
        if (profile?.removable == true) Action(if (deleting) "Delete for good?" else "Delete", { if (deleting) onDelete() else deleting = true })
    }
}

/** The unpicked pictures are faded. */
private fun Modifier.alphaUnless(picked: Boolean): Modifier = if (picked) this else this.then(Modifier.alpha(0.4f))
