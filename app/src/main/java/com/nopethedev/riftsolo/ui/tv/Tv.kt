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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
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
 * The focus state for D-pad / remote navigation: a plain white ring, as on Netflix, only while the item has focus, so
 * phone screens look exactly as they did before. Needs to come after the clickable so the ring draws above the
 * background.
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
        if (focused) Modifier.border(2.5.dp, Color.White, shape) else Modifier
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
 * A compact keyboard for a TV remote, six keys across as on Netflix: the D-pad moves between keys, OK types. Used by
 * search and for profile names. [done] adds a last key with that label.
 */
@Composable
fun TvKeyboard(
    onKey: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    done: String? = null,
    onDone: () -> Unit = {},
) {
    val keys = ('a'..'z').map(Char::toString) + ('1'..'9').map(Char::toString) + "0"
    Column(modifier.width(TV_KEYBOARD_WIDTH), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        keys.chunked(6).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                row.forEach { key ->
                    TvKey(Modifier.weight(1f).then(if (focusRequester != null && key == "a") Modifier.focusRequester(focusRequester) else Modifier), { onKey(key) }) {
                        Text(key.uppercase(), color = it, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            TvKey(Modifier.weight(1f), { onKey(" ") }) { Text("Space", color = it, fontSize = 12.sp, maxLines = 1) }
            TvKey(Modifier.weight(1f), onBackspace) { Icon(Icons.AutoMirrored.Rounded.Backspace, "Delete", Modifier.size(18.dp), tint = it) }
            TvKey(Modifier.weight(1f), onClear) { Text("Clear", color = it, fontSize = 12.sp, maxLines = 1) }
        }
        if (done != null) TvKey(Modifier.fillMaxWidth().padding(top = 6.dp), onDone) { Text(done, color = it, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
    }
}

val TV_KEYBOARD_WIDTH = 252.dp

/** [content] gets the colour to draw in: black on the white key the remote is on. */
@Composable
private fun TvKey(modifier: Modifier, onClick: () -> Unit, content: @Composable (Color) -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier.height(38.dp).onFocusChanged { focused = it.isFocused }.clip(RoundedCornerShape(6.dp))
            .background(if (focused) Color.White else Color.White.copy(alpha = 0.07f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content(if (focused) Color.Black else Rift.Text) }
}
