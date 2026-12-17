# BESWatch development handoff

Updated2026-12-17. Repository AndroidVideoStreamingApp, branch app/filmhub-new-architecture.
Read [CURRENT_STATE](CURRENT_STATE.md), [workstation transfer](WORKSTATION_TRANSFER_2026-12-17.md) and [evidence manifest](TRANSFER_EVIDENCE_MANIFEST_2026-12-17.md) first. They supersede historical status statements in the retained sections below.

**EART-SEC-001 independent targeted QA/focused security review PASS; pending live source/device validation. ANIME-EPISODE-ARTWORK-001 OPEN.** Developer82 final-class passes across two runs; independent82 combined plus15 legacy in a separate invocation; QA1/corrections0. Three obsolete identity fixtures remain historical FAIL. No fresh validation of all accumulated work.

The five accepted Anime packages (unified series, artwork, single-hop expansion, detail UI, multi-hop) remain scoped CLOSED. ADUI-B1 and relation B-1 preserved. PUBLIC_PROVIDER v1 now consumes admitted meta.videos[].thumbnail through EpisodeArtworkPolicy → shared ArchiveThumbnailLoader → artwork-only DNS/socket/TLS wrapper; no manual CDN allowlist, five checked cross-origin redirects, no credential forwarding, versioned offline public-IP policy, bounded shared decoder/cache and generation-bound holder publication. See CURRENT_STATE for exact limits/provenance and transfer record for changed paths.

Owner temporarily assigned this Codex App session documentation/transfer orchestration only, with local stage/commit permission. No new agents/DeepSeek/QA/development/device/network work; no permanent WORKFLOW-003 change. PO suspended. production() null, playback packages BLOCKED; SEC/UI/data/signing/Room contracts unchanged. Next action on replacement computer requires Owner authorization for bounded live artwork source validation, followed by targeted TV validation, then scoped closure assessment; do not repeat completed QA without concrete cause.

All prior handoff content is retained below as architecture/history; its earlier planned/not-started/current statements are historical. Full pre-transfer top section is in [snapshot archive](archive/WORKSTATION-TRANSFER-PRECHECKPOINT-2026-12-17.md).

## 1. Architecture

- Single Android application module `:app`, Kotlin + XML layouts + ViewBinding.
- JDK 17; `minSdk 24`; `compileSdk`/`targetSdk 34`.
- No new module is required for normal UI changes.
- Package namespace: `com.beswatch.app`.
- Production application id: `com.yourname.app`.

Main layers:

- `data/catalog`: content identity, source registry, home shelves.
- `data/web`: WEB provider profiles, WEB site sources, FilmSource validation/catalog.
- `data/discovery`: FullHD and Diziyou discovery adapters, typed discovery coordinator.
- `data/library`: TMDb movie/series progress, canonical keys, series resume.
- `data/playback`: playback subjects, host/security, session/page token models.
- `data/archive`: Archive/M3U catalog and local archive progress.
- `player`: Media3/ExoPlayer controls and track preferences.
- `ui/catalog`: Home, Filmler, Diziler, Keşfet, unified source entry points.
- `ui/tmdb`: TMDb search/list/movie/series detail screens.
- `ui/archive`: Archive catalogue, details, My List, direct player.
- `ui/UnifiedSourcesActivity`: production-facing “Kaynaklar” screen.
- `ui/web/WebPlaybackActivity`: production WebView player for approved provider pages.

## 2. Playback paths

### Media3 / ExoPlayer

- Used by `ArchivePlayerActivity` for direct/archive/M3U playback.
- Controls: Play/Pause, ±10 s seek, Back, audio/subtitle/quality menus where the media exposes them.
- Progress is saved only after confirmed playback; no synthetic progress.
- Production player remains the existing Media3 path; no new decoder or playback engine was added.

### WebView

- Used for approved WEB provider pages (FullHD embed and Diziyou).
- `WebPlaybackActivity` accepts only a validated page token/URL from `FilmSourceStore` or a reviewed
  provider profile. `exported=false`; arbitrary external URLs are rejected.
- On Android TV only, a stored discovered source may be attempted without prior manual
  confirmation when the film match, provider URL and `WEBVIEW_EMBED` support validate. The
  `EXTRA_ALLOW_UNCONFIRMED` path is ignored outside television UI mode; mobile still requires
  `playbackUserConfirmed`. This does not mark either confirmation flag as true.
- The provider iframe `src`/`data-src` is read only from the parent DOM; cross-origin frames are not
  inspected for media URLs.
- Play/Pause, ±10 s seek, Back and provider audio cleanup are supported.
- D-pad center toggles playback; left/right seek; Back saves the final observed position.

## 3. Providers

### FullHD Filmizlesene

- `WebProviders.FULLHD`
- Page hosts: `www.fullhdfilmizlesene.now`, `fullhdfilmizlesene.now`
- Page path: `/film/`
- Player host: `rapidvid.org`
- Discovery: `fullhd-autocomplete`
- Category: film.
- Validated source is stored by `FilmSourceStore`. Phone/tablet production Play remains enabled only
  for user-confirmed sources. Android TV may attempt a discovered, film-matched source without the
  manual confirmation gate (UI 07.1); confirmation flags are never synthesized.
- FullHD real film playback and 23:17 resume are part of the reported baseline.

### Diziyou

- `WebProviders.DIZIYOU`
- Page hosts: `www.diziyou.one`, `diziyou.one`
- Page path prefix: `/`
- Player hosts: same host, player path prefix `/player/`
- Player selector: `#diziyouPlayer`
- Discovery: `diziyou-html-search`
- Category: **TV series only** (`ContentCategory.TV_SERIES`).
- Episode path patterns are validated against the exact season/episode number. Search results and
  `/player/<id>.html` pages are separate URL types (`playerPathPrefix`).
- Production playback uses the real Diziyou HLS/HTML5 page; no cross-origin access bypass and no
  hidden token/cookie extraction.

### FilmDozu

- Profile remains registered (`FILMDOZU`), but the provider is currently **FAIL/disabled** from the
  accepted baseline. Do not use it as a working reference.
- No new WEB provider was added.

## 4. Unified Kaynaklar screen

- `ui/UnifiedSourcesActivity` is the single production-facing source management screen.
- It merges:
  - legacy registered sources from `SourceRegistryStore` (M3U, Archive, local/direct),
  - WEB site sources from `SiteSourceStore`.
- Storage remains separate; the screen is a presentation/management layer, not a single database.
- Add-source flow detects the technical type from URL/content; the user is not asked to choose a
  technical source type.
- Filters: Tümü, Filmler, Diziler, Videolar, Etkin, Devre Dışı.
- Categories are modeled by `ContentCategory`: `MOVIE`, `TV_SERIES`, `VIDEO`.
- User-facing Film / Dizi / Video categories are deliberately separate from the technical playback
  format.
- Source data, favourites and user URLs must be preserved.

## 5. Progress and continue watching

### Keys / Room

- Room database version remains **v1**; no migration was added.
- `WatchHistoryEntity` columns remain:
  `id`, `title`, `posterUrl`, `currentPosition`, `seasonIndex`, `episodeIndex`, `isFavorite`.
- Canonical TMDb keys:
  - movie: `tmdb:movie:<id>`
  - series episode: `tmdb:tv:<id>:sXXeYY` (minimum 2-digit padding)
- `TmdbLibraryStore` owns movie/episode progress and favourites.
- `SeriesResumeStore` records the last-opened episode separately from verified position.
- `ArchiveProgressStore` remains the archive/M3U progress path.

### Home “İzlemeye Devam Et”

- `CatalogHomeActivity` combines:
  - `continuingMovies`,
  - `continuingEpisodes`,
  - legacy/source cards.
- Episode cards are reduced to one per series by `SeriesContinuePicker`:
  - last-opened episode from `SeriesResumeStore` wins,
  - otherwise highest season/episode is a deterministic fallback.
- The continue rail uses three-across card sizing so a movie card and a series card can both be
  visible.
- Home card carries series id + season + episode + verified position into
  `TmdbSeriesDetailsActivity`; the detail screen selects that episode and starts playback at the
  verified position.
- TMDb metadata failure does not hide the card: stored title/poster (or the normal placeholder) is
  used. No synthetic metadata is created.
- Movie `Yıldızlararası · 23:17` continue card is a required regression.
- FullHD film progress and Diziyou episode progress are isolated by their own keys.

## 6. Next episode

- `data/library/EpisodeNavigation` computes previous/next season/episode boundaries.
- `WebPlaybackActivity` exposes a native, D-pad-reachable **Sonraki Bölüm** button.
- Result handoff:
  - `WebPlaybackActivity.RESULT_NAV = "web.playback.nav"`
  - `NAV_NEXT = "next"`
- `TmdbSeriesDetailsActivity` receives the result, resolves the exact next episode, discovers its
  own page, and starts it. It never reuses the previous episode URL.
- Current episode position is saved before leaving.
- Target episode uses its own saved progress when available; otherwise starts at zero.
- Last-episode and real multi-season boundary remain open tests.

## 7. Subtitles

- Provider player pages expose public `trUrl` / `enUrl` VTT URLs.
- `ui/web/WebVttParser` parses WebVTT cues (BOM tolerated, malformed timings skipped).
- `WebPlaybackActivity` validates:
  - `https`,
  - host `storage.diziyou.one`,
  - path `/subtitles/...`,
  - `.vtt` suffix.
- A native overlay shows the active cue by matching the player's current time.
- Native **Altyazı** button cycles `Türkçe → English → Kapalı`.
- Provider video.js text tracks are disabled while the native overlay is in control to avoid
  duplicate subtitles.
- HTML5 `video.textTracks` has been observed empty while video.js exposes remote tracks; the native
  overlay is therefore the reliable render path.
- English provider VTT emits a video.js/Chrome parsing warning (files carry a UTF-8 BOM); the
  BESWatch parser strips the BOM and loads the cues. This is not an app-side parser failure.
- Audio-language and quality menus remain provider-only and are **UNSUPPORTED** in the BESWatch
  native controls.

## 8. Debug / Release

- Production classes are in `app/src/main`.
- Debug-only probes/harnesses live in `app/src/debug` and are excluded from Release:
  - `DiziyouProbeActivity`
  - `ControlledSubtitleActivity`
  - other controlled/probe activities.
- `app/src/debug/AndroidManifest.xml` only adds debug activities.
- Release dex must contain zero debug harness classes.
- Release is currently unsigned; signing keys must never be committed.

## 9. Build and test commands

Run from the repository root with the project JDK/Gradle wrapper:

```powershell
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:lintDebug
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:assembleRelease
.\gradlew.bat :app:assembleDebugAndroidTest
```

Useful focused checks:

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests "com.beswatch.app.ui.web.WebVttParserTest"
.\gradlew.bat :app:testDebugUnitTest --tests "com.beswatch.app.data.library.SeriesContinuePickerTest"
```

Do not assume a new dependency or SDK upgrade is allowed. Preserve the existing Gradle/AGP setup.

## 10. Playback baseline at `bbc55a7`

These results precede UI 01–06. UI verification is listed separately below.

- Unit tests: **838/838 PASS**.
- Debug build: **PASS**.
- Release build: **PASS** (unsigned).
- Lint: **0 errors, 316 warnings**.
- AndroidTest APK: compiled.
- FullHD real movie playback and resume: **PASS**.
- Diziyou real episode playback and resume: **PASS**.
- Episode 1 → Episode 2 transition: **PASS**.
- Turkish/English subtitle visibility: **PASS**.
- Home movie/series continue: **PASS**.
- TV emulator final install: **PASS**.
- Physical Android TV: **NOT RUN** (no physical device test has been performed).
- Pixel 8a final-code install: **NOT RUN**; an earlier baseline install passed.

Known evidence is under `docs/evidence/phase5b10.1-*`, `phase5b10-*`, and
`docs/evidence/phase5b9-diziyou-*`. `docs/CURRENT_STATE.md` is the compact operational source of
truth; historical snapshots are in `docs/archive/`.

## 11. Known technical gaps / risks

- English provider VTT warning is provider/video.js side; visible rendering passes.
- Controlled VTT harness uses a local audio/media timeline, not a local video file.
- Automatic next episode and real last-episode/season-boundary transition are not verified.
- Archive playback smoke is open; M3U has prior PASS.
- Audio-language/quality native controls are unsupported.
- Release signing, physical remote/TalkBack and QA/PO are open.
- Data-safety verification: focused **38/38 PASS** (FilmSourceStore 10, SiteSourceStore 10,
  TmdbMovieDetailsActivity 18); full unit suite **882/882 PASS**; Debug **PASS**. Release and
  AndroidTest were not re-run for the data-safety checkpoint.
- BUL-01 verification: focused **17/17 PASS**; full unit suite **867/867 PASS** after removing 21
  tests that belonged only to the obsolete SourceManagementActivity. Debug **PASS**, Release
  **PASS** (unsigned), AndroidTest compile **PASS**. TV 720p source management and Pixel 8a
  screen/form/touch/Back **PASS**. Five TV sources remained intact; tablet/instrumentation NOT RUN.
- BUL-02 verification: focused **31/31 PASS**; full unit suite remains **867/867 PASS** with no
  tests removed; Debug **PASS**, Release **PASS** (unsigned), AndroidTest compile **PASS**. TV 720p
  and Pixel 8a series/season/episode selection **PASS**; real playback/Next Episode/live resume,
  tablet and physical TV are **NOT RUN**. The four deleted files had no remaining Kotlin/XML/test/
  navigation reference.
- BUL-03 verification: focused catalog/Home **90/90 PASS**; full unit suite **867/867 PASS**; Debug
  **PASS**, Release **PASS** (unsigned), AndroidTest compile **PASS**. TV 720p and Pixel 8a Home/
  Keşfet/Filmler/Diziler/Listem, film/series detail and Back **PASS**. Six dead XMLs, 3 strings,
  8 dimension entries and the unused `CatalogNavigationItem.Television` child style were removed
  (176 lines); parent style and active catalog resources remain.
- BUL-03 lint: **FAIL** with the same 5 UI 05/06 `UseAppTint` errors and 287 warnings; no new
  BUL-03 error. `catalog_detail_metadata` remains an unused-resource warning outside the requested
  set. Real playback/Next Episode/live resume, tablet, physical TV and instrumentation are NOT RUN.
- BUL-05 verification: focused **16/16 PASS** (Unified 10, deduplicator 6); full **877/877 PASS**;
  Debug **PASS**, Release **PASS** (unsigned), AndroidTest compile **PASS**. TV 720p and Pixel 8a
  source-management basics **PASS**; the real device five-source data had no duplicate pair. The
  duplicate scenario is covered by isolated Robolectric stores. Real playback/Next Episode/live
  resume, tablet, physical TV and instrumentation are **NOT RUN**. Lint was not rerun for BUL-05.
- BUL-05 display policy: SiteSourceStore is canonical when a legacy `SourceRegistryStore` WEB row
  matches by HTTPS/allowed host/default port/exact path with no query/fragment. Different paths,
  queries, hosts or separate site IDs remain separate; filters/counts are after dedupe. Hidden
  legacy data is never migrated, rewritten or deleted, and deleting the site can reveal it again.
- Retain `Series`, `Season` and `Episode` in `data/model/MediaModels.kt`: `Series` is used by
  `ExoPlayerManager` and the model types remain live. Retain `EpisodeNavigation`,
  `EpisodeTitleFormatter`, `ItemTmdbEpisodeBinding` and `TmdbSeriesDetailsActivity`.
- Season-label mojibake was fixed separately after BUL-16; see §20. The formatter and navigation
  remain unchanged.
- BUL-07 verification: focused **57/57 PASS**, full unit suite **888/888 PASS** at its checkpoint,
  Debug **PASS**. TV 720p Home showed `Lost Ollie · S1E2`; the old device Room row
  `Lost Ollie Â· S1E1` was preserved. Real video/audio, Next Episode and live resume were **NOT RUN**.
- The title formatter must not use a broad strip of `Â`/`Ã`/`·`. It only recognizes exact known
  legacy separators plus a valid `S<number>E<number>` marker. The separate S0 display label is fixed
  by normalizing only the exact TMDb mojibake value; see §20.
- TV 720p data-safety smoke: active FullHD enabled Play/Continue, disabling it disabled both,
  re-enabling restored both; site was restored to enabled afterwards. UI 07.1 selector still opened.
- Lint is **PASS after BUL-16: 0 errors, 287 warnings**. The historical BUL-03 run had the 5
  `UseAppTint` errors in `activity_tmdb_search.xml` and `dialog_unified_source_edit.xml`; those were
  fixed. Do not report the remaining warnings as errors or bulk-clean them.
- S0 label fix verification: focused **20/20 PASS**, full **878/878 PASS**; Debug/Release/AndroidTest
  **PASS**; lint **PASS — 0 errors, 287 warnings**; TV 720p and Pixel 8a **PASS**. Real playback,
  Next Episode, live resume, tablet, physical TV/1080p/4K and instrumentation: **NOT RUN**.
- Data-safety NOT RUN: physical Android TV/remote, 1080p/4K, dedicated tablet AVD, real video/audio
  proof, playback-failure/alternate-source retry, live disabled/deleted provider end-to-end,
  provider change while the selector is open, corrupt-site device run, mobile device regression,
  Diziyou/Next Episode live regression, Archive smoke and independent Tester/PO.
- BUL-07 NOT RUN: real video/audio playback, Next Episode and live resume, plus mobile/tablet,
  physical TV and 1080p/4K verification. Old buggy rows are not rewritten in bulk.
- BUL-01 NOT RUN: instrumentation execution, tablet AVD, physical TV/1080p/4K. The removed activity
  must not be re-declared or linked from new code.
- BUL-02 NOT RUN: real video/audio playback, Next Episode, live resume, tablet AVD, physical
  TV/1080p/4K and instrumentation execution. The active episode selector was not rewritten.
- BUL-03 NOT RUN: real playback, Next Episode, live resume, tablet AVD, physical TV/1080p/4K and
  instrumentation execution. `catalog_detail_metadata` remains an unused-resource warning.
- BUL-05 NOT RUN: real duplicate-store device verification, real playback, Next Episode, live
  resume, tablet AVD, physical TV/1080p/4K and instrumentation execution.
- `Room v1` and all existing user data must remain untouched.
- Do not introduce a new WEB provider, decoder, torrent stack or playback engine.

## 12. UI checkpoint and next scope

- UI 01–06 shipped at checkpoint `6e860f9`: shared TV rail, Home shelves in Continue / Keşfet /
  Filmler / Diziler / Listem order, server-side TMDb filters, attribution, shared search and the
  unified source screen. Earlier focused evidence remains in the UI 01–06 records and local
  `.gradle` artifacts.
- **UI 07 shipped** in the current local checkpoint: simplified film detail, priority Continue
  action, compact secondary/source actions, removed redundant “Film Kaynakları” heading, preserved
  poster/backdrop/metadata, D-pad focus and phone responsive layout. Playback/favourites/progress
  code was not rewritten.
- **UI 07.1 shipped** in the same local checkpoint:
  - TV-only `TvSourcePickerDialog`; selection flow
    **Kaynaklarda Ara → Kaynak Seç → Bu Kaynaktan İzle → mevcut WebPlaybackActivity**.
  - One/multiple/no-source states; source name, short URL, `WEB` type, film-match status and
    “playback not tried” status; D-pad selection and focus restoration.
  - Detection is `Configuration.UI_MODE_TYPE_TELEVISION`, not screen width. Phone/tablet retain the
    existing technical search dialog and responsive film detail.
  - `FilmSourceStore` stores the discovered candidate by `tmdbId:providerId`; no Room schema or
    migration changed. Next visit can use Play/Continue without re-discovery.
  - TV permits a validated film-matched source attempt without the manual confirmation gate;
    `playbackUserConfirmed`/`playbackTechnicallyConfirmed` are not synthesized. Page opening is not
    proof of successful video playback.
  - Advanced `FilmSourcesActivity` test/verify/edit/delete operations remain available.
- Verification for the UI checkpoint: UI 07.1 focused **16/16 PASS**, Debug/Release **PASS**
  (Release unsigned), AndroidTest compile **PASS**, TV 720p and Pixel 8a **PASS**. Later checkpoints
  supersede the counts: data safety **38/38 focused, 882/882 full**; BUL-07 **57/57 focused, 888/888
  full**; BUL-01 **17/17 focused, 867/867 full**; BUL-02 **31/31 focused, 867/867 full**; BUL-03
  **90/90 focused, 867/867 full**; BUL-05 **16/16 focused, 877/877 full**; S0 **20/20 focused,
  878/878 full**; UI 08 B+ **20/20 focused, 883/883 full**. Debug passes; see §11. Lint is
  **PASS: 0 errors, 295 warnings** at UI 08 B+; see §22.
  Evidence: `docs/evidence/ui07-*.png`, `docs/evidence/ui071-*.png` and `.gradle/beswatch-ui08/validation.md`.
- BUL-07 completed after data safety; see §14. BUL-01 completed after BUL-07; see §15. BUL-02
  completed after BUL-01; see §16. BUL-03 completed after BUL-02; see §17. BUL-05 completed after
  BUL-03; see §18. BUL-16 completed after BUL-05; see §19. S0 completed after BUL-16; see §20.
  UI 08 B+ completed after S0; see §22. Next work: UI 08.4 live playback, only when requested.

## 13. Source data safety — BUL-06 / BUL-04

- **BUL-06 fail-closed writes:** `read()` retains tolerant display behavior, but all writes use
  `readForWrite()` with strict document decoding. Malformed JSON, unsupported version,
  document/entry limits, invalid/duplicate rows and wrong preference types return `Result.failure`
  before `write()`. Original bytes remain; there is no reset, repair or silent success.
- BUL-06 explicitly covers film `upsert`, `upsertDiscovered`, `delete`,
  `markPlaybackUserConfirmed`, `seedLegacy`; and site `upsert`, `delete`, `setEnabled`,
  `setCategories`. Valid empty stores/documents still allow writes.
- **BUL-04 provider eligibility:** `FilmSource.providerId` maps to `SiteSource.providerId`; no host
  or title guessing. A discovered film source requires a matching enabled site row. Disabled or
  deleted providers are excluded from `tvSourcesFor`/`playableSource` and rechecked in
  `openFilmSource()` immediately before playback.
- A missing site document means fresh install/legacy and fails open. An unreadable/corrupt/wrong-type
  site registry also fails open and is not evidence of deletion. A valid empty document, or a valid
  document with no matching provider row, means removal/disable.
- `origin=MANUAL` bypasses site eligibility; `origin=DISCOVERED` follows it. `seedLegacy` creates
  MANUAL rows. Site state is read-only for film rows: no flags are changed and re-enabling restores
  availability. FilmSource rows are never deleted because a site is disabled/deleted.
- Verification: focused **38/38 PASS**, full **882/882 PASS**, Debug **PASS**. TV 720p active →
  disabled → re-enabled Play/Continue transitioned as expected; UI 07.1 selector still opened.
- Open risks: valid-registry/no-row may block an imported DISCOVERED legacy row; corrupt registry
  fails open so disabled sites cannot be enforced until repaired; modal-open provider-change race
  has a code guard but was not live-tested; real video/audio and mobile-device runs are NOT RUN.
- Room v1, UI 01–07.1 layouts, WebPlayback, resume/favourites, provider flags and applicationId must
  remain unchanged by further work.

## 14. Episode titles — BUL-07

- `EpisodeTitleFormatter` is the single formatter for new episode titles and compatibility cleanup:
  `format(seriesTitle, season, episode, episodeName?)`, `baseTitle(storedTitle)` and
  `continueTitle(storedTitle, season, episode)`.
- New titles use the existing `Series · S1E2` format, preserve Turkish/Unicode and optional episode
  names, and keep the existing non-zero-padded season/episode numbering. Empty episode names do not
  add a trailing separator.
- Historical Room rows are not deleted, migrated or bulk-rewritten. `baseTitle` only removes a
  suffix when an exact known legacy mojibake separator (or the normal `·`) precedes a valid
  `S<number>E<number>` marker. It must not strip arbitrary `Â`, `Ã` or Turkish characters.
- `WebPlaybackActivity.progressTitle()` and `CatalogHomeActivity` both use the formatter; the old
  broad `[·ÂÃ]` regexes are removed. Existing records such as `Lost Ollie Â· S1E1` remain intact and
  render as `Lost Ollie · S1E1`/`Lost Ollie · S1E2` on the Home path.
- Tests: `EpisodeTitleFormatterTest` 5, `TmdbSeriesLibraryStoreTest` 6, `TmdbSeriesDetailsActivityTest`
  14, `TmdbHomeRailsTest` 32; focused **57/57**, full **888/888**, Debug **PASS**. TV 720p Home title
  PASS; real playback/Next Episode/live resume NOT RUN.
- Open: the separate season-label mojibake comparison in `TmdbSeriesDetailsActivity` remains; other
  unknown legacy mojibake variants are intentionally not guessed.

## 15. Source management cleanup — BUL-01

- Removed `SourceManagementActivity`, the `SourceRegistryAdapter` class, both
  `activity_source_management.xml` variants, `dialog_source_add.xml` and
  `SourceManagementActivityTest` (21 tests). The manifest declaration was removed.
- Active source management is `UnifiedSourcesActivity`. `FilmSourcesActivity` remains the separate
  debug film-source tool; `SourceHealthText`, stores, analyzers and the live dialogs/item layout
  remain. No production or user-data write path was changed.
- `SourceCardText` was still used by `UnifiedSourcesActivity` from the old adapter file. It was moved
  unchanged to `ui/SourceCardText.kt`; this is a live dependency, not dead code.
- Only 73 verified-orphan resource entries were removed (22 old form/filter strings, 20 legacy
  `registry_*` strings, 1 color, 30 dimension entries). Live `source_management_*` names were not
  renamed; `item_source_registry.xml` and all live modal/layout resources remain.
- Verification: focused **17/17**, full **867/867** (888 − 21 obsolete tests), Debug PASS, Release
  PASS (unsigned), AndroidTest compile PASS. TV 720p: five sources intact, filters/menu/details/form/
  M3U/Archive/Back/D-pad PASS. Pixel 8a screen/form/touch/Back PASS. Tablet/instrumentation NOT RUN.
- Do not re-add the removed activity or add a new source-management implementation. Keep
  `applicationId`, Room v1, BUL-04/BUL-06/BUL-07 behavior and the active UI 06 screen intact.

## 16. Episode bottom sheet cleanup — BUL-02

- Deleted `ui/bottomsheet/EpisodeBottomSheet.kt`, `ui/adapter/EpisodeAdapter.kt`,
  `layout/layout_episode_bottom_sheet.xml` and `layout/item_episode.xml` (**149 lines**). The only
  references were inside this four-file cluster; no manifest, Kotlin, XML, navigation, ViewBinding,
  reflection, debug/release or test reference remained.
- Active series detail remains `TmdbSeriesDetailsActivity` with `ItemTmdbEpisodeBinding`, season
  switching, episode rows, D-pad selection, source discovery and Back. `EpisodeNavigation`,
  `EpisodeTitleFormatter`, `TmdbLibraryStore`, `SeriesResumeStore`, Diziyou discovery,
  WebPlaybackActivity, ArchivePlayerActivity, Media3, subtitles, Next Episode and resume are kept.
- `Series`, `Season` and `Episode` in `data/model/MediaModels.kt` are live: `Series` is used by
  `ExoPlayerManager`, and the nested models are required by it. Do not delete or rename them as part
  of an episode-sheet cleanup.
- Verification: focused **31/31 PASS**, full **867/867 PASS**, Debug **PASS**, Release **PASS**
  (unsigned), AndroidTest compile **PASS**. TV 720p and Pixel 8a season/episode selection and Back
  PASS; Home continue card `Lost Ollie · S1E2` PASS. No test was removed.
- NOT RUN: real video/audio playback, Next Episode, live resume, tablet AVD, physical TV/1080p/4K
  and instrumentation execution. The active selector was not rewritten.
- Open separately: the S0 season-label mojibake comparison still shows `Özel Gösterim`; do not fold
  that fix into an unrelated episode-sheet change.

## 17. Catalog detail resource cleanup — BUL-03

- Removed four `activity_catalog_details.xml` variants, `layout/item_catalog.xml` and
  `drawable/catalog_series_art.xml`. No Kotlin/ViewBinding/manifest/navigation/test/dynamic reference
  remained; all were self-contained dead XML resources.
- Removed `catalog_back`, `catalog_unavailable`, `catalog_detail_notice`; eight
  `catalog_detail_art_width/height` entries across the four values variants; and the unused child style
  `CatalogNavigationItem.Television`. Total **176 lines** removed; no test removed.
- Preserve the parent `CatalogNavigationItem` style (used by active `activity_catalog_home.xml`), all
  live `catalog_*`/`filmhub_*` resources, Home/Keşfet/Filmler/Diziler/Listem, poster grids and TV nav.
- Verification: focused catalog/Home **90/90 PASS**, full **867/867 PASS**, Debug PASS, Release PASS
  (unsigned), AndroidTest compile PASS. TV 720p and Pixel 8a Home/sections/film/series detail/Back
  PASS. Its historical lint run had the same 5 UI 05/06 `UseAppTint` errors and 287 warnings; BUL-16
  later cleared the errors. `catalog_detail_metadata` is an unresolved unused-resource warning
  outside this scope.
- NOT RUN: real playback, Next Episode, live resume, tablet AVD, physical TV/1080p/4K and
  instrumentation execution. Do not remove the parent style or active catalog resources in follow-up.

## 18. Duplicate WEB sources — BUL-05

- `UnifiedSourcesActivity.render()` applies `LegacyWebSourceDeduplicator.withoutSiteDuplicates` to the
  legacy rows only. `SourceRegistryStore` and `SiteSourceStore` remain separate and untouched; no
  migration, merge, rewrite or auto-repair exists.
- Matching is conservative and display-only: HTTPS, an allowed host, default port, exact normalized
  path and no query/fragment. Different hosts/paths/queries and separate site provider/source IDs stay
  separate; site-site rows are never collapsed.
- The SiteSourceStore card is canonical for name, categories, enabled, details, menu, edit, toggle,
  delete and connection check. Hidden legacy metadata is not copied or mutated. Filters/counts run
  after dedupe. Deleting the site can reveal the preserved legacy card; no automatic loop.
- Verification: `UnifiedSourcesActivityTest` 10 and `LegacyWebSourceDeduplicatorTest` 6 = focused
  **16/16 PASS**; full **877/877 PASS**; Debug **PASS**, Release **PASS** (unsigned), AndroidTest
  compile **PASS**; TV 720p/Pixel 8a basic source management **PASS**. The real TV data had five
  distinct sources and no duplicate pair; duplicate behavior is covered by isolated Robolectric data.
- NOT RUN: real duplicate-store device verification, real playback, Next Episode, live resume, tablet,
  physical TV/1080p/4K and instrumentation. BUL-04/BUL-06/BUL-07 and store formats are unchanged.

## 19. AppCompat tint lint — BUL-16

- Replaced five `android:tint` attributes with `app:tint`: four in `activity_tmdb_search.xml`
  (`tmdbSearchBack`, search field icon, clear button, empty-state icon) and one in
  `dialog_unified_source_edit.xml` (close button). Added the required `xmlns:app` namespace to the
  dialog. No view types, drawables, colors, state-lists, `src`/`srcCompat` or hierarchy changed;
  no `tools:ignore` or suppression was used.
- `lintDebug` is **PASS: 0 errors, 287 warnings**. Remaining warnings are intentionally not cleaned.
  Full unit suite **877/877 PASS**; Debug PASS, Release PASS (unsigned), AndroidTest compile PASS.
  TV 720p and Pixel 8a search/source-form regressions PASS.
- NOT RUN: tablet AVD, physical TV/1080p/4K, real network search/playback and instrumentation.
  BUL-04/BUL-06/BUL-07, source data, Room v1 and applicationId are unchanged.

## 20. S0 special season label

- `TmdbSeriesDetailsActivity.seasonLabel` previously compared against a doubly-encoded literal that
  never matched TMDb's `"\u00C3\u2013zel G\u00C3\u00B6sterim"` (UTF-8 mojibake of `Özel Gösterim`).
  It now maps only that exact value, only for season number 0, to `"\u00D6zel G\u00F6sterim"`.
- The Mentalist renders `S0 | Specials | Özel Gösterim | 2`; S1/S2 labels, order and episode lists are
  unchanged. The English `Specials` base is retained; UI 08 may evaluate localized wording separately.
- Verification: focused **20/20 PASS** (`TmdbSeriesDetailsActivityTest` 15, `EpisodeTitleFormatterTest`
  5); full **878/878 PASS**; Debug **PASS**, Release **PASS** (unsigned), AndroidTest compile
  **PASS**; lint **PASS — 0 errors, 287 warnings**; TV 720p and Pixel 8a S0/S1/S2 regressions **PASS**.
- NOT RUN: real video/audio, Next Episode, live resume, tablet AVD, physical TV/1080p/4K and
  instrumentation. `EpisodeTitleFormatter`, `EpisodeNavigation`, resume keys, Room v1,
  `applicationId` and source stores are unchanged. BUL-04/BUL-06/BUL-07 protections and UI 08 B+ are
  preserved; see §22.

## 22. UI 08 B+ — responsive series detail

- One TMDb-backed detail for TV, phone and tablet. Wide layouts put the season pane beside full-width
  episode rows; narrow layouts use a horizontal season strip. The approved B+ hero, poster/backdrop,
  red selected season, white focus frame and resume action were retained; UI 07 film detail was not
  touched.
- UI 08.3 fixes D-pad action focus by falling back from `Activity.currentFocus` to
  `window.decorView.findFocus()` / root `findFocus()` when Robolectric or the window does not report
  the child focus. On-device current focus remains the first choice. The complete Test A flow now
  reaches play, Next Episode and the second episode's own 37.000 ms position.
  `tvPlacesEpisodeRowsBesideFullWidthSeasonControlsWithResumePresent` covers the structural 720p
  geometry; the old Robolectric viewport assertion is intentionally not reopened.
- Verification: UI 08 focused **20/20 PASS**, full **883/883 PASS**; Debug **PASS**, Release **PASS**
  (unsigned), AndroidTest compile **PASS**; lint **PASS — 0 errors, 295 warnings**; TV 720p and Pixel
  8a basic navigation **PASS**; prior 1080p TV and tablet-width simulation **PASS**. Dedicated tablet
  AVD, physical Android TV/remote, real video/audio/subtitles, live Next Episode and live resume:
  **NOT RUN**. This is a development checkpoint, not final acceptance.
- Preserved: UI 01–07.1, BUL-04/BUL-06 source safety, BUL-07 `EpisodeTitleFormatter`, S0 label fix,
  WebView/Media3 paths, Room v1, `applicationId` and user data. Tester/PO suspended.

## 23. Safe working rules

- Keep `applicationId=com.yourname.app`.
- Do not delete Room data or user progress.
- Preserve FullHD, Diziyou, M3U, source registries, favourites and the unified source screen.
- Do not commit build outputs, caches, `local.properties`, keystores, API keys or secrets.
- Work on the existing branch. Commit or push only when explicitly requested.
- `opencode.json` was removed as unused; no active build/script/CI/startup dependency was found.
  Do not restore it. Historical archive notes are not active configuration.
- Do not bypass `readForWrite()` or convert its failures into empty-list writes.
- Preserve the BUL-04 rule: MANUAL rows bypass site eligibility; DISCOVERED rows require a valid
  enabled provider, but unreadable site data fails open rather than mass-disabling candidates.
- Do not reintroduce broad episode-title stripping; use `EpisodeTitleFormatter`.
- If a check is not actually run, report **NOT RUN**, not PASS.
