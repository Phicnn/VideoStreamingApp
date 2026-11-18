# Current operational state

Updated: 2026-11-16. Read this compact record first; history is in `docs/archive/`.

## Checkpoint and latest task

- **Stage 7C is implemented and uncommitted.** Typed movie/episode playback contracts, additive
  episode discovery, authorized resolved playback, post-confirmation episode progress and episode
  Continue UI are in place. Stage 7B UI remains intact.
- **Typed identity:** `PlaybackSubject.Movie(tmdbId)` and
  `PlaybackSubject.SeriesEpisode(seriesId, seasonNumber, episodeNumber)`. Keys are produced by
  `TmdbLibraryKey`: `tmdb:movie:<id>` and `tmdb:tv:<id>:s<season>e<episode>`. Season 0 and real
  episode numbers are preserved; no re-indexing.
- **Episode discovery:** `DiscoveryRequest.episode(...)` carries the typed subject, series titles,
  episode title/date and external ID. A hit is `FOUND` only when it explicitly declares
  `SERIES_EPISODE` and the exact same season/episode numbers. Title similarity alone is rejected;
  movie and episode hits cannot cross-match. Existing 10-source, 4-concurrency, one-request-per-host,
  15-second deadline and permission precheck rules are unchanged.
- **Candidate/resolver:** typed provider overloads are additive. A `FOUND` result still requires an
  authorized provider, `GRANTED` authorization, direct HLS/MP4 capability and a registered resolver.
  Production provider/resolver registries remain empty, so production Play stays disabled. Resolver
  choice is by candidate/resolver capability, not site name; no site-specific resolver was added.
- **Player:** the existing `ArchivePlayerActivity` resolved mode is reused. Episode progress is written
  only after `PLAYBACK_CONFIRMED`; initial session start position supports Continue/resume. Pause,
  Home/stop, periodic playback updates and lifecycle recreation use the same opaque session. A maximum
  of three candidates is retained for fallback; no automatic fallback occurs after confirmation.
- **Series UI:** episode rows show source state and stored progress. **Devam Et** is enabled only when
  an authorized candidate/resolver exists; otherwise Oynat remains disabled and the explicit
  `Bu bölüm için yetkili oynatma kaynağı bulunmuyor.` note remains. Opening detail or pressing Play
  never creates progress.
- **Debug/test:** `ControlledPlaybackActivity` (debug source set only) has `episode-hls`,
  `episode-mp4`, `episode-fallback` and `episode-resume` modes. It uses an in-memory
  `EpisodeProgressSink`, logs confirmation/progress, and never writes the user DB. The test clip is
  labelled **Kontrollü Test - EPISODE**, not a real TMDb episode video.

## Verification (actual commands/results)

- Full unit suite: **760/760 PASS, 0 failures/errors/skips, 88 classes**.
  Command: `:app:testDebugUnitTest` (offline wrapper). Previous 739 tests are preserved; 21 Stage 7C
  regressions were added (typed identity, exact episode matching, season 0, no-network rejection,
  provider/candidate gating, progress boundary/isolation, UI/session integration).
- Normal release: **`:app:assembleRelease` PASS**; unsigned APK **8,288,812 bytes**.
  Debug APK **11,075,124 bytes**; debug harness is absent from release.
- TV controlled HLS: `RESOLVED → STREAM_VERIFIED → STARTING → FIRST_FRAME → PLAYBACK_CONFIRMED`,
  progress saved under `tmdb:tv:1:s00e01`. Controlled fallback: bad candidate failed, next MP4
  candidate confirmed. Resume mode began at **2,000 ms**. Home/pause lifecycle also produced a
  confirmed-position save.
- Phone controlled HLS: one initial environment failure (`NO_POSITION_PROGRESS` then network); a
  clean retry reached `PLAYBACK_CONFIRMED` and progress saves. Phone controlled MP4 confirmed and
  saved progress. No progress was written before confirmation.
- Production UI on TV and Pixel 8a: TMDb episode rows remain visible with Oynat disabled and the
  no-authorized-source note. Source state on the phone shows `Kayıtlı WEB kaynağı yok.` when no WEB
  source is registered.
- Screenshots: `docs/evidence/phase7c-*` (TV/phone controlled HLS/MP4, TV/phone production-disabled).
- Real DB check after tests: **zero `tmdb:tv:` rows** on TV and phone; no controlled/test progress
  leaked. Existing Archive/movie history rows remain; Room v1 schema unchanged.

## Active restrictions / blockers

- **Stop after Stage 7C.** Do not add a real third-party provider/adapter, production resolver, real
  episode URL, DRM workaround, WebView sniffing, Room migration, broad refactor, commit or push.
- **Developer-only:** Analyst/Tester/QA and PO remain suspended; no independent QA/PO decision.
- Production `PlaybackCandidateProviders.production()` and `PlaybackResolverRegistry` remain empty.
  The debug controlled harness is not in release.
- `usesCleartextTraffic=true` remains OPEN and is not claimed fixed. `fullhdfilmizlesene.now` remains
  BLOCKED.
- Physical remote/TalkBack, real authorized provider E2E, real episode media, live AES-128 and
  physical phone/TV hardware remain NOT RUN. Direct seek is covered by session resume/periodic save,
  not a separate physical-remote seek run.
- Credentials remain in ignored `local.properties`; never print tokens, BuildConfig values, headers
  or credential-bearing URLs.

## Reading / maintenance

- `docs/VALIDATION_BACKLOG.md`: open work/evidence pointers.
- `docs/PROJECT_STRUCTURE.md`: implemented architecture; `docs/FILMHUB_TARGET_ARCHITECTURE.md` is target.
- Historical state: `docs/archive/CURRENT_STATE_PRE_7C-2026-11-16.md`.
- AGENTS.md/.codex/WORKFLOW.md apply; DeepSeek uses `.dsh/agent-adapters.md`.
