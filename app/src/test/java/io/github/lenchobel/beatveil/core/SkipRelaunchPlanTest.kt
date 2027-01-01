package io.github.lenchobel.beatveil.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SkipRelaunchPlanTest {
    @Test
    fun spotifyTargetsUseVerifiedBackgroundActivitiesAndSkipSingleTaskLauncher() {
        val targets = SkipRelaunchPlan.helperTargets(
            SkipAdClassifier.SPOTIFY_PACKAGE,
            "com.spotify.music.SpotifyMainActivity",
        )

        assertEquals(
            SkipRelaunchPlan.SPOTIFY_BACKGROUND_ACTIVITIES.map { "${SkipAdClassifier.SPOTIFY_PACKAGE}/$it" },
            targets,
        )
        assertTrue(targets.first().endsWith("/androidx.compose.ui.tooling.PreviewActivity"))
        assertFalse(targets.any { it.endsWith("SpotifyMainActivity") })
    }

    @Test
    fun genericPackageUsesResolvedLauncherComponentOnly() {
        val targets = SkipRelaunchPlan.helperTargets("com.example.player", "com.example.player.MainActivity")

        assertEquals(listOf("com.example.player/com.example.player.MainActivity"), targets)
    }

    @Test
    fun genericPackageWithoutLauncherHasNoBackgroundTarget() {
        assertEquals(emptyList<String>(), SkipRelaunchPlan.helperTargets("com.example.player", null))
        assertEquals(emptyList<String>(), SkipRelaunchPlan.helperTargets("com.example.player", "   "))
    }

    @Test
    fun helperCommandRunsFromBeatVeilApkWithQuotedArguments() {
        val apk = "/data/app/~~abc==/io.github.lenchobel.beatveil-xyz==/base.apk"
        val target = "com.spotify.music/androidx.compose.ui.tooling.PreviewActivity"

        val command = SkipRelaunchPlan.helperCommand(apk, target)

        assertEquals(3, command.size)
        assertEquals("/system/bin/sh", command[0])
        assertEquals("-c", command[1])
        assertEquals(
            "CLASSPATH='$apk' exec app_process /system/bin ${SkipRelaunchPlan.HELPER_CLASS} '$target'",
            command[2],
        )
    }

    @Test
    fun shellQuoteEscapesSingleQuotes() {
        assertEquals("'a'\\''b'", SkipRelaunchPlan.shellQuote("a'b"))
        assertArrayEquals(
            arrayOf("/system/bin/sh", "-c", "CLASSPATH='x' exec app_process /system/bin ${SkipRelaunchPlan.HELPER_CLASS} 'y'"),
            SkipRelaunchPlan.helperCommand("x", "y"),
        )
    }
}
