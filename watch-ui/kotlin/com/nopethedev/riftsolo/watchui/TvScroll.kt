@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.nopethedev.riftsolo.watchui

import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp

/**
 * How a TV scrolls, as on Netflix: in a row the selected card always sits at the same spot and the row slides under
 * it; the page moves a whole row at a time (see [BrowsePage]). Scrolling "just far enough to see it" made cards that
 * open and close jerk the row back and forth while a direction was held.
 */
@Composable
internal fun PinnedRow(tv: Boolean, edge: Dp, content: @Composable () -> Unit) {
    if (!tv) return content()
    val px = with(LocalDensity.current) { edge.toPx() }
    val spec = remember(px) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) = offset - px
        }
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec, content = content)
}

/** A list that focus never scrolls by itself. */
internal val StillSpec = object : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) = 0f
}
