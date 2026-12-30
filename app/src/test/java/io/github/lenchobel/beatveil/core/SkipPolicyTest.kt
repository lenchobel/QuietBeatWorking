package io.github.lenchobel.beatveil.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SkipPolicyTest {
    @Test
    fun setupCompleteRequiresEveryRequiredStep() {
        assertTrue(SkipPolicy.setupComplete(true, true, false, true, true))
        assertFalse(SkipPolicy.setupComplete(false, true, false, true, true))
        assertFalse(SkipPolicy.setupComplete(true, false, false, true, true))
        assertFalse(SkipPolicy.setupComplete(true, true, true, true, true))
        assertFalse(SkipPolicy.setupComplete(true, true, false, false, true))
        assertFalse(SkipPolicy.setupComplete(true, true, false, true, false))
    }

    @Test
    fun homeTagShowsSkipReadyOnlyWhenEnabledAndSetupComplete() {
        assertEquals("MUTE ON", SkipPolicy.homeTag(true, false, false, true))
        assertEquals("SKIP READY", SkipPolicy.homeTag(true, false, true, true))
        assertEquals("MUTE ON", SkipPolicy.homeTag(true, false, true, false))
        assertEquals("SETUP", SkipPolicy.homeTag(true, true, true, true))
        assertEquals("PAUSED", SkipPolicy.homeTag(false, false, true, true))
    }
}
