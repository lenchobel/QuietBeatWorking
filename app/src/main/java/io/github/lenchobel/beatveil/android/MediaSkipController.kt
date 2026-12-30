package io.github.lenchobel.beatveil.android

import io.github.lenchobel.beatveil.core.SkipController

/**
 * Privileged-free [SkipController]: uses the media session that the notification access already
 * lets BeatVeil read, and asks the player to move past the ad. No Shizuku, no Developer options.
 */
class MediaSkipController(
    private val available: () -> Boolean,
    private val skip: (String) -> Boolean,
) : SkipController {
    override fun isAvailable(): Boolean = available()

    override fun hasPermission(): Boolean = available()

    override fun forceStopAndResume(pkg: String): Result<Unit> =
        if (skip(pkg)) {
            Result.success(Unit)
        } else {
            Result.failure(IllegalStateException("The player ignored Skip (no next or seek control during the ad)"))
        }
}
