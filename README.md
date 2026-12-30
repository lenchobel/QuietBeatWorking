# BeatVeil

Mutes music-app ads on Android and brings your sound back when the music returns.
Spotify first, other apps as opt-in extras. No account, no internet permission, no microphone.

## Status

| Part | Status |
|---|---|
| Ad rules, mute logic and zero-leak holds (`core/`) | Compiled; **74 JVM unit tests pass** (`gradlew testDebugUnitTest`). |
| Android layer and Compose UI | Compiled and **tested on a real Samsung SM-M236L (Android 14)**. |
| Release build | `gradlew assembleRelease` succeeds (`minSdk 29`, `compileSdk`/`targetSdk 36`). |
| Lab smoke tests | Verified on device: setup, notification access, fake ad detection (flag, ID, title), lookalike song not muted, pause/restore, cast guard on/off, 5-second mute self-test, and Zero-leak hold/restore. |
| Spotify's real ad signals | Rules come from public reverse-engineering notes (see `docs/DETECTION_NOTES.md`). A real Spotify Free ad was not re-checked for the 1.0.5 build. Use Lab > Log to confirm on your phone. |

## Build and run

Requires JDK 17 or 21 (tested on JDK 21; JDK 25 is not supported by Kotlin 2.1.0) and Android SDK 36.

- Unit tests: `./gradlew testDebugUnitTest` (Windows: `gradlew.bat testDebugUnitTest`).
- Release APK: `./gradlew assembleRelease` (Windows: `gradlew.bat assembleRelease`).
- Install the APK: `adb install -r app/build/outputs/apk/release/app-release.apk`.
- The release build is signed only when the ignored `keystore.properties` file exists; otherwise it is unsigned. F-Droid builds from source and signs with its own key.

## First run on a real phone

1. Install, open BeatVeil, and follow the Setup checklist (notification access, notifications, and battery use). The in-app **Guide** (on Home and in Settings) explains every feature and common fixes.
2. **Unlock the Lab first:** Settings > About BeatVeil > tap the version line 5 times. Then **Lab > Mute for 5 seconds.** Your music volume should go silent and come back. This proves muting works on your phone.
3. **Lab tab > turn on the test tone, then press "Ad: flag set".** The tone should go quiet, then return after "Play a song". This proves the listener, detector and engine work end to end.
3b. **Gap test:** with the tone on and Silence between songs on, press **Song, then an ad**. The tone should go quiet just before the song ends and stay silent through the ad. Turn Silence between songs off and repeat: you should hear a short burst of tone at the start of the ad. That burst is the leak.
4. Play Spotify Free until an ad plays. Open **Lab > Log > Copy**. Compare the ad block with a song block. If Spotify marks ads differently from `DefaultProfiles.spotify`, change the rules there (or add a rule in the Apps tab) and run the unit tests.
5. Run `docs/TEST_PLAN.md`.

## What's inside

- **Silence between songs** (called zero-leak mode in the code, on by default). Android only says "this is an ad" after the player has switched to it, so a split second of ad can slip out. It goes quiet a moment *before* each song ends and while the player loads the next item, then lets go the instant the next item turns out to be music. It costs a blink of silence at song changes. Settings has a "how early" slider. Verified with the Lab demo on a real phone; real Spotify sessions still need checking with Lab > Log. See `docs/DETECTION_NOTES.md`.
- **Home**: a two-ink print of a speaker. Music makes the sound bars dance and the ink turns hot. When an ad is muted the page turns cobalt, the bars lie flat, the discs shrink to a single red dot and rings of sound drift inward. The Guide link sits in the header.
- **Guide**: one overlay with eight short topics: First setup, Everyday use, Mute and skip, Skip ads with Shizuku, Choose your apps, Settings explained, Fix a problem, and Privacy and limits. Opened from Home, Settings, Setup, and the warning cards.
- **Apps**: per-app switches. Spotify is on. Nine more apps are off and marked TEST. Add your own app with an optional ad text or ad code. Other music apps seen on the phone are listed so you can add one in a tap.
- **Settings**: master switch, Silence between songs and how early, wait-before-return, music fade-in, cast guard, stop-muting limit, setup/battery/guide links, short privacy note, About.
- **About**: credits Lencho as developer, with a pile of silly lines. Tap the version line five times to unlock the developer Lab.
- **Lab (developer only, hidden by default)**: a fake music player (song, flagged ad, ID-only ad, title-only ad, ad while casting, a song named "Advertisement", and a **Song, then an ad** demo for the zero-leak test), a quiet test tone, a 5-second self-test, Learn mode, and the 200-entry log. The log hides song names, playlist names and links unless you switch them on. Ads are always shown in full.
- **Quick Settings tile** to pause and resume.
- **Safety**: restores after a timeout, when the app or listener disappears, and after a crash or reboot. A hold between songs gives up after 5 seconds. Never fights your own volume changes. Never mutes a phone that is already silent. Doesn't mute while casting.

## Design

Cream paper, ink, vermilion, cobalt and mustard. No gradients, no neon. Fonts: Young Serif (headlines and numbers), Atkinson Hyperlegible (text) and DM Mono (small labels and the log), all under the SIL Open Font License. Buttons are "stickers" with a thick outline and a hard shadow that they press into. Spacing is a 4dp grid with 24dp margins. The whole palette and type scale live in `ui/theme/Theme.kt`.

## Map

```
app/src/main/java/io/github/lenchobel/beatveil/
  core/      pure Kotlin, unit tested: AdDetector, MuteEngine, profiles, log, Observable
  android/   SessionWatcherService, AndroidVolumeController, stores, LabPlayer, tile, permissions
  ui/        Compose: theme + fonts, button kit, Orb, Home, Apps, Lab, Settings, Setup, Guide, About
app/src/test/   AdDetectorTest, MuteEngineTest, HoldPolicyTest, SkipModeTest, SkipPolicyTest (JUnit 4)
tools/jvm-check/run-core-tests.sh   run the core tests without Android Studio (needs kotlinc + java)
docs/       DETECTION_NOTES, PRIVACY, TEST_PLAN
```

## Known limits

- Ads that are baked into the audio (most podcast ads) have no signal to detect.
- Muting is on the whole music stream, so other apps playing media go quiet during an ad too.
- Some phone brands kill background apps. Use the battery step in setup.
- Spotify, or any app, can change how it marks ads at any time. The Lab log is how you find out and fix it.
- The terms of service of music apps may not allow ad-blocking tools. Muting is a gray area. Don't use "Spotify" in your app's name or icon.

## Before you share it

- Sideloaded installs on Android 13+ need the "Allow restricted settings" step (already in setup).
- Google's developer verification for apps outside Play started in some countries in September 2026 and goes global in 2027. Register early.
- Google Play needs a 12-tester, 14-day closed test for new personal accounts and a target of Android 16 (API 36). Details in the build guide.
