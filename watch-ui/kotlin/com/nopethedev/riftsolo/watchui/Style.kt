package com.nopethedev.riftsolo.watchui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The host app's theme, and whether this is a TV (remote) or a window with a mouse. */
data class WatchStyle(
    val bg: Color = Color(0xFF0B0B10),
    val surface: Color = Color(0xFF1C1C22),
    val accent: Color = Color(0xFF7C3AED),
    val accentLight: Color = Color(0xFFA78BFA),
    val text: Color = Color(0xFFF3F3FA),
    val muted: Color = Color(0xFF9A9AB2),
    val tv: Boolean = false,
)

val LocalWatchStyle = staticCompositionLocalOf { WatchStyle() }

/** Lets the TV app remember which item had the remote, so Back returns to it. [modifier] goes on each focusable item. */
fun interface WatchFocus {
    @Composable
    fun modifier(key: String): Modifier
}

val LocalWatchFocus = staticCompositionLocalOf<WatchFocus?> { null }

@Composable
internal fun focusKey(key: String?): Modifier = if (key == null) Modifier else LocalWatchFocus.current?.modifier(key) ?: Modifier

/** A flat translucent panel. */
fun Modifier.glass(shape: Shape, fill: Float = 0.1f): Modifier = this.clip(shape).background(Color.White.copy(alpha = fill))

/**
 * A pill or round button. [solid] is the white one (Play, the active Watch/Music side); [selected] is the current
 * section. A pointed-at pill lights up. On a TV only the one the remote is on is white, so it can't be missed.
 */
@Composable
fun Pill(
    label: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    solid: Boolean = false,
    selected: Boolean = false,
    glass: Boolean = false,
    contentDescription: String? = label,
    focus: String? = null,
) {
    val style = LocalWatchStyle.current
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    var focused by remember { mutableStateOf(false) }
    val shape = CircleShape
    val lit = hovered || focused
    val fill = when {
        style.tv -> Modifier.clip(shape).background(
            when { focused -> Color.White; solid || selected -> Color.White.copy(alpha = 0.22f); glass -> Color.White.copy(alpha = 0.1f); else -> Color.Transparent },
        )
        solid -> Modifier.clip(shape).background(if (lit) Color(0xFFE4E4EE) else Color.White)
        glass -> Modifier.glass(shape, if (lit) 0.22f else 0.09f)
        selected -> Modifier.clip(shape).background(Color.White.copy(alpha = if (lit) 0.3f else 0.2f))
        lit -> Modifier.clip(shape).background(Color.White.copy(alpha = 0.14f))
        else -> Modifier.clip(shape)
    }
    val ink = if (if (style.tv) focused else solid) Color.Black else if (selected || lit || solid) style.text else style.text.copy(alpha = 0.75f)
    Box(
        modifier.then(fill)
            .then(if (focused && !style.tv) Modifier.border(2.dp, if (solid) style.accentLight else Color.White, shape) else Modifier)
            .then(focusKey(focus))
            .onFocusChanged { focused = it.isFocused }
            .hoverable(hover)
            .clickable(onClick = onClick)
            .padding(horizontal = if (label == null) 10.dp else 16.dp, vertical = if (label == null) 10.dp else 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (icon != null) Icon(icon, contentDescription, Modifier.size(18.dp), tint = ink)
            if (label != null) {
                if (icon != null) Spacer(Modifier.width(7.dp))
                Text(label, color = ink, fontSize = 13.sp, fontWeight = if (solid || selected) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1, softWrap = false)
            }
        }
    }
}

/** The purple "IN LIBRARY" tag. */
@Composable
internal fun LibraryBadge(modifier: Modifier = Modifier) {
    Text(
        "IN LIBRARY", modifier.clip(RoundedCornerShape(4.dp)).background(LocalWatchStyle.current.accent.copy(alpha = 0.92f)).padding(horizontal = 6.dp, vertical = 2.dp),
        color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false,
    )
}
