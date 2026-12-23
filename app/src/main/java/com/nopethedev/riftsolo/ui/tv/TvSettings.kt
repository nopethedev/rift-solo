package com.nopethedev.riftsolo.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nopethedev.riftsolo.core.theme.Themes
import com.nopethedev.riftsolo.ui.theme.Rift

data class TvSettingsState(
    val profile: String = "",
    /** Signed in to your own Rift as this; null when not. */
    val email: String? = null,
    val server: String = "",
    val accent: String = "violet",
    val background: String = "dark",
    val version: String = "",
)

class TvSettingsActions(
    val switchProfile: () -> Unit = {},
    val signIn: () -> Unit = {},
    val signOut: () -> Unit = {},
    val accent: (String) -> Unit = {},
    val background: (String) -> Unit = {},
    val back: () -> Unit = {},
)

/** The TV's settings: a short list, the few things that matter when watching. */
@Composable
fun TvSettings(state: TvSettingsState, actions: TvSettingsActions) {
    val start = remember { FocusRequester() }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(150); runCatching { start.requestFocus() } }
    Box(Modifier.fillMaxSize().background(Rift.Bg), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.width(560.dp).verticalScroll(rememberScrollState()).padding(vertical = 40.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Settings", Modifier.padding(start = 16.dp, bottom = 16.dp), fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Item("Who's watching", state.profile, actions.switchProfile, Modifier.focusRequester(start))
            if (state.email == null) Item("Your Rift", "Sign in", actions.signIn)
            else Item("Sign out", "${state.email} · ${state.server}", actions.signOut)

            Label("Accent colour")
            Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Themes.accents.forEach { a ->
                    Box(Modifier.tvClickableFocus(CircleShape) { actions.accent(a.id) }.padding(5.dp)) {
                        Box(Modifier.size(30.dp).clip(CircleShape).background(Color(a.accent)).then(if (a.id == state.accent) Modifier.border(3.dp, Rift.Text, CircleShape) else Modifier))
                    }
                }
            }
            Label("Background")
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Themes.backgrounds.forEach { b ->
                    val on = b.id == state.background
                    Text(
                        b.label,
                        Modifier.tvClickableFocus(CircleShape) { actions.background(b.id) }.background(Color.White.copy(alpha = if (on) 0.22f else 0.07f)).padding(horizontal = 18.dp, vertical = 9.dp),
                        fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
            Item("Back to Watch", "", actions.back)
            Text("Rift Solo ${state.version}", Modifier.padding(start = 16.dp, top = 12.dp), color = Rift.Muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun Label(text: String) = Text(text, Modifier.padding(start = 16.dp, top = 18.dp, bottom = 8.dp), color = Rift.Muted, fontSize = 13.sp)

/** A row: what it is on the left, what it's set to on the right; white when the remote is on it. */
@Composable
private fun Item(title: String, value: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier.onFocusChanged { focused = it.isFocused }.clip(RoundedCornerShape(10.dp))
            .background(if (focused) Color.White else Color.White.copy(alpha = 0.06f)).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = if (focused) Color.Black else Rift.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(16.dp))
        Text(value, Modifier.weight(1f), color = if (focused) Color.Black.copy(alpha = 0.6f) else Rift.Muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}
