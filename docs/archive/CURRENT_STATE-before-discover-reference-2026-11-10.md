# Current operational state

Updated: 2026-11-10. Read this compact record first; historical detail is in `docs/archive/`.

## Checkpoint and active task

- HEAD **`74e4300`** (`feat: drop the section title search and widen the catalogue window`).
  DeepSeek's compact Home/source settings (`da4b57f`), posters/ambient background (`81d2c80`),
  genres (`55bc447`) and title-search removal/window expansion are committed.
- Latest task: Keşfet-only warm TV device review completed; focus/UI findings recorded, no code fixes.
  Earlier genre/poster UI, test cleanup and all existing uncommitted edits are preserved.
  The stale `c818749`/uncommitted checkpoint is preserved in the pre-cleanup snapshot.
- Preserve all worktree/index changes; no reset, automatic commit or push.

## Active restrictions

- **Developer-only:** Analyst/Tester/QA and PO are suspended; no independent rounds or PO verdict.
- Genre/poster UI APK is installed/open; latest user authorized Keşfet-only device review, completed.
  Other device matrices/live-provider/TMDB validation need instruction; no APK/build for this review.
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
- Filmler/Diziler: separate rounded genre pills (red selection/white focus), right translucent modal
  `Tüm türler` panel, per-section saved selection/focus and Back restoration. TV has six 2:3 posters
  per row, even gutters/row spacing, left-aligned captions and a 20 dp genre-to-grid margin.
  No bottom arrow/OK/help legend. Existing Home/MyList/search card defaults are preserved.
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

- Keşfet TV review matched installed SHA `29A95034…C6B2A37`: genre OK/Down/Up, modal Back/reset,
  Details Back and sampled row scrolling observed working via screenshots + uiautomator focus.
  Rail Right returned to a genre pill instead of prior card; touch→D-pad Down focused Ana Sayfa rail.
  Five-column short cards/repeated header, offscreen genres/selection, source-frame art and duplicate
  title need follow-up. More spinner/viewport observed; appended count not verified. No crash observed.
  Report and limits: `docs/archive/DISCOVER_DEVICE-2026-11-10.md`. Not independent QA/PO acceptance.
- Latest user-requested TV install includes genre/poster UI: assembleDebug PASS (20 s), install -r
  Success, cold launch ok (1334 ms), resumed on Television_720p_API_30 / emulator-5554. Data retained;
  no functional QA. Hash/commands: `docs/archive/TV_GENRE_INSTALL-2026-11-10.md`.
- Latest UI Developer checks **47/47 PASS**, zero failures/errors/skips (59 s): Genres 8, Sections 11,
  Showcase 14, PosterEnricher 6, VerifiedCatalogue 8. Two Developer corrections fixed actual 2:3
  measurement and recreated drawer timing/focus; assertions retained. Metadata cancellation now
  propagates without caching a false miss. No independent QA/PO or device evidence.
  Logs/XML: `.gradle/catalog-genres-20261110/correction2.log`, `correction2-results/`;
  exact command/correction history: `docs/archive/GENRE_POSTER_UI-2026-11-10.md`.
- Historical grid/compact Home counts and logs remain in their archives and the pre-UI snapshot;
  they are not current full-suite evidence.
- Compact Home native bitmap showed possible header clipping despite positive global geometry;
  caching was not established as the cause. Actual TV appearance is still unverified by this task.
- DeepSeek reports emulator-5554 clock drift of ~11.5 h caused TLS chain validation/NETWORK failures;
  emulator restart restored TMDB art/chips. This is a prior-session report, not a fresh live check here.
- Earlier test cleanup 54/54 PASS (baseline 54/45 failures), one Developer correction across 3 test
  files, no production edits: `docs/archive/REMAINING_TEST_CLEANUP-2026-11-10.md`.

## Pending / next owner

- Scoped recorded failures are closed by Developer evidence; full-suite/lint are not claimed.
- Next Keşfet work: focus recovery/rail return, compact header/pills and consistent poster layout;
  then investigate source artwork/duplicate identities. No fixes made in the device review.
- Later authorized TV checks: compact Home first fold, rail/Back/focus, posters/ambient background,
  new genre panel/selection/return focus, six-poster sizing/gaps, paging/Retry/expiry and cinematic
  Details. Current UI APK is installed/open; installation/launch is not functional acceptance.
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
