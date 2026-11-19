# Current operational state

Updated: 2026-11-19. Read this record first; history is in `docs/archive/`.

## Checkpoint

- **BESWatch UI 01–06 checkpoint** on `app/filmhub-new-architecture`, based on playback baseline `bbc55a7`. Use local Git HEAD for the UI commit. Stage 8 not started.
- Playback baseline `bbc55a7`: **838/838 PASS**; Debug/Release/lint/AndroidTest compiled. Release remains unsigned. Tester/PO suspended; preserve the local `opencode.json` deletion. No further code, commit or push without user direction.

## UI 01 — Home and left navigation

- The wordmark stays at the top of the left rail on TV and wide layouts. Home with progress starts at İzlemeye devam et. The phone layout retains its header and bottom navigation.
- The shared rail shows eight icon-only items at 64 dp and labels at 176 dp while focused. On the
  five catalogue destinations, selecting a rail item retains focus and Right enters the content.
- Final debug APK `AF971B1D…7E5104F` installed on the 1280×720, 213 dpi API 30 TV emulator. Home,
  Keşfet, Filmler, Diziler and Listem passed D-pad rail transitions and selection checks. The Home
  screenshot and view hierarchies are under `.gradle/beswatch-ui01-*`.
- `:app:assembleDebug` and focused `:app:testDebugUnitTest` passed in the final run (87/87 across seven catalogue suites). Gradle log `.gradle/beswatch-ui01-final.log`.

## UI 02 — Home shelves and My List posters

- Home section order is Continue, Keşfet, Filmler, Diziler, Listem. The four Tümünü Gör buttons
  open the destinations already used by the sidebar. The standalone TMDb list components are retained.
- Home and full My List use the same favorite poster path. Canonical TMDb movie/series IDs allow
  metadata recovery. Archive favorites use their own artwork. Missing images use a neutral fallback.
- Debug build and 94/94 focused tests passed across eight suites. Final APK `C41DB707…FCD8E01A`
  installed on the 720p TV emulator. Build log and before/after screenshots: `.gradle/beswatch-ui02/`.
- TV checks passed for Home order, all four Tümünü Gör routes, selection/Back and the Kurtuluş Projesi
  poster on both lists. Continue cards verified on TV; playback recheck and physical remote remain open.
- **UI 03 — TMDb browse filters:** Keşfet combines server-filtered movie and TV pages with separate cursors. Filmler/Diziler use their own genre lists. Debug and **112/112** targeted tests passed. The 720p TV emulator confirmed Action/Mystery, horizontal D-pad focus, typed details/Back and Mystery pagination against live TMDb. All four Home Tümünü Gör routes opened the correct destinations. Evidence: `.gradle/beswatch-ui03/`. Independent Tester/PO remain suspended.
- **UI 03.1 — Keşfet layout:** Debug and **117/117** targeted tests passed. TV at 1280×720/213 dpi: 6 columns collapsed, 5 expanded. Same AVD at 1920×1080/240 dpi: 8/7, then restored. Pixel 8a at 1080×2400/420 dpi: 2 columns and touch swipe passed. 4K-width Robolectric case passed; 4K device test not run. Screenshots and log: `.gradle/beswatch-ui031/`.
- **UI 03.2 — TMDb filter standard:** 40 dp chips, 14 sp medium, heading/rows/grid gaps 12/8/16 dp and 8 dp horizontal chip gap. Debug and **69/69** targeted tests passed. 720p at 213 dpi confirmed 16/11/21 px gaps, 53 px chips, shared left alignment, rail and D-pad scrolling. Screenshots and log: `.gradle/beswatch-ui032/`.
- **UI 04 — TMDb attribution:** Settings → About holds the build version, original notice, official logo and HTTPS link. Movie/series duplicate views removed. Debug and **42/42** targeted tests passed. TV 720p verified details, D-pad and Back focus. The TV image resolved only a browser stub; Pixel 8a loaded the official site in Chrome. Screenshots and logs: `.gradle/beswatch-ui04/`.
- **UI 05 — Ara:** compact field with conditional clear, Tümü/Filmler/Diziler, one measured-width poster grid with separate movie/TV paging. Debug and **73/73** targeted tests passed, including stale query and retry. 720p TV verified keyboard/Back, live mixed search, both details, preserved scope/query/focus, clear and no results. Pixel 8a verified touch/keyboard. 1080p/4K TV device tests not run. Evidence: `.gradle/beswatch-ui05/`.
- **UI 06 — Kaynaklar:** compact full-width list, separate card/menu/catalogue actions, right details and multiselect editor. Debug and **88** distinct targeted tests passed. All five TV records remained; 720p verified filters/D-pad/catalogues/limited WEB reachability. Responsive follow-up: Debug and 32/32 targeted tests passed. Pixel 8a portrait/landscape verified touch filters, modal/right panel, add/edit with IME, and return to bottom nav. Wide viewport simulation passed in both orientations; dedicated tablet AVD not installed. Film-specific device smoke blocked by search connectivity. 1080p/4K device checks not run. Evidence: `.gradle/beswatch-ui06/validation.md`.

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

## Playback baseline verification (`bbc55a7`)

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
- DeepSeek handoff: `docs/CODEX_HANDOFF.md` and `.dsh/agent-adapters.md`. See `docs/VALIDATION_BACKLOG.md` and `docs/PROJECT_STRUCTURE.md` as needed.
