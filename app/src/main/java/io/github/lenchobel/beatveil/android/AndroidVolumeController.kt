package io.github.lenchobel.beatveil.android

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import io.github.lenchobel.beatveil.core.DebugLog
import io.github.lenchobel.beatveil.core.VolumeController

/**
 * Mutes and restores the music stream.
 *
 * Mutes with ADJUST_MUTE (the supported way). If the phone does not report the stream as muted
 * afterwards, falls back to volume 0 so an ad can never slip through silently.
 */
class AndroidVolumeController(context: Context) : VolumeController {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var fade: Runnable? = null
    private var fadeTarget: Int? = null
    private var viaZero = false
    private var useZeroFallback = false

    override fun isMuted(): Boolean =
        audio.isStreamMute(STREAM) || (viaZero && audio.getStreamVolume(STREAM) == 0)

    override fun index(): Int =
        if (fade != null) fadeTarget ?: audio.getStreamVolume(STREAM) else audio.getStreamVolume(STREAM)

    override fun mute() {
        cancelFade()
        viaZero = false
        if (useZeroFallback) {
            setZero()
            return
        }
        try {
            audio.adjustStreamVolume(STREAM, AudioManager.ADJUST_MUTE, 0)
        } catch (e: SecurityException) {
            DebugLog.add("volume", "ADJUST_MUTE was refused: ${e.message}")
        }
        if (!audio.isStreamMute(STREAM)) {
            useZeroFallback = true
            setZero()
            DebugLog.add("volume", "This phone did not report a mute, so volume 0 was used instead.")
        }
    }

    private fun setZero() {
        try {
            audio.setStreamVolume(STREAM, 0, 0)
            viaZero = true
        } catch (e: SecurityException) {
            DebugLog.add("volume", "Could not mute at all: ${e.message}")
        }
    }

    override fun restore(targetIndex: Int, fadeMs: Long) {
        cancelFade()
        viaZero = false
        val max = audio.getStreamMaxVolume(STREAM)
        val target = targetIndex.coerceIn(1, max)
        if (fadeMs <= 0L || target <= 2) {
            unmute()
            if (audio.getStreamVolume(STREAM) != target) setIndex(target)
            return
        }
        // Gentle return: start quiet, then climb one step at a time up to the old volume.
        fadeTarget = target
        setIndex(1)
        unmute()
        val interval = (fadeMs / (target - 1)).coerceAtLeast(30L)
        var step = 1
        val ramp = object : Runnable {
            override fun run() {
                if (audio.getStreamVolume(STREAM) != step) {
                    fade = null // the user touched the volume, so stop helping
                    fadeTarget = null
                    return
                }
                step++
                setIndex(step)
                if (step < target) {
                    handler.postDelayed(this, interval)
                } else {
                    fade = null
                    fadeTarget = null
                }
            }
        }
        fade = ramp
        handler.postDelayed(ramp, interval)
    }

    override fun cancelFade() {
        fade?.let { handler.removeCallbacks(it) }
        fade = null
        fadeTarget = null
    }

    private fun unmute() {
        try {
            audio.adjustStreamVolume(STREAM, AudioManager.ADJUST_UNMUTE, 0)
        } catch (e: SecurityException) {
            DebugLog.add("volume", "ADJUST_UNMUTE was refused: ${e.message}")
        }
    }

    private fun setIndex(i: Int) {
        try {
            audio.setStreamVolume(STREAM, i, 0)
        } catch (e: SecurityException) {
            DebugLog.add("volume", "Could not set the volume: ${e.message}")
        }
    }

    private companion object {
        const val STREAM = AudioManager.STREAM_MUSIC
    }
}
