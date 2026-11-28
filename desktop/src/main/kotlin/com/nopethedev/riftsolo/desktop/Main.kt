package com.nopethedev.riftsolo.desktop

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
        val windowState = rememberWindowState(size = DpSize(1280.dp, 820.dp))
        val fullscreen by state.fullscreen.collectAsState()
        var before by remember { mutableStateOf(WindowPlacement.Floating) }
        LaunchedEffect(fullscreen) {
            if (fullscreen) { if (windowState.placement != WindowPlacement.Fullscreen) before = windowState.placement; windowState.placement = WindowPlacement.Fullscreen }
            else if (windowState.placement == WindowPlacement.Fullscreen) windowState.placement = before
        }
        Window(
            onCloseRequest = { runCatching { state.shutdown() }; exitApplication() },
            title = "Rift Solo",
            icon = painterResource("icon.png"),
            state = windowState,
            onKeyEvent = { e ->
                // F11 toggles full screen, Esc leaves it.
                if (e.type != KeyEventType.KeyDown) false
                else when (e.key) {
                    Key.F11 -> { state.toggleFullscreen(); true }
                    Key.Escape -> if (state.fullscreen.value) { state.toggleFullscreen(); true } else false
                    else -> false
                }
            },
        ) {
            window.minimumSize = java.awt.Dimension(980, 640)
            App(state)
        }
    }
}
