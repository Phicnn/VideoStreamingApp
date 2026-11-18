# Current operational state

Updated: 2026-11-18. Read this record first; history is in `docs/archive/`.

## Checkpoint

- **Stage 5B.10 — single-remote normal flow, real Next Episode and native subtitle access —
  implemented and uncommitted.** No commit/push; Stage 8 not started.
- Full unit suite **832/832 PASS**; Debug/Release/lint/AndroidTest compile pass.
  Release remains unsigned; physical remote/TalkBack and QA/PO were not run.

## Normal user flow

- Verified through the normal app UI (Home → search → Lost Ollie → detail → episode row → Play),
  not through a debug playback Activity.
- E01 real HLS playback and resume:
  `resume seek to 226449ms result=226.449`, then episode progress saves.
- E02 real playback and its own `tmdb:tv:156935:s01e02` progress were verified.
- Series detail initial focus no longer lands on Back: Back is removed from the focus order;
  the resume card/Continue becomes the first remote target. Continue and episode-row Play were
  exercised with the normal detail screen.

## Next Episode

- Series Web player now exposes accessible native controls for **Sonraki Bölüm** and **Altyazı**.
- Real transition observed in the normal player:
  - E01 progress saved at `245622 ms` before leaving.
  - E02 page/player loaded and began with its own progress key.
  - E02 → E03 transition also observed.
- No previous URL is reused: each target is discovered again and matched to its exact episode page.
- Next target uses the target episode's saved progress when available; otherwise starts at zero.
- Last-episode / season boundary remains guarded by the existing detail logic; real multi-season
  boundary was not available in Lost Ollie.

## Subtitle / audio / quality

- Provider video.js tracks were detected through the player API.
- Native **Altyazı** button cycles actual provider tracks:
  `English → off → Türkçe`.
- Subtitle text was **not visually confirmed on screen** in the captured frame; only the track
  selection/label was observed. Therefore subtitle rendering is **PARTIAL/NOT VERIFIED**, not PASS.
- Audio-language and quality menus are video.js provider controls and are not exposed by BESWatch;
  **UNSUPPORTED/NOT VERIFIED**. No fake menu was added.

## Player strategy

- Chose **B — WebView** because Diziyou exposes a working same-host HLS/HTML5 player and no
  separately authorized Media3 resolver exists. Play/Pause, ±10 s seek, resume, Back and audio
  cleanup remain on the WebView path.
- Media3 remains the controlled archive/direct path; its VTT subtitle test remains NOT RUN.
- No cross-origin access bypass, cookie/token extraction or access-control circumvention was added.

## Preserved

- FullHD film play and Yıldızlararası **23:17** resume remain PASS.
- Diziyou source is **Dizi** only; FullHD/FilmDozu/M3U/Archive and 10-site/concurrency limits are
  unchanged.
- Room v1, film/episode progress isolation, favourites and `applicationId` preserved.

## Verification

- Unit **832/832 PASS**, 0 failures; Lint **0 errors, 312 warnings**.
- Debug **10,893,413 B**, Release **8,647,044 B**, AndroidTest APK compiled.
- Release dex scan: debug harness classes **0**; production `WebPlaybackActivity` present.
- Debug installed on TV and Pixel 8a. Evidence: `docs/evidence/phase5b10-*`,
  `phase5b9-diziyou-*`, retained `phase5b78-*`.

## Remaining

- Subtitle visible rendering not proven; English VTT produced parser warnings.
- Audio/quality provider controls not D-pad accessible.
- Real last-episode/season-transition and automatic next: NOT RUN.
- M3U prior PASS retained; Archive playback NOT RUN; FilmDozu FAIL.
- Physical remote/TalkBack, release signing, QA/PO open.

## Reading

- Pre-5B.10 state: `docs/archive/CURRENT_STATE_PRE_5B10-2026-11-18.md`.
- `docs/VALIDATION_BACKLOG.md`, `docs/PROJECT_STRUCTURE.md`, `docs/archive/INDEX.md`.
