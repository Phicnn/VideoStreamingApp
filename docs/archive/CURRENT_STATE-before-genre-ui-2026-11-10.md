# Current operational state

Updated: 2026-11-10. Read this compact record first; historical detail is in `docs/archive/`.

## Checkpoint and active task

- HEAD **`74e4300`** (`feat: drop the section title search and widen the catalogue window`).
  DeepSeek's compact Home/source settings (`da4b57f`), posters/ambient background (`81d2c80`),
  genres (`55bc447`) and title-search removal/window expansion are committed.
- Worktree was clean before this task. Completed: three recorded test-failure areas investigated,
  obsolete fixtures corrected without production edits, operational notes reconciled.
  The stale `c818749`/uncommitted checkpoint is preserved in the pre-cleanup snapshot.
- Preserve all worktree/index changes; no reset, automatic commit or push.

## Active restrictions

- **Developer-only:** Analyst/Tester/QA and PO are suspended; no independent rounds or PO verdict.
- Latest user request explicitly authorized a new APK build/install and visible TV emulator open;
  completed on 2026-11-10. Further device test matrices/live-provider/TMDB checks need instruction.
- **No commit/push** unless requested. TV is the focus; phone and TalkBack are deferred.
- Credentials stay in ignored `local.properties`; never print/copy/commit values, generated
  BuildConfig, request headers or credential-bearing URLs. Preserve SDK configuration/user data.
- Existing wrapper offline/no-daemon/max-workers2, process-only JVM 2 GiB; affected checks only.
  Host SDK/cache access blockers get one evidence-based retry, not repeated setup changes.

## Implemented product / boundaries

- Home is compact **Continue → Keşfet → My List**, actual poster/fallback cards and watched-fraction
  bars. Home Keşfet **Tümünü gör is implemented**, with section navigation and Back/focus restoration.
  Registered-source shelves/legacy entry buttons are not Home content; source management is in the rail.
- Keşfet/Filmler/Diziler share verified-only `VerifiedCatalogue`; provenance stays in `Row.source`.
  Section title search was removed; common search remains a separate `SourceSearchActivity` destination.
  Movie genre chips (`Tümü`, available genres, `Diğer`) filter loaded rows; SERIES is not invented.
- Up to 10 sources, 400 candidates per source, verification batch 20, deadline 8 s; Archive paging
  maximum 20 × 20 rows, Tilvids 5 pages. Evidence store/memory caps are 512 records; disk cap 128 KiB.
- TMDB movie lookup enriches catalogue/My List posters and section genre chips as well as Archive
  Details. Dated matches use unique title/year; undated poster lookup requires one exact title match.
  Source artwork is the fallback; the focused poster drives the ambient background. First enrichment
  batch is 8 rows; genre completion continues in the background. Caches are in memory, not persistent.
  No series-specific TMDB matching, identity migration or new provider integration.
- TV rail: 64 dp icon strip; LEFT boundary entry expands 176 dp labels; Settings pinned below.
  Source rail entry opens `SourceManagementActivity`, with TV layout and Back-first focus.
- Archive Details: cinematic artwork/title/actions, expandable single synopsis, genre chips, progress
  and favourites. `SourceIndex` lists carrying sources; strong playable wording needs fresh enabled
  evidence. Real two-source title example remains NOT RUN.
- Player: bottom controls and anchored translucent track menu; choices survive restored Activity/process
  state, while cold start without saved state uses stream defaults. Real track switching remains open.
- Settings contains About/source attribution. No schema, dependency or SDK changes in this task.

## Latest evidence and limits

- Latest user-requested TV install: `:app:assembleDebug` PASS (12 s), `adb install -r` Success;
  FilmHub is resumed in visible `Television_720p_API_30` / `emulator-5554`. Existing data retained;
  no functional QA performed. Artifact/evidence: `docs/archive/TV_INSTALL-2026-11-10.md`.
- Historical grid Developer evidence: `docs/archive/CATALOGUE_GRID-2026-11-09.md` (final 32 checks,
  plus unchanged HomeSources 6 from a separate run; not full-suite evidence).
- Historical compact Home: progress-store baseline 17 PASS; final 44 PASS across six affected suites
  (`.gradle/home-compact-baseline.log`, `.gradle/home-compact-final.log`). Later fixture-only 14/1 runs
  repeat coverage. These runs predate DeepSeek's poster/genre/window changes.
- Compact Home native bitmap showed possible header clipping despite positive global geometry;
  caching was not established as the cause. Actual TV appearance is still unverified by this task.
- DeepSeek reports emulator-5554 clock drift of ~11.5 h caused TLS chain validation/NETWORK failures;
  emulator restart restored TMDB art/chips. This is a prior-session report, not a fresh live check here.
- Test cleanup **54/54 PASS**, zero failures/errors/skips; baseline 54 tests/45 failures. One Developer
  correction round across 3 test files: direct legacy-shelf harness (43), provider paging/Uri (6),
  registry revision/disabled-source/hidden-shelf assertions (5). No production changes.
  Evidence/command: `docs/archive/REMAINING_TEST_CLEANUP-2026-11-10.md`,
  `.gradle/remaining-tests-20261110/correction1.log` (57 s) and `correction1-results/TEST-*.xml`.

## Pending / next owner

- Scoped recorded failures are closed by Developer evidence; full-suite/lint are not claimed.
- Later authorized TV checks: compact Home first fold, rail/Back/focus, posters/ambient background,
  genres, paging/Retry/expiry and cinematic Details. No fresh device evidence from this cleanup.
- Settings navigation/player regressions for the later DeepSeek batch, live TMDB/media/multi-source
  checks and physical hardware remain open in `docs/VALIDATION_BACKLOG.md`.
- C7 eight-check TV batch remains accepted for its 2026-11-05 artifact only; do not reopen it as a
  current blocker. Phone/wider PO are out of scope.

## Reading / maintenance

- `docs/VALIDATION_BACKLOG.md`: open work and concise evidence pointers, target ≤200 lines.
- `docs/PROJECT_STRUCTURE.md`: implemented architecture; V3 target design stays separate.
- `docs/archive/INDEX.md`: dated evidence and pre-change snapshots; never overwrite Phase 1/2 snapshots.
- Read AGENTS.md / .codex/WORKFLOW.md; DeepSeek also uses `.dsh/agent-adapters.md`.
- Replace superseded entries after archiving; keep this record ≤100 lines.
