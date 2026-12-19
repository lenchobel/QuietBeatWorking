# Test plan

Tick these on a real phone before sharing the app. "Lab" means BeatVeil's developer Lab tab (Settings > About > tap the version line 5 times); the fake player and the test tone let you run most of them without a real ad.

Verified on a Samsung SM-M236L (Android 14) on 2026-12-19: setup, listener connection, 5-second self-test, Lab fake ads (flag, ID, title), lookalike song not muted, pause/restore, cast guard on/off, and Zero-leak on/off timing via media stream volume. Real Spotify Free, screen-off, audio devices, and safety/recovery tests remain unchecked.

## Basics
- [x] Setup: notification access granted, Home shows "Listening".
- [x] Lab > Mute for 5 seconds: silence, then sound returns at the same volume.
- [x] Lab fake ad (flag / ID / title): muted within about a second. Song: sound returns after the wait you set.
- [x] "Song named 'Advertisement'" is NOT muted.
- [x] Pause during a fake ad: sound returns. Play the ad again: muted again.
- [x] "Ad while casting" is NOT muted while the cast guard is on, and IS muted when it is off.

## Zero-leak
- [x] Lab: tone on, Zero-leak on, **Song, then an ad**: the tone goes quiet before the song ends and stays quiet through the ad. No burst of tone at the ad start. (Verified by tracking the media stream volume; tone not enabled.)
- [x] Same with Zero-leak off: you hear a short burst at the start of the ad (this is the leak you are removing). (Verified by tracking when volume drops.)
- [ ] Real Spotify Free: no ad sound at the start of ads. If you still hear some, copy the log and check for `duration=` and the states between a song and an ad.
- [ ] Songs are not noticeably clipped at their start. If they are, shorten "How early" or turn Zero-leak off.

## Safety (most important)
- [ ] Force-stop BeatVeil during a muted ad, reopen it: sound is restored.
- [ ] Reboot the phone during a muted ad: sound is restored after the app starts (open it once).
- [ ] Change the volume with the buttons during a fake ad: BeatVeil leaves your choice alone after the ad.
- [ ] Phone already muted by you: BeatVeil does not unmute it.
- [ ] Leave a fake ad playing past the safety timeout: sound returns by itself.
- [ ] Turn off notification access while muted: sound returns.

## Real Spotify Free
- [ ] Lab > Log shows the ad block and the song block. Rules match (see docs/DETECTION_NOTES.md).
- [ ] Ad starts: muted. Ad ends, song starts: sound returns, no loud jump.
- [ ] Screen off, phone locked, Spotify in the background: still works.
- [ ] Skip songs quickly, pause, seek, close Spotify mid-ad.
- [ ] Podcast episode: nothing wrongly muted.
- [ ] Playing on a speaker through Spotify Connect: the phone is not muted for nothing.

## Audio devices
- [ ] Wired headphones, Bluetooth earbuds, car Bluetooth. Disconnect them mid-ad.

## Phones and versions
- [ ] A Samsung and a Xiaomi (or Huawei/OnePlus) phone, left overnight, then check it still works.
- [ ] Android 10, 13, 14 and 16 if you can borrow them. On 13+, sideloaded install: restricted-settings step works.

## Quality
- [ ] Battery use after a full day is close to nothing.
- [ ] Animations off in system settings: the orb is still, the app is still usable.
- [ ] TalkBack reads the Home status.
