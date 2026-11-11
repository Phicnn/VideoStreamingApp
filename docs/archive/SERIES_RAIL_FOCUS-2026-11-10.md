# Diziler activation keeps the TV navigation rail open — 2026-11-10

## Request and diagnosis

- User screenshots show Enter on the expanded Diziler rail item switching to an empty Series section,
  then moving focus to content Tümü and collapsing the rail. Expected: keep Diziler focused/menu open
  until the user explicitly moves into content, matching the other rail destinations.
- `CatalogHomeActivity.navigateTo` already stores `nav:series` and requests rail focus. However,
  `restoreFocus` runs the empty-section fallback before the NAV_FOCUS branch; the fallback requests
  genre:Tümü. The global focus listener then collapses the rail. The subsequent layout/render callback
  overrides the immediate focus request in navigateTo; merely expanding the rail there is insufficient.
- Minimal design: prioritize an explicit NAV target only when it is an actual child of the TV rail,
  before the empty-content fallback. Keep phone fallback, current navigation epoch guards and explicit
  Right-to-content behaviour. No provider/Series classification, data or dependency changes.

## Ownership and verification boundary

- Fresh real Developer `/root/series_rail_focus_fix` owns production/test edits; root owns docs.
  Analyst, Tester/QA and PO remain suspended. Preserve earlier uncommitted documentation changes.
- Scope: empty/loading/completed Series, rail Enter persistence through queued render/lifecycle work,
  explicit Right without later focus theft, and other Home/Discover/Movie navigation regressions.
- Hermetic affected unit suites only. No APK/device/live-provider/TMDB/full-suite/lint/commit.
- Pre-fix CURRENT_STATE and VALIDATION_BACKLOG copied byte-identically and hash-verified; INDEX links
  both snapshots. User screenshots are observations of the old installed APK, not of this fix.

## Actual verification and outcome

- Developer observed a dedicated Enter regression fail1/1 before the production fix, reproducing
  the unwanted collapse. Minimal production change remains the guarded explicit-rail priority
  before the empty-content fallback in `CatalogHomeActivity.restoreFocus` (line1624).
- First affected run28/30; two Right-transition assertions did not move focus because Robolectric
  Activity.dispatchKeyEvent omits ViewRootImpl's native unhandled directional traversal. No extra
  production Right interception was added to compensate for this harness behaviour.
- Test helper dispatches actual key events, and only when Right is unhandled models Android's
  focusSearch/requestFocus step. Concrete content/rail focus,176/64dp width, loading/completion,
  queued callbacks/resume and Home/Discover/Movie activation remain asserted. This is not physical
  remote evidence; tests use concrete/decor focus rather than Activity.currentFocus alone.
- Final **30/30 PASS**, zero failures/errors/skips,51s: CatalogRailFocus4, CatalogSections12,
  CatalogShowcase14. One test-harness correction; no independent QA round or PO decision.
- Root inspected all three final XML summaries and saved them under
  `.gradle/series-rail-focus-20261110/final-results/TEST-*.xml`; these local ignored artifacts do not
  travel with a clean clone. Initial outcomes are Developer-reported tool evidence, not a second
  retained XML baseline. Diff check passed.
- Actual command with existing JDK17/process-only SDK/JVM environment:

  ```powershell
  .\gradlew.bat :app:testDebugUnitTest --tests 'com.yourname.app.ui.catalog.CatalogRailFocusTest' --tests 'com.yourname.app.ui.catalog.CatalogSectionsTest' --tests 'com.yourname.app.ui.catalog.CatalogShowcaseTest' --offline --no-daemon --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2g -Dfile.encoding=UTF-8'
  ```

- No APK/device/live/full-suite/lint run or commit. Current TV application predates the source fix;
  verify Enter retention and deliberate Right with an authorized updated APK later. Earlier user
  documentation corrections are preserved; no unrelated production files changed.
