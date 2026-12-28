# Menu and Android fullscreen verification (2026-12-28)

- Navigation: Home, TV (catalog live + IPTV source/group/EPG), Radio, External sites, Favorites, Settings. Search is on Home.
- One viewing catalog controls home/search/favorites/recents/player switching and family channel API. Admin API retains original records/IDs. API envelopes are unchanged.
- External sites are limited to custom replay links; broadcaster, news and YouTube external pages are excluded along with login/subscription entries and SBS restricted/preview channels. External VOD requires a separate anonymous/played record bound to its exact URL and a valid check timestamp; legacy `verified` is insufficient. No external VOD currently has such evidence, so the UI displays an empty VOD notice.
- Duplicate URLs ignore fragments/trailing slash; official catalog identity and IPTV tvg-id (quality suffix ignored) also merge duplicates. Titles alone do not merge channels.
- Android external fullscreen saves/restores navigation mode independently for pseudo and native fullscreen. The native custom view receives touch events, with a root-level cursor overlay. Edge movement is clamped. Hidden-cursor wake consumes down/repeat/up. Pause/navigation cancel long press and in-progress touch.

## Local checks

- `npm test`: 66 passed.
- `npm run build`: TypeScript + Vite + Worker passed; existing HLS bundle-size warning.
- Android `assembleDebug assembleRelease lintDebug`: passed; lint 0 errors, 9 warnings; Gradle/SDK deprecation/version warnings.
- Google TV API 34 arm64 AVD `HomeTV_GoogleTV`: instrumentation passed 21 assertions, including silent ordinary video, cross-origin iframe, direct and nested native fullscreen, cursor overlay/click coordinates, idle hiding, wake/repeats/release, edge focus, two-stage Back mode restoration, pause/navigation cancellation, actual built HomeTV player media play/pause.
- Fixtures contain an original generated solid-color silent video. No third-party programs or music are needed for the input tests.

## Reproduce emulator checks

1. Build web assets: `npm run build`.
2. Generate a silent video with the command in `scripts/android-fullscreen-fixture.mjs` and run that fixture server on 8765.
3. Start the Google TV AVD and `adb reverse tcp:8765 tcp:8765`.
4. Build/install debug APK and debug AndroidTest APK, then run `adb shell am instrument -w com.hometv.app.test/com.hometv.app.FullscreenInstrumentation`.
5. Runner emits PASS lines; any assertion emits FAIL. It restores the temporary HomeTV home preference. Debug uses the configured HomeTV signing key so existing emulator installs can be updated without removing user data.

## Deployment

Production UI, signed APK publication, updater detection and physical TV operation are separate verification stages. Physical TV installation and operation have not been tested.
