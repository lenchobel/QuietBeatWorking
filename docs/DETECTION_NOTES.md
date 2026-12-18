# Detection notes

What QuietBeat relies on, and how sure we are.

## Confirmed in Android's documentation
- An app enabled as a notification listener can read other apps' media sessions (`MediaSessionManager.getActiveSessions`).
- Android defines a standard metadata key for "this item is an advertisement": `android.media.metadata.ADVERTISEMENT`.
- `AudioManager.adjustStreamVolume` with `ADJUST_MUTE` / `ADJUST_UNMUTE` is the supported way to mute a stream. `setStreamMute` is deprecated.

## Reported by other open-source ad muters, NOT confirmed by the author of QuietBeat
Hush, Hushify and SpotiFade report that Spotify's session marks an ad in one or more of these ways:
1. The `ADVERTISEMENT` flag is set to 1.
2. The media ID starts with `spotify:ad:`.
3. The title is "Advertisement" (the first ad of a break may read like "Advertisement • 1 of 3"), usually with the artist "Spotify".

Spotify does not document any of this. It can change without notice.

## Not used, and why
- Spotify Web API: free apps are limited to a handful of users.
- Spotify's own "device broadcast" intents: off by default, and the documented fields contain no ad flag.
- Reading notification text: breaks whenever an app changes its notification layout.
- Accessibility service, screen reading, audio capture: far more access than needed.

## Unknowns to test on your phone
- Does the flag or ID show up in Lab > Log during a real Spotify Free ad?
- Does the ad's playback state report `PLAYING`, and is `skip next` missing during ads? (The log prints both.)
- How long, if at all, does the first part of an ad leak before the mute?
- Does Spotify report local playback as casting on your phone? (`remote=true` in the log.) If it does, turn off "Don't mute while casting".
- Do podcast ads carry any signal?

## Adding another app
1. Lab tab > turn on **Learn mode**, play something with ads in that app.
2. Copy the log. Compare an ad block with a song block.
3. In Apps > Add an app, enter the package name and whatever differs (an ad title, or an ID prefix).
4. Test with a real ad, then add a unit test in `AdDetectorTest` using the real values.

## What the first real test showed (author's phone, Dec 2026)
- Ads were muted, but a split second of ad sound got out before the mute.
- Spotify's session reports `state=NONE` and `state=CONNECTING` with **no metadata at all** at the start of playback, so the verdict is UNSURE for a moment. That gap is where a leak can happen.
- Spotify's metadata also carries extras such as `com.spotify.music.extra.CONTEXT_TITLE` and `CONTEXT_URI` (playlist name and link). The log now hides these for songs.

## Why a leak happens, and what zero-leak does about it
Android tells us an item is an ad only after the player has moved to it, and the audio can start in the same instant. A mute also takes a few milliseconds to reach the speaker. So reacting after the fact can never be perfectly silent. Zero-leak mode acts before: it holds the volume down in the last moments of a song (using the song's duration and position), and while the player is loading or skipping, then releases once the next item is confirmed to be music.

Unconfirmed on a real phone:
- Does Spotify's session include `METADATA_KEY_DURATION`? If not, the pre-end hold does nothing and only the loading-state hold works. The log line starts with `duration=...` when it is present.
- Does Spotify's session go through BUFFERING, CONNECTING or SKIPPING between a song and an ad? The log prints every state it sees.
- Does the session queue show an upcoming ad? The log prints the first queue items; an ad queued ahead of time would allow a perfect fix.
