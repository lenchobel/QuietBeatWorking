package io.github.lenchobel.beatveil.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SkipModeTest {
    private class FakeClock(var timeMs: Long = 10_000L) : Clock {
        override fun now(): Long = timeMs
    }

    private class FakeSkipController(
        var available: Boolean = true,
        var permitted: Boolean = true,
        var result: Result<Unit> = Result.success(Unit),
    ) : SkipController {
        val calls = mutableListOf<String>()
        override fun isAvailable(): Boolean = available
        override fun hasPermission(): Boolean = permitted
        override fun forceStopAndResume(pkg: String): Result<Unit> {
            calls += pkg
            return result
        }
    }

    private class RecordingListener : SkipListener {
        val states = mutableListOf<SkipState>()
        val skips = mutableListOf<Pair<String, Long>>()
        val fallbacks = mutableListOf<Pair<String, String>>()

        override fun onStateChanged(state: SkipState) {
            states += state
        }

        override fun onSkipSucceeded(pkg: String, secondsSaved: Long) {
            skips += pkg to secondsSaved
        }

        override fun onFallbackToMute(pkg: String, reason: String) {
            fallbacks += pkg to reason
        }
    }

    private val spotify = DefaultProfiles.spotify

    @Test
    fun classifier_reusesAdDetectorRules() {
        val flagged = Snapshot(SkipAdClassifier.SPOTIFY_PACKAGE, adFlag = 1L, active = true)
        val byId = Snapshot(SkipAdClassifier.SPOTIFY_PACKAGE, mediaId = "spotify:ad:abc", active = true)
        val byTitle = Snapshot(SkipAdClassifier.SPOTIFY_PACKAGE, title = "Advertisement", artist = "Spotify", active = true)
        val lookalike = Snapshot(SkipAdClassifier.SPOTIFY_PACKAGE, mediaId = "spotify:track:123", title = "Advertisement", artist = "Band", active = true)
        val empty = Snapshot(SkipAdClassifier.SPOTIFY_PACKAGE, active = true)

        assertEquals(Verdict.AD, SkipAdClassifier.classify(flagged, spotify).verdict)
        assertEquals(Verdict.AD, SkipAdClassifier.classify(byId, spotify).verdict)
        assertEquals(Verdict.AD, SkipAdClassifier.classify(byTitle, spotify).verdict)
        assertEquals(Verdict.NOT_AD, SkipAdClassifier.classify(lookalike, spotify).verdict)
        assertEquals(Verdict.UNSURE, SkipAdClassifier.classify(empty, spotify).verdict)
    }

    @Test
    fun classifier_eligibilityAndDurationEstimate() {
        val ad = AdDetector.Result(Verdict.AD, "ad flag is 1")
        assertTrue(SkipAdClassifier.isSkipEligible(SkipAdClassifier.SPOTIFY_PACKAGE, ad, active = true, remote = false, remoteGuard = true))
        assertFalse(SkipAdClassifier.isSkipEligible("com.example.other", ad, active = true, remote = false, remoteGuard = true))
        assertFalse(SkipAdClassifier.isSkipEligible(SkipAdClassifier.SPOTIFY_PACKAGE, ad, active = false, remote = false, remoteGuard = true))
        assertFalse(SkipAdClassifier.isSkipEligible(SkipAdClassifier.SPOTIFY_PACKAGE, ad, active = true, remote = true, remoteGuard = true))
        assertTrue(SkipAdClassifier.isSkipEligible(SkipAdClassifier.SPOTIFY_PACKAGE, ad, active = true, remote = true, remoteGuard = false))

        assertEquals(30L, SkipAdClassifier.estimateSecondsSaved(null))
        assertEquals(30L, SkipAdClassifier.estimateSecondsSaved(0L))
        assertEquals(5L, SkipAdClassifier.estimateSecondsSaved(1_500L))
        assertEquals(45L, SkipAdClassifier.estimateSecondsSaved(45_000L))
        assertEquals(180L, SkipAdClassifier.estimateSecondsSaved(300_000L))
    }

    @Test
    fun happyPath_transitionsIdleAdDetectedSkippingIdle() {
        val clock = FakeClock(5_000L)
        val controller = FakeSkipController()
        val listener = RecordingListener()
        val coordinator = SkipCoordinator(controller, clock, listener, cooldownMs = 10_000L)

        val handled = coordinator.onSignal(
            pkg = SkipAdClassifier.SPOTIFY_PACKAGE,
            result = AdDetector.Result(Verdict.AD, "ad flag is 1"),
            active = true,
            remote = false,
            remoteGuard = true,
            skipModeEnabled = true,
            durationMs = 25_000L,
        )

        assertTrue(handled)
        assertEquals(listOf(SkipAdClassifier.SPOTIFY_PACKAGE), controller.calls)
        assertEquals(SkipState.Idle, coordinator.state)
        assertEquals(listOf(SkipAdClassifier.SPOTIFY_PACKAGE to 25L), listener.skips)
        assertTrue(listener.fallbacks.isEmpty())
        assertTrue(listener.states[0] is SkipState.AdDetected)
        assertTrue(listener.states[1] is SkipState.Skipping)
        assertEquals(SkipState.Idle, listener.states[2])
    }

    @Test
    fun fallsBackToMute_whenShizukuUnavailable() {
        val listener = RecordingListener()
        val coordinator = SkipCoordinator(FakeSkipController(available = false), FakeClock(), listener)

        val handled = coordinator.onSignal(
            pkg = SkipAdClassifier.SPOTIFY_PACKAGE,
            result = AdDetector.Result(Verdict.AD, "ad flag is 1"),
            active = true,
            remote = false,
            remoteGuard = true,
            skipModeEnabled = true,
        )

        assertFalse(handled)
        assertTrue(coordinator.state is SkipState.FallbackToMute)
        assertEquals(1, listener.fallbacks.size)
        assertTrue(listener.skips.isEmpty())
    }

    @Test
    fun fallsBackToMute_whenPermissionMissing() {
        val controller = FakeSkipController(available = true, permitted = false)
        val listener = RecordingListener()
        val coordinator = SkipCoordinator(controller, FakeClock(), listener)

        val handled = coordinator.onSignal(
            pkg = SkipAdClassifier.SPOTIFY_PACKAGE,
            result = AdDetector.Result(Verdict.AD, "ad id"),
            active = true,
            remote = false,
            remoteGuard = true,
            skipModeEnabled = true,
        )

        assertFalse(handled)
        assertTrue(controller.calls.isEmpty())
        assertTrue(coordinator.state is SkipState.FallbackToMute)
        assertEquals(1, listener.fallbacks.size)
    }

    @Test
    fun fallsBackToMute_whenForceStopFails() {
        val controller = FakeSkipController(result = Result.failure(IllegalStateException("boom")))
        val listener = RecordingListener()
        val coordinator = SkipCoordinator(controller, FakeClock(), listener)

        val handled = coordinator.onSignal(
            pkg = SkipAdClassifier.SPOTIFY_PACKAGE,
            result = AdDetector.Result(Verdict.AD, "ad id"),
            active = true,
            remote = false,
            remoteGuard = true,
            skipModeEnabled = true,
        )

        assertFalse(handled)
        assertTrue(coordinator.state is SkipState.FallbackToMute)
        assertEquals("boom", listener.fallbacks.single().second)
    }

    @Test
    fun cooldown_preventsRapidLoopAndFallsBack() {
        val clock = FakeClock(10_000L)
        val controller = FakeSkipController()
        val listener = RecordingListener()
        val coordinator = SkipCoordinator(controller, clock, listener, cooldownMs = 15_000L)
        val ad = AdDetector.Result(Verdict.AD, "ad flag is 1")

        assertTrue(coordinator.onSignal(SkipAdClassifier.SPOTIFY_PACKAGE, ad, true, false, true, true))
        clock.timeMs += 5_000L
        assertFalse(coordinator.onSignal(SkipAdClassifier.SPOTIFY_PACKAGE, ad, true, false, true, true))
        assertEquals(1, controller.calls.size)
        assertEquals(1, listener.fallbacks.size)

        clock.timeMs += 15_000L
        assertTrue(coordinator.onSignal(SkipAdClassifier.SPOTIFY_PACKAGE, ad, true, false, true, true))
        assertEquals(2, controller.calls.size)
    }

    @Test
    fun windowCap_fallsBackAfterMaxSkipsInWindow() {
        val clock = FakeClock(10_000L)
        val controller = FakeSkipController()
        val listener = RecordingListener()
        val coordinator = SkipCoordinator(
            controller = controller,
            clock = clock,
            listener = listener,
            cooldownMs = 10_000L,
            maxSkipsPerWindow = 2,
            windowMs = 90_000L,
        )
        val ad = AdDetector.Result(Verdict.AD, "ad flag is 1")

        assertTrue(coordinator.onSignal(SkipAdClassifier.SPOTIFY_PACKAGE, ad, true, false, true, true))
        clock.timeMs += 20_000L
        assertTrue(coordinator.onSignal(SkipAdClassifier.SPOTIFY_PACKAGE, ad, true, false, true, true))
        clock.timeMs += 20_000L
        // 3rd skip inside 90s window must fall back to Mute instead of looping force-stop.
        assertFalse(coordinator.onSignal(SkipAdClassifier.SPOTIFY_PACKAGE, ad, true, false, true, true))
        assertEquals(2, controller.calls.size)
        assertTrue(coordinator.state is SkipState.FallbackToMute)
        assertEquals(1, listener.fallbacks.size)
        assertTrue(listener.fallbacks.single().second.contains("Skip limit reached"))

        // After the first skip ages out of the 90s window, skipping resumes.
        clock.timeMs += 55_000L
        assertTrue(coordinator.onSignal(SkipAdClassifier.SPOTIFY_PACKAGE, ad, true, false, true, true))
        assertEquals(3, controller.calls.size)
    }

    @Test
    fun respectsDisabledAndRemoteGuardAndBinderDeath() {
        val controller = FakeSkipController()
        val listener = RecordingListener()
        val coordinator = SkipCoordinator(controller, FakeClock(), listener)
        val ad = AdDetector.Result(Verdict.AD, "ad flag is 1")

        // Skip Mode off -> returns false, no calls, stays Idle
        assertFalse(coordinator.onSignal(SkipAdClassifier.SPOTIFY_PACKAGE, ad, true, false, true, skipModeEnabled = false))
        assertTrue(controller.calls.isEmpty())
        assertEquals(SkipState.Idle, coordinator.state)

        // Casting with guard -> returns false, no calls
        assertFalse(coordinator.onSignal(SkipAdClassifier.SPOTIFY_PACKAGE, ad, true, remote = true, remoteGuard = true, skipModeEnabled = true))
        assertTrue(controller.calls.isEmpty())

        // Binder death during active package -> FallbackToMute
        coordinator.onBinderLost(SkipAdClassifier.SPOTIFY_PACKAGE)
        assertTrue(coordinator.state is SkipState.FallbackToMute)
        assertEquals(1, listener.fallbacks.size)

        coordinator.onAdEnded()
        assertEquals(SkipState.Idle, coordinator.state)
    }

    @Test
    fun tiered_usesQuickSkipWithoutShizuku() {
        val quick = FakeSkipController()
        val shizuku = FakeSkipController(available = false, permitted = false)
        val tiered = TieredSkipController(first = quick, backup = shizuku)

        assertTrue(tiered.isAvailable())
        assertTrue(tiered.hasPermission())
        assertTrue(tiered.forceStopAndResume(SkipAdClassifier.SPOTIFY_PACKAGE).isSuccess)
        assertEquals(listOf(SkipAdClassifier.SPOTIFY_PACKAGE), quick.calls)
        assertTrue(shizuku.calls.isEmpty())
    }

    @Test
    fun tiered_usesShizukuWhenQuickSkipIsIgnored() {
        val quick = FakeSkipController(result = Result.failure(IllegalStateException("player ignored skip")))
        val shizuku = FakeSkipController()
        val tiered = TieredSkipController(first = quick, backup = shizuku)

        assertTrue(tiered.forceStopAndResume(SkipAdClassifier.SPOTIFY_PACKAGE).isSuccess)
        assertEquals(1, quick.calls.size)
        assertEquals(listOf(SkipAdClassifier.SPOTIFY_PACKAGE), shizuku.calls)
    }

    @Test
    fun coordinator_keepsSkippingWhenShizukuStops() {
        val quick = FakeSkipController()
        val shizuku = FakeSkipController(available = false, permitted = false)
        val listener = RecordingListener()
        val coordinator = SkipCoordinator(TieredSkipController(quick, shizuku), FakeClock(), listener)

        // Shizuku binder dies: the quick skip path is still usable, so the next ad is still skipped.
        coordinator.onBinderLost()
        val handled = coordinator.onSignal(
            pkg = SkipAdClassifier.SPOTIFY_PACKAGE,
            result = AdDetector.Result(Verdict.AD, "ad flag is 1"),
            active = true,
            remote = false,
            remoteGuard = true,
            skipModeEnabled = true,
        )

        assertTrue(handled)
        assertEquals(1, listener.skips.size)
        assertTrue(listener.fallbacks.isEmpty())
    }

    @Test
    fun coordinator_fallsBackToMuteOnlyWhenBothSkipWaysFail() {
        val quick = FakeSkipController(result = Result.failure(IllegalStateException("player ignored skip")))
        val shizuku = FakeSkipController(available = false, permitted = false)
        val listener = RecordingListener()
        val coordinator = SkipCoordinator(TieredSkipController(quick, shizuku), FakeClock(), listener)

        val handled = coordinator.onSignal(
            pkg = SkipAdClassifier.SPOTIFY_PACKAGE,
            result = AdDetector.Result(Verdict.AD, "ad flag is 1"),
            active = true,
            remote = false,
            remoteGuard = true,
            skipModeEnabled = true,
        )

        assertFalse(handled)
        assertTrue(coordinator.state is SkipState.FallbackToMute)
        assertEquals("player ignored skip", listener.fallbacks.single().second)
    }

    @Test
    fun skipStats_updatesCorrectlyWithoutDuplicatingAdsMuted() {
        val s0 = SkipStats()
        val s1 = s0.withSkip(30L).withSkip(15L).withFallbackMute()
        assertEquals(2, s1.adsSkipped)
        assertEquals(45L, s1.secondsSaved)
        assertEquals(1, s1.fallbackMutes)
        assertEquals(6, s1.totalHandled(adsMuted = 4))
    }
}
