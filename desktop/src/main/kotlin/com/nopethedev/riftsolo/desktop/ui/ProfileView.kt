package com.nopethedev.riftsolo.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nopethedev.riftsolo.core.sync.SyncManager
import com.nopethedev.riftsolo.desktop.BuildInfo
import com.nopethedev.riftsolo.desktop.DesktopState
import com.nopethedev.riftsolo.desktop.Screen
import kotlinx.coroutines.launch

const val GITHUB_URL = "https://github.com/nopethedev/rift-solo"

/** "1.2.0-beta" → "Beta 1.2.0". */
fun prettyVersion(v: String) = if (v.endsWith("-beta")) "Beta ${v.removeSuffix("-beta")}" else v

/** You: name, stats, account and taste; then Settings, then About and GitHub. */
@Composable
fun ProfileView(app: DesktopState) {
    val s by app.settings.collectAsState()
    val account by app.accounts.account.collectAsState()
    val sync by app.sync.state.collectAsState()
    val taste by app.taste.collectAsState()
    val library by app.library.library.collectAsState()
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current
    LazyColumn(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Rift.Glow, Rift.Bg), 0f, 700f)), contentPadding = PaddingValues(horizontal = 32.dp, vertical = 8.dp)) {
        item { TopBar(app, null) }
        item {
            Row(Modifier.padding(top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(120.dp).clip(RoundedCornerShape(50)).background(Brush.linearGradient(listOf(Rift.AccentLight, Rift.AccentDark))), contentAlignment = Alignment.Center) {
                    Text(s.name.trim().take(1).uppercase().ifBlank { "♪" }, fontSize = 48.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                }
                Spacer(Modifier.width(24.dp))
                Column {
                    Text("Profile", style = MaterialTheme.typography.labelLarge, color = Rift.Muted)
                    Text(s.name.ifBlank { "Listener" }, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold)
                    Text("${library.liked.size} liked · ${library.playlists.size} playlists · ${library.plays} plays", color = Rift.Muted)
                }
            }
        }
        item {
            Group("Account") {
                if (!account.signedIn) {
                    Text("Sync your library with your phone: through a Rift account, or through your own Rift server.", color = Rift.Muted)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button({ app.openAuth(true) }, colors = ButtonDefaults.buttonColors(containerColor = Rift.Accent)) { Text("Sign up") }
                        OutlinedButton({ app.openAuth(false) }) { Text("Sign in") }
                    }
                } else {
                    Text(if (account.ownServer) listOfNotNull(account.email, account.profileName).joinToString(" · ") + " · your Rift" else account.email.orEmpty(), fontWeight = FontWeight.SemiBold)
                    Text(when {
                        sync is SyncManager.State.Syncing -> "Syncing…"
                        account.lastError != null -> account.lastError!!
                        account.lastSyncAt > 0 -> "Synced ${java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(account.lastSyncAt))} · ${account.serverUrl.substringAfter("://")}"
                        else -> "Not synced yet"
                    }, color = if (account.lastError != null) Rift.Danger else Rift.Muted)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton({ scope.launch { app.sync.sync() } }) { Text("Sync now") }
                        if (account.ownServer) TextButton(app::openProfiles) { Text("Profiles") }
                        TextButton({ scope.launch { app.sync.signOut() } }) { Text("Sign out") }
                        if (!account.ownServer) TextButton({ scope.launch { runCatching { app.sync.deleteAccount() } } }) { Text("Delete account", color = Rift.Danger) }
                    }
                }
                if (!account.ownServer) Toggle("Share cache anonymously", "Search results and song links are shared with other Rift Solo users (no account or history attached), so busy Lavalink nodes are asked less.", account.shareCache) { app.sync.setShareCache(it) }
            }
        }
        item {
            Group("Your taste") {
                if (taste.topArtists.isEmpty()) Text("Play, like and skip a few songs and this fills in.", color = Rift.Muted)
                else Text("Top artists: " + taste.topArtists.take(8).joinToString(", ") { it.first.split(" ").joinToString(" ") { w -> w.replaceFirstChar(Char::uppercase) } }, color = Rift.Muted)
            }
        }
        item {
            Column(Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(top = 16.dp).clip(RoundedCornerShape(12.dp)).background(Rift.Surface).padding(8.dp)) {
                LinkRow(Icons.Rounded.Settings, "Settings", "Theme, Discord, lyrics, playback, Lavalink nodes, cache") { app.go(Screen.Settings) }
            }
        }
        item {
            Group("About") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)).background(Brush.linearGradient(listOf(Rift.AccentLight, Rift.AccentDark))))
                    Spacer(Modifier.width(10.dp))
                    Text("Rift Solo", fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                    Text(prettyVersion(BuildInfo.version), Modifier.clip(RoundedCornerShape(50)).background(Rift.Accent.copy(alpha = 0.2f)).padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium, color = Rift.AccentPale)
                }
                Text("The lightweight, portable Rift. Search through Lavalink nodes, play straight from the source, and keep your likes and playlists in sync between your phone and PC. Free and open source.",
                    style = MaterialTheme.typography.bodySmall, color = Rift.Muted)
                LinkRow(Icons.Rounded.Code, "GitHub", "nopethedev/rift-solo · source, releases, issues", external = true) { runCatching { uri.openUri(GITHUB_URL) } }
                LinkRow(Icons.Rounded.BugReport, "Report a bug", "Opens an issue on GitHub", external = true) { runCatching { uri.openUri("$GITHUB_URL/issues/new") } }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun LinkRow(icon: ImageVector, title: String, sub: String, external: Boolean = false, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(Rift.Accent.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(20.dp), tint = Rift.AccentLight) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) { Text(title, fontWeight = FontWeight.SemiBold); Text(sub, style = MaterialTheme.typography.bodySmall, color = Rift.Muted) }
        Icon(if (external) Icons.AutoMirrored.Rounded.OpenInNew else Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(18.dp), tint = Rift.Muted)
    }
}
