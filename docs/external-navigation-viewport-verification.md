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
