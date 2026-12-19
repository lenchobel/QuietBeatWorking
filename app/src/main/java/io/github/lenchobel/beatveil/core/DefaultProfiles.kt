package io.github.lenchobel.beatveil.core

/**
 * Built-in app profiles.
 *
 * HONEST STATUS: nothing here has been confirmed against a real device by the author.
 * - Spotify's rules come from what other open-source ad muters report (see docs/DETECTION_NOTES.md).
 * - Every other app only uses Android's standard ad flag. If an app never sets it, nothing is muted.
 */
object DefaultProfiles {
    val spotify = AppProfile(
        packageName = "com.spotify.music",
        label = "Spotify",
        tier = ProfileTier.CORE,
        enabledByDefault = true,
        idPrefixes = listOf("spotify:ad:"),
        titleKeywords = listOf("Advertisement"),
        artistKeywords = listOf("Spotify"),
        note = "Looks for the ad flag, ad IDs and 'Advertisement' titles.",
    )

    private fun experimental(pkg: String, label: String) = AppProfile(
        packageName = pkg,
        label = label,
        tier = ProfileTier.EXPERIMENTAL,
        note = "Looks for Android's standard ad flag only. Unconfirmed for this app.",
    )

    val spotifyLite = AppProfile(
        packageName = "com.spotify.lite",
        label = "Spotify Lite",
        tier = ProfileTier.EXPERIMENTAL,
        idPrefixes = listOf("spotify:ad:"),
        titleKeywords = listOf("Advertisement"),
        artistKeywords = listOf("Spotify"),
        note = "Same rules as Spotify. Unconfirmed for the Lite app.",
    )

    val all: List<AppProfile> = listOf(
        spotify,
        spotifyLite,
        experimental("com.pandora.android", "Pandora"),
        experimental("com.soundcloud.android", "SoundCloud"),
        experimental("deezer.android.app", "Deezer"),
        experimental("com.google.android.apps.youtube.music", "YouTube Music"),
        experimental("com.amazon.mp3", "Amazon Music"),
        experimental("tunein.player", "TuneIn Radio"),
        experimental("com.clearchannel.iheartradio.controller", "iHeart"),
        experimental("com.jio.media.jiobeats", "JioSaavn"),
    )

    /** BeatVeil's own Test Lab pretends to be an app, so you can test without waiting for real ads. */
    fun lab(ownPackage: String) = AppProfile(
        packageName = ownPackage,
        label = "Test Lab",
        tier = ProfileTier.LAB,
        idPrefixes = listOf("lab:ad:"),
        titleKeywords = listOf("Advertisement"),
        artistKeywords = listOf("Test Lab Ads"),
        note = "Rules for the built-in fake player.",
    )
}
