package io.github.lenchobel.beatveil.core

/** Android's standard "this media item is an advertisement" metadata key. */
const val AD_FLAG_KEY = "android.media.metadata.ADVERTISEMENT"

enum class Verdict { AD, NOT_AD, UNSURE }

/** How much we trust the detection rules of a profile. */
enum class ProfileTier { CORE, EXPERIMENTAL, CUSTOM, LAB }

/** What one media app is telling Android about what it is playing right now. */
data class Snapshot(
    val packageName: String,
    val mediaId: String? = null,
    val title: String? = null,
    val artist: String? = null,
    /** null when the app does not set the standard ad flag at all. */
    val adFlag: Long? = null,
    /** Playing, buffering or connecting. */
    val active: Boolean = false,
    /** The session says playback happens on another device (casting). */
    val remote: Boolean = false,
    /** null when unknown. */
    val canSkipNext: Boolean? = null,
    /** Loading, buffering or skipping: the player is between two things and audio may start any moment. */
    val transitioning: Boolean = false,
    /** Playback position when it was last reported, and the clock reading (elapsed ms) of that report. */
    val positionMs: Long? = null,
    val positionUpdatedAtMs: Long? = null,
    val durationMs: Long? = null,
    val speed: Float = 1f,
    val album: String? = null,
)

/** The rules for spotting ads in one app. */
data class AppProfile(
    val packageName: String,
    val label: String,
    val tier: ProfileTier,
    val enabledByDefault: Boolean = false,
    val useAdFlag: Boolean = true,
    val idPrefixes: List<String> = emptyList(),
    val titleKeywords: List<String> = emptyList(),
    /** If not empty, a title match only counts when the artist also matches (or is blank). */
    val artistKeywords: List<String> = emptyList(),
    val note: String = "",
)
