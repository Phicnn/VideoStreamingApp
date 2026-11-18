# Current operational state

Updated: 2026-11-18. Read this record first; history is in `docs/archive/`.

## Checkpoint

- **Stage 5B.9 — production Web playback, source gating, Diziboxizle provider and series UI
  acceptance — implemented and uncommitted.** No commit/push; Stage 8 not started.
- Full unit suite **832/832 PASS**; Debug/Release/lint/AndroidTest compile pass.
  Release remains unsigned; QA/PO and physical-device gates were not run.

## Production Web playback

- `ui/web/WebPlaybackActivity` is a production, player-only WebView with `exported=false`.
  It validates a stored, user-confirmed `FilmSource`, or the reviewed legacy page catalog:
  exact TMDb id, provider, host, page path and supplied URL must match.
- Arbitrary URL/provider intents are rejected. Only the provider-owned public iframe
  `src`/`data-src` is read; iframe DOM, tokens, cookies and media-URL extraction remain absent.
- Normal TMDb detail → Play/Continue used this production activity. Yıldızlararası
  `resume seek to 1397016ms result=1397.016` was observed from the normal home/detail flow;
  playback saved `tmdb:movie:157336`. Restart sent 0 and applied `resume seek to 0ms`.
- `FilmDozu` remains unconfirmed/unplayable. Discovery success alone still only marks a page
  found; it never enables Play or claims playback verification.
- D-pad Play/Pause and ±10 s seek work. Provider-owned subtitle/audio/quality menus inside the
  cross-origin player remain **UNSUPPORTED**; no fake BESWatch menu is shown.

## Diziboxizle

- Added reviewed provider `diziboxizle` (`https://diziboxizle.com`, Movie + TV_SERIES,
  HTML_SEARCH, WEBVIEW_EMBED, player host `ok.ru`) and `DiziboxDiscoveryAdapter`.
- Source registry entry is present: **2 local + 3 WEB / 5 sources**, existing FullHD, FilmDozu,
  M3U and Archive rows preserved.
- Live episode search found exact pages:
  - S01E01 `/betty-la-fea-la-historia-continua-1-sezon-1-bolum/`
  - S01E02 `/betty-la-fea-la-historia-continua-1-sezon-2-bolum/`
- Real ok.ru embed was reached, but the provider displays
  **“Video has been blocked due to author’s rights infringement”**. Episode playback is therefore
  **FAIL/BLOCKED**, not PASS. Episode 1/2 discovery PASS; movie discovery on this site was not found.

## Series UI

- TMDb series 230424 was opened in the real TV detail screen. Resume card showed
  **Sezon 1 / Bölüm 1**, **Doğrulanmış konum: 25:00**, Continue/Restart/Episodes.
- Season 1/2/3 and episode rows rendered; episode 1 showed the real stored position 25:00.
  No Season 0 was present on this series; Season 0 remains domain/unit coverage only.
- Episode discovery returned the Dizibox page; real playback was blocked by the provider.
  Player Previous/Next/List/Restart result flow is implemented; controlled UI was exercised,
  real series playback remains NOT RUN.
- Test series progress/resume prefs were removed from the device after evidence capture.

## Verification

- Unit **832/832 PASS**, 0 failures; Lint **0 errors, 312 warnings**.
- Debug **10,885,353 B**, Release **8,641,836 B**, AndroidTest APK compiled.
- Release dex scan: **0** debug harness classes (`DiziboxProbeActivity`,
  `WebViewPrototypeActivity`, `ControlledPlaybackActivity`, `SeriesDetailProbeActivity`);
  production `WebPlaybackActivity` present.
- TMDb rails now load on the same TV emulator; prior failure was transient network. Home shows
  Yıldızlararası **23:17** and real popular/trending/series rails. Existing stale-data retention
  change keeps earlier loaded rows during a failed retry.
- Evidence: `docs/evidence/phase5b9-*` and retained `phase5b78-*`.

## Remaining

- Real Dizibox episode playback is provider-blocked; no next-episode real playback.
- WebView provider subtitle/audio/quality menus are cross-origin and UNSUPPORTED.
- Media3 controlled VTT subtitle selection was attempted but **NOT RUN/FAILED** (data-URI track
  did not surface reliably); track preferences are not yet persisted.
- M3U playback regression PASS (prior smoke); Archive playback still NOT RUN/BLOCKED on metadata.
- Season 0 real UI, physical remote/TalkBack, release signing, QA/PO remain open.

## Reading

- Pre-5B.9 state: `docs/archive/CURRENT_STATE_PRE_5B9-2026-11-18.md`.
- `docs/VALIDATION_BACKLOG.md`, `docs/PROJECT_STRUCTURE.md`, `docs/archive/INDEX.md`.
