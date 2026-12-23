package com.nopethedev.riftsolo.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nopethedev.riftsolo.core.watch.WatchSection
import com.nopethedev.riftsolo.ui.components.Avatar
import com.nopethedev.riftsolo.ui.theme.Rift
import com.nopethedev.riftsolo.watchui.BrowseActions
import com.nopethedev.riftsolo.watchui.BrowsePage
import com.nopethedev.riftsolo.watchui.DetailActions
import com.nopethedev.riftsolo.watchui.DetailPage
import com.nopethedev.riftsolo.watchui.LocalWatchFocus
import com.nopethedev.riftsolo.watchui.LocalWatchStyle
import com.nopethedev.riftsolo.watchui.Pill
import com.nopethedev.riftsolo.watchui.WatchFocus
import com.nopethedev.riftsolo.watchui.WatchStyle
import com.nopethedev.riftsolo.core.watch.WatchUiState

/** The website-style screens drawn with this app's theme, remembering where the remote was for Back. */
@Composable
fun TvStyle(content: @Composable () -> Unit) {
    val memory = LocalTvFocus.current
    val focus = remember(memory) {
        WatchFocus { key ->
            val requester = remember(key) { FocusRequester() }
            DisposableEffect(key) { memory?.register(key, requester); onDispose {} }
            Modifier.focusRequester(requester).onFocusChanged { if (it.isFocused) memory?.noteFocused(key) }
        }
    }
    val style = WatchStyle(bg = Rift.Bg, surface = Rift.Surface, accent = Rift.Accent, accentLight = Rift.AccentLight, text = Rift.Text, muted = Rift.Muted, tv = true)
    CompositionLocalProvider(LocalWatchStyle provides style, LocalWatchFocus provides focus, content = content)
}

/** Who's watching, top left: opens the profile page. */
@Composable
fun TvAvatar(avatar: String, onClick: () -> Unit) {
    Box(Modifier.tvClickableFocus(CircleShape, tag = "nav-avatar", register = true) { onClick() }.padding(3.dp)) {
        Avatar(avatar, 34.dp, Modifier.clip(CircleShape))
    }
}

/** Watch's sections in the top bar's glass pill. */
@Composable
fun TvWatchSections(section: WatchSection, onSection: (WatchSection) -> Unit) {
    Pill(null, { onSection(WatchSection.SEARCH) }, icon = Icons.Rounded.Search, selected = section == WatchSection.SEARCH, contentDescription = "Search", focus = "section-SEARCH")
    listOf(WatchSection.HOME, WatchSection.SHOWS, WatchSection.MOVIES, WatchSection.MY_LIST).forEach { s ->
        Pill(s.label, { onSection(s) }, selected = section == s, focus = "section-${s.name}")
    }
}

/**
 * Watch on the TV: a section's banner and rows. [restore] is the card to select again after a title page; [pages] is kept
 * by the caller, so each section is still scrolled where it was.
 */
@Composable
fun TvWatchBrowse(pages: SaveableStateHolder, state: WatchUiState, section: WatchSection, actions: BrowseActions, restore: String?, query: (String) -> Unit, submit: () -> Unit) {
    val memory = LocalTvFocus.current
    LaunchedEffect(Unit) {
        if (restore == null) return@LaunchedEffect
        kotlinx.coroutines.delay(250)
        memory?.restore(restore)
    }
    TvStyle {
        pages.SaveableStateProvider(section.name) {
            BrowsePage(
                state, section, actions, Modifier.fillMaxSize().background(Rift.Bg),
                autoFocus = restore == null && section != WatchSection.SEARCH,
                header = if (section != WatchSection.SEARCH) null else {
                    {
                        androidx.compose.foundation.layout.Column(Modifier.padding(horizontal = 24.dp)) {
                            Text(
                                state.query.ifBlank { "Search movies and shows" }, color = if (state.query.isBlank()) Rift.Muted else Rift.Text,
                                fontSize = 18.sp, modifier = Modifier.padding(vertical = 8.dp).size(width = 600.dp, height = 28.dp),
                            )
                            TvKeyboard(
                                onKey = { query(state.query + it) }, onBackspace = { query(state.query.dropLast(1)) },
                                onClear = { query("") }, onSearch = submit,
                            )
                        }
                    }
                },
            )
        }
    }
}

@Composable
fun TvWatchDetail(state: WatchUiState, actions: DetailActions) = TvStyle { DetailPage(state, actions) }
