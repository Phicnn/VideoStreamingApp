# Current operational state

Updated: 2026-11-09. Read this compact record first; historical detail is in `docs/archive/`.

## Latest task — search field removal + device TMDB fix (2026-11-10)

- The "Başlıklarda ara" field is gone from Keşfet/Filmler/Diziler (layout and its focus/save wiring).
- Catalogue limits widened: `MAX_SHELF_ITEMS` 400, verification batch 20, Archive `MAX_PAGES` 20
  (400 candidates), playability evidence store 512 so wide windows are not silently dropped.
- **Device note:** TMDB posters and genre chips disappeared on `emulator-5554` because the emulator
  clock had drifted ~11.5 h behind; TLS then failed with `SSLHandshakeException: Chain validation
  failed` and the client reported `NETWORK`. Restarting the emulator resyncs the clock and TMDB works
  again; the app code needed no change. If posters fall back to source art, check `adb shell date`.
## Latest task — wider catalogue windows (2026-11-10)

- The verified window per source is now `MAX_SHELF_ITEMS = 400` (was 200) and the verification batch is
  20 (was 10), so a section fills twice as fast and can hold twice as many verified rows.
- The playability evidence store was raised with it (`MAX_RECORDS`/`DEFAULT_CAPACITY` 256 -> 512);
  otherwise the renderer silently dropped records above the old store cap.
- Archive paging cap was raised earlier to 20 pages x 20 rows = 400 candidates per source. Genres and
  posters still resolve in the background; the grid shows "Daha fazla yükleniyor..." while a batch runs.
- Targeted suites (Playability coordinator/evidence/store, VerifiedCatalogue, CatalogSections,
  CatalogShowcase, PosterEnricher) are green. `HomeSourceShelvesPlayabilityTest` and
  `HomeSourcesTest.pagesOutsideExistingProviderLimits...` fail independently of this change: the shelf
  UI was retired earlier and the latter needs an Android Uri runtime. No commit yet.
## Earlier this session — posters, glow, genres (2026-11-09)

- Poster order: TMDB first (title + year, or a single exact title match for saved rows), source artwork
  as fallback; `PosterEnricher` caches per process. The ambient background samples whatever artwork the
  card shows (alpha 0.72, two-layer 300 ms cross-fade, sections and My List included).
- Filmler/Diziler/Keşfet have TMDB genre chips (`Tümü`, genres, `Diğer`); the first batch covers 8 rows
  per source and a background job resolves the rest while refreshing the chips.

## Earlier this session — grid + source settings (2026-11-09)

- Grid: six large posters, verified paging, loading state, row spacing, "more" arrow, viewport
  preservation; Home D-pad enters rows at their first card and reaches "Tümünü gör" from the last card.
- Source settings: header wrench removed, rail "Kaynaklar" opens `SourceManagementActivity` (TV layout
  added, Back-first focus), footer keeps the legacy URL player, gear keeps app settings.
- Known red test: `ArchiveSourceManagementTest.homeIgnoresHistoryLoads...` reloads every source after a
  revision bump (existing catalogue reload logic).

## Checkpoint and worktree

- HEAD **`c818749`** (`feat: catalogue paging groundwork and a Codex handoff for the grid UX round`).
  Earlier `be074d8` checkpoint text was stale and is preserved in the pre-grid archive.
- Current grid implementation/tests and documentation/archive maintenance are **uncommitted**.
  Preserve all worktree/index changes; no reset, automatic commit or push.
- Earlier commits include `90ff59a` (Home/rail/progress) and `4c32b11` (Details source list).
  Their old device evidence does not validate this grid increment.

## Active restrictions

- **Developer-only:** Analyst/Tester/QA and PO are suspended; no independent rounds or PO verdict.
- Further APK/device tests or separate live-provider/TMDB validation need user instruction;
  latest requested TV build/install/open completed above. QA/PO remain suspended.
- **No commit/push** unless requested. TV is the device focus; phone and TalkBack are deferred.
- Credentials stay in ignored `local.properties`; never print/copy/commit values or generated
  BuildConfig/request headers/credential-bearing URLs. Preserve SDK configuration/user data.
- Use existing wrapper offline/no-daemon/max-workers2 and process-only Gradle/JVM2GiB settings.
  Run only affected checks; a host SDK/cache access issue gets one evidence-based retry.

## Implemented product / boundaries

- Home: continue, My List and verified Keşfet row; red watched-fraction bars. Registered source
  shelves/legacy entry buttons are not Home content. Source management remains in navigation.
- Keşfet/Filmler/Diziler share verified-only `VerifiedCatalogue`, local filters and explicit paging;
  provenance remains in `Row.source` although card text contains only the title. SERIES is not invented.
- TV navigation:64dp icon strip; LEFT boundary entry expands176dp labels; Settings pinned below.
  Touch/phone/tablet behaviour is not device-verified by this increment.
- Archive Details: cinematic real-cover/backdrop, expandable single synopsis, real genre chips;
  optional TMDB title/year-unique movie enrichment. No series/catalogue-wide TMDB, persistent TMDB
  metadata cache, identity migration or provider expansion. TMDB live validity remains NOT RUN.
- Details source row lists session carrying sources through `SourceIndex`; stronger playable text
  requires fresh enabled evidence. Multi-source real-title example remains NOT RUN.
- Player has anchored translucent native track menu/bottom controls. Choices survive restored
  Activity/process state; fresh cold start without saved state uses stream defaults.
- Settings holds About/source attribution; source management lists registered sources below its text.

## Pending / next owner

- Real TV/grid screenshots and remote flow after each logical step remain outstanding; latest APK
  is now installed/open for user testing. Build/install alone does not prove those checks.
- Broader Home/rail/progress tests still pending: `ArchiveProgressStoreTest`, continue-card fixtures,
  `CatalogSettingsNavigationTest`, `ArchiveMyListHomeTest` and player regressions for DeepSeek's batch.
  The current focused grid pass does not claim these or full-suite/lint coverage.
- Home Keşfet-row Tümünü gör action is not started. Real TMDB/media/multi-source/physical-device
  checks are listed in `docs/VALIDATION_BACKLOG.md`; do not reopen accepted C7 as a new blocker.
- C7 eight-check TV batch remains accepted for its 2026-11-05 artifact only; phone/wider PO out of scope.

## Reading / maintenance

- `docs/VALIDATION_BACKLOG.md`: open work and concise evidence pointers, target<=200 lines.
- `docs/PROJECT_STRUCTURE.md`: implemented architecture; V3 design remains a distinct target document.
- `docs/archive/INDEX.md`: dated history and pre-change snapshots; never overwrite Phase1/2 snapshots.
- Read AGENTS.md / .codex/WORKFLOW.md; DeepSeek also uses `.dsh/agent-adapters.md`.
- Replace superseded entries; archive detail before removing it. Keep this record<=100 lines.
