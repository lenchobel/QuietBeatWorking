package io.github.lenchobel.beatveil.core

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * IMPORTANT: every sample below is SAMPLE (made up) data. It only proves the rules do what
 * they say. Before trusting the Spotify rules, copy a real ad and a real song from the
 * Lab > Log screen of the app running on a real phone, and add them as extra tests here.
 */
class AdDetectorTest {
    private val spotify = DefaultProfiles.spotify

    private fun snap(
        id: String? = "spotify:track:SAMPLE",
        title: String? = "SAMPLE Song",
        artist: String? = "SAMPLE Band",
        flag: Long? = null,
    ) = Snapshot("com.spotify.music", id, title, artist, flag, active = true)

    private fun verdict(s: Snapshot, p: AppProfile = spotify) = AdDetector.judge(s, p).verdict

    @Test fun flagSetMeansAd() = assertEquals(Verdict.AD, verdict(snap(flag = 1L)))

    @Test fun flagZeroIsNotAnAd() = assertEquals(Verdict.NOT_AD, verdict(snap(flag = 0L)))

    @Test fun adIdPrefixMeansAd() = assertEquals(Verdict.AD, verdict(snap(id = "spotify:ad:SAMPLE123")))

    @Test fun adIdPrefixIgnoresCase() = assertEquals(Verdict.AD, verdict(snap(id = "SPOTIFY:AD:SAMPLE123")))

    @Test fun adTitleFromSpotifyMeansAd() =
        assertEquals(Verdict.AD, verdict(snap(title = "Advertisement", artist = "Spotify")))

    @Test fun adTitleWithCounterMeansAd() =
        assertEquals(Verdict.AD, verdict(snap(title = "Advertisement \u2022 1 of 3", artist = "Spotify")))

    @Test fun adTitleWithBlankArtistMeansAd() =
        assertEquals(Verdict.AD, verdict(snap(title = "Advertisement", artist = null)))

    @Test fun songCalledAdvertisementByAnotherArtistIsNotAnAd() =
        assertEquals(Verdict.NOT_AD, verdict(snap(title = "Advertisement", artist = "SAMPLE Band")))

    @Test fun titleThatOnlyStartsWithTheWordIsNotAnAd() =
        assertEquals(Verdict.NOT_AD, verdict(snap(title = "Advertisements", artist = "Spotify")))

    @Test fun normalSongIsNotAnAd() = assertEquals(Verdict.NOT_AD, verdict(snap()))

    @Test fun nothingKnownYetIsUnsure() =
        assertEquals(Verdict.UNSURE, verdict(snap(id = null, title = null, artist = null, flag = null)))

    @Test fun experimentalProfilesOnlyTrustTheFlag() {
        val pandora = DefaultProfiles.all.first { it.label == "Pandora" }
        assertEquals(Verdict.NOT_AD, verdict(snap(title = "Advertisement", artist = "Spotify"), pandora))
        assertEquals(Verdict.AD, verdict(snap(flag = 1L), pandora))
    }

    @Test fun flagCanBeSwitchedOff() {
        val custom = AppProfile("x.y", "X", ProfileTier.CUSTOM, useAdFlag = false)
        assertEquals(Verdict.NOT_AD, verdict(snap(flag = 1L), custom))
    }

    @Test fun customTitleKeywordWorks() {
        val custom = AppProfile("x.y", "X", ProfileTier.CUSTOM, titleKeywords = listOf("Sponsored break"))
        assertEquals(Verdict.AD, verdict(snap(title = "sponsored  BREAK"), custom))
    }

    @Test fun labProfileMatchesItsOwnAds() {
        val lab = DefaultProfiles.lab("io.github.lenchobel.beatveil")
        assertEquals(Verdict.AD, verdict(snap(id = "lab:ad:1"), lab))
        assertEquals(Verdict.AD, verdict(snap(title = "Advertisement", artist = "Test Lab Ads"), lab))
        assertEquals(Verdict.NOT_AD, verdict(snap(title = "Advertisement", artist = "Real Band"), lab))
    }

    @Test fun brandArtistAdWithoutTrackIdIsDetected() {
        val s = Snapshot(
            packageName = "com.spotify.music",
            mediaId = null,
            title = "Advertisement",
            artist = "Coca-Cola",
            canSkipNext = false,
            active = true,
        )
        assertEquals(Verdict.AD, verdict(s))
    }

    @Test fun artistOrAlbumSayingAdvertisementWithoutTrackIdIsDetected() {
        val s = Snapshot(
            packageName = "com.spotify.music",
            mediaId = null,
            title = "Summer Promo",
            artist = "Advertisement",
            active = true,
        )
        assertEquals(Verdict.AD, verdict(s))
    }

    @Test fun spotifyHouseAdTitleIsDetectedWithoutAffectingRealSongs() {
        assertEquals(Verdict.AD, verdict(snap(id = null, title = "Spotify", artist = "Spotify")))
        assertEquals(Verdict.NOT_AD, verdict(snap(id = "spotify:track:123", title = "Spotify", artist = "Real Band")))
    }
}
