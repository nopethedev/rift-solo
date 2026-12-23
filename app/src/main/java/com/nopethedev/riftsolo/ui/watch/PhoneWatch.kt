package com.nopethedev.riftsolo.ui.watch

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nopethedev.riftsolo.core.watch.WatchSection
import com.nopethedev.riftsolo.ui.components.Avatar
import com.nopethedev.riftsolo.ui.components.Glass
import com.nopethedev.riftsolo.ui.components.LocalGlassBar
import com.nopethedev.riftsolo.ui.theme.Rift
import com.nopethedev.riftsolo.watchui.AppSwitch
import com.nopethedev.riftsolo.watchui.BrowseActions
import com.nopethedev.riftsolo.watchui.BrowsePage
import com.nopethedev.riftsolo.watchui.DetailActions
import com.nopethedev.riftsolo.watchui.DetailPage
import com.nopethedev.riftsolo.watchui.LocalWatchStyle
import com.nopethedev.riftsolo.watchui.Pill
import com.nopethedev.riftsolo.watchui.RiftLogo
import com.nopethedev.riftsolo.watchui.WatchStyle
import com.nopethedev.riftsolo.watchui.glass

/*
 * Watch on a phone, laid out like the website on one: its own top bar (logo, Watch | Music, search, who's watching) and
 * its own tab bar. Nothing of the music interface stays on screen.
 */

/** The website-style screens drawn with this app's theme. */
@Composable
private fun PhoneStyle(content: @Composable () -> Unit) = CompositionLocalProvider(
    LocalWatchStyle provides WatchStyle(bg = Rift.Bg, surface = Rift.Surface, accent = Rift.Accent, accentLight = Rift.AccentLight, text = Rift.Text, muted = Rift.Muted),
    content = content,
)

private val Tabs = listOf(
    WatchSection.HOME to Icons.Rounded.Home, WatchSection.SHOWS to Icons.Rounded.Tv,
    WatchSection.MOVIES to Icons.Rounded.Movie, WatchSection.MY_LIST to Icons.Rounded.Bookmark,
)

/**
 * The frame around Watch. [content] is told how much room the floating tab bar takes. With [bare] (a title page or the
 * player) both bars step aside.
 */
@Composable
fun PhoneWatchScaffold(
    section: WatchSection, onSection: (WatchSection) -> Unit, onMusic: () -> Unit, avatar: String, onProfile: () -> Unit,
    query: String, onQuery: (String) -> Unit, onSearch: () -> Unit, glass: Boolean, bare: Boolean,
    content: @Composable (bottom: Dp) -> Unit,
) = PhoneStyle {
    var barPx by remember { mutableIntStateOf(0) }
    val glassBar = LocalGlassBar.current.takeIf { glass && Glass.supported }
    val tabs: @Composable () -> Unit = { PhoneStyle { TabBar(section, onSection) } }
    if (glassBar != null) {
        // The liquid glass pill is a separate view laid over the app (see GlassOverlay).
        SideEffect { glassBar.content = if (bare) null else tabs }
        DisposableEffect(glassBar) { onDispose { glassBar.content = null } }
    }
    val bar = with(LocalDensity.current) { (glassBar?.heightPx ?: barPx).toDp() }

    Box(Modifier.fillMaxSize().background(Rift.Bg)) {
        if (bare) content(0.dp)
        else {
            Column(Modifier.fillMaxSize()) {
                if (section == WatchSection.SEARCH) SearchBar(query, onQuery, onSearch) { onSection(WatchSection.HOME) }
                else Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    RiftLogo(name = false)
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { AppSwitch(true, { watch -> if (!watch) onMusic() }, icons = false) }
                    Pill(null, { onSection(WatchSection.SEARCH) }, icon = Icons.Rounded.Search, contentDescription = "Search")
                    Spacer(Modifier.size(4.dp))
                    Box(Modifier.clip(CircleShape).clickable(onClickLabel = "Who's watching", onClick = onProfile)) { Avatar(avatar, 32.dp) }
                }
                Box(Modifier.weight(1f)) { content(if (glassBar != null) bar + 40.dp else bar + 8.dp) }
            }
            if (glassBar == null) Box(
                Modifier.align(Alignment.BottomCenter).onSizeChanged { barPx = it.height }.navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)
                    .widthIn(max = 448.dp).clip(CircleShape).background(Rift.Bg.copy(alpha = 0.92f)).glass(CircleShape),
            ) { TabBar(section, onSection) }
        }
    }
}

@Composable
private fun TabBar(section: WatchSection, onSection: (WatchSection) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(4.dp)) {
        Tabs.forEach { (s, icon) ->
            val on = s == section
            Column(
                Modifier.weight(1f).clip(CircleShape).background(if (on) Color.White.copy(alpha = 0.18f) else Color.Transparent)
                    .clickable { onSection(s) }.padding(vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Icon(icon, null, Modifier.size(20.dp), tint = if (on) Color.White else Color.White.copy(alpha = 0.7f))
                Text(s.label, color = if (on) Color.White else Color.White.copy(alpha = 0.7f), fontSize = 11.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
            }
        }
    }
}

@Composable
private fun SearchBar(query: String, onQuery: (String) -> Unit, onSearch: () -> Unit, onBack: () -> Unit) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    // Opening search brings the keyboard up; coming back to results from a title doesn't.
    LaunchedEffect(Unit) { if (query.isBlank()) runCatching { focus.requestFocus() } }
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 8.dp, end = 16.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Pill(null, onBack, icon = Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
        Spacer(Modifier.size(6.dp))
        Row(Modifier.weight(1f).height(42.dp).glass(CircleShape).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Text("Movies and shows", color = Rift.Muted, fontSize = 15.sp)
                BasicTextField(
                    query, onQuery, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true,
                    textStyle = TextStyle(color = Rift.Text, fontSize = 15.sp), cursorBrush = SolidColor(Rift.AccentLight),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { keyboard?.hide(); onSearch() }),
                )
            }
            if (query.isNotEmpty()) Box(Modifier.clip(CircleShape).clickable { onQuery("") }.padding(4.dp)) {
                Icon(Icons.Rounded.Close, "Clear", Modifier.size(18.dp), tint = Rift.Muted)
            }
        }
    }
}

/** A section's banner and rows; [pages] is kept by the caller, so each section stays scrolled where it was. */
@Composable
fun PhoneWatchBrowse(pages: SaveableStateHolder, state: WatchUiState, section: WatchSection, actions: BrowseActions, bottom: Dp) {
    pages.SaveableStateProvider(section.name) {
        BrowsePage(state, section, actions, Modifier.fillMaxSize().imePadding(), bottomSpace = bottom)
    }
}

@Composable
fun PhoneWatchDetail(state: WatchUiState, actions: DetailActions) = PhoneStyle {
    DetailPage(state, actions, Modifier.navigationBarsPadding(), topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
}
