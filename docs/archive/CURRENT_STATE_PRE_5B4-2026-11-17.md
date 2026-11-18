# Current operational state

Updated: 2026-11-17. Read this compact record first; history is in `docs/archive/`.

## Checkpoint

- **Stage 5B.3 — debug-only visible WebView player prototype — is implemented and uncommitted.**
  No commit/push was made. Production Play remains disabled. Stop after 5B.3.
- **Install identity:** `applicationId = "com.yourname.app"`; `namespace = "com.beswatch.app"`.
  BESWatch navigation, TMDb movies/series, favourites, Media3/resolver, Room v1 and signing
  identity are preserved; user data was not edited.
- Unit baseline **789** remains; **3 new WebView URL-policy tests** bring the suite to
  **792/792 PASS**, 94 classes, 0 failures/errors/skips.

## Stage 5B.3 outcomes (kept separate)

- **`PAGE_LOADED` — PASS (real page):** standard Android TV WebView opened
  `https://www.fullhdfilmizlesene.now/film/yildizlararasi-2/` with JavaScript/DOM storage enabled.
  The real title, cover, synopsis, cast and player cover rendered. No injected session/cookies.
- **`WEB_PLAYER_WORKING` — PASS (real page):** after the user tapped the site's own play control,
  the page lazy-loaded a **cross-origin iframe on `rapidvid.org`** (main document had no `<video>`).
  The iframe's own controls appeared (`2:49:03`); video frames advanced, Chromium requested audio
  focus, and the TV D-pad centre paused (`02:59`) and resumed playback. No stream URL was extracted.
- **`MEDIA3_PLAYBACK_CONFIRMED` — NOT RUN for the real page.** No authorised direct HLS/MP4 URL was
  obtained, so Media3 was not connected to the real WebView player. The earlier 5B.2 controlled
  `test-streams.mux.dev` HLS is still a separate controlled-harness result, **not** a real-film
  Media3 confirmation.

## Implementation

- Debug-only `WebViewPrototypeActivity`: visible URL/top bar, **Bilgi** status toggle, **Yeniden
  yükle**, **Teşhis**, fullscreen `WebChromeClient` custom-view handling, Back handling and WebView
  destruction. Initial URL comes from intent extra `webview.url` (sanitised HTTP/HTTPS, no userinfo).
- WebView settings: JavaScript + DOM storage enabled, media requires a user gesture, file/content
  access disabled, mixed content blocked, geolocation/camera permission denied. No
  `addJavascriptInterface`, no media-URL interception, no auto-click/extraction script.
- **Teşhis** is read-only diagnostic JS: page URL/title, iframe origins/rects, video element state,
  play-button/button rects. It does not fetch or forward media URLs or page cookies.
- `WebViewPrototypePolicy` is a pure URL gate covered by 3 new tests. The debug Activity exists only
  in `app/src/debug`; release has no such component.

## Verification

- Real TV evidence: `phase5b3-tv-webview-load.png` (PAGE_LOADED), `phase5b3-tv-webview-player-loaded.png`,
  `phase5b3-tv-webview-player-playing-clean.png` (`02:28 / 2:49:03`), `phase5b3-tv-webview-dpad.png`
  (paused via D-pad at `02:59`), `phase5b3-tv-webview-dpad-playing.png` (resumed real frame),
  `phase5b3-tv-webview-player-playing.png`, `phase5b3-release-*-home.png`,
  `phase5b3-release-production-play-disabled.png` in `docs/evidence/`.
- **792/792 unit tests PASS**, 94 classes. `lintDebug`: **0 errors, 226 warnings** (debug WebView
  intentionally raises `SetJavaScriptEnabled` and Turkish debug-string warnings).
- `assembleDebug` PASS (11,070,577 bytes); `assembleRelease` PASS (unsigned 8,548,484 bytes).
  Signed [BESWatch.apk](BESWatch.apk): 8,654,947 bytes, SHA-256
  `B46BF05A40D3D1E686D3DADA8D831B803AC74876B3BF092E3A11FF39A0422ED5`.
- Release installed `-r` on TV `emulator-5554` and Pixel 8a `emulator-5556`; normal Home and phone
  Listem (1 existing favourite) verified. `WebViewPrototypeActivity` absent from release (`Activity
  class does not exist`); release `Oynat` remains `enabled=false`.
- No production provider/resolver was enabled. Controlled 5B.2 Media3 evidence remains separate.

## Remaining risks / not run

- **Real-film Media3 playback is NOT RUN**; no direct authorised URL was supplied or extracted.
- No HLS/MP4 CDN host, token, cookie or session data was recovered from the WebView/iframe.
- WebView is Chromium's own media pipeline, not Media3; playback quality/DRM/subtitle/position
  persistence behaviour is unverified.
- Physical TV remote/TalkBack is **NOT RUN** (emulator D-pad centre was used); independent QA/PO NOT RUN.
- The debug WebView accepts HTTP as well as HTTPS and is exported; release excludes it.
- Direct `EXTRA_STREAM` remains outside the 5B.2 host registry; `usesCleartextTraffic=true` remains.
- `BESWatch.apk` is debug-certificate-signed for personal install, not a production key.

## Reading

- Pre-5B.3 state: `docs/archive/CURRENT_STATE_PRE_5B3-2026-11-17.md`.
- 5B.2 technical prototype: `docs/archive/CURRENT_STATE_PRE_5B3-2026-11-17.md` and
  `docs/archive/CURRENT_STATE_PRE_5B2-2026-11-17.md`.
- `docs/VALIDATION_BACKLOG.md`, `docs/PROJECT_STRUCTURE.md`, `docs/archive/INDEX.md`.
