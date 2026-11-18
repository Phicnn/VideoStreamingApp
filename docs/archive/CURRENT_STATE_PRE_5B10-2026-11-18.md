# Current operational state

Updated: 2026-11-18. Read this record first; history is in `docs/archive/`.

## Checkpoint

- **Stage 5B.9 provider change — Diziboxizle removed, Diziyou added — implemented and
  uncommitted.** No commit/push; Stage 8 not started.
- Full unit suite **832/832 PASS**; Debug/Release/lint/AndroidTest compile pass.
  Release remains unsigned; QA/PO and physical-device gates were not run.

## Provider change

- Removed `Diziboxizle` provider profile, `DiziboxDiscoveryAdapter`, its debug probe and its test.
- Added `Diziyou` (`https://www.diziyou.one`, id `diziyou`, **TV_SERIES only**, HTML_SEARCH,
  WEBVIEW_EMBED). Its same-host `/player/<id>.html` iframe is distinguished by
  `playerPathPrefix`; generic page navigation cannot be mistaken for a player URL.
- Kaynaklar screen now shows **2 local + 3 WEB / 5 sources**: FullHD, FilmDozu, Diziyou,
  M3U, Archive. Diziyou card is enabled and categorised **Dizi**.
- Old Dizibox evidence was moved to `docs/archive/phase5b9-dizibox-evidence/`; no Dizibox
  source/test remains in the installed app.

## Diziyou live verification

- Real series: **Lost Ollie** (TMDb 156935).
- Exact episode pages found:
  - S01E01 `/lost-ollie-1-sezon-1-bolum/` → player `/player/21101.html`
  - S01E02 `/lost-ollie-1-sezon-2-bolum/` → player `/player/21102.html`
- Both real episodes played in the production Web player:
  - E01 media duration `2470.33 s`; episode progress saved `tmdb:tv:156935:s01e01`
  - E02 media duration `3071.46 s`; progress saved `tmdb:tv:156935:s01e02`
- Real episode resume observed:
  `resume seek to 155721ms result=155.721`.
- Play/Pause, ±10 s seek, Back and audio cleanup work. Provider subtitle/audio/quality menus are
  video.js controls inside the player page; BESWatch D-pad does not expose them, so they remain
  **UNSUPPORTED/NOT VERIFIED**. No fake native menu is shown.
- In-player next-episode transition is **NOT RUN**; provider `next` URL is present but BESWatch
  does not auto-advance. Direct E01/E02 playback is PASS.
- Movie discovery on Diziyou was not found; category remains Dizi only by design.

## Preserved

- FullHD film play and Yıldızlararası **23:17** resume remain PASS; production Web player and
  source gating unchanged.
- Room v1, film/episode progress, favourites, Archive/M3U and all other source records preserved.
- Source limit 10 and discovery concurrency rules unchanged.
- Release dex scan: debug harness classes **0**; production `WebPlaybackActivity` present.

## Verification

- Unit **832/832 PASS**, 0 failures; Lint **0 errors, 312 warnings**.
- Debug **10,886,313 B**, Release **8,642,164 B**, AndroidTest APK compiled.
- Debug installed on TV and Pixel 8a. Diziyou source card, real E01/E02 playback and TV flow
  exercised.
- Evidence: `docs/evidence/phase5b9-diziyou-*`, `phase5b9-series-*`, `phase5b9-final-home.png`,
  retained `phase5b78-*`.

## Remaining

- Diziyou subtitles/dublaj/quality via BESWatch D-pad: **UNSUPPORTED/NOT VERIFIED**.
- Real in-player next episode and season transition: **NOT RUN**.
- Movie discovery on Diziyou: **BLOCKED/NOT FOUND**.
- Archive playback smoke: **NOT RUN/BLOCKED**; M3U retained prior PASS.
- Physical remote/TalkBack, release signing, QA/PO remain open.

## Reading

- Pre-change state: `docs/archive/CURRENT_STATE_PRE_DIZIYOU-2026-11-18.md`.
- `docs/VALIDATION_BACKLOG.md`, `docs/PROJECT_STRUCTURE.md`, `docs/archive/INDEX.md`.
