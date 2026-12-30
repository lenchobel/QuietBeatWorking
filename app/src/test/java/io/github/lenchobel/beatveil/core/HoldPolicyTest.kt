package io.github.lenchobel.beatveil.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** All numbers here are SAMPLE (made up). */
class HoldPolicyTest {
    private fun snap(
        active: Boolean = true,
        transitioning: Boolean = false,
        position: Long? = 100_000L,
        duration: Long? = 200_000L,
        updatedAt: Long? = 1_000L,
        speed: Float = 1f,
    ) = Snapshot("p", "id", "t", "a", active = active, transitioning = transitioning,
        positionMs = position, durationMs = duration, positionUpdatedAtMs = updatedAt, speed = speed)

    @Test fun offWhenStrictModeIsOff() =
        assertFalse(HoldPolicy.decide(snap(transitioning = true), Verdict.NOT_AD, false, 800, 1_000).holdNow)

    @Test fun noHoldWhenNothingIsPlaying() =
        assertFalse(HoldPolicy.decide(snap(active = false), Verdict.NOT_AD, true, 800, 1_000).holdNow)

    @Test fun noHoldDuringAnAdBecauseTheAdMuteTakesOver() =
        assertFalse(HoldPolicy.decide(snap(transitioning = true), Verdict.AD, true, 800, 1_000).holdNow)

    @Test fun holdsWhileTheNextItemIsLoading() =
        assertTrue(HoldPolicy.decide(snap(transitioning = true), Verdict.NOT_AD, true, 800, 1_000).holdNow)

    @Test fun holdsWhilePlayingWithNoMetadataYet() =
        assertTrue(HoldPolicy.decide(snap(), Verdict.UNSURE, true, 800, 1_000).holdNow)

    @Test fun holdsInTheLastMomentsOfASong() {
        // position 100s at t=1s, duration 200s. At t=100.3s the song has 99.7s... use a late position instead.
        val s = snap(position = 199_500L, duration = 200_000L, updatedAt = 1_000L)
        assertTrue(HoldPolicy.decide(s, Verdict.NOT_AD, true, 800, 1_000).holdNow)
    }

    @Test fun waitsWhenTheSongIsFarFromTheEnd() {
        val d = HoldPolicy.decide(snap(), Verdict.NOT_AD, true, 800, 1_000)
        assertFalse(d.holdNow)
        assertEquals(100_000L - 800L, d.recheckInMs)
    }

    @Test fun extrapolatesThePositionFromTheClock() {
        // reported at t=1s as 100s in; at t=51s it is 150s in, so 50s remain
        assertEquals(50_000L, HoldPolicy.msUntilEnd(snap(), 51_000L))
    }

    @Test fun respectsPlaybackSpeed() {
        // at double speed, 100s of music remaining takes 50s
        assertEquals(50_000L, HoldPolicy.msUntilEnd(snap(speed = 2f), 1_000L))
    }

    @Test fun unknownDurationMeansNoPreHold() {
        assertNull(HoldPolicy.msUntilEnd(snap(duration = null), 1_000L))
        assertFalse(HoldPolicy.decide(snap(duration = null), Verdict.NOT_AD, true, 800, 1_000).holdNow)
    }

    @Test fun pastTheEndHoldsUntilNewMetadataArrives() {
        val s = snap(position = 205_000L, duration = 200_000L)
        assertTrue(HoldPolicy.decide(s, Verdict.NOT_AD, true, 800, 1_000).holdNow)
    }

    @Test fun slackCoversTimerJitter() {
        // 810 ms left with an 800 ms lead: within the 15 ms slack
        val s = snap(position = 199_190L, duration = 200_000L)
        assertTrue(HoldPolicy.decide(s, Verdict.NOT_AD, true, 800, 1_000).holdNow)
    }

    @Test fun trackerBridgesBriefInactiveGapBetweenSongAndAd() {
        val tracker = HoldPolicy.Tracker()
        val endOfSong = snap(position = 199_200L, duration = 200_000L, updatedAt = 1_000L)
        assertTrue(tracker.evaluate(endOfSong, Verdict.NOT_AD, true, 1500, 1_000).holdNow)

        // Spotify emits STATE_NONE / PAUSED briefly before the ad starts.
        val gap = snap(active = false, position = 0L, duration = 200_000L, updatedAt = 1_800L)
        assertTrue(tracker.evaluate(gap, Verdict.NOT_AD, true, 1500, 1_900).holdNow)
    }

    @Test fun trackerHoldsAcrossStaleMetadataRaceThenReleasesOnNewSong() {
        val tracker = HoldPolicy.Tracker()
        val songAEnd = Snapshot("com.spotify.music", "spotify:track:A", "Song A", "Band",
            active = true, positionMs = 199_000L, durationMs = 200_000L, positionUpdatedAtMs = 1_000L)
        assertTrue(tracker.evaluate(songAEnd, Verdict.NOT_AD, true, 1500, 1_000).holdNow)

        // PlaybackState jumps to 0ms PLAYING before MediaMetadata updates off Song A.
        val stalePlayback = Snapshot("com.spotify.music", "spotify:track:A", "Song A", "Band",
            active = true, positionMs = 0L, durationMs = 200_000L, positionUpdatedAtMs = 2_000L)
        assertTrue(tracker.evaluate(stalePlayback, Verdict.NOT_AD, true, 1500, 2_100).holdNow)

        // When new Song B metadata arrives, release immediately.
        val songB = Snapshot("com.spotify.music", "spotify:track:B", "Song B", "Band",
            active = true, positionMs = 200L, durationMs = 180_000L, positionUpdatedAtMs = 2_200L)
        assertFalse(tracker.evaluate(songB, Verdict.NOT_AD, true, 1500, 2_250).holdNow)
    }

    @Test fun trackerReleasesPromptlyWhenUnsureStartupResolvesToMusic() {
        val tracker = HoldPolicy.Tracker()
        val unsure = Snapshot("com.spotify.music", null, null, null, active = true)
        assertTrue(tracker.evaluate(unsure, Verdict.UNSURE, true, 1500, 1_000).holdNow)

        val song = Snapshot("com.spotify.music", "spotify:track:1", "Song", "Band",
            active = true, positionMs = 100L, durationMs = 180_000L, positionUpdatedAtMs = 1_100L)
        assertFalse(tracker.evaluate(song, Verdict.NOT_AD, true, 1500, 1_150).holdNow)
    }

    @Test fun trackerReleasesPauseAfterInactiveBridgeExpires() {
        val tracker = HoldPolicy.Tracker()
        val endOfSong = snap(position = 199_200L, duration = 200_000L, updatedAt = 1_000L)
        assertTrue(tracker.evaluate(endOfSong, Verdict.NOT_AD, true, 1500, 1_000).holdNow)

        val paused = snap(active = false, position = 199_200L, duration = 200_000L, updatedAt = 1_000L)
        assertTrue(tracker.evaluate(paused, Verdict.NOT_AD, true, 1500, 1_500).holdNow)
        assertTrue(tracker.evaluate(paused, Verdict.NOT_AD, true, 1500, 3_100).holdNow)
        assertFalse(tracker.evaluate(paused, Verdict.NOT_AD, true, 1500, 5_000).holdNow)
    }
}
