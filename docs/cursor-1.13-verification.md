# Android 1.13 cursor movement verification

- Cursor direction keys maintain held state; a Choreographer callback moves the native overlay each frame while a direction is held. Key-repeat events refresh input state and do not directly move the pointer.
- Short taps move 4dp. Held speed ramps from 180 to 900dp/s over 700ms. Diagonal speed is normalized. Frame delta is capped at 32ms to avoid catch-up jumps after stalls.
- Key release, confirm, mode changes, app/window lifecycle changes, Back, page navigation and fullscreen transitions cancel movement. Stale repeats cannot restart canceled movement. Missing key-up has a timeout derived from Android repeat configuration, with a 1s minimum.
- No cursor frame callback remains when idle. Page-edge scrolling retains its previous maximum 20Hz dispatch rate. Fullscreen edges remain clamped without background scrolling.
- Existing cursor visibility/wake, touch routing, native/pseudo fullscreen nesting and HomeTV player mappings are retained.

## Controlled comparison

Google TV API 34 arm64 emulator, local silent-video fixture, the same ten direction-down events approximately 50ms apart, followed by key-up and 120ms idle:

| Metric | Published 1.12 | New 1.13 signed release build |
|---|---:|---:|
| sampled vsync callbacks | 39 | 38 |
| samples with a changed cursor position | 10 | 30 |
| largest sampled cursor displacement | 46dp | 11.78dp |
| largest sampled vsync interval | 16.67ms | 16.67ms |

These are native cursor-position samples, not measured physical-TV input latency or video FPS. The emulator shows movement between key-repeat events and smaller movement steps. Physical TV behavior remains unverified.

## Validation

- Ten deterministic Java motion tests: sparse/different key-repeat rates, 60/120Hz time steps, release/cancellation, diagonal normalization, acceleration, delayed frames, missing key-up and opposing keys.
- Full test suite: 76 passed. TypeScript and web build passed.
- Android debug/release/test APK builds and lint passed in the isolated release checkout. Lint: 0 errors, 9 existing warnings.
- Thirteen emulator cursor assertions and the existing 21 fullscreen/player assertions passed against the final signed release APK.
- Release path: existing GitHub `app-v1.13` / `HomeTV.apk`; publication, downloaded artifact identity, signing compatibility and updater detection are checked separately after source publication.

Reproduce cursor checks with the local fixture server and:

`adb shell am instrument -w -e cursorBenchmark true -e cursorChecks true com.hometv.app.test/com.hometv.app.FullscreenInstrumentation`

Run the instrumentation without these arguments for fullscreen/player regression checks. Idle cursor callbacks and stale repeat handling are asserted explicitly.


## Publication

- GitHub source: 4539752b5ea04df029e8dfef1bfd380b0d9a29bf.
- Signed APK 1.13 / versionCode 14: https://github.com/tenjung/hometv/releases/tag/app-v1.13.
- Downloaded APK SHA-256 matches the validated local artifact: 2796c8a868e6834414ccf4c990e00817021a9a2c98fac071aae19104568992ca.
- Signing certificate matches prior versions: ccca9eed8b206b23bb0438f2ca5ef255a57dd871213ccb769d21fe26830559d5.
- Git-connected Vercel deployment dpl_BALYbRqhfozu2dQGXAtJfjAKH3WZ is Ready at https://hometv-kappa.vercel.app/. No web behavior changed in this cursor release.
- Physical TV installation/operation remains unverified.
- Actual published 1.12 app on the emulator displayed the offer: current 1.12 to new 1.13. Installing the downloaded published 1.13 APK over 1.12 succeeded and package metadata reports versionCode 14 / versionName 1.13.
