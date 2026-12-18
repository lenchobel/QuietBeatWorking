# QuietBeat

Mutes music-app ads on Android and brings your sound back when the music returns.
Spotify first, other apps as opt-in extras. No account, no internet permission, no microphone.

## Honest status (read this first)

| Part | Status |
|---|---|
| Ad rules, mute logic and zero-leak holds (`core/`) | Compiled and **50 unit tests pass** (run here on a JVM). |
| Android layer (`android/`: listener service, volume control, settings, Lab player, tile) | **Compiled** against the Android SDK 34 stubs. Never run on a device. |
| Screens (`ui/`) | **Not compiled here** (no Compose libraries were available). Checked for syntax errors only. If you open a build that compiles, thank the first version for being close. |
| Gradle files, manifest, icons | Written by hand. The manifest and XML are well-formed; the Gradle build has **not** been run. |
| **Spotify's real ad signals** | **Unconfirmed.** The rules come from what other open-source ad muters report. Only your phone can prove them. See `docs/DETECTION_NOTES.md`. |

## Open it

1. Android Studio (latest stable) > Open > this folder. Let Gradle sync.
2. If Studio offers to upgrade the Android Gradle Plugin or Kotlin, accept. The versions here are a safe starting point, not the newest.
3. If sync fails in a way you can't fix quickly: create a new "Empty Activity" (Compose) project named QuietBeat with package `app.quietbeat`, then copy `app/src/main` and `app/src/test` over it and add the dependencies listed in `app/build.gradle.kts`.
4. Compile errors in `ui/` are the most likely first problem. Paste each one to your AI agent together with the file, and ask it to fix only that error.

## First run on a real phone

1. Install, open QuietBeat, follow the 3 setup steps (notification access is the only required one).
2. **Unlock the Lab first:** Settings > About QuietBeat > tap the version line 5 times. Then **Lab > Mute for 5 seconds.** Your music volume should go silent and come back. This proves muting works on your phone.
3. **Lab tab > turn on the test tone, then press "Ad: flag set".** The tone should go quiet, then return after "Play a song". This proves the listener, detector and engine work end to end.
3b. **Zero-leak test:** with the tone on and Zero-leak mode on, press **Song, then an ad**. The tone should go quiet just before the song ends and stay silent through the ad. Turn Zero-leak off and repeat: you should hear a short burst of tone at the start of the ad. That burst is the leak.
4. Play Spotify Free until an ad plays. Open **Lab > Log > Copy**. Compare the ad block with a song block. If Spotify marks ads differently from `DefaultProfiles.spotify`, change the rules there (or add a rule in the Apps tab) and run the unit tests.
5. Run `docs/TEST_PLAN.md`.

## What's inside

- **Zero-leak mode** (on by default). Android only says "this is an ad" after the player has switched to it, so a split second of ad can slip out. Zero-leak goes quiet a moment *before* each song ends and while the player loads the next item, then lets go the instant the next item turns out to be music. It costs a blink of silence at song changes. Settings has a "how early" slider. This is untested on a real phone: see `docs/DETECTION_NOTES.md`.
- **Home**: a two-ink print of a speaker. Music makes the sound bars dance and the ink turns hot. When an ad is muted the page turns cobalt, the bars lie flat, the discs shrink to a single red dot and rings of sound drift inward.
- **Apps**: per-app switches. Spotify is on. Ten more apps are off and marked Experimental. Add your own app with an optional title or ID rule. Music apps heard on the phone are listed so you can add one in a tap.
- **Settings**: master switch, zero-leak and how early, wait-before-restore, gentle fade-back, cast guard, safety timeout, battery help, privacy text, About.
- **About**: credits Lencho as developer, with a pile of silly lines. Tap the version line five times to unlock the developer Lab.
- **Lab (developer only, hidden by default)**: a fake music player (song, flagged ad, ID-only ad, title-only ad, ad while casting, a song named "Advertisement", and a **Song, then an ad** demo for the zero-leak test), a quiet test tone, a 5-second self-test, Learn mode, and the 200-entry log. The log hides song names, playlist names and links unless you switch them on. Ads are always shown in full.
- **Quick Settings tile** to pause and resume.
- **Safety**: restores after a timeout, when the app or listener disappears, and after a crash or reboot. A hold between songs gives up after 5 seconds. Never fights your own volume changes. Never mutes a phone that is already silent. Doesn't mute while casting.

## Design

Cream paper, ink, vermilion, cobalt and mustard. No gradients, no neon. Fonts: Young Serif (headlines and numbers), Atkinson Hyperlegible (text) and DM Mono (small labels and the log), all under the SIL Open Font License. Buttons are "stickers" with a thick outline and a hard shadow that they press into. Spacing is a 4dp grid with 24dp margins. The whole palette and type scale live in `ui/theme/Theme.kt`.

## Map

```
app/src/main/java/app/quietbeat/
  core/      pure Kotlin, unit tested: AdDetector, MuteEngine, profiles, log, Observable
  android/   SessionWatcherService, AndroidVolumeController, stores, LabPlayer, tile, permissions
  ui/        Compose: theme + fonts, button kit, Orb, Home, Apps, Lab, Settings, Setup, About
app/src/test/   AdDetectorTest, MuteEngineTest, HoldPolicyTest (JUnit 4)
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
