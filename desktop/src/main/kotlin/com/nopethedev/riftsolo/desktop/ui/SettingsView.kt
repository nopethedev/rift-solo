package com.nopethedev.riftsolo.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.nopethedev.riftsolo.core.theme.Themes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nopethedev.riftsolo.core.EngineChoice
import com.nopethedev.riftsolo.core.engine.NodeParser
import com.nopethedev.riftsolo.desktop.BuildInfo
import com.nopethedev.riftsolo.desktop.DesktopState
import kotlinx.coroutines.launch

@Composable
fun SettingsView(app: DesktopState) {
    val s by app.settings.collectAsState()
    val scope = rememberCoroutineScope()
    var cacheBytes by remember { mutableStateOf(-1L) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 32.dp, vertical = 8.dp)) {
        item { TopBar(app, "Settings") }
        item {
            Group("Theme") {
                Text("Accent colour", fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                    Themes.accents.forEach { a ->
                        val on = s.accent == a.id
                        Column(Modifier.width(64.dp).clip(RoundedCornerShape(10.dp)).clickable { app.updateSettings { it.copy(accent = a.id) } }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(36.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(a.light), Color(a.dark)))).then(if (on) Modifier.border(2.dp, Color.White, CircleShape) else Modifier),
                                contentAlignment = Alignment.Center) { if (on) Icon(Icons.Rounded.Check, null, Modifier.size(18.dp), tint = Color.White) }
                            Text(a.label, style = MaterialTheme.typography.labelSmall, color = if (on) Rift.Text else Rift.Muted, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
                Text("Background", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Themes.backgrounds.forEach { b ->
                        if (s.background == b.id) Button({}, colors = ButtonDefaults.buttonColors(containerColor = Rift.Accent)) { Text(b.label) }
                        else OutlinedButton({ app.updateSettings { it.copy(background = b.id) } }) { Text(b.label) }
                    }
                }
            }
        }
        item {
            Group("Discord") {
                Toggle("Show what you're listening to", "Rich presence: \"Listening to\" with the song, artist, cover and time. Discord has to be running on this computer.", s.discordPresence) { on -> app.updateSettings { it.copy(discordPresence = on) } }
                Text(app.discord.status, style = MaterialTheme.typography.bodySmall, color = Rift.Muted)
            }
        }
        item {
            Group("Lyrics") {
                Text("Where lyrics come from. Best available asks your Lavalink node's lyrics plugin (LavaLyrics / java-lyrics-plugin) and falls back to LRCLIB, preferring timed lyrics.", style = MaterialTheme.typography.bodySmall, color = Rift.Muted)
                androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    com.nopethedev.riftsolo.core.lyrics.LyricsService.Source.entries.forEach { src ->
                        androidx.compose.material3.FilterChip(s.lyricsSource == src.id, { app.updateSettings { it.copy(lyricsSource = src.id) } }, { Text(src.label) })
                    }
                }
            }
        }
        item {
            Group("Playback") {
                Toggle("Allow all songs", "You confirm you may listen to what the sources return. Needed to play.", s.allowAllSongs) { on -> app.updateSettings { it.copy(allowAllSongs = on) } }
                Text("Search engine", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(EngineChoice.LAVALINK to "Lavalink", EngineChoice.AUTO to "Auto", EngineChoice.PHONE to "This computer only").forEach { (e, label) ->
                        if (s.engine == e) Button({}, colors = ButtonDefaults.buttonColors(containerColor = Rift.Accent)) { Text(label) } else OutlinedButton({ app.updateSettings { it.copy(engine = e) } }) { Text(label) }
                    }
                }
            }
        }
        item {
            Group("Lavalink nodes") {
                s.nodes.forEach { n ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Text(n.name); Text(n.url, style = MaterialTheme.typography.bodySmall, color = Rift.Muted) }
                        Switch(n.enabled, { on -> app.updateSettings { st -> st.copy(nodes = st.nodes.map { if (it.id == n.id) it.copy(enabled = on) else it }) } }, colors = SwitchDefaults.colors(checkedTrackColor = Rift.Accent))
                    }
                }
                var add by remember { mutableStateOf("") }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    OutlinedTextField(add, { add = it }, Modifier.weight(1f), singleLine = true, placeholder = { Text("Add a node: host:port password, or a JSON list") })
                    Spacer(Modifier.width(8.dp))
                    TextButton({ val n = NodeParser.parse(add); if (n.isNotEmpty()) { app.updateSettings { it.copy(nodes = it.nodes + n) }; add = "" } }) { Text("Add") }
                }
            }
        }
        item {
            Group("Cache") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (cacheBytes < 0) "Searches, similar songs and stream links are kept so busy nodes aren't asked twice." else "%.1f MB".format(cacheBytes / 1048576.0), Modifier.weight(1f), color = Rift.Muted)
                    TextButton({ scope.launch { cacheBytes = app.cache.sizeBytes() } }) { Text("Size") }
                    TextButton({ scope.launch { app.cache.clear(); cacheBytes = app.cache.sizeBytes() } }) { Text("Clear") }
                }
            }
        }
        item { Text("Rift Solo ${prettyVersion(BuildInfo.version)} for desktop", Modifier.padding(vertical = 24.dp), color = Rift.Muted, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
internal fun Group(title: String, content: @Composable () -> Unit) {
    Column(Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(top = 16.dp).clip(RoundedCornerShape(12.dp)).background(Rift.Surface).padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        content()
    }
}

@Composable
internal fun Toggle(title: String, sub: String, on: Boolean, set: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title); Text(sub, style = MaterialTheme.typography.bodySmall, color = Rift.Muted) }
        Switch(on, set, colors = SwitchDefaults.colors(checkedTrackColor = Rift.Accent))
    }
}
