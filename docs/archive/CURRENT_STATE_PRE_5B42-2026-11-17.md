# Current operational state

Updated: 2026-11-17. Read this compact record first; history is in `docs/archive/`.

## Checkpoint

- **Stage 5B.4.1 — debug-only, player-only full-screen WebView — implemented and uncommitted.**
  No commit/push. Stop after 5B.4.1; **Stage 5B.5 and Stage 8 were not started**.
- App id `com.yourname.app`, namespace `com.beswatch.app`; BESWatch navigation, TMDb, favourites,
  Media3/resolver and Room v1 untouched. No favourite/progress data was edited.
- Scope: targeted tests, debug build and TV emulator only. Full 792 suite, lint and Release build are
  **NOT RUN this round**; they remain for the next acceptance.

## Stage 5B.4.1 outcomes

- **`DEBUG_UI_REMOVED` — PASS.** Default playback Activity has **no URL bar, no BİLGİ/YENİDEN
  YÜKLE/TEŞHİS buttons, no status text and no debug chrome**. UI hierarchy at the provider play
  screen contained **zero text nodes**. Diagnostics are reachable only with the debug-only
  `webview.debugTools=true` extra.
- **`PLAYER_ONLY_VIEW_PASS` — PASS.** After Oynat, the fullhdfilm page is loaded invisibly only to
  read its **parent-owned provider iframe `src`/`data-src`**; then the WebView directly loads the
  provider embed (`https://rapidvid.org/vx/...`). The site header, navigation and search box are
  absent. No crop, black overlay, cross-origin iframe DOM access, token/media extraction or fake
  fullscreen was used.
- **`FULLSCREEN_VIDEO_PASS` — PASS for the player-only view.** The provider embed fills the 1280×720
  TV surface; 2.39:1 film content is letterboxed with black bars, not stretched. System bars are
  hidden, the WebView owns focus and D-pad controls work. The `onShowCustomView()` /
  `onHideCustomView()` native path is implemented, but the provider's fullscreen control did not
  fire a separate native custom-view event on this emulator (it reported unsupported
  `screen.orientation.lock`); that native path is therefore **implemented but NOT independently
  observed**.
- **`REMOTE_CONTROL_PASS` — PASS.** D-pad centre paused (successive paused frames byte-identical)
  and resumed (successive frames changed) on the player-only view.
- **`BACK_AND_AUDIO_CLEANUP_PASS` — PASS.** Back now captured at `dispatchKeyEvent` before the
  WebView/player can consume it; it closes the player, returns to the same
  `InterstellarWebDetailsActivity`, and Chromium logs `abandonAudioFocus`; the audio-focus stack is
  empty. No video/audio continued.
- **Interaction count:** one **Oynat** opens the player-only provider screen, but the provider needs
  a **second tap on its play control** to start the film. Autoplay/one-command playback is **NOT
  PASS** and was not claimed.

## Flow verified

`BESWatch → Yıldızlararası detayı → Oynat → rapidvid player-only → provider play tap → full-screen
video → D-pad pause/resume → Back → aynı Yıldızlararası detayı`.

Only TMDb **157336** maps to the verified URL; TMDb **10378** (*Big Buck Bunny*) kept Oynat disabled.
The debug mapping is a debug resource overlay; main resources default to `web_prototype_movie_id=0`
and empty URL, so production Play remains closed.

## Media3 — unchanged, NOT RUN

- Player is a cross-origin `rapidvid.org` iframe; the main document has no `<video>`.
- Playback is WebView/Chromium-dependent; HLS/MP4/MSE type and session/cookie dependencies were not
  inspected because that would read the protected player context.
- No direct, authorised HLS/MP4 URL was obtained or extracted. **`MEDIA3_PLAYBACK_CONFIRMED` is NOT
  RUN for the real film.** The 5B.2 controlled `test-streams.mux.dev` HLS is a separate controlled
  result, not real-film success.

## Verification

- Targeted unit tests: **18/18 PASS** across `WebViewPrototypePolicyTest`,
  `WebPrototypeConfigTest`, `TmdbMovieDetailsActivityTest`.
- `:app:assembleDebug` PASS; installed on TV `emulator-5554`.
- Evidence: `phase5b41-tv-player-only.png` (no site/debug chrome), `phase5b41-tv-player-play.png`,
  `phase5b41-tv-player-only-playback.png`, `phase5b41-tv-player-paused.png`,
  `phase5b41-tv-player-resumed.png`, `phase5b41-tv-back-to-detail.png` in `docs/evidence/`.
- Physical TV remote/TalkBack, independent QA/PO, full suite, lint and Release build **NOT RUN**.

## Remaining risks / open

- Provider embed URL is read dynamically from the page iframe; if the provider rotates/blocks it or
  requires a different referer/session, player-only mode may fail. It worked on this emulator.
- The provider play control still requires a second user tap; true one-command autoplay is not done.
- `onShowCustomView()` native fullscreen is implemented but not separately observed; provider used
  its own fullscreen/orientation path.
- WebView quality/DRM/subtitles/position persistence, ads/popups and cookie/session behaviour remain
  product-level open.
- Debug WebView is exported and debug-only; release separation must be rechecked next build.
- `usesCleartextTraffic=true` and direct `EXTRA_STREAM` hardening remain open.
- Debug APK remains debug-certificate-signed for personal install.

## Reading

- Pre-5B.4.1 state: `docs/archive/CURRENT_STATE_PRE_5B41-2026-11-17.md`.
- Prior 5B.4/5B.3 WebView evidence: `docs/evidence/phase5b4-*`, `docs/evidence/phase5b3-*`.
- `docs/VALIDATION_BACKLOG.md`, `docs/PROJECT_STRUCTURE.md`, `docs/archive/INDEX.md`.
