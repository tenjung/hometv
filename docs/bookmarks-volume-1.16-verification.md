# HomeTV 1.16 verification

## Changes

- Native page bookmarks appear in HomeTV Favorites and Continue Watching, including existing saved pages.
- Removing a page from HomeTV removes it from native bookmarks; native changes publish a new snapshot to HomeTV.
- Only the configured home origin and top-level document can read or remove native bookmarks.
- External cursor browsing maps volume + to upward scrolling and volume - to downward scrolling; held keys repeat.
- Playing video, including muted and cross-origin iframe video, leaves volume keys with Android. Pause/end restores scrolling.
- A held scrolling key stops scrolling if playback begins and changes mode on the next press. Cancellation consumes the matching release.
- Playback detection is event-driven. Audible-video behavior for auto-fullscreen remains separate.

## Local verification

- `npm test`: 86 tests passed in the isolated release checkout.
- `npm run build`: TypeScript and Vite build passed.
- Android release APK and test APK builds passed.
- `lintRelease`: 0 errors, 9 existing warnings.
- Google TV API 34 signed release APK: volume routing/scrolling 13, native bookmarks 8, double-confirm 28, fullscreen/player 21 assertions passed.
- One batch bookmark run hit a transient WebView navigation/JS callback timeout; its standalone rerun passed all eight assertions.
- APK: versionName 1.16, versionCode 17; certificate SHA-256 `ccca9eed8b206b23bb0438f2ca5ef255a57dd871213ccb769d21fe26830559d5`, matching the existing update certificate.

## Deployment verification

Production web bundle, published APK download hash, the existing 1.15 updater and production native-bookmark round trip are checked after publication. Physical TV operation remains unverified. Remotes sending volume directly to TV/soundbar through IR must be configured to send volume to the streaming device before the app can receive those keys.
