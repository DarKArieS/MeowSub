package com.nekroz.meowsub.data.video

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.Surface
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Shows a video file's pictures in step with the audio, which [com.nekroz.meowsub.data.audio.PcmPlayer]
 * plays from its decoded cache: the audio is the clock and this muted [MediaPlayer] follows it.
 * While playing, small drift is taken up by running the video a little faster or slower, and
 * a large one (a jump in the audio) by seeking. While paused it shows the frame at the cursor.
 *
 * Must be used from the main thread, where its listeners are called.
 */
class VideoPlayer(
    context: Context,
    uri: Uri,
    private val onSize: (width: Int, height: Int) -> Unit,
    private val onError: (String) -> Unit,
) {
    private val mp = MediaPlayer()
    private var prepared = false
    private var released = false
    private var durationMs = 0L

    /** What the editor asks for: follow the audio at [wantMs], or stand still showing it. */
    private var wantPlaying = false
    private var wantMs = 0L

    /** The media player is started (not paused). */
    private var running = false
    private var speed = 1f

    /** A seek is in flight; seeks asked for meanwhile are folded into [pendingSeekMs]. */
    private var seeking = false
    private var pendingSeekMs: Long? = null
    private var seekStartNs = 0L
    private var seekWhileRunning = false

    /** How long a seek took during playback: later seeks aim that far ahead of the audio. */
    private var seekLeadMs = 0L

    /** Frame position last asked for while paused (to skip repeated seeks to the same place). */
    private var shownMs = -1L

    init {
        mp.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                .build()
        )
        mp.setVolume(0f, 0f)
        mp.setOnPreparedListener {
            val hasVideo = runCatching {
                mp.trackInfo.any { it.trackType == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_VIDEO }
            }.getOrDefault(true)
            if (!hasVideo) return@setOnPreparedListener fail("No video track")
            prepared = true
            durationMs = mp.duration.toLong().coerceAtLeast(0)
            apply(force = true)
        }
        mp.setOnVideoSizeChangedListener { _, w, h -> if (w > 0 && h > 0) onSize(w, h) }
        mp.setOnSeekCompleteListener { onSeekComplete() }
        mp.setOnCompletionListener { running = false }
        mp.setOnErrorListener { _, what, extra ->
            fail("MediaPlayer error $what/$extra")
            true
        }
        try {
            mp.setDataSource(context, uri)
            mp.prepareAsync()
        } catch (e: Exception) {
            // Reported later, like the player's own errors: not from inside the constructor.
            Handler(Looper.getMainLooper()).post { fail(e.message ?: e.javaClass.simpleName) }
        }
    }

    fun setSurface(surface: Surface?) {
        if (released) return
        runCatching { mp.setSurface(surface) }
        // A new surface starts blank: draw the paused frame again.
        if (surface != null && prepared && !running) apply(force = true)
    }

    /**
     * Follows the audio: [playing] at [positionMs], or paused showing [positionMs].
     * Called for every playback update.
     */
    fun sync(playing: Boolean, positionMs: Long) {
        wantPlaying = playing
        wantMs = positionMs
        if (prepared && !released) apply()
    }

    fun release() {
        if (released) return
        released = true
        runCatching { mp.release() }
    }

    private fun apply(force: Boolean = false) {
        try {
            // Past the video's end (shorter than the audio): hold its last frame.
            if (wantPlaying && wantMs < durationMs - END_MARGIN_MS) {
                if (!running) {
                    seek(wantMs + seekLeadMs, whileRunning = true)
                    mp.start()
                    running = true
                } else if (!seeking) {
                    correctDrift()
                }
            } else {
                if (running) {
                    if (speed != 1f) setSpeed(1f)
                    mp.pause()
                    running = false
                }
                val target = wantMs.coerceIn(0, durationMs)
                if (force || target != shownMs) seek(target, whileRunning = false)
            }
        } catch (e: IllegalStateException) {
            fail(e.message ?: e.javaClass.simpleName)
        }
    }

    private fun correctDrift() {
        val drift = mp.currentPosition - wantMs // > 0: the video is ahead
        when {
            abs(drift) > RESEEK_MS -> seek(wantMs + seekLeadMs, whileRunning = true)
            abs(drift) < IN_SYNC_MS -> setSpeed(1f)
            else -> {
                // Take the drift up over about a second, in coarse steps to avoid constant changes.
                val s = (1f - drift / 1000f).coerceIn(MIN_SPEED, MAX_SPEED)
                setSpeed((s / SPEED_STEP).roundToInt() * SPEED_STEP)
            }
        }
    }

    /** Only while running: on a paused player, a non-zero speed would start it. */
    private fun setSpeed(value: Float) {
        if (value == speed) return
        speed = value
        mp.playbackParams = mp.playbackParams.setSpeed(value)
    }

    private fun seek(ms: Long, whileRunning: Boolean) {
        val target = ms.coerceIn(0, durationMs)
        if (!whileRunning) shownMs = target
        if (seeking) {
            pendingSeekMs = target
            return
        }
        seeking = true
        seekWhileRunning = whileRunning
        seekStartNs = System.nanoTime()
        mp.seekTo(target, MediaPlayer.SEEK_CLOSEST)
    }

    private fun onSeekComplete() {
        if (released) return
        if (seekWhileRunning && running) {
            seekLeadMs = ((System.nanoTime() - seekStartNs) / 1_000_000).coerceIn(0, MAX_SEEK_LEAD_MS)
        }
        seeking = false
        val pending = pendingSeekMs ?: return
        pendingSeekMs = null
        // While playing, a queued target is stale by now: the next sync works out a fresh one.
        if (!running) runCatching { seek(pending, whileRunning = false) }
    }

    private fun fail(reason: String) {
        if (released) return
        release()
        onError(reason)
    }

    private companion object {
        const val IN_SYNC_MS = 25L
        const val RESEEK_MS = 400L
        const val MAX_SEEK_LEAD_MS = 1_000L
        const val END_MARGIN_MS = 100L
        const val MIN_SPEED = 0.75f
        const val MAX_SPEED = 1.25f
        const val SPEED_STEP = 0.05f
    }
}
