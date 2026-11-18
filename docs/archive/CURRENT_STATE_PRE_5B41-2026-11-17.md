# Current operational state

Updated: 2026-11-17. Read this compact record first; history is in `docs/archive/`.

## Checkpoint

- **Stage 5B.4 — debug-only Interstellar WebView Play flow — is implemented and uncommitted.**
  No commit/push was made. Stop after 5B.4; **Stage 8 was not started**.
- App identity is unchanged: `applicationId = "com.yourname.app"`, namespace
  `com.beswatch.app`. BESWatch navigation, TMDb movie/series, favourites, Media3/resolver and
  Room v1 are untouched; no favourite/progress data was edited.
- Scope was deliberately narrow: **targeted tests + debug build + TV flow** only. Full 792 suite and
  Release build are **NOT RUN this round**; they are for the next acceptance round.

## Stage 5B.4 outcomes

- **A. `PLAY_BUTTON_PASS`:** on the real TMDb **Interstellar** detail (`tmdb.movie.id=157336`) the
  **Oynat** button is enabled in the debug Activity and opens the verified page inside BESWatch:
  `https://www.fullhdfilmizlesene.now/film/yildizlararasi-2/`. The WebView Activity is
  `com.beswatch.app.debug.WebViewPrototypeActivity`; no external browser is launched.
- **B. `REAL_WEB_PLAYBACK_PASS`:** after normal user interaction, the real `rapidvid.org` iframe
  player showed its own controls; video and audio played, frames advanced, and audio focus was held
  by the Chromium WebView. This is the real film, not a fixture.
- **C. `REMOTE_CONTROL_PASS`:** emulator TV D-pad centre started/paused/resumed playback. Paused
  screenshots were byte-identical; playing/resumed successive screenshots differed. Back closed the
  WebView, returned to `InterstellarWebDetailsActivity` with the same movie, and Chromium logged
  `abandonAudioFocus`; the audio-focus stack was empty. No video/audio continued.
- **D. `MEDIA3_PLAYBACK_CONFIRMED`:** **NOT RUN for the real film.** No direct, authorised HLS/MP4
  URL was obtained. The 5B.2 controlled `test-streams.mux.dev` HLS remains a separate controlled
  result and is not real-film success.

## Mapping and safety

- Main `web_prototype_movie_id` defaults to **0** and the URL is empty, so production `Oynat` stays
  disabled. The debug resource overlay maps **only** TMDb id `157336` to the verified URL;
  `TmdbMovieDetailsActivity` reads that config and sends a package-scoped `WEB_PROTOTYPE` intent.
  The exported `InterstellarWebDetailsActivity` only inherits the normal detail implementation for
  the TV proof; it is not a separate playback path. TMDb id `10378` stays on the normal path with
  **Oynat disabled**.
- WebView top-level navigation is restricted to HTTPS on `www.fullhdfilmizlesene.now`,
  `fullhdfilmizlesene.now` and `rapidvid.org`; external/insecure URLs are blocked/sanitized.
  Popups are disabled, no JavaScript bridge, no file/Content access, mixed content blocked,
  camera/mic/location denied.
- No Cloudflare/DRM bypass, no token/cookie extraction, no media URL interception; no stream URL was
  copied into Media3.
- On pause/Back the WebView is paused/destroyed; audio focus was verifiably abandoned.

## Media3 assessment (real session)

- Page document: `fullhdfilmizlesene.now`.
- Player: **cross-origin iframe** on `rapidvid.org`; main document exposed **no `<video>`**.
- Playback is **browser/WebView-dependent** (Chromium media pipeline), not Media3.
- The iframe's transport (HLS vs MP4 vs MSE/blob) and its session/cookie dependencies were **not
  inspected** because that would require reading the protected player/network context. No direct,
  standard media address was visible in the main DOM. Therefore Media3 cannot be connected safely
  without an authorised source.
- Any future Media3 integration needs a separately provided, authorised direct URL; the existing
  `PlaybackCandidate`/`PlaybackResolver` path is available but was not used here.

## Verification

- Targeted unit tests: **18/18 PASS** across
  `WebViewPrototypePolicyTest`, `WebPrototypeConfigTest`, `TmdbMovieDetailsActivityTest`.
- `:app:assembleDebug` PASS; debug APK installed on TV `emulator-5554`.
- TV evidence: `phase5b4-tv-interstellar-play-enabled.png`,
  `phase5b4-tv-play-opens-webview.png`, `phase5b4-tv-real-web-playback.png`,
  `phase5b4-tv-remote-paused.png`, `phase5b4-tv-remote-resumed.png`,
  `phase5b4-tv-back-to-detail.png`, `phase5b4-tv-other-movie-play-disabled.png`.
- Full suite (`792` baseline), lint and Release build **NOT RUN** per this round's scope.
- Physical TV remote/TalkBack and independent QA/PO **NOT RUN**; emulator D-pad/touch used.

## Remaining risks / open

- Real-film Media3 playback remains **NOT RUN**; no direct authorised source.
- WebView player quality, DRM, subtitles, position persistence, ads/popups and cookie/session
  behaviour are unverified product-level work.
- Debug WebView accepts only trusted HTTPS navigation but remains exported/debug-only; Release
  separation must be rechecked in the next build.
- `usesCleartextTraffic=true` and direct `EXTRA_STREAM` hardening remain open.
- Only Interstellar is mapped; do not generalize the URL to other TMDb ids.
- Release APK remains debug-certificate-signed for personal install.

## Reading

- Pre-5B.4 state: `docs/archive/CURRENT_STATE_PRE_5B4-2026-11-17.md`.
- Prior WebView evidence: `docs/evidence/phase5b3-*`; prior 5B.2 controlled Media3 evidence:
  `docs/evidence/phase5b2-*`.
- `docs/VALIDATION_BACKLOG.md`, `docs/PROJECT_STRUCTURE.md`, `docs/archive/INDEX.md`.
