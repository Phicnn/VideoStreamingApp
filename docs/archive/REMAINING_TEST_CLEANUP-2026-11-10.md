# Remaining-test cleanup — 2026-11-10

## Scope and starting identity

- User requested investigation of recorded failures and an updated operational record.
- Initial HEAD `74e4300`; clean worktree. DeepSeek commits `da4b57f`, `81d2c80`, `55bc447`, `74e4300`
  already contain compact Home/source settings, posters/ambient background, genres and expanded windows.
  The old `c818749`/uncommitted checkpoint in active documentation was stale.
- Root plus one real Developer session `/root/remaining_test_cleanup`; Analyst, Tester/QA and PO
  remained suspended. No independent approval, APK, device, live-provider/TMDB check or commit.
- Pre-change CURRENT_STATE, VALIDATION_BACKLOG and PROJECT_STRUCTURE copied byte-for-byte into dated
  `*-before-test-cleanup-2026-11-10.md` snapshots; SHA-256 equality checked before editing.

## Diagnosis

- `HomeSourceShelvesPlayabilityTest` used CatalogHomeActivity to reach retired Home source shelves.
  Its verification/lifecycle/measurement assertions belong to the still-existing component and must
  be preserved in a direct component fixture, rather than deleting or ignoring the tests.
- `HomeSourcesTest.pagesOutsideExistingProviderLimits...` treated page 6 as outside both providers.
  Archive now accepts up to 20 pages, Tilvids up to 5. Plain JVM also lacks the Android Uri runtime.
- `ArchiveSourceManagementTest.homeIgnoresHistoryLoads...` expected only one revised source to reload
  and visible source shelves. Current Home invalidates/reloads the shared catalogue when enabled
  source revisions/membership change, and the source-shelf container stays hidden.
- No application defect established by this diagnosis; corrections are scoped to test contracts.

## Actual verification

- Offline Gradle baseline initially blocked before test execution: SDK location unavailable under
  restricted host SDK/cache access. One scoped access retry ran the requested three classes.
- Baseline: **54 tests, 45 failures**, build failed in 35 s. The plain-JVM Uri failure occurred before
  the obsolete page-6 case could make a provider request. No live-provider sample was performed.
- Logs: `.gradle/remaining-tests-20261110/baseline.log`, `baseline-access.log`; original XML copied
  under `.gradle/remaining-tests-20261110/baseline-results/`.
- One Developer test correction round, exactly three test files changed, no production files:
  `HomeSourceShelvesPlayabilityTest` now explicitly hosts the legacy component with the real Home
  catalogue empty; verification, lifecycle, measurements, retry, focus and persistence assertions
  remain, and ceiling cases use 400/401. `HomeSourcesTest` uses Robolectric and provider-specific
  max+1 bounds. `ArchiveSourceManagementTest` checks unchanged-registry reuse, current revisions on
  full refresh, disabled-source content removal, and empty/hidden retired shelves.
- Final **54/54 PASS**, zero failures/errors/skips: HomeSources 6, ArchiveSourceManagement 5,
  HomeSourceShelvesPlayability 43. Build successful in 57 s; 32 tasks, 4 executed/28 up-to-date.
  Root inspected the final XML and the three-file diff. This is Developer evidence, not independent QA.
- Command (process-only JAVA_HOME JDK 17 and JVM heap 2 GiB; no SDK/config changes):

  ```powershell
  .\gradlew.bat --offline --no-daemon --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2048m' --console=plain :app:testDebugUnitTest --tests 'com.yourname.app.data.catalog.HomeSourcesTest' --tests 'com.yourname.app.ui.catalog.ArchiveSourceManagementTest' --tests 'com.yourname.app.ui.catalog.HomeSourceShelvesPlayabilityTest'
  ```

- Final log `.gradle/remaining-tests-20261110/correction1.log`; XML snapshot
  `.gradle/remaining-tests-20261110/correction1-results/TEST-*.xml`. Baseline/final are repeated scope,
  not 108 unique tests. No tests were skipped/disabled to obtain the pass.
- Fake source/probe/image loaders avoid provider calls; registry fixture bypasses base poster
  enrichment, remains on HOME (genre completion returns early), and has no poster/favourite/continue
  content. Real credentials were neither read into output nor used for a live check.

## Documentation reconciliation

- Operational checkpoint now distinguishes committed DeepSeek work from this uncommitted cleanup.
- Architecture records current 400-item windows, 20-item verification batches, 512 evidence records,
  retired Home shelves, implemented Home Tümünü gör, catalogue/My List TMDB posters and genre chips.
- PosterEnricher caches are instance memory caches; an old comment/report calling them process-wide
  is not treated as a guarantee. No production cache change is made by this cleanup.
- DeepSeek's clock/TLS incident remains attributed to that session. Fresh authentication, artwork,
  device flow and visual acceptance are not inferred from the report or from unit tests.
- Historical compact Home evidence: progress-store baseline 17 PASS; production-final 44 PASS across
  six suites (`home-compact-baseline.log`, `home-compact-final.log`). Later fixture-only 14/1 runs
  repeat checks. Native-render header discrepancy remains a device-validation limit, not a proven
  production overflow or a proven viewer-cache fix. No current-pass claim is derived from those runs.

## Remaining limits

- Full test suite, lint, Settings/player regression suites outside this scope, fresh TV/device
  comparison, live TMDB/media/multi-source data and physical hardware are not run here.
- C7's 2026-11-05 artifact acceptance is preserved; no new QA/PO verdict is implied.
- Local `.gradle/` logs and build XML are ignored evidence and are not available in a clean clone.
