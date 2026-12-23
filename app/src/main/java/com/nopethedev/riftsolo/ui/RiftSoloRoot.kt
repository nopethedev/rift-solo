package com.nopethedev.riftsolo.ui

import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.border
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.NavigationBarDefaults
import com.nopethedev.riftsolo.ui.components.Glass
import com.nopethedev.riftsolo.ui.components.LocalGlassBar
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import com.nopethedev.riftsolo.core.sync.SyncManager
import com.nopethedev.riftsolo.core.taste.Taste
import com.nopethedev.riftsolo.ui.artist.AlbumPageState
import com.nopethedev.riftsolo.ui.artist.AlbumScreen
import com.nopethedev.riftsolo.ui.artist.ArtistPageActions
import com.nopethedev.riftsolo.ui.artist.ArtistPageState
import com.nopethedev.riftsolo.ui.artist.ArtistScreen
import com.nopethedev.riftsolo.ui.components.LocalPlaylistContext
import com.nopethedev.riftsolo.ui.components.LocalTrackMenu
import com.nopethedev.riftsolo.ui.components.TrackMenuActions
import com.nopethedev.riftsolo.ui.components.TrackMenuSheet
import com.nopethedev.riftsolo.ui.components.TrackMenuState
import com.nopethedev.riftsolo.ui.player.LyricsUi
import com.nopethedev.riftsolo.ui.profile.AccountActions
import com.nopethedev.riftsolo.ui.profile.AccountUi
import com.nopethedev.riftsolo.ui.profile.AuthDialog
import com.nopethedev.riftsolo.ui.profile.ProfilePickerDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import com.nopethedev.riftsolo.ui.components.Spinner
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nopethedev.riftsolo.core.Track
import com.nopethedev.riftsolo.core.data.Library
import com.nopethedev.riftsolo.core.player.PlayerState
import com.nopethedev.riftsolo.ui.components.Artwork
import com.nopethedev.riftsolo.ui.components.NodeActions
import com.nopethedev.riftsolo.ui.home.HomeActions
import com.nopethedev.riftsolo.ui.home.HomeScreen
import com.nopethedev.riftsolo.ui.home.HomeState
import com.nopethedev.riftsolo.ui.home.greetingFor
import com.nopethedev.riftsolo.ui.library.Collection
import com.nopethedev.riftsolo.ui.library.CollectionScreen
import com.nopethedev.riftsolo.ui.library.LibraryActions
import com.nopethedev.riftsolo.ui.library.LibraryScreen
import com.nopethedev.riftsolo.ui.library.LibraryState
import com.nopethedev.riftsolo.ui.onboarding.OnboardingActions
import com.nopethedev.riftsolo.ui.onboarding.CONSENT_TEXT
import com.nopethedev.riftsolo.ui.onboarding.OnboardingScreen
import com.nopethedev.riftsolo.ui.onboarding.fieldColors
import com.nopethedev.riftsolo.ui.player.MiniPlayer
import com.nopethedev.riftsolo.ui.player.NowPlayingScreen
import com.nopethedev.riftsolo.ui.player.PlayerActions
import com.nopethedev.riftsolo.ui.profile.ProfileActions
import com.nopethedev.riftsolo.ui.profile.ProfileScreen
import com.nopethedev.riftsolo.ui.profile.SettingsScreen
import com.nopethedev.riftsolo.ui.profile.ProfileState
import com.nopethedev.riftsolo.ui.search.SearchActions
import com.nopethedev.riftsolo.ui.search.SearchScreen
import com.nopethedev.riftsolo.ui.theme.Rift
import java.util.Calendar
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.nopethedev.riftsolo.core.system.Battery
import com.nopethedev.riftsolo.ui.library.AddSongsSheet
import com.nopethedev.riftsolo.ui.library.CollectionExtras
import com.nopethedev.riftsolo.ui.library.ImportDialog
import com.nopethedev.riftsolo.ui.tv.LocalIsTv
import com.nopethedev.riftsolo.ui.tv.LocalTvFocus
import com.nopethedev.riftsolo.ui.tv.TvFocusMemory
import com.nopethedev.riftsolo.ui.tv.isTvDevice
import com.nopethedev.riftsolo.ui.tv.tvClickableFocus
import com.nopethedev.riftsolo.ui.tv.tvFocus
import com.nopethedev.riftsolo.ui.watch.PhoneWatchBrowse
import com.nopethedev.riftsolo.ui.watch.PhoneWatchDetail
import com.nopethedev.riftsolo.ui.watch.PhoneWatchScaffold
import com.nopethedev.riftsolo.ui.watch.WatchPlayerScreen
import com.nopethedev.riftsolo.core.sync.RiftTitle
import com.nopethedev.riftsolo.core.vidrift.MediaCard
import com.nopethedev.riftsolo.core.watch.WatchSection
import com.nopethedev.riftsolo.core.watch.playTarget
import com.nopethedev.riftsolo.ui.tv.TvAvatar
import com.nopethedev.riftsolo.ui.tv.TvStyle
import com.nopethedev.riftsolo.ui.tv.TvWatchBrowse
import com.nopethedev.riftsolo.ui.tv.TvWatchDetail
import com.nopethedev.riftsolo.ui.tv.TvWatchSections
import com.nopethedev.riftsolo.watchui.BrowseActions
import com.nopethedev.riftsolo.watchui.DetailActions
import com.nopethedev.riftsolo.watchui.Pill
import com.nopethedev.riftsolo.watchui.TopBar
import com.nopethedev.riftsolo.core.vidrift.MediaKind
import com.nopethedev.riftsolo.core.vidrift.WatchTarget
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.outlined.Movie

enum class Tab(val label: String, val on: ImageVector, val off: ImageVector) {
    HOME("Home", Icons.Rounded.Home, Icons.Outlined.Home),
    SEARCH("Search", Icons.Rounded.Search, Icons.Outlined.Search),
    WATCH("Watch", Icons.Rounded.Movie, Icons.Outlined.Movie),
    LIBRARY("Library", Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic),
    PROFILE("Profile", Icons.Rounded.Person, Icons.Outlined.Person),
}

private val MUSIC_TABS = setOf(Tab.HOME, Tab.SEARCH, Tab.LIBRARY)

@Composable
fun RiftSoloRoot(vm: AppViewModel) {
    val context = LocalContext.current
    val tv = remember { isTvDevice(context) }
    val focusMemory = remember { TvFocusMemory() }
    val density = LocalDensity.current
    val tvDensity = remember(density, tv) {
        if (tv) androidx.compose.ui.unit.Density(density.density, density.fontScale * 1.35f) else density
    }
    CompositionLocalProvider(LocalIsTv provides tv, LocalTvFocus provides focusMemory, LocalDensity provides tvDensity) {
        RiftSoloRootContent(vm)
    }
}

@Composable
private fun RiftSoloRootContent(vm: AppViewModel) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val system by vm.system.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshSystem() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { vm.onForeground() }
    // Battery dialog / notification prompt: re-read the real state when they close.
    val batteryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { vm.refreshSystem() }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.refreshSystem() }
    val requestBattery = {
        runCatching { batteryLauncher.launch(Battery.requestIntent(context)) }
            .recoverCatching { batteryLauncher.launch(Battery.listIntent()) }
            .onFailure { Battery.open(context, Battery.appDetailsIntent(context)) }
        Unit
    }
    val requestNotifications = {
        if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) else Battery.open(context, Battery.appDetailsIntent(context))
    }
    val s = settings
    // Theme picked in Settings → Appearance.
    SideEffect { s?.let { Rift.use(it.accent, it.background) } }
    if (s == null) {
        Box(Modifier.fillMaxSize().background(Rift.Bg), contentAlignment = Alignment.Center) { Spinner(Modifier.size(40.dp)) }
        return
    }
    val account by vm.account.collectAsStateWithLifecycle()
    val tv = LocalIsTv.current
    var tab by rememberSaveable { mutableStateOf(if (tv) Tab.WATCH else Tab.HOME) }
    // The setup is about music. A TV opens on Watch, so it only asks once Music is opened; phones ask right away.
    if (!s.onboarded && (!tv || tab in MUSIC_TABS)) {
        val o by vm.onboarding.collectAsStateWithLifecycle()
        BackHandler(o.step > 0) { vm.onboardingBack() }
        BackHandler(tv && o.step == 0 && !account.isKids) { tab = Tab.WATCH }
        val oem = remember { if (Battery.aggressiveOem) Build.MANUFACTURER.replaceFirstChar(Char::uppercase) else null }
        OnboardingScreen(o.copy(batteryUnrestricted = system.batteryUnrestricted, notificationsAllowed = system.notificationsAllowed, manufacturer = oem), OnboardingActions(
            next = vm::onboardingNext, back = vm::onboardingBack,
            name = { n -> vm.onboardingEdit { it.copy(name = n) } }, avatar = { a -> vm.onboardingEdit { it.copy(avatar = a) } },
            genre = vm::toggleGenre, engine = vm::onboardingEngine,
            nodes = NodeActions(
                toggle = { id, on -> vm.onboardingNodes { l -> l.map { if (it.id == id) it.copy(enabled = on) else it } } },
                delete = { id -> vm.onboardingNodes { l -> l.filterNot { it.id == id } } },
                add = vm::addOnboardingNodes, check = { vm.checkOnboardingNodes() },
            ),
            install = vm::installComponents, finish = { vm.finishOnboarding() },
            allowAllSongs = { a -> vm.onboardingEdit { it.copy(allowAllSongs = a) } },
            requestBattery = requestBattery, requestNotifications = requestNotifications,
            openAppSettings = { Battery.open(context, Battery.appDetailsIntent(context)) },
        ))
        return
    }

    val library by vm.library.collectAsStateWithLifecycle()
    val player by vm.player.collectAsStateWithLifecycle()
    val homeRows by vm.home.collectAsStateWithLifecycle()
    val search by vm.search.collectAsStateWithLifecycle()
    val components by vm.components.collectAsStateWithLifecycle()
    val nodeStatus by vm.nodeStatus.collectAsStateWithLifecycle()
    val consentPrompt by vm.consentPrompt.collectAsStateWithLifecycle()
    val recs by vm.recs.collectAsStateWithLifecycle()
    val picker by vm.picker.collectAsStateWithLifecycle()
    val taste by vm.taste.collectAsStateWithLifecycle()
    val importState by vm.import.collectAsStateWithLifecycle()
    val cacheBytes by vm.cacheBytes.collectAsStateWithLifecycle()
    val syncState by vm.syncState.collectAsStateWithLifecycle()
    val auth by vm.auth.collectAsStateWithLifecycle()
    val serverProfiles by vm.serverProfiles.collectAsStateWithLifecycle()
    val profilePick by vm.profilePick.collectAsStateWithLifecycle()
    val discovery by vm.discovery.collectAsStateWithLifecycle()
    val artistPages by vm.artistPages.collectAsStateWithLifecycle()
    val albumPages by vm.albumPages.collectAsStateWithLifecycle()
    val lyrics by vm.lyrics.collectAsStateWithLifecycle()
    val watch by vm.watch.collectAsStateWithLifecycle()
    val app = context.applicationContext as com.nopethedev.riftsolo.RiftSoloApp
    val updateState by app.updater.state.collectAsStateWithLifecycle()
    val focusMemory = LocalTvFocus.current
    var watchDetailOpen by remember { mutableStateOf(false) }
    var watchPlayer by remember { mutableStateOf<WatchTarget?>(null) }
    var menuFor by remember { mutableStateOf<Track?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    /** Artist / album pages opened on top of the current tab, newest last. */
    var pages by remember { mutableStateOf(listOf<Page>()) }
    val openArtist = { name: String, a: com.nopethedev.riftsolo.core.taste.Artist? -> vm.openArtist(name, a); pages = pages + Page.ArtistP(AppViewModel.cleanArtist(name)) }
    val openAlbum = { a: com.nopethedev.riftsolo.core.taste.Album -> vm.openAlbum(a); pages = pages + Page.AlbumP(a) }
    var addingTo by remember { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<String?>(null) }

    /** Watch's section, and on TV the card to return to from a title page. */
    var section by rememberSaveable { mutableStateOf(WatchSection.HOME) }
    var restoreCard by remember { mutableStateOf<String?>(null) }
    val watchPages = rememberSaveableStateHolder()
    var fromWatch by rememberSaveable { mutableStateOf(false) }
    val homeTab = if (tv && !account.isKids) Tab.WATCH else Tab.HOME
    var collection by remember { mutableStateOf<Collection?>(null) }
    var nowPlaying by rememberSaveable { mutableStateOf(false) }
    var newPlaylist by remember { mutableStateOf(false) }
    var addTarget by remember { mutableStateOf<Track?>(null) }
    var editProfile by remember { mutableStateOf(false) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    val appVersion = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "dev" }
    val likedIds = library.liked.map { it.id }.toSet()

    LaunchedEffect(tab) {
        if (tab == Tab.WATCH) {
            vm.loadWatchHome()
            if (player.isPlaying) vm.toggle() // Watch has no music bar, so music doesn't play on out of sight
        }
    }
    LaunchedEffect(account.isKids) { if (account.isKids && tab == Tab.WATCH) { tab = Tab.HOME; watchDetailOpen = false; watchPlayer = null } }

    BackHandler(pages.isNotEmpty() && !nowPlaying) { pages = pages.dropLast(1) }
    BackHandler(collection != null && pages.isEmpty() && !nowPlaying) { collection = null }
    BackHandler(settingsOpen && tab == Tab.PROFILE && pages.isEmpty() && collection == null && !nowPlaying) { settingsOpen = false }
    BackHandler(tab != homeTab && collection == null && !settingsOpen && !nowPlaying) { tab = homeTab }
    // The profile opened from Watch's top bar goes back to Watch.
    BackHandler(fromWatch && tab == Tab.PROFILE && !settingsOpen && pages.isEmpty() && !nowPlaying) { tab = Tab.WATCH }
    BackHandler(tab == Tab.WATCH && section != WatchSection.HOME && !watchDetailOpen && !nowPlaying) { section = WatchSection.HOME }
    BackHandler(watchDetailOpen && !nowPlaying) { watchDetailOpen = false; vm.resetWatchDetail() }

    CompositionLocalProvider(LocalTrackMenu provides { t: Track -> menuFor = t }) {
    Box(Modifier.fillMaxSize()) {
    MainScaffold(
        tab = tab, onTab = { if (it == tab && it == Tab.PROFILE) settingsOpen = false; fromWatch = tab == Tab.WATCH && it == Tab.PROFILE; if (fromWatch) settingsOpen = false; tab = it; collection = null; pages = emptyList(); watchDetailOpen = false; vm.resetWatchDetail() }, player = player, liked = player.current?.id in likedIds,
        playerActions = PlayerActions(toggle = vm::toggle, next = vm::next, previous = vm::previous, seek = vm::seek, like = { player.current?.let(vm::like) }, open = { nowPlaying = true }, close = { nowPlaying = false },
            lyrics = vm::toggleLyrics, more = { menuFor = player.current }),
        nowPlaying = nowPlaying, lyrics = lyrics, glass = s.liquidGlass,
        // Kids profiles on your own Rift don't get Watch: its catalogue isn't filtered by age rating.
        tabs = if (account.isKids) Tab.entries - Tab.WATCH else Tab.entries,
        avatar = s.avatar,
        section = section,
        onSection = { section = it; restoreCard = null; watchDetailOpen = false; vm.resetWatchDetail() },
        bare = tab == Tab.WATCH && (watchDetailOpen || (!tv && watchPlayer != null)),
        query = watch.query, onQuery = vm::setWatchQuery, onSearch = vm::submitWatchSearch,
    ) { pad ->
        val c = collection
        val page = pages.lastOrNull()
        if (page != null) {
            val pageActions = ArtistPageActions(back = { pages = pages.dropLast(1) }, play = vm::play, like = vm::like, openAlbum = openAlbum, openArtist = { a -> openArtist(a.name, a) },
                follow = { (page as? Page.ArtistP)?.let { p -> vm.toggleFollow(p.name, artistPages[Taste.artistKey(p.name)]?.artist) } })
            when (page) {
                is Page.ArtistP -> {
                    val st = (artistPages[Taste.artistKey(page.name)] ?: ArtistPageState(com.nopethedev.riftsolo.core.taste.Artist(page.name)))
                    ArtistScreen(st.copy(following = library.followed.any { it.key == page.name.trim().lowercase() }), pageActions, player.current?.id, likedIds, pad)
                }
                is Page.AlbumP -> AlbumScreen(albumPages[page.album.deezerId] ?: AlbumPageState(page.album), pageActions, player.current?.id, likedIds, pad,
                    onArtist = { openArtist(page.album.artist, null) })
            }
        } else if (c != null) {
            val playlist = (c as? Collection.Of)?.let { o -> library.playlists.firstOrNull { it.id == o.playlistId } }
            val (title, tracks, brush) = when (c) {
                Collection.Liked -> Triple("Liked Songs", library.liked, Brush.linearGradient(listOf(Color(0xFF4F46E5), Color(0xFFA78BFA))))
                Collection.Recent -> Triple("Recently played", library.recent, Brush.linearGradient(listOf(Color(0xFF0F766E), Color(0xFF14B8A6))))
                is Collection.Of -> Triple(playlist?.name ?: "Playlist", playlist?.tracks.orEmpty(), Brush.linearGradient(listOf(Rift.Accent, Rift.AccentDark)))
            }
            val recKey = when (c) { Collection.Liked -> "liked"; Collection.Recent -> null; is Collection.Of -> c.playlistId }
            val extras = CollectionExtras(
                artworkUrl = playlist?.artworkUrl,
                onAddSongs = playlist?.let { p -> { addingTo = p.id; vm.clearPicker(); vm.loadRecs(p.id, p.tracks) } },
                onRemove = playlist?.let { p -> { t: Track -> vm.removeFromPlaylist(p.id, t) } },
                onRename = playlist?.let { p -> { renaming = p.id } },
                onDelete = playlist?.let { p -> { deleting = p.id } },
                onMore = { addTarget = it },
                recs = recKey?.let { recs[it] ?: RecState(loading = true) },
                onRecPlay = { list, i -> vm.play(list, i) },
                onRecAdd = when { playlist != null -> { t -> vm.addToPlaylist(playlist.id, t) }; c == Collection.Liked -> { t -> vm.like(t) }; else -> null },
                onRecRefresh = { recKey?.let { vm.loadRecs(it, tracks, refresh = true) } },
                onRecsShown = { recKey?.let { vm.loadRecs(it, tracks) } },
            )
            CompositionLocalProvider(LocalPlaylistContext provides playlist?.id) {
            CollectionScreen(title, "${if (playlist?.importedFrom != null) "Imported from Spotify" else s.name.ifBlank { "You" }} · ${tracks.size} songs", tracks, brush, player.current?.id, likedIds,
                onBack = { collection = null }, onPlay = { vm.play(tracks, it) }, onShuffle = { vm.play(tracks.shuffled(), 0) }, onLike = vm::like, contentPadding = pad, extras = extras)
            }
        } else when (tab) {
            Tab.HOME -> HomeScreen(
                HomeState(s.name, s.avatar, greetingFor(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)), library.liked.size, library.recent, homeRows, discovery.artists, discovery.albums),
                HomeActions(play = vm::play, openLiked = { collection = Collection.Liked }, openRecent = { collection = Collection.Recent }, openProfile = { tab = Tab.PROFILE }, refresh = { vm.loadHome(refresh = true) },
                    openArtist = { a -> openArtist(a.name, a) }, openAlbum = openAlbum),
                pad,
            )
            Tab.SEARCH -> SearchScreen(
                search.copy(playingId = player.current?.id, likedIds = likedIds),
                SearchActions(submit = vm::submitSearch, query = vm::setQuery, filter = vm::setSearchFilter, play = vm::play, like = vm::like, more = { menuFor = it }, browse = { vm.browse(it.query) }),
                pad,
            )
            Tab.WATCH -> if (tv) {
                val open = { c: MediaCard -> restoreCard = focusMemory?.lastKey; vm.openWatchDetail(c); watchDetailOpen = true }
                if (watchDetailOpen) TvWatchDetail(watch, DetailActions(
                    back = { watchDetailOpen = false; vm.resetWatchDetail() }, play = { watchPlayer = it }, selectSeason = vm::selectWatchSeason,
                    setListed = { t, on -> vm.setListed(t, on) }, removeContinue = { vm.removeContinue(it) }, retry = vm::retryWatchDetail,
                )) else TvWatchBrowse(watchPages, watch, section, BrowseActions(
                    open = open,
                    // A show's page lists its episodes; a movie just plays.
                    play = { c -> watchPlayer = watch.playTarget(c) },
                    toggleList = { c -> vm.setListed(RiftTitle(c.id, c.kind.api, c.title, year = c.year.toIntOrNull(), posterUrl = c.posterUrl), !watch.listed(c.kind, c.id)) },
                    removeContinue = { vm.removeContinue(it) },
                    retry = { vm.loadWatchHome(true) },
                    peek = vm::peekWatch,
                ), restoreCard, query = vm::setWatchQuery, submit = vm::submitWatchSearch)
            } else {
                val open = { c: MediaCard -> vm.openWatchDetail(c); watchDetailOpen = true }
                if (watchDetailOpen) PhoneWatchDetail(watch, DetailActions(
                    back = { watchDetailOpen = false; vm.resetWatchDetail() }, play = { watchPlayer = it }, selectSeason = vm::selectWatchSeason,
                    setListed = { t, on -> vm.setListed(t, on) }, removeContinue = { vm.removeContinue(it) }, retry = vm::retryWatchDetail,
                )) else PhoneWatchBrowse(watchPages, watch, section, BrowseActions(
                    open = open,
                    play = { c -> watchPlayer = watch.playTarget(c) },
                    toggleList = { c -> vm.setListed(RiftTitle(c.id, c.kind.api, c.title, year = c.year.toIntOrNull(), posterUrl = c.posterUrl), !watch.listed(c.kind, c.id)) },
                    removeContinue = { vm.removeContinue(it) },
                    retry = { vm.loadWatchHome(true) },
                    peek = vm::peekWatch,
                ), pad.calculateBottomPadding())
            }
            Tab.LIBRARY -> LibraryScreen(
                LibraryState(s.avatar, library.liked, library.recent, library.playlists),
                LibraryActions(open = { collection = it }, create = { newPlaylist = true }, openProfile = { tab = Tab.PROFILE }, importSpotify = { vm.resetImport(); importing = true }),
                pad,
            )
            Tab.PROFILE -> ProfileOrSettings(settingsOpen,
                profileState(s, library, components, nodeStatus).copy(taste = taste, batteryUnrestricted = system.batteryUnrestricted, notificationsAllowed = system.notificationsAllowed, cacheBytes = cacheBytes,
                    account = AccountUi(account.serverUrl, account.email, account.name, syncState is SyncManager.State.Syncing, account.lastSyncAt, account.lastError, account.shareCache, ownServer = account.ownServer, profileName = account.profileName), liquidGlass = s.liquidGlass, lyricsSource = s.lyricsSource,
                    accent = s.accent, background = s.background, version = appVersion,
                ).also { LaunchedEffect(Unit) { vm.refreshCacheSize() } },
                ProfileActions(
                    engine = { e -> vm.updateSettings { it.copy(engine = e) } },
                    provider = { id, on -> vm.updateSettings { it.copy(providers = if (on) it.providers + id else it.providers - id) } },
                    nodes = NodeActions(
                        toggle = { id, on -> vm.setNodes { l -> l.map { if (it.id == id) it.copy(enabled = on) else it } } },
                        delete = { id -> vm.setNodes { l -> l.filterNot { it.id == id } } },
                        add = vm::addNodes, check = { vm.checkNodes() },
                    ),
                    testExtractor = { vm.testExtractor() },
                    allowAllSongs = { a -> vm.updateSettings { it.copy(allowAllSongs = a) } }, editProfile = { editProfile = true },
                    fixBattery = requestBattery, allowNotifications = requestNotifications, clearCache = { vm.clearCache() },
                    account = AccountActions(signUp = { vm.openAuth(true) }, signIn = { vm.openAuth(false) }, signOut = { vm.signOut() }, sync = { vm.syncNow() }, deleteAccount = { confirmDelete = true }, shareCache = vm::setShareCache),
                    liquidGlass = { on -> vm.updateSettings { it.copy(liquidGlass = on) } },
                    lyricsSource = { src -> vm.updateSettings { it.copy(lyricsSource = src) } },
                    accent = { a -> vm.updateSettings { it.copy(accent = a) } },
                    background = { b -> vm.updateSettings { it.copy(background = b) } },
                    openSettings = { settingsOpen = true }, closeSettings = { settingsOpen = false },
                    openLink = { url -> runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) } },
                ),
                pad,
            )
        }
    }

    watchPlayer?.let { target ->
        val episodes = if (target.kind == MediaKind.TV) watch.episodes else emptyList()
        WatchPlayerScreen(
            initial = target,
            showTitle = target.title,
            episodes = episodes,
            resolve = { vm.resolveWatchStreams(it) },
            resolveFallback = { vm.resolveWatchFallbackStreams(it) },
            resumeAt = vm::watchResumeMs,
            onProgress = vm::watchProgress,
            onBack = { watchPlayer = null },
        )
    }
    }

    }

    menuFor?.let { t ->
        val inPlaylist = library.playlists.firstOrNull { p -> p.id == (collection as? Collection.Of)?.playlistId && pages.isEmpty() && p.tracks.any { it.id == t.id } }
        TrackMenuSheet(
            TrackMenuState(t, liked = t.id in likedIds, following = library.followed.any { it.key == AppViewModel.cleanArtist(t.artist).lowercase() }, excluded = library.excluded.any { it.id == t.id }, playlistName = inPlaylist?.name),
            TrackMenuActions(
                playNext = { vm.playNext(t) }, addToQueue = { vm.addToQueue(t) }, startRadio = { vm.startRadio(t) }, addToPlaylist = { addTarget = t }, like = { vm.like(t) },
                goToArtist = { nowPlaying = false; openArtist(t.artist, null) }, follow = { vm.toggleFollow(t.artist) }, exclude = { vm.toggleExcluded(t) },
                removeFromPlaylist = inPlaylist?.let { p -> { vm.removeFromPlaylist(p.id, t) } },
                share = { runCatching { context.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, "${t.title} · ${t.artist}\n${t.url}"), null)) } },
            ),
            onDismiss = { menuFor = null },
        )
    }
    if (auth.open) AuthDialog(auth.signUp, account.serverUrl, account.kind == "rift", auth.busy, auth.error, onSubmit = vm::submitAuth, onSwitch = vm::switchAuth, onDismiss = vm::closeAuth)
    if (account.signedIn && serverProfiles.isNotEmpty()) ProfilePickerDialog(serverProfiles, profilePick.busy, profilePick.error, onPick = vm::chooseProfile, onCancel = { vm.signOut() })
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false }, containerColor = Rift.Surface,
        title = { Text("Delete your account?") },
        text = { Text("Your account and everything synced to ${account.serverUrl.removePrefix("https://")} is deleted. This phone keeps its library.") },
        confirmButton = { TextButton({ vm.deleteAccount(); confirmDelete = false }) { Text("Delete", color = Rift.Danger) } },
        dismissButton = { TextButton({ confirmDelete = false }) { Text("Cancel") } },
    )
    if (newPlaylist) {
        NameDialog("New playlist", "", "Create", onDismiss = { newPlaylist = false }) { name -> val id = vm.createPlaylist(name); addTarget?.let { vm.addToPlaylist(id, it) }; addTarget = null; newPlaylist = false }
    }
    addTarget?.let { t -> if (!newPlaylist) AddToPlaylistSheet(t, library, onDismiss = { addTarget = null }, onNew = { newPlaylist = true }, onPick = { vm.addToPlaylist(it, t); addTarget = null }) }
    if (consentPrompt) AlertDialog(
        onDismissRequest = { vm.answerConsent(false) }, containerColor = Rift.Surface,
        title = { Text("Allow all songs?") },
        text = { Text(CONSENT_TEXT) },
        confirmButton = { TextButton({ vm.answerConsent(true) }) { Text("Allow and play") } },
        dismissButton = { TextButton({ vm.answerConsent(false) }) { Text("Not now") } },
    )
    addingTo?.let { id ->
        val p = library.playlists.firstOrNull { it.id == id }
        if (p == null) addingTo = null
        else AddSongsSheet(p.name, picker, p.tracks.map { it.id }.toSet(), recs[id]?.tracks.orEmpty(), vm::setPickerQuery, vm::submitPicker, { t -> vm.addToPlaylist(id, t) }, onDismiss = { addingTo = null })
    }
    if (importing) ImportDialog(importState, vm::importSpotify, onOpen = { id -> importing = false; tab = Tab.LIBRARY; collection = Collection.Of(id) }, onDismiss = { importing = false })
    renaming?.let { id -> NameDialog("Rename playlist", library.playlists.firstOrNull { it.id == id }?.name.orEmpty(), "Save", onDismiss = { renaming = null }) { n -> vm.renamePlaylist(id, n.trim()); renaming = null } }
    deleting?.let { id ->
        AlertDialog(
            onDismissRequest = { deleting = null }, containerColor = Rift.Surface,
            title = { Text("Delete \"${library.playlists.firstOrNull { it.id == id }?.name}\"?") },
            text = { Text("The songs stay in Liked Songs and your history.") },
            confirmButton = { TextButton({ vm.deletePlaylist(id); deleting = null; collection = null }) { Text("Delete") } },
            dismissButton = { TextButton({ deleting = null }) { Text("Cancel") } },
        )
    }
    if (editProfile) NameDialog("Your name", s.name, "Save", onDismiss = { editProfile = false }) { n -> vm.updateSettings { it.copy(name = n.trim()) }; editProfile = false }
    if (s.onboarded || tv) com.nopethedev.riftsolo.ui.updater.UpdateDialog(updateState, onUpdate = { app.updater.update() }, onLater = { app.updater.later() }, onDismiss = { app.updater.later() })
}

fun profileState(
    s: com.nopethedev.riftsolo.core.data.Settings, library: Library,
    components: Map<com.nopethedev.riftsolo.core.engine.ComponentId, com.nopethedev.riftsolo.core.engine.ComponentState>,
    nodeStatus: Map<String, com.nopethedev.riftsolo.core.engine.NodeStatus> = emptyMap(),
) = ProfileState(
    name = s.name, avatar = s.avatar, genres = s.genres, liked = library.liked.size, playlists = library.playlists.size, plays = library.plays,
    engine = s.engine, providers = s.providers, nodes = s.nodes, allowAllSongs = s.allowAllSongs, nodeStatus = nodeStatus, components = components,
)

/** Bottom navigation + mini player + full-screen player, or Watch's own frame; shared by the app and the screenshot tests. */
@Composable
fun MainScaffold(
    tab: Tab, onTab: (Tab) -> Unit, player: PlayerState, liked: Boolean, playerActions: PlayerActions, nowPlaying: Boolean,
    lyrics: LyricsUi = LyricsUi(), glass: Boolean = false,
    tabs: List<Tab> = Tab.entries,
    /** TV: the avatar in the top bar, Watch's section, and whether a title page is filling the screen. */
    avatar: String = "headphones:violet",
    section: WatchSection = WatchSection.HOME,
    onSection: (WatchSection) -> Unit = {},
    bare: Boolean = false,
    query: String = "",
    onQuery: (String) -> Unit = {},
    onSearch: () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    if (LocalIsTv.current) {
        Box(Modifier.fillMaxSize().background(Rift.Bg)) {
            TvMainScaffold(tab, onTab, player, liked, playerActions, tabs, glass, avatar, section, onSection, bare, content)
            AnimatedVisibility(nowPlaying && player.current != null, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
                NowPlayingScreen(player, liked, playerActions, lyrics = lyrics)
            }
        }
        return
    }
    // Watch is its own interface: the music tabs and player make way for Watch's top bar and tabs.
    if (tab == Tab.WATCH) {
        PhoneWatchScaffold(section, onSection, { onTab(Tab.HOME) }, avatar, { onTab(Tab.PROFILE) }, query, onQuery, onSearch, glass, bare) { bottom ->
            content(PaddingValues(bottom = bottom))
        }
        return
    }
    Box(Modifier.fillMaxSize().background(Rift.Bg)) {
        Scaffold(
            containerColor = Rift.Bg,
            contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
            bottomBar = {
                val nav: @Composable (Boolean) -> Unit = { inGlass ->
                    NavigationBar(containerColor = Color.Transparent, tonalElevation = 0.dp, windowInsets = if (inGlass) androidx.compose.foundation.layout.WindowInsets(0) else NavigationBarDefaults.windowInsets) {
                        tabs.forEach { t ->
                            NavigationBarItem(
                                selected = t == tab, onClick = { onTab(t) },
                                icon = { Icon(if (t == tab) t.on else t.off, t.label) }, label = { Text(t.label) },
                                colors = NavigationBarItemDefaults.colors(selectedIconColor = Color.White, selectedTextColor = Color.White, indicatorColor = Rift.Accent.copy(alpha = 0.35f), unselectedIconColor = Rift.Muted, unselectedTextColor = Rift.Muted),
                            )
                        }
                    }
                }
                val glassBar = LocalGlassBar.current
                if (glass && Glass.supported && glassBar != null) {
                    // The glass pill is drawn by a separate view laid over the app (see GlassOverlay); here we only hand
                    // it the bar and leave room for it, so lists still scroll underneath.
                    val content: @Composable () -> Unit = {
                        Column(Modifier.padding(top = 6.dp)) {
                            MiniPlayer(player, liked, playerActions, Modifier.padding(bottom = 2.dp))
                            nav(true)
                        }
                    }
                    SideEffect { glassBar.content = if (nowPlaying) null else content }
                    DisposableEffect(glassBar) { onDispose { glassBar.content = null } }
                    val h = with(LocalDensity.current) { glassBar.heightPx.toDp() }
                    Spacer(Modifier.navigationBarsPadding().padding(bottom = 12.dp).height(if (h > 0.dp) h else 140.dp))
                } else Column(Modifier.background(Brush.verticalGradient(listOf(Color.Transparent, Rift.Bg.copy(alpha = 0.97f), Rift.Bg), 0f, 120f))) {
                    MiniPlayer(player, liked, playerActions, Modifier.padding(bottom = 4.dp))
                    nav(false)
                }
            },
        ) { pad -> content(pad) }
        AnimatedVisibility(nowPlaying && player.current != null, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
            NowPlayingScreen(player, liked, playerActions, lyrics = lyrics)
        }
    }
}

/**
 * TV layout, laid out like the website: avatar on the left, the Watch | Music switch and the sections in the middle, logo
 * on the right. Watch and Music are two interfaces; only Music has the now-playing bar. With [glass] (off by default) the
 * screen gets soft accent glows and a glass player bar; no live blur, which TV chips are too slow for.
 */
@Composable
private fun TvMainScaffold(
    tab: Tab, onTab: (Tab) -> Unit, player: PlayerState, liked: Boolean, playerActions: PlayerActions, tabs: List<Tab>, glass: Boolean,
    avatar: String, section: WatchSection, onSection: (WatchSection) -> Unit, bare: Boolean,
    content: @Composable (PaddingValues) -> Unit,
) {
    val accent = Rift.Accent
    val glows = if (!glass) Modifier else Modifier.drawBehind {
        drawRect(Brush.radialGradient(listOf(accent.copy(alpha = 0.4f), Color.Transparent), center = Offset(0f, 0f), radius = size.height * 0.8f))
        drawRect(Brush.radialGradient(listOf(accent.copy(alpha = 0.3f), Color.Transparent), center = Offset(size.width, size.height), radius = size.height * 0.8f))
    }
    val watching = tab == Tab.WATCH
    // Coming to Music (or changing its section), the remote starts on the section's pill. Watch puts it on its banner.
    val musicTabs = remember { Tab.entries.associateWith { FocusRequester() } }
    LaunchedEffect(tab) {
        if (watching) return@LaunchedEffect
        kotlinx.coroutines.delay(100)
        runCatching { musicTabs[tab]?.requestFocus() }
    }
    Column(Modifier.fillMaxSize().background(Rift.Bg).then(glows)) {
        if (!bare) TvStyle {
            TopBar(
                watch = watching,
                onSwitch = { watch -> onTab(if (watch) Tab.WATCH else Tab.HOME) },
                avatar = { TvAvatar(avatar) { onTab(Tab.PROFILE) } },
                showSwitch = Tab.WATCH in tabs,
            ) {
                if (watching) TvWatchSections(section, onSection)
                else listOf(Tab.HOME, Tab.SEARCH, Tab.LIBRARY).forEach { t ->
                    Pill(
                        if (t == Tab.SEARCH) null else t.label, { onTab(t) }, Modifier.focusRequester(musicTabs.getValue(t)),
                        icon = if (t == Tab.SEARCH) t.on else null, selected = t == tab, contentDescription = t.label, focus = "nav-${t.name}",
                    )
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) { content(PaddingValues(bottom = 12.dp)) }
        if (!watching && player.current != null) {
            Box(
                if (glass) Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp).glassPanel(RoundedCornerShape(20.dp)).padding(horizontal = 4.dp, vertical = 4.dp)
                else Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Rift.Bg, Rift.Bg))).padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                MiniPlayer(player, liked, playerActions, Modifier.tvFocus(RoundedCornerShape(14.dp), tag = "tv-mini-player", register = true))
            }
        }
    }
}

/** A still "glass" surface: a diagonal sheen over a faint tint, with light catching the top edge. */
private fun Modifier.glassPanel(shape: Shape, tint: Color = Color.White.copy(alpha = 0.05f)): Modifier = clip(shape)
    .background(tint)
    .background(Brush.linearGradient(0f to Color.White.copy(alpha = 0.16f), 0.42f to Color.White.copy(alpha = 0.04f), 0.65f to Color.White.copy(alpha = 0.02f), 1f to Color.White.copy(alpha = 0.10f)))
    .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.40f), Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.18f))), shape)

@Composable
private fun ProfileOrSettings(settings: Boolean, state: ProfileState, actions: ProfileActions, pad: PaddingValues) =
    if (settings) SettingsScreen(state, actions, pad) else ProfileScreen(state, actions, pad)

sealed interface Page {
    data class ArtistP(val name: String) : Page
    data class AlbumP(val album: com.nopethedev.riftsolo.core.taste.Album) : Page
}

@Composable
private fun NameDialog(title: String, initial: String, confirm: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Rift.Surface,
        title = { Text(title) },
        text = { OutlinedTextField(text, { text = it }, singleLine = true, shape = RoundedCornerShape(12.dp), colors = fieldColors()) },
        confirmButton = { TextButton({ onConfirm(text) }) { Text(confirm) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddToPlaylistSheet(track: Track, library: Library, onDismiss: () -> Unit, onNew: () -> Unit, onPick: (String) -> Unit) {
    ModalBottomSheet(onDismiss, containerColor = Rift.Surface) {
        ListItem(headlineContent = { Text(track.title) }, supportingContent = { Text(track.artist) }, leadingContent = { Artwork(track.artworkUrl, track.id, 48.dp) }, colors = ListItemDefaults.colors(containerColor = Color.Transparent))
        LazyColumn(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            item { ListItem(headlineContent = { Text("New playlist") }, leadingContent = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) }, colors = ListItemDefaults.colors(containerColor = Color.Transparent), trailingContent = { TextButton(onNew) { Text("Create") } }) }
            items(library.playlists, key = { it.id }) { p ->
                ListItem(headlineContent = { Text(p.name) }, supportingContent = { Text("${p.tracks.size} songs") }, colors = ListItemDefaults.colors(containerColor = Color.Transparent), trailingContent = { TextButton({ onPick(p.id) }) { Text("Add") } })
            }
        }
    }
}

