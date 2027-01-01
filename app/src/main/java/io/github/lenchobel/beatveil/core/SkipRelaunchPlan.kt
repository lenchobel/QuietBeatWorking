package io.github.lenchobel.beatveil.core

/**
 * Plans the hidden background launch used by the Shizuku Skip Mode backup.
 *
 * Spotify's launcher activity is singleTask, which Android excludes from launch-behind.
 * These exported, standard-launch activities start the same app process and media session
 * without creating a foreground task or stealing focus from the app the user is using.
 */
object SkipRelaunchPlan {
    const val HELPER_CLASS = "io.github.lenchobel.beatveil.shell.BackgroundLaunch"

    val SPOTIFY_BACKGROUND_ACTIVITIES = listOf(
        "androidx.compose.ui.tooling.PreviewActivity",
        "com.spotify.share.resultactivity.api.ShareResultActivity",
        "com.spotify.appauthorization.sso.externalproxyauth.AuthorizationCommandProxyActivity",
    )

    /**
     * Components to try with the launch-behind helper, in order.
     *
     * For Spotify only the verified safe components are used. Its singleTask launcher is skipped
     * because launching it with launch-behind would still bring Spotify to the foreground.
     * Other packages try their resolved launcher component; unsupported launch modes fail safely
     * and fall back to the legacy foreground relaunch.
     */
    fun helperTargets(pkg: String, launcherClass: String?): List<String> {
        val classes = if (pkg == SkipAdClassifier.SPOTIFY_PACKAGE) {
            SPOTIFY_BACKGROUND_ACTIVITIES
        } else {
            listOfNotNull(launcherClass?.takeIf { it.isNotBlank() })
        }
        return classes.map { "$pkg/$it" }.distinct()
    }

    fun helperCommand(apkPath: String, target: String): Array<String> {
        val command = "CLASSPATH=${shellQuote(apkPath)} exec app_process /system/bin $HELPER_CLASS ${shellQuote(target)}"
        return arrayOf("/system/bin/sh", "-c", command)
    }

    fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"
}
