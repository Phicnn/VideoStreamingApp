# Current operational state

Updated: 2026-11-16. Read this compact record first; history is in `docs/archive/`.

## Checkpoint and latest task

- Stage 3.3.1 fixed the TMDb My List poster: `ArchiveCardImages` rejected `tmdb:movie:<id>` keys before the image loader ran. `ArchiveMyListAdapter` now accepts an adapter-specific key validator; Archive defaults are unchanged.
- Stage 4 POC-2C multi-WEB discovery is implemented for the **fixture/synthetic adapter path**: coordinator, per-source states, four-worker/same-host serialization, 15s deadline, bounded health, matching and cancellation. Production has **no authorized real site adapter**, so registered WEB sources are reported unsupported and no automatic request is made.
- Stage 4 UI is below the TMDb movie information. Play remains disabled; a found page is explicitly not playback proof.
- APK is installed/open on the API 30 TV emulator. The temporary `example.com` WEB source used for the source-status screenshot was removed and `source_registry.xml` restored byte-identically.
- Key evidence: 672/672 unit tests PASS (77 classes) before Stage 5A; screenshots `docs/evidence/phase4-sources.png`, `phase4-sources-focus.png` and `phase4-detail-top.png`.
- Stage 5A resolved playback is implemented on the existing `ArchivePlayerActivity` ExoPlayer: opaque session transport, resolver/authorization gate, preflight + policy data source, HLS/MP4, first-frame/isPlaying/position confirmation, max-3 fallback, Archive/legacy guard. Production provider/resolver registries remain empty, so the TMDb Play button stays disabled.
- Key Stage 5A evidence: controlled emulator HLS, MP4 and fallback PASS with logs/screenshots under `docs/evidence/phase5a-*`.
- Stage 6.1 fixes: real default `activity_catalog_details.xml` added (normal `assembleRelease` now PASS); `VideoPlayerActivity` is `exported=false`; Sources has a D-pad-reachable “Kaynaklarda ara” entry; TMDb search enables the shared image loader; MyList Archive/TMDb return-focus regressions pass. Cleartext remains app-wide because user-supplied HTTP M3U/HLS is supported; resolved playback stays HTTPS/allowlist.
- Key Stage 6.1 evidence: 694/694 unit tests PASS (80 classes, +6 regressions); release unsigned 8.201.256 bytes, debug harness absent; TV `phase61-*`, phone `phase61-phone-*`.
- Stage 7A adds the TMDb TV data layer only: `TmdbSeriesModels`, `TmdbTvRepository` (7 TV endpoints, independent 64-entry LRU/TTL cache, single-flight), `TmdbLibraryKey`, and additive series/episode persistence APIs. Room remains v1; no UI, playback, discovery or production adapter changes.
- Key Stage 7A evidence: 720/720 unit tests PASS (83 classes, +26); normal `assembleRelease` PASS (unsigned 8.230.192 bytes); film/Archive functional tests remain green.
- Pending: 7B UI (series grid/detail/seasons/episodes/search/Listem) and 7C typed discovery/playback are not started. No real authorized provider/resolver or real-host TMDb playback evidence; controlled test media only. Physical remote/TalkBack, live AES-128, tablet and cleartext scoping remain open.

## Active restrictions

- **Developer-only:** Analyst/Tester/QA and PO suspended. Earlier manual Keşfet review was root-only.
- The latest debug APK is installed on TV. Device/live-provider checks and new APKs need user direction.
  Phone/TalkBack deferred. Resume the local proxy with `node tools/wyzie-proxy/server.mjs` if needed.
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
- Kaynaklar keeps registry/cards/menu/add/details and TV focus; phone/wide layouts and recreation
  (filter/scroll/focus/open dialog) are device-verified (360/640 dp, rotation); status never claims verified playback.
- Player keeps controls/tracks; the subtitle panel (Kapalı/Otomatik/file, `Altyazı Ara`, size/background)
  persists and applies live. TV device 11.11: live search/selection/label, size/background, fullscreen and
  video-change PASS; phone panel, physical remote and TalkBack remain open.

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

- TV when requested: verify Tilvids/M3U Continue and Archive parity; subtitle phone panel/remote/TalkBack open.
- TV recheck when allowed: Listem/Diziler Enter/Right (unit evidence), Kaynaklar deletion focus and
  >3-source scroll, touch/TalkBack.
- New Keşfet device comparison at actual213dpi: reference hierarchy, first full row, type/
  genre/search, pinned overflow and card/rail/Details/recreation focus. No new runtime acceptance.
- Mixed touch→D-pad Home focus fixed: Down from the touch-focused More arrow stays in the catalogue
  (Listem row), not the rail; 59/59 affected checks PASS, device recheck pending. Artwork/title findings open.
- More spinner/viewport were observed earlier; actual appended count, full-catalogue remote path,
  cold/error/offline/Retry/TTL/exhaustion and physical remote remain NOT RUN.
- Other pages' device checks, player regressions, live TMDB/media/multi-source, full-suite/lint and
  physical hardware remain open in VALIDATION_BACKLOG. C7 acceptance is only its2026-11-05 artifact.

## Reading / maintenance

- `docs/VALIDATION_BACKLOG.md`: open work/evidence pointers, ≤200 lines.
- `docs/PROJECT_STRUCTURE.md`: implemented architecture; V3 target design remains separate.
- `docs/archive/INDEX.md`: dated evidence/snapshots; never overwrite Phase1/2 snapshots.
- AGENTS.md/.codex/WORKFLOW.md apply; DeepSeek also uses `.dsh/agent-adapters.md`. Keep this record≤100 lines.
