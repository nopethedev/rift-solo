package com.nopethedev.riftsolo.watchui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The "Watch | Music" switch in the middle of the top bar. Picking the other side swaps the whole interface. */
@Composable
fun AppSwitch(watch: Boolean, onSwitch: (watch: Boolean) -> Unit, icons: Boolean = true) {
    Row(Modifier.glass(CircleShape).padding(3.dp), verticalAlignment = Alignment.CenterVertically) {
        Pill("Watch", { onSwitch(true) }, icon = Icons.Rounded.Movie.takeIf { icons }, solid = watch, focus = "app-watch")
        Pill("Music", { onSwitch(false) }, icon = Icons.Rounded.MusicNote.takeIf { icons }, solid = !watch, focus = "app-music")
    }
}

/** The logo; [name] off leaves just the mark, for narrow screens. */
@Composable
fun RiftLogo(name: Boolean = true) {
    val style = LocalWatchStyle.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(24.dp).clip(RoundedCornerShape(7.dp)).background(style.accent), contentAlignment = Alignment.Center) {
            Text("R", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black)
        }
        if (name) {
            Spacer(Modifier.width(7.dp))
            Text("Rift Solo", color = style.text, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false)
        }
    }
}

/**
 * The website's top bar: who's watching on the left, the Watch | Music switch and this side's sections in the middle,
 * the logo on the right. [sections] is the glass pill next to the switch.
 */
@Composable
fun TopBar(watch: Boolean, onSwitch: (Boolean) -> Unit, avatar: @Composable () -> Unit, modifier: Modifier = Modifier, showSwitch: Boolean = true, sections: (@Composable () -> Unit)? = null) {
    Box(modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp)) {
        Box(Modifier.align(Alignment.CenterStart)) { avatar() }
        Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (showSwitch) AppSwitch(watch, onSwitch)
            // Plain words on a TV, as on Netflix; a panel around them elsewhere.
            if (sections != null) Row(if (LocalWatchStyle.current.tv) Modifier else Modifier.glass(CircleShape).padding(3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) { sections() }
        }
        // On a TV the middle is wide, so only the mark fits beside it.
        Box(Modifier.align(Alignment.CenterEnd)) { RiftLogo(name = !LocalWatchStyle.current.tv) }
    }
}
