# Approved TV genre/poster UI — 2026-11-10

## Request and acceptance scope

- User approved the generated FilmHub genre-selection concept, explicitly including poster sizes,
  equal card spacing, caption placement, separate pill styling and the gap from genres to posters.
- Latest clarification: do not add the mockup's bottom arrow/OK/navigation instruction legend.
  Remote operation remains functional without on-screen help text.
- Mockup: `C:/Users/berkay.kivrak/.codex/generated_images/01a17c3d-90f3-70b3-9aad-225ef0a56839/exec-57cf4b4a-bb59-42cc-b153-e682e8ff1e68.png`.
  It is a concept with sample titles/art, not evidence of real metadata or device appearance.
- Scope is Filmler/Diziler: six TV columns, 2:3 artwork, even gutters, readable left-aligned captions;
  compact actual-genre pills with selected red/focused white states; right translucent all-genres panel.
- Arrow keys move focus; OK selects/resets the grid; Down enters the cards. Panel Back closes it,
  restores its trigger focus and traps focus while open. Preserve selected genre/return state, avoid
  async focus theft, and retain a visible pill for a genre selected outside the quick choices.
- No sample titles/art/ratings/years are hardcoded. SERIES/genres must come from actual available
  identities/metadata. Existing Home/MyList/search sizing and verified paging/TTL/rail behaviour remain.

## Ownership and restrictions

- Root coordinates and maintains documentation; the existing real Developer session
  `/root/remaining_test_cleanup` owns implementation and affected prechecks.
- Analyst, Tester/QA and PO remain suspended. No independent gate or PO decision is claimed.
- No new APK, device/emulator control, live-provider/TMDB validation, dependencies/SDK/schema changes,
  credentials output, commit or push is authorized by this UI implementation request.
- Latest installed APK is the earlier 2026-11-10 artifact `E0B3925D…E33D18E`, predating this UI work.
- Prior uncommitted test cleanup/docs preserved. Byte-identical pre-UI snapshots of CURRENT_STATE,
  VALIDATION_BACKLOG and PROJECT_STRUCTURE were copied and hash-verified before edits.

## Planned verification boundary

- Developer prechecks target real-data genre filtering, style/geometry, both sections, no fabricated
  series, keyboard focus/selection, panel Back/restore/lifecycle and existing grid/Home regressions.
- No full-suite/lint/device acceptance is inferred from targeted Robolectric/fixture evidence.
- Actual TV artwork contrast, perceived poster/gap sizing and physical remote use remain later
  validation items; no screenshot from the concept is treated as a running application capture.

## Developer verification and corrections

- Initial affected run: **47 tests, 3 failures**, no errors/skips. New `CatalogGenresTest` 8/3;
  existing suites all passed: CatalogSections 11, CatalogShowcase 14, PosterEnricher 6,
  VerifiedCatalogue 8. These are 39 checks in the other four suites (including the new cancellation
  regression) plus 8 new UI checks, not independent QA.
- Initial failures, preserved in `.gradle/catalog-genres-20261110/initial-results/TEST-*.xml`:
  `televisionHasSixPortraitsEqualGuttersAndGenreGapEvenWithExpandedRail` (expected 259.5 high,
  observed 232), `narrowTouchLayoutRetainsTwoColumnsAndBoundsTheDrawer` (210 vs 244), and
  `recreationRestoresGenreOpenDrawerAndItsFocusedOption`.
- Causes: a layout-listener height update is deferred/suppressed inside RecyclerView measurement;
  saved panel restore was attempted before its host was visible. Correct the measurement/restore
  timing rather than weakening assertions. Log `.gradle/catalog-genres-20261110/initial.log`.
- During lifecycle work, `PosterEnricher.lookup` was found swallowing CancellationException through
  runCatching and caching an interrupted lookup as missing. Minimal propagation fix plus a focused
  cancellation-not-cached regression is included; no unrelated cache/metadata redesign.
- Correction 1 replaced deferred aspect-ratio layout updates with opt-in
  `CatalogPosterImageView.onMeasure` (default callers retain native measurement), and deferred saved
  panel opening until the Activity host's next visible layout. Same five suites: **46/47 PASS**;
  both geometry tests passed. `recreationRestoresGenreOpenDrawerAndItsFocusedOption` still failed:
  panel opened, but close-header focus replaced saved `genre:878` because focus was requested before
  the Dialog's first layout and no later metadata render retried it. Log `correction1.log` and XML
  under `.gradle/catalog-genres-20261110/correction1-results/`.
- Correction 2 schedules saved-option focus after the Dialog's own next layout, guarded by the same
  open Dialog instance and active lifecycle. Acceptance assertions remain unchanged.
- Final **47/47 PASS**, zero failures/errors/skips, 59 s; 32 tasks (8 executed/24 up-to-date):
  CatalogGenres 8, CatalogSections 11, CatalogShowcase 14, PosterEnricher 6, VerifiedCatalogue 8.
  Root inspected all five final XML summaries. Two Developer correction rounds; zero independent
  QA rounds, PO suspended. No full-suite/lint/APK/device/live-TMDB run or commit.
- Final log `.gradle/catalog-genres-20261110/correction2.log`; final XML snapshot
  `.gradle/catalog-genres-20261110/correction2-results/TEST-*.xml`. Three repeated runs are 47 unique
  checks, not 141 different checks. `git diff --check` passed.
- Actual command, with process-only existing JDK 17/SDK/2 GiB environment:

  ```powershell
  .\gradlew.bat :app:testDebugUnitTest --tests 'com.yourname.app.ui.catalog.CatalogGenresTest' --tests 'com.yourname.app.ui.catalog.CatalogSectionsTest' --tests 'com.yourname.app.ui.catalog.CatalogShowcaseTest' --tests 'com.yourname.app.ui.catalog.PosterEnricherTest' --tests 'com.yourname.app.ui.catalog.VerifiedCatalogueTest' --offline --no-daemon --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2048m'
  ```

## Final implementation and limits

- `CatalogGenreControls` owns stable-key pills and a native right-aligned translucent Dialog.
  Quick genres remain separate, selected red/focused white combine correctly, and a genre selected
  outside the quick set stays represented. Only actual genres/Tümü/Diğer are offered; a saved empty
  selection can retain its label without adding catalogue rows.
- `CatalogSectionState.genreId` and saved focus keys preserve each section's selection; asynchronous
  metadata updates reuse pill views. Modal focus is trapped; Back/stop dismiss safely and saved drawer
  focus restores after its own layout. No keyboard instruction footer was added.
- TV MOVIES/SERIES use six measured columns; portrait image measurement opts in via
  `CatalogPosterImageView`, used by `M3uCatalogAdapter` only for those sections. Image ratio 2:3,
  per-side item gutters 8 dp, bottom spacing 20 dp, card padding 4 dp, left 14 sp captions with two
  reserved lines, separate 20 dp gap below the genre row. Header hides duplicate TV section controls.
- Existing default shared image measurement and Home/MyList/search card sizing are retained.
  Keşfet still works through the shared controls without the movie/series poster-sizing opt-in.
- Metadata test lookup is injected; no real credentials or provider traffic used by new tests.
- Actual television rendering, real artwork and physical remote remain NOT RUN. The earlier installed
  E0B3925D…E33D18E APK does not contain these source changes. Prior cleanup tests/docs are preserved;
  current product and documentation changes remain uncommitted.
