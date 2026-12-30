package io.github.lenchobel.beatveil.android

import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.PlaybackState
import io.github.lenchobel.beatveil.core.AD_FLAG_KEY
import io.github.lenchobel.beatveil.core.AdDetector
import io.github.lenchobel.beatveil.core.Snapshot
import io.github.lenchobel.beatveil.core.Verdict

/** Turns what a media app tells Android into a [Snapshot], and into readable log text. */
object SnapshotReader {
    fun read(c: MediaController): Snapshot {
        val md = c.metadata
        val ps = c.playbackState
        val info = c.playbackInfo
        val state = ps?.state
        val transitioning = state == PlaybackState.STATE_BUFFERING ||
            state == PlaybackState.STATE_CONNECTING ||
            state == PlaybackState.STATE_SKIPPING_TO_NEXT ||
            state == PlaybackState.STATE_SKIPPING_TO_PREVIOUS ||
            state == PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM
        val active = transitioning || state == PlaybackState.STATE_PLAYING
        val position = ps?.position?.takeIf { it >= 0L }
        return Snapshot(
            packageName = c.packageName,
            mediaId = md?.getString(MediaMetadata.METADATA_KEY_MEDIA_ID)?.takeUnless { it.isBlank() },
            title = md?.getString(MediaMetadata.METADATA_KEY_TITLE)?.takeUnless { it.isBlank() }
                ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)?.takeUnless { it.isBlank() },
            artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST)?.takeUnless { it.isBlank() }
                ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)?.takeUnless { it.isBlank() }
                ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)?.takeUnless { it.isBlank() },
            adFlag = if (md != null && md.containsKey(AD_FLAG_KEY)) md.getLong(AD_FLAG_KEY) else null,
            active = active,
            remote = info != null && info.playbackType == MediaController.PlaybackInfo.PLAYBACK_TYPE_REMOTE,
            canSkipNext = ps?.let { (it.actions and PlaybackState.ACTION_SKIP_TO_NEXT) != 0L },
            transitioning = transitioning,
            positionMs = position,
            positionUpdatedAtMs = if (position != null) ps?.lastPositionUpdateTime else null,
            durationMs = md?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.takeIf { it > 0L },
            speed = ps?.playbackSpeed ?: 1f,
            album = md?.getString(MediaMetadata.METADATA_KEY_ALBUM)?.takeUnless { it.isBlank() },
        )
    }

    /**
     * Everything an app exposes, for the developer Lab. Song details are hidden unless [showSongs]
     * is on, because they say what you listen to. Ads are never hidden: they are what we are here to learn about.
     */
    fun describe(c: MediaController, s: Snapshot, result: AdDetector.Result?, showSongs: Boolean): String {
        val hide = !showSongs && result?.verdict != Verdict.AD
        val ps = c.playbackState
        val md = c.metadata
        val sb = StringBuilder()
        sb.append(c.packageName)
            .append(" state=").append(stateName(ps?.state))
            .append(" remote=").append(s.remote)
            .append(" canSkipNext=").append(s.canSkipNext)
        if (s.durationMs != null) sb.append(" duration=").append(s.durationMs).append("ms")
        if (result != null) sb.append("\n  verdict=").append(result.verdict).append(" (").append(result.reason).append(")")
        sb.append("\n  id=").append(if (hide) idShape(s.mediaId) else s.mediaId)
            .append(" title=").append(if (hide) hidden(s.title) else s.title)
            .append(" artist=").append(if (hide) hidden(s.artist) else s.artist)
            .append(" adFlag=").append(s.adFlag)
        if (ps != null) {
            val a = ps.actions
            sb.append("\n  actions: next=").append((a and PlaybackState.ACTION_SKIP_TO_NEXT) != 0L)
                .append(" previous=").append((a and PlaybackState.ACTION_SKIP_TO_PREVIOUS) != 0L)
                .append(" seek=").append((a and PlaybackState.ACTION_SEEK_TO) != 0L)
                .append(" customActions=").append(ps.customActions.size)
        }
        if (md != null) {
            for (key in md.keySet().sorted()) {
                val value = valueOf(md, key)
                sb.append("\n  meta ").append(key).append(" = ")
                    .append(if (hide && isPersonal(key, value)) "(hidden)" else value)
            }
        } else {
            sb.append("\n  (no metadata)")
        }
        try {
            val queue = c.queue
            if (queue != null && queue.isNotEmpty()) {
                val next = queue.take(3).joinToString(", ") { item ->
                    val title = item.description.title?.toString()
                    if (hide && title?.contains("advert", ignoreCase = true) != true) "(hidden)" else title ?: "?"
                }
                sb.append("\n  queue: ").append(queue.size).append(" items, first: ").append(next)
            }
        } catch (e: Exception) {
            sb.append("\n  queue: unreadable")
        }
        try {
            val extras = c.extras
            if (extras != null && !extras.isEmpty) {
                sb.append("\n  session extras: ").append(extras.keySet().sorted().joinToString(", "))
            }
        } catch (e: Exception) {
            sb.append("\n  session extras: unreadable")
        }
        return sb.toString()
    }

    private val personalWords = listOf(
        "TITLE", "ARTIST", "ALBUM", "URI", "URL", "CONTEXT", "MEDIA_ID", "DESCRIPTION", "SUBTITLE",
        "ICON", "AUTHOR", "WRITER", "COMPOSER", "GENRE",
    )

    private fun isPersonal(key: String, value: String): Boolean {
        val k = key.uppercase()
        return personalWords.any { k.contains(it) } || value.startsWith("http") || value.contains("://")
    }

    private fun hidden(text: String?) = if (text == null) "null" else "(hidden)"

    /** "spotify:track:abc123" becomes "spotify:track:..." so the kind of item is visible but not which one. */
    private fun idShape(id: String?): String? {
        if (id == null) return null
        val parts = id.split(":")
        return if (parts.size >= 3) parts.take(2).joinToString(":") + ":..." else "(hidden)"
    }

    private val bitmapKeys = setOf(
        MediaMetadata.METADATA_KEY_ALBUM_ART,
        MediaMetadata.METADATA_KEY_ART,
        MediaMetadata.METADATA_KEY_DISPLAY_ICON,
    )

    private val ratingKeys = setOf(
        MediaMetadata.METADATA_KEY_RATING,
        MediaMetadata.METADATA_KEY_USER_RATING,
    )

    private fun valueOf(md: MediaMetadata, key: String): String {
        if (key in bitmapKeys) return "(bitmap)"
        if (key in ratingKeys) return "(rating)"
        return try {
            val text = md.getText(key)
            if (text != null) text.toString() else "${md.getLong(key)} (number)"
        } catch (_: Exception) {
            "(unreadable)"
        }
    }

    private fun stateName(state: Int?): String = when (state) {
        PlaybackState.STATE_PLAYING -> "PLAYING"
        PlaybackState.STATE_PAUSED -> "PAUSED"
        PlaybackState.STATE_STOPPED -> "STOPPED"
        PlaybackState.STATE_BUFFERING -> "BUFFERING"
        PlaybackState.STATE_CONNECTING -> "CONNECTING"
        PlaybackState.STATE_SKIPPING_TO_NEXT -> "SKIPPING_TO_NEXT"
        PlaybackState.STATE_SKIPPING_TO_PREVIOUS -> "SKIPPING_TO_PREVIOUS"
        PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM -> "SKIPPING_TO_QUEUE_ITEM"
        PlaybackState.STATE_NONE -> "NONE"
        PlaybackState.STATE_ERROR -> "ERROR"
        null -> "NO_STATE"
        else -> "STATE_$state"
    }
}
