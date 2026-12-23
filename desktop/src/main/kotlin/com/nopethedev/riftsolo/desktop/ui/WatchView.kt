package com.nopethedev.riftsolo.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nopethedev.riftsolo.core.watch.WatchSection
import com.nopethedev.riftsolo.core.watch.playTarget
import com.nopethedev.riftsolo.desktop.DesktopState
import com.nopethedev.riftsolo.desktop.Screen
import com.nopethedev.riftsolo.watchui.BrowseActions
import com.nopethedev.riftsolo.watchui.BrowsePage
import com.nopethedev.riftsolo.watchui.DetailActions
import com.nopethedev.riftsolo.watchui.DetailPage
import com.nopethedev.riftsolo.watchui.LocalWatchStyle
import com.nopethedev.riftsolo.watchui.Pill
import com.nopethedev.riftsolo.watchui.TopBar
import com.nopethedev.riftsolo.watchui.WatchStyle

/** The website-style pieces drawn with the desktop's theme. */
@Composable
fun WatchTheme(content: @Composable () -> Unit) = CompositionLocalProvider(
    LocalWatchStyle provides WatchStyle(bg = Rift.Bg, surface = Rift.Surface, accent = Rift.Accent, accentLight = Rift.AccentLight, text = Rift.Text, muted = Rift.Muted),
    content = content,
)

/** Who's signed in, top left, with a menu for the profile and settings. */
@Composable
fun AvatarMenu(app: DesktopState, onOpen: (Screen) -> Unit) {
    val settings by app.settings.collectAsState()
    var open by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.clip(RoundedCornerShape(10.dp)).clickable { open = true }.padding(3.dp), verticalAlignment = Alignment.CenterVertically) {
            // The name's initial on the accent gradient.
            Box(Modifier.size(32.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Rift.AccentLight, Rift.AccentDark))), contentAlignment = Alignment.Center) {
                val initial = settings.name.trim().firstOrNull()
                if (initial != null) Text(initial.uppercase(), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                else Icon(Icons.Rounded.Person, null, Modifier.size(18.dp), tint = Color.White)
            }
            Icon(Icons.Rounded.KeyboardArrowDown, "Account menu", Modifier.size(16.dp), tint = Rift.Muted)
        }
        DropdownMenu(open, { open = false }, containerColor = Rift.Surface2) {
            if (settings.name.isNotBlank()) Text(settings.name, Modifier.padding(horizontal = 14.dp, vertical = 6.dp), fontWeight = FontWeight.Bold, color = Rift.Text)
            DropdownMenuItem({ Text("Profile", color = Rift.Text) }, { open = false; onOpen(Screen.Profile) })
            DropdownMenuItem({ Text("Settings", color = Rift.Text) }, { open = false; onOpen(Screen.Settings) })
        }
    }
}

/** Watch: the top bar and, under it, a section's banner and rows. A title's own page fills the window. */
@Composable
fun WatchView(app: DesktopState) {
    val watch = app.watch
    val state by watch.state.collectAsState()
    val section by watch.section.collectAsState()
    val detailOpen by watch.detailOpen.collectAsState()
    val playing by watch.playing.collectAsState()
    LaunchedEffect(Unit) { watch.load() }
    val pages = rememberSaveableStateHolder()

    WatchTheme {
        Box(Modifier.fillMaxSize().background(Rift.Bg)) {
            if (detailOpen) DetailPage(state, DetailActions(
                back = watch::closeDetail, play = watch::play, selectSeason = watch.controller::selectSeason,
                setListed = { t, on -> watch.controller.setListed(t, on) }, removeContinue = { watch.controller.removeContinue(it) },
                retry = watch.controller::retryDetail,
            )) else Column(Modifier.fillMaxSize()) {
                TopBar(true, { if (!it) app.showWatch(false) }, avatar = { AvatarMenu(app) { s -> app.go(s); app.showWatch(false) } }) {
                    SearchField(state.query, watch::search, watch.controller::submitSearch)
                    listOf(WatchSection.HOME, WatchSection.SHOWS, WatchSection.MOVIES, WatchSection.MY_LIST).forEach { s ->
                        Pill(s.label, { watch.search(""); watch.show(s) }, selected = section == s)
                    }
                }
                pages.SaveableStateProvider(section.name) {
                    BrowsePage(state, section, BrowseActions(
                        open = watch::open,
                        play = { watch.play(state.playTarget(it)) },
                        toggleList = watch::toggleList,
                        removeContinue = { watch.controller.removeContinue(it) },
                        retry = { if (section == WatchSection.SEARCH) watch.controller.submitSearch() else watch.controller.loadHome(true) },
                        peek = watch.controller::peek,
                    ), Modifier.weight(1f).fillMaxWidth(), rememberLazyListState())
                }
            }
            playing?.let { now ->
                Box(
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.82f)).clickable(remember { MutableInteractionSource() }, indication = null) {},
                    contentAlignment = Alignment.Center,
                ) {
                    Column(Modifier.width(420.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(now.title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                        if (now.error != null) Text(now.error, color = Rift.Muted, fontSize = 13.sp)
                        else {
                            if (now.starting) CircularProgressIndicator(Modifier.size(28.dp), color = Rift.AccentLight)
                            Text(if (now.starting) "Opening the player…" else "Playing in the video window. Press Esc there to close it.", color = Rift.Muted, fontSize = 13.sp)
                        }
                        Pill(if (now.error != null) "Close" else "Stop", watch::stop, solid = true)
                    }
                }
            }
        }
    }
}

/** The search box inside the top bar's glass pill. */
@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit, onSubmit: () -> Unit) {
    var open by remember { mutableStateOf(query.isNotBlank()) }
    val focus = remember { FocusRequester() }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Pill(null, { if (open) onSubmit() else open = true }, icon = Icons.Rounded.Search, contentDescription = "Search", selected = open)
        if (open) {
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            Box(Modifier.padding(start = 6.dp).width(170.dp)) {
                if (query.isEmpty()) Text("Movies and shows", color = Rift.Muted, fontSize = 13.sp)
                BasicTextField(
                    query, onQuery, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true,
                    textStyle = TextStyle(color = Rift.Text, fontSize = 13.sp), cursorBrush = SolidColor(Rift.Text),
                )
            }
            Pill(null, { onQuery(""); open = false }, icon = Icons.Rounded.Close, contentDescription = "Close search")
        }
    }
}

/** The bar over Music: the same Watch | Music switch, so both sides are one click apart. */
@Composable
fun MusicTopBar(app: DesktopState, showSwitch: Boolean) = WatchTheme {
    TopBar(false, { if (it) app.showWatch(true) }, avatar = { AvatarMenu(app) { app.go(it) } }, showSwitch = showSwitch) {
        val screen by app.screen.collectAsState()
        Pill("Home", { app.go(Screen.Home) }, selected = screen == Screen.Home)
        Pill("Search", { app.go(Screen.Search) }, selected = screen == Screen.Search)
    }
}
