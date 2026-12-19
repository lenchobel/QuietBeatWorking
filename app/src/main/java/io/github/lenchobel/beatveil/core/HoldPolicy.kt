package io.github.lenchobel.beatveil.core

/**
 * Zero-leak mode. Android only tells us an item is an ad AFTER the player switched to it, and the
 * audio can start a hair before that news reaches us. The only way to never hear the start of an
 * ad is to be quiet BEFORE it: a short "hold" just before a track ends, and while the player is
 * loading the next thing. The hold lets go as soon as we know the next item is music.
 */
object HoldPolicy {
    /** Timers are not exact. Treat "almost there" as there. */
    const val SLACK_MS = 15L
    /** Maximum gap to bridge when a player blinks inactive (e.g. STATE_NONE) mid-transition. */
    const val INACTIVE_BRIDGE_MS = 1_500L
    /** Maximum window to hold when PlaybackState resets before MediaMetadata catches up. */
    const val METADATA_SETTLE_MS = 1_200L
    /** Re-sync long timers before track end so clock or crossfade drift cannot slip past. */
    const val MAX_WAIT_MS = 15_000L

    data class Decision(val holdNow: Boolean, val recheckInMs: Long? = null)

    /** How long until the current item ends, or null when we cannot tell. */
    fun msUntilEnd(s: Snapshot, nowMs: Long): Long? {
        val duration = s.durationMs ?: return null
        val position = s.positionMs ?: return null
        val updatedAt = s.positionUpdatedAtMs ?: return null
        if (duration <= 0L || updatedAt <= 0L || !s.active) return null
        val speed = if (s.speed > 0.01f) s.speed else 1f
        val current = position + ((nowMs - updatedAt) * speed).toLong()
        return ((duration - current) / speed).toLong()
    }

    fun decide(s: Snapshot, verdict: Verdict, strict: Boolean, leadMs: Long, nowMs: Long): Decision {
        if (!strict || verdict == Verdict.AD || !s.active) return Decision(false)
        if (s.transitioning || verdict == Verdict.UNSURE) return Decision(true)
        val remaining = msUntilEnd(s, nowMs) ?: return Decision(false)
        if (remaining <= leadMs + SLACK_MS) return Decision(true)
        return Decision(false, recheckInMs = remaining - leadMs)
    }

    /**
     * Stateful per-session tracker that keeps holds closed across real player transition races:
     * - Brief STATE_NONE / PAUSED gaps between a song and an ad.
     * - PlaybackState resetting to position ~0 before MediaMetadata updates to the next item.
     */
    class Tracker {
        private var holding = false
        private var holdItemKey: String? = null
        private var inactiveSinceMs: Long? = null
        private var settleSinceMs: Long? = null

        fun reset() {
            holding = false
            holdItemKey = null
            inactiveSinceMs = null
            settleSinceMs = null
        }

        fun evaluate(s: Snapshot, verdict: Verdict, strict: Boolean, leadMs: Long, nowMs: Long): Decision {
            if (!strict || verdict == Verdict.AD) {
                reset()
                return Decision(false)
            }

            val raw = decide(s, verdict, strict = true, leadMs = leadMs, nowMs = nowMs)
            val key = itemKey(s)

            if (raw.holdNow) {
                if (!holding) {
                    holding = true
                    holdItemKey = key
                }
                inactiveSinceMs = null
                settleSinceMs = null
                return raw
            }

            if (!holding) {
                return cappedRecheck(raw)
            }

            if (!s.active) {
                settleSinceMs = null
                val since = inactiveSinceMs ?: nowMs.also { inactiveSinceMs = it }
                val left = INACTIVE_BRIDGE_MS - (nowMs - since)
                if (left > 0L) return Decision(true, recheckInMs = left)
                reset()
                return Decision(false)
            }
            inactiveSinceMs = null

            // Release at once when metadata has actually changed to a confirmed non-ad item.
            if (key != null && key != holdItemKey) {
                reset()
                return cappedRecheck(raw)
            }

            // Metadata is still the old item (or missing) while PlaybackState jumped back: wait briefly for metadata.
            val since = settleSinceMs ?: nowMs.also { settleSinceMs = it }
            val left = METADATA_SETTLE_MS - (nowMs - since)
            if (left > 0L) return Decision(true, recheckInMs = left)

            reset()
            return cappedRecheck(raw)
        }

        private fun cappedRecheck(d: Decision): Decision {
            val wait = d.recheckInMs ?: return d
            if (wait <= MAX_WAIT_MS) return d
            return d.copy(recheckInMs = (wait - 1_000L).coerceAtMost(MAX_WAIT_MS))
        }

        private fun itemKey(s: Snapshot): String? {
            if (s.mediaId.isNullOrBlank() && s.title.isNullOrBlank() && s.artist.isNullOrBlank()) return null
            return "${s.mediaId.orEmpty()}|${s.title.orEmpty()}|${s.artist.orEmpty()}|${s.durationMs ?: 0L}"
        }
    }
}
