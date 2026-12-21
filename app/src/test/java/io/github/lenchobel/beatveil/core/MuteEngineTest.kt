package io.github.lenchobel.beatveil.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeVolume : VolumeController {
    var muted = false
    var index = 10
    val restores = mutableListOf<Pair<Int, Long>>()
    override fun isMuted() = muted
    override fun index() = index
    override fun mute() { muted = true }
    override fun restore(targetIndex: Int, fadeMs: Long) { muted = false; index = targetIndex; restores.add(targetIndex to fadeMs) }
    override fun cancelFade() {}
}

private class FakeScheduler : Scheduler, Clock {
    var time = 0L
    private class Task(val due: Long, val tag: String, val block: () -> Unit)
    private val tasks = mutableListOf<Task>()
    override fun now() = time
    override fun postDelayed(tag: String, delayMs: Long, block: () -> Unit) {
        tasks.removeAll { it.tag == tag }
        tasks.add(Task(time + delayMs, tag, block))
    }
    override fun cancel(tag: String) { tasks.removeAll { it.tag == tag } }
    fun advance(ms: Long) {
        val target = time + ms
        while (true) {
            val next = tasks.filter { it.due <= target }.minByOrNull { it.due } ?: break
            tasks.remove(next)
            time = next.due
            next.block()
        }
        time = target
    }
}

private class FakeMarker : MuteMarker {
    var saved: Int? = null
    override fun save(savedIndex: Int) { saved = savedIndex }
    override fun clear() { saved = null }
    override fun savedIndex() = saved
}

class MuteEngineTest {
    private val volume = FakeVolume()
    private val sched = FakeScheduler()
    private val marker = FakeMarker()
    private val logs = mutableListOf<String>()
    private var finished = mutableListOf<Pair<String, Long>>()
    private var config = EngineConfig(remoteGuard = true, watchdogMs = 180_000L, fadeMs = 700L)

    private val engine = MuteEngine(
        volume, sched, sched, marker, { logs.add(it) },
        object : EngineListener { override fun onAdFinished(pkg: String, silencedMs: Long) { finished.add(pkg to silencedMs) } },
    ) { config }

    private fun ad(pkg: String = "spot", active: Boolean = true, remote: Boolean = false) =
        engine.onSignal(pkg, Verdict.AD, active, remote, 500L)

    private fun song(pkg: String = "spot", active: Boolean = true) =
        engine.onSignal(pkg, Verdict.NOT_AD, active, false, 500L)

    @Test fun adMutesAndSongRestoresAfterTheDelay() {
        ad()
        assertTrue(volume.muted)
        assertEquals(10, marker.saved)
        song()
        sched.advance(400)
        assertTrue("still muted before the delay", volume.muted)
        sched.advance(200)
        assertFalse(volume.muted)
        assertEquals(10, volume.index)
        assertEquals(listOf(10 to 700L), volume.restores)
        assertNull(marker.saved)
        assertEquals(1, finished.size)
    }

    @Test fun aQuickFlickerDoesNotUnmute() {
        ad(); song(); sched.advance(300); ad(); sched.advance(1000)
        assertTrue(volume.muted)
        assertTrue(volume.restores.isEmpty())
    }

    @Test fun userChangingTheVolumeDuringAnAdIsRespected() {
        volume.index = 12
        ad()
        volume.muted = false      // the user pressed a volume button
        volume.index = 5
        ad()                      // more metadata updates during the same ad
        assertFalse("must not re-mute", volume.muted)
        song(); sched.advance(1000)
        assertEquals("their volume stays", 5, volume.index)
        assertTrue(volume.restores.isEmpty())
        assertNull(marker.saved)
    }

    @Test fun safetyTimeoutRestoresAndDoesNotRemuteTheSameAd() {
        ad()
        sched.advance(180_000)
        assertFalse(volume.muted)
        ad()
        assertFalse("same ad must not mute again", volume.muted)
        song(); sched.advance(1000)
        ad()
        assertTrue("a new ad mutes again", volume.muted)
    }

    @Test fun sessionGoneRestoresImmediately() {
        ad()
        engine.onSessionGone("spot")
        assertFalse(volume.muted)
    }

    @Test fun disconnectRestoresImmediately() {
        ad()
        engine.onDisconnected()
        assertFalse(volume.muted)
        assertNull(marker.saved)
    }

    @Test fun castingAdsAreIgnoredWhenTheGuardIsOn() {
        ad(remote = true)
        assertFalse(volume.muted)
    }

    @Test fun castingAdsMuteWhenTheGuardIsOff() {
        config = config.copy(remoteGuard = false)
        ad(remote = true)
        assertTrue(volume.muted)
    }

    @Test fun pausedAdUnmutesAndResumingMutesAgain() {
        ad(); ad(active = false); sched.advance(600)
        assertFalse(volume.muted)
        ad(active = true)
        assertTrue(volume.muted)
    }

    @Test fun anAlreadySilentPhoneIsLeftAlone() {
        volume.muted = true
        ad()
        song(); sched.advance(1000)
        assertTrue("user's own mute stays", volume.muted)
        assertTrue(volume.restores.isEmpty())
    }

    @Test fun volumeAtZeroIsLeftAlone() {
        volume.index = 0
        ad()
        assertFalse(volume.muted)
    }

    @Test fun unsureChangesNothing() {
        ad()
        engine.onSignal("spot", Verdict.UNSURE, true, false, 500L)
        sched.advance(5000)
        assertTrue(volume.muted)
    }

    @Test fun unsureAndStoppedPlayingUnmutes() {
        ad()
        engine.onSignal("spot", Verdict.UNSURE, false, false, 500L)
        sched.advance(1000)
        assertFalse(volume.muted)
    }

    @Test fun twoAppsStayMutedUntilBothAdsEnd() {
        ad("a"); ad("b")
        song("a"); sched.advance(1000)
        assertTrue(volume.muted)
        song("b"); sched.advance(1000)
        assertFalse(volume.muted)
    }

    @Test fun recoversAMuteLeftBehindByACrash() {
        marker.saved = 9
        volume.muted = true
        engine.recoverStale()
        assertFalse(volume.muted)
        assertEquals(9, volume.index)
        assertNull(marker.saved)
    }

    @Test fun recoveryOnlyClearsTheMarkerWhenTheUserAlreadyFixedIt() {
        marker.saved = 9
        volume.muted = false
        engine.recoverStale()
        assertTrue(volume.restores.isEmpty())
        assertNull(marker.saved)
    }

    // ---- Zero-leak holds -------------------------------------------------------------------

    @Test fun aHoldMutesQuicklyAndLetsGoQuickly() {
        song()
        engine.onHold("spot", true)
        assertTrue(volume.muted)
        engine.onHold("spot", false)
        sched.advance(100)
        assertTrue("still held for a moment", volume.muted)
        sched.advance(50)
        assertFalse(volume.muted)
        assertEquals("short fade after a hold", listOf(10 to 150L), volume.restores)
    }

    @Test fun holdsAreInvisibleToStatsAndTheScreen() {
        val seen = mutableListOf<Boolean>()
        val e = MuteEngine(volume, sched, sched, marker, { logs.add(it) },
            object : EngineListener { override fun onMuteChanged(muted: Boolean, pkg: String?) { seen.add(muted) } }) { config }
        e.onSignal("spot", Verdict.NOT_AD, true, false, 500L)
        e.onHold("spot", true)
        e.onHold("spot", false)
        sched.advance(500)
        assertTrue(seen.isEmpty())
        assertTrue(finished.isEmpty())
    }

    @Test fun aHoldThatTurnsOutToBeAnAdBecomesAnAdMute() {
        song()
        engine.onHold("spot", true)
        ad()                       // the metadata now says ad
        engine.onHold("spot", false)
        sched.advance(10_000)      // way past the hold limit
        assertTrue("stays muted for the whole ad", volume.muted)
        song()
        sched.advance(600)
        assertFalse(volume.muted)
        assertEquals(1, finished.size)
    }

    @Test fun aHoldGivesUpWhenNothingHappens() {
        song()
        engine.onHold("spot", true)
        sched.advance(5_000)
        assertFalse(volume.muted)
        engine.onSignal("spot", Verdict.NOT_AD, true, false, 500L)   // more updates, hold still wanted
        assertFalse("does not re-mute the same hold", volume.muted)
        engine.onHold("spot", false)
        engine.onHold("spot", true)
        assertTrue("a fresh hold works again", volume.muted)
    }

    @Test fun holdsAreIgnoredWhileCastingWhenTheGuardIsOn() {
        engine.onSignal("spot", Verdict.NOT_AD, true, true, 500L)
        engine.onHold("spot", true)
        assertFalse(volume.muted)
    }

    @Test fun startupUnsureSignalWhileCastingIgnoresHold() {
        engine.onSignal("spot", Verdict.UNSURE, active = true, remote = true, unmuteDelayMs = 500L)
        engine.onHold("spot", true)
        assertFalse(volume.muted)
    }

    @Test fun aHoldNeverUnmutesAPhoneTheUserSilenced() {
        volume.muted = true
        song()
        engine.onHold("spot", true)
        engine.onHold("spot", false)
        sched.advance(1000)
        assertTrue(volume.muted)
        assertTrue(volume.restores.isEmpty())
    }

    @Test fun anAdEndingWhileTheNextSongLoadsStaysMutedUntilTheHoldEnds() {
        ad()
        engine.onHold("spot", true)   // next item is loading
        song()
        sched.advance(2000)
        assertTrue("held while loading", volume.muted)
        engine.onHold("spot", false)
        sched.advance(600)
        assertFalse(volume.muted)
        assertEquals(1, finished.size)
    }
}
