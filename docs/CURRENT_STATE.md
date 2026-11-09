# Current operational state

Updated: 2026-11-09. Read this compact record first; historical detail is in `docs/archive/`.

## Latest task — TMDB genre chips (2026-11-09)

- Filmler/Diziler (and Keşfet) show a horizontal chip row under the filters: `Tümü`, the TMDB genres
  found for the loaded rows (Korku, Dram, Komedi, …) and `Diğer` for rows whose genre is not resolved
  yet. Selecting a chip filters the grid; the active chip uses the red accent and the section change
  resets it.
- `TmdbLookup` now carries `genreIds`; the first batch fills genres for 8 rows per source and a
  background job resolves the rest of the loaded rows, refreshing the chips every six lookups (and
  re-filtering only when `Diğer` is active). Labels live in `TmdbGenres` (Turkish).
- Tests: PosterEnricher 5 + catalogue suites -> 43/43 green. Device: chips grow while the background
  pass runs (Müzik appeared later), Dram and Müzik filters verified on `emulator-5554`. No commit yet.
## Latest task — TMDB-first posters + vivid ambient glow (2026-11-09)

- Poster order is now **TMDB first, source artwork second**: `PosterEnricher` matches a title (and year
  when the provider reports a date) and falls back to the Archive/M3U artwork when TMDB has no poster.
  Rows without a year (My List, continue) use a single exact title match instead of guessing.
- Wired into the home/Keşfet/Filmler/Diziler loaders, the continue thumbnails and My List. The lookup is
  cached per process (`PosterEnricher`), capped at 8 titles per source batch.
- `HomeSourceItem` now carries the provider date; Archive rows fill it.
- The ambient glow samples whichever artwork the card finally shows, so TMDB posters also drive the
  colour. Strength was raised to alpha 0.72 with a saturation boost; sections and My List got the same
  layer. Continue-card placeholders are never sampled (B/W posters must not tint the background).
- Tests: `PosterEnricherTest` 5, `PosterGlowTest` 5, `PosterGlowDrawableTest` 1, plus the catalogue,
  My List and continue suites -> 94/94 green across 12 classes. Device: TMDB posters visible on Home,
  continue and My List on `emulator-5554`.
- Known red test unchanged: `ArchiveSourceManagementTest.homeIgnoresHistoryLoads...` (existing
  catalogue reload logic). No commit yet at the time of writing.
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
