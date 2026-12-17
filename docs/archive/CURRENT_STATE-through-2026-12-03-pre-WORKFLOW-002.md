# Current operational state

Updated: 2026-12-03. Read this record first; history is in `docs/archive/`.

## DATA-SAFETY-001 — user data protection policy (2026-12-03, mandatory)

- Do **not** uninstall BESWatch, run Clear Data/Clear Storage, or wipe the AVD.
- Do **not** change the Application ID or signing configuration. Install Debug APKs over the
  existing application only.
- If a signature mismatch or install failure occurs, **STOP and report it**; never uninstall,
  clear data, reset, or repair user data automatically.
- Preserve the current **64 uncommitted worktree entries**. No `git reset`, `git clean`, `git stash`
  or bulk rollback.
- The Pixel AVD's old source records are unknown. Do not start that emulator or modify its data
  without explicit user approval. Current TV profile source stores were observed empty/missing in
  SOURCE-003; this is recorded as data loss, not permission to recreate records.
- Keep the Stremio integration. Do not start CloudStream runtime development.
- This task made no source/APK/test/device change; last APK remains
  `8B8FA2CAAF84F84E77F0D292FB3D25A891DCD038B7A7B515D629CA4396C59B03`; HEAD `3aceff4`;
  commit/push unchanged. RAPID DEVELOPMENT MODE continues.

## DIRECT-PLAY-007 â€” product decision: native playback (2026-12-03)

- **BESWatch is not a web browser.** Normal flow is BESWatch Home â†’ TMDb/source detail â†’
  season/episode where applicable â†’ **native BESWatch player**. Site home/menu/series/episode
  browsing, virtual cursor and TV web keyboard are suspended from the normal flow.
- Authorized-media playback verified on TV `emulator-5554`: Internet Archive public-domain
  **The General (1926)** direct HTTPS MP4 â†’ existing `VideoPlayerActivity` (Media3/ExoPlayer);
  real film frame plus advancing time **0:11 / 78:52**. App left on the native player.
  This is a **temporary direct-URL development step**, not the TMDb-detail E2E flow.
- Why direct URL: the TV registry currently exposes **0 sources**, so TMDbâ†’source playback is
  **BLOCKED/NOT RUN**; no source was invented and no provider access control was bypassed.
  The direct-media URL is explicitly authorized Archive content; the native URL handoff bypasses
  only the Archive host classifier, not authorization.
- Debug APK **13,367,405 B**, SHA-256
  `188C0611487ECFE4BF0249ED97A3CA45165E70C8FB7E32514BD97EB2EDD526C3`, installed on the TV.
  HEAD `3aceff4`; uncommitted worktree preserved; no commit. **RAPID DEVELOPMENT MODE**:
  full suite, lint, Release, QA/PO and new automated tests are suspended/NOT RUN.
- Open suspicion: old-session information may have been lost/reset in the UI/source registry;
  this is recorded as an open validation item, not silently repaired.

## STREMIO-001 — native add-on integration (2026-12-03)

- Implemented `data/stremio/StremioAddonStore`, `StremioClient`, `StremioIdentityMapper`,
  `StremioPlaybackResolver`, `StremioCandidateProvider`, `StremioPlaybackSupport`.
- `PlaybackCandidateProviders.production()` now returns the Stremio provider and the resolver is
  registered through `StremioPlaybackSupport`; movie Play and series-episode Play have real
  production hooks into `PlaybackSessionStore` + `ArchivePlayerActivity.resolvedIntent()`.
- `StremioAddonsActivity` is reachable from the existing Sources toolbar; add/edit/enable/disable/
  remove, manifest validation, HTTPS-only and direct MP4/HLS only. No auto-install, no torrent,
  no DRM/access bypass, no WebView.
- TV `emulator-5554`: empty add-on screen reached and left open; no manifest supplied and no
  authorized test add-on requested, so real manifest/stream/resolve/first-frame is
  **BLOCKED/NOT RUN**, not PASS. User manifest URL is required for E2E.
- Debug APK **13,376,505 B**, SHA-256
  `280F7BFCB4157B4518E55B06173D596E4F35FA7868C65D119E6F0F0C17834132`; installed over the
  existing app. HEAD `3aceff4`; 63 uncommitted worktree entries; no commit. RAPID DEVELOPMENT
  MODE: full suite/lint/Release/QA/PO/new tests are suspended/NOT RUN.

## STREMIO-003 — resources, subtitles and filters (2026-12-03)

- Manifest parser now accepts string **and object** resources and stores independent capabilities:
  stream, catalog, meta, subtitles; add-ons are no longer rejected merely for lacking stream.
  `hasStream/hasSubtitles/hasCatalog/hasMeta/hasAnime` drive the new All/Film/Series/Anime/
  Subtitles filters in `StremioAddonsActivity`; add/edit/remove/enable/disable retained.
- `StremioClient` supports `/subtitles/{type}/{id}.json`; selected stream candidates carry a
  subtitle endpoint. `StremioPlaybackResolver` attaches `ResolvedSubtitleTrack` entries (5 s
  bounded, non-fatal), Turkish first; `ArchivePlayerActivity` maps SRT/VTT/ASS MIME into the
  existing Media3 subtitle configurations/track panel, leaving legacy `subtitles`, embedded tracks
  and Wyzie behavior intact. Anime is capability/display only; no TMDb↔Kitsu/AniList auto-matching.
- TV `emulator-5554`: APK installed with `install -r` (no uninstall/clear/wipe); add-on screen with
  filters and empty state verified. No add-on was auto-installed; official OpenSubtitles v3 was not
  added. Real subtitles-only manifest acceptance, subtitle download/selection/first frame and stream
  E2E remain **BLOCKED/NOT RUN** — no approved manifest. Data-Safety-001 remains active; Pixel AVD
  untouched.
- Debug APK **13,380,841 B**, SHA-256
  `8711ADF1A1B7226FB8ACBA34F503D4D7AEE75DFE1CEF57D57C8274FB2A519382`; HEAD `3aceff4`;
  65 uncommitted worktree entries; no commit. RAPID: tests/QA/lint/Release suspended.

## SOURCE-003 — source data and CloudStream decision (2026-12-03, read-only)

- TV profile `com.yourname.app`: `firstInstallTime=2026-12-03 06:30:16`, user 0 only, same
  applicationId and no alternate package/data area. `source_registry.xml` is valid but contains
  `{"entries":[]}`; `site_source_registry.xml` and `film_source_registry.xml` are absent; only
  URL history remains. FullHD/Diziyou/FilmDozu profiles still exist in `WebProviders.kt`, but their
  records are **not present** in the current TV profile. This is not a UI filter: the store bytes
  themselves are empty/missing. The exact uninstall/AVD-reset cause is not provable from retained
  logs; it is recorded as actual data loss in this profile. A separate Pixel AVD exists but was not
  booted or inspected; its data must not be assumed. No user data was modified.
- CloudStream `.cs3` compatibility is **not feasible** with Kotlin 1.9.22/compileSdk34 without the
  CloudStream library/plugin-runtime and likely Kotlin/Gradle/SDK upgrades: `PluginManager.kt`
  relies on DEX `PathClassLoader`, `BasePlugin`/`APIHolder` and an upstream library ABI; dynamic
  third-party code execution, GPLv3 obligations and sandboxing are unresolved. A **static adapter**
  for a trusted provider with documented HTTP endpoints is possible via the existing
  `PlaybackResolver`/`ResolvedPlayback`/Media3 path, but that is not CloudStream extension
  compatibility. Stremio and a future static adapter can share the same resolver; no authorized
  source is currently available. Do not auto-restore or fabricate source records; user action is
  required. Old-session/source-loss suspicion remains open.

## STREMIO-002.1 — authorized add-on research (2026-12-03, read-only)

- No BESWatch code/APK changed. Researched Stremio’s official add-on index/protocol and public
  add-on repositories for: HTTPS manifest, movie/series + IMDb id, stream resource, direct HTTPS
  MP4/HLS, Media3 compatibility, and no web UI.
- **No eligible authorized add-on found.** Official **Public Domain Movies** has `tt` ids and a
  stream resource, but its streams are torrents (`infoHash`, no direct URL), so it is outside the
  direct-MP4/HLS/no-torrent scope. Official **WatchHub** is protected and returns no usable direct
  streams to unauthorized clients; **Cinemeta** is metadata-only. The public-domain foreign add-on
  is undeployed (404) and uses custom `pdfm_` ids rather than TMDb/IMDb, so it is technically
  incompatible. Community “direct HTTP” movie add-ons found in the public list are unauthorized
  scrapers; they are not recommended and no manifest is supplied.
- Consequence: real authorized add-on → TMDb detail → source picker → native Media3 E2E remains
  **BLOCKED**; no fake manifest/stream or example media was used. Previous APK remains
  `8B8FA2CAAF84F84E77F0D292FB3D25A891DCD038B7A7B515D629CA4396C59B03`; no new APK.
- Old-session/source-loss suspicion remains open; RAPID DEVELOPMENT MODE remains active.

## STREMIO-002 — multi-source engine and selection (2026-12-03)

- Added `StremioMultiSourceEngine`: all enabled add-ons with `stream` resource, matching type and
  `tt` idPrefixes are queried in bounded parallel (4), per-add-on 7 s and global 15 s; failures are
  isolated; identical normalized stream URLs are deduplicated; movie/series-episode identities stay
  separate. Direct HTTPS MP4/HLS only.
- `StremioCandidateProvider.candidatesFor()` creates one candidate per direct source;
  `StremioPlaybackResolver` resolves a selected direct candidate without re-fetch; `StremioPlaybackSupport`
  creates the existing `PlaybackSessionStore` session and launches `ArchivePlayerActivity`.
- Movie Play/Continue/Restart and series episode Play run async discovery: one source plays directly,
  multiple open `StremioSourcePickerDialog` (black/red BESWatch style, add-on/source/quality/mime/
  description, D-pad/OK/Back); zero shows a no-source note. No WebView/torrent/DRM/new player.
- TV `emulator-5554`: installed; add-on manager empty screen reached and left open. No authorized
  manifest supplied → real multi-add-on discovery/selection/playback is **BLOCKED/NOT RUN**, not PASS.
- Debug APK **13,377,773 B**, SHA-256
  `8B8FA2CAAF84F84E77F0D292FB3D25A891DCD038B7A7B515D629CA4396C59B03`; HEAD `3aceff4`;
  64 uncommitted worktree entries; no commit. RAPID DEVELOPMENT MODE: tests/QA/lint/Release suspended.

## ARCH-009 — Stream Goat architecture assessment (2026-12-03, read-only)

Inspected `github.com/sherazi5110/stream-goat` at `03d6cef` outside BESWatch; no BESWatch code/deps changed.

1. **Source management:** `.cs3` extensions are downloaded from repository JSON with SHA-256
   (`Repositories.kt`), loaded as DEX with `PathClassLoader`/`BasePlugin` and registered through
   `APIHolder` (`PluginManager.kt`). `Engine.kt` exposes provider home/search/load/loadLinks,
   streams `LinkEvent` with per-provider timeout, 20-minute cache and ranking. Stremio add-ons are
   wrapped as `MainAPI` (`Stremio.kt:StremioApi`), using `/meta`, `/stream` and `/subtitles`.
2. **Stremio in BESWatch:** feasible and the lowest-risk first step. TMDb already carries
   `imdbId` (`TmdbMovie.kt:22`, `TmdbSeriesModels.kt:107`); map `tt…` to
   `/stream/movie/tt….json` or series `tt…:S:E`. Accept only direct HTTP MP4/HLS; skip magnet/torrent.
3. **CloudStream API:** technically possible, not minimal. Needs a separate DEX plugin runtime,
   `APIHolder`/`BasePlugin`/`MainAPI`/`ExtractorLink` ABI, upstream `cs-library`, Kotlin 2.x/Java 11/
   compileSdk 36 compatibility, sandboxing and GPL review. Do not put it in the first increment.
4. **Media3:** keep it. BES `PlaybackModels.ResolvedPlayback` already carries headers/subtitles/
   allowedHosts; `ArchivePlayerActivity.launchResolvedPlayer()` builds a `MediaItem` with
   `PolicyDataSourceFactory` and subtitles, so a resolver adapter can feed it unchanged.
5. **Native without web UI:** yes, via `PlaybackResolver` + typed `PlaybackSubject`; no WebView,
   cursor or site menus in the normal flow.
6. **Minimal new pieces:** `StremioAddonStore`, `StremioClient` (manifest/stream/subtitles),
   `StremioIdentityMapper` (TMDb→IMDb), `StremioPlaybackResolver : PlaybackResolver`; register in
   `PlaybackResolverRegistry`; optional loopback proxy only for headers/HLS rewriting.
7. **Upgrades:** not mandatory for Stremio direct-stream support (BES Kotlin 1.9.22, AGP 8.2.2,
   compileSdk 34, Media3 1.2.1). CloudStream runtime would require the newer stack.
8. **GPL-3.0:** Stream Goat and CloudStream library are GPLv3. Copying/porting their code creates a
   derivative distribution obligation (source/license/notice); do not copy. Reimplement the public
   Stremio protocol independently and obtain legal review before distribution.
9. **Recommended architecture:** keep TMDb + `PlaybackSubject`/`PlaybackSessionStore` + Media3;
   add only the Stremio store/client/identity/resolver adapter; defer CloudStream runtime.

## Checkpoint

- **UI 01â€“06:** `6e860f9`. **UI 07 + UI 07.1:** `d0b0264`.
- **Data safety (BUL-06 + BUL-04):** `3251393`. **BUL-07:** `e48228d`. **BUL-01:** `26521a3`.
- **BUL-02:** `79f83fa`. **BUL-03:** `20abd55`. **BUL-05:** `4174b16`.
- **BUL-16:** `93bc3a9`. **S0 label fix:** `c8baa07`. **UI 08 B+:** `41fed9b`. **Parti 1+2:** `4e6a9e2`; **Parti 3:** `d0c1b36`; **Parti 4:** `857ed2d`; **Parti 5:** `9a81dcb` (PO accepted 2026-11-24); **Parti 6:** `8198ff6` (PO accepted 2026-11-25).
- **Parti 1+2 done (`4e6a9e2`):** QA-06/13/08 + QA-10 by DeepSeek; QA-001/002 3/3 each, device TV720p+Pixel PASS,
  root targeted **21/21 + 22/22** verified, full **900/900**, lint **0/295**; Vestel NOT RUN. Evidence `.gradle/beswatch-parti1/` + `parti2/`.
  Other suspensions, UI 08.4, lint cleanup, unrelated refactoring barred; `opencode.json` not restored.

## UI 07 / 07.1

- Film detail keeps poster/backdrop/TMDb metadata, primary Play/Continue, secondary restart/list actions and
  the separate **Kaynaklarda Ara** / **KaynaklarÄ± YÃ¶net** buttons.
- TV flow remains **Kaynaklarda Ara â†’ Kaynak SeÃ§ â†’ Bu Kaynaktan Ä°zle â†’ WebPlaybackActivity**;
  `TvSourcePickerDialog` is TV-only via `Configuration.UI_MODE_TYPE_TELEVISION`. Phone/tablet keep the
  technical search dialog. Sources persist by `tmdbId:providerId`; no Room schema or migration.
- TV may attempt a validated film-matched source; mobile still requires `playbackUserConfirmed`.
  Discovery/playback does not set confirmation flags, and page opening is not playback proof.
- Advanced `FilmSourcesActivity` remains. UI 01â€“07.1 layouts and playback/resume/favourites are unchanged.

## UI 08 B+ â€” Series detail

- One TMDb-backed view for all devices. Wide layouts place seasons beside episodes; narrow layouts use a
  swipeable season strip. First episode activation starts discovery; playback still needs the existing
  eligible route, with source status separate from confirmation.
- UI 08.3 adds a decor/root focus fallback for D-pad action focus; `nextPlayerResult...` reaches first
  play, Next Episode and the second session's own 37.000 ms position. The structural 720p geometry test
  passes; the old Robolectric viewport assertion is not reopened. Focused **20/20**, full **883/883**;
  Debug/Release/AndroidTest **PASS**; lint **0 errors, 295 warnings**; TV 720p and Pixel 8a **PASS**;
  prior 1080p/tablet-width simulation **PASS**. Dedicated tablet, physical TV/remote, real video/audio/
  subtitles, live Next Episode/resume: **NOT RUN**. This is a development checkpoint, not acceptance.

## Source data safety â€” BUL-06 / BUL-04

- BUL-06: every film/site write uses strict `readForWrite()`. Malformed/oversized/unsupported/duplicate
  data and wrong preference types fail without overwriting, repairing or resetting the original document.
- BUL-04: `DISCOVERED` TV sources need a matching enabled `SiteSource.providerId`; disabled/deleted
  providers are excluded and rechecked before playback. Missing/corrupt site data fails open; a valid
  registry without the provider is removal/disable. `MANUAL` rows bypass site state.
- Re-enabling restores the same link; FilmSource rows, flags and user data are not deleted.

## BUL-07 â€” Episode titles

- `EpisodeTitleFormatter` builds `Series Â· S1E2` titles and cleans only exact known legacy mojibake
  separators. Turkish text, episode names and the existing non-zero-padded numbering are preserved.
- Old Room rows are not deleted/migrated/rewritten. `Lost Ollie Ã‚Â· S1E1` remains intact and renders on
  Home as a clean `Lost Ollie Â· S1E2` latest card.
- The separate S0 label mojibake is fixed below; `EpisodeTitleFormatter` is unchanged.

## S0 special season label

- `seasonLabel` maps only the exact TMDb S0 mojibake to `Ã–zel GÃ¶sterim` (season 0 only; `c8baa07`); the
  English `Specials` base remains for UI 08 design consideration. Verification detail: handoff Â§20.

## Historical cleanup

- BUL-01/02/03 dead-code cleanup is recorded in handoff Â§Â§15â€“17 and `docs/archive/`.

## BUL-05 â€” Duplicate WEB sources

- `UnifiedSourcesActivity.render()` hides only a legacy `SourceRegistryStore` WEB row equivalent to a
  `SiteSourceStore` card. This is display-only: both stores/rows/metadata are preserved; no migration,
  merge, rewrite or automatic repair.
- Equivalence is conservative: HTTPS, allowed host, default port, exact normalized path and no
  query/fragment. Different hosts, paths, queries or separate site provider/source IDs remain separate;
  site-site rows are not collapsed.
- The site card is canonical for name, categories, enabled, details, menu, edit, toggle, delete and check.
  Filters/counters run after dedupe. Hidden legacy data is untouched; deleting the site can reveal it,
  without an automatic loop. BUL-04/BUL-06/BUL-07 and store formats are unchanged.

## BUL-16 â€” AppCompat tint lint

- Five `android:tint`â†’`app:tint` fixes in UI 05/06 layouts (`93bc3a9`); historical 0 errors/287 warnings,
  current lint is 0 errors/295 warnings (not cleaned). Detail: handoff Â§19.

## Verification

- Latest full suite **931/931**; lint **0/295**; campaign device TV720p+Pixel **PASS** with real FullHD video on
  emulator; live Next Episode/resume, tablet, physical TV, instrumentation **NOT RUN**.

## Remaining work / limits

- Physical TV QA campaign (QA-01â€“13) CLOSED 2026-11-24: 12/13 resolved, PO-accepted and committed
  (`4e6a9e2`, `857ed2d`, `9a81dcb`, `d0c1b36`); decisions, retest roots, evidence and residues:
  `docs/archive/PHYSICAL_TV_QA-2026-11-24.md`.
- Parti 6 done (`8198ff6`, PO accepted 2026-11-25): phone `catalogSeriesShortcut` removed (nav map
  null-safe; TV ray unchanged; `tmdb_series_title` kept); QA-009 PASS with **Ã‡ELÄ°ÅžKÄ°** â€” prompt expected a
  standalone list launch; actual pre-existing behavior is in-shell `TMDB_SERIES` navigation (confirmed at
  HEAD; real contract pinned); root targeted **55/55**, full **931/931**, lint **0/295**; device TV+Pixel
  PASS; tablet NOT RUN. Evidence `.gradle/beswatch-parti6/`; PROJECT_STRUCTURE Â§4/Â§10 corrected.
- Open: QA-07 subtitle verification leg (BLOCKED last attempt); QA-05 ERROR live (unit-covered);
  UI 08.4; tablet + physical TV QA; 295 lint warnings; BUL-05 follow-ups; `TmdbSeriesListActivity`
  orphan (production-unreachable, pre-existing) â€” keep-or-remove decision pending.

## Reading

- Historical state: `docs/archive/`; handoff: `docs/CODEX_HANDOFF.md` and `.dsh/agent-adapters.md`.
- Backlog/architecture: `docs/VALIDATION_BACKLOG.md`, `docs/PROJECT_STRUCTURE.md`.
