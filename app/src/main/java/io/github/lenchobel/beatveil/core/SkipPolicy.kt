package io.github.lenchobel.beatveil.core

/** Pure rules for when optional Spotify skipping is allowed and what Home shows. */
object SkipPolicy {
    /** Setup requirements that do not depend on the transient listener connection. */
    fun requirementsMet(
        listenerAccess: Boolean,
        permissionError: Boolean,
        batteryExempt: Boolean,
        notificationsGranted: Boolean,
    ): Boolean = listenerAccess && !permissionError && batteryExempt && notificationsGranted

    /** Full setup check used before enabling skip or showing it as ready. */
    fun setupComplete(
        listenerAccess: Boolean,
        listenerConnected: Boolean,
        permissionError: Boolean,
        batteryExempt: Boolean,
        notificationsGranted: Boolean,
    ): Boolean = listenerConnected &&
        requirementsMet(listenerAccess, permissionError, batteryExempt, notificationsGranted)

    /** Home header tag: MUTE ON stays for muting, SKIP READY only after skip is on and setup is done. */
    fun homeTag(
        masterEnabled: Boolean,
        setupMode: Boolean,
        skipEnabled: Boolean,
        skipReady: Boolean,
    ): String = when {
        !masterEnabled -> "PAUSED"
        setupMode -> "SETUP"
        skipEnabled && skipReady -> "SKIP READY"
        else -> "MUTE ON"
    }
}
