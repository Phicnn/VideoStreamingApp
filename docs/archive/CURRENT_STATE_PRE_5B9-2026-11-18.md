# Current operational state

Updated: 2026-11-18. Read this compact record first; history is in `docs/archive/`.

## Checkpoint

- **Stage 5B.8.1 — series resume card, last-opened episode identity and in-player episode
  navigation — implemented and uncommitted.**
- Full unit suite **830/830**; Debug/Release/lint/AndroidTest compile pass. No commit/push;
  Stage 8 not started.
- No real WEB series provider exists, so real series playback remains **NOT RUN**. QA/PO and
  physical-device/TalkBack gates were not run.

## Series detail

- `SeriesResumeStore` records the last-opened series episode independently of verified progress.
- `TmdbSeriesDetailsActivity` shows a **Sezon X / Bölüm Y** card with:
  - Kaldığın Bölümden Devam Et
  - Baştan Başlat
  - Bölümleri Gör
- If verified episode progress exists, the card shows **Doğrulanmış konum: m:ss**; otherwise it
  explicitly says the position is unverified. No fake minutes are produced.
- Continue/Restart select the real season, load its episodes, discover the episode source and only
  start when a candidate matches that exact episode subject. Season boundaries remain real.
- A Robolectric regression covers the resume card and verified position; the emulator series detail
  could not be reached because its TMDb route was inaccessible during this run.

## Episode player

- Resolved Media3 episode sessions now show an in-player row:
  - Önceki Bölüm
  - Sonraki Bölüm
  - Bölüm Listesi
  - Baştan
- Previous/Next/List return a typed result to the series detail. Same-season previous/next is
  handled; next at a season end selects the next real season's first episode; the final episode
  reports the boundary instead of inventing a new episode.
- The existing `PlaybackSubject.SeriesEpisode` key and `EpisodeNavigation` domain model are used.
  A title-only match or the previous episode URL is never reused.
- Controlled Media3 episode navigation UI was exercised on TV; no real series source was available.

## Progress

- Existing Room v1 keys are unchanged:
  - `tmdb:movie:<id>`
  - `tmdb:tv:<id>:sXXeYY`
- Each episode row stays independent; S02E05 progress is not overwritten by S02E06.
- Verified positions only come from `PLAYBACK_CONFIRMED` Media3 or the observed FullHD WebView
  video element. Last-opened identity is shown separately without a resume time.

## Verification

- Unit **830/830 PASS**, 0 failures; Lint **0 errors, 311 warnings**.
- Debug/Release builds PASS; AndroidTest APK compiles. Release APK unsigned.
- FullHD film regression remains PASS: progress 23:17, resume `1397016 ms`, restart `0 ms`.
- M3U playback smoke PASS. Archive smoke remains **NOT RUN** because its metadata request still
  returned a network error.
- TMDb rail check: host request to `api.themoviedb.org/3/movie/popular` returned HTTP 200; the
  emulator home rails failed at the same time, so this is treated as a transient device/network
  condition, not a code change.
- Evidence: `docs/evidence/phase5b78-*`, `phase5b81-episode-player-nav.png`.

## Remaining

- Real WEB series provider/playback and real next-episode source discovery: **NOT RUN**.
- Home series continue card has code/tests but no verified production episode row to display;
  **NOT RUN** on device.
- Previous-season transition from the first episode of a season is not automated; the UI points to
  the episode list.
- Automatic completion transition remains NOT RUN.
- Media3 subtitle selection remains NOT RUN (no subtitle track in controlled clips).
- Archive playback smoke, physical remote/TalkBack, release signing, QA/PO remain open.

## Reading

- Pre-5B.8.1 state: `docs/archive/CURRENT_STATE_PRE_5B81-2026-11-18.md`.
- `docs/VALIDATION_BACKLOG.md`, `docs/PROJECT_STRUCTURE.md`, `docs/archive/INDEX.md`.
