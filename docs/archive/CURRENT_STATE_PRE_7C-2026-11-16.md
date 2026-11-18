# Current operational state

Updated: 2026-11-16. Read this compact record first; history is in `docs/archive/`.

## Checkpoint and latest task

- **Stage 7B is implemented and uncommitted.** TMDb series navigation, cinematic series detail,
  lazy real seasons/episodes, scoped search and a unified Listem are available by default.
- TV rail **Diziler** and the phone header **Diziler** shortcut open `TmdbSeriesListActivity`.
  The old source `CatalogSection.SERIES` path remains available from Kaynaklar/Keşfet; when TMDb is
  disabled the rail falls back to the source section. `Archive` and `Room` v1 are unchanged.
- Series list supports Popular, Trending, Katalog/Discover, More, loading/empty/error/Retry and
  D-pad navigation. Series detail shows backdrop, poster, original title, first-air year, rating,
  status, season/episode counts, genres, expandable overview, creators/cast and favorite.
- Series detail loads only the selected season. Season 0 **Specials** is preserved. Season/episode
  requests are race-safe; episode rows show still/date/runtime/overview and expand inline.
- Episode **Oynat** is disabled and excluded from focus, with the explicit text
  `Bu bölüm için yetkili oynatma kaynağı bulunmuyor.` No candidate, URL, playback or episode-progress
  write is created.
- Search keeps default **Filmler** behavior and adds **Diziler** and **Tümü**. Movie and TV requests,
  paging and errors are independent; movie/TV cards route to their own detail activities.
- Unified Listem now merges `archive:*`, `tmdb:movie:<id>` and `tmdb:tv:<id>`. Series cards route to
  series detail; Archive/movie behavior and return focus/scroll are preserved. Episode progress rows
  are never converted into favorite cards.

## Verification (actual commands/results)

- Full unit suite: **739/739 PASS, 0 failures/errors/skips, 85 classes**. This preserves the previous
  720 tests and adds 19 Stage 7B regressions (series list/detail, search scopes, Listem/nav).
  Command: `:app:testDebugUnitTest` (offline wrapper).
- Normal release: **`:app:assembleRelease` PASS**; unsigned APK **8,277,084 bytes**.
  Debug APK **10,973,792 bytes**; no release/debug harness claimed.
- Real TMDb API verified without printing credentials: `/tv/popular` list, a real series detail,
  real season data including **season 0 Specials**, season 1 episode list and series search.
  TV and Pixel 8a screenshots are under `docs/evidence/phase7b-*`.
- TV acceptance: Diziler list, popular/trending modes, series detail and season/episode rows,
  D-pad focus, Back focus, scoped search and Listem series card. Pixel 8a: list, detail, Specials,
  season 1 episodes, disabled playback copy, favorite/Listem, series search and Tümü.
- Test-created series favorites were removed. TV `watch_history` row set matches the pre-7B backup
  exactly (7 rows, identical hash); phone Archive data remains intact. Existing Room v1 schema intact.

## Active restrictions / blockers

- **Developer-only:** Analyst/Tester/QA and PO remain suspended; no independent QA/PO decision.
- Stop after Stage 7B. Do **not** start 7C typed discovery/playback, create real episode playback,
  add a WEB provider/resolver, alter `PlaybackCandidate`/`WebDiscovery`, or migrate Room.
- No commit/push. Preserve user data, credentials, SDK/Gradle configuration and uncommitted work.
- `usesCleartextTraffic=true` remains OPEN and is not claimed fixed. `fullhdfilmizlesene.now` remains
  BLOCKED; production provider/resolver registries remain empty.
- Physical remote/TalkBack, live AES-128, tablet, full live provider playback and cleartext scoping
  remain NOT RUN. The observed TV network interruption recovered; no silent retry is claimed.
- Credentials remain in ignored `local.properties`; never print tokens, BuildConfig values, headers
  or credential-bearing URLs.

## Boundaries and next owner

- Stage 7C is the next implementation stage only after explicit instruction: typed WEB discovery and
  authorized resolved playback for TMDb series episodes. Until then the detail screen is
  metadata-only.
- Open validation details: `docs/VALIDATION_BACKLOG.md`; historical state:
  `docs/archive/CURRENT_STATE_PRE_7B-2026-11-16.md`; architecture: `docs/PROJECT_STRUCTURE.md`.

## Reading / maintenance

- `docs/CURRENT_STATE.md` ≤100 lines; `docs/VALIDATION_BACKLOG.md` ≤200 lines.
- `docs/archive/INDEX.md` indexes superseded evidence. Never overwrite Phase 1/2 snapshots.
- AGENTS.md/.codex/WORKFLOW.md apply; DeepSeek uses `.dsh/agent-adapters.md`.
