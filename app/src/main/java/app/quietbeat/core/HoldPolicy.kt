package app.quietbeat.core

/**
 * Zero-leak mode. Android only tells us an item is an ad AFTER the player switched to it, and the
 * audio can start a hair before that news reaches us. The only way to never hear the start of an
 * ad is to be quiet BEFORE it: a short "hold" just before a track ends, and while the player is
 * loading the next thing. The hold lets go as soon as we know the next item is music.
 */
object HoldPolicy {
    /** Timers are not exact. Treat "almost there" as there. */
    const val SLACK_MS = 15L

    data class Decision(val holdNow: Boolean, val recheckInMs: Long? = null)

    /** How long until the current item ends, or null when we cannot tell. */
    fun msUntilEnd(s: Snapshot, nowMs: Long): Long? {
        val duration = s.durationMs ?: return null
        val position = s.positionMs ?: return null
        val updatedAt = s.positionUpdatedAtMs ?: return null
        if (duration <= 0L || !s.active) return null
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
}
