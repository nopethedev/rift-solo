package com.nopethedev.riftsolo.watchui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage

/**
 * A title in its own lettering, as on Netflix: the [logo] picture in a box [height] tall, or the name in plain text
 * when there's none (or it won't load). [pending] leaves the box empty while it's still being looked up, so the name
 * doesn't flash up first.
 */
@Composable
internal fun TitleArt(
    title: String, logo: String?, height: Dp, maxWidth: Dp, size: TextUnit, modifier: Modifier = Modifier,
    color: Color = Color.White, centered: Boolean = false, pending: Boolean = false,
) {
    var failed by remember(logo) { mutableStateOf(false) }
    val align = if (centered) Alignment.BottomCenter else Alignment.BottomStart
    Box(modifier.widthIn(max = maxWidth).height(height), contentAlignment = align) {
        if (logo != null && !failed) AsyncImage(logo, title, Modifier.fillMaxSize(), alignment = align, contentScale = ContentScale.Fit, onError = { failed = true })
        else if (!pending) Text(title, color = color, fontSize = size, lineHeight = size * 1.15f, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = if (centered) TextAlign.Center else TextAlign.Start)
    }
}
