# Menu and Android fullscreen verification (2026-12-28)

- Navigation: Home, TV (catalog live + IPTV source/group/EPG), Radio, External sites, Favorites, Settings. Search is on Home.
- One viewing catalog controls home/search/favorites/recents/player switching and family channel API. Admin API retains original records/IDs. API envelopes are unchanged.
- External sites are limited to custom replay links; broadcaster, news and YouTube external pages are excluded along with login/subscription entries and SBS restricted/preview channels. Per the latest user instruction, custom replay sites and link directories are displayed without any playback-verification prerequisite. The three supplied directories are 주소핫, 주소월드 and 여기여. Login/subscription and broadcaster external pages remain excluded.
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


## Menu responsiveness follow-up

- Rail expansion now uses CSS focus/hover state; opening it does not update App state. Focusing another menu item does not mount its catalog. Confirm or Right selects the menu and enters its content; mouse click still selects directly.
- Removed width animation and the fixed 30ms content-focus timer. IPTV membership uses a stable Set instead of rebuilding and searching an ID array during repeated renders.
- Google TV emulator, production web build, fixture containing 540 IPTV channels: 12 open trials each produced 0 catalog DOM mutations (previously 2 per open). Moving focus to TV produced 0 catalog mutations and left Home visible (previously 9 mutation records and a mounted 121-card TV catalog). Right then selected TV and entered its 121-card catalog.
- Two-animation-frame samples remained around 20-34ms in both builds; this measurement does not establish a timing reduction on a physical TV. The verified improvement is removal of catalog work from menu open/focus.
- `npm test`: 66 passed. TypeScript and web build passed. Android test APK built and four menu integration assertions passed. No production Android code changed in this follow-up; APK 1.12 remains current.


Final follow-up production deployment: dpl_6tj1LYtEzcZAKHdB1jjUZ175FxGh / https://hometv-kappa.vercel.app/. Production browser displayed all three supplied replay directories. Arrow Left opened the rail, Arrow Up moved focus to Radio while External sites remained visible, and Enter selected Radio and focused its content. The menu follow-up only changes web behavior; no APK reinstall is required.
