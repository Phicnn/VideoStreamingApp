# Listem rail activation keeps TV menu focus — 2026-11-10

## Scope and diagnosis

- User requested the same menu-retention fix for Listem after the Diziler fix. Enter from the expanded
  Listem rail should keep that menu focused/open until deliberate Right into content.
- `showEmbeddedMyList` posted first-card/grid focus whenever grid.findFocus()==null, even while the
  rail legitimately owned focus. `openMyListSection` lacked a menu-retaining origin distinction.
- Background catalogue/resume renders still restored the underlying Home/Discover section and
  selected its navigation while the embedded MyList was visible; that can steal focus or double-select
  navigation. Embedded MyList must own focus while open.
- Minimal design: retain rail focus only for rail-origin activation; first-content focus for Home
  Tümünü gör/phone entry uses a pre-load focusEpoch lease. Explicit user movement supersedes pending
  work. Generic underlying-section focus/selected-nav restoration skips the embedded MyList.
- Keep real favourites/data, valid Details intents, phone content entry and the earlier Series fix.
  A protected overridable embedded-thumbnail hook keeps default behaviour while making valid-ID
  populated fixtures hermetic, matching existing thumbnail test seams.

## Ownership and verification boundary

- Same real Developer `/root/series_rail_focus_fix`; root maintains docs. Analyst/Tester/QA/PO remain
  suspended. Preserve all preexisting production/test/docs edits; no commit/reset/push.
- Scope includes empty/populated/cached/loading results, menu Enter, explicit Right/user movement,
  queued completion/render/resume and Home Tümünü gör/details/phone entry.
- Finite RailFocus/Sections/Showcase prechecks only; no APK/device/provider/live metadata/full-suite.
  Existing ArchiveMyListHomeTest expects an obsolete external Activity path and is not silently
  converted into broad legacy cleanup or claimed passing in this task.
- Pre-change CURRENT_STATE and VALIDATION_BACKLOG copied byte-identically and hash-verified; INDEX
  points to both. Previous APK0A30969B…CD444C1 contains only the preceding Series fix.

## Actual verification and outcome

- Minimal changes in CatalogHomeActivity: rail-origin distinction, pre-load interaction-epoch guard,
  skip underlying section restoration while embedded MyList is open, and exclusive Listem nav
  selection. Default thumbnail implementation unchanged; protected hook supports offline fixtures.
- Seven MyList regressions added to CatalogRailFocusTest; prior four Series regressions preserved.
  Coverage: empty/populated/cached/deferred results, catalogue completion/resume, deliberate Right,
  Details launch-once/return, Home Tümünü gör, later user departure and phone content entry.
- **37/37 PASS**, zero failures/errors/skips,1m22s, first affected run; no correction round:
  RailFocus11 + CatalogSections12 + CatalogShowcase14. Root inspected all three XML summaries.
- Snapshot `.gradle/mylist-rail-focus-20261110/final-results/TEST-*.xml`; local ignored evidence,
  unavailable in a clean clone. Diff check passed. Command with existing JDK17/process settings:

  ```powershell
  .\gradlew.bat :app:testDebugUnitTest --tests 'com.yourname.app.ui.catalog.CatalogRailFocusTest' --tests 'com.yourname.app.ui.catalog.CatalogSectionsTest' --tests 'com.yourname.app.ui.catalog.CatalogShowcaseTest' --offline --no-daemon --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2g -Dfile.encoding=UTF-8'
  ```

- Right tests retain the documented native unhandled traversal model from the Series task, not
  physical/device input proof. Obsolete ArchiveMyListHomeTest external-Activity expectations were
  excluded and not marked passing. No APK/device/network/live/full-suite/lint checks or QA/PO round.
- No new APK installation or commit; prior Series source/tests and user documentation edits preserved.
