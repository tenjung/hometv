# External navigation and TV viewport (2026-12-29)

- Catalog selection is stored in the current browser history entry. Leaving for an external site marks that entry to restore the catalog, selected card and scroll position instead of reopening the watch dialog. Reloads and back/forward cache restoration are handled separately.
- TV rail expansion follows keyboard focus. Moving into content closes it even if a pointer remains over the rail; empty content can receive focus. Desktop mouse hover remains available on devices with a fine pointer.
- Top-level external TV documents use a 1280 CSS pixel viewport fitted to the screen. An event-driven observer handles sites replacing viewport metadata. HomeTV, embedded frames and non-TV devices keep their own viewport. TV WebView touch zoom is disabled so two confirm presses continue to control the player.
- Android's viewport metadata and overview behavior: [WebSettings reference](https://developer.android.com/reference/android/webkit/WebSettings).

## Verification

- `npm test`: 81 passed.
- TypeScript, Vite and Worker build passed. Existing HLS bundle size warning remains.
- Android debug/release/test APK builds and lint passed (0 errors, 9 existing warnings).
- Google TV API 34 emulator: navigation checks passed, including real remote confirm input, native WebView Back, selected-card restoration, reload, open/close menu, empty content, external viewport rewrite, video loading, iframe exclusion and return to HomeTV scaling.
- Double-confirm regression: 28 assertions passed, including clicks after fullscreen, paused video, cross-origin iframe, delayed callbacks and canceled input.
- Navigation checks: 14 assertions passed. Existing fullscreen/player checks: 21 assertions passed, including native fullscreen input and HomeTV media play/pause.

Run the fixture server from `scripts/android-fullscreen-fixture.mjs` after building the web app, reverse port 8765, install the debug or same-key release APK plus the Android test APK, then run:

```sh
adb shell am instrument -w -e navigationChecks true com.hometv.app.test/com.hometv.app.FullscreenInstrumentation
adb shell am instrument -w -e doubleConfirmChecks true com.hometv.app.test/com.hometv.app.FullscreenInstrumentation
adb shell am instrument -w com.hometv.app.test/com.hometv.app.FullscreenInstrumentation
```

Synthetic JavaScript clicks do not establish the same browser user activation as remote input. The external departure check uses real confirm key events to avoid WebView skipping synthetic history entries on Back.

## Delivery

Release version: 1.15 / versionCode 16. Web changes apply after the production site deploys; TV viewport changes require the new APK. Physical TV behavior and individual external sites remain unverified.

Publication verified 2026-12-29:

- Source commit: 48f8923483d23c66d0b9dbe8b2f7ec6cd60dfb91, pushed to GitHub main.
- Production deployment: dpl_5qFoeDnehTq94ka4QKiUCtePnBHU, READY with production alias https://hometv-kappa.vercel.app/.
- Production homepage returned HTTP 200 and referenced the same JS/CSS asset names as the isolated build. Family catalog returned HTTP 200 with 22 channels, including 3 external entries.
- APK: https://github.com/tenjung/hometv/releases/tag/app-v1.15. Public download matches the validated local APK: SHA-256 13b95d05aa472517fcfcd839b0494e83cee5fc7bd0e09f9ea3111dada239d422.
- Signing SHA-256 remains ccca9eed8b206b23bb0438f2ca5ef255a57dd871213ccb769d21fe26830559d5. Signed 1.15 passed all 14 navigation/viewport integration assertions.
- A separate fresh Google TV emulator running the published 1.14 APK displayed the real updater offer, “현재 1.14 → 새 버전 1.15”. Installing the public 1.15 APK over it succeeded; package manager reports versionName 1.15 / versionCode 16. This installation was performed with adb, not through the updater's package installer flow.

## External card actions follow-up (2026-12-29)

- Cards open their site directly. The separate more button opens a compact dialog with persisted favorite toggles, distinct registered HTTPS alternatives and a locally generated QR code. Existing saved directory URLs are respected.
- One Back closes the actions/QR and restores the matching card. Returning from either the primary site or a registered alternative restores the catalog and selection.
- QR generation is lazy, errors are visible with retry, and QR content receives focus. Wide and narrow layouts keep the entire code visible. No new dependency or native APK change is needed.
- Source: 61728d4c76d68fb284eb801ab229772263c9a476, pushed to GitHub main.
- Node tests: 81 passed; TypeScript/Vite/Worker build passed; 30 navigation/action/viewport assertions and 21 existing fullscreen/player assertions passed against the signed 1.15 app. Screenshots verified the compact actions and complete QR code.
- Production action checks: all 6 assertions passed against https://hometv-kappa.vercel.app/ using the existing signed 1.15 app. The real catalog's more dialog, deferred QR chunk, complete QR layout, single Back restoration and collapsed rail were verified. No production favorite or catalog data was changed.
- Follow-up test-only source commit: 96793b9b0c4280668fa9d5b525a56031ded85b8e. Native WebView focus is established before selecting the catalog, matching normal remote operation.
- Final production deployment dpl_eAWJVwcJQqQLd4tu81bEcnMQeKjB is READY at the production alias and matches GitHub main 96793b9. The unchanged validated JS/CSS build is served by the production homepage with HTTP 200.
