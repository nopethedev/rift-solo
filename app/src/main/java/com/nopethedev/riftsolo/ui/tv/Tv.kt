package com.nopethedev.riftsolo.ui.tv

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nopethedev.riftsolo.ui.theme.Rift

/** True on Android TV / Google TV (leanback, television feature or the TV UI mode). False on phones. */
fun isTvDevice(context: Context): Boolean {
    val pm = context.packageManager
    val uiModeTv = (context.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_TELEVISION
    val feature = pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK) || pm.hasSystemFeature("android.hardware.type.television")
    return uiModeTv || feature
}

val LocalIsTv = compositionLocalOf { false }

/** Remembers the focused item per screen so Back can return focus to the card the user came from. */
class TvFocusMemory {
    private val requesters = HashMap<String, FocusRequester>()
    private val keys = HashMap<FocusRequester, String>()
    var lastKey by mutableStateOf<String?>(null)
        private set

    fun requester(key: String): FocusRequester = requesters.getOrPut(key) { FocusRequester() }
    fun register(key: String, requester: FocusRequester) { requesters[key] = requester; keys[requester] = key }
    fun noteFocused(tag: String?) { if (tag != null) lastKey = tag }
    fun restore(tag: String): Boolean {
        val r = requesters[tag] ?: return false
        return runCatching { r.requestFocus(); true }.getOrDefault(false)
    }
}

val LocalTvFocus = compositionLocalOf<TvFocusMemory?> { null }

/**
 * The Rift-style focus state for D-pad / remote navigation: a bright violet-white ring with a soft glow, only while
 * the item has focus, so phone screens look exactly as they did before. Needs to come after the clickable so the ring
 * draws above the background.
 */
fun Modifier.tvFocus(
    shape: Shape = RoundedCornerShape(8.dp),
    tag: String? = null,
    register: Boolean = false,
): Modifier = composed {
    if (!LocalIsTv.current) return@composed this
    val memory = LocalTvFocus.current
    var focused by remember { mutableStateOf(false) }
    val requester = remember { FocusRequester() }
    var m = this
    if (register) {
        m = m.focusRequester(requester)
        if (tag != null && memory != null) memory.register(tag, requester)
    }
    m.onFocusChanged { state ->
        if (state.isFocused != focused) focused = state.isFocused
        if (state.isFocused) memory?.noteFocused(tag)
    }.then(
        if (focused) Modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.03f))))
            .border(3.dp, Brush.linearGradient(listOf(Color.White, Rift.AccentLight, Rift.Accent)), shape)
        else Modifier
    )
}

fun Modifier.tvClickableFocus(shape: Shape = RoundedCornerShape(8.dp), enabled: Boolean = true, tag: String? = null, register: Boolean = false, onClick: () -> Unit): Modifier =
    this.clip(shape).tvFocus(shape, tag = tag, register = register).clickable(enabled = enabled, onClick = onClick)

/** Bigger type and posters on a TV, unchanged on a phone. */
@Composable
fun tvDp(phone: Dp, tv: Dp): Dp = if (LocalIsTv.current) tv else phone

@Composable
fun tvSp(phone: Int, tv: Int): Int = if (LocalIsTv.current) tv else phone

/**
 * Simple grid keyboard for a TV remote: D-pad moves between keys, OK types the key. Used on the Watch and music search
 * screens when the system keyboard is awkward with a remote.
 */
@Composable
fun TvKeyboard(
    onKey: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    val rows = listOf(
        listOf("a", "b", "c", "d", "e", "f", "g", "h", "i", "j"),
        listOf("k", "l", "m", "n", "o", "p", "q", "r", "s", "t"),
        listOf("u", "v", "w", "x", "y", "z", "1", "2", "3", "0"),
    )
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Rift.Surface).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { key ->
                    val req = if (focusRequester != null && row.first() == key && rows.first() == row) Modifier.focusRequester(focusRequester) else Modifier
                    Box(
                        Modifier.weight(1f).then(req).clip(RoundedCornerShape(10.dp)).background(Rift.Surface2)
                            .tvClickableFocus(RoundedCornerShape(10.dp)) { onKey(key) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(key.uppercase(), fontSize = 18.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TvKey("Space", Modifier.weight(1.4f)) { onKey(" ") }
            TvKey("Clear", Modifier.weight(1f)) { onClear() }
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Rift.Surface2).tvClickableFocus(RoundedCornerShape(10.dp)) { onBackspace() }.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Rounded.Backspace, "Backspace", tint = Rift.Text) }
            Box(
                Modifier.weight(1.4f).clip(RoundedCornerShape(10.dp)).background(Rift.Accent)
                    .tvClickableFocus(RoundedCornerShape(10.dp)) { onSearch() }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) { Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Search, null, Modifier.size(18.dp), tint = Color.White); Spacer(Modifier.width(6.dp)); Text("Search", color = Color.White, fontWeight = FontWeight.Bold) } }
        }
    }
}

@Composable
private fun TvKey(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(10.dp)).background(Rift.Surface2).tvClickableFocus(RoundedCornerShape(10.dp)) { onClick() }.padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
}
