# Current operational state

Updated: 2026-11-10. Read this compact record first; history is in `docs/archive/`.

## Checkpoint and latest task

- Latest commits: Kaynaklar redesign + TV focus round `76afb52`, this documentation round (see `git log`);
  the Keşfet reference redesign, repaired suites and earlier source/poster/genre work are committed too.
- Latest task: Diziler Enter rail-focus fix. An explicit actual TV-rail target now takes priority over
  empty-content fallback in restoreFocus; empty Series no longer redirects menu ownership to Tümü.
  Targeted checks preserve176dp rail across load/resume; deliberate Right enters64dp content safely.
  User-requested TV build/install/open completed; functional device recheck and commit not performed.
- Earlier Kaynaklar implementation/device/docs and obsolete Blueprint removal are preserved in the pre-Series snapshot.
- Previous: Keşfet reference redesign (in-page type/genre filters) committed; history in `docs/archive/`.

## Active restrictions

- **Developer-only:** Analyst/Tester/QA and PO suspended. Root's earlier manual Keşfet review was
  user-authorized; it was not an independent Tester/PO gate.
- User subsequently requested APK installation: latest Keşfet redesign is installed/open on TV.
  Further functional device/live-provider/TMDB checks need instruction. Phone/TalkBack deferred.
- No commit/push unless requested. Preserve user data and SDK/project configuration.
- Credentials stay in ignored `local.properties`; never print/copy/commit values, generated BuildConfig,
  request headers or credential-bearing URLs.
- Existing wrapper offline/no-daemon/max-workers2, process-only JVM 2 GiB; affected checks only.
  Host SDK/cache blockers get one evidence-based retry; no toolchain/dependency upgrades.

## Implemented product / boundaries

- Home: compact Continue → Keşfet → My List, actual artwork/fallbacks and watched-fraction bars.
  Keşfet Tümünü gör is implemented with return focus; source shelves are not Home content.
- VerifiedCatalogue is shared across Keşfet/Filmler/Diziler; fresh enabled playability evidence gates
  rows and `Row.source` preserves provenance. No invented SERIES classification.
- Keşfet reference hierarchy: compact FilmHub/search, verified notice/title, Tümü/Filmler/Diziler
  selector, Tür seç, real-genre pills, İçerikler/kind·genre summary and grid. Filtreyi temizle was removed.
  Type changes stay in Keşfet; each Tümü resets only its own type or genre filter. Section state retains filters/card;
  search uses the existing common route. All-genres overflow is pinned; quick choices fit the viewport.
- Keşfet/Filmler/Diziler use six TV 2:3 posters, equal gutters and left captions. Keşfet alone uses
  short-TV chrome at height≤600dp and explicit18sp caption line height so a full first row fits with
  More. Touch target defaults and other pages' sizing are preserved. No bottom keyboard-help legend.
- Movie/Series genre pills retain red selection/white focus and right translucent modal panel;
  selections/dialog focus survive recreation. Keşfet rail Right now restores the selected card in
  targeted tests; current runtime recheck pending. Home/MyList/search adapter defaults unchanged.
- Limits: 10 sources, 400 candidates/source, verification batches20/deadline8s; Archive20×20 rows,
  Tilvids5 pages; evidence/memory stores512 records, disk128KiB. Paging/TTL/Retry remain bounded.
- Optional TMDB movie lookup enriches catalogue/MyList covers/genre chips and Archive Details.
  Unique dated title/year or one exact undated title; source art fallback. First batch8, background
  genre completion; memory-only caches, no series-specific lookup/identity migration/new provider.
  Cancellation propagates without caching a false missing match.
- TV rail64/176dp, pinned Settings; source management remains separate. Archive Details retains
  cinematic artwork/actions/expandable synopsis, progress/favourites and evidence-based source text.
  Real two-source title example remains NOT RUN.
- Kaynaklar retains registry/analysis/enable/remove, cards/menu/add/details; TV directions and dialog
  Back restore focus. Source status does not claim verified playback. See PROJECT_STRUCTURE.
- Player retains bottom controls/anchored native tracks and restored choices; real track switching
  remains open. Settings contains About/source credits. No schema/dependency/SDK changes.

## Latest evidence and limits

- Latest Developer checks **30/30 PASS**, zero failures/errors/skips,51s: RailFocus4, Sections12,
  Showcase14. Right-key tests model Android's unhandled focus traversal after real dispatch returns
  false; no device proof claimed. One test-harness correction, no independent QA/PO.
  Evidence/command: `docs/archive/SERIES_RAIL_FOCUS-2026-11-10.md`,
  `.gradle/series-rail-focus-20261110/final-results/`. Fix APK installed; functional device recheck pending.
- Earlier DeepSeek record:54/54 and108/108 across nine catalogue suites, including the decor-focus
  assertion correction. Prior counts/commands: pre-Series snapshot and
  `docs/archive/DISCOVER_REFERENCE_UI-2026-11-10.md`; not a fresh full-suite/QA/PO result.
- Earlier Keşfet-only warm TV review used APK `29A95034…C6B2A37`: genre/panel/Details Back and sampled
  scrolling worked. Rail return/mixed-input focus, old header/cards/genre overflow, artwork and duplicate
  title findings: `docs/archive/DISCOVER_DEVICE-2026-11-10.md`. This predates the redesign.
- Latest APK `0A30969B…CD444C1` includes the rail fix: assemble15s, install-r Success,
  cold launch1532ms/data retained; CatalogHomeActivity resumed. This is install/open evidence,
  not functional acceptance: `docs/archive/TV_SERIES_RAIL_INSTALL-2026-11-10.md`.
- Previous genre UI47 checks/two corrections: `docs/archive/GENRE_POSTER_UI-2026-11-10.md`.
  Earlier three-class cleanup54/54: `docs/archive/REMAINING_TEST_CLEANUP-2026-11-10.md`.
  These are separate scopes/runs, not summed new tests or full-suite evidence.
- Compact Home native bitmap/global geometry discrepancy needs real TV comparison; history is in
  pre-redesign snapshots. DeepSeek's earlier clock/TLS incident is prior-session evidence only.

## Pending / next owner

- Recheck Diziler rail Enter/Right on the newly installed TV APK after device-test authorization;
  current fix has targeted unit evidence only. Kaynaklar deletion-focus device fallback, >3-source
  scroll stress, phone/tablet/rotation/touch and TalkBack checks remain unexecuted/deferred.
- New Keşfet device comparison at actual213dpi: reference hierarchy, first full row, type/
  genre/search, pinned overflow and card/rail/Details/recreation focus. No new runtime acceptance.
- Mixed touch→D-pad Ana Sayfa focus remains open. Source-frame artwork/late-poster refresh and repeated
  title identities remain uninvestigated; do not merge by title alone or claim TMDB/live validation.
- More spinner/viewport were observed earlier; actual appended count, full-catalogue remote path,
  cold/error/offline/Retry/TTL/exhaustion and physical remote remain NOT RUN.
- Other pages' device checks, player regressions, live TMDB/media/multi-source, full-suite/lint and
  physical hardware remain open in VALIDATION_BACKLOG. C7 acceptance is only its2026-11-05 artifact.

## Reading / maintenance

- `docs/VALIDATION_BACKLOG.md`: open work/evidence pointers, ≤200 lines.
- `docs/PROJECT_STRUCTURE.md`: implemented architecture; V3 target design remains separate.
- `docs/archive/INDEX.md`: dated evidence/snapshots; never overwrite Phase1/2 snapshots.
- AGENTS.md/.codex/WORKFLOW.md apply; DeepSeek also uses `.dsh/agent-adapters.md`.
- Archive detail before replacing superseded entries; keep this record≤100 lines.
