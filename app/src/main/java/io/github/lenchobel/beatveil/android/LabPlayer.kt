package io.github.lenchobel.beatveil.android

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.media.VolumeProvider
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import io.github.lenchobel.beatveil.core.AD_FLAG_KEY
import io.github.lenchobel.beatveil.core.Observable
import kotlin.math.PI
import kotlin.math.sin

/**
 * A fake media player inside BeatVeil. It publishes a media session, so you can check the whole
 * chain (detect, mute, restore) without waiting for a real ad. It can also play a quiet test tone
 * so you can hear the mute happen.
 */
class LabPlayer(private val context: Context) {
    enum class Kind(val label: String) {
        SONG("Play a song"),
        AD_FLAG("Ad: flag set"),
        AD_ID("Ad: ID only"),
        AD_TITLE("Ad: title only"),
        AD_CAST("Ad while casting"),
        SONG_THEN_AD("Song, then an ad"),
        LOOKALIKE("Song named 'Advertisement'"),
    }

    val status = Observable("Not running")
    val toneOn = Observable(false)

    private var session: MediaSession? = null
    private var tone: AudioTrack? = null
    private val handler = Handler(Looper.getMainLooper())
    private val script = mutableListOf<Runnable>()

    private fun ensure(): MediaSession {
        session?.let { return it }
        val s = MediaSession(context, "BeatVeilLab")
        s.setCallback(object : MediaSession.Callback() {})
        s.isActive = true
        session = s
        return s
    }

    fun play(kind: Kind) {
        cancelScript()
        if (kind == Kind.SONG_THEN_AD) {
            playDemo()
            return
        }
        val s = ensure()
        val md = MediaMetadata.Builder()
        var skipNext = true
        var casting = false
        when (kind) {
            Kind.SONG -> md.putString(MediaMetadata.METADATA_KEY_MEDIA_ID, "lab:track:1")
                .putString(MediaMetadata.METADATA_KEY_TITLE, "Lab Song")
                .putString(MediaMetadata.METADATA_KEY_ARTIST, "Lab Band")
            Kind.AD_FLAG -> {
                md.putString(MediaMetadata.METADATA_KEY_MEDIA_ID, "lab:flagged:1")
                    .putString(MediaMetadata.METADATA_KEY_TITLE, "Sponsored message")
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, "Someone")
                    .putLong(AD_FLAG_KEY, 1L)
                skipNext = false
            }
            Kind.AD_ID, Kind.AD_CAST -> {
                md.putString(MediaMetadata.METADATA_KEY_MEDIA_ID, "lab:ad:1")
                    .putString(MediaMetadata.METADATA_KEY_TITLE, "Break")
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, "Someone")
                skipNext = false
                casting = kind == Kind.AD_CAST
            }
            Kind.AD_TITLE -> {
                md.putString(MediaMetadata.METADATA_KEY_MEDIA_ID, "lab:track:2")
                    .putString(MediaMetadata.METADATA_KEY_TITLE, "Advertisement")
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, "Test Lab Ads")
                skipNext = false
            }
            Kind.SONG_THEN_AD -> Unit
            Kind.LOOKALIKE -> md.putString(MediaMetadata.METADATA_KEY_MEDIA_ID, "lab:track:3")
                .putString(MediaMetadata.METADATA_KEY_TITLE, "Advertisement")
                .putString(MediaMetadata.METADATA_KEY_ARTIST, "Real Band")
        }
        if (casting) {
            s.setPlaybackToRemote(object : VolumeProvider(VOLUME_CONTROL_ABSOLUTE, 100, 50) {})
        } else {
            s.setPlaybackToLocal(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
        }
        s.setMetadata(md.build())
        setState(s, PlaybackState.STATE_PLAYING, skipNext)
        status.set("Pretending: ${kind.label}")
    }

    /**
     * A 6 second song, a 150 ms gap where the player loads (like a real one), a 4 second ad, then a song.
     * With the test tone on, you can hear whether any ad sound gets through.
     */
    private fun playDemo() {
        val s = ensure()
        s.setPlaybackToLocal(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
        showItem(s, "lab:track:10", "Demo Song", "Lab Band", false, 6_000L)
        status.set("Demo: song (6 s), then an ad (4 s), then a song")
        after(6_000L) { setState(s, PlaybackState.STATE_BUFFERING, false) }
        after(6_150L) {
            showItem(s, "lab:ad:10", "Break", "Someone", true, 4_000L)
            status.set("Demo: ad playing")
        }
        after(10_150L) {
            showItem(s, "lab:track:11", "Demo Song 2", "Lab Band", false, 20_000L)
            status.set("Demo: song again")
        }
    }

    private fun showItem(s: MediaSession, id: String, title: String, artist: String, isAd: Boolean, durationMs: Long) {
        val md = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_MEDIA_ID, id)
            .putString(MediaMetadata.METADATA_KEY_TITLE, title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
            .putLong(MediaMetadata.METADATA_KEY_DURATION, durationMs)
        if (isAd) md.putLong(AD_FLAG_KEY, 1L)
        s.setMetadata(md.build())
        s.setPlaybackState(
            PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE)
                .setState(PlaybackState.STATE_PLAYING, 0L, 1f, SystemClock.elapsedRealtime())
                .build(),
        )
    }

    private fun after(delayMs: Long, block: () -> Unit) {
        val r = Runnable(block)
        script.add(r)
        handler.postDelayed(r, delayMs)
    }

    private fun cancelScript() {
        script.forEach { handler.removeCallbacks(it) }
        script.clear()
    }

    fun pause() {
        cancelScript()
        val s = session ?: return
        setState(s, PlaybackState.STATE_PAUSED, true)
        status.set("Paused")
    }

    fun stop() {
        cancelScript()
        session?.let {
            it.isActive = false
            it.release()
        }
        session = null
        status.set("Not running")
    }

    fun setTone(on: Boolean) {
        if (on) startTone() else stopTone()
        toneOn.set(on)
    }

    private fun setState(s: MediaSession, state: Int, skipNext: Boolean) {
        var actions = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_SEEK_TO
        if (skipNext) actions = actions or PlaybackState.ACTION_SKIP_TO_NEXT
        s.setPlaybackState(PlaybackState.Builder().setActions(actions).setState(state, 0L, 1f).build())
    }

    private fun startTone() {
        if (tone != null) return
        val rate = 22_050
        val frames = rate // one second, an exact number of cycles at 441 Hz
        val samples = ShortArray(frames) { i -> (sin(2.0 * PI * 441.0 * i / rate) * 3000).toInt().toShort() }
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(rate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setBufferSizeInBytes(frames * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        track.write(samples, 0, samples.size)
        track.setLoopPoints(0, frames, -1)
        track.play()
        tone = track
    }

    private fun stopTone() {
        tone?.let {
            it.stop()
            it.release()
        }
        tone = null
    }
}
