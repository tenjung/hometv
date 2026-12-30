# Android 1.14 double-confirm fullscreen

External sites in cursor mode, outside native/pseudo fullscreen:

- Two short confirm presses on the same video/player within Android's double-tap window expand it. The first tap is withheld, preserving playback. Paused videos and cross-origin iframe players are supported.
- One video tap is delivered once after the double-tap window. Ordinary non-player clicks are delivered once the player probe returns, without the double-tap wait. The 650ms hold gesture remains available.
- A per-document player identity binds the probe and expansion to the same element. Stale expansion callbacks can restore only the element they expanded.
- Hidden-cursor wake does not count as a tap. Repeats cannot count as extra presses. Mode change, page/hash navigation, focus loss, pause and Back discard pending taps; cursor movement commits a saved single tap at its original coordinates.
- No gesture timer or probe changes apply to HomeTV's own player or to an already-fullscreen external player. Smooth cursor movement from 1.13 is retained.
- Pending taps suppress automatic expansion until gesture resolution. No idle polling was added.

## Final isolated signed build

- `npm test`: 80 passed. TypeScript and web build passed.
- Android debug/release/test APK builds and lint passed; lint has 0 errors and 9 existing warnings.
- Google TV API 34 arm64 emulator: all 28 double-confirm assertions passed against the signed release APK.
- All 13 smooth-cursor and 21 existing fullscreen/player assertions passed against the same APK (62 integration assertions total).
- Normal video, paused video and cross-origin iframe expansion preserve playback. Single video taps, ordinary buttons and already-fullscreen clicks retain their intended behavior.
- Repeats, hidden-cursor wake, long-press, delayed JS probes, canceled input, mode/focus/page/pause changes and stale expansion rollback were exercised.
- Physical TV installation and operation remain unverified. APK publication, signature/download identity and actual updater detection are checked separately after source publication.

Fixture command:

`adb shell am instrument -w -e doubleConfirmChecks true com.hometv.app.test/com.hometv.app.FullscreenInstrumentation`

The test fixture uses an original silent solid-color video and a button with explicit click counters. It tests delayed player probes and expansion callbacks as well as normal video, paused video, iframe, ordinary button, tap/hold/repeat/wake/cancellation behavior. Run the existing cursor and fullscreen modes for regression checks.


## Publication

- Source: 6823867f25a7d85b6fdd3177016cadb714518202.
- APK 1.14 / versionCode 15: https://github.com/tenjung/hometv/releases/tag/app-v1.14.
- Public download matches the validated local APK: SHA-256 16c5dc3e5d919440c81378ab5f0fec0916362b2b2b9d94cd24c1ae68f8c0ace3.
- Signing certificate matches existing installs: ccca9eed8b206b23bb0438f2ca5ef255a57dd871213ccb769d21fe26830559d5.
- Git-connected Vercel deployment dpl_Fx7tcD9Rijo7rvr7Derwga3mzuzZ is Ready; web menus/catalog are unchanged by this APK-only input feature.
- The installed prior 1.13 APK's actual Updater.latestRelease() selected 1.14 from GitHub in 88ms on the emulator.
- Actual 1.13 app displayed the update offer: current 1.13 to new 1.14. Installing the published APK over 1.13 succeeded; package reports versionName 1.14 / versionCode 15.
