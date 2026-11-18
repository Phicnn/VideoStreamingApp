# Current operational state

Updated: 2026-11-18. Read this record first; history is in `docs/archive/`.

## Checkpoint

- **Stage 5B.10.1 — visible subtitles and Home series continue — implemented and uncommitted.**
  No commit/push; Stage 8 not started.
- Unit **838/838 PASS** (832 baseline + 6 new); Debug/Release/lint/AndroidTest compile pass.
  Release remains unsigned; physical remote/TalkBack and QA/PO were not run.

## Visible subtitle

- Diziyou's public player page exposes `trUrl`/`enUrl`; BESWatch validates the
  `storage.diziyou.one/subtitles/...vtt` URLs, parses them locally and renders an overlay.
- Loaded **455 Turkish + 467 English cues**. Native Altyazı cycles
  **Türkçe → English → Kapalı** with D-pad.
- Real provider cues were visible and logged, e.g.
  `subtitle visible lang=tr cue=965916-969000 text=Hiç komik değil.` and
  English `cue=990916-993750 text=And how come your ears`.
- `track.mode=showing` alone is not used as evidence; screenshots show the cue text.
- HTML5 `video.textTracks` is empty while video.js exposes remote tracks. Video.js rendering
  is inconsistent, so BESWatch uses the provider's public VTT on a native overlay and disables
  provider text tracks while selected to avoid duplicate lines.
- Controlled local test: `WebVttParserTest` + `ControlledSubtitleActivity` with local VTT and a
  local media timeline. TR/EN/off are visibly rendered. The local harness uses an audio timeline;
  the attempted screen-record MP4 was invalid, so it is not a video-file test.
- English VTT warning: provider files start with a UTF-8 BOM after `WEBVTT`; Chrome/video.js logs
  a generic `Text Track parsing errors` warning for English. BESWatch's parser strips the BOM,
  loads all 467 cues and renders them, so this is a provider/video.js warning, not an app failure.
- Audio/quality menus remain provider-only and are **UNSUPPORTED**; no new player/decoder was added.

## Home series continue

- Root cause: episode progress was present and `continuingEpisodes` returned rows, but the
  two movie cards filled a two-across rail and the series card was off-screen. The Home title also
  duplicated `S1E1`.
- Fix: one card per series (last-opened **SeriesResumeStore** episode wins, highest episode is a
  deterministic fallback), a three-across continue card width, and a clean `Lost Ollie · S1E2`
  title. Stored title/poster are used if TMDb metadata is unavailable; no synthetic data.
- Home OK now opens the exact episode with its verified position. Real logs:
  E02 page `21102` resumed at `1184786 ms` in the final pass (earlier `205691 ms` pass),
  while E01 resumed at `933416 ms`; E01/E02 keys remain isolated.
- The Home card survives force-stop/relaunch and a TMDb/Wi-Fi outage using stored title/poster
  (offline evidence: `phase5b10.1-home-offline.png`). The movie **Yıldızlararası · 23:17** card remains.

## Preserved

- FullHD movie playback and 23:17 resume: prior PASS.
- Diziyou real E01/E02 playback, Next Episode and per-episode progress.
- Room v1, source data, favourites, `applicationId=com.yourname.app`.
- M3U prior PASS; Archive NOT RUN; FilmDozu FAIL.

## Verification

- Unit **838/838 PASS**; Lint **0 errors, 316 warnings**.
- Debug **11,347,969 B**, Release **8,655,832 B**, AndroidTest APK **14,060 B**.
- TV final install PASS; Pixel 8a final install NOT RUN (emulator stopped); prior Pixel baseline PASS.
- Physical remote/TalkBack NOT RUN.
- Evidence: `phase5b10.1-home-series.png`, `phase5b10.1-home-last-episode.png`,
  `phase5b10.1-provider-tr.png`, `phase5b10.1-provider-en.png`,
  `phase5b10.1-provider-off.png`, `phase5b10.1-controlled-{tr,en,off}.png`,
  `phase5b10.1-home-offline.png`.

## Remaining

- Controlled VTT harness uses a local audio/media timeline, not a local video file.
- English provider VTT warning remains provider-side; visible rendering PASS.
- Automatic next episode, real last-episode/season boundary, Archive smoke, release signing,
  physical remote/TalkBack and QA/PO remain open.

## Reading

- Pre-5B.10.1 state: `docs/archive/CURRENT_STATE_PRE_5B10_1-2026-11-18.md`.
- `docs/VALIDATION_BACKLOG.md`, `docs/PROJECT_STRUCTURE.md`, `docs/archive/INDEX.md`.
