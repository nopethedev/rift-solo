package com.nopethedev.riftsolo.ui.watch

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.util.LruCache
import android.view.TextureView
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.nopethedev.riftsolo.core.vidrift.PlayableStream
import com.nopethedev.riftsolo.core.vidrift.VidriftClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream

/** One preview picture per this much of the video. */
internal const val PREVIEW_STEP_MS = 5_000L

internal fun previewSlot(positionMs: Long): Int = (positionMs / PREVIEW_STEP_MS).toInt()

/**
 * Which picture to fetch next, or null for none. The one being looked at ([wanted]) comes first. Otherwise, when there's
 * bandwidth to spare ([background]), the whole video is covered roughly first (every two minutes), then more finely down
 * to every slot, each pass starting at [around] so the parts nearby arrive soonest.
 */
internal fun nextPreviewSlot(count: Int, done: (Int) -> Boolean, wanted: Int?, around: Int, background: Boolean): Int? {
    if (count <= 0) return null
    if (wanted != null) wanted.coerceIn(0, count - 1).let { if (!done(it)) return it }
    if (!background) return null
    val from = around.coerceIn(0, count - 1)
    for (stride in intArrayOf(24, 12, 6, 3, 1)) {
        val first = (from + stride - 1) / stride
        val steps = (count + stride - 1) / stride
        for (i in 0 until steps) {
            val slot = ((first + i) % steps) * stride
            if (!done(slot)) return slot
        }
    }
    return null
}

/** The fetched picture closest to [slot], no further than [within] slots (two minutes) away. */
internal fun nearestPreviewSlot(have: Set<Int>, slot: Int, within: Int = 24): Int? {
    for (d in 0..within) {
        if (slot - d in have) return slot - d
        if (slot + d in have) return slot + d
    }
    return null
}

/** The pictures of one video, kept small: compressed, with the last few decoded. */
internal class PreviewFrames {
    private val jpegs = mutableStateMapOf<Int, ByteArray>()
    private val decoded = LruCache<Int, ImageBitmap>(12)

    fun has(slot: Int) = slot in jpegs

    fun put(slot: Int, picture: Bitmap) {
        jpegs[slot] = ByteArrayOutputStream().also { picture.compress(Bitmap.CompressFormat.JPEG, 70, it) }.toByteArray()
    }

    /** Read while composing, so a picture that arrives later shows up by itself. */
    fun at(positionMs: Long): ImageBitmap? {
        val slot = nearestPreviewSlot(jpegs.keys, previewSlot(positionMs)) ?: return null
        decoded.get(slot)?.let { return it }
        val bytes = jpegs[slot] ?: return null
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()?.also { decoded.put(slot, it) }
    }
}

private const val PICTURE_WIDTH = 240
private const val PICTURE_HEIGHT = 135

/**
 * Fills [frames] by seeking a second, muted player through the lowest quality of [stream] and copying what it draws.
 * It only works in software, so it never takes the hardware decoder the film needs, and on mobile data it only fetches
 * pictures that are actually being scrubbed to. Any failure just means no pictures.
 *
 * Place it under the video: it's a real (tiny) view, which the video surface covers.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun SeekPreviewLoader(
    frames: PreviewFrames,
    stream: PlayableStream?,
    durationMs: Long,
    wanted: () -> Long?,
    positionMs: () -> Long,
    /** Whether the film itself has plenty buffered, so fetching ahead can't stall it. */
    spare: () -> Boolean,
) {
    val context = LocalContext.current
    val view = remember { TextureView(context) }
    AndroidView({ view }, Modifier.size(160.dp, 90.dp))
    val want by rememberUpdatedState(wanted)
    val at by rememberUpdatedState(positionMs)
    val idle by rememberUpdatedState(spare)
    LaunchedEffect(frames, stream?.url, durationMs > 0) {
        val s = stream ?: return@LaunchedEffect
        if (durationMs <= 0) return@LaunchedEffect
        delay(3000) // the film gets going first
        var drawn: CompletableDeferred<Boolean>? = null
        var broken = false
        val player = previewPlayer(context)
        try {
            player.setVideoTextureView(view)
            player.addListener(object : Player.Listener {
                override fun onRenderedFirstFrame() { drawn?.complete(true) }
                override fun onPlayerError(error: PlaybackException) { broken = true; drawn?.complete(false) }
            })
            val data = DefaultHttpDataSource.Factory()
                .setDefaultRequestProperties(s.headers)
                .setUserAgent(s.headers["User-Agent"] ?: VidriftClient.BROWSER_UA)
                .setAllowCrossProtocolRedirects(true)
            val item = MediaItem.Builder().setUri(s.url).setMimeType(if (s.kind == "hls") "application/x-mpegURL" else "video/mp4").build()
            player.setMediaSource(DefaultMediaSourceFactory(data).createMediaSource(item))
            player.prepare()

            val count = previewSlot(durationMs) + 1
            val failed = mutableSetOf<Int>()
            var misses = 0
            val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            while (!broken && misses < 4) {
                val asked = want()
                val slot = nextPreviewSlot(
                    count, { frames.has(it) || it in failed }, asked?.let(::previewSlot), previewSlot(at()),
                    background = !connectivity.isActiveNetworkMetered && idle(),
                )
                if (slot == null) { delay(100); continue }
                val frame = CompletableDeferred<Boolean>()
                drawn = frame
                player.seekTo((slot * PREVIEW_STEP_MS).coerceAtMost((durationMs - 1000).coerceAtLeast(0)))
                if (withTimeoutOrNull(8000) { frame.await() } != true) { failed += slot; misses++; continue }
                delay(60) // the frame reaches the view on its next draw
                val picture = view.getBitmap(PICTURE_WIDTH, PICTURE_HEIGHT)
                if (picture == null) { failed += slot; misses++; continue }
                misses = 0
                frames.put(slot, picture)
                picture.recycle()
                if (asked == null) delay(150) // filling in the background can take its time
            }
        } finally {
            player.release()
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
private fun previewPlayer(context: Context): ExoPlayer {
    val software = MediaCodecSelector { mime, secure, tunneling -> MediaCodecSelector.DEFAULT.getDecoderInfos(mime, secure, tunneling).filter { it.softwareOnly } }
    return ExoPlayer.Builder(context, DefaultRenderersFactory(context).setMediaCodecSelector(software))
        .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(1_000, 1_000, 250, 500).build())
        .build()
        .apply {
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setForceLowestBitrate(true)
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
            setSeekParameters(SeekParameters.CLOSEST_SYNC) // the nearest whole picture is enough, and much quicker
            volume = 0f
            playWhenReady = false
        }
}
