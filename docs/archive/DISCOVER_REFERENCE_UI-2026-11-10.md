# Keşfet reference redesign — 2026-11-10

## Approved scope

- User requested Keşfet match their attached compact dark reference:
  `C:/Users/BERKAY~1.KIV/AppData/Local/Temp/codex-clipboard-cb731329-4541-48b0-825c-f12781df4e6f.png`.
- Hierarchy: small FilmHub/search header, verified-only notice, Keşfet title, separated rounded
  Tümü/Filmler/Diziler selector, Tür seç/Filtreyi temizle row, real-genre pills, İçerikler heading
  and truthful selected kind·genre summary above the grid. Charcoal idle/red selected/white focus.
- The three type controls filter **within Keşfet**; heading and active rail destination stay Keşfet.
  Separate rail Movie/Series routes remain. Clear resets both type and genre plus grid position.
- TV Discover opts into the already implemented six-column measured 2:3 posters/equal gutters/left
  captions; narrower layouts keep responsive column counts. No static sample art/titles/types/counts,
  invented SERIES classification, separate search input or bottom keyboard-help legend.
- All-genres overflow remains reachable without a long genre crawl: pinned trigger and quick pills
  fitted to actual available viewport, with current selection visible. Preserve async/keyboard focus.
- Search reuses the common search destination and returns focus to its header trigger. Retain
  type/genre/context across Details, section changes and recreation. Scoped Keşfet rail Right return
  to previous card is included because the new controls change that navigation path.

## Ownership and restrictions

- Existing real Developer `/root/remaining_test_cleanup` owns implementation and targeted prechecks;
  root owns documentation. Analyst, Tester/QA and PO remain suspended.
- Preserve previous UI/test cleanup and all uncommitted source/docs. No commit/push, SDK/dependency/
  schema change, APK/device operation or live-provider/TMDB checks for this implementation task.
- Last installed APK remains `29A95034…C6B2A37`; its earlier Keşfet-only review is separate evidence in
  `DISCOVER_DEVICE-2026-11-10.md` and cannot accept this later source increment.
- Current-state/backlog/architecture pre-redesign snapshots were copied byte-identically and checked
  by SHA-256; the archive index preserves their locations.

## Verification boundary

- Planned affected prechecks: reference hierarchy/spacing and selected-vs-focused states; Discover
  in-place type/genre/clear/summary and honest empty SERIES; measured TV six-card geometry/narrow
  bounds; keyboard navigation, pinned genre overflow, search/Details return, recreation, async focus
  and scoped rail return. Existing Movie/Series/Home/paging/Settings tests bound regressions.
- No full-suite/lint/device/physical-remote acceptance is inferred. Mixed touch→D-pad Home-focus
  finding, source artwork quality/duplicate identities and appended-item counts remain separate work.

## Developer verification / correction history

- Initial six-suite run: **54 tests / 3 failures**, zero errors/skips, 2 min 14 s. Suites:
  CatalogDiscover 8/2 failures, CatalogGenres 8/0, CatalogSections 11/1,
  CatalogShowcase 14/0, CatalogSettingsNavigation 5/0, VerifiedCatalogue 8/0.
- New failures: `typeArrowsOnlyMoveFocusAndOkFiltersInsideDiscoverWithoutReloads` and
  `detailsReturnAndRecreationKeepKindGenreAndSelectedCard`. Causes were geometric type-button focus
  instead of explicit adjacent-segment movement, and early empty/loading/metadata-filtered renders
  clearing the saved selected grid token. Correct navigation and pending restore without weakening
  checks; only current fresh rows may restore, and later user interaction supersedes pending restore.
- Existing paging fixture failure: `asyncPagePreservesViewportAndCardFocusAndIgnoresDuplicateClicks`
  assumed card 4 (third row at two columns), offscreen under new portrait sizing. It now focuses
  visible card 3 (second row), retaining the nonzero scrolled viewport at position 2/offset -17 and
  all viewport/offset/focus/count/duplicate-click assertions. The selected row is deliberately different.
- Initial log/XML saved in `.gradle/discover-reference-20261110/initial.log`, `initial-results/`.
- The same geometry case is extended to require a full first poster+caption row on 960×540 TV with
  More visible. Discover-only short-TV header/control dimensions are compacted in dp; touch defaults
  and other pages' layout remain unchanged. No extra suite/render/device phase is added.
- Correction 1: **53/54 PASS**. Type arrows, saved selection/recreation and adapted paging fixture
  passed, as did all prior suites. The added 960×540 first-row check alone failed: caption rectangle
  y438..508 exceeded grid bottom500 by8px. Its inherited line metrics reserved70px despite14sp text.
  Preserve the assertion and set explicit18sp line height for Discover's two reserved caption lines
  via an adapter opt-in; Movie/Series/Home default line metrics remain unchanged.
- Short-TV Discover sizing in dp: brand28, type segments32, genre pills28, genre header24, contents
  header20 with16 gap, More32 with6 padding. These affect television height≤600dp only; phone controls
  retain48dp touch targets. Correction1 log/XML: `correction1.log`, `correction1-results/` beneath
  `.gradle/discover-reference-20261110/`.
- Correction 2: explicit18sp Discover caption line height through `compactPosterCaption` adapter
  opt-in (defaultfalse). Same first-row assertion retained. **Final54/54 PASS**, zero failures/errors/
  skips;1m41s,32tasks(8executed/24up-to-date). Counts: Discover8, Genres8, Sections11, Showcase14,
  SettingsNavigation5, VerifiedCatalogue8. Root inspected all six final XML summaries.
- Final `.gradle/discover-reference-20261110/correction2.log`, `correction2-results/TEST-*.xml`.
  Earlier failures preserved. Two Developer correction rounds, zero independent QA rounds, PO
  suspended; three repeated runs are54 unique checks, not162 different tests. Diff check passed.
- Exact command (process-only existing JDK17/SDK/2GiB settings):

  ```powershell
  .\gradlew.bat :app:testDebugUnitTest --tests 'com.yourname.app.ui.catalog.CatalogDiscoverTest' --tests 'com.yourname.app.ui.catalog.CatalogGenresTest' --tests 'com.yourname.app.ui.catalog.CatalogSectionsTest' --tests 'com.yourname.app.ui.catalog.CatalogShowcaseTest' --tests 'com.yourname.app.ui.catalog.CatalogSettingsNavigationTest' --tests 'com.yourname.app.ui.catalog.VerifiedCatalogueTest' --offline --no-daemon --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2048m'
  ```

## Final implementation and remaining limits

- `CatalogHomeActivity` owns Discover's in-place `ContentKind` filter, clear/search/summary, explicit
  segment navigation and pending card restoration. `CatalogSectionState.kind` persists with genre
  and focus. Header reuses the prior button as search only on Discover; other destinations retain
  their default structure/settings behaviour.
- `CatalogGenreControls` fits quick options to actual viewport width, prioritizes active/focused
  choices, pins Discover overflow separately and preserves stable focus on metadata/width updates.
- Discover now opts into existing responsive portrait measurement/grid gaps. Its compact captions
  are an explicit opt-in, leaving Movie/Series/Home default metrics intact. TV narrow-height controls
  preserve enough room for the first full poster/caption row while More is visible.
- A segment drawable and catalogue labels/layout provide the reference hierarchy, real selection
  summary and clear action. No sample films/genres/ratings/totals or bottom keyboard-help bar added.
- Scoped Discover rail Right restoration passes fixtures. Mixed-input Ana Sayfa focus, late source
  artwork/TMDB refresh diagnosis, duplicate identities and actual appended counts stay open.
- No new APK/device/live-provider/TMDB/authentication/213dpi/physical remote/full-suite/lint run.
  Installed29A95034…C6B2A37 predates this source. All preexisting edits preserved; no commit/push.
