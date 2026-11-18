# Current operational state

Updated: 2026-11-18. Read this compact record first; history is in `docs/archive/`.

## Checkpoint

- **Stages 5B.7 + 5B.8 — Media3/WebView controls, verified movie progress, home continue and
  episode-navigation primitives — implemented and uncommitted.**
- Full unit suite **828/828**; Debug/Release/lint/AndroidTest compile pass. No commit/push;
  Stage 8 not started.
- QA/PO and physical-device/TalkBack gates were not run. Release APK remains unsigned.

## Player controls

- **Media3:** center Play/Pause; D-pad Down opens the controller and focuses the first control;
  Down from the surface pins the controller. Left/Right seek ±10 s when the surface is focused;
  Up returns focus. Back now closes the track popup/controller before leaving the player.
  Track menu exposes quality, audio and subtitle categories; Back closes it first.
- **WebView (debug FullHD):** center Play/Pause, Left/Right seek ±10 s and Back work through a
  bounded `video`-element bridge. Resume and restart seek were observed in the provider-owned
  top-level video element; no iframe DOM, token or cookie extraction was added.
- WebView subtitle/audio/quality selection remains **UNSUPPORTED** because the provider uses its
  own controls; no fake BESWatch selector was added.
- Media3 audio-track and quality-track selection were exercised on the controlled HLS clip;
  subtitle selection was not available in that clip (PARTIAL/NOT RUN).

## Movie progress

- `TmdbLibraryStore` now reads/writes movie progress in the existing Room v1 `watch_history` row
  (`tmdb:movie:<id>`); no schema migration. `TmdbMovieProgressSink` is the Media3 boundary.
- FullHD WebView progress is observed from the real video element after >5 s playback with
  duration >60 s (ad-filter) and saved at most every 5 s. Verified live position:
  **23:17** for Yıldızlararası / `157336`.
- TmdbMovieDetails now shows **Kaldığın Yerden Devam Et**, **Baştan Başlat** and the verified
  position when progress exists. Continue passed `1,397,016 ms` to the player; the player
  reported `resume seek to 1397016ms result=1397.016`. Restart passed `0` and reported
  `resume seek to 0ms result=0`.
- Home **İzlemeye Devam Et** now includes verified TMDb movie cards; live card showed
  `Yıldızlararası · 23:17`. Archive/M3U continue cards remain in the same rail.
- Last-opened content is not promoted to verified progress; only observed positions are written.

## Series progress

- The existing Room v1 episode rows (`tmdb:tv:<id>:sXXeYY`) and `EpisodeProgressSink` are reused.
- Controlled Media3 episode playback confirmed `tmdb:tv:1:s00e01` saves at real positions.
- Episode progress isolation is covered by store tests; movie and episode keys never share a row.
- `EpisodeNavigation` adds deterministic next/previous traversal across real seasons, including
  Season 0, 99+ numbers, season transitions and no invented episode after the finale.
- Real WEB series playback, a production Next Episode UI and automatic completion transition
  remain **NOT RUN / PARTIAL**; no series provider exists in this build.

## Smoke / regressions

- FullHD WebView: real video, Play/Pause, +10/-10 seek, resume, restart, Back and audio-focus
  cleanup PASS. FilmDozu remains FAIL and is never marked playable.
- M3U: content list and playback smoke PASS (`phase5b78-m3u-smoke.png`).
- Internet Archive: catalog metadata/detail resolution failed with network errors during this
  run; playback smoke **NOT RUN** (existing paths unchanged).
- Unified Kaynaklar, categories and filters remain intact. Four sources persisted after restart.

## Verification

- Unit **828/828 PASS**, 0 failures; Lint **0 errors, 311 warnings**.
- Debug/Release builds PASS; AndroidTest APK compiles. Release APK unsigned.
- TV emulator and Pixel 8a were restarted and the final debug APK installed/laid out.
- Evidence: `docs/evidence/phase5b78-*` (WebView player/resume, movie progress, home card,
  M3U smoke, Media3 controls, phone/TV).

## Remaining risks / open

- Real series provider and production Next Episode UI are absent; next/previous traversal is
  domain/test-only.
- WebView subtitle/audio/quality selectors are provider-owned and UNSUPPORTED.
- Archive playback smoke was blocked by its metadata network error this run.
- Media3 subtitle selection lacks a controlled subtitle track; actual subtitle choice NOT RUN.
- Release WebView playback remains debug-only; production Play stays closed.
- Automatic next-episode transition is NOT RUN; manual next episode is not yet exposed in UI.
- Release signing, physical remote/TalkBack, QA/PO remain open.

## Reading

- Pre-5B.7/8 state: `docs/archive/CURRENT_STATE_PRE_5B78-2026-11-18.md`.
- `docs/VALIDATION_BACKLOG.md`, `docs/PROJECT_STRUCTURE.md`, `docs/archive/INDEX.md`.
