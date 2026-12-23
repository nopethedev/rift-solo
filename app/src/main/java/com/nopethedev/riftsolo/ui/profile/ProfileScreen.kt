package com.nopethedev.riftsolo.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material3.IconButton
import com.nopethedev.riftsolo.core.theme.Themes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nopethedev.riftsolo.core.EngineChoice
import com.nopethedev.riftsolo.core.GENRES
import com.nopethedev.riftsolo.core.SourceProvider
import com.nopethedev.riftsolo.core.engine.ComponentId
import com.nopethedev.riftsolo.core.engine.ComponentState
import com.nopethedev.riftsolo.core.engine.LavalinkNode
import com.nopethedev.riftsolo.core.engine.NodeStatus
import com.nopethedev.riftsolo.ui.components.NodeActions
import com.nopethedev.riftsolo.ui.components.NodeList
import com.nopethedev.riftsolo.ui.components.Avatar
import com.nopethedev.riftsolo.ui.components.Logo
import com.nopethedev.riftsolo.ui.onboarding.ComponentRow
import com.nopethedev.riftsolo.ui.onboarding.SmallTextButton
import com.nopethedev.riftsolo.ui.theme.Rift
import com.nopethedev.riftsolo.ui.tv.LocalIsTv
import com.nopethedev.riftsolo.ui.tv.tvFocus
import com.nopethedev.riftsolo.core.taste.Taste
import com.nopethedev.riftsolo.core.taste.TasteProfile
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.CheckCircle

data class ProfileState(
    val name: String = "",
    val avatar: String = "headphones:violet",
    val genres: Set<String> = emptySet(),
    val liked: Int = 0,
    val playlists: Int = 0,
    val plays: Int = 0,
    val engine: EngineChoice = EngineChoice.LAVALINK,
    val providers: Set<String> = emptySet(),
    val nodes: List<LavalinkNode> = emptyList(),
    val nodeStatus: Map<String, NodeStatus> = emptyMap(),
    val components: Map<ComponentId, ComponentState> = emptyMap(),
    val allowAllSongs: Boolean = false,
    val version: String = "1.3.0-beta",
    val taste: TasteProfile = TasteProfile(),
    val batteryUnrestricted: Boolean = true,
    val notificationsAllowed: Boolean = true,
    val cacheBytes: Long = -1,
    val account: AccountUi = AccountUi(),
    val liquidGlass: Boolean = false,
    val lyricsSource: String = "auto",
    val accent: String = "violet",
    val background: String = "dark",
)

class ProfileActions(
    val engine: (EngineChoice) -> Unit = {},
    val provider: (String, Boolean) -> Unit = { _, _ -> },
    val nodes: NodeActions = NodeActions(),
    val testExtractor: () -> Unit = {},
    val allowAllSongs: (Boolean) -> Unit = {},
    val editProfile: () -> Unit = {},
    val switchProfile: () -> Unit = {},
    val fixBattery: () -> Unit = {},
    val allowNotifications: () -> Unit = {},
    val clearCache: () -> Unit = {},
    val account: AccountActions = AccountActions(),
    val liquidGlass: (Boolean) -> Unit = {},
    val lyricsSource: (String) -> Unit = {},
    val accent: (String) -> Unit = {},
    val background: (String) -> Unit = {},
    val openSettings: () -> Unit = {},
    val closeSettings: () -> Unit = {},
    val openLink: (String) -> Unit = {},
)

const val GITHUB_URL = "https://github.com/nopethedev/rift-solo"

/** "1.2.0-beta" → "Beta 1.2.0". */
fun prettyVersion(v: String) = if (v.endsWith("-beta")) "Beta ${v.removeSuffix("-beta")}" else v

@Composable
fun ProfileScreen(state: ProfileState, actions: ProfileActions, contentPadding: PaddingValues, modifier: Modifier = Modifier) {
    LazyColumn(modifier.fillMaxSize(), contentPadding = contentPadding) {
        item {
            Column(
                Modifier.fillMaxWidth().statusBarsPadding().padding(20.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(state.avatar, 88.dp)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text("PROFILE", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                        Text(state.name.ifBlank { "Listener" }, style = MaterialTheme.typography.headlineMedium)
                        Text(GENRES.filter { it.id in state.genres }.joinToString(" · ") { it.label }, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f), maxLines = 1)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Stat("${state.liked}", "Liked", Modifier.weight(1f)); Stat("${state.playlists}", "Playlists", Modifier.weight(1f)); Stat("${state.plays}", "Plays", Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(actions.editProfile, shape = RoundedCornerShape(50)) { Icon(Icons.Rounded.Edit, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Edit profile") }
                    OutlinedButton(actions.switchProfile, shape = RoundedCornerShape(50)) { Icon(Icons.Rounded.SwitchAccount, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Who's watching") }
                }
            }
        }
        item {
            Header(Icons.Rounded.AccountCircle, "Account")
            AccountCard(state.account, actions.account, Modifier.padding(horizontal = 16.dp))
        }
        item { TasteSection(state.taste) }
        item {
            Column(Modifier.padding(horizontal = 16.dp).padding(top = 24.dp)) {
                NavRow(Icons.Rounded.Settings, "Settings", "Theme, playback, Lavalink nodes, cache", actions.openSettings)
            }
        }
        item {
            Header(Icons.Rounded.Info, "About")
            Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Rift.Surface).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Logo(24.dp, 18.sp)
                    Spacer(Modifier.weight(1f))
                    Text(prettyVersion(state.version), Modifier.clip(RoundedCornerShape(50)).background(Rift.Accent.copy(alpha = 0.2f)).padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium, color = Rift.AccentPale)
                }
                Spacer(Modifier.height(10.dp))
                Text("Music and movies, on your phone, TV and PC. Free and open source.",
                    style = MaterialTheme.typography.bodySmall, color = Rift.Muted)
                Spacer(Modifier.height(12.dp))
                NavRow(Icons.Rounded.Code, "GitHub", "nopethedev/rift-solo · source, releases, issues", { actions.openLink(GITHUB_URL) }, external = true)
                NavRow(Icons.Rounded.BugReport, "Report a bug", "Opens an issue on GitHub", { actions.openLink("$GITHUB_URL/issues/new") }, external = true)
            }
        }
    }
}

@Composable
fun SettingsScreen(state: ProfileState, actions: ProfileActions, contentPadding: PaddingValues, modifier: Modifier = Modifier) {
    LazyColumn(modifier.fillMaxSize(), contentPadding = contentPadding) {
        item {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(actions.closeSettings) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                Text("Settings", style = MaterialTheme.typography.headlineSmall)
            }
        }
        item {
            Header(Icons.Rounded.Palette, "Theme")
            ThemePicker(state.accent, state.background, actions.accent, actions.background)
        }
        item {
            Header(Icons.Rounded.AutoAwesome, "Appearance")
            Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Liquid glass")
                    Text(if (com.nopethedev.riftsolo.ui.tv.LocalIsTv.current) "Accent glows behind the screen and a glass player bar. No live blur, so the remote stays quick." else "Glass navigation bar that bends what scrolls under it. Best on Android 13+; uses a little more battery.", style = MaterialTheme.typography.bodySmall, color = Rift.Muted)
                }
                Switch(state.liquidGlass, actions.liquidGlass, colors = SwitchDefaults.colors(checkedTrackColor = Rift.Accent))
            }
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text("Lyrics source")
                Text("Best available asks your Lavalink node's lyrics plugin, then LRCLIB for timed lyrics.", style = MaterialTheme.typography.bodySmall, color = Rift.Muted)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.nopethedev.riftsolo.core.lyrics.LyricsService.Source.entries.forEach { src ->
                        androidx.compose.material3.FilterChip(state.lyricsSource == src.id, { actions.lyricsSource(src.id) },
                            { Text(when (src.id) { "auto" -> "Best"; "lavalink" -> "Lavalink"; else -> "LRCLIB" }) })
                    }
                }
            }
        }
        item {
            Header(Icons.Rounded.BatteryChargingFull, "Background playback")
            Column(Modifier.padding(horizontal = 16.dp)) {
                SettingRow("Run in the background", if (state.batteryUnrestricted) "Unrestricted: music keeps playing with the screen off" else "Android may stop the music when the screen is off", state.batteryUnrestricted, actions.fixBattery)
                SettingRow("Player notification", if (state.notificationsAllowed) "Controls on the lock screen" else "Off: no lock-screen controls", state.notificationsAllowed, actions.allowNotifications)
            }
        }
        item {
            Header(Icons.Rounded.Tune, "Playback engine")
            Column(Modifier.padding(horizontal = 16.dp)) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    val opts = listOf(EngineChoice.LAVALINK to "Lavalink", EngineChoice.AUTO to "Auto", EngineChoice.PHONE to "Phone only")
                    opts.forEachIndexed { i, (e, label) ->
                        SegmentedButton(state.engine == e, { actions.engine(e) }, SegmentedButtonDefaults.itemShape(i, opts.size),
                            colors = SegmentedButtonDefaults.colors(activeContainerColor = Rift.Accent.copy(alpha = 0.35f), activeContentColor = Color.White, inactiveContainerColor = Rift.Surface)) { Text(label) }
                    }
                }
                Text(
                    when (state.engine) {
                        EngineChoice.PHONE -> "Search YouTube Music and SoundCloud from this phone, without a node."
                        EngineChoice.AUTO -> "Search the Lavalink nodes first, fall back to searching from this phone if they're all down."
                        EngineChoice.LAVALINK -> "Recommended. Search only through the Lavalink nodes. Audio is extracted on the phone."
                    }, Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodySmall, color = Rift.Muted,
                )
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Allow all songs")
                        Text("You confirm you may listen to what the sources return. Needed to play.", style = MaterialTheme.typography.bodySmall, color = Rift.Muted)
                    }
                    Switch(state.allowAllSongs, actions.allowAllSongs, colors = SwitchDefaults.colors(checkedTrackColor = Rift.Accent))
                }
                Text("Sources for phone search", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                SourceProvider.entries.forEach { p ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(p.label, Modifier.weight(1f))
                        Switch(p.id in state.providers, { actions.provider(p.id, it) }, colors = SwitchDefaults.colors(checkedTrackColor = Rift.Accent))
                    }
                }
            }
        }
        if (state.engine != EngineChoice.PHONE) item {
            Header(Icons.Rounded.CloudSync, "Lavalink nodes")
            Column(Modifier.padding(horizontal = 16.dp)) {
                val online = state.nodes.count { it.enabled && state.nodeStatus[it.id] is NodeStatus.Online }
                Text("${state.nodes.count { it.enabled }} enabled · $online online. Searched in order, offline ones skipped.", style = MaterialTheme.typography.bodySmall, color = Rift.Muted, modifier = Modifier.padding(bottom = 10.dp))
                NodeList(state.nodes, state.nodeStatus, actions.nodes)
            }
        }
        item {
            Header(Icons.Rounded.Info, "Components")
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ComponentRow(ComponentId.EXTRACTOR, state.components[ComponentId.EXTRACTOR] ?: ComponentState.Idle) { SmallTextButton("Test", actions.testExtractor) }
            }
        }
        item {
            Header(Icons.Rounded.Storage, "Cache")
            Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (state.cacheBytes < 0) "…" else formatBytes(state.cacheBytes))
                    Text("Searches, similar songs, Spotify matches and stream links are kept so busy nodes aren't asked twice.", style = MaterialTheme.typography.bodySmall, color = Rift.Muted)
                }
                SmallTextButton("Clear", actions.clearCache)
            }
        }
        item {
            Text("Rift Solo ${prettyVersion(state.version)}", Modifier.fillMaxWidth().padding(24.dp), style = MaterialTheme.typography.bodySmall, color = Rift.Muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ThemePicker(accent: String, background: String, onAccent: (String) -> Unit, onBackground: (String) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        Text("Accent colour", style = MaterialTheme.typography.labelLarge, color = Rift.Muted)
        Spacer(Modifier.height(10.dp))
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Themes.accents.forEach { a ->
                val on = a.id == accent
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(56.dp).clip(RoundedCornerShape(12.dp)).tvFocus(RoundedCornerShape(12.dp), tag = "accent-${a.id}", register = true).clickable { onAccent(a.id) }.padding(vertical = 4.dp)) {
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(a.light), Color(a.dark))))
                            .then(if (on) Modifier.border(2.dp, Color.White, CircleShape) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) { if (on) Icon(Icons.Rounded.Check, null, Modifier.size(20.dp), tint = Color.White) }
                    Spacer(Modifier.height(4.dp))
                    Text(a.label, style = MaterialTheme.typography.labelSmall, color = if (on) Rift.Text else Rift.Muted)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("Background", style = MaterialTheme.typography.labelLarge, color = Rift.Muted)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Themes.backgrounds.forEach { b ->
                val on = b.id == background
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Color(b.bg)).border(if (on) 2.dp else 1.dp, if (on) Rift.Accent else Rift.Line, RoundedCornerShape(12.dp))
                        .tvFocus(RoundedCornerShape(12.dp), tag = "bg-${b.id}", register = true).clickable { onBackground(b.id) }.padding(10.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.size(14.dp).clip(CircleShape).background(Color(b.surface)))
                        Box(Modifier.size(14.dp).clip(CircleShape).background(Color(b.surface2)))
                        Box(Modifier.size(14.dp).clip(CircleShape).background(Rift.Accent))
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(b.label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun NavRow(icon: ImageVector, title: String, sub: String, onClick: () -> Unit, external: Boolean = false) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).tvFocus(RoundedCornerShape(14.dp), tag = "nav-$title", register = true).clickable(onClick = onClick).padding(vertical = 10.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Rift.Accent.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(22.dp), tint = Rift.AccentLight)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = Rift.Muted, maxLines = 1)
        }
        Icon(if (external) Icons.AutoMirrored.Rounded.OpenInNew else Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(20.dp), tint = Rift.Muted)
    }
}

@Composable
private fun Header(icon: ImageVector, title: String) {
    Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(20.dp), tint = Rift.AccentLight)
        Spacer(Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.07f)).padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
        Text(label, style = MaterialTheme.typography.bodySmall, color = Rift.Muted)
    }
}


@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun TasteSection(t: TasteProfile) {
    Header(Icons.Rounded.Insights, "Your taste")
    Column(Modifier.padding(horizontal = 16.dp)) {
        if (t.topArtists.isEmpty()) {
            Text("Play, like and skip a few songs and this fills in. Your home feed and suggestions are built from it.", style = MaterialTheme.typography.bodySmall, color = Rift.Muted)
        } else {
            Text("Top artists", style = MaterialTheme.typography.labelLarge, color = Rift.Muted)
            Spacer(Modifier.height(8.dp))
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                t.topArtists.take(8).forEach { (a, _) ->
                    Text(a.split(" ").joinToString(" ") { w -> w.replaceFirstChar(Char::uppercase) }, Modifier.clip(RoundedCornerShape(50)).background(Rift.Surface2).padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        if (t.topGenres.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text("Genres", style = MaterialTheme.typography.labelLarge, color = Rift.Muted)
            t.topGenres.take(5).forEach { (g, v) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(Taste.genreLabel(g), Modifier.width(96.dp), style = MaterialTheme.typography.bodyMedium)
                    Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(50)).background(Rift.Surface2)) {
                        Box(Modifier.fillMaxWidth(v.toFloat().coerceIn(0.04f, 1f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(Rift.AccentLight))
                    }
                }
            }
        }
        if (t.signals > 0) Text("Learned from ${t.signals} likes, plays and skips", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = Rift.Muted)
    }
}

@Composable
private fun SettingRow(title: String, sub: String, ok: Boolean, fix: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = if (ok) Rift.Muted else Rift.Danger)
        }
        if (ok) Icon(Icons.Rounded.CheckCircle, null, tint = Rift.Success) else SmallTextButton("Fix", fix)
    }
}

private fun formatBytes(b: Long) = when {
    b < 1024 -> "$b B"
    b < 1024 * 1024 -> "%.0f KB".format(b / 1024.0)
    else -> "%.1f MB".format(b / 1024.0 / 1024.0)
}
