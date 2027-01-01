# BeatVeil has no serialization libraries and no network code,
# so the default optimize rules are enough for core code.
# Services and the activity are kept automatically because they are declared in the manifest.

# Optional BeatVeil v2 Shizuku reflection & IPC provider keep rules
-keep class rikka.shizuku.Shizuku {
    private static ** newProcess(java.lang.String[], java.lang.String[], java.lang.String);
}
-keep class rikka.shizuku.ShizukuRemoteProcess { *; }
-keep class rikka.shizuku.ShizukuProvider { *; }

# Entry point executed as the Shizuku shell user via app_process from BeatVeil's APK.
-keep class io.github.lenchobel.beatveil.shell.** { *; }
