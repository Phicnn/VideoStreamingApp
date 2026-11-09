# Catalogue grid continuation — 2026-11-09

Status: Developer implementation/targeted checks PASS; independent QA/PO suspended.
Baseline HEAD c818749; user requested continuation from DeepSeek notes. No commit/push.

## Scope and decisions

Implemented six handoff requirements sequentially: initial visible TV focus/LEFT-only rail,
title-only cards,32dp loading+label,10dp row gap, sibling glass More arrow, paged append without
viewport/focused-card jump. The original weighted RecyclerView remains intact: no FrameLayout wrapper.
Source provenance/verified-only admission/routing remain unchanged.

Initial loading moved out of duplicate render paths into one lifecycle-owned operation. Completed
empty/failure states stop spinning and do not auto-restart. Returning from source changes can refresh.
The intended hidden-shelf setVisible(false) call had been swallowed by a literal newline in a comment;
restoring it removed an extra provider load, preserving strict one-load checks.

Paging uses existing HomeSources.loadPage/VerifiedCatalogue.loadMore. Clear resets pages/exhaustion;
cancellation propagates; transient page exceptions retain rows and explicit retry; provider caps become
successful exhaustion. Cross-page IDs deduplicate; duplicate-only page advances without falsely ending
the catalogue. TTL pruning recalculates remaining expiry. More rejects concurrent clicks and stopped
work; render restores first-visible offset and relevant card focus for the current section. Discover
focus now stores verified tokens rather than obsolete demo tags/hidden-feature branches.

## Actual verification sequence

All commands used the existing Gradle wrapper offline/no-daemon/max-workers2 and2GiB process/JVM limits.
Initial sandbox SDK access failed; one host-access retry succeeded. No toolchain/local.properties edits.

| Phase | Executed result | Evidence log |
| --- | --- | --- |
| Unchanged baseline | Showcase12+Sections5=17/17 PASS | `.gradle/catalogue-baseline.log` |
| Initial focus |18tests,4failures | `.gradle/catalogue-step1.log` |
| Focus correction |18/18 PASS | `.gradle/catalogue-step1-correction.log` |
| Titles |18tests,1failure | `.gradle/catalogue-step2.log` |
| Loading + titles |20tests,2failures | `.gradle/catalogue-step3.log` |
| Loading correction |20/20 PASS | `.gradle/catalogue-step3-correction.log` |
| Row spacing |20/20 PASS | `.gradle/catalogue-step4.log` |
| More sibling/batch |21/21 PASS | `.gradle/catalogue-step5.log` |
| Paging/scroll four-suite scope |36/36 PASS | `.gradle/catalogue-step6.log` |
| Final affected scope |32/32 PASS | `.gradle/catalogue-final.log` |

Focus correction used binding.root.findFocus() because native Robolectric Activity.currentFocus was null
despite an actually focused descendant; existing geometry/focus assertions stayed intact. Title test
exposed immediate refresh reentrancy overwriting a valid row with outer empty visibility; combined with
planned loader centralization instead of weakening the title/routing assertions. Loading tests caught
the hidden-shelf extra load; strict count assertions retained. No other failed corrections.

Final command (Developer; source edits only in affected paths):

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests '*CatalogShowcaseTest' --tests '*CatalogSectionsTest' --tests '*VerifiedCatalogueTest' --offline --no-daemon --max-workers=2
```

Final XML: CatalogShowcaseTest13, CatalogSectionsTest11, VerifiedCatalogueTest8; zero failures/errors/skips.
Build successful1m6s; compile dependencies executed. Root read these3XML plus final success log.
HomeSourcesTest6/6 was unchanged after its preceding36-test pass (1m16s); root read success log, Developer
verified its earlier XML. Thus **38 unique checks have passing evidence in two runs, not a final38 rerun**.
Final duplicate-only-page continuation and discover-focus-on-resume regressions are in the final scope.

Coverage includes title-only/routing, loading/complete empty/error/no loop, positive weighted grid height,
single10dp decoration, sibling arrow,10->20 rows, concurrent-click guard, viewport/card focus, stopped
jobs/current section, cancellation, refresh reset, duplicate/error-retry/provider-boundary behaviour.

## Restrictions and remaining evidence

No APK/emulator/device/screenshot/live-provider/TMDB run, schema/dependency upgrade, user-data changes,
commit/push or independent QA/PO. Device screenshots requested in the handoff are BLOCKED under the
current explicit restrictions; no fixture/static observation is called device PASS. Later authorized
runtime validation must check cold focus, LEFT-only rail entry, spinner/error states, visible titles,
grid height/gaps, More/progress/exhaustion, remote focus and scroll position after append.

Other DeepSeek Home/progress/player test gaps remain open; this scope is not full-suite/lint or release
acceptance. Pre-change records and stale checkpoint text are preserved in the before-grid snapshots.
