package com.nopethedev.riftsolo.desktop

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.nopethedev.riftsolo.desktop.ui.App

fun main() {
    // NewPipe and Lavaplayer log a lot through java.util.logging / slf4j; keep the console quiet.
    System.setProperty("org.slf4j.simpleLogger.defaultLogLevel", "warn")
    val state = DesktopState()
    Runtime.getRuntime().addShutdownHook(Thread { runCatching { state.shutdown() } })
    application {
        val saved = state.session
        val windowState = rememberWindowState(
            placement = if (saved.maximized) WindowPlacement.Maximized else WindowPlacement.Floating,
            size = DpSize(saved.width.coerceAtLeast(980).dp, saved.height.coerceAtLeast(640).dp),
            position = savedPosition(saved),
        )
        // Full screen: remember how the window was, and put it back exactly so when leaving (never read back from the
        // window: some systems report full screen as maximized).
        val fullscreen by state.fullscreen.collectAsState()
        var before by remember { mutableStateOf<WindowPlacement?>(null) }
        LaunchedEffect(fullscreen) {
            if (fullscreen) { if (before == null) before = windowState.placement.takeIf { it != WindowPlacement.Fullscreen } ?: WindowPlacement.Floating; windowState.placement = WindowPlacement.Fullscreen }
            else before?.let { windowState.placement = it; before = null }
        }
        // Window size, position and maximized are saved with the session when the app closes.
        LaunchedEffect(Unit) {
            snapshotFlow { Triple(windowState.size, windowState.position, windowState.placement) }.collect { (size, pos, placement) ->
                when (placement) {
                    WindowPlacement.Floating -> state.windowInfo = state.windowInfo.copy(width = size.width.value.toInt(), height = size.height.value.toInt(), maximized = false,
                        x = (pos as? WindowPosition.Absolute)?.x?.value?.toInt(), y = (pos as? WindowPosition.Absolute)?.y?.value?.toInt())
                    WindowPlacement.Maximized -> state.windowInfo = state.windowInfo.copy(maximized = true)
                    WindowPlacement.Fullscreen -> {}
                }
            }
        }
        Window(
            onCloseRequest = { runCatching { state.shutdown() }; exitApplication() },
            title = "Rift Solo",
            icon = painterResource("icon.png"),
            state = windowState,
            onPreviewKeyEvent = { e ->
                // Esc leaves full screen, then the expanded view; F11 toggles full screen.
                if (e.type != KeyEventType.KeyDown) false
                else when (e.key) {
                    Key.F11 -> { state.toggleFullscreen(); true }
                    Key.Escape -> state.escape()
                    else -> false
                }
            },
        ) {
            window.minimumSize = java.awt.Dimension(980, 640)
            App(state)
        }
    }
}

/** Last window position, if it's still on a connected screen. */
private fun savedPosition(s: Session): WindowPosition {
    val x = s.x ?: return WindowPosition.PlatformDefault
    val y = s.y ?: return WindowPosition.PlatformDefault
    val onScreen = runCatching {
        java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.any { it.defaultConfiguration.bounds.contains(x + 40, y + 20) }
    }.getOrDefault(false)
    return if (onScreen) WindowPosition(x.dp, y.dp) else WindowPosition.PlatformDefault
}
