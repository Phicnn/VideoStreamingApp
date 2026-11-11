# Current operational state

Updated: 2026-11-11. Read this compact record first; history is in `docs/archive/`.

## Checkpoint and latest task

- Continue now includes enabled Tilvids UUIDs and unique M3U `tvg-id` entries for seekable VOD.
  Playback re-resolves the current address. Turkish-only Wyzie adds explicit M3U film/episode IDs to
  Archive Details/Continue in debug. The local proxy retains secrets and upstream signed URLs.
- The source Continue and M3U subtitle APK is installed/open on the API 30 TV emulator. Listem rail
  entry retains focus/176dp, Home Tümünü gör enters content, and an interaction epoch guards async focus.
- Prior checkpoint and historical Keşfet/Kaynaklar notes are indexed in `docs/archive/INDEX.md`.

## Active restrictions

- **Developer-only:** Analyst/Tester/QA and PO suspended. Root's earlier manual Keşfet review was
  user-authorized; it was not an independent Tester/PO gate.
- User requested APK installation: latest debug build is installed/open on TV.
  Further functional device/live-provider/TMDB checks need instruction. Phone/TalkBack deferred.
- No commit/push unless requested. Preserve user data and SDK/project configuration.
- Credentials stay in ignored `local.properties`; never print/copy/commit values, generated BuildConfig,
  request headers or credential-bearing URLs.
- Existing wrapper offline/no-daemon/max-workers2, process-only JVM 2 GiB; affected checks only.
  Host SDK/cache blockers get one evidence-based retry; no toolchain/dependency upgrades.

## Implemented product / boundaries

- Home: compact Continue → Keşfet → My List, actual artwork/fallbacks and watched-fraction bars.
  Keşfet Tümünü gör is implemented with return focus; source shelves are not Home content.
- Embedded Listem separates rail/content entry and guards deferred focus against later user movement.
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

- Source Continue: proxy 6/6 and final affected Android classes 47/47. Initial nine classes 102/122;
  one fixture corrected, the other 19 reproduced on `432dc76` (same methods/types). XML in
  `.gradle/source-resume-evidence/`. Prior Wyzie evidence: `docs/archive/WYZIE_INITIAL-2026-11-11.md`.
- Latest Developer checks **37/37 PASS**, zero failures/errors/skips,1m22s,first run: RailFocus11,
  Sections12, Showcase14. Right tests retain the modeled native unhandled traversal; no device proof.
  Evidence/command: `docs/archive/MYLIST_RAIL_FOCUS-2026-11-10.md`,
  `.gradle/mylist-rail-focus-20261110/final-results/`. QA/PO suspended; no correction round.
  Earlier Series30/30/install record remains in `docs/archive/SERIES_RAIL_FOCUS-2026-11-10.md`.
- Earlier DeepSeek record:54/54 and108/108 with decor-focus correction; prior counts/commands: pre-Series snapshot and
  `docs/archive/DISCOVER_REFERENCE_UI-2026-11-10.md`; not a fresh full-suite/QA/PO result.
- Earlier Keşfet-only warm TV review used APK `29A95034…C6B2A37`: genre/panel/Details Back and sampled
  scrolling worked. Rail return/mixed-input focus, old header/cards/genre overflow, artwork and duplicate
  title findings: `docs/archive/DISCOVER_DEVICE-2026-11-10.md`. This predates the redesign.
- TV APK `7844D2F3…26EFA63B` assembled in 24s, `install -r` succeeded, cold launch 1636ms.
  Local proxy restarted with the updated episode route. Build log `.gradle/tv-source-resume-install-20261111-build.log`.
  Earlier install/network evidence: `docs/archive/WYZIE_INITIAL-2026-11-11.md`.
- Previous genre UI47 checks/two corrections: `docs/archive/GENRE_POSTER_UI-2026-11-10.md`.
  Earlier three-class cleanup54/54: `docs/archive/REMAINING_TEST_CLEANUP-2026-11-10.md`.
- Compact Home native bitmap/global geometry discrepancy needs real TV comparison; history is in
  pre-redesign snapshots. DeepSeek's earlier clock/TLS incident is prior-session evidence only.

## Pending / next owner

- TV: verify Tilvids/M3U Continue, Archive parity and Turkish subtitle selection on the installed APK.
- Recheck Listem and Diziler Enter/Right on TV after device-test authorization;
  current focus fix has targeted unit evidence. Kaynaklar deletion-focus device fallback, >3-source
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
- AGENTS.md/.codex/WORKFLOW.md apply; DeepSeek also uses `.dsh/agent-adapters.md`. Keep this record≤100 lines.
