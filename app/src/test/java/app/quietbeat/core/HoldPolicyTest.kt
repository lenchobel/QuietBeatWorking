package app.quietbeat.core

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
}
