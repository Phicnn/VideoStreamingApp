# Deferred validation and development handoff

Last updated: 2026-11-03. This combines historical executed evidence and explicitly deferred acceptance checks. The V3 target design is in `FilmHub_V3_Urun_ve_Teknik_Tasarim.md` v0.2; documentation is not execution evidence. Historical gates below apply only to their stated source/artifact and scope.

## TV reference alignment / His Girl Friday (2026-11-06)

User reported8visual mismatches against approved concept. Implemented: single4-line expandable synopsis with full text in SAME view and retained collapse focus; alpha1 real backdrop with one lighter25–75% retained-luminance shade/local info scrim;44spTVtitle; actual measured info/action widths, native MaterialButton play/restart/bookmark icons; actual TMDB genre chips. TV Home/Details use labelled176dp icon sidebar, Film white/Hub red, selected red marker,7real destinations and pinned Settings. Existing in-content filter selection stays synchronized. Details one-shot CLEAR_TOP/SINGLE_TOP Home intents preserve route behavior without duplicate stacks. Phone/tablet adaptive paths retained.

Source availability row after progress is visible in normal first fold. Strong wording requires existing fresh enabled Archive coordinator evidence; metadata discovery only says Video kaynağı bulundu. One lifecycle expiry callback and registry listener downgrade text, with no probe/hydration, evidence-store mutation or effect on Play. Registry changes conservatively invalidate stronger label for this Details instance. No TMDB matching heuristic/client/storage/playback/credential/index changes.

**Developer compile +9classes/65tests PASS**,0failures/errors/skips, `.gradle/details-reference-developer.log` (1m48s). Root read final9XML: ArchiveDetailsActivityTest17,Cover4,Favorites9,Offline6,ArchiveDetailsTmdbTest6,HisGirlFridayDetailsTest7,ArchiveMyListHomeTest5,CatalogSettingsNavigationTest5,selected CatalogShowcaseTest6. Command is the existing offline compileDebugKotlin/testDebugUnitTest invocation with these affected classes and six selected Showcase methods; no full-suite or entire Showcase-class result claimed.

Rounds: baseline65/4 (3HisGirl missing-native-icon assertions;1old compact orientation). Material3 clears ordinary drawableStart; correction1 uses native MaterialButton icon properties and measured icon width, resulting65/1. Remaining invalid-id fixture hides Favorite then fabricates AVAILABLE; corrected to model actual3-action movie like existing layout fixture, retaining vertical/focus/enabled checks. Visual root review of first preview found missing nav icons/active marker, source row belowfold and weak secondary contrast: fixed native nav icons/selected styles, moved source row and added local scrim. Correction2 compile failed (0tests) because mixed XML button classes generate View common binding; corrected navigation map to View, no casts. Same final correction also fixed collapse-toggle focus loss caused by reading old expanded layout before next measure. Final correction3 passed65/0; no further code changes.

**Visual evidence:** `.gradle/his-girl-friday-details-preview.png`, native960x540 fixture rendered during HisGirlFridayDetailsTest; root viewed final image. Art/metadata explicitly synthetic fixtures, not actual film poster/TMDB response. Shows requested hierarchy, persistent icon labels/red active Films marker,3icon actions, single synopsis/chips/background and truthful metadata-only source caption. HisGirl cases also cover narrow/large-font reflow, same-view summary expand/collapse/full text/focus, evidence expiry/registry downgrade, actual enabled fresh-evidence read, route flags/Back behavior and retained source cache/old-response safeguards.

**Deferred actual TV checks:** reference comparison with real His Girl Friday artwork/metadata; current TMDB auth/title-year match; backdrop contrast with bright/dark actual art; long synopsis toggle/scroll/focus;3action spacing, bookmark state; genre chips wrap; source-evidence expiry/disable captions; all7sidebar routes and return stack; pinned Settings and phone/tablet touch. QA/PO suspended (0independent rounds); no APK/device/live/full-suite/lint/commit. Synthetic render and Robolectric do not establish actual TV or real API correctness.

## Settings gear at bottom of left rail (2026-11-06)

User screenshot requested small bottom-left settings icon. Three rail variants (television,w600dp-television,w600dp) now put the unchanged5destinations in a weighted scroll area and a separate pinned48dp/24dp gear below. Shared header gear hidden in rail mode; compact phone uses single original header entry and unchanged bottom navigation. One active settingsEntry preserves launch guard/return focus; explicit Search down/gear up/right targets. Settings does not become a selected catalogue section. No provider/credential/settings-content changes.

**Developer compile +3classes/16tests PASS**,0failures/errors/skips, first run, `.gradle/settings-rail-developer.log` (1m38s). Root read final XML: CatalogSettingsNavigationTest5,ArchiveMyListHomeTest5,selected CatalogShowcaseTest6. Tests cover phone320/portraitTV500/wideTV960/tablet800/shortTV, bottom bounds/icon dimensions/single visible gear, launchguard/returnfocus, Search↔gear/right-content links and prior list/search/nav behavior. Showcase76dp rail-width assertion now targets outer catalogRail; inner navigation remains padded, and each scrollable tab is focused before visibility checks. No weakened label/focus/target assertions.

Command: existing offline compile/unit invocation with filters for all CatalogSettingsNavigationTest and ArchiveMyListHomeTest plus six selected CatalogShowcaseTest cases (see log). No full showcase suite claimed. **Deferred:** actual TV screenshot position/remote scroll and Settings-return focus, short-screen navigation visibility, phone/tablet touch. QA/PO suspended,0independent rounds; no APK/device/live/full-suite/lint/commit/index changes.

## Attribution relocation: Settings/About/source credits (2026-11-06)

User approved removing attribution from Details. Added shared Home48dp gear (no sixth tab) -> non-exported SettingsActivity, static scrollable Hakkında -> Veri kaynakları, official logo/notice/fixed HTTPS website. Always accessible regardless configuration/match; no network on opening. Website ACTION_VIEW catches missing browser directly (no resolveActivity package visibility issue). Back/return-to-gear remote focus and duplicate-launch guard included. Details credit XML/config seam removed; real rating/genres/cast remain, lower-group visibility follows actual people/license/full summary.

**Developer compile PASS; combined unique53checks pass across scoped runs.** Baseline8classes53executed/3failed: only new Settings3 focus assertions failed because fixture input mode was established after visible attachment; other50passed. Saved exact baseline XML `.gradle/settings-credits-baseline-results/`, log `.gradle/settings-credits-developer.log`. Correction1 uses existing native fixture input setup, retains actual Back/link focus/bounds/scroll/URL/manifest assertions and adds explicit D-pad links; website open guard corrected. Final affected2classes/6tests PASS,0failures/errors/skips,53s, `.gradle/settings-credits-correction1.log`; root read final XML and saved baseline. Final6 repeats3already-passing navigation checks, plus unchanged47Details/MyListHome =53unique passing; **not a final53rerun**. No parser/client tests repeated for unchanged HTTP logic.

Baseline filters: SettingsActivityTest3, CatalogSettingsNavigationTest3, ArchiveMyListHomeTest5, ArchiveDetailsActivityTest17, ArchiveDetailsTmdbTest6, ArchiveDetailsCoverTest4, ArchiveDetailsOfflineTest6, ArchiveDetailsFavoritesTest9. Final command:

```powershell
.\gradlew.bat --offline --no-daemon --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2048m' :app:compileDebugKotlin :app:testDebugUnitTest --tests com.yourname.app.ui.SettingsActivityTest --tests com.yourname.app.ui.catalog.CatalogSettingsNavigationTest
```

**Deferred TV/manual checks:** gear discoverable/reachable from rail/content; Settings open once per click; Back and system Back restore gear focus; narrow/large-font scroll of full credits and logo; external browser if installed; Details has no notice/link but actual people still visible without license/long synopsis. QA/PO suspended,0independent rounds; no APK/device/live/full-suite/lint/commit/index. Existing TMDB offline/live limitations unchanged.

## TMDB movie Details integration (2026-11-06; development only)

User entered ignored local credentials; paused briefly, then resumed the same Developer session and requested completion. Implemented safely escaped BuildConfig inputs (read Bearer token preferred/API-key alternative), bounded cancellable JSON client, sanitized failure types/no redirects/no automatic retry and conservative unique title/year movie match with detail reconfirmation. Optional Details job follows source readiness without delaying Play/favorites/progress. Real score labelled TMDB with vote count, genres, cast/director, overview and bounded artwork; source title/runtime/identity/playability remain unchanged. Missing-year/ambiguous/unmatched/error cases preserve source details. Late lifecycle/generation results ignored; interrupted work can resume, completed failures do not loop. Artwork stays separate from Archive persistent cache. No series metadata, persistent TMDB/offline enrichment cache, schema/dependency migration or catalogue dedup changes.

Official logo from https://www.themoviedb.org/assets/2/v4/logos/v2/blue_short-8e7b30f73a4020692ccca9c88bafe5dcb6f8a62a4c6bc55cd9ba82bb2cd95f6c.svg converted to Android vector preserving path/gradient/aspect; source comment retained. Lower discoverable credits include official logo/URL/required non-endorsement notice even for configured no-match cases. Only static unauthenticated asset fetched; no API credential validation. local.properties remains ignored; never print credentials. BuildConfig places configured credentials in the local app build and is not backend secret storage.

**Developer compile +7classes/52tests PASS**,0 failures/errors/skips: TmdbClientTest5, TmdbRepositoryTest5, ArchiveDetailsTmdbTest6, ArchiveDetailsActivityTest17, ArchiveDetailsCoverTest4, ArchiveDetailsFavoritesTest9, ArchiveDetailsOfflineTest6. Root verified all seven final XML files and successful `.gradle/tmdb-details-developer.log` (50s).

```powershell
.\gradlew.bat --offline --no-daemon --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2048m' :app:compileDebugKotlin :app:testDebugUnitTest --tests com.yourname.app.data.tmdb.TmdbClientTest --tests com.yourname.app.data.tmdb.TmdbRepositoryTest --tests com.yourname.app.ui.archive.ArchiveDetailsTmdbTest --tests com.yourname.app.ui.archive.ArchiveDetailsActivityTest --tests com.yourname.app.ui.archive.ArchiveDetailsCoverTest --tests com.yourname.app.ui.archive.ArchiveDetailsFavoritesTest --tests com.yourname.app.ui.archive.ArchiveDetailsOfflineTest
```

All HTTP fixtures offline; existing valid Details fixtures disable optional enrichment. Coverage includes auth precedence/fallback/empty config, bounded body/error/cancel/429/no redirects, uniqueness/details mismatch, held/failed enrichment leaving primary actions ready/focused, actual metadata/artwork render, source-cache isolation, late source cover, lifecycle/id/recreation staleness, progress reuse and interrupted image recovery. Gradle Properties import fixed before tests. Baseline52/1 was synchronous source fixture publishing before attached input mode; correction1 held source until attached/non-touch/Back established but an added pending-pre-draw assertion was already consumed by idle. Correction2 removed only that internal timing assertion; final52/0 retains actual Play.hasFocus before/after failure. No production C7 correction. QA rounds0, PO suspended.

**Deferred:** real token/API-key validity, live source-title/year matching and Turkish fallback data, real poster/backdrop images, TV layout/scroll/contrast/credits and focus during enrichment, real network loss/401/429, actual stop/resume/recreation while fetching. No live API validation, APK/device/full-suite/lint/commit/index changes. Targeted offline pass is not live integration acceptance. Missing-year/ambiguous matches intentionally remain source-only; TMDB movie metadata does not prove video availability. Series metadata and persistent enriched offline metadata remain future increments.

## Cinematic movie details (2026-11-06; development only)

User approved the generated TV details concept. Implemented on actual ArchiveDetails route: portrait cover left at wide widths, compact stacked presentation, reused bounded cover bitmap as faded backdrop, title/date/runtime and concise synopsis before wide horizontal/adaptive actions, actual saved-position progress, license/full synopsis lower down. Full summary only appears when actual ellipsis occurs; new content resets it. Progress requires AVAILABLE plus finite positive first-video duration and positive saved position, clamps at duration and is hidden for cached/unknown data. No score/genres/cast/director fabricated; these require a future reliable metadata integration. No navigation rail, TMDB key/service, schema/cache format or provider changes. C7 guarded focus, errors/Retry, favorites and offline nonplayability preserved.

**Developer compile +4classes/36tests PASS**,0 failures/errors/skips (ArchiveDetailsActivityTest17, ArchiveDetailsFavoritesTest9, ArchiveDetailsCoverTest4, ArchiveDetailsOfflineTest6). Root read all final XML and `.gradle/details-cinematic-developer.log` (1m4s).

```powershell
.\gradlew.bat --offline --no-daemon --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2048m' :app:compileDebugKotlin :app:testDebugUnitTest --tests com.yourname.app.ui.archive.ArchiveDetailsActivityTest --tests com.yourname.app.ui.archive.ArchiveDetailsFavoritesTest --tests com.yourname.app.ui.archive.ArchiveDetailsCoverTest --tests com.yourname.app.ui.archive.ArchiveDetailsOfflineTest
```

Executed history: baseline35/6 obsolete ordering expectations; correction1 ran36/6 with legacy Robolectric text metrics unable to detect real wrapping/ellipsis. Correction2 used existing native graphics mode:36/6, exposing five fixture touch-mode focus failures plus actual metadata child bounds. Diagnostic metadata test showed old horizontal x304/zero-width child within288px vertical row and pending child layout. Final correction3 initializes metadata direction using known info width, updates runtime margins only when needed (no unconditional layout loop), resolves relative margins and explicitly sets non-touch in D-pad fixture; final36/0. Existing bounds/labels/focus assertions retained, full-summary and long-metadata assertions not weakened. Other19 tests remained passing through the earlier runs. New progress tests cover first-file choice, invalid/unknown duration/position and clamp; cover/offline tests verify exact bitmap reuse.

**Deferred TV manual checks:** approved concept comparison; poster/background contrast on bright/dark covers; wide3-action row and narrow/large-font reflow; primary focus and Back return; synopsis preview/full text scroll; error/Retry near actions; actual progress update after player return; offline cached screen with Play disabled. No independent QA/PO (suspended), APK/device/live/full-suite/lint/commit/index work. Native fixture layout is not physical-device appearance evidence. Future rating/genre/cast fields require verified metadata and attribution, not mockup values.

## Anchored translucent player options (2026-11-06; development only)

User screenshot rejected centered dialogs in favor of native settings-like translucent options. PlayerTrackControls now uses one focusable/non-dimming dark PopupWindow with category->TrackSelectionView stages, checked white rows,48dp focus targets, scrolling/safe bounds and bottom-control anchor (visible-controller fallback for overflow). Immediate choices close the current popup; stage Back returns to categories then closes. Existing current-player/tracks/epoch guards and controller timeout callback remain. No extra media/network/storage/dependency work. Native showAsDropDown/update APIs support min24; no centered AlertDialog remains.

**Developer compile +3classes/28tests PASS**,0 failures/errors/skips (PlayerTrackControlsTest7, ArchivePlayerActivityTest19, UrlPlayerIntentTest2). Root verified all XML and `.gradle/player-track-popup-developer.log` (41s). Same filtered compile/unit command as below. Initial compile setter syntax corrected; first executed28 had4 identical NoSuchMethodError on API28 setIsLaidOutInScreen (no geometry assertions reached). Replaced API with compatible anchor/update. Next28 had1 Back fixture failure: content.rootView direct dispatch does not route native ViewRootImpl Back in Robolectric4.12.2; cached ShadowPopupWindow has no supported decor-dispatch accessor. Final fixture calls the overridden dismiss entry used by native Back, retaining exact stage->category->closed/timeout assertions. No production key workaround or weakened geometry/focus assertions. Other checks click actual category/audio/Off rows, verify checked selection, stale row versus replacement popup, narrow/TV bounds, long scrolling and overflow fallback.

**Deferred:** actual remote/system Back delivery, touch/outside dismissal, real popup transparency/anchor/focus on TV and narrow devices, insets/overflow behavior and actual adaptive/audio/subtitle rendering. Unit dismiss-contract proof is not real Back evidence. QA/PO remain suspended; no APK/device/live/full-suite/lint/commit/index change. Prior centered-dialog documentation is historical and superseded.

## Player bottom controls correction (2026-11-06; development only)

User screenshot requested both resize and track options near the bottom timeline/settings. Two 48dp icon controls now live in Media3 native basic-controls and move through its own overflow on narrow widths; no absolute overlay or duplicated controller layout. Archive header retains Back/title/status only. Resize notice replaced by existing Turkish descriptions/tooltips. Shared track helper accepts View and reports menu visibility to suspend/restore Archive controller timeout; other player route unchanged. Playback/state behavior preserved.

**Developer compile +3classes/25tests PASS**,0 failures/errors/skips (ArchivePlayerActivityTest19, PlayerTrackControlsTest4, UrlPlayerIntentTest2). Root read XML and `.gradle/player-bottom-controls-developer.log` (43s). Same filtered command as player increment below. Initial test-local variable compilation error corrected; 25 tests then passed. Narrow test subsequently strengthened to force native overflow using actual width/text changes and the same scope rerun successfully. Assertions cover both controls' bottom ancestry/size/bounds and real extra-controls reparenting, timestamp nonoverlap, D-pad/visibility, FIT/ZOOM/error focus and dialog timeout restoration.

**Deferred:** actual TV/narrow-device appearance, remote navigation through native overflow and return from track menus, system insets, physical touch and adaptive stream playback. QA/PO suspended; no APK/device/live/full-suite/lint/commit/index changes. Fixture geometry is not device appearance proof. Earlier screenshot/top-button implementation is superseded by this correction.

## Player quality/audio/subtitle selection (2026-11-06; development only)

User skipped Tilvids-specific favorites/progress and authorized the player increment; QA/PO remain suspended. Both ArchivePlayerActivity and VideoPlayerActivity now use `player/PlayerTrackControls.kt`: one options entry, native Media3 supported track categories/quality/audio/subtitles, Otomatik/Kapalı, stale player/tracks/epoch guards and dismissal on track/command/lifecycle changes. Only track parameters change; no seek, prepare, media replacement or play/pause call. Normal background return retains session parameters; Activity recreation/process death resets defaults. No persistent preferences, external subtitles, source switching, fallback, dependency or schema changes. Unsupported native rows can be visible but disabled.

**Developer compile +3classes/22tests PASS**,0 failures/errors/skips (PlayerTrackControlsTest4, ArchivePlayerActivityTest16, UrlPlayerIntentTest2). Root read final XML and `.gradle/player-tracks-developer.log` (57s). First sandbox SDK lookup failed; host retry succeeded. Same scope rerun after final Turkish resources were added during the earlier passing run. Installed Media3 1.2.1 source confirms native dialog/override behavior.

```powershell
.\gradlew.bat --offline --no-daemon --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2048m' :app:compileDebugKotlin :app:testDebugUnitTest --tests com.yourname.app.player.PlayerTrackControlsTest --tests com.yourname.app.ui.archive.ArchivePlayerActivityTest --tests com.yourname.app.ui.UrlPlayerIntentTest
```

**Deferred TV checks:** D-pad opens category -> native choice -> Back/confirm returns to options without leaving playback; controller timeout while dialog open; actual adaptive stream Auto/manual quality switching; multi-audio language and subtitle Off/on rendering; single-track/unsupported/no-subtitle media; track changes/retry/stop/PiP dismiss stale menus; background return preserves selection/position/play state; fit/zoom and initial player focus remain correct. Touch behavior, physical hardware/audio, decoding and live providers NOT RUN. No independent QA/PO, APK/device/full-suite/lint/commit/push; previous C7 APK does not contain this increment. Do not claim source/quality availability beyond the current media's tracks.

## Source status explanations (2026-11-06; development only)

Home shelf status now explains completed verification failures using observed error kinds, including an explicit unknown fallback. Early-stop untested entries and deadline expiry are distinct from failed entries; verified cards and existing Retry/SeeAll remain available. Successful Retry removes the old failure explanation. Source management explains analysis errors without claiming current playback health. Shared formatter `ui/SourceHealthText.kt`; no new probes, persistence, dependencies or policy changes.

**Developer compile +5classes/86tests PASS**,0 failures/errors/skips: HomeSourceShelvesTest18, HomeSourceShelvesPlayabilityTest43, HomeSourceShelvesExpiryTest13, SourceManagementActivityTest9, SourceHealthTextTest3. Root verified all five XML reports and successful log `.gradle/source-health-developer.log`. Command:

```powershell
.\gradlew.bat --offline --no-daemon --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2048m' :app:compileDebugKotlin :app:testDebugUnitTest --tests 'com.yourname.app.ui.catalog.HomeSourceShelves*Test' --tests com.yourname.app.ui.SourceManagementActivityTest --tests com.yourname.app.ui.SourceHealthTextTest
```

First run had6 obsolete exact-text comparisons; new expectations retain scheduling/focus assertions and distinguish four failed probes from two untested candidates. Known SDK/JDK host retry after sandbox discovery failure succeeded. Independent QA/PO remain suspended. **Deferred TV checks:** readable multiline status without focus/card obstruction; loading -> mixed playable/failure; deadline vs early-stop wording; explicit Retry -> success clearing stale explanation; rate-limit cooldown; source-manager analysis error -> successful reanalysis. No APK/device/live-provider/full-suite/lint/commit/push. Generic analysis exceptions still persist as NETWORK under existing behavior; displayed wording makes no connectivity diagnosis. Prior C7 artifact does not contain this increment.

## Archive Details information hierarchy (2026-11-05; development only)

User resumed development with Tester/QA and PO suspended; phone deferred. Developer feasibility rejected moving all status/Retry blocks after synopsis because that would bury errors. Implemented a smaller state-aware change in `ArchiveDetailsActivity.kt`: AVAILABLE technical status and passive initial/resume favorite-read success are GONE; existing text values retained. Loading/unavailable/cached-refresh/cooldown/read/write errors and Retry remain visible near actions, as do explicit save/remove confirmations. No XML reorder or C7 focus observer/test-tooling change. Ready-state visible flow is actions -> synopsis/license without redundant technical/passive favorite text.

**Developer targeted compile/unit PASS:**4classes/**33tests**,0 failures/errors/skips (Activity14,Favorites9,Cover4,Offline6). First28/33 had5ready-layout variants requiring obsolete hidden-status spacing. Updated those to exact action-bottom/synopsis-top adjacency and actual summary-text gap>=20dp with correct coordinate conversion; existing bounds/action-size/overflow/focus assertions retained. No further production correction. New behavior checks cover readyGONE->loading/errorVISIBLE->readyGONE and passive favorite->write loading/confirmation->passive refresh->read error; existing offline/write-error checks strengthened. Root read all final XML and successful log.

```powershell
.\gradlew.bat --offline --no-daemon --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2048m' --console=plain :app:compileDebugKotlin :app:testDebugUnitTest --tests com.yourname.app.ui.archive.ArchiveDetailsActivityTest --tests com.yourname.app.ui.archive.ArchiveDetailsFavoritesTest --tests com.yourname.app.ui.archive.ArchiveDetailsCoverTest --tests com.yourname.app.ui.archive.ArchiveDetailsOfflineTest
```

Evidence `.gradle/details-info-hierarchy-developer.log` (final37s), initial log `.gradle/details-info-hierarchy-developer-initial.log`; XML under original app/build/test-results/testDebugUnitTest (generated/ignored/overwritable). Developer diff check clean. No independent QA/PO, APK/device/full-suite/lint/commit; visual ready/loading/error states on TV deferred. Earlier C7 focus acceptance remains scoped to its artifact, not validation of this new visual increment. No metadata/schema/user data change.

## C7 — eight TV device checks and independent gates (2026-11-05)

**Final user scope clarification:** user explicitly said TV is sufficient for now and phone can wait. The accepted eight-check TV batch therefore closes the current C7 task; phone checks are deferred, not a blocker for this task. Earlier wider phone/product BLOCKED verdict remains historical for that wider scope, not a claim that phone passed. No extra tests, code changes or PO call were run for this clarification.

Latest user explicitly resumed device work and Tester/PO, overriding old pauses for this task. Source baseline `2f3ddd8` (documentation over UI code `038550c`); no commit/push requested. TalkBack speech excluded by the user's earlier decision.

### Real failure, correction and artifact identity

Root used UIAutomator `focused=true` nodes plus `dumpsys window` non-touch state after every significant key, rather than assuming injected D-pad worked. Product navigation entered non-exported activities; no export flag changed. Old APK `4AF87A0765449DE0283E0C866094517AB94D3ABB8CA8C0BA571CCE958C1AE92D` twice left Details Back focused despite Play available/enabled in non-touch mode. Analyst/Developer confirmed `showDetails` requested focus before re-enabling the action and before layout. Fixed only Details: all action state first, then cancellable one-shot pre-draw focus guarded by load/input generation, lifecycle/attachment, availability, non-touch, launch state and current focus owner. Reload/stop/user input invalidate pending focus. Three regressions added; Developer25/25 Details/Favorites/Cover passed.

Final main APK SHA256 **`7F92BE7E202EBBC44A9E324284E308F85CCB2B9694A48DA7469C027C6E589A7D`**, built via assembleDebug (`.gradle/c7-fixed-build.log`), installed with data retained; pulled installed base matched exactly. Pre-fix header/rail captures are reused only for unchanged relevant source/resources; positive Details/MyList/player/source/Retry captures use the fixed artifact.

| C7 item | TV outcome | Discriminating evidence |
| --- | --- | --- |
| 1 Details primary focus | PASS | `fixed-details-initial`, fresh `tv-qa001-live-details`: archivePlay/Devam et focused=true, Back false, mInTouchMode=false |
| 2 MyList cold first poster | PASS | `fixed-mylist-cold`, fresh `tv-qa001-live-mylist`: first Charlie poster focused=true, Back false, non-touch |
| 3 TV catalogue header | PASS | `tv-archive-header` / `tv-archive-filters`: source-year/sort summary and expanded controls visible; unit resource check pins18sp TV body (not inferred from XML pixels) |
| 4 Five rail labels | PASS | `tv-first-right`, `tv-rail-discover/mylist/sources/search` and fixed captures: all5 labels follow actual focused node; rail source unchanged |
| 5 Sentence-case Retry | PASS | `c7-fixture-retry`: controlled localhost unavailable source shows exact Yeniden dene, no false playable card |
| 6 MyList content/error status | PASS, injected reload error | Content-state hidden status; independent native before/after real Room success -> Details -> Back -> controlled second-read error, explanation and Retry visible/enabled |
| 7 Player focus / first OK | PASS, focus/navigation only | `fixed-player-initial`: focused controller inside player subtree, Back false; `fixed-player-first-ok`: still PlayerActivity, player surface focused |
| 8 Source rows order | PASS | `fixed-source-manager` / `c7-cleanup-complete`: explanation -> original source rows -> URL/Analyze |

Captures are XML/JSON/PNG under `.gradle/c7-runtime/` with `emulator-5554-` prefixes; root map `root-evidence.md`. These are ignored local artifacts, not portable proof in a clean clone. Synthetic key commands alone are never counted as focus evidence.

### Independent QA and the safe C7#6 device scenario

**QA-001:** fresh Tester forced full `:app:testDebugUnitTest --rerun-tasks`: **52classes/482tests PASS**,0 failures/errors/skips,31tasks executed; `.gradle/c7-independent-qa001.log`. Fresh non-touch Details/MyList device checks passed. It initially returned BLOCKED because #6 device refresh-error evidence and phone captures were missing; initial PO also blocked full acceptance. That verdict predates the injected-error proof below.

To close #6 safely, Analyst/Developer added **test-only** native instrumentation: `app/build.gradle.kts` runner registration and2 classes under `app/src/androidTest/java/com/yourname/app/c7/`. No new dependency, production fault switch, export change or database mutation. `Instrumentation.newActivity` substitutes MyList with a test subclass; first `loadFavorites` delegates to actual Room, real first-poster click opens production Details, Back triggers second read that throws a controlled IOException. The production screen attaches with the original target context/manifest. Main APK hash stayed unchanged. Test APK SHA256 **`2177FB2D26294AE66E662850BAF04EAC4FEFA1D05F34B9399F89B2AF9108F694`**.

Developer built `:app:assembleDebugAndroidTest` offline and executed1/1 case successfully on the TV. **Fresh QA-002** reviewed the runner/subclass and independently reran1/1 successfully after one host SDK/ADB access recovery (same session, no correction). Runtime output: case_count1, passed_count1, case_passed=true, stage=complete, instrumentation code-1. Independent JSON/PNG `.gradle/c7-runtime/qa002-injected-{before,after}`: before3 real favorites/statusGONE(empty)/Retryhidden; aftersecond-read same3items, exact `Listeniz okunamadı. Yeniden deneyin.` visible and Retry visible/enabled. Runtime log `.gradle/c7-qa002-injected-runtime.log`; Developer logs `.gradle/c7-injected-error-{build,runtime}.log`. Root also collected separate `injected-*` proof and installed APK hash. QA-002 reused unchanged main/unit482 evidence, **not another full482 execution**.

```powershell
.\gradlew.bat --offline --no-daemon --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2048m' --console=plain --rerun-tasks :app:testDebugUnitTest
.\gradlew.bat --offline --no-daemon --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2048m' --console=plain :app:assembleDebugAndroidTest
adb -s emulator-5554 shell am instrument -w com.yourname.app.test/com.yourname.app.c7.C7MyListErrorInstrumentation
```

### Final PO scope, limits and cleanup

**PO: requested eight-check TV batch ACCEPTED; full product/phone acceptance remains BLOCKED.** All8 TV criteria are covered; #6 is an injected favorites reload-error UI scenario, **not evidence of a naturally occurring database failure**. Phone Pixel8a API35 remained ADB unauthorized; attempted console screenshot/input did not establish phone test results. No wipe/key deletion/DB permission fault was performed. Phone captures, natural database-fault recovery, physical-device/audible playback and any wider release matrix are not claimed. TalkBack remains explicitly excluded. Existing Details synopsis/status element-order audit item was not changed by this focused fix.

Controlled localhost M3U source was removed through product confirmation; original3 sources verified intact in cleanup XML, helper server stopped. Normal playback in #7 may update normal progress, but no business rows were reset/deleted. Native test finishes its owned activities; test APK and proof artifacts remain available for reproduction without active injection. Owned emulators are closed after evidence collection. Source/testing/docs remain uncommitted; no release/push approval.

## Common search across enabled verified sources (2026-11-04; development only)

User explicitly selected common real-source search over per-source filtering. Developer reviewed the existing top icon/demo Discover path and metadata-only index before implementation; metadata cache never became playability proof. Added non-exported `SourceSearchActivity`, compact layout/strings/manifest entry, and redirected the top Home search icon with a single-launch guard and Home focus restoration. Demo Discover filters and Home shelf controller remain separate/unchanged.

Search uses existing registry, provider loader, process coordinator, thumbnail loader and card adapter. At most10 enabled sources, bounded two-load/two-probe concurrency, existing8s pass limits and leading6/200 windows. Literal Turkish-aware title filtering is local: no per-keystroke network/provider-wide/internet search. Cards show source labels; visible scope and partial/error counts disclose loaded/verified-only coverage. Source-scoped canonical keys preserve duplicate titles across providers. Registry/revision/current freshness are rechecked before all routes and after asynchronous Tilvids resolution; expired results are removed, stop cancels jobs and late callbacks cannot launch. Query/cursor/hashed selected-result token restore from Bundle without raw stream URLs. Loading status is not live-announced per card; final status uses POLITE. No new global index/store, Room schema, TTL, budget or Home Retry change.

**Developer prechecks PASS:** original-workspace compile +6classes/**110tests**, zero failures/errors/skips. First precheck stopped at test compilation on a stale demo-query fixture variable; corrected before execution. First executed run100/110 passed,10 new search cases failed from one real common defect: starting inline in onStart caused STARTED guards to reject loads. Moved activation/refresh to onResume; final same-scope110/110 passed with assertions preserved. No edits after passing run. Root read final success log and all six XML reports.

```powershell
.\gradlew.bat --offline --no-daemon --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2048m' --console=plain :app:compileDebugKotlin :app:testDebugUnitTest --tests com.yourname.app.ui.catalog.SourceSearchActivityTest --tests com.yourname.app.ui.catalog.CatalogShowcaseTest --tests com.yourname.app.ui.catalog.CatalogActivitiesTest --tests com.yourname.app.ui.catalog.HomeSourceShelvesTest --tests com.yourname.app.ui.catalog.HomeSourceShelvesPlayabilityTest --tests com.yourname.app.ui.catalog.HomeSourceShelvesExpiryTest
```

Evidence `.gradle/source-search-developer-check.log`; original generated XML: Search11,Showcase13,Activities13,Shelves18,Playability42,Expiry13. Logs/XML ignored/overwritable. Coverage includes mixed-provider routing, local Turkish/literal/duplicate filtering and no per-key loads, progressive query focus/live-region property, deadline/manual Retry, revision/removal/expiry guards, late Tilvids stop, concurrency/window bounds, saved query/hashed selection, TV/touch fixture Back and Home rapid-click/return-focus behavior.

**Deferred:** QA/Tester and PO suspended; no new independent gates, APK/device/live-provider/TalkBack/lint/full-suite/commit. Old APK predates this feature and saved-Retry changes. Real TV/phone/tablet layout, IME/input, Back/focus/recreation, slow-provider/expiry/cancel and spoken accessibility remain unverified. Searches only loaded leading windows, not full catalogues, reliable content-type deduplication or complete V3 common catalogue. Playback still requires explicit result selection; no entry/recreation autoplay intended or claimed tested on device.

## Saved-state Retry continuation (2026-11-04; development only)

Developer reviewed feasibility before implementing framework saved-state restoration in `HomeSourceShelves.kt`. At most10 descriptors contain source/window SHA-256, version/provider/revision and next index; nullable canonical id/title/poster/playbackUrl are length-framed in UTF-8 for hashing, not copied into the new saved descriptors. Matching same-source/same-revision/exact-window data restores a frozen manual anchor. Canonical first/N2 passes remain canonical and cannot overwrite that anchor before explicit Retry consumes it. Changed/malformed descriptors are discarded safely; saved nested Bundles are newly allocated to prevent old-activity snapshot aliasing. No preference/database/global cursor or automatic continuation queue.

**Developer original-workspace prechecks PASS:** Kotlin compile +3classes/**73tests**, zero failures/errors/skips (Playability42,Shelves18,Expiry13); whitespace check passed. Initial run72/73 exposed a fixture assumption: saving AppCompat state lowers lifecycle state, so the guarded old activity could not advance as expected. Fixture now explicitly resumes it before releasing the held probe, retaining strict snapshot/late-after-stop assertions. No production correction required for that failure. Final same-scope73/73 PASS; root read log and all three XML reports.

```powershell
.\gradlew.bat --offline --no-daemon --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2048m' --console=plain :app:compileDebugKotlin :app:testDebugUnitTest --tests com.yourname.app.ui.catalog.HomeSourceShelvesPlayabilityTest --tests com.yourname.app.ui.catalog.HomeSourceShelvesTest --tests com.yourname.app.ui.catalog.HomeSourceShelvesExpiryTest
```

Evidence `.gradle/saved-retry-developer-check.log`, original `app/build/test-results/testDebugUnitTest/` XML (generated/ignored/overwritable). Four fixture methods cover real save/destroy/recreate and manual Retry with fresh identities, descriptor privacy/bounds, changed window/source invalidation, malformed saved state, snapshot and old-job isolation. Existing Home/N2 focus/expiry fixtures remain passing.

**Deferred:** QA/Tester and PO suspended; no new agents, APK/device/live-provider/lint/full-suite/commit. Actual TV/touch rotation, process recreation with Android-supplied state, Retry/focus and malformed-state behavior require runtime/independent checks when resumed. Restoration requires a framework-supplied Bundle and valid descriptor; force-stop persistence is not promised. Previous memory-only/recreation-reset limits are superseded only for this validated saved-state path. TTL/concurrency/probe/deadline/abort/rate-limit policies unchanged; no user-data migration.

## Codex return — Retry coverage gaps (2026-11-04; development only)

**SDK follow-up — original workspace PASS:** user requested the next operational step. Root verified AppData SDK's existing `build-tools/34.0.0/aapt2.exe` and `platforms/android-34/android.jar`, then changed only ignored local.properties sdk.dir to `C:/Users/berkay.kivrak/AppData/Local/Android/Sdk`. No install/upgrade or production changes. Same two-class compile/unit command ran in the original workspace without `--project-dir` mirror: **51tests PASS**, zero failures/errors/skips (Coordinator13, ShelvesPlayability38), `BUILD SUCCESSFUL`,31tasks/4executed (including test task)/27up-to-date. Log `.gradle/sdk-path-original-check.log`; root read both XML reports in original `app/build/test-results/testDebugUnitTest/`. Original SDK blocker below is resolved; prior mirror notes are historical. No independent QA/PO, APK/device/live/lint/full-suite or commit. Local SDK file remains Git-ignored and machine-specific; no AVD path change.

User resumed development with QA/Tester and PO suspended again. Developer feasibility found no production bug requiring change for the documented test-only ticket. Only `HomeSourceShelvesPlayabilityTest.kt` and `PlayabilityCoordinatorTest.kt` changed: older explicit-Retry fixtures now construct fresh identity instances like real fetches; reset matrix covers size-only and poster-only changes; new-fail/new-fail/known-fail/new-fail/new-fail requires exactly five probes before abort. Incorrectly incrementing known failures would stop at four; incorrectly resetting would allow seven. No mutation was executed against production; assertions are behavior evidence, not a claimed mutation run.

**Original workspace check BLOCKED before compilation/tests:** local.properties selects `C:/Program Files (x86)/Android/android-sdk` with only Build Tools35; existing AppData SDK has required34.0.0. AGP local sdk.dir precedes process environment. No SDK/config/dependency install or edit made.

**One isolated retry PASS:** copied178 tracked build/source/test/resource inputs including current test edits into `.gradle/retry-test-gaps-sdk-mirror-3858f850101843c7bcaab47e049ced89`; every copied input SHA-256 matched before/after. Mirror-only local.properties selects existing AppData SDK; original configuration hash unchanged. Kotlin compile and **2classes/51tests PASS** (Coordinator13, ShelvesPlayability38), zero failures/errors/skips;31/31 tasks executed. Root read successful log and both mirror XML reports. This is a verified-source mirror result, **not proof the original configuration builds**.

```powershell
.\gradlew.bat --project-dir $taskMirror --offline --no-daemon --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2048m' --console=plain :app:compileDebugKotlin :app:testDebugUnitTest --tests com.yourname.app.ui.catalog.HomeSourceShelvesPlayabilityTest --tests com.yourname.app.data.playability.PlayabilityCoordinatorTest
```

`$taskMirror` is the workspace `.gradle/retry-test-gaps-sdk-mirror-3858f850101843c7bcaab47e049ced89` path. Evidence `.gradle/retry-test-gaps-mirror-check.log`, `.gradle/retry-test-gaps-mirror-manifest.json`; XML under the mirror's `app/build/test-results/testDebugUnitTest/`. Mirror/evidence ignored and local; may be absent in another checkout. Production diff empty; whitespace check passed. No staging/commit/push, APK/device/live/full-suite/lint or independent QA/PO. Test ticket implementation complete; independent review and original-configuration verification deferred. Latest user suspension overrides DeepSeek reactivation entries.

## Explicit Retry continuation — failed/hanging prefix (2026-11-04)

User requested continuation under development-only restrictions. Developer feasibility reviewed the small original-window scheduling seam before implementation; no Analyst/Tester/PO sessions launched. `PlayabilityCoordinator.verifyProgressively` accepts a defaulted start index and actual-probe-entry callback, rotating pending scheduling without reordering canonical input, key generation, cached delivery, measurement indices or rendered cards. `HomeSourceShelves` tracks one next-index in memory under lifecycle/pass/source guards; only explicit Retry uses it, after metadata refresh confirms exact ordered-window equality. Changed metadata/order/signed URL/source revision/removal resets continuation; N2 automatic passes remain canonical. Active probes cut by a deadline count as attempted for continuation, preventing repeatedly hanging first entries from monopolizing every manual retry. No automatic queue, persisted cursor, new UI or budget/policy change.

**Developer prechecks PASS on first run:** compile and6classes/**84tests**, zero failures/errors/skips; whitespace check passed. Root read `.gradle/retry-continuation-developer-check.log` and the six generated XML reports under `app/build/test-results/testDebugUnitTest/` (ignored/overwritable).

```powershell
.\gradlew.bat --offline --no-daemon --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2048m' --console=plain :app:compileDebugKotlin :app:testDebugUnitTest --tests com.yourname.app.data.playability.PlayabilityContinuationTest --tests com.yourname.app.data.playability.PlayabilityCoordinatorTest --tests com.yourname.app.data.playability.VerificationMeasurementTest --tests com.yourname.app.ui.catalog.HomeSourceShelvesPlayabilityTest --tests com.yourname.app.ui.catalog.HomeSourceShelvesTest --tests com.yourname.app.ui.catalog.HomeSourceShelvesExpiryTest
```

**Fixture coverage:** failed-first-four then later valid item on explicit Retry; hanging initial probes cut by deadline then later candidates; canonical duplicate-M3U occurrence keys/outcome indices and immediate cached delivery; max concurrency/cancelled late completions; no automatic probes between manual actions; metadata/order/revision/removal resets; existing Home/N2 expiry behavior.

**Deferred:** independent QA/PO suspended; APK/device/live-provider/full-suite/lint NOT RUN. Existing N2 APK predates this/F3/F4/F5. Continuation lasts only in a Shelf instance, not across recreation/process restart; exact signed-URL changes intentionally reset it. This fixes unchanged-window explicit-retry starvation, not guaranteed whole-playlist traversal in one pass. Preserve8s/two probes/current TTL/abort/rate-limit policies. No staging/commit/push or user-data changes. Manual UI Retry/focus/accessibility and cancellation on devices need verification when resumed.

## F3 — Home status accessibility (2026-11-04)

User requested continuation under development-only direction; QA/Tester and PO remain suspended. Developer reviewed feasibility and changed only `HomeSourceShelves.kt` plus its playability fixture tests. Status now uses native `ACCESSIBILITY_LIVE_REGION_POLITE`; all shelf status assignments use a shared text-equality guard. Progressive per-card rendering leaves status unchanged; final result/error/incomplete messages remain available without duplicate same-text resume/cooldown writes. Status remains nonfocusable; no forced focus, manual announcements, new timer or dependency.

**Developer prechecks PASS on first run:** Kotlin compilation and3classes/**63tests**, zero failures/errors/skips (ShelvesPlayability32, Shelves18, N2Expiry13); whitespace check passed. Root read `.gradle/f3-developer-check.log` and all three final XML reports in `app/build/test-results/testDebugUnitTest/` (generated/ignored/overwritable).

```powershell
.\gradlew.bat --offline --no-daemon --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2048m' --console=plain :app:compileDebugKotlin :app:testDebugUnitTest --tests com.yourname.app.ui.catalog.HomeSourceShelvesPlayabilityTest --tests com.yourname.app.ui.catalog.HomeSourceShelvesTest --tests com.yourname.app.ui.catalog.HomeSourceShelvesExpiryTest
```

**Fixture evidence:** native live-region property, nonfocusable status, three individually released probes yield no intermediate status mutations and one final mutation, duplicate resume/cooldown suppression, incomplete/error controls remain actionable, hidden/stopped stale completions do not update status. These checks are **not proof of actual TalkBack speech or announcement timing/coalescing**.

**Deferred:** independent QA/PO (suspended; no sessions launched), TalkBack/device listening and announcement timing across multiple simultaneous source shelves, TV/touch accessibility focus order, APK/live-provider/lint/full suite. Old N2 APK does not contain F3/F4/F5. No staging/commit/push or user-data changes. F3 implementation complete; speech/runtime/independent acceptance pending.

## F4/F5 — bounded Home verification and accurate source counts (2026-11-04)

User explicitly suspended QA/Tester and PO, requested development and bug fixes. Developer only performed feasibility/implementation/prechecks; independent gates remain deferred. Existing dirty-tree/index edits and user data preserved.

**Implemented:** `HomeSourceShelves` now passes the existing8s deadline for all Home providers, including full-window M3U and single-item HLS. This bounds the previous potential multi-minute pass without adding a six-card M3U limit or changing existing abort/rate-limit/probe/TTL/concurrency policy. Already verified partial cards remain actionable. A pass cut by deadline or with an untested early-abort remainder shows incomplete status, Retry and See-all rather than claiming the whole source is unavailable; incomplete state survives return/resume. No automatic continuation queue. `publishAll` uses a separate total-count plural: source **has** N entries when >200 renders no rail, while normal count remains actual displayed cards. Resource/comment updates in `home_sources.xml` and `HomeSources.kt`.

**Developer prechecks PASS:** compilation +4classes/**66tests**, zero failures/errors/skips (ShelvesPlayability29, Shelves18, N2Expiry13, Measurement6). First attempt stopped at test compilation on a missing JUnit import; fixed before tests executed. Final log `.gradle/f4-f5-developer-check.log`; root read successful completion and all four XML reports in `app/build/test-results/testDebugUnitTest/` (generated/ignored/overwritable). Developer whitespace check passed.

```powershell
.\gradlew.bat --offline --no-daemon --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2048m' --console=plain :app:compileDebugKotlin :app:testDebugUnitTest --tests com.yourname.app.ui.catalog.HomeSourceShelvesPlayabilityTest --tests com.yourname.app.ui.catalog.HomeSourceShelvesTest --tests com.yourname.app.ui.catalog.HomeSourceShelvesExpiryTest --tests com.yourname.app.data.playability.VerificationMeasurementTest
```

**Covered by Developer fixtures:** full200 candidate window deadline with active/queued counts, partial verified focus/playability, explicit Retry/no autoqueue, HLS timeout recovery, unchanged multi-host rate-limit handling, exact200 versus >200 text, existing N2 lifecycle/expiry and N1 measurement regressions.

**Deferred independent/runtime acceptance:** QA/PO suspended (zero new sessions), APK/device/live-provider, full-suite and lint NOT RUN. Earlier N2 APK does not contain F4/F5. When resumed, confirm partial status/Retry/See-all and source counts on TV/touch, cancellation/expiry and long mixed-host playlists; do not reuse old artifact as evidence. **Residual limit:** repeated failed leading entries may still prevent reaching later entries within existing abort/deadline policy; this increment bounds waiting, not comprehensive playlist traversal. No source schema, dependency, user-data, staging/commit/push changes. F4/F5 implementation complete with independent acceptance pending, not release-approved.

## N2 — in-session TTL re-verification: source increment ACCEPTED (2026-11-04)

### Bounded N2 TV device flow — ACCEPTED

After user requested continuation, root resumed the previously approved debug-APK/TV measurement flow. Existing code unchanged since the97-test independent gate. `:app:assembleDebug` PASS (36 tasks,4 executed/32 up-to-date; `.gradle/n2-device-build.log`). APK SHA-256 `34DEDF4941158293E8D790649DD98781FDD6E9B306075D69877CB765B90190BA` installed with `adb install -r` on the existing isolated API30 TV AVD `emulator-5556`; version1.0, observed device `lastUpdateTime=2026-11-04 09:03:32` (device-reported timestamp). Primary5554 and app data retained; no preferences/cache/clock/settings manipulation.

Same independent N2 QA-001 session confirmed DPAD source-card navigation; Archive Details opened without autoplay and Back returned focus to the same card; Source Management opened and Back returned Home; force-stop/reopen retained five Archive cards. HomeVerification logs initial/reopen: Archive cache5/new0/failure1/window6,published5,total303/305 ms; Tilvids cache6/new0/failure0/window6,published6,total9/9 ms. No app crash observed in the filtered application crash evidence. These cached samples do not establish fresh verification ratios.

Evidence `.gradle/n2-device-evidence/`: `home-verification-and-crash-only.log`, install metadata, screenshots and XML window captures for Home/details/Back/management/reopen. Root read filtered logs/build outcome. **PO ACCEPTED bounded N2 device flow.** Actual real-time TTL expiry **NOT RUN** (Archive24h/Tilvids6h; no altered clock or shortened production TTL); URL-entry-specific focus **NOT RUN**. Controlled expiry/cancellation/clock cases remain offline fixture evidence, not physical runtime proof. No full-suite/lint repeats, extra source changes or release claim. Isolated5556 stopped; original5554 untouched. Commit freeze retained. Prior no-N2-artifact/device wording below is historical; this new artifact contains N2.

### Resumed root-cause correction — source increment ACCEPTED

User explicitly requested continuation after the stopping report. Analyst confirmed a focused resolution: assert the actual attached non-rail DPAD destination survives later layout (not a hardcoded feature CTA), and invalidate old pass/coalesced request before cancelling verification during same-key source replacement. Developer feasibility confirmed the existing token guard was sufficient; production correction adds invalidation before cancellation, without a new abstraction. Added held-old-pass replacement regression checks old verification/expiry inactive, no extra old probes and replacement intact. Original removal/re-add expectations retained.

Initial resumed attempt stopped at test compilation on a generic-map lookup; corrected before tests executed. Final Developer precheck **7classes/97tests PASS**, zero failures/errors/skips (`.gradle/n2-developer-correction.log`). **Fresh independent N2 QA-001** reviewed real scope and forced the same seven-class execution; one SDK access recovery retried unchanged code, then **97/97 PASS**, zero failures/errors/skips, `BUILD SUCCESSFUL`,31/31 Gradle tasks executed. No code/test edits after final passing precheck or independent QA.

Independent command (process-only JDK17/AppData SDK, scoped host cache/SDK access):

```powershell
.\gradlew.bat --offline --no-daemon --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2048m' --console=plain --rerun-tasks :app:testDebugUnitTest --tests com.yourname.app.data.playability.PlayabilityFreshnessTest --tests com.yourname.app.ui.catalog.HomeSourceShelvesExpiryTest --tests com.yourname.app.data.playability.VerificationMeasurementTest --tests com.yourname.app.data.playability.PlayabilityCoordinatorTest --tests com.yourname.app.data.playability.PlayabilityEvidenceStoreTest --tests com.yourname.app.ui.catalog.HomeSourceShelvesPlayabilityTest --tests com.yourname.app.ui.catalog.HomeSourceShelvesTest
```

Evidence `.gradle/n2-independent-qa001.log`; root read all seven generated XML reports in `app/build/test-results/testDebugUnitTest/`: Freshness4, Expiry13, Measurement6, Coordinator9, EvidenceStore22, ShelvesPlayability25, Shelves18. These reports are ignored/generated and later Gradle runs may overwrite them. Independent review found no confirmed defects in freshness/key mapping/timestamps, expiry/no-loop/cancellation, stale-route/post-resolve guards, replacement safety or focus/input preservation.

**PO ACCEPTED — N2 source increment only.** No N2 APK/device/live-provider, lint or full-suite validation; previous N1 artifact does not include N2. No staging/commit/push, dependency/schema or user-data change. Runtime behavior remains unverified; source acceptance is not release approval. The two blockers and stopping status below are historical and superseded by this resumed evidence; prior failing runs remain accurately recorded.

### Historical first implementation — stopped before independent QA

User approved proceeding to N2. Analyst inspected the real stale-card path and Developer challenged/reviewed feasibility before edits. At that stopping point the changes were uncommitted and **not accepted**; the resumed acceptance above supersedes this status:

- Coordinator full-original-window freshness/remaining TTL preserves M3U duplicate-key mapping; completed probes now receive completion-time evidence timestamps. Delivery/final freshness decisions use actual current clock.
- Home shelves retain the loaded window, schedule nearest expiry, remove stale actionable cards and coalesce revalidation. Click checks guard provider routing and the result of asynchronous Tilvids resolution. Stop/hide/launch/reload/replacement cancel work; failed probes should not create automatic retry loops. Existing TTL/probe/window/concurrency policies remain unchanged.
- Focus restoration now tracks content identity through same-frame remove/re-add updates; a small `CatalogHomeActivity.dispatchKeyEvent` integration notifies real first-down source-rail D-pad input before Home consumes it. Analyst confirmed that consumed Home events could bypass the existing `onUserInteraction` notification.
- New tests: `data/playability/PlayabilityFreshnessTest.kt`, `ui/catalog/HomeSourceShelvesExpiryTest.kt` (untracked; include in any later explicitly authorized commit).

**Developer evidence / failures:** initial attempt stopped at compile on an old private `verify` call signature; corrected before test execution. First seven-class executed run95tests:93pass/2 expiry-focus failures. Focus corrections reduced failures to one; later full95:94pass/1 original re-add focus failure. Final focused run **55tests:54pass/1failure**, no errors/skips; original removal/re-add assertions now pass. Root read latest three XML reports: expiry12/1failure, shelf-playability25/0, shelves18/0. These runs are not one combined passing suite.

Final command (process-only known JDK17/AppData SDK):

```powershell
.\gradlew.bat --offline --no-daemon --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2048m' --console=plain :app:compileDebugKotlin :app:testDebugUnitTest --tests com.yourname.app.ui.catalog.HomeSourceShelvesExpiryTest --tests com.yourname.app.ui.catalog.HomeSourceShelvesPlayabilityTest --tests com.yourname.app.ui.catalog.HomeSourceShelvesTest
```

Evidence: `.gradle/n2-developer-check.log`, `.gradle/n2-developer-focus-check.log`; latest XML in `app/build/test-results/testDebugUnitTest/` is only the final three-class55test selection (generated/ignored/overwritable).

**Two concrete remaining items:**

1. `HomeSourceShelvesExpiryTest.realDpadMoveCancelsPendingReaddRestorationBeforeFrameworkLayout:249` fails before its later-restoration assertion: it assumes UP must select the feature CTA, while Home chooses a nearest focusable control. Capture the actual resulting focused View outside the rail and require that exact View to survive later layout; do not remove the user-movement preservation assertion or alter unrelated navigation.
2. In `HomeSourceShelves.resume`, source replacement cancels old verification before removing the old mapped shelf. Invalidate its pass token before cancellation so its `finally` cannot rearm an expiry timer. This is an identified static lifecycle risk, not a claimed on-device reproduction.

**Stopping rule:** Developer stopped at the final correction cycle; root did not start more blind fixes under `.codex/WORKFLOW.md`'s three-cycle limit. N2 independent Tester and PO **NOT RUN** because preliminary gate is red. APK/device/live-provider, full suite and lint **NOT RUN** on this changed tree; previous N1 artifact and58test evidence do not validate N2. No staging/commit/push or user-data changes. Next required work is a narrowly scoped resolution of the two known items, passing targeted checks, then a fresh independent N2 Tester and acceptance evidence. This draft must not be reported as completed.

## N1 — measurement foundation (2026-11-04, Codex)

### Tilvids cold/reopen completion (2026-11-04)

User requested continuation. Root inspected the real UI entry: MainActivity `urlManageSources` opens SourceManagementActivity with the entered draft; `btnStartStreaming` instead browses source results. Same workspace-isolated API30 TV AVD5556 and unchanged APK `6A5119D8…21E26D` reused; no new build, code change or unit rerun. Same independent QA-N1-001 session analyzed/confirmed `https://tilvids.com/` through this normal product flow (20 catalogue entries and explicit unverified-playability label before confirmation). The prior bounded navigation blocker was a test-navigation issue, not established provider failure.

| Pass | Window | Cache verified | Newly verified | Failures | Deadline/abort/cancel | Published | Total pass |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Tilvids first pass | 6 | 0 | 6 | 0 | 0 | 6 | 746 ms |
| Tilvids reopen | 6 | 6 | 0 | 0 | 0 | 6 | 4 ms |

QA screenshot/hierarchy confirmed six Tilvids cards/status count; all outcomes reconcile. Archive remained enabled and separately reported cache5/failure1. First rail pre-draw72640/32325 ms was observed only after scrolling: it includes offscreen waiting and is not network/load/app-launch latency. Root read the aggregate logs in `.gradle/n1-tilvids-device-evidence/HomeVerification.log` and `HomeVerification-reopen.log`; that directory also contains analysis, registry, Home and scroll screenshots/hierarchies. Isolated5556 stopped afterward; primary5554 and user data unchanged.

**PO ACCEPTED — bounded Tilvids measurement.** No policy tuning is indicated by this sample. Proceeding to N2 design is reasonable, while broader N1 comparative claims, Archive's one failure cause and F4/large-playlist concerns stay open. No full N1 or release acceptance; commit freeze active. Prior Tilvids NOT RUN entries below are superseded only for this measured first/reopen sample, not all provider/device/error paths.

### Isolated Archive cold/warm comparison (2026-11-04)

User requested the next step after the approved TV measurements. Read-only Analyst recommended a separate clean AVD rather than removing the primary user's evidence. Root created only a new workspace-local AVD config/userdata at `.gradle/n1-cold-avds/N1ColdTV.avd`, using the existing API30 TV system image; no downloads, project SDK/config edits, primary userdata copies/clears, or new APK build. Same APK SHA-256 `6A5119D8E86228B9D6159D13EF252A2514FBF71038FC2AB2F1E51C8CEC21E26D` installed on `emulator-5556`. This is a fresh app-data context, unlike the prior primary-emulator cold boot.

Same independent QA-N1-001 session added/confirmed canonical Archive via the product UI (20 analyzed catalogue entries; UI explicitly said playability was unverified), observed first verification and reopened once:

| Pass | Window | Cache verified | Newly verified | Completed failures | Deadline/abort/cancel | Published cards | Total pass | First visible rail pre-draw |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Clean app context | 6 | 0 | 5 | 1 | 0 | 5 | 5548 ms | 1572 ms |
| Reopen | 6 | 5 | 0 | 1 | 0 | 5 | 332 ms | 55 ms |

Counters reconcile and independent hierarchy shows five Archive cards. Root read both aggregate logs. Pre-draw is relative to verification-pass creation and is not app-launch/presentation timing; the failure completed rather than being cut by the outer deadline, but its precise cause is not available in this aggregate evidence. No tuning is justified by this one sample with zero deadline cuts; it does not establish improvement against the earlier unmatched2/6 observation or a general latency guarantee.

Evidence: `.gradle/n1-cold-device-evidence/HomeVerification.log`, `HomeVerification-reopen.log`, plus screenshots/hierarchies in that directory and sibling `.gradle/n1-cold-device-evidence-*.xml/.png` files (ignored local artifacts). **Tilvids NOT RUN:** bounded source-add navigation reached URL history instead; no additional setup retries or support conclusion inferred. Isolated emulator5556 stopped after evidence; its workspace files remain. Primary5554 and its data unchanged. No source/policy changes, rebuilds or unit/lint repeats; earlier unchanged-source58-test evidence retained.

**PO ACCEPTED — bounded Archive cold/warm comparison only.** Full N1 remaining provider comparison/diagnosis remains OPEN, no automatic deadline/window change. N2 and other existing tickets unchanged; commit freeze retained.

### Authorized device follow-up (same QA-N1-001; no source correction)

User explicitly approved debug APK production and TV emulator measurement. Root `:app:assembleDebug` PASS (36 tasks, 4 executed / 32 up-to-date; `.gradle/n1-device-build.log`). APK SHA-256 `6A5119D8E86228B9D6159D13EF252A2514FBF71038FC2AB2F1E51C8CEC21E26D` installed via `adb install -r` on `emulator-5554`, API30 TV. AppData SDK lacked the existing AVD's API30 TV image; it existed in `C:/Program Files (x86)/Android/android-sdk`, used only through emulator process environment. Existing incompatible quick-boot snapshot fell back to cold emulator boot; no config edits, wipe or snapshot deletion. Cold emulator boot is **not evidence of cold application cache**.

| Provider | First captured pass | Stop/reopen | Visible cards |
| --- | --- | --- | --- |
| HLS | new verified 1/1; 1499 ms total | cache 1/1; 548 ms total; 590 ms first rail pre-draw | 1 |
| M3U | new verified 1/1; 2777 ms total | cache 1/1; 1 ms total | 1 |
| Archive | cache verified 5 + completed failure 1 / window 6; 813 ms total | cache verified 5 + completed failure 1; 248 ms total | 5 |

All outcome counts reconcile to the selected window. `HomeVerification.log` may contain a finish summary followed by the same pass's pre-draw update; these are **not separate runs**. M3U and Archive were below the viewport: their later first pre-draw values 135389 / 162256 ms include waiting for manual navigation, not network/load latency. HLS590 ms is pass-start-to-visible-pre-draw only, not app launch or actual presentation timing. Archive's cache5/6 is not proof of a new 5/6 validation rate or improvement over the earlier2/6 sample. The error cause was not diagnosed by this bounded measurement; no tuning was made.

Independent Tester traversed DOWN without activating content. `home-down3.png/.xml` confirms M3U1; `home-down6.png/.xml` confirms HLS1 / Archive5. Root inspected the initial screenshot, filtered counters and count strings. No source entries changed, caches cleared or playback started. Evidence in `.gradle/n1-device-evidence/` (ignored local artifacts), including `HomeVerification.log`, `home-reopen.png`, navigation captures and XML. Existing owned headless AVD remains running; no user data removed.

**PO ACCEPTED — measurement foundation and bounded TV evidence only.** No new QA correction round; no compile/unit repeat after unchanged-source device phase. Full N1 fresh comparative measurement, ratio improvement and any window/deadline adjustment remain OPEN. Tilvids, on-device deadline/cancellation, launch latency and other form factors NOT RUN. N2 and existing tickets unchanged. No commit/push; earlier pending-device/PO wording below is historical pre-follow-up status.

**Scope:** user approved the analysis recommendation to instrument first, then tune using evidence. Read-only Analyst reviewed the flow; Developer confirmed feasibility before edits. Existing DeepSeek working-tree/index changes were preserved. This is partial N1 implementation, not proof of improved verification ratio.

- Added `data/playability/VerificationMeasurement.kt`: immutable run-local per-item outcome snapshots, monotonic total duration, published-card count and nullable first visible attached-card rail pre-draw duration. Outcomes distinguish cache/new verified, completed failure, active/queued deadline, queued early-abort/rate-limit, active/queued lifecycle cancellation. Untested items never become failed evidence.
- `PlayabilityCoordinator.verifyProgressively` now owns the optional existing page deadline so termination can be classified. Archive/Tilvids still use 8 s and six candidates; concurrency remains two and probe budget 6 s. M3U/HLS retain existing behavior. No TTL, persistence schema, favorite/progress or source policy change.
- `HomeSourceShelves` exposes memory summaries and bounded debug-only `HomeVerification` diagnostics containing provider enum and aggregate fields only. Pre-draw listeners are removed on successful observation, stop or replacement. Timing starts at pass creation (includes hydration/cache), **not cold/warm app launch**; visible pre-draw is not presentation proof. Future device evidence must state this boundary.
- Developer initial run: compilation passed, **55/58 tests passed**. Three new shelf fixtures exposed Main.immediate cancellation propagation allowing queued probes to start during teardown, plus fixture visibility assumptions. Parent-pass `ensureActive` guard and explicit fixture frame/visibility setup corrected those failures. Final same-scope run **58/58 PASS**, zero failures/errors/skips.
- **Independent QA-N1-001:** fresh Tester reviewed outcomes, cancellation, diagnostics, observer lifecycle and focus regressions. Initial test attempt stopped before execution because sandbox could not access host SDK. Same unchanged-code QA session retried with scoped host SDK/cache access; `--rerun-tasks` compiled and executed **58 tests, zero failures/errors/skips**, PASS. This environment retry is not a correction round.

Independent command (process-only JDK17 and SDK environment):

```powershell
.\gradlew.bat --offline --no-daemon --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2048m' --console=plain --rerun-tasks :app:testDebugUnitTest --tests 'com.yourname.app.data.playability.VerificationMeasurementTest' --tests 'com.yourname.app.data.playability.PlayabilityCoordinatorTest' --tests 'com.yourname.app.ui.catalog.HomeSourceShelvesPlayabilityTest' --tests 'com.yourname.app.ui.catalog.HomeSourceShelvesTest'
```

XML evidence: `app/build/test-results/testDebugUnitTest/` — measurement 6, coordinator 9, shelf-playability 25, shelves 18; root read all four reports. Reports are generated/ignored and may be overwritten by later Gradle runs. Root tracked diff whitespace check passed (line-ending normalization warnings only).

**NOT RUN / acceptance pending:** APK/device/live-provider checks, measured ratio or first-card latency on real sources, launch timing, full suite and lint. No PO call while mandatory device measurement remains missing. No APK/commit/push or staging performed. **Next owner:** collect provider-level counts and durations with the debug aggregate diagnostics; only then decide window/deadline tuning and revalidate. N2 and existing F3/F4/F5/QA tickets remain open; N1 does not close the M3U/HLS unbounded-page concern or session TTL decay.

## V3-AVAILABILITY-001 — provider playability + TTL foundation (2026-11-03)

User direction: continue from `41b3592` without rewriting the registry, content-identity or metadata stores; build provider-specific current-playability verification and a TTL foundation as a small step; metadata/catalogue analysis must never count as playability proof; preserve favorites and progress; do not implement all of V3 at once.

**Implemented** — new package `data/playability`; no existing production file modified:

- `Playability.kt` — `PlayabilityState {UNKNOWN, VERIFIED, FAILED}`, `PlayabilityEvidence {STREAM_PROBE, MANIFEST_PROBE}` with **no metadata member by design**, `PlayabilityRecord.isFresh` (VERIFIED only, clock-skew safe, strict `now - checkedAt < ttl`) and `PlayabilityTtl.of(provider)` as the single policy point.
- Provisional TTLs: ARCHIVE 24h (durable identifier), TILVIDS 6h, M3U 30min, HLS 15min (volatile/signed playlist URLs). The exact policy is still undecided; these are placeholders.
- `PlayabilityVerifier.kt` — `PlayabilityVerifier` + `DefaultPlayabilityVerifier` with per-provider bounded probes: stream probe is `GET` with `Range: bytes=0-0` and the body is never read (`200/206` ⇒ VERIFIED); manifest probe reads ≤64KiB and validates through the existing `M3uCatalogRepository` (`⇒ MANIFEST_PROBE`); ≤5 redirects, https→http downgrade rejected, 10 s connect/read with a 15 s overall deadline, disconnect on cancellation; failures map onto `ArchiveErrorKind` (401/403 ACCESS, 404/410 UNAVAILABLE, 429 RATE_LIMIT, timeout TIMEOUT, else NETWORK). Archive and Tilvids reuse the existing repositories instead of new parsers.
- `PlayabilityStore.kt` — in-memory, 256-entry synchronized LRU keyed by source + content: `record/get/isFresh/fresh/prune/removeSource/size`. Deliberately not persisted in this step.
- Tests — 22 new (`PlayabilityTest` 4, `PlayabilityVerifierTest` 13, `PlayabilityStoreTest` 5): TTL boundaries and skew, FAILED/UNKNOWN/evidence-less never fresh, stream/manifest verifications, every failure kind, redirect cap, oversized manifest, cancellation, catalogue-listing-rejected-as-manifest, LRU/prune/removeSource and a 2,000-operation concurrency check.

**Gate (root-executed):** compile PASS, **43 classes / 340 tests / 0 failures / 0 errors / 0 skipped**, lint **0 errors / 60 warnings**. Log `app/build/gate-20261103-v3av2.log`.

**Pre-existing red test found and repaired.** The first full-suite run failed on `CatalogActivitiesTest.dpadMovesBetweenCardsActivatesDetailsAndBothHeaderActionsWithoutTrap`: it still expected `ArchiveCatalogActivity` from the header action, but `41b3592` changed that path to open `SourceManagementActivity` first when no Archive source is registered. **The committed tree at `41b3592` was therefore red** — its checks were scoped, not full-suite. Fixed test-only (+18/−1) with a stricter assertion (component + exact `source.registry.url` extra), and a second test now covers the saved-registry case (opens `ArchiveCatalogActivity`, no URL extra). Production untouched.

**Lint drift:** 44 → 60 warnings (0 errors) since `41b3592`; the new increment adds none of its own.

**NOT RUN:** any device/emulator check (this increment has no UI wiring), real-network probes of the verifiers, persistence across process death, and catalogue integration.

**Remaining V3 work (in order):**
1. Wire `PlayabilityStore` + verifier into the catalogue: hide content without fresh evidence, re-verify on expiry, explicit offline/Retry states.
2. Give M3U/HLS a **stable `contentKey`** — it currently falls back to the volatile `item.id` (signed URL).
3. Persist availability (AtomicFile, or Room in a later migration) with reconciliation when registry revisions change.
4. Decide the real per-provider TTL policy and replace the provisional constants.
5. Add a bounded re-verification budget (page/job caps) instead of per-card probing.
6. Independent Tester + PO review of this increment.
7. Triage the 16 lint warnings inherited from `41b3592`.
## V3-AVAILABILITY-002 — gate M3U/HLS catalogue cards on fresh evidence (2026-11-03)

Small step after V3-AVAILABILITY-001: put the verification pipeline behind the catalogue **only for the direct-URL providers** (M3U, HLS). Archive and Tilvids are deliberately unchanged — verifying them per card would add a metadata round-trip per item, which is a later increment.

- `PlayabilityKey.kt` — stable source-scoped keys: `archive:<id>`, `tilvids:<uuid>`, `hls:<sourceKey>`, and `m3u:<sourceKey>#sha256(lowercased scheme://host + path + normalized title)`. Query and fragment are deliberately excluded, so a re-signed or cache-busted URL keeps its evidence; a changed title/path/source key produces a different key; duplicate bases get a deterministic `#<index>` suffix.
- `PlayabilityCoordinator.kt` — `ensureFresh` returns only items with fresh evidence, verifying the rest with `Semaphore(2)` (≤2 concurrent, ≤`MAX_ITEMS` per call), skipping records that are already fresh, re-verifying stale ones, storing every outcome with the call clock, mapping unexpected verifier throws to FAILED/NETWORK (never evidence), and propagating cancellation so no probe starts after cancel.
- `HomeSourceShelves.fetch()` — after the load and the existing `current()` guard: `gatesPlayability(source)` (M3U/HLS only) → status `home_sources_verifying` → `ensureFresh` → cards built only from verified items; if a gated shelf loaded items but none verified, the shelf shows `home_sources_none_playable` plus the existing Retry. Rail stays at child index 3, and the load/cooldown/2-job/focus/`setBusy` behaviour is untouched.
- Strings: `home_sources_verifying` = "Oynatılabilirlik doğrulanıyor…", `home_sources_none_playable` = "Bu kaynakta oynatılabilir içerik bulunamadı."

**Gate (root-executed):** compile PASS, **46 classes / 353 tests / 0 failures / 0 errors / 0 skipped**, lint **0 errors / 60 warnings**. Log `app/build/gate-20261103-v3av002.log`. The 16 legacy `HomeSourceShelvesTest` methods are byte-identical (the file is not in the diff).

**Accepted deviation (explicit decision):** `LocalCatalogHomeFixture` in `CatalogActivitiesTest.kt` gained one override of the new production seam `createPlayabilityCoordinator()` that always answers VERIFIED. Without it those legacy tests would hit the network and render zero cards. Accepted because (a) it uses the same production seam rather than a test-only hack, (b) no assertion was changed, and (c) the real gate is covered by `HomeSourceShelvesPlayabilityTest` (1-of-3 verified, all-fail + Retry, verifying status, HLS both ways, Archive/Tilvids never probing). The trade-off is that legacy screen tests no longer exercise the gate — recorded, not hidden.

**Known limitation to fix before this can ship (highest priority next):** a gated shelf with 10 dead entries can keep "Oynatılabilirlik doğrulanıyor…" for up to ~75 s (10 items ÷ 2 concurrent × 15 s deadline). The catalogue should reveal already-fresh cards immediately and update as verification lands, and the catalogue-time probe budget should be shorter than the background budget.

**NOT RUN:** any device/emulator observation (no APK was built), real-network probes through the app, process-death behaviour, Archive/Tilvids gating, and persistence of evidence.

**Remaining V3 work (updated):**
1. Progressive reveal + shorter catalogue-time probe budget (blocks any device acceptance of this increment).
2. Gate Archive and Tilvids once a per-item metadata budget exists.
3. Persist availability with reconciliation on registry revision changes.
4. Decide the real per-provider TTL policy.
5. Stable content identity for M3U/HLS beyond the key (the `ContentId` remains pending).
6. Independent Tester + PO review of AVAILABILITY-001/002.
7. Triage the 16 lint warnings inherited from `41b3592`.
## V3-AVAILABILITY-003 — progressive reveal + short catalogue probe budget (2026-11-03)

Closes the latency problem recorded against AVAILABILITY-002 (a gated shelf with 10 dead entries could hold "Oynatılabilirlik doğrulanıyor…" for ~75 s).

- `ProbeBudget(connectMillis, readMillis, totalMillis)` with `DEFAULT` (10 / 10 / 15 s) and **`CATALOGUE` (3 / 3 / 6 s)**; `DefaultPlayabilityVerifier` applies the budget to the connection timeouts and the overall deadline. No other probe semantics changed.
- `PlayabilityCoordinator.verifyProgressively` — additive alongside `ensureFresh`: items already holding fresh evidence are delivered **before any probe starts**, verified items are delivered as they complete (source order preserved by the caller), failures are never delivered, and **4 consecutive failures abort** the remaining probes (`ABORT_AFTER_FAILURES`) so a dead page cannot stall the shelf. Cancellation stops both probing and delivery; every completed outcome is still stored.
- `M3uCatalogAdapter.submit(newItems)` — additive; pure appends use `notifyItemRangeInserted()` so existing holders and their focus survive, with a full reset only for reorders (justified suppression of `NotifyDataSetChanged` there).
- `HomeSourceShelves.fetch()` (gated M3U/HLS only) — renders already-fresh cards immediately, then grows the list as verification lands, keeping a focused card focused through a `pendingUpdateFocus` token that survives the layout pass. Rail index 3, the load/cooldown/2-job limits, `current(version)` guards, stop/hide cancellation and `setBusy` are unchanged.
- `CatalogHomeActivity.createPlayabilityCoordinator()` builds the real verifier with `ProbeBudget.CATALOGUE`.

**Gate (root-executed):** compile PASS, **46 classes / 363 tests / 0 failures / 0 errors / 0 skipped**, lint **0 errors / 60 warnings**. Log `app/build/gate-20261103-v3av003b.log`.

**Two defects the gate caught and that were fixed (not waived):**
1. **Focus loss on progressive update** — `aFocusedCardKeepsFocusWhenAPendingCardVerifies` failed with an NPE because `notifyDataSetChanged()` invalidated the focused holder and the restore token was cleared before the following layout pass detached it. Fixed in production: token armed before the list swap, kept while `rail.isLayoutRequested`, one-shot `restoreUpdateFocus` after the pass, plus range-insert for appends. The test was not modified.
2. **Lint `NotifyDataSetChanged`** (60 → 61) — the append path was converted to a range insert; the reorder fallback keeps a justified, commented suppression, so the count is back to 60.

**Effect:** fresh cards appear instantly (repeat visits within TTL are immediate), and a shelf of dead links gives up after 4 failures instead of waiting ~75 s.

**NOT RUN:** any device/emulator observation (no APK built), real-network probe timings, Archive/Tilvids gating, persistence across process death, and independent Tester/PO review.

**Remaining V3 work (updated):**
1. Device pass on a real build (M3U + HLS shelves: verifying → progressive cards, dead shelf → none-playable + Retry, focus stability, no autoplay).
2. Gate Archive and Tilvids once a per-item metadata budget exists.
3. Persist availability with reconciliation on registry revision changes.
4. Decide the real per-provider TTL policy.
5. Stable `ContentId` for M3U/HLS beyond the store key.
6. Independent Tester + PO review of AVAILABILITY-001/002/003.
7. Triage the 16 lint warnings inherited from `41b3592`.
## DEVICE CHECK — V3-AVAILABILITY gating (2026-11-03, TV emulator, root-executed)

First device observation of the playability gate. Artifact `DDDF64E1BE881BAB19E32593B18F9EE0B0B209B56F88B6CC1181D1CFBDAEE7D1`, installed on `emulator-5554` (`lastUpdateTime 2026-11-03 13:52:24` GMT). Evidence: `app/build/dev-av003/`.

Setup: the registry already held one enabled M3U source (`raw.githubusercontent.com` playlist, 1 catalogue entry). An HLS source (`test-streams.mux.dev/x36xhzz/x36xhzz.m3u8`) was added through the product's own flow — URL → `Adresi analiz et` → `Onayla ve kaydet`. The analysis text explicitly said "Örnek/ilk sayfa analizi: 1 katalog girdisi · **Oynatma doğrulanmadı**", i.e. analysis is not treated as proof.

| Check | Observed |
| --- | --- |
| M3U shelf | Heading `M3U · raw.githubusercontent.com`, status `Kaynaktan en fazla 10 içerik`, card `The Beverly Hillbillies - S01E01: The Clampetts Strike Oil (1962)` |
| HLS shelf | Heading `HLS · test-streams.mux.dev`, status `Kaynaktan en fazla 10 içerik`, one card (placeholder art, title = source label) |
| Gating | Only verified items rendered; no card appeared before its evidence existed. At ~2 s the single-item M3U shelf already read "ready" and the card was present by the next dump — the `home_sources_verifying` transient is shorter than a UIAutomator dump on this content, so it was not captured as text |
| Focus | Launch focus sat on the `Kaynaklar` CTA (measured at 0.9 s, 1.8 s, 3.8 s, 6.8 s and 10.8 s); DOWN traversal went CTA → Continue card → `Tümünü gör` → MyList card → **M3U verified card** → **HLS verified card** → footer, with no bounce to the top |
| No autoplay | Resumed activity stayed `CatalogHomeActivity`; zero `ArchivePlayerActivity` entries after launch, traversal and shelf renders |

Correction kept for the record: one early probe reported "no focused node at 9 s" and a DOWN that landed in the navigation rail; a repeat time-series showed the CTA focused from 0.9 s onward, so that was a UIAutomator focus-read artifact, not a product regression.

**NOT RUN:** the dead-shelf early-abort path (a playlist whose entries all fail could not be produced without a crafted file, so `ABORT_AFTER_FAILURES` stays unit-covered only), TTL reuse across process death (the store is in-memory by design), the phone form factor, real-network probe timing distribution, and any device run of Archive/Tilvids gating (not implemented).
### QA-020 — independent review of the uncommitted increments (2026-11-03)

Fresh independent Tester, read-only, on the uncommitted tree over `41b3592`. Evidence `app/build/qa020/`.

- **G1 PASS** — the mandated command exited 0 but its first invocation was fully UP-TO-DATE (lint XML predated the run), so the Tester forced `--rerun-tasks` for tests (31/31 executed) and lint (26/26). Its own counts from the XML: **46 classes / 367 tests / 0 failures / 0 errors / 0 skipped**, lint **0 errors / 60 warnings**, no issue in any changed file.
- **G2 PASS** — 21 entries, expected files only; no Room/schema/DAO/entity, `SourceRegistryStore`, `ContentIdentity`, favorites/progress/hidden changes; no build or dependency change; `home_sources.xml` has 0 cap-language hits; no dangling `HomeSources.MAX_ITEMS` (the remaining `MAX_ITEMS` constants belong to the M3u/Tilvids repositories); `MAX_SOURCES` untouched; every changed assertion is still exact equality.
- **G3 PASS with one LOW gap** — reviewed tests would fail on a real regression (10→15, 60-card rail, 201-item branch, resume guard).
- **G4 PASS** — `PlayabilityEvidence` has only stream/manifest members (locked by a test); `isFresh` is false for FAILED/UNKNOWN, null evidence, clock skew and exactly-at-TTL; the CTA path reaches no playability call.

**Findings:** F1 (LOW) the ceiling is not exercised — `OnlyUpToTheShelfCeiling` feeds 15 items so deleting the clamp still passes; F2 (LOW) the CTA test's "nothing is probed" comment is not asserted; F3 (LOW, pre-existing) the shelf status is not an accessibility live region while 11 other status views are `polite`; F4 (risk) up to 200 probes per shelf at a 6 s envelope, and the abort needs 4 *consecutive* failures, so a pathological shelf can probe for roughly 10 minutes in the background.

F1 and F2 were returned to the Developer as test-only fixes. F3 and F4 are recorded as open items, not silently changed.

**NOT RUN by QA-020:** device/emulator, real network, D-pad, TalkBack, process death.
**F1/F2 closed (test-only, 2026-11-03):** `PlayabilityCoordinatorTest.probesRunAtMostTwoAtATimeAndOnlyUpToTheShelfCeiling` now feeds `MAX_SHELF_ITEMS + 50` (250) items and asserts exactly **200** rendered *and* probed, so deleting the clamp fails the test; the 201-item CTA case moved to `HomeSourceShelvesPlayabilityTest.sourceAboveSafetyCeilingRendersNoRailOffersTheFullListAndIsNotProbed`, which keeps every previous assertion and adds `PlayabilityFixture.calls.isEmpty()`. Re-gate after the change: **46 classes / 367 tests / 0 failures / 0 errors / 0 skipped**, lint **0 errors / 60 warnings**.

**Still open (recorded, not silently changed):** F3 the shelf status is not an accessibility live region while 11 other status views are `polite` (pre-existing; needs a product decision because a changing count must not spam TalkBack); F4 up to 200 probes per shelf at a 6 s envelope with an abort that needs 4 *consecutive* failures — a mixed page can probe for ~10 minutes in the background (demand-driven verification is the candidate fix); F5 the CTA branch reads "Bu kaynakta 201 içerik gösteriliyor." while showing zero cards, so a separate wording ("… içerik var") is needed for that branch.
### PO review of the two increments (2026-11-03)

- **V3-AVAILABILITY-001/002/003 — REJECTED.** Decisive defect **F6**: cards rendered during the progressive pass are inert. `play()` (`HomeSourceShelves.kt:281`) returns while `shelf.request.isActive`, and the whole verification pass runs inside that same job (`fetch` ~:169, `revealProgressively` ~:200–211), so every card shown mid-pass is unclickable until the last probe finishes — up to ~10 minutes at the 200 ceiling, with no user feedback. Root confirmed the code paths. Everything else in the increment passed the PO's inspection: evidence vocabulary, strict TTL/skew, probe bounds, the M3U/HLS gate and abort-after-4.
- **SHELF-CAP-001 — ACCEPTED**, implementation-level only, for these increments: `MAX_ITEMS` gone, 200 safety ceiling, true-count plural, >200 → no rail / zero probes / "Tümünü gör", empty-shelf re-entry fixed, independent 46/367 gate. Not device acceptance.
- **F3, F4, F5 do not block** and are filed as tickets: the shelf status is not an accessibility live region (needs a product decision so a changing count cannot spam TalkBack); a pathological 200-item pass can probe ~10 minutes (page-deadline / demand-driven verification — made worse by F6); and on the >200 branch the copy reads "… içerik gösteriliyor." while the shelf shows no cards (a "… içerik var." wording is agreed).
- **F6 fix in progress**: separate the load job from the verification job, make `play()` depend on an explicit loading flag rather than the verification job, cancel/supersede correctly, keep `setBusy` tied to loading, and add a test that clicks a verified card **while the pass is held open** and asserts the launched intent.
### QA-021 — independent verification of the FINAL revision (2026-11-03)

Closes the gap the PO flagged (QA-020 predated the F1/F2/F6 edits). Fresh read-only Tester; evidence `app/build/qa021/`.

- **G1 PASS** — the mandated run came back fully UP-TO-DATE, so it was rejected as evidence and a forced `--rerun-tasks` gate ran 37/37 tasks (BUILD SUCCESSFUL). Independent counts: **46 classes / 368 tests / 0 failures / 0 errors / 0 skipped**, lint **0 errors / 0 fatal / 60 warnings**, none in a changed production file.
- **G2 PASS — F6 verified fixed.** The load is assigned to `request` (`:182`), `loading` clears at `:200`, and verification is launched as a separate `lifecycleScope` job at `:209`, so the pass no longer lives inside the load job; `play()` guards on `shelf.loading` and `shelf.action` only (`:307`) and never on `verify`; `fetch` cancels a prior `verify` (`:176`), `stop` cancels request/verify/action/capture and clears `loading` (`:425-426`), and shelf replacement cancels verify/action. `updateImages()` (`:351`) ignores verification, so the rail is not left busy. The new test `aVerifiedCardIsPlayableWhileTheProgressivePassIsStillVerifying` holds the pass open, clicks a rendered card and asserts the player intent — it would fail on the pre-fix placement (inferred, because that revision is not in git).
- **G3 PASS** — F1 feeds 250 items and asserts exactly 200 rendered *and* probed; F2 asserts zero probes on the >200 CTA path plus no rail/CTA visible.
- **G4 PASS** — order, focus preservation, count-written-once, empty-shelf re-entry, abort-after-4, ≤2 concurrent probes and the >200 path all executed green; the 21-file diff is the same set as QA-020 with no Room/registry/identity/favorites/progress/Gradle change.

**QA-021 findings:** LOW — no direct assertion that a fresh `fetch` or a shelf replacement cancels an in-flight verify (code is correct statically; the stop-mid-pass path runs unasserted). INFO — a stale "≤10 cards" comment in `M3uCatalogAdapter.kt:24`. INFO — the docs still described F6 as "fix in progress" at review time (corrected by this entry). F3/F4/F5 remain open tickets, unchanged.

### PO re-review after the F6 fix (2026-11-03)

- **F6: CLOSED.** The PO read the code directly: `Shelf` carries `request`/`verify`/`action` + `loading` (`HomeSourceShelves.kt:46-60`), `loading` is set at `:180` and cleared at `:200`, `verify` runs as its own `lifecycleScope` job at `:209`, the `play()` guard at `:307` has no `verify` term, the cancel paths are `:176`/`:100`/`:425-426`, busy clears at `:351`, and the click path reaches `play` through the adapter at `:253`. The new test (`HomeSourceShelvesPlayabilityTest:157-178`) holds the pass open (gate uncompleted, `calls == ["b"]`), asserts the card is enabled and that `performClick` starts `ArchivePlayerActivity` — accepted as a real regression guard. "Would fail pre-fix" stays an inference because that revision is not in git.
- **Verdict: increment A ACCEPTED** — this increment only, not a release.
- **Corrections recorded:** the device check is corroborative only and cannot attest F6 (the window is ~1 s); and the claim "0 hits for `en fazla 10`" is **non-probative**, because that string no longer exists in resources at all — the probative part is that the rendered status matches `home_sources.xml:12`.

**Open tickets (non-blocking, unchanged):** F3 the shelf status is not an accessibility live region while 11 other status views are `polite`; F4 a pathological 200-item pass can probe ~10 minutes (page deadline or demand-driven verification); F5 the >200 branch says "… gösteriliyor." while showing no cards (agree "… içerik var."); QA-021-LOW no assertion that a fresh `fetch` or shelf replacement cancels an in-flight `verify`.

**NOT RUN:** device click-during-pass, dead-shelf abort on device, 200-item timing, >200/F5 copy on device, phone form factor, TalkBack, real-network probe timing, release build; and no commit (frozen) — the evidence is uncommitted and therefore not commit-reproducible.
### Device check of the final build (2026-11-03, TV emulator, root-executed)

Artifact `D8ED33EA6BAB66F721A598D945B0FCCCAABA380C1B67E5A91ACDD55E20040B6F`, installed on `emulator-5554` (`lastUpdateTime 2026-11-03 14:57:33` GMT); `emulator-5556` also updated. Evidence `app/build/dev-final/`.

- The shelf status now reads **"Bu kaynakta 1 içerik gösteriliyor."** for the HLS shelf, and the old **"en fazla 10"** string has **0 matches** in the dumped hierarchy.
- Both gated shelves still render only verified cards (M3U `The Beverly Hillbillies…`, HLS one card).
- Clean launch (no touch) focuses the `Kaynaklar` CTA, DOWN moves to the Continue card and then to `Tümünü gör`; resumed activity stayed `CatalogHomeActivity` with **0** `ArchivePlayerActivity` entries — no autoplay.
- **Measurement note:** an earlier probe that reported "no focused node / DOWN goes to the nav rail" was taken **after a programmatic swipe**, which clears focus; the clean-launch series shows the CTA focused and DOWN reaching content. Recorded so it is not mistaken for a regression.

**NOT RUN on device:** the F6 click-during-pass scenario (a one-entry shelf verifies in about a second, so the mid-pass window is not observable without a deliberately slow source — it stays unit-covered by the new test), the >200 CTA path and its D-pad reach, the empty-shelf re-entry visual, real-network probe timings, Archive/Tilvids gating, TalkBack.
## SHELF-CAP-001 — remove the 10-item display cap (2026-11-03)

User direction: "bu on sınırını kaldır, saçma olmuş" — the per-shelf 10-item limit is nonsense and must go. Analyst design review ran first (the process correction recorded today), then Developer implemented.

**User decisions taken into the design:** the 10-item cap is removed; a single **safety ceiling of 200** remains and is never written into UI text; the ready status shows the real count; a source with **more than 200 items does not render a rail** and instead offers **"Tümünü gör"** into the provider's existing full-list screen.

Implemented:

- `HomeSources` — `MAX_ITEMS` deleted; `MAX_SHELF_ITEMS = 200` documented as a safety net; `load()` returns the provider's natural page (ARCHIVE ≤20, TILVIDS ≤20, M3U ≤2000, HLS 1) so the true count is known. `MAX_SOURCES` untouched.
- `HomeSourceShelves` — `loaded.size > MAX_SHELF_ITEMS` routes to `publishAll`: **no rail**, status = count, `Tümünü gör` at shelf child 4 (rail stays at child 3), and **zero probes**. Otherwise the progressive rail path is unchanged. CTA intents reuse existing screens — ARCHIVE → `ArchiveCatalogActivity`, TILVIDS/M3U/HLS → `SourceResultsActivity(url)`; no new activity.
- Count text — `plurals/home_sources_count` rendered through `getQuantityString(...)` as "Bu kaynakta N içerik gösteriliyor.", written **once** at publish; `home_sources_ready` ("Kaynaktan en fazla 10 içerik") deleted. While verifying the status stays `home_sources_verifying` with no digit, so the number can never change after it is shown.
- `PlayabilityCoordinator` — both bounds now use `MAX_SHELF_ITEMS` (2 concurrent, abort-after-4 unchanged); a shelf routed to the CTA path is not probed on Home.
- `CatalogIndexStore` — keeps its own `MAX_ROWS_PER_SOURCE = 10`; the 512 KiB file budget stays safe, and the index deliberately holds fewer rows than a long rail can show.
- **Analyst-found regression fixed:** `resume()` no longer rewrites a legitimately empty shelf's status to the ready text on re-entry (`items.isNotEmpty()` guard, never formats 0), so `home_sources_no_items` survives leaving and returning to Home.

**Gate (root-executed):** compile PASS, **46 classes / 367 tests / 0 failures / 0 errors / 0 skipped**, lint **0 errors / 60 warnings**. `home_sources.xml` contains **no** cap language (`en fazla` / "10 içerik" = 0 matches).

**Tests:** 15 assertions updated to the new contract (10 → 15 items/status, coordinator bound renamed) and 4 added — a 201-item source renders no rail and exposes the CTA, an empty-ready shelf keeps `home_sources_no_items` across re-entry, the verifying status has no digit and the count appears once, and a 60-item rail renders 60 cards. Kept unchanged: loading/no_items/empty/rate_limit/read_error, verifying/none_playable/abort-after-4, `CatalogIndexStoreTest`, `M3uCatalogRepositoryTest` (2000 parser bound), the URL-results limits and `CatalogShowcaseTest`. No assertion was weakened — every changed one is still exact equality.

**Risks:** a >200 shelf reuses the count plural with no separate CTA sentence (no wording was specified); the CTA path's count is not persisted across process death; verification latency at the 200 ceiling can reach minutes in the worst case; the progressive reveal is O(n²) at large n; `PlayabilityStore` (256 entries) can evict under several large shelves.

**NOT RUN:** any device/emulator observation of the new text, rail-vs-CTA routing, "Tümünü gör" navigation, or the empty-shelf re-entry fix; and independent Tester/PO review.
## V3-AVAILABILITY-004 — gate ARCHIVE and TILVIDS shelves (2026-11-03)

Analyst design first, then Developer. The cost fact that shaped it: on these providers a verification is **two** requests per item (Archive `GET /metadata/<id>` + `Range: 0-0` probe; Tilvids `GET /api/v1/videos/<uuid>` + manifest/range probe), so a 20-item shelf would cost ~41–61 requests and 4–10 MB of JSON. Verifying the whole page was rejected.

User decisions: window = the provider's **first 6** items; when a pass yields nothing **because the deadline elapsed**, show a new string rather than the false "no playable content".

Implemented:

- **Whole-item budget** — `PlayabilityVerifier.verify` wraps the resolution seams *and* the probe in `withTimeout(budget.totalMillis)`; timeout ⇒ `FAILED(TIMEOUT)` with null evidence. Previously the resolution leg sat outside the budget, so one Archive item could hold a concurrency permit for ~31 s.
- **All four providers gated** — Archive evidence = resolved descriptor + `200/206` on the resolved download URL (`STREAM_PROBE`); Tilvids = fresh detail + `.m3u8` manifest (`MANIFEST_PROBE`) or `.mp4` range probe (`STREAM_PROBE`). The evidence enum still has **no metadata member**, so a catalogue listing can never satisfy the gate.
- **Window = 6** (`HomeSources.VERIFY_WINDOW`) for ARCHIVE/TILVIDS only, revealed progressively; the count equals the revealed cards and a larger page offers **"Tümünü gör"** (Archive → catalogue, Tilvids → source results). M3U/HLS keep the previous full-page behaviour and the >200 no-rail CTA.
- **429 is not hammered** — a `RATE_LIMIT` mid-pass aborts the pass (`PlayabilityCoordinator.onRateLimited`, single-origin only) and arms the shelf cooldown from `Retry-After` (or 30 s); a Retry press inside that window performs zero loads and zero probes.
- **Process-scoped coordinator/store** — `CataloguePlayability` holds the coordinator and `PlayabilityStore` at application scope and `CatalogHomeActivity` returns it, so an activity recreation (phone rotation) reuses fresh records instead of re-probing.
- **Deadline** — an 8 s single-origin pass deadline publishes the verified prefix; if nothing was proven *because of the deadline*, `home_sources_verify_timeout` ("İçerikler doğrulanamadı · Yeniden dene") is shown instead of the false `none_playable`.

**Gate (root):** compile PASS, **46 classes / 378 tests / 0 failures / 0 errors / 0 skipped**, lint **0 errors / 60 warnings**.

**QA-022 (fresh independent Tester, read-only)** — rejected a fully UP-TO-DATE run, forced `--rerun-tasks` (37/37) and reproduced **46 / 378 / 0 / 0 / 0** and lint 0 errors / 60 warnings. G2 PASS on all six constraints with `file:line` evidence (whole-item budget, four-provider gating with no metadata evidence, window only for ARCHIVE/TILVIDS with M3U/HLS unchanged, 429 abort + cooldown + zero-probe retry, process-scoped store, 8 s deadline with the new string). G4 PASS: 21 tracked files (+2448/−61) plus the untracked `CataloguePlayability.kt`; no Room/schema/DAO/entity, registry, identity, favorites/progress or Gradle change; `home_sources.xml` gained the new string and lost nothing.

### QA-024 — fresh independent round on the follow-up tree (2026-11-04)

Required by the PO as a precondition for any future commit, because QA-023 predated the fixes. Fresh read-only Tester; evidence `app/build/qa024/`.

- **G1 PASS** — the plain run was 35/37 UP-TO-DATE and was rejected; the forced `--rerun-tasks` gate ran 37/37 (BUILD SUCCESSFUL, 3m58s) and produced **47 classes / 403 tests / 0 failures / 0 errors / 0 skipped**, lint **0 errors / 68 warnings** with none in a changed file. (The harness reported exit 1 only because an SDK stderr warning becomes a PowerShell `NativeCommandError`; Gradle's own status is 0.)
- **G2 PASS (8/8)** — every new test fails its targeted mutation, so the four original QA-023 gaps are now genuinely pinned: both coordinator hydrate points, both shelf flush points, plus the future-dated, unsorted-hydrate, byte-guard, record-cap, short-write and `.bak` cases. Note the +61 s test pins `isFresh`, not the removed dead skew branch.
- **G3 PASS** — no skew branch or constant remains; the encoder owns `MAX_RECORDS`; >128 KiB returns null before writing with the previous file intact; the staged `.new` length check prevents a short commit; exactly one write-side byte guard.
- **G4 FAIL (LOW, test gap)** — the 300-record test asserts only count and readability; QA proved that changing `takeLast(256)` to `take(256)` still passes, so **newest-256 retention is not pinned** even though the code sorts before taking.
- **G5 PASS** — 21 tracked files (+2703/−62), 24 porcelain entries, the same three untracked files, no Room/schema/DAO/entity, registry, identity, favorites/progress or Gradle change; the warm-start correction is present.

**Follow-up after QA-024 (2026-11-04):** QA-024-01 was a real defect — `MAX_CONTENT_KEY` was enforced only on decode, so a content key longer than 200 characters would make the next hydrate throw and **drop the entire snapshot**. `encode` now **skips** such keys instead of letting them poison the file: every length-valid record is still written, so a skipped one cannot hide a valid sibling, and the skipped key is unrepresentable in the format the reader accepts. QA-024-02 is closed by seeding 300 strictly increasing `checkedAt` values and asserting the retained set is exactly the **newest** 256 (the `take(256)` mutation now fails). The byte-guard test was rewritten to drive the encoder directly with 256 distinct 200-character multi-byte keys (each within the key limit at 393 UTF-8 bytes) so the serialised JSON genuinely exceeds `MAX_BYTES`; `encode` became `internal` for that seam only. A first gate run failed on that same byte-guard test because the skip change shrank its old fixture — fixed test-side, not waived. Final forced gate: **47 classes / 404 tests / 0 failures / 0 errors / 0 skipped**, lint **0 errors / 68 warnings**.
**Findings returned to the Developer:** **QA-024-01 (LOW, real defect)** `MAX_CONTENT_KEY` is enforced on decode (`:201`, `:258`) but not on encode (`:221`) — one content key longer than 200 characters makes the next hydrate throw and **drop the whole snapshot**, i.e. one bad key poisons the cache (not reachable with today's key shapes, but the file format allows it). **QA-024-02 (LOW)** newest-256 retention unpinned. **QA-024-03 (LOW, docs)** `CURRENT_STATE.md` claimed the duplicated ordering sort was removed; both sorts remain (`:131`, `:162`) and the new `:343` test depends on the hydrate sort — corrected in the state record.

**NOT RUN:** device, process death, rotation, real Android `AtomicFile`, real providers, APK/release, TalkBack, PO re-review.
### Device check of AVAILABILITY-005 (2026-11-04, TV emulator, root-executed) — corrected 2026-11-04

Artifact `77F8F9F7DEF190511B1EA8CEA84776011E42F701678E0D329AA8DBBE805372C8` installed on `emulator-5554`. Evidence `app/build/dev-005/`. **This entry was corrected after a PO review challenged two of its claims; what follows is only what was actually observed.**

- **Persisted file (verified):** `files/playability/evidence.json` exists; a device `ls -l` reported **1 277 B** after the first run, and the copy pulled to `app/build/dev-005/evidence.json` is **1 282 B** containing **6 records** of the form `{"version":1,"records":[{"source":"<sha256>","revision":…,"provider":…,"content":"hls:" | "m3u:<sha256>" | "archive:<id>","checkedAt":…,"evidence":…}]}`. A scan of that pull for `://`, `?`, `SECRET`, `archive.org`, `tilvids` and `githubusercontent` returned **0 matches** — 005a holds on disk.
- **Second launch (partially observed):** after `force-stop`, a dump at about **t+2 s** showed the M3U and HLS cards and the Archive **heading**, and a device `ls -l` later reported the file at **1 489 B**. The Archive shelf's *cards* were not in that dump, and the growth was never re-pulled to confirm which records were added.
- **Correction — the warm-start claim is NOT proven.** There is no timing instrumentation in the app, so "shelves within ~2 s versus ~22 s on the first launch" is **not an independent measurement**: the 22 s figure comes from a previous round's observation of a different build, and the 1 277 → 1 489 B growth comes from two `ls -l` readings, not from a verified re-read of the content. Treat the warm-start improvement as **expected but unmeasured**; measuring it is part of ticket N1 (per-item outcome counters and timing).
- **Clock note:** the TV emulator's clock is ~10.5 h behind the host. TTL uses the device clock for both `checkedAt` and `now`, so this does not invalidate the persistence semantics, but absolute timestamps in the file are device-clock.

**NOT RUN on device:** a strict probe-count or timing measurement (no instrumentation exists), process death mid-write, `.bak` recovery on real storage, rotation, delete-on-empty, TalkBack, phone form factor.

### QA-023 — independent verification of AVAILABILITY-005 (2026-11-04)

Fresh read-only Tester. Evidence `app/build/qa023/`.

- **G1 PASS** — the first mandated run was 33/37 UP-TO-DATE and was rejected; a forced `--rerun-tasks` gate ran 37/37 (BUILD SUCCESSFUL) and produced **47 classes / 395 tests / 0 failures / 0 errors / 0 skipped**. **Lint correction: 0 errors / 68 warnings**, not 60 — the earlier 60 came from an UP-TO-DATE report; the extra 12 are `GradleDependency` and none is in a changed file.
- **G2 PASS (security)** — `PlayabilityKey` is now `m3u:<sha256(entryIdentity)>` / constant `hls:`; the persisted file carries only source `sha256`, revision, provider, content key, `checkedAt` and evidence — no URL, no query, no raw source key. The test data deliberately uses `?token=SECRET` and asserts its absence.
- **G3 PASS** — versioned/bounded/fail-closed/byte-verified write, delete-on-empty, VERIFIED-only persistence, the admission rule (`digest` enabled ∧ provider ∧ `revision <= current`), future-dated and expired rejection, TTL derived at hydrate, oldest-first hydration, and hydration awaited before the `pending` computation.
- **G4 PASS** — dirty→coalesced flush (≥1 s, single `Mutex`), flush points on `stop()`/reconcile, swallowed write failure, one read per process start, zero work on recreation, and the process-scoped wiring; the optional `persister` keeps the older tests compiling.
- **G5 gaps (LOW, mutation-proven)** — removing **both** coordinator hydrate calls, **both** shelf flush calls, the 60 s skew branch, the 128 KiB byte guard, or the oldest-first sort leaves all 34 relevant tests green. The byte cap is currently enforced through the store capacity rather than `MAX_RECORDS`. Those five assertions were returned to the Developer.

**Other risks recorded:** a lazy delete-on-empty crash window; no device/process-death/`.bak`-recovery test.
**QA-023 detail (the gaps, sharpened):** the mutation experiment removed both coordinator hydrate calls, both shelf flush calls, the 60 s skew branch, the 128 KiB encode guard and the oldest-first sort — **34/34 tests still passed**. Two of those are genuinely dead or duplicated logic rather than missing tests: the 60 s skew branch can never change behaviour because `isFresh` already rejects every future-dated record, and the oldest-first sort is redundant because the encoder already writes sorted records. Two are real gaps: the byte guard cannot be reached by the current data (256 records ≈ 52 KiB against a 128 KiB cap), and the **record bound is enforced by the store's capacity rather than the file format** — QA proved that a >256-record write followed by a decode drops *everything*, i.e. one oversized snapshot can produce an unreadable file. Post-commit verification failure and `.bak` recovery are also untested, and the process-scope wiring has no test at all (every fixture overrides the factory).

**Also recorded:** delete-on-empty has a lazy crash window; the secret scan uses synthetic content only (the key test carries the locator-free proof); and `git diff HEAD --stat` is 21 files, +2655/−62, with three untracked files. **No** existing assertion weakened; Room/schema/favorites/progress/Gradle untouched; 19 tracked files plus three untracked (`CataloguePlayability.kt`, `PlayabilityEvidenceStore.kt`, `PlayabilityEvidenceStoreTest.kt`) — commits are frozen, so a future tracked-only commit must add all three.

**NOT RUN:** device, APK, process death, PO review.
### V3-AVAILABILITY-005 — design decisions (2026-11-04, Analyst design)

Analyst design for persisting playability evidence. Three findings from the review are worth recording:

1. **Room is not ready for this.** `AppDatabase` has a single entity, `version = 1`, `exportSchema = false` and no `addMigrations(...)`; favorites, progress and hidden state all live in `watch_history`. A table addition would need v2 + a real migration + a test dependency that does not exist — and it would put a 15-minute cache in the same file as the only irreplaceable user data. The recommendation is therefore a **separate versioned `AtomicFile`** (`filesDir/playability/evidence.json`, ≤256 records / 128 KiB), modelled on `CatalogIndexStore`.
2. **Blocking prerequisite 005a — the content key leaks the source URL.** `PlayabilityKey` builds `"m3u:" + source.key + "#" + sha256(…)` and `"hls:" + source.key`, and `source.key` includes `uri.rawQuery` (a possible token). Persisting that would write the playlist URL into a derived cache, against the project rule that only `sha256(key)` reaches disk. The keys must become locator-free before anything is persisted; nothing is on disk yet, so there is no migration — only three pinned test assertions change.
3. **Cold-start cost measured from code:** four sources cost ~**29 requests** today (N=1 playlist; up to 228 with a 200-entry M3U). Surviving evidence reduces that to **3 requests / 0 probes** (−90%) and paints the Archive shelf instantly instead of after 5–22 s.

**User decisions:** a persisted record is admitted when the source digest matches an **enabled** source, the provider matches, and `revision <= current` (strict equality was rejected because revision bumps on enable/disable and re-analysis, which would throw away valid 24 h evidence — a regression versus today); and the evidence file is **deleted when the user removes every source**.

**Known limit stated up front:** 005 turns "2 of 6 verified after 22 s" into "2 of 6 verified after ~0 s" — it does **not** raise the verified ratio and does not fix N2's in-session TTL decay (a ready shelf never re-runs the pass). That stays on N1/N2.

**Ordering:** 005 before N1, because N1 tunes a window and deadline whose baseline 005 changes; 005 will also emit the four outcome counters N1 needs.
### PO acceptance of AVAILABILITY-004 (2026-11-03)

**Verdict: ACCEPTED — this increment only, not a release.** The PO corroborated the artifacts itself: the test XML (46 classes / 378 tests / 0 failures / 0 errors / 0 skipped) and lint (0 errors / 60 warnings) were written at 18:22:32, **after** the last code/test edit at 18:14:42, so QA-022's forced rerun does cover the current tree; the later docs-only edits explain why the diff now reads 21 files / +2484 / −61 instead of +2448. It re-checked each constraint in code: whole-item budget and timeout mapping, four providers gated with no metadata evidence, window 6 restricted to ARCHIVE/TILVIDS with M3U/HLS and the >200 CTA unchanged, 429 → abort + cooldown + zero-probe retry, the process-scoped coordinator/store, and the 8 s deadline publishing the prefix with the new string only for a deadline-empty pass.

**The "2 of 20" observation is acceptable honest behaviour *with* the CTA — a tuning ticket, not a blocker.** With one correction: Home attempts **6**, so the true measurement is **2 of 6 attempted**. The count and CTA are truthful, but a 6 s per-item envelope at 2 concurrency inside an 8 s pass deadline means the "first 6" decision degrades to roughly 2–4 verified cards on real TV latency.

**Mandatory before any future commit:** `app/src/main/java/com/yourname/app/data/playability/CataloguePlayability.kt` is **untracked**; a tracked-only commit would not compile. It must be `git add`-ed first. (Commits remain frozen by user instruction.)

**New tickets:**
- **N1 (P2)** — window/deadline tuning plus per-item outcome instrumentation (verified / failed / cut-by-deadline) so the next device run measures the ratio instead of guessing.
- **N2 (P2)** — no in-session re-verify or Retry for a partial prefix, and TTL decay (HLS 15 min) is never re-evaluated for the life of the activity instance; only a recreation or a source toggle re-runs the pass.

**Still open:** F3 (no accessibility live region), F4 (pathological 200-item pass), F5 (>200 copy says "gösteriliyor"), QA-021-LOW (no verify-cancel assertion), QA-022-LOW (request-count/recreation/exemption test gaps), N1, N2.

**NOT RUN:** independent device pass of 004, Tilvids gate on device, live 429/cooldown, the deadline-empty string on device, rotation/process-scope, the >200 CTA, D-pad after a late reveal, TalkBack, phone, release build.
### Device check of AVAILABILITY-004 (2026-11-03, TV emulator, root-executed)

Artifact `AD6BDA65DF7E73358F5DA95758E2B6B97F8039DC22D296ECEBA1C48C76DE05AD`, installed on `emulator-5554` (`lastUpdateTime 15:29:17` GMT) and `emulator-5556`. Evidence `app/build/dev-004/`.

Setup: the registry already held M3U and HLS; the Archive source was added through the product's own flow (`https://archive.org/details/feature_films` → `Adresi analiz et` → `Onayla ve kaydet`). The analysis screen reported **20 catalogue entries** and stated "Oynatma doğrulanmadı", i.e. analysis is still not treated as proof.

Observed:
- At ~5 s after launch the M3U and HLS shelves already showed their counts (their gating is unchanged).
- At ~22 s the **Internet Archive · feature_films** shelf appeared with **"Bu kaynakta 2 içerik gösteriliyor."**, two cards with real covers (`Sex Madness`, `Charlie Chaplin Festival`) and a **TÜMÜNÜ GÖR** button — so gating now applies to Archive, the count is the *revealed* count, and the CTA appears because the loaded page is larger than the 6-item window.
- Only **2 of the 20 loaded entries** were verified in that pass; the rest were either probed and failed or cut by the 8 s single-origin deadline. This is consistent with the design but is the first real measurement of the verified ratio for Archive — it is a product question (a 20-entry shelf showing 2 cards) rather than a correctness defect.

**NOT RUN on device:** the Tilvids gate, the 429/cooldown path, the deadline-empty string, process-scope behaviour across a rotation, the >200 CTA, D-pad focus after a later reveal, TalkBack.
**QA-022 LOW findings (not blocking):** the "≤13 requests per cold gated shelf" claim is split across two tests and is partly tautological; no test proves recreation reuses fresh records (process-scope wiring untested); no test covers "Archive all-fail before the deadline" receiving the timeout string rather than `none_playable`; and the M3U/HLS exemption from the deadline/cooldown is not pinned by a test. `CataloguePlayability.kt` is untracked, so a tracked-only commit would miss it (commits are frozen anyway).

**Risks:** process-scope wiring and the M3U/HLS exemption are untested; a 200-item M3U pass can still starve the single-origin deadline; a 6 s item envelope may fail a genuinely slow metadata read (12 s is the alternative).

**NOT RUN:** device/emulator, real network, rotation, TalkBack, process death, PO acceptance.
## Device verification — F3 / F4 / F5 + Retry continuation (2026-11-04, root-executed)

User decision: verify these on a real device instead of adding tests. Commits stay frozen; no unit/mutation re-run was requested for this phase (the existing suites are unchanged since the accepted gate).

**Artifact identity.** Source state = commit `3cd4552` + 5 uncommitted entries (DIAG-001's two production files and its test, plus two docs). APK `app-debug.apk`, SHA-256 `33F1E2BBD741820C65B2604264AD4E26D7B6106532B37D2B25A122876B6ABF38`, installed on `emulator-5554` (TV 720p) with `lastUpdateTime 11:54:07 GMT`. **Build-content verification** (unzipped APK, ASCII scan of `classes*.dex`): `setAccessibilityLiveRegion` ×2 (F3), `home_sources_verify_timeout` ×2 (F4), `home_sources_total_count` ×2 (F5), `CataloguePlayability` ×14 (process-scoped evidence), `VerificationMeasurement` ×42 and `HomeVerification`/`failureKinds` (DIAG-001). So the artifact really contains the features under test.

### Checklist and results

**C1 — F5 truthful counts.** Expect the shelf status to equal the number of rendered cards and to use no cap language.
Actual: Archive shelf `Bu kaynakta 5 içerik gösteriliyor.` with exactly five cards (Sex Madness, Charlie Chaplin Festival, His Girl Friday, Voyage to the Planet of Prehistoric Women, House on Haunted Hill) plus `TÜMÜNÜ GÖR`; the crafted M3U shelf later reported `Bu kaynakta 1 içerik gösteriliyor.` with one card. **PASS.**

**C2 — F4 eight-second bound on every provider.** Expect every Home pass to finish within the deadline.
Actual pass log: `HLS end=COMPLETED totalMs=567`, `M3U end=COMPLETED totalMs=3018`, `ARCHIVE end=COMPLETED totalMs=7315` — all under 8 000 ms. **Correction (QA-027 + PO):** there are **two** 6-item samples — 7 315 ms in this run and **7 571 ms** in the C4b run — so the slower sits at **94.6%** of the bound with only ~429 ms headroom. They show the passes finished inside the deadline; they do **not** prove the deadline is enforced (no pass was actually cut). My earlier phrasing — "the deadline is genuinely the limit" — was interpretation, not evidence. Enforcement remains **NOT RUN**; no `DEADLINE`/`EARLY_ABORT` outcome occurred for the registry sources and the `home_sources_verify_timeout` append was never exercised. **PASS for the observed bound only.**

**C3 — F3 single, stable, polite status.** Expect one status value that does not flicker or repeat, on a `POLITE` live region.
Actual: the status text read back as `Bu kaynakta 5 içerik gösteriliyor.` / `Bu kaynakta 1 içerik gösteriliyor.` in three dumps taken at **+14 s, +18 s and +21 s measured from the post-Retry dump** (gaps of 4 s and 3 s) — roughly 29–36 s after the pass started, not "two seconds apart" as first reported. All four dumps are byte-identical in size and share one SHA-256, so their provenance is weak: they show a **stable settled text**, not a dedup of repeated writes. `accessibilityLiveRegion = POLITE` is present in source (`HomeSourceShelves.kt:169`) and in the APK, but UIAutomator exposes neither live-region state nor announcements. **Dedup is NOT RUN; TalkBack speech is NOT RUN.** Only text stability and code/APK presence are shown.

**C4 — Retry continuation past a failed prefix.** A crafted playlist was served from the host and registered through the product flow (`http://10.0.2.2:8099/list.m3u`, analysis reported 5 catalogue entries): four entries pointing at a 404 path and one at a known-good HLS stream, in that order.
- First pass, **quoted in full this time**: `provider=M3U end=EARLY_ABORT window=5 CACHE_VERIFIED=0 NEW_VERIFIED=1 COMPLETED_FAILURE=4 failureKinds=…,UNAVAILABLE:4,… published=0 totalMs=618`. That `NEW_VERIFIED=1` matters: one item **was** verified during the first pass but delivered to nobody because the pass aborted, and the shelf showed `Bu kaynakta oynatılabilir içerik bulunamadı.` with `YENİDEN DENE`. (The earlier entry omitted this field — a selective quote, corrected here.)
- After pressing Retry: `provider=M3U end=EARLY_ABORT window=5 CACHE_VERIFIED=1 NEW_VERIFIED=0 published=1 totalMs=216 firstRailPreDrawMs=25`, and the shelf showed **`Bu kaynakta 1 içerik gösteriliyor.`**

**Corrected reading:** the user-visible outcome holds — Retry surfaced content that had been verified but not delivered — but the mechanism is **cache delivery, not a demonstrated fresh probe beyond the failed prefix**, and the retried pass still ends `EARLY_ABORT` with the four failures in its histogram (the histogram describes the whole window, so a continuation pass must not be read as "Retry failed again"). Proving probe-beyond-the-prefix needed the later entry to be *unverified* at Retry time — that was done in the second scenario below (C4b), which **found it does not progress**. The Retry tap itself was not captured in a dump before the log, so its timing is inferred from the second pass appearing.
### C4b — long failed prefix: a real defect found on device (2026-11-04)

The first scenario left one question open (QA-027 called it out): was Retry *probing past* the prefix, or only re-delivering something already verified? A second crafted playlist answered it — **seven entries, six dead followed by one good**, so the good entry could not be verified during the first pass.

- **Pass 1:** `provider=M3U end=EARLY_ABORT window=7 CACHE_VERIFIED=0 NEW_VERIFIED=0 COMPLETED_FAILURE=5 QUEUED_EARLY_ABORT=2 available… published=0 totalMs=646`. The good entry (last) was never reached — the measurement attributes it as cut (`QUEUED_EARLY_ABORT`), which is an attribution, not an observation of the probe order.
- **Retry #1:** `COMPLETED_FAILURE=6 QUEUED_EARLY_ABORT=1 published=0 totalMs=321` — the pass advanced by exactly one item, failed it, and aborted again.
- **Retry #2:** the same counts as Retry #1 — `COMPLETED_FAILURE=6 QUEUED_EARLY_ABORT=1 published=0` — but **not byte-identical** (the histogram differed: `NETWORK:2/UNAVAILABLE:4` at 321 ms versus `UNAVAILABLE:6` at 324 ms). **No further progress**, and the shelf still showed no cards for that source.

**Conclusion (mechanism corrected by the PO, confirmed by the Analyst).** The continuation gate itself is dead in production: `HomeSourceShelves.kt:261` only keeps the cursor when `windowed == previousWindow`, but every real load builds **new** `SourceContentIdentity` instances. `HomeSourceItem` *is* a data class (QA-028 corrected an earlier imprecise wording), yet its generated `equals` compares the `identity` field by **reference**, because `SourceContentIdentity` overrides no `equals`/`hashCode` (`ContentIdentity.kt:50-75` only the inner `ContentId`/`ContentIdentity` have value equality). A real reload is therefore never "equal", so `startIndex` resets to 0 on every Retry and the continuation never engages. The passing UI test is masked by its fixture returning the same list instances on every load (`HomeSourceShelvesPlayabilityTest.kt:821-826`), while production parses fresh ones. Both retries showing the same 6 failures plus 1 cut item is the start-at-zero signature. The user-visible consequence is that **content behind five or more consecutive failed entries stays unreachable even with repeated Retry** — which is precisely the F4 residual the continuation was supposed to fix. The earlier scenario passed only because its good entry had been verified during the first pass and merely lacked delivery.

**This is a defect, not a documentation gap.** It is reported here without a fix: a code change must start with the Analyst gate, and the PO has not yet accepted this device round.


**Analyst confirmation and one further correction (2026-11-04).** The equality gate is the whole cause: `HomeSourceItem` is a data class whose `identity` field is a plain `SourceContentIdentity` with no structural equality, every load rebuilds it (`HomeSources.kt:60,65,68,74`, `M3uCatalogRepository.kt:83-87`), so the cursor is discarded and `shelf.nextProbeIndex` (written at `HomeSourceShelves.kt:358-362` only at actual probe entry) is never consumed. **Also corrected: Retry #1 never "advanced by one item"** — the extra completion is timing, not progress. The semaphore permit is released before the failure is recorded and counted (`PlayabilityCoordinator.kt:147` versus `:157-160,:169`), so a queued probe can pass the abort check and start; with two permits the abort can allow up to 4 completed + 2 in flight = 6 starts. Both retries are therefore the same canonical pass from index 0. The decisive log argument: had the cursor been applied, Retry #1 would have started at 5 with rotation `[5,6,0,1,2,3,4]`, making the good entry the *second* probe — yet the log shows `NEW_VERIFIED=0` and six `UNAVAILABLE` failures, i.e. exactly the six 404s.

**Second defect that the fix must also address.** Already-`FAILED` records are never fresh (`Playability.kt:33-38`), so they re-enter `pending` on every pass and count toward `ABORT_AFTER_FAILURES`; and `onVerified` is gated by `!aborted` (`PlayabilityCoordinator.kt:163`), so a probe that verifies in flight is stored and persisted but **not published**. With the cursor fixed alone, the retry would start at 5, probe 5 (dead) and 6 (good) together, and the fast known-dead entries would reach four failures before the good probe returned — still `published=0`, needing a second Retry. Hence the accepted fix is two-part:

- **F1 (shelf-local):** compare windows structurally — size plus, in order, each entry's id, title, poster and playbackUrl — instead of relying on data-class equality. `SourceContentIdentity`/`ContentId` equality is deliberately left alone (foundation class, wider blast radius).
- **F2 (coordinator):** snapshot which indices already had a FAILED record at pass start; those neither increment nor reset the consecutive-failure run, because they are not new evidence. The first pass is unchanged, so a genuinely dead prefix still aborts after four new failures.

**Accepted behaviour change:** a user-initiated Retry over an already-known-dead window may probe the remaining window up to the 8 s deadline instead of aborting at four. Bounded, user-initiated, no automatic loop. Known-failure memory is also memory-only and dropped by `prune` on a flush, so after a stop/resume a pass can behave like today again — F1 alone still guarantees reachability.
**QA-028 — independent review of the C4b evidence (2026-11-04).** Fresh read-only Tester, no Gradle. It reproduced all four claims exactly: pass 1 `window=7 CF=5 QEA=2 pub=0 646 ms`; Retry #1 `CF=6 QEA=1 321 ms`; Retry #2 the same counts but a different histogram (`NETWORK:2/UNAVAILABLE:4` versus `UNAVAILABLE:6`, 324 ms); and all three Home dumps show the crafted shelf with zero cards, the timeout text and the Retry CTA. It also noted that pass 1's extra `M3U window=1 published=1` line belongs to the other M3U source, not to the continuation.

**Provenance: plausible but not attestable.** Constant PID, monotonic clock aligned with file mtimes and a seven-entry registration through the product flow all fit, but the three Home dumps are byte-identical (one SHA-256), there is no APK-to-process binding, no captured playlist in the evidence, no host access log and no capture of the Retry tap. Identical dumps are explained by the unchanged error state — in the earlier five-entry run the dumps *do* differ once a card appears.

**Mechanism: source-confirmed, log-consistent only.** QA-028 independently confirmed that fresh `SourceContentIdentity` instances make `windowed == previousWindow` always false and that the fixture's shared list masks it — but it also showed that the aggregate counters **cannot exclude** "cursor honoured and the good URL failed", because `window=7` is just the window size and the 5/2 versus 6/1 split is race-dependent at `ABORT_AFTER_FAILURES=4`. Device evidence therefore supports the PO's FAILED ruling without proving the probe order.

**Consequence for the fix:** the acceptance must rest on **probe-order evidence**, not totals. The fix therefore also adds `probeStart=<n>` (and a first-probe index) to the run-local diagnostic, so the next device log shows where the pass actually began; the device re-check will additionally capture the playlist server's request log, which records each dead-entry request and its time, and a fresh-instance unit test must fail before the fix.

**Cleanup verified:** manager showed four rows including the crafted source, the confirmation dialog, then three rows with no residue.
**Review status:** C4b itself has **no independent Tester review** — QA-027 reviewed `app/build/dev-f345/` (captured 15:03), while `dev-f345b/` was captured 15:05–15:07. The PO therefore treats the C4b mechanism as Analyst-pending, and a fresh Tester must cover it together with the fix.
**Evidence:** `app/build/dev-f345b/pass1.txt`, `pass2.txt`, `pass3.txt`, `after-first.xml`, `after-retry.xml`, `after-retry2.xml`. Cleanup: the crafted source was removed through the product flow (registry verified back to the three original sources) and the local server was stopped.
**Cleanup.** The crafted source was removed through the product flow (the removal dialog itself confirmed that URL history, Listem and progress are preserved), and the registry is back to the original three sources; the local playlist server was stopped. Evidence: `app/build/dev-f345/` (logcat captures, UIAutomator dumps, `after-retry.png`) and `app/build/apk-check/`.

**Not covered by this round:** `DEADLINE` end and the `verify_timeout` wording on device, TalkBack speech/timing, the >200 shelf branch, rotation/process death during a pass, phone form factor, release build.
**Second UI batch (2026-11-05, uncommitted): player focus and source management.**

- **Player focus (audit #3).** `ArchivePlayerActivity` focused `Geri` on open, so the first OK press left the player. It now focuses `archivePlayerView` unless playback already `failed`, in which case `Geri` keeps focus; the failure path still focuses `archiveRetry`. Pinned by `ArchivePlayerActivityTest.playerSurfaceOwnsInitialFocusSoTheFirstOkDoesNotLeaveThePlayer` (asserts the surface has focus and Back does not).
- **Source management (audit #5, #6).** `sourceRegistryRows` moved directly under the explanation, so the registered sources — the reason the screen exists — are not below the URL field, the analyse button and the status. The explanation now uses `@dimen/catalog_body_size` and the row labels use the same dimension instead of a hard-coded 16 sp.
- Full suite after both: **52 classes / 477 tests / 0 failures**.
## UI-ROUND-001 — cross-screen usability audit and first fixes (2026-11-05)

An Analyst audited the six screens that had never had a usability pass (Home, Archive catalogue, Archive details, the player, My List, source management) and returned ten defects ranked by impact ÷ risk. Six were implemented; four are deferred with reasons.

**Implemented**
1. **Archive details focus (was destructive).** The screen opened on `Geri` because `Oynat/Devam et` only appears after the details load, so the first OK press left the film. `showDetails` now moves focus to `archivePlay` when it becomes visible and Back holds focus.
2. **My List cold start.** With posters present, focus landed on `Geri`. The cold-start branch now sets `restoreFocusPending` and calls `restorePosterFocus()` when the adapter has items, keeping the Back fallback only for the empty list.
4. **Archive catalogue header on TV.** Two TV overrides (`archiveQuery.maxLines = 1`, `archiveStatus.textSize = 12f`) shrank the filter summary and hid year/sort at 3 m viewing distance; both were deleted so the layout's two lines at `catalog_body_size` apply.
7. **Home TV rail.** `configureShowcase` blanked the labels of four destinations and left `Ara` labelled; the search destination joined the same list.
9. **Shelf retry button.** The same string was sentence case on Home and ALL CAPS in the shelf bar; `retryButton()` now clears `transformationMethod`.
10. **My List status duplication.** The status repeated the 24 sp `Listem` heading whenever the list had content; the status is now hidden unless it adds information (empty list or no match).

**Deferred, with reasons**
- **Archive details element order** (`MP4 bulundu…` / `Listenizde değil` between the actions and the synopsis) — pure XML surgery that needs a careful block move, so it waits for its own before/after.
- **Archive details element order** (`MP4 bulundu…` / `Listenizde değil` between actions and synopsis) — pure XML surgery that needs a careful block move.

**Verification:** full suite **52 classes / 478 tests / 0 failures**. Device: the details screen was reached on the TV and renders correctly, but it was opened with a **touch tap**, which permanently disables focus restore (`isInTouchMode` guard), so the focus landing itself could not be observed there — it is asserted by code review only until a D-pad-driven pass. Screenshot `app/build/ui-audit-details.png`.

**Not touched (pinned or deliberate):** favourites/continue card geometry (96/120/14 dp; `CatalogShowcaseTest` pins ratio 1.45–1.55 and title bottom), the feature card ≤128 dp / ≥21 sp, the bare `home_sources_empty` TextView as the first shelf child, the player fill-screen notice, the catalogue X clearing title+year+sort, details cover sizes 220×280 / 96×140, and the 10/11 sp nav labels from the phone fix.
## C7-lite device round (2026-11-05) — phone layout, TV focus, and the remaining gap

Analyst recommended spending the device round on three checks instead of the whole NOT-RUN list.

**1. Phone layout — PASS.** APK installed on `Pixel_8a_API_35` (1080×2400) and launched. The bottom navigation has five destinations (Ana Sayfa · Keşfet · Listem · Kaynaklar · Ara), and the new search destination is there. Keşfet renders its header, search field, three filters and the **honest empty state** (`İçerik için kaynak yönetiminden adresi analiz edip onaylayın.`) because the phone has no registered sources. **Fixed during the check:** the `Kaynaklar` label wrapped onto two lines ("Kaynakl/ar"); the phone navigation buttons now use `maxLines=1`, `ellipsize=end` and 10 sp, and all five labels fit on one line (`app/build/dev-phone-nav.png`, before: `dev-phone-home.png`).

**2. TV focus order — PARTIAL (finding).** After opening Keşfet from the rail with the remote, focus lands on the panel's **Geri** button, and the first DPAD_DOWN moves to a non-grid control (`Devam et`) before it reaches the filters or cards. A second DOWN/RIGHT sequence does reach `Tümü` and the grid, so nothing is trapped, but the first landing point is wrong for a section that exists to show content. **F-KESFET-FOCUS (LOW)** is filed: when a section is entered, focus should go to its first card (or the filter row when the grid is empty), not to Back. Not fixed in this round — it is a focus-policy change and deserves its own pass rather than a rushed edit.

**F-KESFET-FOCUS — fixed after this round (2026-11-05).** `restoreFocus` now prefers the first laid-out card, falls back to `findViewByPosition(0)` and then to the filter row, and an empty section focuses its filters instead of the nav rail, so entering Keşfet no longer parks focus on Back. Two tests pin both paths; full suite 52 classes / 476 tests / 0 failures. Device re-check of the rail→section key sequence stayed inconclusive (synthetic key sequences landed on different rail items between runs), so the landing is verified by the Robolectric tests rather than by a device capture.

**3. Second Retry on device — NOT RUN.** The crafted six-dead/one-good scenario needs the local playlist server and a fresh registration; the unit tests already pin the continuation state machine, so this stays an unspent device check rather than a claimed pass.

**Not verified at all:** TalkBack on the new sections, rotation/process death while a section is open, Tilvids catalogue search on a device, and content-filled section layout on a phone (the phone had no sources).
## UNIFIED-CATALOGUE-001 — design + verified-catalogue foundation (2026-11-05)

The user asked to replace the twelve fictional titles behind Keşfet/Filmler/Diziler with real content. An Analyst designed it first; two record corrections and two product decisions came out of it.

**Corrections to the brief.** Filmler and Diziler are **not** rail destinations — they are filter buttons inside the Keşfet panel (`catalog_home_content.xml:48-52`), so the natural shape is one data source with three filters, not three pipelines. And **no provider can produce `ContentKind.SERIES`**: Archive's factory yields MOVIE, Tilvids and M3U/HLS yield UNKNOWN with no `ContentId`. Diziler is therefore legitimately empty.

**Product decisions taken (Analyst recommendation):** Diziler stays **visible but honestly empty** rather than hidden, and Keşfet may show every currently verified playable row regardless of type (allowed by the V3 design's discovery section), instead of hiding unclassified content.

**Design chosen:** one activity-scoped `VerifiedCatalogue` shared by the three filters, reusing Home's window policy (`VERIFY_WINDOW` for Archive/Tilvids, `MAX_SHELF_ITEMS` otherwise), the same probe deadline, and `PlayabilityKey` tokens. The demo path (`LocalDemoCatalogRepository`, `CatalogItem`, `CatalogType`, `CatalogRepository`, `CatalogAdapter`, `CatalogDetailsActivity`) is to be retired because it renders fabricated year/genre/duration/summary. Deferred: Home-seeding, persistence, paging, genre rails, cross-source merging, dead-rail cleanup.

**Implemented so far (foundation only, no UI change yet):** `ui/catalog/VerifiedCatalogue.kt` — loads each enabled source once, takes the Home window, verifies progressively, and keeps only VERIFIED rows with a hashed token; `freshRows()` re-checks freshness at read time so an expired row is dropped instead of staying clickable, and `expiresInMillis()` exposes the nearest TTL for a screen timer. A failing source is skipped without dropping the others.

**Tests:** `VerifiedCatalogueTest` **3/3** — only verified items become rows (and the token is a 64-hex hash), expired evidence is dropped from both `freshRows()` and the retained set, and a failing source does not drop the others while each source is loaded exactly once.

**UI swap completed (2026-11-05).** `CatalogSection` is keyed on `ContentKind` and `renderSection()` reads `sectionCatalogue.freshRows()` (kind gate, Turkish title match), the grid uses `M3uCatalogAdapter` with hashed tokens for selection/focus, `openVerified()` re-checks the registry and freshness before routing to `ArchiveDetailsActivity` (Archive) or the shared player, empty copy is honest (`catalog_no_verified`, `catalog_no_series`), and a handler re-renders at the nearest TTL. The demo path was deleted in the same change: `LocalDemoCatalogRepository`, `CatalogItem`, `CatalogType`, `CatalogRepository`, `CatalogAdapter`, `CatalogDetailsActivity`, `activity_catalog_details.xml`, the manifest entry, `LocalDemoCatalogRepositoryTest` and the demo-bound `CatalogActivitiesTest` (replaced by `CatalogSectionsTest`). Panel copy lost its "demo/kurgusal" wording, and the hermetic fixture moved to `LocalCatalogHomeFixture.kt` with seedable sources/contents.

**Tests:** full suite **52 classes / 474 tests / 0 failures** (`CatalogSectionsTest` 3 new: verified rows + identifier-only intent, honestly empty series, empty home still reaches source management/honest empty; the expiry suite now accounts for the section pass's own load). **Device:** Keşfet 7 verified cards, Filmler 5, Diziler 0 with `Sınıflandırılmış dizi bulunmuyor…`, card tap → `ArchiveDetailsActivity`; screenshots `app/build/dev-kesfet.png`, `dev-diziler.png`, `dev-film-click.png`.

**Next step (deliberately deferred):** rewire `CatalogHomeActivity.renderSection()` to read `VerifiedCatalogue` instead of `catalogue`, route cards through the existing Archive/Tilvids/player actions, add the honest empty states (zero sources, nothing verified, no classified series), delete the demo path together with its tests, and then verify on the TV that Keşfet/Filmler match Home's verified counts while Diziler is honestly empty.

**NOT RUN:** the UI swap itself, device verification of the sections, TalkBack on the new empty states.
## HOME-UI-001 (A) and SEARCH-POLISH-001 (C) — 2026-11-05

User asked for three things in order: a Home usability pass, the demo-catalogue replacement, and a small polish package. The first and third landed; the second is **not** a small change and is scoped out honestly (see below).

**A — Home usability (scoped, device-checked).**
- Source-shelf cards were 112 dp wide with 144 dp artwork and 14 sp titles, which reads as a thumbnail strip on a TV. They are now **140 dp wide, 128 dp artwork, 16 sp title** with 10 dp spacing (`M3uCatalogAdapter` horizontal branch). The favourites rail (`ArchiveMyListAdapter`, 96/120) and the continue rail (288 dp horizontal cards) were deliberately untouched because their geometry is pinned by `CatalogShowcaseTest` (poster aspect 1.45–1.55, feature height ≤128) and they already read correctly.
- The "Kaynaklar" feature card used a generic movie placeholder (`catalog_movie_art`) even though the card is a navigation CTA to source management; the artwork is now hidden and the dead `setImageResource` call removed.
- Device: `app/build/dev-home-1.png` (feature card without the misleading placeholder) and `app/build/dev-home-2.png` (source shelf with larger, readable cards and full-width `TÜMÜNÜ GÖR`).

**C — small polish.** The search screen's `Yeniden dene` button appeared whenever a pass had any failure, even with cards on screen and nothing to retry. It now shows only when the list is empty, the registry failed, or a pass was cut short (`partial > 0`) or a source failed to load — not for a lone verification failure with results already visible.

**Verification:** `CatalogShowcaseTest`, `HomeSourceShelvesTest`, `CatalogActivitiesTest` and `SourceSearchActivityTest` all pass after the changes (targeted runs, no full-suite repeat).

**B — demo catalogue replacement: NOT DONE, and why.** `LocalDemoCatalogRepository` feeds Discover/Movies/Series twelve fictional titles and their cards open `CatalogDetailsActivity`, which resolves items by demo id from that same repository. Replacing the data source without the V3 unified catalogue (identity + metadata + routing) would leave cards that display real content but open a details screen that cannot resolve them, or a "series" split that has no data behind it (M3U/HLS carry no type; Archive is movies only). This needs its own phase: Analyst design for the unified catalogue, then a Developer increment, then device evidence. It should not be started on the current uncommitted pile.

**NOT RUN:** phone/tablet layout for the Home card sizes, TalkBack reading of the enlarged shelves, and the whole of B.
## SEARCH-CATALOGUE-004 (C4 complete) — catalogue paging (2026-11-05)

The honest denominator from C4-lite made the 12-candidate, single-page limit visible; this closes the other half by letting the user page the catalogue forward.

- `catalogueCandidates(source, query, page)` now returns the items **and** whether the provider reports more (`ArchivePage.hasMore`, `TilvidsPage.hasMore`). Archive pages 1–5 (`ArchiveSource.MAX_PAGES`), Tilvids pages 0–4; M3U/HLS have no second page because the playlist file is their catalogue.
- Per-source page bookkeeping (`cataloguePages`, `catalogueHasMore`) survives between presses; a `Daha fazla sonuç` button appears only while at least one provider still reports more and no pass is running.
- Paging **appends** to the existing verified rows and never re-verifies the previous page: the second press only queries the next page and probes its candidates.
- The denominator accumulates across pages, so the status reads e.g. `Katalogda 19/24 aday doğrulandı`; the `İlk 12 aday arandı.` note still describes each batch honestly.
- New string `source_search_catalogue_more`; the button exists in both the base and the television layout.

**Device evidence (TV, debug build):** query `kill` → `Katalogda 12/12 aday doğrulandı` with `Daha fazla sonuç`; one press → `Katalogda 19/24 aday doğrulandı`, more cards, button still offered because Archive reports further pages. Screenshot `app/build/dev-more-paged.png`, dumps `app/build/dev-more-1.xml`, `dev-more-2.xml`.

**Tests:** `moreResultsPagesTheCatalogueForwardWithoutReprobingPageOne` — page 1 yields 12 rows with the button visible, one press yields 13 and hides the button, and the fixture records exactly pages `[1, 2]`; the fixture gained `cataloguePageTwo`/`catalogueHasMore` and its call log is now `Triple(source, query, page)`. `SourceSearchActivityTest` **24/24**.

**NOT RUN:** paging past page 2; provider rate-limit during paging; a mixed query where one source has more and another does not; phone layout of the new button.
## SEARCH-CATALOGUE-003 (C4-lite) — the candidate cap is visible (2026-11-05)

Catalogue search verified at most 12 candidates per source and always took the first provider page, but the status only said "Katalogda N doğrulanmış sonuç" — a reader could not tell whether "N" was everything the catalogue had. This makes the denominator explicit without promising paging that does not exist.

- The pass now counts how many candidates it actually looked at (`catalogueTried`) and whether any source hit the per-source cap (`catalogueTruncated`).
- Primary status is `Katalogda {verified}/{tried} aday doğrulandı`, and when the cap was hit a detail line adds `İlk 12 aday arandı.`
- Counters reset on every new query and every new catalogue run, so a stale denominator can never be shown.

**Device evidence (TV, debug build):** query `kill` → `Katalogda 10/12 aday doğrulandı` with the detail `… · İlk 12 aday arandı.` and ten verified cards; screenshot `app/build/dev-c4-catalogue.png`, dump `app/build/dev-c4b.xml`.

**Tests:** `catalogueStatusReportsTheHonestCandidateDenominator` (two candidates, one failing probe → `1/2`) and `catalogueStatusAdmitsWhenOnlyTheFirstCandidateBatchWasSearched` (twelve candidates → the truncation note). The fixture gained a `failing` id set so a failing probe can be expressed without touching production. `SourceSearchActivityTest` **23/23**.

**Deliberately still open:** actual paging / a "more results" action. That is the M half of C4 and needs a second request per provider plus a probe budget for the next batch; the wording now tells the truth in its absence, so it is not misleading.

**NOT RUN:** paging, >12 candidates, a second provider page.
## SEARCH-UI-001 (C2) — search-surface usability pass (2026-11-05)

The user deferred this twice and then named it as the next step ("çok usable değil", "c2 den"). Scope came from the Analyst: the status area stacked up to thirteen newline-joined clauses, the scope text appeared twice, the selected chip had no visual state, and the screen had no TV variant.

**Layout.** The search screen is now ordered query → catalogue action → source chips → status → retry → results, so the chips sit directly under the field they filter. The long paragraph became a single line (`Etkin kaynaklarda ara · katalog için "Katalogda ara"`) and the duplicated dynamic scope clause was removed from the status.

**Status.** One primary line says what the grid shows (`N eşleşme`, the catalogue count, "katalogda eşleşme bulunamadı", the empty-filter note, or a registry/empty state) and at most one compact detail line adds caveats joined by `·`. The combined error clause was split so a zero is never printed: `0 kaynak yüklenemedi · 1 içerik doğrulanamadı` became `1 içerik doğrulanamadı`. A test pins the shape (`statusStaysCompactAndDoesNotRepeatTheScopeText`: ≤2 lines, scope text not repeated, count present).

**Selected chip.** New `drawable/catalog_chip_background.xml` adds a `state_selected` item (red fill, white 2 dp stroke) alongside focused/pressed/default, and `chip()` now uses it, so the active source is visible instead of only being marked in code.

**Television.** New `layout-television/activity_source_search.xml`: 24 dp padding, 28 sp heading, 56 dp minimum targets, 16 sp secondary text — same ids, so behaviour is unchanged. The screen also stopped hijacking focus on entry: the query field is only auto-focused on a touch device, and the activity declares `windowSoftInputMode="stateAlwaysHidden|adjustPan"`, so the soft keyboard no longer covers the results on a TV before anything is typed.

**Device evidence (TV emulator, debug build):** before `app/build/dev-c2-search.png` — keyboard covering half the screen, four-line status with `0 kaynak yüklenemedi`. After `app/build/dev-c2-search2.png` — no keyboard, single scope line, chips under the query with the selected `Tümü (7)` rendered in red, two-line status, five cards per row with visible titles. Dumps: `app/build/dev-c2-search2.xml`.

**Verification:** `SourceSearchActivityTest` **21/21** (one new status-shape test). Full suite and device acceptance were not repeated — the change is layout/strings plus one focus rule, and the user forbids redundant gates.

**NOT RUN:** phone/tablet layout of the new order; TalkBack reading of the two-line status; D-pad traversal of query → chips → grid on a real remote; behaviour with a very long chip row (overflow scrolling) on a narrow screen.
## SEARCH-CATALOGUE-002 — catalogue rows obey the same view rules (2026-11-04)

Analyst review of the newest feature found four places where catalogue rows bypassed the rules local rows already follow; this closes them. `SourceSearchActivity.render()` now:

- applies the **source filter to catalogue rows too** (previously `filter` touched only `local`, so selecting source B still showed source A's catalogue hits);
- keeps catalogue rows only while they are **still verified** — `coordinator.freshness(...)` is re-checked on every render, so an item whose TTL expired is **removed** instead of lingering as an unclickable card;
- computes chips and counts from **local + catalogue matches together**, so `Tümü (N)` (and each chip) describes exactly what the grid shows, and catalogue-only sources get a chip;
- derives chips from every live source rather than only from sources with matches, so the source the user filtered on stays visible and switchable at zero matches;
- includes catalogue rows in the **expiry timer**, so a catalogue TTL expiry re-renders even when no local row expires.

**Tests** (`SourceSearchActivityTest`, targeted run only — `-Pkotlin.compiler.execution.strategy=in-process -Pkotlin.incremental=false`): `catalogueResultsFollowTheChosenSourceFilterAndChipCounts` (two sources, catalogue hit for A, chip on B → one card from B, chip total still describes the matched set) and `expiredCatalogueResultDisappearsInsteadOfStayingInert` (short TTL → the catalogue card is gone after the clock advances). Class result **20/20**. Per the user's no-redundant-tests rule, no full suite and no device run were spent on this change.

**NOT RUN:** catalogue rows under a *pruned* registry mid-search, TV focus after a catalogue TTL expiry, phone layout.
## SEARCH-CATALOGUE-001 — search moved to the rail and extended to provider catalogues (2026-11-04)

User decisions in this round: the search entry must leave the Home top bar and live in the **left navigation rail**, and search must find content that the Home screen never loaded (their example: *Dressed to Kill* on Internet Archive). QA/PO were re-enabled, but the user also insisted on **no redundant tests**, so verification was targeted rather than a blanket re-run — except for one full-suite run after the shared `ArchiveRepository` query change, because that file is used by the Archive catalogue screens too.

**1. Search entry moved.** Four layout variants (`layout`, `layout-w600dp`, `layout-television`, `layout-w600dp-television`) gained a fifth `catalogNavSearch` destination after `Kaynaklar`; the header `catalogSearch` button was removed from `catalog_home_content.xml`. `CatalogHomeActivity` now wires the nav button (launch-once guard, focus return, `SEARCH_FOCUS` target) — `content.catalogSearch` had four references and all moved. String `catalog_nav_search` = "Ara". `CatalogShowcaseTest` destination-count assertions moved from four to five and the test names were renamed honestly; the search/touch/focus-return assertions were repointed to the new button, not dropped.

**2. Catalogue search (explicit action only).** `SourceSearchActivity` gained a `Katalogda ara` button (visible for queries of two or more characters) and the IME search action also triggers it. Nothing runs per keystroke; the query is only sent when the user asks. Per provider:

| Provider | What "catalogue" means | Implementation |
|---|---|---|
| ARCHIVE | the provider's own title search | `ArchiveRepository.search(1, query)` |
| TILVIDS | PeerTube instance search | **new** `TilvidsRepository.search(query, page)` → `/api/v1/search/videos?search=…` |
| M3U | the playlist file *is* the catalogue | the source's own loaded list, filtered locally |
| HLS | a single item | same local filter |

Candidates are capped at **12 per source**, then verified through the shared coordinator (2 concurrent, 8 s pass deadline) and only verified items are rendered — the V3 rule holds. Results merge into the same grid, de-duplicated against the local rows by `(source, id)`; a catalogue row keeps the existing registry/revision/freshness guard before it may launch. The status line reports `Katalogda N doğrulanmış sonuç`, a no-match message, and per-source error counts; the scope text was rewritten because the old one claimed the full catalogue was never searched.

**3. Title matching relaxed after measuring the real API.** The previous clause was a quoted phrase (`title:"dressed to kill"`). Measured against archive.org:

| Query | Results |
|---|---|
| `title:"dressed"` | 7 |
| `title:"dresse"` (partial) | **0** |
| `title:"kill dressed"` (reversed) | no phrase match |
| `title:(kill AND dressed)` | 6 |
| `title:dresse*` | 7 |

So `ArchiveRepository.titleClause` now requires every word (order-free) and treats the **last** word as a prefix: `title:(dressed AND kill*)`. Tokens are reduced to letters/digits and Lucene operators (`AND`/`OR`/`NOT`/`TO`) are dropped, so a typed `OR title:*` cannot alter the query; the existing injection and 160-character-cap tests were re-pointed to the new shape and still pin both properties.

**4. Result cards.** They now show the **title first** and the source label second — the first device run showed only `Internet Archive · feature_films…` because the two-line label consumed the title. `M3uCatalogAdapter` gained optional `itemWidthDp`/`imageHeightDp` so the search grid can use a compact card (150 dp wide, 92 dp artwork) with the title visible; Home rails are unchanged.

**Device evidence (TV emulator, API 30, debug build):**
- `dressed to kill` → **5** verified results (five `Dressed…` cards from Internet Archive).
- `dresse` (partial) → **6** verified results, including `Dressed To Fire Royal Warrors`.
- `kill dressed` (reversed) → **5** verified results.
- Status during the run: `Katalogda 6 doğrulanmış sonuç · 1 kaynak kısmen doğrulandı · 0 kaynak yüklenemedi · 1 içerik doğrulanamadı` — i.e. the sixth candidate that could not be verified was **not** shown.
- Screenshots: `app/build/dev-search-catalogue3.png`, `app/build/dev-prefix-reverse.png`; dumps `app/build/dev-search-6.xml`, `dev-prefix-1.xml`, `dev-prefix-3.xml`.

**Verification:** full unit suite **52 classes / 481 tests / 0 failures / 0 errors / 0 skipped** after the shared-query change; targeted runs used earlier in the round. This is a Developer/root precheck, not an independent gate — no Tester or PO round was run for this increment (QA/PO were re-enabled by the user but the increment has not been queued for them yet).

**NOT RUN:** Tilvids catalogue search on a device (no Tilvids source on this emulator); M3U/HLS catalogue path beyond the local filter; paging past the first catalogue page; >12 candidate windows; rate-limit and deadline behaviour of the catalogue pass on device; TalkBack wording; phone layout of the new button and chips; physical device/release build.

**Deferred by user:** the whole search surface needs a usability pass later ("genel bütün alanları çok usable değil") — card density, chip placement, status verbosity and TV focus order are explicitly a future UI round, not part of this increment.
## SOURCE-SEARCH-FILTER-001 — per-source filter chips (2026-11-04, Developer only)

User picked the handoff's suggested next increment: choose a source inside the common verified search using results that are already loaded. Developer-only phase — QA/Tester and PO stay off, no commit, no APK/device work.

**What it does.** The search screen now shows a horizontal chip row above the result grid: `Tümü (N)` followed by one chip per source that has title matches, labelled with the source label and its own match count. Choosing a chip narrows the grid to that source; choosing it again (or `Tümü`) clears the filter. The chips are a **purely local view** over rows that are already loaded, verified and title-matched — no load, no probe, no re-verification, and no per-keystroke network. The row hides itself when only one source is visible and no filter is active, so single-source screens are unchanged.

**Contract details:**
- The active filter is stored as `sha256(source.key)`, never the raw address, so a saved-state bundle carries no source URL (the existing `?token=SECRET` assertions still cover the bundle).
- The filter survives recreation through the saved bundle and is **dropped when its source disappears** (removed, disabled or replaced): the render path validates it against the live registry each time.
- A filter that no longer matches anything keeps its chip visible and the status line adds `Bu kaynakta eşleşme yok.` instead of leaving an unexplained empty grid; counts in the status (`%1$d eşleşme`) follow the filtered result set.
- Chips are real buttons (`minHeight`/`minWidth` 48 dp, selected state exposed through `isSelected` and a `…, seçili` content description) so touch and D-pad reach them; the status TextView keeps its existing polite-live-region handling.

**Files:** `ui/catalog/SourceSearchActivity.kt` (`filter`, `renderFilters`, `chip`, `sourceToken`/`digest`), `res/layout/activity_source_search.xml` (the scroll+container), `res/values/source_search.xml` (four strings).

**Tests (3 added, `SourceSearchActivityTest`):**
- `sourceChipsFilterLoadedResultsLocallyWithoutReloadingOrProbing` — two sources, both matching; the chip row is visible with three children, `Tümü` reports 2, selecting the first source narrows to one card from that source, the chip reports itself selected, and `loads`/`probes` are **unchanged**; `Tümü` restores both.
- `filterSelectionIsHashedRestorableAndResetsWhenItsSourceDisappears` — selecting the second source filters to its card; the saved bundle carries a 64-hex `filter` and no `SECRET`; recreation restores the filtered view; removing that source and resuming drops the filter and hides the chip row.
- `filteredSourceWithoutTitleMatchExplainsTheEmptyResult` — after narrowing and then typing a query that only matches the other source, the grid is empty and the status explains it with `source_search_filter_none`.

**Verification:** full unit suite, forced rerun — **52 classes / 476 tests / 0 failures / 0 errors / 0 skipped** (`SourceSearchActivityTest` = 14). This is a Developer precheck, not an independent gate.

**Environment note (blocking for normal runs, worked around):** the out-of-process Kotlin compile daemon now fails with an internal `Must hold StorageLock read lock to access PagedFileStorage` error (also seen as a `kspDebugKotlin` failure); clearing `app/build/kspCaches`, `app/build/kotlin` and all daemons did not fix it. The suite passes with `-Pkotlin.compiler.execution.strategy=in-process -Pkotlin.incremental=false` (properties quoted — unquoted, PowerShell splits them and Gradle reports "Task '.compiler.execution.strategy=in-process' not found"). No project file was changed for this; it is a local daemon-cache problem.

**Limits (NOT RUN):** real TV/touch D-pad traversal of the chip row, IME interplay, chip overflow scrolling on a narrow phone layout, TalkBack wording for the selected chip, filter behaviour across provider error states, and any device/APK verification. The row was exercised only under Robolectric at `w360dp-h800dp-mdpi` and the existing television qualifier.
## F4-RESIDUAL-001 — Retry continuation fix and device re-check (2026-11-04)

The continuation defect recorded above (`C4b`) was fixed after an Analyst root-cause pass and accepted at code/unit level by the PO. This entry records the *evidence*; the acceptance verdict is the PO's and is appended separately.

**Root cause (Analyst, confirmed independently by QA-028).** `HomeSourceShelves.kt:261` kept the continuation cursor only when `windowed == previousWindow`, but every real load builds new `SourceContentIdentity` instances and that class has no structural equality, so the comparison was always false, `startIndex` reset to 0 and the continuation never engaged in production. The UI test was masked because its fixture returned the same list instances. A second defect compounded it: already-`FAILED` records re-entered `pending` on every pass and counted toward `ABORT_AFTER_FAILURES`.

**Fix (four production files, uncommitted on `3cd4552`):**
1. `HomeSourceShelves.sameWindow(a, b)` — compares window size and, in order, each entry's `id`, `title`, `poster`, `playbackUrl`; the cursor line uses it. Foundation equality classes were deliberately left untouched.
2. `PlayabilityCoordinator` — snapshots known-failed indices after hydration and before `pending`; a re-probed FAILED index neither increments nor resets the consecutive-failure run. `RATE_LIMIT` handling and the first-pass abort are unchanged.
3. `PlayabilityStore.prune` — keeps FAILED records (removes only expired VERIFIED + UNKNOWN). This came out of a gate failure: `resume()` → `flushEvidence()` → `prune` was wiping the known-failure set, so the fix silently degraded after any flush. Bound: the store's LRU capacity; FAILED never satisfy `isFresh` and are never persisted.
4. `VerificationMeasurement` — `probeStart`/`firstProbe`, printed only in the debug-gated `HomeVerification` line, because aggregate counters cannot prove the cursor was applied.

**Code/unit evidence:** forced gate 51 classes / **456 tests** / 0 failures / 0 errors / 0 skipped, lint 0 errors / 68 warnings. QA-029 (fresh Tester) reproduced that and ran mutations: reverting `sameWindow` kills 1 test, the known-failure exclusion 5, the prune skip 2, and forcing `probeStart` to 0 kills 1. Open test-only ticket: size/poster clauses and the "neither resets" half are unpinned (M6/M7/M5 survive), and the two older retry tests should enable the fresh-instance fixture.

**Device re-check (TV emulator, debug APK `7069E226027E8605C8F5DF2442B3C984850871FA534E6372188E9831B2025BD5`, crafted 7-entry M3U: six locally dead entries (404 inferred; statuses were not captured) then one good entry (reported as HLS; the playlist itself was not captured), registered through the product flow; evidence `app/build/dev-c4c/`):**
- The APK's dex contains `probeStart=` and `firstProbe=` twice each. **Provenance is closed by the PO**, who pulled the installed `base.apk` off `emulator-5554` read-only and hashed it to the same `7069E226…25BD5`, with `lastUpdateTime 2026-11-04 12:51:06 GMT` (15:51:06 host) — 58 s before the first scenario request. The old-APK negative control belongs to QA-030; that old APK is no longer retained, so the comparison is corroboration only.
- **Pass 1:** `end=EARLY_ABORT window=7 published=0 NEW_VERIFIED=0 probeStart=0 firstProbe=0 totalMs=478` — canonical pass, no card, the good entry untouched.
- **One Retry:** `end=COMPLETED window=7 probeStart=5 firstProbe=5 CACHE_VERIFIED=0 NEW_VERIFIED=1 published=1 totalMs=368 firstRailPreDrawMs=282` — the cursor was applied, a **fresh** verification happened, and one card is **attached at the viewport bottom** with `Bu kaynakta 1 içerik gösteriliyor.`, the Retry affordance gone. The card is clipped, so its title is readable only in the `state3.xml` dump and its top edge in the screenshot.
- **Probe-order evidence:** the playlist server's request log shows pass 1 stopping at `/deadE.mp4` and the **first request after the Retry being `/deadF.mp4` (index 5), not `/deadA.mp4`**. the good URL is **absent from the local server log**; because the playlist itself was not captured, its external host is **inferred** — that literal clause is unverifiable and the index-5 evidence is what carries the claim.
- **Reading note:** the retry pass still reports `COMPLETED_FAILURE=6` while publishing one card. The histogram covers the **whole window** (six dead re-probed plus one good), so it must never be read as "Retry failed again".
- The crafted source was removed through the product flow (registry verified back to the three original sources); the playlist server and the logcat stream were stopped; `app/build/dev-c4c/after-retry.png` shows the card's top edge only (attached at the viewport bottom; the title is in `state3.xml`).

**Capture caveats (QA-030):** the logcat stream is tag-filtered and UTF-16LE, spans only 12:53:17–12:54:32 and ends ~2.1 s after the restart, so the cleanup is not in it and a crash/ANR after that window is not excluded; the playlist's own contents and HTTP status codes were not captured, so "404" and the entry order are inferred; the APK marker scan is a presence check (one of the two `probeStart=` hits is the data class's `toString()` field list), not behavioural proof, so provenance rests on the scan plus the device log emitting the new tokens; `pass1.txt` and `before-retry.xml` in that folder belong to the **earlier 15:52 run**, and the accepted run's pre-Retry state is `state2.xml`; the apparently repeated HLS/M3U/ARCHIVE lines are duplicate emissions of the same measurement (finish log plus pre-draw replay, identical `totalMs`), not extra passes; and the good card is clipped at the viewport bottom, so its title appears in the dump rather than the screenshot. **Access-log scope:** the earlier 15:52 clusters are pre-capture and belong to the previous run; the assessed run is 15:53:20 (pass 1) and 15:53:50 (Retry), and the post-restart 15:54:32 `list.m3u` request has **no** captured summary because the stream ended first. **Timeline coherence:** the request clusters are 29.863 s apart and the summaries 29.750 s apart; subtracting the 110 ms difference in pass duration gives 29.753 s, a 3 ms residual, with one constant host/device offset of ≈0.53 s (device GMT vs host +03). **Cleanup dumps** are content-identical to the previous round's equivalent screens, so the registry *content* is accepted rather than dump freshness.
**PO final ruling (2026-11-04): FAILED lifted — ACCEPTED, bounded scope.** The PO closed the provenance caveat itself by pulling the **installed** `base.apk` off `emulator-5554` read-only: its SHA-256 is `7069E226027E8605C8F5DF2442B3C984850871FA534E6372188E9831B2025BD5`, identical to the APK under test, and `lastUpdateTime 2026-11-04 12:51:06 GMT` (= 15:51:06 host) sits 58 s before the first scenario request — so the installed artifact is byte-identical to the tested one and the dex scan is corroboration only.

**Accepted scope, exactly:** TV emulator/API 30 debug build; a seven-entry crafted M3U (six locally dead, one good) registered through the product flow; cold restart; pass 1 `end=EARLY_ABORT` with 5 failures and 2 queued, `published=0`; **exactly one** explicit Retry → `end=COMPLETED`, `probeStart=firstProbe=5`, first probe `/deadF` (index 5), `NEW_VERIFIED=1`, `published=1`, status `Bu kaynakta 1 içerik gösteriliyor.`, one card clipped at the viewport bottom, no Retry affordance; cleanup back to the three original sources. `COMPLETED_FAILURE=6` is this pass's **whole-window** count (A–E known failures re-probed plus F failing for the first time), not a Retry failure — read `end=`, `NEW_VERIFIED` and `published` together.

**Access-log scope (recorded so the numbers cannot be misread):** the earlier 15:52 clusters are pre-capture and belong to the previous run; the assessed run is the 15:53:20 (pass 1) and 15:53:50 (Retry) pair; the post-restart 15:54:32 `list.m3u` request has **no** matching summary because the capture ended first. Timeline coherence: a single constant host-ahead offset of ~0.53 s places every burst inside its pass window, and 29.863 s between request clusters minus a 110 ms difference in pass duration gives 29.753 s against the 29.750 s summary gap.

**Caveats accepted without a re-run:** playlist contents and HTTP status codes were not captured (404, the entry order and the external host are inferred); the tag-filtered UTF-16LE logcat is 22 lines and ends 2.1 s after the 12:54:30 restart, so the cleanup is outside it and no full-session crash/ANR claim is made; the cleanup dumps are content-identical to the previous round's equivalent screens, so the registry **content** is accepted, not dump freshness.

**NOT RUN:** a second or repeated Retry; other windows, orders, failure kinds or deadline cuts; process death and rotation; phone, physical device and release build; an unfiltered log or a local proxy for the good URL; playlist/status capture; the full suite and lint for this round. **Not a release sign-off.**
**CLOSED (verified in the working tree, 2026-11-04):** the `sameWindow` size/poster clauses and the "neither resets" half of the known-failure rule are no longer unpinned — `HomeSourceShelvesPlayabilityTest` loops size/poster/metadata/signed-url/order with `freshInstances = true` and `PlayabilityCoordinatorTest.interleavedKnownFailureNeitherIncrementsNorResetsTheNewFailureStreak` pins the counter rule; the two older Retry tests also enable fresh instances. Historical wording kept below for context. **Old wording:** the `sameWindow` size/poster clauses and the "neither resets" half of the known-failure rule are unpinned (mutants M7/M6/M5 survive), and the two older explicit-retry tests should enable the fresh-instance fixture so M1 is caught by more than the new test. No production change is implied by any of these.

**Not a release sign-off. Commit freeze unchanged; no commit.**## DIAG-001 — verification failure reason in run-local diagnostics (2026-11-04)

Next increment after `3cd4552`, chosen by the user: diagnose the single Archive verification failure **without** assuming the link is dead and without changing policy blindly. Analyst design first (process rule), and the design's own conclusion is that the missing piece is **visibility**, not policy.

**Finding.** The verifier already computes the cause — `PlayabilityRecord.failure` holds an `ArchiveErrorKind` (`PlayabilityVerifier.kt:98-100`, throw sites `:82-95/:123/:168/:177/:185/:204/:211/:214`, HTTP map `:225-232`) — and the coordinator carries it intact (`PlayabilityCoordinator.kt:201`). It is dropped only at the measurement call (`:158-160` passes an `Outcome` only), so a device run can report "1 failure" but never why.

**Design (two production files, ~12 lines, no policy change).**
- `VerificationMeasurement.completed(index, outcome, failure: ArchiveErrorKind? = null)` stores the kind inside the existing `@Synchronized` block.
- `Summary` gains a **fixed histogram** — counts over `ArchiveErrorKind.values()` plus an `UNKNOWN` bucket — never a per-item list, so the shape is constant for a 6-item and a 200-item window.
- `diagnostic()` gains exactly one token before `published=`, e.g. `failureKinds=ACCESS:0,NETWORK:0,TIMEOUT:1,PARSE:0,UNAVAILABLE:0,RATE_LIMIT:0,UNKNOWN:0`, with the invariant `Σkinds + UNKNOWN == count(COMPLETED_FAILURE)`. `UNKNOWN > 0` means a FAILED record arrived without a kind — a bug, not a cause.
- Rejected: folding kinds into `Outcome` (breaks the existing `count(COMPLETED_FAILURE)` assertions and inflates the taxonomy) and per-item logging inside the data layer (unbounded, not debug-gated).

**Privacy.** The only `Log.*` call in `app/src/main` is the debug-gated `HomeVerification` line (`HomeSourceShelves.kt:471`). The measurement API receives an index, an outcome and an enum; content keys, source keys, URLs and titles never enter that path, so the diagnostic cannot leak a locator. Evidence semantics are untouched: a FAILED record still carries null evidence, never satisfies `isFresh`, and is never persisted.

**How the diagnosis is read.** `adb logcat -c; adb logcat -s HomeVerification:D` on a debug build, then the **cold** pass line (`CACHE_VERIFIED` ≈ 0). **Read `end=` first:** a `DEADLINE` pass carries no kinds at all, so an all-zero histogram there means "no probe completed", not "no failures". Implications: TIMEOUT ⇒ the 3/3/6 s catalogue envelope or archive.org metadata exceeded it (slow-but-alive); UNAVAILABLE ⇒ for Archive most likely a **pre-request catalogue rejection** (missing metadata / NO_MP4 / RESTRICTED / OUTSIDE_COLLECTION) or 404/410 — the strongest misread risk because it conflates two causes; ACCESS ⇒ 401/403 (UA/geo); NETWORK ⇒ IO/TLS/DNS, a rejected redirect, or the coordinator's catch-all (possible app bug); PARSE ⇒ HLS/oversize only, unexpected here; RATE_LIMIT ⇒ 429, and for Archive it should be accompanied by `end=RATE_LIMIT`.

**Explicit limit.** A single sample cannot justify a tuning change; the precedent in this project is ≥3 cold passes on unchanged code.

**Deferred by design:** splitting `UNAVAILABLE` into catalogue-rejection vs probe-404 is a taxonomy change and stays out of this increment.
### DIAG-001 — device result and root cause of the single Archive failure (2026-11-04)

Diagnostic captured on the TV emulator (`Television_720p_API_30`) with a debug build, after clearing **only** the derived evidence file (`files/playability/evidence.json`) so the pass would probe instead of serve cache. Favorites, progress and the source registry were untouched.

Cold pass, from `adb logcat -s HomeVerification:D`:

```
provider=ARCHIVE end=COMPLETED window=6 CACHE_VERIFIED=0 NEW_VERIFIED=5 COMPLETED_FAILURE=1
ACTIVE_DEADLINE=0 QUEUED_DEADLINE=0 QUEUED_EARLY_ABORT=0 QUEUED_RATE_LIMIT=0
ACTIVE_CANCELLED=0 QUEUED_CANCELLED=0
failureKinds=ACCESS:0,NETWORK:0,TIMEOUT:0,PARSE:0,UNAVAILABLE:1,RATE_LIMIT:0,UNKNOWN:0
published=5 totalMs=5599
```

So the single failure is **UNAVAILABLE** — not a timeout, not a network fault, not a rate limit, and the pass completed normally (`end=COMPLETED`, no deadline or abort).

**Which item, and why.** The diagnostic deliberately carries no identifiers, so the failing record was identified by difference: the persisted evidence holds the five verified `archive:<identifier>` keys, and the app's exact catalogue query (`collection:feature_films AND mediatype:movies AND licenseurl:*`, `downloads desc`, `identifier asc`, `rows=20&page=1`) returns this order: `HisNewJobCharlesChaplin-1915`, `sex_madness`, `charlie_chaplin_film_fest`, `his_girl_friday`, `VoyagetothePlanetofPrehistoricWomen`, `house_on_haunted_hill_ipod`. The five persisted keys are items 2–6, so the failure is **`HisNewJobCharlesChaplin-1915`**.

Its `archive.org/metadata` response explains it: the item has `mediatype: movies` and is in `feature_films`, but its **files list contains no video derivative at all** — only the torrent, `files.xml`, `meta.sqlite`, `meta.xml`, `reviews.xml` and a thumbnail, with `item_size` ≈ 20 KB for a record that claims `runtime 20:33`. `resolvePlayback` therefore finds no acceptable MP4 and fails **before any stream probe**, which is exactly the `UNAVAILABLE` / no-derivative path and is mapped correctly.

**Conclusion.** The application behaved correctly: it declined to show a card for an item whose Archive record has no playable file. This is a catalogue-data condition, not an app defect, a dead link or a sign that the probe envelope is too tight — so **no tuning or policy change is justified** (and the earlier caution stands: one sample never justifies one). The "5 of 6" count is honest, and the failure is permanent for that item until Archive restores a derivative.

**PO (2026-11-04): DIAG-001 ACCEPTED, increment only.** The PO re-derived the evidence from the XML/log (51 classes / 449 tests, 0 failures, lint 0/68, all 51 XMLs from the same run), corroborated the device cold pass ending `COMPLETED` with `UNAVAILABLE:1`, and independently re-fetched both the exact catalogue query and the failing item's metadata, confirming that `HisNewJobCharlesChaplin-1915` has no video derivative (~20.8 KB, no MP4) so `resolvePlayback` throws `UNAVAILABLE` before any probe. The diagnosis was judged **sound and sufficient**; the catalogue-rejection/404 split is optional future observability, not an acceptance gap. No wording or extra hiding is to be added for a per-item unavailable case — the existing Home gate is the correct behaviour.

**Ticket closed (2026-11-04, test-only).** Two tests now cover the weakness: `mixedFailureHistogramsAreWindowIndependentInShapeButNotCounts` (window 6 with `TIMEOUT/NETWORK/UNAVAILABLE` and window 200 with `UNAVAILABLE/PARSE/RATE_LIMIT`; exact tokens, identical key set and order, different counts, invariant `Σ + UNKNOWN == COMPLETED_FAILURE` in each) and `deadlineAfterACompletedFailureKeepsItsKindAndCountsNoCutItems` (one completed `FAILED(TIMEOUT)`, pass ends `DEADLINE`, exact token, the five cut items contribute zero, invariant holds). Forced gate: **51 classes / 451 tests / 0 failures / 0 errors / 0 skipped**, lint **0 errors / 68 warnings**; the production diff is unchanged (`PlayabilityCoordinator.kt` +1/−1, `VerificationMeasurement.kt` +29/−4) and only the test file grew (+182/−2).

**QA-026 (fresh independent Tester, mutation-checked): PASS.** It reproduced the counts, confirmed no production change, and ran mutations: a content-dependent token mutation killed **both** new tests, and a "deadline clears the captured kind" mutation killed **only** the new deadline test — so both are genuinely regression-sensitive. The invariant mutation killed both; a zero-initialisation-only mutation survived and was judged behaviourally neutral because `diagnostic()` iterates the enum (INFO, no gap). Four INFO observations (non-load-bearing map init, a 100 ms deadline timing, a redundant `assertNotEquals`, the invariant being implied by the exact tokens) — no fix needed.

**INFO note (QA-025):** OBS-02 (`failureCounts` exposed as a mutable map) and OBS-04 (a fixture-specific ≤360 bound) are INFO and need no ticket.

**NOT RUN:** an independent device/logcat reproduction (the capture is root-executed and a single sample), the taxonomy split, physical device, TalkBack, release build, and a PO Gradle rerun.
**Follow-ups (not required):** the deferred taxonomy split — distinguishing *catalogue rejection (no acceptable derivative)* from *probe 404/410* inside `UNAVAILABLE` — would make this self-evident from the log instead of requiring the difference analysis used here. It stays a separate, optional increment; nothing here justifies changing verification policy.
 No user-visible surface is added — the user-facing truth (partial count, `verify_timeout`, Retry) is unchanged, and "ACCESS vs TIMEOUT" is not actionable for an end user.
## V3 target acceptance — NOT RUN / future work

### V3-CATALOG-STORE-001 — metadata-index Developer gate PASS

- Implemented optional `CatalogIndexStore.kt`, actual asynchronous capture/reconcile callers in HomeSourceShelves and injectable creation in CatalogHomeActivity; storage DTO never converts to playable HomeSourceItem. Metadata index remains separate from Room v1/Registry/user history. No full unified UI, Availability/TTL or TMDB integration.
- Developer command: `./gradlew.bat --offline --no-daemon --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2048m' --console=plain :app:compileDebugKotlin :app:testDebugUnitTest`. Initial filters `com.yourname.app.data.catalog.CatalogIndexStoreTest`, `com.yourname.app.ui.catalog.HomeSourceShelvesTest`, `com.yourname.app.data.catalog.SourceRegistryStoreTest`, `com.yourname.app.data.catalog.ContentIdentityTest`:37 executed/32 PASS/5 FAIL. Failures were new persistence/capture assertions, not waived.
- Root cause proven by file-state/platform log: Windows AtomicFile `finishWrite` logged failure renaming metadata.json.new over existing metadata.json, leaving the first snapshot. Test-only shadow replaces that private rename operation with atomic replacement; platform start/read/fail behavior retained. Production checks committed bytes/no leftover .new and reports false on silent failure; no delete-old-file workaround added. Actual Android device filesystem durability remains **NOT RUN**, not inferred from the fixture.
- Final same compile/test tasks, only affected `CatalogIndexStoreTest` + `HomeSourceShelvesTest`: **24/24 PASS** (8+16),0 failures/errors/skips. Developer reports unchanged initial Registry7/Identity6 passing;37 relevant passing tests across runs, **not a final37-test or full-suite rerun**. Root verified final2 XML counts/log and CRLF-aware diffcheck; did not rerun tests.
- Evidence (Git-ignored): `.gradle/v3-catalog-store-tests.log`, `.gradle/v3-catalog-store-final.log`, `.gradle/v3-catalog-store-diagnostic-atomic.log`, final XML `.gradle/v3-catalog-store-evidence/`. Single correction after proven host behavior; no extra QA/PO sessions.
- Covered: restart typed/shared Archive identity and unknown Tilvids roundtrip; pending M3U/HLS metadata without locators/signed covers/transient IDs; bounds/control/unicode fields/version/corrupt/forged identity/atomic failure/cancel/older observation; current registry revision read filtering and prune; live success capture isolated from UI and failure; cached metadata never populates cards or launches media.
- Limits: a Registry change after commit can leave obsolete owned metadata bytes until reconciliation, but current reads filter them immediately. Only recognized public Archive/Tilvids covers persist; playlist logos stay fresh-memory-only. Metadata observedAt is not playable verification. No user-state migration, new lint/full suite/APK/device/live-provider validation; independent QA0/PO deferred.

#### Acceptance scope and deferred manual checks

- Separate versioned app-private AtomicFile index,512KiB/10 source snapshots/10 visible rows per source; bounded title/cover/identity fields. Source digest+registry revision+observedAt identifies snapshot freshness, not playable verification. No raw source or media locators, transient UI IDs, signed/query artwork URLs or invented pending ContentIds persisted.
- Actual caller: successful current live Home fetch records metadata without blocking rendering/playback; index failures are nonfatal. Resume reconciles enabled registry identities/revisions; removed/disabled/re-added old source snapshots excluded, user state untouched. Cache is off the display/playback authorization path.
- Planned offline tests: restart roundtrip typed Archive/Tilvids and anonymous pending M3U/HLS, validated fields/caps/version/corruption/atomic failure, concurrent revisions/cancellation, source removal/re-add filtering, successful-only Home capture/no stale cache playback. Target CatalogIndexStore/HomeSourceShelves/SourceRegistryStore/ContentIdentity; no unnecessary full-suite or user-state migration tests.
- Planned scoped checks above are now covered by the executed gate with the documented host limitation. Real Android disk/process restart, low-storage failure and device Home input/visuals remain NOT RUN. Room/history/favorites/hidden preferences and current provider playback remain outside edit scope.

**V3-DATA-001 identity foundation Developer precheck PASS, not the whole target below.** Typed identities and read-only legacy bridge implemented; compile +7 targeted classes71/71 PASS as recorded next. No Room upgrade/data migration, persistent catalog, TMDB lookup or full unified UI. Independent QA0/PO/APK/device/live remain deferred.

### V3-DATA-001 — executed Developer gate (2026-11-03)

- Command: `./gradlew.bat --offline --no-daemon --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2048m' --console=plain :app:compileDebugKotlin :app:testDebugUnitTest`, filters `com.yourname.app.data.catalog.ContentIdentityTest`, `com.yourname.app.data.archive.ArchiveProgressStoreTest`, `com.yourname.app.ui.archive.ArchiveDetailsActivityTest`, `com.yourname.app.ui.archive.ArchiveDetailsFavoritesTest`, `com.yourname.app.data.catalog.HomeSourcesTest`, `com.yourname.app.ui.catalog.HomeSourceShelvesTest`, `com.yourname.app.ui.catalog.CatalogShowcaseTest`.
- Result **BUILD SUCCESSFUL;71 tests/7 classes/0 failures/0 errors/0 skipped**. Per class respectively6/17/10/8/5/13/12. First invocation compiled production successfully but stopped before tests on new test-fixture nullable smart-cast/Boolean-return signature errors; fixture corrected and same finite gate rerun. No ignored tests or independent Tester call.
- Evidence: `.gradle/v3-data-tests-final.log`, `.gradle/v3-data-evidence/TEST-*.xml` (Git-ignored). Root read every preserved XML count and final successful log and checked diff with existing CRLF normalization; did not rerun tests.
- Covered: repeatable namespaced IDs/strict legacy alias parsing, shared-ID kind separation (TMDB movie vs series same numeric ID unequal), rejected known-type conflicts, Tilvids provider-local/UNKNOWN, M3U/HLS pending without title/URL-derived durable IDs, exact existing Archive position/favorite read through actual Details/store/DAO fixture, no read rewrites, favorite write preserving old key/position/hidden prefs, Archive routing from validated alias rather than transient UI key, current provider routes and focus regressions.
- Limits: no cross-provider edition/progress merge, durable M3U/HLS identity/resume, persistent shared Content/Availability database, actual schema migration or provider-availability verification. No new full-suite/lint/APK/device/live checks. QA rounds0; PO deferred. Earlier Registry evidence is retained for its own increment, not newly rerun by this gate.

User authorized documenting the design, not running these checks or implementing the remaining V3 work. SOURCE-REGISTRY-001 Developer evidence remains separate below; its bounded analysis is not current-playable verification. Historical QA results and user-reported DeepSeek notes do not establish these new acceptance criteria.

| Area | Required future acceptance |
| --- | --- |
| Identity / migration | Reliable common IDs yield one content card/multiple availability records; provider-local IDs alone do not merge across providers. Remakes/editions/episodes stay distinct; uncertain matches can be reviewed and corrected without user-data loss. Existing Archive favorites/progress/Continue-hidden IDs survive repeatable migration. |
| Availability / offline | Provider-specific fresh/expired/failed states filter main catalog accurately; expired cards hide until rechecked, valid offline metadata does not promise offline playback. Listem/progress survive unavailable sources; fresh stream resolves only on explicit playback. |
| Metadata | TMDB mapping, Turkish/missing fields/placeholder/attribution/key handling; TMDB score never labeled IMDb. Known-type playable unmatched records can show source metadata; unknown type stays pending classification. |
| Shelf UI / navigation | Home Continue/Discover/Recent/genre shelves, no personalized recommendations; Films/Series genre shelves without persistent filter bars. Heading/all opens scoped catalog; Back restores exact card, rail and vertical position. Empty shelves absent; right preview never overlays cards or steals focus. TV/phone/tablet acceptance distinct. |
| Search / MyList / videos | Search spans enabled-source unified playable index with type+genre filters; MyList mixed tabs preserve unavailable favorites and reattach trusted new sources. Videos open shared player directly and persist progress; Back restores card/scroll. |
| Series | One series card; seasons/episodes and truthful unavailable states. Resume correct episode/position; unavailable half-watched episode does not silently skip. Next episode suggestion and optional auto-next, exact return season/card state. |
| Player | Only supported quality/source/audio/subtitle/fit options; language/subtitle preference survives restart with truthful fallback. Ranking respects device/freshness before language, reliability, network quality. One same-edition fallback preserves position; incompatible edition never silently transfers progress. Verify real image/time/audio, not merely player launch. |

All rows: **NOT RUN for the V3 target**. No new build/test/lint/APK/device/live-provider/QA/PO ran for this documentation update. Provider TTL, sync budget, schema/recovery, TMDB access, timeout details and mobile preview adaptation still require scoped implementation design. QR is deferred until base catalog/player completion, not a first-release acceptance gate.

## DEVICE GATE — QA-015 (2026-11-03, HOME-SOURCES-002, TV + phone)

Fresh independent Tester on both emulators, identity-gated before evidence (TV `lastUpdateTime 07:20:43` GMT, phone `10:20:48`) on APK `C3D81DC9…C959`. Evidence: `app/build/qa015/` (`SUMMARY.md` plus 65 screenshots/XML).

| ID | Result | Observation |
| --- | --- | --- |
| H1 | PASS | Three TV shelves: `Internet Archive · feature_films` (10 cards), `Tilvids` (10), `M3U · raw.githubusercontent.com/onlinem3u/publicdomainm3u/main/series.m3u` (1 card). Loading `Kaynak yükleniyor…` visible at 0.77 s. Demo feature replaced by the `KAYNAKLARINIZ / Kaynaklardan içerikler / Kaynaklar` CTA; demo rails gone; Discover still reads `Çevrimdışı demo`. A duplicate Archive history entry did **not** create a fourth shelf |
| H2 | PASS | White focus stroke; traversal Continue → Archive; reopening card 8 and returning restored the same focused card (`Reefer Madness`) with identical bounds; **no autoplay across 6 launches/returns** |
| H3 | PASS | Archive card → Details (1938, `1:08:17`); M3U card → shared player; Tilvids → `Video hazırlanıyor…` then the player |
| H4 | PASS | Offline: per-shelf `Sayfa yüklenemedi…` plus a full-width `YENİDEN DENE` reachable by D-pad; after Wi-Fi restore, Retry recovered Archive then Tilvids until all three loaded; network verified restored (VALIDATED) |
| H5 | PASS | Phone keeps the 4-destination bottom nav plus the shelves, no clipping, Archive → Details, Tilvids → player |
| H6 | PASS | Phone offline shows honest per-shelf errors, no hang; restored and verified |

**Absent by data, not assumed working:** neither device had an HLS shelf, because URL history contained no HLS entry. The HLS shelf path therefore remains unproven.

Minor findings (none blocking): an errored shelf keeps a ~220 dp empty rail (large blank block); TV focus quirks — one DOWN press landed in the navigation rail, UP from the bottom shelf jumped to the top, and RIGHT escaped the rail; the M3U shelf resolving to a single card has an INCONCLUSIVE cause.

**NOT RUN:** the 10-source / 10-card / 2-concurrent-job caps, 429 and cooldown behaviour, generic-site exclusion in practice, physical TV remote, TalkBack/large font, tablet form factor, process death, and the HLS shelf.
**PO (2026-11-03): BLOCKED on the HLS leg only.** Shelves, provider labels, loading/empty/error/Retry, saved-Archive precedence, generic-site exclusion, Continue/MyList retention, the Discover-demo boundary and the Archive → Details / M3U → shared player / Tilvids fresh-resolve destinations all PASS on the identity-gated build; the unit gate (35 classes / 272 tests) and lint (0 errors) were independently re-checked. The HLS provider path was never exercised because no HLS entry existed in URL history, so the contract is unproven for that one source. Filed as **Minor tickets**: the ~220 dp blank rail left by an errored shelf; three TV focus quirks (ONE DOWN landed in the nav rail, UP from the bottom shelf jumped to the top, RIGHT escaped the rail); and the M3U single-card cause as an investigation. Not sign-off for the increment until one targeted HLS check passes.
## LOCAL GATE LEDGER — 2026-11-03 (root, three successive gates)

The ticket round ran three build/test gates; only the last was previously recorded. All were executed by root, not by an independent Tester.

| Gate | Scope | Result | Artifact |
| --- | --- | --- | --- |
| 273 tests | Five-ticket round (T1 rail visibility, T2/T4 Home-owned D-pad, T5 `tvdpi` 48 dp guard) | compile PASS, **35 classes / 273 tests / 0 failures / 0 errors / 0 skipped**, lint 0 errors / 44 warnings | `A3F5EC58…5A5D` |
| 274 tests | T6 (no-focus launch claims DOWN) + `syncRail` rail-visibility guard | same shape, **274 tests**, lint 0 errors / 44 warnings | `68227B9A…0991` |
| 275 tests | Vertical-traversal regression fix + `downFromARailRevealsAndFocusesTheClippedNextShelfRow` | same shape, **275 tests**, lint 0 errors / 44 warnings | `CC150492…F979` |

Logs: `app/build/gate-20261103d.log` (273), `app/build/gate-20261103e.log` (274), `app/build/gate-20261103f.log` (275).

**User decision (2026-11-03):** the root-executed device evidence for T6 and for the vertical-traversal regression fix was **accepted by the user**. This is an explicit acceptance of root-executed evidence, **not** independent QA and **not** a release sign-off; the Tester stages for these two rounds never completed (QA-018 and QA-019 subagents died mid-run), so an independent re-check remains outstanding if it is ever required.
## DEVICE GATE — QA-019 (2026-11-03, root-executed: vertical traversal regression and fix)

Two Tester subagents (`QA-018`, `QA-019`) died mid-run leaving inconsistent evidence, so root executed this verification directly. **This is not independent QA** and must not be reported as such.

- Artifacts: `68227B9A…0991` (T6 fix) for discovering the regression; `CC150492…F979` (regression fix) for the re-trace.
- **Regression found:** with the T6 fix, pure `DPAD_DOWN` from the MyList card wrapped to the top `Kaynaklar` CTA and never reached the source shelves. `moveHomeFocusVertically` only saw already laid-out rows, so the `|| focusHomeDefault()` fallback fired while the next row was merely clipped inside `catalogHomeScroll`. Pre-fix (QA-015) the framework search had scrolled and reached Archive, so the new Home shelves had become unreachable by D-pad.
- **Fix (Developer):** `claimHomeFocusDown` always claims DOWN over a rail; `moveHomeFocusVertically` reveals the nearest clipped row (`offsetDescendantRectToMyCoords` → `requestChildRectangleOnScreen(immediate = true)`) and then focuses it; `nearestHomeRow` searches content space ignoring viewport clipping; the CTA fallback now applies only to the no-focus launch claim and to UP with nothing above. Guard test: `HomeSourceShelvesTest.downFromARailRevealsAndFocusesTheClippedNextShelfRow`.
- **Gate after the fix:** 35 classes / **275 tests** / 0 failures / 0 errors / 0 skipped; lint 0 errors / 44 warnings; APK `CC150492…F979` installed on the TV (`lastUpdateTime 10:42:47` GMT).
- **Re-trace (TV):** CTA `Kaynaklar` → Continue `Charlie Chaplin Festival` → `Tümünü gör` → MyList `His Girl Friday` → Archive `CUKESIM's New Job!` → HLS shelf → Tilvids shelf → M3U `The Beverly Hillbillies` → footer `URL ile oynat`, where it then stays (no wrap to the top).
- **No-focus DOWN, 3 trials:** content every time (Continue card, `Tümünü gör`, Continue card) — never `catalogNavHome`/nav rail.
- **RIGHT inside the Archive shelf:** `CUKESIM's New Job!` → `Sex Madness` → `Charlie Chaplin Festival` → `His Girl Friday`, monotonic and within the same rail.

**NOT RUN:** physical remote, TalkBack/large font, process death, key-repeat ownership, phone/tablet traversal, provider matrix, player traversal.
## DEVICE GATE — QA-017 (2026-11-03, five-ticket fix verification, TV + phone)

Fresh independent Tester, identity-gated (TV `lastUpdateTime 08:08:45` GMT, phone `11:08:47`) on APK `A3F5EC58…5A5D`. Evidence: `app/build/qa017/` (136 files incl. `QA017_REPORT.md`).

| ID | Result | Observation |
| --- | --- | --- |
| V1 | PASS | Offline, the errored Archive shelf block measures **149 px** (heading 58 + status 27 + Retry 64) against **378 px** when loaded; the 220 dp rail (293 px @213 dpi) is genuinely **absent from the hierarchy**, not just transparent. Tilvids and M3U behave identically. Status + a focusable 64 px `YENİDEN DENE` remain; after the network was restored, D-pad `DOWN×4` + `CENTER` recovered the shelf to 293 px with 10 cards. TV network verified restored (VALIDATED) |
| V2 | PASS | DOWN from the feature CTA landed on the Continue card (`Charlie Chaplin Festival`), not the navigation rail |
| V3 | PASS | UP from the bottom M3U card went to the Tilvids card (previous row), neither page top nor nav rail |
| V4 | PASS | RIGHT at the last card stays on the rail for Continue, MyList and the Archive shelf (10 cards walked, ending on a fully visible card); LEFT at the first card falls through to the nav rail on Continue/Archive — allowed by design — and stays in-rail on MyList |
| V5 | PASS | Continue's card→Remove two-stop walk intact; all four nav destinations open and Back returns; zero player activities and zero `PlaybackState=3` on cold entry, on Archive card→Details and on return; phone Home renders its two shelves without clipping |

Risk recorded by the Tester: one of six launches (not reproducible when re-tried twice) dumped with no focused node, so the first DOWN entered the nav rail — treated as a UIAutomator timing artifact, not filed.

**NOT RUN:** player seek/traversal, physical remote, TalkBack/large font, process death.
**PO (2026-11-03): ACCEPTED for this fix round only.** T1, T3 and T5 closed; T2/T4 closed for the three named repros (DOWN → Continue card, UP → previous row, RIGHT stays in rail); the old movie→series jump is unreachable because both demo rails are `GONE` without an adapter.

PO corrections worth keeping: (a) the claim "no existing assertion modified" is true for **this round's** diff — the three files changed here are `HomeSourceShelves.kt`, `CatalogHomeActivity.kt` and a new test in `SubmittedUrlAdapterTest.kt` — but false **versus HEAD**, because `CatalogShowcaseTest.kt` and `CatalogActivitiesTest.kt` had already been adapted by HOME-SOURCES-002 before this round started (root verified they were already listed as modified at 10:15, before the fix); (b) V1's "DOWN×4 from the CTA" actually described D-pad travel to the Retry button, not travel from the CTA; (c) the no-focus launch occurred in **two** launches, not one.

**New Minor ticket T6 (non-blocking):** Home can start with no focused node; `handleHomeDpad` then declines DOWN and the framework lands focus in the navigation rail. `repeatCount > 0` is also untested. T1 additionally has **no automated `syncRail` guard**, so a future edit could reintroduce the blank rail.

**Still NOT RUN:** physical remote, TalkBack/large font, process death, key repeat, tablet, phone rotation, HLS on phone, provider caps/429, player traversal.
## DEVICE GATE — QA-016 (2026-11-03, HLS shelf, TV)

Targeted round that closed the single gap PO blocked on. Fresh independent Tester on `emulator-5554`, identity-gated (TV `lastUpdateTime 07:20:43` GMT). Evidence: `app/build/qa016/` (`SUMMARY.md` + screenshots/overlays). The phone was not touched.

| ID | Result | Observation |
| --- | --- | --- |
| S1 | PASS | `https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8` seeded through the app's own flow (Home → Kaynaklar → URL field → Aç); routed to `SourceResultsActivity` with one "HLS video" card; the URL became history row #1 and is present in `submitted_url_history.xml` |
| S2 | PASS | Back on Home the shelf appears as `HLS · test-streams.mux.dev/x36xhzz/x36xhzz.m3u8`, status "Kaynaktan en fazla 10 içerik", 1 card, order Archive → HLS → Tilvids → M3U |
| S3 | PASS | The card opens the shared `ArchivePlayerActivity` and **really plays**: ExoPlayer + H.264 decode, **47.6% of pixels changed over ~3 s**, overlay `00:24 → 00:28` of `10:35`, status "Oynatılıyor" |
| S4 | PASS | Cold Home entry and player return both stayed on `CatalogHomeActivity` for 5 s with no player activity or ExoPlayer init; the return screenshot is byte-identical to the pre-play capture |

Limits stated by the Tester: the HLS shelf holds 1 card by design for a single URL; no HLS-specific loading label was observable because that list is local; one `logcat -c` failed, so the no-autoplay proof rests on the activity stack and screenshot identity rather than log inspection.
**PO re-review (2026-11-03): ACCEPTED — HOME-SOURCES-002 only, not a release sign-off.** The HLS criterion was independently re-verified: the `.m3u8` is entry #1 of the persisted `submitted_url_history.xml`, the Home heading reads `HLS · test-streams.mux.dev/x36xhzz/x36xhzz.m3u8` with "Kaynaktan en fazla 10 içerik" and 1 card, the card opens the shared `ArchivePlayerActivity` with real HLS playback (`00:24 → 00:28` of `10:35`, ExoPlayer init 07:47:38.072 → release 07:47:49.284), and no player/ExoPlayer init occurred between the Home start (07:47:06) and the manual CENTER (07:47:37.974); the return screenshot is byte-identical to the pre-play capture. One evidence correction: S4's "cold entry" was a **warm Activity relaunch** (the app process had been alive since 07:44:14), not a process-cold start — the verdict is unaffected, but the SUMMARY wording should be corrected when next edited. The three Minor tickets stay open and non-blocking.
## LOCAL GATE — 2026-11-03b (root, full suite including HOME-SOURCES-002)

First tree-level measurement after `56e4602` and the HOME-SOURCES-002 work. Until now that increment had only scoped Developer evidence (25/25 and 10/10), so the combined tree had not been run.

Executed by root, not an independent Tester:

| Check | Result |
| --- | --- |
| `:app:compileDebugKotlin` | PASS |
| `:app:testDebugUnitTest` | **35 classes / 272 tests / 0 failures / 0 errors / 0 skipped** |
| `:app:lintDebug` | **0 errors / 44 warnings** (43 before this increment) |

Command output: `app/build/gate-20261103c.log`. The unit suite grew from 259 to 272 tests with the new `HomeSourcesTest` and `HomeSourceShelvesTest` classes, all green, and no existing test regressed.

**NOT RUN:** any device/emulator run of the new Home shelves, live provider shelves (Archive/Tilvids/M3U/HLS), native playback, physical input, TalkBack/large font, and any independent Tester or PO review of HOME-SOURCES-002. A green unit suite is still not runtime evidence, and the shelves are the first Home surface that fetches live catalogues.
## SOURCE-REGISTRY-001 — Developer precheck PASS

- Implemented SourceRegistryStore (versioned bounded preference document, migration marker, monotonic generation), SourceAnalyzer (bounded catalogue/manifest only), SourceManagementActivity/layout/strings, Main/Home registry routes and per-source Home revision invalidation. History is independent; one-time legacy Archive import only. No Room/user-history migration or V3 content catalog implemented. Source analysis results are catalogue counts, not playable certification.
- Developer executed `./gradlew.bat --offline --no-daemon --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2048m' --console=plain :app:compileDebugKotlin :app:testDebugUnitTest` with filters `com.yourname.app.data.catalog.SourceRegistryStoreTest`, `com.yourname.app.data.catalog.SourceAnalysisTest`, `com.yourname.app.ui.SourceManagementActivityTest`, `com.yourname.app.data.catalog.HomeSourcesTest`, `com.yourname.app.ui.catalog.HomeSourceShelvesTest`, `com.yourname.app.ui.UrlEntryActivityTest`, `com.yourname.app.ui.catalog.ArchiveSourceManagementTest`, `com.yourname.app.ui.catalog.CatalogShowcaseTest`, `com.yourname.app.data.archive.M3uCatalogRepositoryTest`: **68/68 PASS**,9 classes,0 failures/errors/skips. Scoped host access with known explicit JDK17/AppData SDK; no APK task.
- Final correction clears stale analyzing/confirmation captions after draft edit/cancel/background; HLS validation remains IO and accepts valid intervening manifest tags. Same tasks filtered to Manager/Analysis/M3U: **18/18 PASS** (8+3+7),0 failures/errors/skips. Initial manager7 became8; **69 distinct passing tests across runs**, not one final69-test full-suite execution. Root read initial/final XML and checked diff using existing CRLF normalization; did not independently rerun tests. Final resource-only compile after generic manager/analyze-confirm accessibility copy **PASS** (`.gradle/source-registry-final-compile.log`).
- Evidence: `.gradle/source-registry-tests.log`, `.gradle/source-registry-final.log`, `.gradle/source-registry-compile.log`, initial XML under `.gradle/source-registry-evidence/`, final XML under its `final/` directory (Git-ignored). Actual independent QA rounds0; PO deferred. No new lint/full suite/APK/device/live-provider tests; physical focus/visuals remain NOT RUN.
- Regression coverage includes registry restart/legacy tombstone/no-history import/dedup/limits/corrupt-version/write failure and remove-readd stale revision; draft edit/cancel/late callback, explicit confirm/refresh/disable/remove, TV nearest-action focus and moved-input preservation; Home registry-only selection/revision refresh and existing history navigation; M3U/HLS transport/manifest parsing. Runtime disk-write failure durability is not proven by preference test doubles.

### Acceptance checklist and deferred manual checks

- Scope: independent confirmed per-device supported-source registry; explicit analysis followed by save/cancel; enable/disable/refresh/remove; Home reads only enabled records. No Room upgrade, unified content catalog, TMDB, new provider, generic crawl, full UI redesign, APK or device work. Provisional V3 design documents are not being finalized by this increment.
- Persistence: versioned bounded preferences; restart/dedup/raw encoded URL identity/limit; failed commit leaves records and UI unchanged; corrupt/unknown-version data is not silently replaced. Import legacy explicitly saved Archive only once, never all history; removal remains removed despite legacy preferences. Preserve history, favorites, progress, Continue-hidden IDs and caches.
- Analysis: bounded first-page Archive/Tilvids catalogue, bounded M3U parse or HLS manifest validation; distinguish unsupported, loading, empty, failure and cancellation. Analysis counts do not certify media playback. No auto-save on browser open, playback, or stale completion; explicit confirmation binds to the analyzed URL. No plaintext query/credential disclosure in UI/logging.
- Management/integration: disable excludes Home without deleting record; removal requires explicit action and leaves user state; refresh only chosen source and invalidates its ready Home contents; reconcile generation/identity on resume; existing history Load/Delete remain history-only. TV rounded48dp targets, visible selector focus, Back and touch-input protections retained.
- Planned Developer offline gate: store/analysis/management tests plus affected HomeSources/HomeSourceShelves, URL entry, source management and Showcase classes. Record exact executed scope/counts below only after completion; no blanket regression run. Independent QA0/PO deferred; physical focus/visuals, actual provider success and APK/device validation NOT RUN while suspended.

## HOME-SOURCES-002 — Developer precheck PASS (2026-11-03)

- Analyst read-only proposal and Developer feasibility/implementation completed. No independent Tester/PO called. New HomeSources data mapping, HomeSourceShelves controller, Activity/adaptive horizontal adapter wiring, source strings and focused tests implement the checklist below; Discover still uses explicitly labeled demo data.
- Executed by Developer: `./gradlew.bat --offline --no-daemon --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2048m' --console=plain :app:compileDebugKotlin :app:testDebugUnitTest --tests 'com.yourname.app.data.catalog.HomeSourcesTest' --tests 'com.yourname.app.ui.catalog.HomeSourceShelvesTest' --tests 'com.yourname.app.ui.catalog.CatalogShowcaseTest'` — BUILD SUCCESSFUL, **25/25 PASS**. Process-only JDK17 and explicit AppData SDK; scoped host access used because SDK/cache unavailable in sandbox. Initial SDK visibility failure was environmental, not a product failure.
- Initial6-class run:48 tests/47 passed; sole failure was old demo-feature destination expectation (new source CTA correctly opens Sources). Corrected assertion, strengthened actual read-error/Retry and focus assertions, added removal/missing-card fallback and hidden-Home cancellation checks. Unchanged initial CatalogActivities12 +ContinueHome9 +SourceManagement5 =26 PASS retained as earlier evidence.
- Final programmatic Retry styling correction reuses catalog card selector with tint cleared and rounded48dp target sizing. Same compile/test tasks filtered only to `com.yourname.app.ui.catalog.HomeSourceShelvesTest` — **10/10 PASS**. Total **51 distinct passing tests across scoped runs**, not a single final full-suite rerun. Root read preserved XML25 +final10 with zero failures/errors/skips; did not rerun tests. Evidence/logs under `.gradle/home-sources-correction-evidence/` and `.gradle/home-sources-*.log` are Git-ignored, not committed artifacts. `git diff --check` PASS.
- Covered: eligibility/dedup/caps/raw encoded URL distinction;2 simultaneous loads; independent empty/error/Retry/cooldown; Archive identifier Details/M3U direct shared-player/Tilvids fresh-click resolution; no autoplay/stale launch; source removal/read failure; Search focus retention, removed selection fallback; real M3U exact selected card plus horizontal/vertical return/recreation state. Physical rendering/provider success/accessibility are not established by these unit tests.

### Acceptance checklist and deferred manual checks

- Replace Home demo shelves/feature with real provider-labeled source rails and a compact honest source prompt. Keep explicitly demo-attributed Discover separate. Source boundary: saved Archive plus supported Tilvids/M3U/HLS URL-history entries, deduplicated; removing saved Archive overrides any lingering Archive history entry. Never crawl arbitrary history websites.
- Bound eligible sources to10, displayed items to10 per source and catalogue concurrency to2. Reuse existing repositories/cover validation and existing Archive Details/shared player flows. Resolve Tilvids playback only after an explicit click; never autoplay or invent movie/series metadata.
- Distinguish loading/empty/error; expose per-source Retry and honor provider cooldown. Cancel on stop and reject stale/source-removed callbacks. Reconcile on return; retain valid card/rail/vertical state without stealing touch or D-pad focus. Preserve Continue/MyList and navigation.
- Manual follow-up when authorized: add supported source and check Home title/cover, scroll and D-pad traversal; click and return to same card/position; remove history URL/Archive and verify disappearance; offline failure/Retry/cooldown; mobile touch focus and enlarged text. No new provider fault matrix, APK or device round was executed here.
- Independent QA rounds:0; PO deferred. APK, device/live-provider, physical remote, mobile gestures and visual acceptance: NOT RUN while suspended. User-reported DeepSeek tests are not newly executed evidence for this increment.

## Current result and remaining checks (2026-11-02)

- Latest **HOME-SHOWCASE-001 resumed Developer gate PASS**: user authorized correction;6 local focus failures resolved with proven test input-mode setup, no production changes in resumed round. Compile +Showcase12/12 PASS, root verified XML. Earlier36 unaffected passes are previous evidence, not a fresh48-test rerun. QA0/PO/APK/device/live paused; actual runtime/independent acceptance remains unverified. Historical BLOCKED record below is superseded for these6 failures.
- Latest **DETAILS-OFFLINE-001**: display-only Archive metadata/cover cache implemented. Compile and71 relevant tests passed across2 scoped runs: initial69/71, then affected31/31 after cooldown code correction +2 fixture corrections;40 unchanged passes reused. Current XML5 classes/31 tests0 failures/errors/skips (root confirmed). No independent QA/PO/APK/device/process-death/live/lint/full-suite run.
- Latest **URL-HISTORY-ACTIONS-004**: adaptive icon/swipe UI implemented, no thumbnails. Compile +2 affected classes **15/15 PASS** after one Developer correction (hidden icon clickability). Current XML is15 tests; prior8/121/55/209 scopes historical. Root confirmed counts; QA0/PO deferred, no APK/device/live/lint/full-suite run.
- Latest **URL-HISTORY-PLAIN-003** supersedes history-cover UI only: user prefers plain address + Load/Delete, now restored. Compile +UrlEntryActivityTest **8/8 PASS**; latest XML is8 tests. Prior121/55/209 scopes remain historical; result covers and shared player retained. No new independent QA/PO/APK/device work.
- Latest **SOURCE-PLAYER-002**: same fullscreen player for M3U/HLS/Tilvids and representative source covers in URL history implemented. Compile +16 affected classes **121/121 PASS**,12 new tests. Current XML holds121 affected tests;55/209 are earlier snapshots. Initial new-test syntax error fixed before execution, no production correction. Root verified XML counts, no independent run. No new APK/lint/device/live-provider/Tester/PO; previous PO acceptance predates both new source increments.
- Latest increment **SOURCE-ARTWORK-001**: Tilvids/M3U optional covers implemented. Developer compile +8 affected classes **55/55 PASS**; root confirmed XML counts, no independent rerun. Current XML holds only55 tests; earlier209/full-suite and QA-012/PO acceptance predate this feature. No new lint/APK/device/provider/Tester/PO work.
- Subsequent source-only increment **CLEANUP-001** removed six unused string declarations; Developer resource compilation PASS, independent QA/PO deferred. The full-suite/lint/APK/runtime results below predate that cleanup and were not rerun for it.
- Latest recorded local gate after FOCUS-FIX-001: compile PASS, **209 tests / 28 classes / 0 failures / 0 errors / 0 skipped**, lint **0 errors / 39 warnings**. A subsequent read-only review confirmed the existing test/lint XML and APK hash `F2D907E0955A59BB99B64A93929BB4977777CF4097CA002E76715D1A2A2AEE8D`; it did not execute new tests.
- Latest runtime round: **QA-012 F1–F4 PASS**, closing the measured button-focus defect and synthetic-tablet offline Retry gap. QA-008 through QA-011 retain evidence for their own APKs/scopes; they are not fresh regression checks on the post-fix APK.
- Final recorded PO decision: **ACCEPTED for the requested validation deliverable**, not release approval. The user stopped the session afterward; no new QA/device/APK work is authorized by this documentation update.
- Still NOT RUN/unverified: physical TV/remote and audible sound; clean-state install/upgrade; tablet rotation; process death beyond one force-stop; `+15 s` and D-pad seek on the fixed APK; offline Details entered from catalogue; TalkBack/large font; live Tilvids/M3U provider playback and redirect/codec/failure matrix; 4xx/5xx/cooldown/soak. DASH is currently unsupported (no DASH dependency), not a promised playback capability awaiting a PASS. Per-feature cases without later explicit evidence remain deferred.
- The tablet evidence uses a phone emulator with `wm size/density` overrides, not independent tablet hardware. Original API30 connectivity root cause remains unproven, although later Archive access succeeded.
- Source is uncommitted; reports/APK under `app/build/` are Git-ignored. A checkpoint commit would identify source, but would not by itself retain those artifacts or prove a reproducible build.

The sections below are chronological evidence. Earlier NOT RUN/BLOCKED, pause and artifact statements apply to their named round; they do not override this current summary or erase remaining checks.

## HOME-SHOWCASE-001 resumed — input-mode cause proven, Developer gate PASS (2026-11-02)

User explicitly authorized resuming the prior bounded stop; did not resume Tester/PO/APK/device work. Analyst independently audited the6 focus cases and recommended input/window precondition telemetry rather than removing production touch guards. Developer ran exactly2 isolated diagnostics: both Native roots had touch=true/window=true and shown/attached/focusable targets with focusableInTouchMode=false; requestFocus returnedfalse. Genuine SOURCE_DPAD changed mode=false and requestFocus succeeded (TV Home label and movie tag film-summer). Movie return and strict scroll assertions then passed; new Activity recreation repeated the missing fixture-mode setup. Thus the shared local failure mechanism is demonstrated, not merely guessed.

Test-only correction in `CatalogShowcaseTest`: documented `Instrumentation.setInTouchMode(false)` before each remote window, asserting actual mode/window readiness and successful focus requests; source-qualified D-pad dispatch. Separate explicit touch=true real tap on Search opens the local query; pending favorites completion must preserve query focus/touch mode and never autoplay. Exact labels, selected movie/favorite IDs, vertical/horizontal offsets,128dp feature cap and geometry assertions retained; no production focus guards changed, no assertions ignored/weakened. No production/index/commit changes in this resumed round.

Command: `./gradlew.bat --offline --no-daemon --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2048m' --console=plain :app:compileDebugKotlin :app:testDebugUnitTest --tests 'com.yourname.app.ui.catalog.CatalogShowcaseTest'`, existing process-only JDK17/SDK/scoped host. **BUILD SUCCESSFUL;12 tests0 failures/errors/skips**. Root confirmed current XML12/0/0/0 and diffcheck PASS, no independent rerun. Preserved ignored evidence: `app/build/home-showcase-focus-diagnostics/resumed-initial-diagnostics.xml`, `resumed-final-showcase.xml`. Previous36 unaffected tests were not rerun; do not describe the aggregate as a new full48-test run.

The6 prior local blockers are closed at Developer-gate level. NOT RUN: actual device visual/input/focus feel, physical remote/TalkBack, installed-build identity, live provider/native playback and independent Tester/PO acceptance. No APK/device/live/lint/full-suite/commit. Existing feature/demo data limitations remain: demo feature/sample shelves, actual local Continue/favorites, no new Tilvids/M3U Home feed. Prior stop record below retained as history only.

## HOME-SHOWCASE-001 — Kısa vitrin Home/navigation (2026-11-02, historical BLOCKED; resolved above)

User approved the "Kısa vitrin" TV/mobile mockup, then implementation. Analyst mapped actual local demo/Archive data and navigation migration; Developer reviewed feasibility and implemented Home/navigation only. Header brand/search/manage, short explicitly fictional demo feature with Details action, real Continue/hide/resume and bounded local MyList/view-all, sample movie/series shelves; source actions live in Home scroll section instead of a second fixed toolbar. Four destinations Home/Discover/MyList/Sources across four roots (phone bottom, tablet left, TV narrow left with focus labels). Existing Movies/Series remain Discover filters; legacy keys and per-filter state retained. Search is explicitly local demo title search; Sources opens existing URL history. No fake provider catalogues, new dependencies/schema/media persistence or player/details changes.

Home favorites uses actual Archive cover loader and opt-in portrait ArchiveMyListAdapter sizing; default MyList unchanged. Continue adapter restored unchanged. Existing uncommitted features and externally staged files preserved; no agent index/commit operations. Initial design review moved source toolbar into scroll and corrected wide Continue-style favorite cards to portrait before testing.

Planned acceptance (not all passed): HOME-UI-01 compact feature/shelf geometry across320phone/600tablet/844x411TV/wideTV and all4 roots; HOME-UI-02 functional four destinations, scoped search/type and legacy state migration; HOME-UI-03 explicit demo/favorite/details/view-all no duplicates, actual source management; HOME-UI-04 vertical/horizontal scroll and exact item/action focus on Back/recreation, touch/header focus preservation; HOME-UI-05 Continue/favorite empty/error/Retry/stale/lifecycle/image guards. Existing features remain regression targets; visual implementation alone does not close these criteria.

Common Developer command: `./gradlew.bat --offline --no-daemon --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2048m' --console=plain :app:compileDebugKotlin :app:testDebugUnitTest`, existing process-only JDK17/SDK/scoped host access. Initial7 fully qualified `--tests` filters (all under `com.yourname.app`): `ui.catalog.CatalogActivitiesTest`, `ui.catalog.ArchiveContinueHomeTest`, `ui.catalog.ArchiveContinueAdapterTest`, `ui.catalog.ArchiveMyListHomeTest`, `ui.catalog.ArchiveSourceManagementTest`, `ui.catalog.CatalogShowcaseTest`, `ui.archive.ArchiveThumbnailCardsTest`. Production/test compile PASS; **46 tests40PASS/6FAIL**. Five geometry checks stopped at strict feature<=128dp; one obsolete Continue-down fixture expected now-hidden Home grid. Explicit line-height/font-padding adjustments retained strict bounds; D-pad fixture updated to actual next shelf action, not weakened.

Affected5 Home classes rerun (exclude standalone Continue adapter/thumbnail cards): **41 tests36PASS/5FAIL**. Two isolated phone diagnostics measured feature169px with density/scaledDensity/fontScale1; textSize20/lineHeight24 and textSize12/lineHeight16 still each laid out35px, font padding/minHeight/padding ruled out. New Showcase class switched from Robolectric Legacy to existing Native graphics, strict128cap retained; added one font-scale portrait fit case, opt-in SP-aware sizing/wrap-content rail. Final only `--tests 'com.yourname.app.ui.catalog.CatalogShowcaseTest'`: **11 tests5PASS/6FAIL,0errors/skips**. Native phone/tablet compact geometry and enlarged-font portrait assertions pass; this does not close TV focus/return acceptance. No whole-suite rerun. Root confirmed current11-test XML and diffcheck PASS; earlier counts are Developer-reported scoped runs, reports overwritten.

Open failures (all retained, no ignored/weakened assertions):

- `narrowTelevisionUsesCompactFocusLabelRail`, `wideTelevisionUsesSameFourDestinations`, `shortTelevisionShowsRealContentBelowFeatureAndWorkingDpadNavigation`: expected focused label `Ana Sayfa`, actual empty text. Later assertions in failing tests are not verified.
- `shelfSelectionAndBothScrollAxesSurviveDetailsReturnAndRecreation`: expected focused item tag `film-summer`, actual null.
- `featureAndFavoriteCardsOpenCorrectDetailsOnceAndViewAllUsesRealList`: expected `favorite1`, actual null.
- `staleFavoritesCannotReplaceReturnDataOrStealHeaderFocusAndSourcesNeverAutoload`: Search focus assertion fails.

**BLOCKED / acceptance incomplete.** Native input mode/requestFocus versus production touch-focus guard is a plausible common cause, not proven; failures cannot be dismissed as environment-only. Bounded correction limit reached, Developer stopped; no further edits/runs. Next owner: Developer/root focused reproduction and root-cause diagnosis if user resumes. Independent QA rounds0, PO deferred. NOT RUN: actual TV/phone/tablet screenshots/navigation/gesture feel/physical remote/TalkBack, provider/live/native playback, APK generation/install. Demo art remains local symbolic artwork, not the fictional poster mock assets; no new provider Home media feed. No release or product acceptance.

## DETAILS-OFFLINE-001 — saved Archive details and cover (2026-11-02)

User selected preserving title/cover/information while offline. Analyst mapped metadata-gated load and memory-only images; Developer confirmed feasibility and added private display snapshot storage, Details cache-first rendering/lifecycle, saved-information captions and targeted tests. No new provider, dependency, Room migration, permissions, media download or user-data deletion. Prior UI/player/source work and externally staged files preserved; no agent index/commit operations.

Acceptance/evidence:

- OFF-DETAIL-01: store contains only validated identifier/title/date/summary/runtime/license; no availability, filenames/videos, resolved stream/download addresses, cookies or progress. Separate compressed cover. IO/decode/compress off main; AtomicFile writes and bounded reads;20 owned-ID groups/6MiB total,32KiB metadata,512KiB encoded cover/512px decode bounds. Missing/corrupt/oversized/wrong-ID cache safely misses; interrupted atomic write recovers previous record; rejected optional writes preserve prior valid data. Pruning recognizes only owned hashed files inside store directory.
- OFF-DETAIL-02: saved descriptive fields display while fresh metadata pending and survive network/error/Retry/cooldown. Fresh `AVAILABLE` alone enables Play/StartOver; cached progress never does. Fresh restricted/noMP4/outside responses authoritative. First-ever offline visit has error/Retry without invented saved fields. Optional cache write failure never blocks fresh display.
- OFF-DETAIL-03: metadata and cover restore from new Activity/new store through disk without Bundle bitmaps; previously successful visible cover survives later failure, missing cover placeholder. Cache-only restore itself needs no network; bounded refresh still attempted normally, except cooldown blocks network only. Cancelled/stale results cannot overwrite return; offline favorite title uses displayed snapshot, progress independent.

Developer common command: `./gradlew.bat --offline --no-daemon --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2048m' --console=plain :app:compileDebugKotlin :app:testDebugUnitTest`, existing process-only JDK17/SDK/scoped host access. Initial9 `--tests` filters: `com.yourname.app.data.archive.ArchiveDetailsSnapshotStoreTest`4, `com.yourname.app.ui.archive.ArchiveDetailsOfflineTest`6, `com.yourname.app.ui.archive.ArchiveDetailsActivityTest`10, `com.yourname.app.ui.archive.ArchiveDetailsCoverTest`4, `com.yourname.app.ui.archive.ArchiveDetailsFavoritesTest`7, `com.yourname.app.data.archive.ArchiveThumbnailLoaderTest`9, `com.yourname.app.data.archive.ArchiveProgressStoreTest`15, `com.yourname.app.data.archive.ArchiveProgressDaoTest`2, `com.yourname.app.ui.archive.ArchivePlayerActivityTest`14. Production compile PASS;69/71 tests PASS. Two new fixture failures corrected using actual AtomicFile.startWrite interrupted-write recovery and isolated progress DAO (Robolectric SQLite singleton reset), assertions retained. Production follow-through correction moved restored cooldown guard after cache read so local fields remain visible.

Reran only the first5 affected classes: **BUILD SUCCESSFUL;31 tests/5 classes,0 failures/errors/skips**. Unchanged loader/progress/DAO/player40 passed initial. **71 distinct relevant passing tests across runs**, not a fresh full71 rerun; current XML holds31 only. Root confirmed latest XML; diffcheck PASS. Relevant fixtures stub provider/art or use invalid IDs; no explicit live probes.

NOT RUN: real process kill/restart and disk failure/eviction durability, actual airplane-mode phone/tablet/TV rendering/Retry/rotation, physical remote/TalkBack, live providers/native playback. New-instance disk and lifecycle fixtures are not real device/process-death evidence. Cache is optional/bounded; evicted/never-cached information cannot be restored, absent/corrupt covers remain placeholder. Independent QA rounds0/PO deferred; no APK/device/live/lint/full-suite/commit. Existing APK predates this increment.

## URL-HISTORY-ACTIONS-004 — adaptive icon and swipe actions (2026-11-02)

User requested Analyst discussion and implementation: TV Load/Delete icons on right of address; mobile left swipe reveals actions. Analyst mapped actual history/focus contracts and proposed bounded custom row; Developer reviewed feasibility then implemented SubmittedUrlRow, adapter coordination, Main Back/stop/hint wiring, vector icons/labels/IDs and title focus drawable. No data/store/player/result-artwork or dependency changes; no history thumbnail. Preserve existing staged/uncommitted work, no agent index/commit operations.

Acceptance verified with fixtures:

- URL-ACT-01: TV/non-touch shows two48dp right-side action targets, white Load/red Delete and existing selector focus stroke; URL truncates, explicit horizontal/same-action vertical D-pad focus. Icons labelled; touch-only swipe hint hidden on TV.
- URL-ACT-02: real MotionEvent left swipe reveals, right closes; horizontal dominance/slop required, vertical RecyclerView scrolling retained. Opening never invokes Load/Delete; no full-swipe deletion. DOWN leaves parent interception unchanged, CANCEL settles prior state, onlyone row open; recycle/detach/rebind/stop reset.
- URL-ACT-03: touch overflow and title accessibility actions offer no-swipe access; hidden actions disabled/nonclickable/nonfocusable and excluded from accessibility. Back closes open row before exiting. Title/Load only populate field; no auto-open. Delete retains failure+Retry and neighbor/last-row focus behavior.

Developer ran `./gradlew.bat --offline --no-daemon --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2048m' --console=plain :app:compileDebugKotlin :app:testDebugUnitTest --tests 'com.yourname.app.ui.UrlEntryActivityTest' --tests 'com.yourname.app.ui.SubmittedUrlAdapterTest'` with existing process-only JDK17/SDK and scoped host access. Initial compile PASS and14/15 tests PASS; actual defect: setOnClickListener made hidden actions clickable after initial render (callbacks already guarded). Closed render moved after binding listeners; closeActions also resets partial visible-row gestures. Same2-class rerun **BUILD SUCCESSFUL;15 tests (11+4),0 failures/errors/skips**. One Developer correction, no scope expansion. Root confirmed2 XML counts; diffcheck PASS. Existing SDK warning remains.

NOT RUN: actual TV/phone/tablet appearance and physical remote/keyboard, real gesture feel/RTL/large-font/TalkBack runtime. Independent QA rounds0, PO deferred; new APK/device work paused, no full-suite/lint rerun. Fixture focus/bounds/gesture PASS is not physical-device acceptance. Prior plain stacked-button presentation superseded; Load/Delete semantics/no-thumbnail contract retained.

## URL-HISTORY-PLAIN-003 — remove history thumbnails (2026-11-02)

User screenshot/request reverses SOURCE-PLAYER-002's URL-history artwork display only. Analyst approved narrow revert; Developer restored SubmittedUrlAdapter to address text + Load/Delete, removed MainActivity history cover reads/loader/seam/lifecycle and orphan `urlHistoryImage` ID. Preserved unchanged-row focus, refresh on return, result-grid images and common fullscreen player. Optional cover metadata/store and SourceResults recording retained for compatibility; no user data deletion or image fetches from Main. Earlier SRC-HIST-01/03 image-display criteria are superseded for history; source-result art criteria remain applicable.

Developer command: `./gradlew.bat --offline --no-daemon --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2048m' --console=plain :app:compileDebugKotlin :app:testDebugUnitTest --tests 'com.yourname.app.ui.UrlEntryActivityTest'`, existing process-only JDK17/SDK. **BUILD SUCCESSFUL;8 tests,0 failures/errors/skips**, no retries/corrections. Existing tests adjusted for URL/action/focus/unchanged-row/changed-history-return contracts, obsolete image fixture removed; no new mirror tests. Diffcheck PASS; existing SDK XML-version warning. Current XML contains8 tests, not previous121. No staging/commit.

NOT RUN: actual device/TV layout and physical focus/IME/Back check (paused), independent QA rounds0/PO deferred. No APK, live network, broader unit/lint rerun. Existing source-result artwork/shared-player evidence remains scoped to earlier runs, no new runtime acceptance.

## SOURCE-PLAYER-002 — shared player and representative history covers (2026-11-02)

User clarified that the issue is a different player experience, not a confirmed failure of previous videos. Requested Tilvids/M3U to use Archive's player and covers in results/history; selected first eligible source video cover for history, retaining Load/Delete. Analyst mapped direct-stream/persistence boundaries and cover retention, Developer reviewed feasibility and implemented. SOURCE-ARTWORK-001 uncommitted work preserved. No new Home recent-video feature, dependency, permission, APK, device or live probe.

Acceptance/evidence (fixture-based):

- SRC-PLAY-01: M3U/HLS and freshly resolved Tilvids streams route to ArchivePlayerActivity.streamIntent with sanitized title; HTTP(S) validation rejects invalid URL/mixed Archive-ID/startOver extras. Generic HTML resolver retains legacy player.
- SRC-PLAY-02: same fullscreen controls/Retry/resize/focus/Back and lifecycle release; direct position held in memory/Bundle, all Archive resolution/progress load/save bypassed including both completion branches. Existing Archive progress/DAO/favorite/Continue tests passed. No persistent resume feature promised for direct streams.
- SRC-HIST-01: first eligible poster from already-loaded items remembered only for a still-existing source (max10); M3U poster equal to known video URL skipped. No additional catalogue fetch or auto-play. URL history has56x72dp decorative image and existing URL/Load/Delete controls; return refresh keeps unchanged rows.
- SRC-HIST-02: artwork metadata pruned atomically with source eviction/deletion; malformed optional cover map cannot break source read/deletion; late result cannot recreate deleted source. Only HTTP(S) covers without query/fragment/userinfo persisted; tokenized posters can display in results but retain placeholder in history. Tilvids poster stays canonical HTTPS origin. No resolved streams/cookies/credentials stored.
- SRC-HIST-03: shared bounded image loader and stale holder guards used for history as for result cards; stop/detach/recycle/replacement cancel requests, restart reloads. Optional cover commit returns failure without blocking catalogue; no persisted-success claim. A failed SharedPreferences commit is not proof of durable art.

Developer command: `gradlew.bat --offline --no-daemon --max-workers=2 -Dorg.gradle.jvmargs=-Xmx2048m --console=plain :app:compileDebugKotlin :app:testDebugUnitTest` with fully qualified `--tests` filters for: data/archive ArchiveProgressDaoTest2, ArchiveProgressStoreTest15, ArchiveThumbnailLoaderTest9, M3uCatalogRepositoryTest7, SubmittedUrlHistoryStoreTest7, TilvidsRepositoryTest9; ui/archive ArchiveCardImageActivitiesTest3, ArchiveCardImagesTest3, ArchiveDetailsFavoritesTest7, ArchivePlayerActivityTest14, ArchiveThumbnailCardsTest2; ui/catalog ArchiveContinueHomeTest9; ui SourceCardImagesTest3, SourceResultsActivityTest21, UrlEntryActivityTest8, UrlPlayerIntentTest2 (all under `com.yourname.app`). Existing process-only JDK17/SDK and scoped host access. Production compile PASS; initial test compile failed on new fixture syntax before execution. Fixture-only correction, same planned checklist **121 tests/16 classes/0 failures/errors/skips PASS**; no production correction.12 new meaningful tests. Root confirmed16 XML counts; diffcheck PASS. No agent staging/commit operations.

NOT RUN: live MP4/HLS provider/native playback/Retry and codec checks; installed-build identity and actual result/history images; phone/tablet/TV input/resize/Back/rotation rendering; physical remote/TalkBack; real process restart/disk failure durability. Source without eligible art keeps placeholder (including signed-only covers in history). Existing APK predates both SOURCE-ARTWORK-001 and this increment. No fresh lint/full suite (targeted scope only), independent QA rounds0, PO deferred. Prior QA-012/PO acceptance does not apply to this source delta.

## SOURCE-ARTWORK-001 — Tilvids and M3U covers (2026-11-02)

Analyst reviewed shared-loader reuse; Developer confirmed feasibility and implemented optional Tilvids `thumbnailPath`, existing M3U `posterUrl` consumption, shared URL loader and holder lifecycle. No dependency/permission/layout changes. No commit/push or agent index operations. Archive fixed-endpoint/no-redirect entry preserved. Cover URL entry validates HTTP(S), max5 redirects/no HTTPS downgrade; Tilvids stays same HTTPS origin. Bounds:2 requests,4MiB cache,512KiB body,20MP source,512px decode,12s in-flight timeout. Nonimages fail decoding; optional art errors leave placeholder without blocking selection; video URL is never used as cover URL.

Criteria covered by fixtures:

- SRC-ART-01: both poster/title cards load valid art; missing/malformed/off-origin Tilvids art never rejects the video.
- SRC-ART-02: safe URL/redirect validation, origin pinning, no downgrade, redirect cap and retained byte/decode/cache/concurrency/cancellation guards; Archive no-redirect regression retained.
- SRC-ART-03: stale completion cannot overwrite rebound card; missing art resets placeholder; disable/detach/recycle/replacement/Activity stop cancels jobs, resume reenables.
- SRC-ART-04: titles/accessibility labels, explicit selection/playback and existing paging/focus/Archive image behavior retained in affected fixture scope.

Command: `./gradlew.bat --offline --no-daemon --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2048m' --console=plain :app:compileDebugKotlin :app:testDebugUnitTest`, with eight `--tests` filters: `com.yourname.app.data.archive.ArchiveThumbnailLoaderTest`9, `com.yourname.app.data.archive.TilvidsRepositoryTest`9, `com.yourname.app.data.archive.M3uCatalogRepositoryTest`7, `com.yourname.app.ui.archive.ArchiveCardImagesTest`3, `com.yourname.app.ui.archive.ArchiveThumbnailCardsTest`2, `com.yourname.app.ui.archive.ArchiveCardImageActivitiesTest`3, `com.yourname.app.ui.SourceResultsActivityTest`19, `com.yourname.app.ui.SourceCardImagesTest`3. Existing process-only JDK17/SDK and scoped host access. **BUILD SUCCESSFUL;55 tests/8 classes,0 failures/errors/skips**, first invocation/no corrections. Existing SDK XML-version/compiler warnings and expected invalid-image decoder output. Root confirmed XML counts; diffcheck PASS.

NOT RUN: live provider covers/redirect/CDN compatibility, actual phone/tablet/TV rendering and fast scroll/stop/reopen, physical D-pad/TalkBack and native provider playback. HTTP covers remain subject to existing Android network policy; no workaround added. No full-suite/lint rerun (affected scope only). Independent QA rounds0, PO deferred, no new APK/device/live probes. Historical209-test/QA-012/PO results are not acceptance of this delta.

## CLEANUP-001 — unused resource declarations (2026-11-02)

User requested removal of unnecessary folders/files/code. Analyst used the existing lint report and reference tracing; Developer independently confirmed feasibility and removed only `archive_favorite_remove_description`, `archive_open_source`, `archive_source_opened`, `archive_collection`, `archive_year_hint`, `archive_more` from `app/src/main/res/values/archive_strings.xml`. No other file/folder was proven safe to delete; evidence folders, caches, local configuration, historical docs and staged/unstaged work were preserved. No Git index operations.

Checks: no remaining source/test/resource references or dynamic `getIdentifier` callers; XML parse PASS. Developer ran `./gradlew.bat --offline --no-daemon --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2048m' --console=plain :app:processDebugResources` with process-only JDK17/SDK settings and scoped host access: **BUILD SUCCESSFUL**,12 actionable tasks (5 executed,7 up-to-date). Existing SDK XML-version warning did not prevent resource compilation. Analyst's earlier lint attempt could not configure the SDK; it produced no fresh lint evidence, so the existing report was used only to nominate candidates.

NOT RUN: unit suite/lint rerun (resource-only deletion, no behaviour change), new APK/device/runtime verification (paused), independent Tester/PO (paused). QA rounds0; no new PO decision. Existing APK/runtime/PO acceptance predates this cleanup; do not describe it as validation of the changed resource set.

## TARGET-SIZE-FIX-001 — 48 dp touch targets (2026-11-03)

Defect measured by QA-013 on the TV: URL-history Load/Delete actions were **63×63 px @213 dpi = 47.3 dp**, under the 48 dp minimum. Cause: `SubmittedUrlRow.kt` `dp()` truncated through `toInt()` (48 × 1.33125 = 63.9 → 63). Root found the same defect class at `CatalogHomeActivity.kt:519`, where the source-management dialog set `minHeight` the same way.

Fix (Developer): both sites switched to `roundToInt()`; nothing else in those files changed. Every other `displayMetrics.density` conversion was audited as cosmetic (paddings, margins, card sizes ≥96 dp) and left alone.

Gate after the fix: compile PASS, **259 tests / 33 classes / 0 failures / 0 errors / 0 skipped**, lint **0 errors / 43 warnings**; artifact `4C661AD579CFA25158DC809B7A57B8CEB41B095C2329CF1F0B99C63354A2CA27` installed on both emulators (TV `lastUpdateTime 06:29:58` GMT, phone `09:30:00`).

Verification by QA-014 (independent, identity-gated, measured from live UI dumps):

| ID | Result | Observation |
| --- | --- | --- |
| V1 | PASS | Load and Delete **64×64 px = 48.08 dp** on all three rows (was 63 = 47.3); 4 px pure-white focus stroke on all four edges, unfocused sibling 0; rows unclipped with 31 px gaps |
| V2 | PASS | Source-management dialog buttons 160×64 and 85×64 px = **48.08 dp** height; D-pad reaches them; BACK dismisses and restores focus without deleting the saved shortcut |
| V3 | Reproduced (minor, not blocking) | An extra RIGHT past the last card of the movie rail jumps focus to the series rail's last card **3/3 while that rail is at scroll start** and **0/2 once it has been scrolled**. Deterministic but state-dependent; no functional or data impact |
| V4 | PASS | Phone: plain rows, swipe-left reveals actions at **126×126 px = 48.00 dp**, nothing clipped, swipe-right closes, no accidental load/delete |

**NOT RUN:** physical remote/TalkBack/large font, tablet form factor for this increment, provider matrix, process death.
**PO (2026-11-03): ACCEPTED** for this fix increment only — measured 48.08 dp on the identity-gated installed build with no observed regression. V3 is filed as a **Minor ticket**: state-dependent cross-rail focus jump, focus stays visible and recoverable, no data or functional impact. Still open: **no automated assertion guards the 48 dp minimum**, so a future layout or density change could silently regress it; and this round did not re-run QA-013 in full.
## DEVICE GATE — QA-013 (2026-11-03, seven post-`a00e595` increments, TV + phone)

Fresh independent Tester; identity verified before any evidence: TV `emulator-5554` `lastUpdateTime 2026-11-03 06:10:51` (GMT), phone `emulator-5556` `09:10:56`; APK `2E382D…B636`. Evidence: `app/build/qa013/`.

| ID | Result | Observation |
| --- | --- | --- |
| T1 | PASS | TV rail 101 px @213 dpi = 75.9 dp ≈ **76 dp**; focusing reveals the item label (Keşfet, Listem); LEFT stays in the rail, RIGHT returns to content; feature card (DEMO SEÇKİSİ/Aurora), Continue (2 + remove), MyList shelf (2) and Örnek filmler/diziler (6 cards each) render |
| T2 | PASS (actions) / **target size sub-check FAIL** | 3 plain rows, no thumbnails, Load + Delete always visible, white focus stroke, LEFT/RIGHT between actions, DOWN keeps the column across rows. Targets measure **63×63 px @213 dpi = 47.3 dp**, under the 48 dp minimum: `SubmittedUrlRow.kt:73` `dp()` truncates 63.9 → 63. Phone renders 126 px = exactly 48 dp |
| P1 | PASS | Bottom nav with 4 destinations (Ana Sayfa/Keşfet/Listem/Kaynaklar); shelves render; nav → MyList, card → Details, no autoplay; no overlap (scroll ends y2075, nav starts y2118) |
| P2 | PASS | Plain row + ⋮; swipe-left reveals Load/Delete, swipe-right closes, Back closes an open row and stays in MainActivity; swipes never load or delete |
| P3 | PASS | Offline details: saved cover, title, 1938, `1:17:26`, full summary, honest caption "Kaydedilen bilgiler gösteriliyor…", no Play/Resume, Retry present, offline Retry stays honest; after restore, Retry recovers Play, `Devam et`, `Baştan başlat`, `MP4 bulundu` |
| P4 | PASS | Tilvids selection opens the shared fullscreen `ArchivePlayerActivity` and plays |
| P5 | PASS | Tilvids results show real cover images |

Findings and observations:

1. **Open, minor:** TV URL-history action targets are 47.3 dp because `dp()` truncates via `toInt()`. A rounding change (`Math.round`) would give 64 px ≈ 48.08 dp. Not fixed in this round — no code authorization.
2. Not a proven defect: one extra RIGHT at the end of the movie rail moved focus to the last card of the series rail (single edge-of-row observation).
3. Product question: offline details are only reachable through MyList, because the catalogue grid is not cached and the Continue card launches the player directly. The saved-details feature works; discoverability offline is a design decision, not a bug.

**NOT RUN:** physical TV/remote and audible audio, clean-state install, process death, the tablet form factor for these seven increments, TalkBack/large font, M3U/DASH provider matrix, 4xx/5xx/cooldown.
## LOCAL GATE — 2026-11-03 (root, full suite after seven increments)

First complete local run after commit `a00e595` and the increments layered on it (HOME-SHOWCASE-001, DETAILS-OFFLINE-001, URL-HISTORY-ACTIONS-004, URL-HISTORY-PLAIN-003, SOURCE-PLAYER-002, SOURCE-ARTWORK-001, CLEANUP-001). Until now only scoped per-feature runs existed (12 / 15 / 8 / 55 / 31 / 121 tests), so the whole tree had no single green measurement.

Executed by root, not an independent Tester:

| Check | Result |
| --- | --- |
| `:app:compileDebugKotlin` | PASS |
| `:app:testDebugUnitTest` | **33 classes / 259 tests / 0 failures / 0 errors / 0 skipped** |
| `:app:lintDebug` | **0 errors / 43 warnings** (39 before the new increments) |

Warning breakdown: Overdraw 8, HardcodedText 6, Autofill 5, DisableBaselineAlignment 4, GradleDependency 4, UnusedResources 3, ContentDescription 3, UnusedAttribute 3, Typos 2, UselessParent 2, OldTargetApi 1, NestedWeights 1, ClickableViewAccessibility 1. No errors, no baseline, no suppression.

Command and log: `app/build/gate-20261103.log`. Environment note: Gradle again needed host access to `~/.gradle` (sandbox denies wrapper/cache locks) — the known QA-007 limit, not a product issue.

**NOT RUN in this gate:** any device/emulator scenario, live Tilvids/M3U/Archive provider behaviour, native playback and audio, process death, accessibility (TalkBack, large font), instrumented tests, and any independent Tester/PO review of the seven new increments. A green unit suite is not runtime evidence.
## LOCAL GATE — QA-007 (2026-11-02)

The user explicitly ordered one Tester+PO round and asked for the unexecuted checks to be recorded here. Authorized scope was the **local verification gate only**: compile, full unit suite, lint. APK assembly/install, emulator/device, connected tests, live provider/network and physical input/audio were NOT authorized.

Executed by a fresh Tester (`QA-007`), then re-verified independently by root and by PO from the artifacts:

| Check | Result |
| --- | --- |
| `:app:compileDebugKotlin` | PASS — first run reported UP-TO-DATE, re-ran with `--rerun-tasks` (`31 actionable tasks: 31 executed`) |
| `:app:testDebugUnitTest` | **209 tests / 28 classes / 0 failures / 0 errors / 0 skipped**, fresh XML at 2026-11-02 13:28:24 |
| `:app:lintDebug` | **0 errors / 41 warnings** — Overdraw 7, HardcodedText 6, UnusedResources 6, Autofill 4, GradleDependency 4, DisableBaselineAlignment 4, ContentDescription 3. No baseline file, no `lint {}` block, no `tools:ignore` |
| Hidden coverage | 0 `@Ignore` / `@Disabled` / `assume*` under `app/src/test` |
| Tree integrity | `git status --porcelain=v1` = 83 entries before and after; no source/doc file written by the Tester |

Evidence: `app/build/test-results/testDebugUnitTest/*.xml`, `app/build/reports/lint-results-debug.{xml,txt,html}`, `app/build/qa007-gradle.log`, `app/build/qa007-gradle2.log`.

**Environment caveat (not a product defect):** the literal command cannot run under the current file sandbox — `~/.gradle/wrapper/dists/.../gradle-8.2.1-bin.zip.lck`, `~/.robolectric-download-lock` and `~/.android/analytics.settings` are denied; root reproduced the wrapper-lock denial with `gradlew.bat --version`. The Tester ran the same Gradle 8.2.1 tasks with `GRADLE_USER_HOME` and `-Duser.home` redirected to `%TEMP%`. Without the second redirect, 185/209 tests failed with only that lock error. Byte-identical reproducibility on the normal profile is unproven and must be recorded as an environment limit when reusing this PASS.

**What the PASS does not mean:** nothing about TV/phone/tablet runtime, native Media3 decode/audio/seek, live providers, physical input, installability or APK identity. The worktree carries 83 uncommitted entries on top of `e23e682`, so this evidence is not tied to a commit and cannot be reproduced from `e23e682`.

### Historical not-run scenarios at QA-007, per increment

Every row below was NOT RUN in QA-007 for the same two reasons — (a) only the local gate was authorized, (b) APK/device work was paused at that time. Later authorization and QA-008–QA-012 supersede only the scenarios explicitly executed in those rounds. Use the current remaining-check list above for today's status; this table is preserved as historical evidence.

| Increment | NOT RUN scenarios and reason |
| --- | --- |
| TILVIDS-001 | live Tilvids API/HLS/MP4 fetch, native playback, TV paging/arrow — no network or device authorized |
| M3U-CATALOG-001 | real playlist fetch, codec/container support, live redirect chain — no network authorized |
| SOURCE-RESULTS-003 | real site resolution, IME/Back, process recreation — no device authorized |
| URL-ENTRY-002 | real IME/Back/PiP, physical keyboard, provider decode — no device authorized |
| SOURCE-MANAGE-001 | disk process restart, physical input, dialog appearance — no device authorized |
| DETAILS-COVER-001 | live artwork service, real device rendering, screenshots — no network/device authorized |
| MYLIST-SEARCH-001 | physical keyboard, TV D-pad, real process recreation — no device authorized |
| CONTINUE-HIDE-001 | process-kill persistence, native playback, physical inputs — no device authorized |
| DETAILS-ACTIONS-001 | physical device appearance and D-pad order — no device authorized |
| CATALOG-TV-003 | real TV layout/contrast, physical remote paging — no device authorized |
| ARCHIVE-FILTER-UI-002 / FILTER-001 | device rendering; live provider year/sort behaviour — no device/network authorized |
| MYLIST-002 | device/TV focus, process death — no device authorized; first-layout race suspicion still unproven |
| ARTWORK-001 | live thumbnail endpoints, redirects, device rendering — no network/device authorized |
| FAVORITES-001 | Room disk reopen, process restart, physical inputs — no device authorized |
| RESUME-001..004 | native playback/seek, rotation, real DB reopen, process death — no device authorized |
| ENV-TV-NET-001 | BLOCKED — original connectivity root cause remains unproven |
| BUILD / APK | assembly, install, connected/instrumented tests — not authorized this round |

### Corrections to earlier text in this record

- `ArchiveMyListActivityTest.kt:145` is cited below (FAVORITES-001) as an open failing assertion. In the worktree, line 145 is `recreated.pause().stop().destroy()`; the Remove-button test `recreationRestoresFocusedRemoveActionByStableIdentity` exists only in the staged Git index (file is `AM`; 19 `@Test` in the worktree vs 7 in the staged blob). The poster contract (MYLIST-002) supersedes it.
- MYLIST-002 `LIST-01` says the card carries no visible name. `res/layout/item_archive_my_list.xml:3` and `ArchiveMyListAdapter.kt:37` render a visible title, exactly as the later CATALOG-TV-003 `TV-UI-04` entry states.
- The 2026-10-30 "40 tests" result further below is **not** the latest result; QA-007 supersedes it for the local gate. Accumulated worktree coverage is now 209 tests across 28 classes.

## DEVICE GATE — QA-008 (2026-11-02, API30 TV emulator)

The user authorized device access and APK generation. Root built the debug APK, installed it on `Television_720p_API_30` (`emulator-5554`, "AOSP TV on x86") and executed the device checks. **This phase was root-executed, not an independent Tester**, so it is evidence, not independent QA acceptance.

Artifact: `app/build/outputs/apk/debug/app-debug.apk`, SHA256 `E0F857EDA114DBE42931607F1C30F5C3723C4C78A62F1C28D146BEED42B77740`, 9,470,838 bytes, from `:app:assembleDebug` (BUILD SUCCESSFUL, 36 tasks). A copy of the previous `0CF877…7059` artifact was attempted as `app-debug-prequa008.apk`, but Gradle's packaging task removed it during the rebuild, so **that older artifact is no longer recoverable** — only its recorded hash remains.

**Artifact-identity trap found and corrected:** the first `adb install -r` did not take effect — `lastUpdateTime` remained at an older timestamp and the installed `base.apk` was 10,797,050 bytes. Every observation from that attempt was discarded and the whole matrix re-run after `lastUpdateTime` matched the install (`2026-11-02 10:44:23 GMT`). Installed `base.apk` bytes differ from the built APK because the platform re-packages on install, so **hash equality is not a valid identity check** on this API level; use `lastUpdateTime` plus a fresh build.

Executed and observed (screenshots/XML in `app/build/qa008/`):

| Check | Observed |
| --- | --- |
| Install + cold launch | Home: nav (Ana Sayfa/Filmler/Diziler/Listem), FilmHub, URL ile oynat, Archive action, demo catalogue |
| Live Archive catalogue | "20 film", real titles and years, real thumbnails, collapsed TV filter panel, glass down-arrow |
| Details | Title/year/duration `51:57`, Devam et + Baştan başlat + Listeme ekle in one TV row, "MP4 bulundu" |
| Native playback | Real moving frames from the film; overlay shows `01:34 · 51:58` and "Oynatılıyor" |
| Controls hide/recover | Overlay auto-hides while playing; DPAD_CENTER restores it |
| D-pad pause | DPAD_CENTER on the control row paused playback; status changed to "Duraklatıldı" |
| Back | Player → same Details screen; catalogue state retained |
| Persistence | Room files on device (`video_app_database`, `-shm`, `-wal`); playback resumed from saved position |

NOT RUN in this round:

- Phone and tablet form factors — no second emulator was started.
- Audible audio and physical hardware.
- D-pad path to the top `Ekranı doldur` control: UP moved surface → seekbar, and top-row focus was not reached before the round ended; a direct touch at the button did not toggle it either. **INCONCLUSIVE, not a proven defect** — needs a paused-state step-by-step D-pad trace plus a phone touch check.
- Media error/Retry, offline recovery, rotation, process death, clean-state install.
- Measurement limit: `uiautomator dump` reports "could not get idle state" during active playback; use immediate `screencap` instead of XML while playing.

## DEVICE GATE — QA-009 (2026-11-02, API30 TV, independent Tester)

Fresh independent Tester (not root) on `emulator-5554` (AOSP TV on x86, 1280x720), same verified APK `E0F857…7740` (`lastUpdateTime 2026-11-02 10:44:23 GMT`). Evidence: `app/build/qa009/` (72 files).

| ID | Result | Observation |
| --- | --- | --- |
| S1 | PASS | Catalogue `20 film`; `Sex Madness` / `51:57`; frames differ 6 s apart; overlay `01:00 → 01:04 / 51:58` |
| S2 | PASS with caveat | `CENTER → UP×3 → CENTER` flips the top button to `Oranı koru` and crops to full width (2/2); restored to FIT. **Focus is never drawn** on the chrome buttons |
| S3 | PASS | `svc wifi disable` → player shows `Ağ isteği tamamlanamadı…` + `Yeniden dene`; network restored → Retry → real playback; wifi restoration verified |
| S4 | PASS | Killed at 02:16; after `force-stop` + relaunch overlay read **02:23 / 00:00 before the stream was ready** (stored position), then played on from 02:41; `Devam et` offered |
| S5 | PASS | Player → same Details → catalogue still `20 film`, no empty/error state |

Findings:

1. **No visible focus on the player chrome buttons** (medium, TV accessibility). `activity_archive_player.xml:15,21,33` combine `android:background="@drawable/catalog_card_background"` with `android:backgroundTint="@null"`; the latter does not remove the AppCompat tint, so the drawable's focused stroke never renders and `Geri` / `Ekranı doldur` / `Retry` look identical focused or not. Root re-read the layout and confirmed the attributes. The navigation logic itself is correct (`ArchivePlayerActivity.kt:78-79` wires `nextFocusUpId`); only the visual state is missing. **Not yet fixed — no code authorization in this round.**
2. Details screen with the network off replaces title/duration/progress with an error message plus Retry (observed while preparing S3); its Retry recovered correctly. Whether dropping metadata below the actions on an offline Details is acceptable product behaviour is a PO judgement, not a proven defect.

Limits: player screens produce no UI XML (`could not get idle state`), so S2 is screenshot-only; the adb server restarted mid-round and dropped 3 key presses (renamed `*_nokey`); `svc data disable` is a no-op on this image (no telephony service); ICMP ping is blocked, so connectivity was proven with `dumpsys connectivity` plus successful app fetches.

## DEVICE GATE — QA-010 (2026-11-02, Pixel 8a API35 phone + emulated tablet)

Independent Tester, same APK `E0F857…7740` (installed `lastUpdateTime 2026-11-02 14:03:08`). Evidence: `app/build/qa010/` (36 files).

| ID | Result | Observation |
| --- | --- | --- |
| P1 | PASS | Bottom navigation with 4 items, 2-column grid; Archive `20 film`; search `Chaplin` → `10 film`; Clear → `20 film` |
| P2 | PASS | Playback `00:17 → 00:31` with changing frames; the top-right resize **is touch-activatable on phone** (`Ekranı doldur` ↔ `Oranı koru`, cropped), then back to FIT |
| P3 | PASS | Landscape kept position (`01:12`), portrait returned `01:23` not `00:00`; seek-bar touch to `25:59`; rotation settings restored and verified |
| P4 | PASS | Back → same Details with `Devam et` (progress saved) → catalogue still `20 film` |
| P5 | PASS | `1600x2560 @320`: navigation rail replaces the bottom bar, 4 columns in home and catalogue; `wm size`/`wm density` reset verified |

Risks: the position readout stays stale for ~10 s after each rotation re-buffer; fill mode resets to FIT on rotation (behaviour never specified); an estimated-coordinate tap on the `+15 s` button did not seek, so that single control is UNPROVEN, not failed.

Not covered here: tablet details/playback/resize/navigation and phone offline/error-retry. QA-011 later covered the tablet flow and the phone retry; tablet offline/error-retry was NOT RUN at that point and was closed by **QA-012** (F3).

## DEVICE GATE — QA-011 (2026-11-02, TV + phone + tablet, independent Tester)

Closed two of the three gaps a PO review named — tablet offline/error-retry was NOT RUN in this round and was closed later by QA-012 (F3). Identity gate ran before any evidence: TV `lastUpdateTime 2026-11-02 10:44:23`, phone `14:03:08` — both on APK `E0F857…7740`. Evidence: `app/build/qa011/` (`QA011_NOTES.md` plus ~80 screenshots/XML).

| ID | Result | Observation |
| --- | --- | --- |
| T1 | PASS | TV search by D-pad only: `20 film` → `Ara / Filtreler` expands (grid 570→313 px) → `input text Chaplin` + ENTER → **`10 film`**, panel auto-collapses; re-expand + Clear by D-pad → `20 film`; draft text survives re-expansion; focus returns to the toggle |
| T2 | Retry PASS / **focus visibility FAIL** | Offline error surfaced; D-pad routing is exactly as declared (LEFT→`Geri`, RIGHT→`Ekranı doldur`, DOWN→`Yeniden dene`, UP→resize). A pixel diff shows the focused button differs by only **176 px of corner antialiasing** with identical bounding boxes, so the focused control cannot be identified visually. After wifi restore, D-pad Retry played real frames (`13:46 · 1:31:45`) |
| H1 | PASS | Phone offline error shown, both wifi and cellular disabled (a cellular agent remained with `svc wifi disable` alone), restored to active network 104, touch Retry → real playback (`11:58 · 1:17:26`) |
| B1 | PASS | `1600x2560@320` on the phone device: navigation rail, 4 columns, Archive `20 film`, search `10 film`, Details, playback `12:13 · 1:17:26`, touch resize → `Oranı koru` (video band 744–1936 → 608–2192), Back → same Details → catalogue with the search preserved; `wm size`/`wm density` reset verified |

Notes and limits: offline Details is metadata-gated, so T2 reached the player through the app's own "İzlemeye devam et" rail — disclosed, not asserted as the only path. TV home leaves one unexplained unmarked focus step (`t1_01`, unscored). `uiautomator dump` still fails on a playing player (screencap used). Network and display overrides restored and re-verified on both devices (`airplane_mode_on=0`, `wifi_on=1`).

**The focus-visibility defect is reproduced with measurement and is broader than the player:** QA-011's own frames show the same ring-less rendering on the focused Home `Archive aç` (`t1_03`) and catalogue `Ara / Filtreler` (`t1_07`). `@drawable/catalog_card_background` *does* define a 3dp white focused stroke, so the cause is the AppCompat Button tint overriding the drawable: `android:backgroundTint="@null"` appears in 22 places across layouts and styles, and the drawable is referenced from 13 files. A player-only patch would not fix TV navigation.

Remaining NOT RUN after this round: tablet rotation; physical TV/remote and audible audio; clean install/upgrade; abrupt process death; `+15 s` and D-pad seek on this APK; offline Details entered from the catalogue (metadata-gated); TalkBack and large font; live Tilvids/M3U/DASH providers; 4xx/5xx/cooldown/soak.

## FOCUS-FIX-001 — button focused state (2026-11-02)

Root cause confirmed by Developer from the dependency sources, not by guesswork: under `Theme.Material3.DayNight.NoActionBar` with material 1.11.0 a `<Button>` inflates as **`MaterialButton`**. `MaterialButtonHelper.loadFromAttributes()` sees a custom `android:background`, calls `setBackgroundOverwritten()`, and forwards its own `backgroundTint` from `Widget.Material3.Button` (`@color/m3_button_background_color_selector` → `?attr/colorPrimary` = `app_primary` red) into `AppCompatButton.setSupportBackgroundTintList()`. AppCompat then applies **one PorterDuff `SRC_IN` colour filter over the whole selector**, which is not state-aware — solid *and* stroke go flat red, which is exactly the measured 176 px corner-antialiasing difference. `android:backgroundTint="@null"` cannot clear it because `MaterialButton` reads the **app-namespace** attribute, and `Widget.Material3.Button` never sets the framework one.

Fix (Developer): new style `CatalogCardButton` (`values/catalog_button_styles.xml`) clearing both namespaces, applied to the 20 drawable-backed `Button`s across `activity_archive_player`, `catalog_home_content`, `activity_archive_catalog`, `activity_archive_details`, `activity_archive_my_list`, `activity_catalog_details` (+ television / w600dp / w600dp-television variants) and `activity_main`; `catalog_navigation_styles.xml` also clears the app namespace; the inert inline `android:backgroundTint="@null"` attributes were removed. No test, Gradle, string, logic or navigation file was touched.

Accepted trade-off, stated up front: those buttons change from accent red to their authored dark surface on every form factor. The design already authors red-with-white-stroke for primary actions (`archive_apply_background`, `archive_action_primary`) and dark-with-white-stroke for card controls, so the authored selectors are now what renders.

Root verification after the fix: `:app:compileDebugKotlin` PASS, **209 tests / 28 classes / 0 failures / 0 errors / 0 skipped**, lint **0 errors / 39 warnings** (two fewer than the 41 before the change). New artifact `F2D907E0955A59BB99B64A93929BB4977777CF4097CA002E76715D1A2A2AEE8D` (14:48:04) installed on both emulators with verified identity (TV `lastUpdateTime 11:48:09` GMT, phone `14:48:10`).

Status: **verified closed by QA-012** — the measured stroke and deltas are in the QA-012 section.

## DEVICE GATE — QA-012 (2026-11-02, focus-fix verification + tablet retry)

Fresh independent Tester on both devices, identity-gated before evidence (TV `lastUpdateTime 11:48:09` GMT, phone `14:48:10`) on the post-fix APK `F2D907…AE8D`. Evidence: `app/build/qa012/` (143 files, `QA-012-evidence.md`).

| ID | Result | Observation |
| --- | --- | --- |
| F1 | PASS | The 3dp focused stroke now renders on Home `Archive aç`, catalogue `Ara / Filtreler` and Details `Baştan başlat`: exactly **4 px at 213 dpi**, pure `#FFFFFF`, all four edges. Deltas 26,585 px / 10,883 px / 12,441 px — against the pre-fix control value of ~176 px of corner antialiasing. Fill is `#292039` (authored dark violet), no longer accent red; text stays legible |
| F2 | PASS | Player `Geri` 6,065 px and `Ekranı doldur` 9,535 px deltas with the ring visible; crop 936 → 1248 px and back to 936 px; label toggles `Ekranı doldur` ↔ `Oranı koru` within 150 ms |
| F3 | PASS | The missing tablet cell: `1600x2560@320`, network off → localized error + `Yeniden dene` → network restored/VALIDATED → Retry → real playback; `wm` reset verified and the phone layout returned |
| F4 | PASS | Catalogue still `20 film`, playback still starts, every labelled button remains visible and legible |

**Measurement lesson worth keeping:** the Tester first reported that player D-pad navigation was broken and the resize label never changed, then retracted both after re-measuring. The seek bar holds focus as soon as the controls are revealed, so `LEFT`/`RIGHT` **seek** instead of moving focus; traversal needs `UP`/`DOWN`. With proper probes, `UP×4` reaches `Ekranı doldur`, and the offline error screen reproduces `LEFT→Geri / RIGHT→Ekranı doldur / DOWN→Yeniden dene` exactly as QA-011 recorded. Future player-input work should start from this knowledge rather than re-deriving it.

QA-012 NOT RUN (reasons: physical hardware and audio unavailable; a single force-stop cycle was run; the provider matrix is outside this round) — physical TV/remote and audible audio; clean-state install/upgrade; tablet rotation; abrupt process death beyond one force-stop; `+15 s` and D-pad seek on the fixed APK; offline Details entered from the catalogue (metadata-gated); TalkBack and large-font; live Tilvids/M3U/DASH providers; 4xx/5xx/cooldown/soak.

## TILVIDS-001 — PeerTube source adapter

2026-11-02 user reports https://tilvids.com/ notloading. Root read homepage (PeerTube JavaScriptrequired), public listAPI `api/v1/videos?count=2&sort=-publishedAt` HTTP200,total3183, and one public non-live UUID detail with files1/playlists1 (no video downloaded). Current HTML parser only known iframe selectors, so lack of provider support explains absence of results; this is not a proven emulator outage. Primary API reference: [PeerTube](https://docs.joinpeertube.org/api-rest-reference.html). Analyst reviewed; Developer verified feasibility and implemented fixed TilvidsRepository, UUID/title adapter, provider Results mode, user-driven paging/arrow, fresh selected detail/play and error/cooldown/focus handling. Existing staged/unstaged M3u/HTML/Archive work/index preserved. Tester/PO/APK/device paused. Root's scoped live diagnosis is not independent QA or native playback proof.

Developer offline `gradlew.bat --offline :app:compileDebugKotlin :app:testDebugUnitTest` with `--tests` scoped TilvidsRepositoryTest8 / SourceResultsActivityTest18 / UrlEntryActivityTest6 / M3uCatalogRepositoryTest7 / ContentScraperTest12 / StreamResolverTest3 / SubmittedUrlHistoryStoreTest4 / UrlPlayerIntentTest2. Initialcompile PASS, **59/60 PASS**; one strict Results recreation focus failure while selected card disabled for detail lookup. Corrected pending-restore capture before disabling; sameUUID assertion retained. Affected `:app:testDebugUnitTest --tests 'com.yourname.app.ui.SourceResultsActivityTest'` **18/18 PASS**, combined **60 distinct passing tests**. Latest XML onlyResults18. Diffcheck PASS. Fixtures cover route/URI/privacy/stream choice/error/cancel/bytes/timeout/cooldown/pages/cap, user-only paging, explicit tap/fresh detail, duplicate/stale guards/return/recreation and existingproviders; no further live calls. .m3u/API reachability is not codec/native/physicalTV proof. No QA/PO/APK/commit/push/index operations.

- TIL-01: Fixed trusted Tilvids HTTPS root detection and list API; no arbitrary PeerTube host discovery. Bounded pages/cards, truthful empty/error/Retry/cap and actual title/id cards with fallback art.
- TIL-02: Explicit selected UUID fetches fresh public video detail, chooses safe HLS/MP4 address and opens player; no HTML/WebView/autoplay, stream persistence or auth/password/private access bypass.
- TIL-03: HTTP(S)/host/no-userinfo validation, byte/deadline/cancel bounds, stale/duplicate/navigation guards, failure/cooldown semantics; no changes to M3u/HLS/HTML/Archive paths.
- TIL-04: Fixture parser/request/routing/lifecycle tests and compile; actual video decoding, physicalTV/touch and long/live/provider failure matrix deferred. Root probes above establish reachability only.

## M3U-CATALOG-001 — User-supplied M3U catalogue integration

2026-11-02 user supplied `C:/Users/berkay.kivrak/Downloads/M3uCatalogRepository.kt`, explicitly requesting M3U video reading/integration. Analyst reviewed attachment/current source routing/Media3 dependencies; Developer verified feasibility and integrated an adapted application copy, new M3uCatalogAdapter/card grid, SourceResults playlist/HLS mode and focused tests. Original Downloads file unchanged. User-staged and unstaged changes/index preserved; no staging/index commands. Tester/PO/APK/device/live probes paused.

Developer command: `gradlew.bat --offline :app:compileDebugKotlin :app:testDebugUnitTest --tests 'com.yourname.app.data.archive.M3uCatalogRepositoryTest' --tests 'com.yourname.app.ui.SourceResultsActivityTest' --tests 'com.yourname.app.ui.UrlEntryActivityTest' --tests 'com.yourname.app.scraper.ContentScraperTest' --tests 'com.yourname.app.scraper.StreamResolverTest' --tests 'com.yourname.app.data.archive.SubmittedUrlHistoryStoreTest' --tests 'com.yourname.app.ui.UrlPlayerIntentTest'`: BUILD SUCCESSFUL **47/47 PASS**,0 failures/errors (7+13+6+12+3+4+2), first invocation/no retries. Diffcheck PASS. Fake HTTP tests cover redirects/finalbase/HTTPerror/2MiB/30s deadline/cancellation; parser quotes/BOM/dedup/2000 bound and direct routing/noautoplay/noresolver/focus lifecycle/TVtargets regressions covered. No actual playlist/provider/codec/physical input proof, no independent QA/PO/APK/commit/push. .mpd excluded due missing DASH module; tvg-logo parsed but not fetched. Uploaded code's automatic redirects and original pre-dedup cap were bounded/corrected for integration.

- M3U-01: Typed .m3u URL goes through existing history/source-results, loads bounded list, shows image-placeholder+title cards; click sends selected direct stream to player without iframe/WebView resolution. No autoplay or stream-URL persistence/history/logs. Archive and HTML routes preserved.
- M3U-02: User parser retained with fixes: EXTINF commas outside quotes, BOM/comments/CRLF, fallback titles, safe HTTP(S)/no-userinfo validation, relative URL final redirect base, dedup before2000 cap,2MiB response bound. Existing HLS .m3u8 entries treated as one stream, not individual segments. Current player has no DASH module, so .mpd excluded from playable catalogue rather than falsely promising playback.
- M3U-03: Finite validated redirects/no HTTPS downgrade, bounded timeouts, cancellation disconnect, truthful HTTP/empty/errorRetry/list-cap states. tvg-logo can parse but arbitrary logos not fetched in this increment; every card retains artwork fallback.
- M3U-04: Results RecyclerView/focus/scroll/return/recreation remain bounded and never replay automatically; stale/duplicate callbacks rejected. Standalone .m3u8 may be a single native HLS result, never an M3U catalogue.
- M3U-05: Pure parser/fake-HTTP/Results direct-routing/regression tests and compile only; actual codec/container/provider/network/native/physical-input validation deferred. No DRM/header/cookie bypass, schema or dependency change.

## SOURCE-RESULTS-003 — URL to source/results before playback

2026-11-02 user clarified typed siteURL should open common source/results flow, not immediate player. Analyst traced current parser: one candidate from specific iframe selectors, no site-wide crawling. Developer verified feasibility and implemented non-exported SourceResults screen for non-Archive pages, Main dispatch cleanup, separate empty/error/Retry, explicit result playback and final-document relative embed normalization. Actual Archive canonical URL retains real provider catalogue. Existing uncommitted work preserved; Tester/PO/APK/device/live probes paused.

Developer command: `gradlew.bat --offline :app:compileDebugKotlin :app:testDebugUnitTest --tests 'com.yourname.app.ui.UrlEntryActivityTest' --tests 'com.yourname.app.ui.SourceResultsActivityTest' --tests 'com.yourname.app.scraper.ContentScraperTest' --tests 'com.yourname.app.scraper.StreamResolverTest' --tests 'com.yourname.app.data.archive.SubmittedUrlHistoryStoreTest' --tests 'com.yourname.app.ui.UrlPlayerIntentTest'`: BUILD SUCCESSFUL **34/34 PASS**. Root integration corrections retained launching guard through pause/resume without stop, and normalized relative embeds against final fetched Document.baseUri; raw selector behavior unchanged. Affected results8/parser12 rerun **20/20 PASS**, combined **35 distinct passing tests across runs** (latest XML onlyaffected20), diffcheck PASS. Tests cover no Main network/player, result tap/empty/failure/Retry/cancel/stale/recreation/return/duplicate guard/relative URLs and existing history/resolver/player paths. One supported iframe candidate only; no catalogue crawl, direct-stream expansion, actual provider/network/physical decoding/input proof. Cancelled blocking fetch retains10s timeout. QA rounds0, PO deferred; no APK/commit/push.

- RESULT-01: Main saves submitted history and routes; no scrape/resolver/directplayer there. Supported Archive keeps catalogue and source save-error handling. History Load remains field-only.
- RESULT-02: Generic results screen owns source/title/pagefetch/loading; one valid existing-parser candidate or honest unsupported/empty message, networkerror+Retry and visible/systemBack. No invented movies or broad site compatibility.
- RESULT-03: Player only after explicit candidate click and successful resolver result. Exactly-once/duplicate/stale/lifecycle guards; stop cancels work, recreation/return never auto-resolves/plays. Retry distinguishes page failure versus resolver failure.
- RESULT-04: Validated HTTP(S) source/embed, safe relative URL resolution if included; source display hides query/fragment values, no resolved streams persisted/logged. Artwork fallback+48dp target, compact TV layout; existing Archive/favorite/progress data untouched.
- RESULT-05: Focused Main routing, results/empty/error/Retry/cancel/latecallback/recreation/return and existing scraper/resolver/history/player tests. Actual provider/network/native/physicalinput validation deferred. No crawler/direct-stream/provider expansion.

## URL-ENTRY-002 — Entry/history UI and Back/playback separation

2026-11-02 user reports URL screen cannot exit and confusing10s controls; requests submitted URLs below with Load/Delete and redesigned UI. Analyst confirmed Main had no explicit Back interception, IME first-Back is plausible but unproven. Developer verified feasibility and separated entry/history from actual playback, implemented visible/systemBack cancellation, private SubmittedUrlHistoryStore+adapter, cancellable resolver, validated VideoPlayer handoff/Back/seek labels and removed scraper title/embed logging. Tester/PO/APK/device/live probes paused.

Developer command: `gradlew.bat --offline :app:compileDebugKotlin :app:testDebugUnitTest --tests 'com.yourname.app.data.archive.SubmittedUrlHistoryStoreTest' --tests 'com.yourname.app.ui.UrlEntryActivityTest' --tests 'com.yourname.app.scraper.StreamResolverTest' --tests 'com.yourname.app.ui.UrlPlayerIntentTest' --tests 'com.yourname.app.ui.catalog.CatalogActivitiesTest' --tests 'com.yourname.app.data.archive.ArchiveSourceStoreTest'`. Initial compilation stale renamed guard corrected before execution; scoped **33/33 PASS** (4+6+3+2+12+6). Narrow Main6 rerun PASS after canceled/restored-status correction; final single duplicate-handoff test PASS after pause/resume busy protection. Latest XML may contain only the final test, not all33. Diffcheck PASS. Original physical exit cause not proven; actual IME/Back/PiP/provider decoding/network NOT RUN. Blocking Jsoup cancel may wait existing10s timeout; stale-result generation guard prevents navigation. Independent QA rounds0, PO deferred; no APK/commit/push.

- URL-01: Main URL entry/history only, visible Back and normal Back exit; pending scrape/resolver invalidated/canceled on exit/stop, no late playback navigation. Remove inline transport controls; actual playback via separate existing player with validated HTTP(S) stream intent and visible Back/clear seek labels.
- URL-02: Private bounded10 deduplicated submitted-page URL history, HTTP(S)/host validation, no userinfo credentials; legitimate query/fragment accepted. Never save resolved stream URLs/cookies or log sensitive URLs. No Room/history schema reuse or modification of Archive progress/favorites/hidden/source preference by deletion.
- URL-03: History Load populates field ONLY and communicates explicit open action; Delete only removes that entry. Clear empty/error/Retry, duplicate action guards, compact/TV48targets and appropriate focus after deletion/recreation. No autoplay on open/recreation.
- URL-04: Existing Archive routing/source save errors preserved; history write failure visible, no false persistence success. Unsupported websites remain unsupported; no generic scraper/DRM expansion.
- URL-05: Resolver timeout/cancel/exactly-once callback and WebView cleanup, generation/lifecycle guards; legacy player intent/error boundaries preserved. Fake store/UI/resolver/player tests; real IME/physicalBack/decoding/network site compatibility deferred.

## SOURCE-MANAGE-001 — Remove/re-add Archive shortcut

2026-11-02 user selected source management. Analyst traced single canonical `archive_source/last_source` preference, Home's unconditional save and Main's explicit URL save. Developer verified feasibility and implemented shared-header48dp manage icon/dialog, explicit Add/Remove/errorRetry, strict preference results, conditional Home add and Main failure handling. Existing uncommitted work preserved; Tester/PO/APK/device/live probes paused.

Developer offline `:app:compileDebugKotlin :app:testDebugUnitTest` scoped to ArchiveSourceStoreTest / CatalogActivitiesTest / ArchiveContinueHomeTest / ArchiveSourceManagementTest. Production compilation PASS; initial unit compilation test helper visibility corrected before any test ran. First executed **31/32 PASS** (store6,catalog12,Continue9,management4/5). One management fixture measured label before queued dismissal listener; drained callback without relaxing label assertion. Affected management rerun **5/5 PASS**; combined **32 distinct passing tests across runs**, not a fresh complete suite. Latest XML contains management5 only. Diffcheck PASS. Storage/canonical/wrong-type/preservation/no-silent-readd/failure and management/open/cancel/label/focus checks covered; actual disk process-restart/physical input/new dialog appearance NOT RUN. No independent QA/PO/APK/commit/push.

- SOURCE-01: Accessible compact management entry for phone/tablet/TV shows saved/absent canonical Archive shortcut and explicit Remove/Addagain. Removal deletes only preferencekey, never progress/favorites/hidden/Room data; shortcut removal is not playback access revocation.
- SOURCE-02: Opening management, cancel/return, Home refresh and opening already-saved catalogue never write/re-add. Explicit Home Archiveekle and management Add save only canonicalURL. Home labels update correctly.
- SOURCE-03: Add/remove commit failure visible; no false success or navigation on failedadd. Invalid/wrongtype/oversized preference reads remain nonmutating; explicitAdd repairs.
- SOURCE-04: Saved/removed state survives store/recreation; correct manage return focus, duplicate-action guards and48dp targets; existing legacy/MyList/Continue unaffected.
- SOURCE-05: Focused store/management/Home checks only; real disk/process restart/physicalinput/device appearance deferred. No arbitraryprovider/backend/schema/dependency change.

## DETAILS-COVER-001 — Cover and adaptive Details layout

2026-11-02 user selected cover/adaptive detail layout. Analyst traced Archive shared Details; demo Details already has local artwork. Developer verified feasibility and implemented shared layout, bounded decorative cover lifecycle and adaptive action width. Root's column-width concern resolved: row requires520dp available info width scaled by font size;600dp tablet may stack while844TV fits row. Existing uncommitted work preserved; Tester/PO/APK/device/live probes paused.

Developer initial offline compile/unit selection: ArchiveDetailsActivityTest10 / ArchiveDetailsFavoritesTest7 / ArchivePlayerActivityTest9 / ArchiveDetailsCoverTest3. Compile PASS; **27/29 initially passed**. Cover-only corrections addressed immediate onStart cache-hit rejection (stop generation/job guards retained) and fixture paused-loop/visible-window/restart lifecycle assumptions. Final affected `gradlew.bat --offline :app:testDebugUnitTest --tests 'com.yourname.app.ui.archive.ArchiveDetailsCoverTest'` PASS3/3. Combined **29 distinct tests passing across runs**; no fresh full-suite claim. Latest XML contains cover3 only. Diffcheck PASS. Measured fixtures cover320phone/600tablet/844TV/font1.5 action/cover bounds and before-synopsis action order; covers test success/failure/invalidID/cancel/reload/stale callbacks and focus. No live endpoint/device artwork or screenshot evidence, independent QA/PO/APK/commit/push.

- COVER-01: Validated Archive identifier loads decorative cover through existing bounded thumbnail helper; placeholder on failure/absence/redirect. No arbitrary/stored URL/new image dependency/schema. Image request independent of metadata/favorites and canceled on stop, cached retry on return.
- COVER-02: Compact phone has small cover beside title/date/runtime, actions then synopsis; wide tablet/TV has larger left cover and right content. Actual available width determines action fit; no clipped long/large-font labels,48dp targets retained.
- COVER-03: Title and playback/favorite actions precede long synopsis/license; first-view TV usable action area. Cover not focusable/duplicate accessible title. Favorite stays available through metadata loading/error/restriction.
- COVER-04: Existing resume/startover/favorite/status/Retry semantics unchanged, no stale cover callback after stop/recreation. Fake-loader lifecycle and compact/tablet/TV/enlarged-font bounds checks; actual artwork/provider/device appearance deferred.

## MYLIST-SEARCH-001 — Local title search

2026-11-02 user selected MyList title search. Analyst reviewed; Developer verified feasibility and implemented Activity full/visible favorite sets, local filter, compact field/clear, no-match strings and focused tests. Live in-memory filter over loaded Archive favorites; no per-query Room or network requests. Existing uncommitted work preserved; Tester/PO/APK/device/live probes paused.

Developer command: `gradlew.bat --offline :app:compileDebugKotlin :app:testDebugUnitTest --tests 'com.yourname.app.ui.archive.ArchiveMyListActivityTest' --tests 'com.yourname.app.ui.archive.ArchiveCardImageActivitiesTest' --tests 'com.yourname.app.ui.archive.ArchiveThumbnailCardsTest'`: BUILD SUCCESSFUL, **24 tests,0 failures/errors** (MyList19,image Activity3,cards2), first scoped invocation/no retries. `git diff --check` PASS. Tests cover Turkish case/normalization/literal/length, unchanged read counts on typing, latest query after delayed load, no-match versus empty, clear/search focus, saved cursor/control/query, strict filtered selected-ID return/recreation and removal fallback, existing artwork/compact/tablet/TV card regressions. No independent QA/PO/device/network probe/APK/commit/push. Real process restart/native physical input remain unverified.

- LIST-SEARCH-01: Compact field+clear, immediate literal title substring matching with normalized160char query/whitespace/control characters and Turkish casing. Cards/actions/artwork remain unchanged.
- LIST-SEARCH-02: Empty favorites, no matching title and storage error are distinct. Clear resets only query; no favorite/progress change. No Room/network re-read per keystroke.
- LIST-SEARCH-03: Query/cursor/focused-control survive recreation. Latest typed query applies after delayed load; user input not overwritten by stale callbacks.
- LIST-SEARCH-04: Details return reloads favorites and reapplies query with exact selected-card/grid restoration when still present; unfavorite falls back safely. Editing query resets results position without stealing search/touch focus.
- LIST-SEARCH-05: Compact/TV field targets and poster area preserved; strict local focus/artwork lifecycle regressions. Physical keyboard/TV/touch/real-process recreation remain deferred.

## ENV-TV-NET-001 — User-requested API30 connectivity diagnosis

2026-11-02 root-only environment diagnosis, not independent QA. User reported API30 TV no internet; emulator5554 had DNS, device Archive HTTP200 and host HTTPS search200/20docs. External ping failed but gateway succeeded; wifi_forwarder errors and stale Oct30 clock observed, insufficient to prove total outage. FilmHub remained loading for minutes. debuggerd required root; no root-mode change made.

User explicitly approved app-only restart. First am command could not find activity service; UI dump crashed with unavailable accessibility service. Later system services were available and time was Nov02, indicating intervening emulator/system recovery; root issued no reboot/time/network-setting commands. Repeated approved force-stop/start and tapped existing Archive entry. UI then showed **20 films with real titles**, proving bounded application HTTPS catalogue success. Exact original cause remains unproven. No code/config/build/APK, Tester or PO; no data wipe. Prior QA suspensions remain effective.

## CONTINUE-HIDE-001 — Remove from Continue, preserve progress

2026-11-02 user selected Continue removal and explicitly chose to preserve position/favorites, hide only, reappear on later playback. Analyst revised from clearing progress to app-private persisted visibility; Developer verified feasibility and implemented store visibility, card removal target and Home retry/focus/lifecycle handling. No schema/dependency/business-row deletion. Prior uncommitted work preserved; Tester/PO/APK/device/live probes paused.

Developer command: `gradlew.bat --offline :app:compileDebugKotlin :app:testDebugUnitTest --tests 'com.yourname.app.data.archive.ArchiveProgressStoreTest' --tests 'com.yourname.app.ui.catalog.ArchiveContinueAdapterTest' --tests 'com.yourname.app.ui.catalog.ArchiveContinueHomeTest'`. Compile PASS; initial25/27 tests passed. Failed-commit fake returned delegated editor from putStringSet; corrected fake. Two-target native horizontal focus escaped card; explicit open/remove/next-card key routing fixed the affected path. Same scoped rerun **27/27 PASS** (store15,adapter3,Home9); diff check PASS. Tests cover preference recreation/ordered saves/position+favorite preservation/unhide/visible limit/storage errors/Retry/action separation/exact action focus/fallback and image lifecycle. Real process restart/native playback/physical inputs NOT RUN. Failed unhide remains hidden without preventing progress save. Independent QA rounds0; PO deferred; no APK/commit/push.

- HIDE-01: Separate accessible48dp hide control never launches playback; card body still directly resumes. Hide persists validated Archive ID only; progress, favorite and metadata/legacy history untouched.
- HIDE-02: Hidden state survives store/app recreation, filtered before ten-visible-card cap. Later genuine successful player progress save unhides; older queued saves cannot undo a later hide.
- HIDE-03: Write/read errors never imply successful removal; failed hide retains card and offers Retry. Writes survive Activity teardown; callbacks guarded against stale/lifecycle state.
- HIDE-04: Exact card/action focus retained on return/recreation; after removal deterministic next/previous-card focus or safe Home fallback; empty section hides. Touch and user interaction not overridden by deferred focus.
- HIDE-05: Focused store/preferences/adapter/Home tests; actual disk process restart/native playback/TV/touch verification deferred. No erase-position behavior or row deletion permitted under this user choice.

## DETAILS-ACTIONS-001 — Responsive action hierarchy

2026-10-30 user requested agents discuss/rework stacked Continue/Start over/Remove across relevant modules. Analyst traced actual actions to shared Archive Details; demo Details has no playback/favorite actions and player overlays are separate. Developer independently reviewed feasibility before editing. Root resolved narrow-label issue: equal secondary widths rather than Analyst's2:1; wide >=600dp primary/secondary/favorite ~50/25/25. Developer implemented shared layout/responsive action spacing, reusable action styles/selectors and focused tests. Tester/PO/APK/device/live probes paused.

Developer command: `gradlew.bat --offline :app:compileDebugKotlin :app:testDebugUnitTest --tests 'com.yourname.app.ui.archive.ArchiveDetailsActivityTest' --tests 'com.yourname.app.ui.archive.ArchiveDetailsFavoritesTest' --tests 'com.yourname.app.ui.archive.ArchivePlayerActivityTest'`. Production compilation PASS; initial unit-test compilation found invalid JUnit integer-tolerance overload. Test-only assertion corrected; same scoped unit selection rerun PASS: **25 tests,0 failures/errors** (Details9,Favorites7,Player9). `git diff --check` PASS. Fixtures cover320dp/600dp/TV/enlargedfont text/bounds/focusability/missingactions and existing behavior; not physical-device visual acceptance. QA rounds0, PO deferred; no APK/commit/push.

- ACTION-01: Compact red prominent Play/Continue (min56dp) above equal secondary Restart/Favorite row; wide tablet/TV one horizontal group. Min48dp secondary, wrap-content/two-line labels, no clipped large-font text or empty hidden-action slots.
- ACTION-02: Muted/outlined restart and lighter favorite remain visibly focusable with consistent pressed/disabled states. Primary→Restart→Favorite D-pad order; single launch guard retained.
- ACTION-03: Existing playback/resume/startOver/favorite semantics unchanged; favorite independent from metadata/media loading/availability. Media and favorite status/Retry paths remain distinct and adjacent to their relevant group.
- ACTION-04: Shared existing IDs/layout rather than duplicate Details screens; controls reached from Home/Archive/MyList consistently. No invented actions for demo or unrelated player/nav changes.
- ACTION-05: Focused local compact/tablet/TV/enlarged-font bounds, focus and behavior checks; actual new appearance/physical input remain unverified until authorized runtime QA.

## CATALOG-TV-003 — TV space, scroll paging, titles and contrast

2026-10-30 user supplied screenshot showing controls occupying most TV catalogue height with partial first movie row, unreadable dark sort text, and bottom More button. Explicit requests: compact TV UI, load while scrolling with glass down-arrow affordance, MyList titles below artwork, white sort text. Analyst reviewed actual code/screenshot; Developer verified feasibility and implemented collapsible panel/saved state, compact summary/TV padding, arrow/forward-gesture paging, white sort-row resource and MyList image+title root. No new screenshot/device/live/API/APK work; Tester/PO remain paused.

Developer initial scoped compile PASS, tests **34/35 PASS**: one strict TV grid-height test failed (844x411 fixture grid180px with inherited40dp vertical padding). Fixed only TV catalogue vertical padding to8dp, retaining strict >200px grid assertion. Affected filter16 + image Activity3 rerun PASS; initial unchanged MyList14 + thumbnail cards2 PASS. Final relevant evidence **35 passing tests across runs**, not one full rerun or independent QA. Initial classes: ArchiveCatalogFiltersTest, ArchiveMyListActivityTest, ArchiveThumbnailCardsTest, ArchiveCardImageActivitiesTest. Final affected classes: ArchiveCatalogFiltersTest and ArchiveCardImageActivitiesTest, via offline `:app:compileDebugKotlin :app:testDebugUnitTest --tests ...`. XML of latest run contains only affected19. No live images/provider/physical UI proof. Prior strict selected-card focus retained under visible-title contract. QA rounds0; PO deferred; no APK/commit/push.

Final small correction also collapses the TV panel when applying unchanged valid criteria; only `ArchiveCatalogFiltersTest.televisionStartsCompactAndRestoresExpandedDraftPanel` was rerun and PASS. Latest XML therefore contains that single test; the preceding affected19 and unchanged16 remain separately scoped evidence. Exact final grid height was not captured; strict >200px assertion passed. No additional execution required.

- TV-UI-01: Actual TV mode starts with collapsed search/year/sort/Apply panel, compact toggle/summary preserves grid height; touch starts expanded. Expansion and draft/applied states saved; invalid year opens error, valid Apply explicit and reachable.
- TV-UI-02: Replace text More with bounded user-forward-scroll/D-pad-near-end pagination and small glass-circle down-arrow hint/fallback. Initial layout/data insertion/restore do not auto-fetch or chain-load; one gesture at most one fetch. Loading/error/cooldown/stale-generation/page-cap behavior retained; retry explicit after failure, end hint truthful.
- TV-UI-03: Selected and popup sort entries white on dark surfaces. Accessible focus/targets, not merely reduced text size.
- TV-UI-04: MyList visible title BELOW image, whole-card focus/Details action, Details-only removal, bounded artwork lifecycle and strict selected-card focus retained. Supersedes prior poster-only title rule.
- TV-UI-05: Targeted local compact/TV fixture layout, control, paging and focus checks; actual new-screen appearance/device interaction not proven by old screenshot or unit tests.

## ARCHIVE-FILTER-UI-002 — Explicit Apply and grouped filters

2026-10-30 user reports unclear/nonworking filters and poor UI; asked Analyst discussion/correction. Static review confirmed Ara was required after year/sort changes; live failure cause not established. Analyst refined narrow layout before Developer implementation: fullwidth title+clear, labeled 40/60 year/sort row, fullwidth Uygula below all fields, redundant tagline removed, two-line Gösterilen summary and normalized pending-versus-applied feedback. Tester/PO/APK/device/live probes paused.

Developer ran `gradlew.bat --offline :app:compileDebugKotlin :app:testDebugUnitTest --tests 'com.yourname.app.data.archive.ArchiveRepositorySearchTest' --tests 'com.yourname.app.ui.archive.ArchiveCatalogFiltersTest' --tests 'com.yourname.app.ui.archive.ArchiveCardImageActivitiesTest'`: BUILD SUCCESSFUL; **25 tests, 0 failures/errors** (9 repository, 13 filter, 3 image Activity), no retries. `git diff --check` passed. Tests cover pending/apply/clear/error/recreation and compact/TV layout/focus fixtures. No screenshot/device/live provider proof; no independent QA/PO/APK/commit/push. User must run a later authorized artifact to verify corrected UX; old APK does not contain these source edits.

- FILTER-UI-01: Explicit Uygula after all criteria with persistent field labels; compact/TV controls avoid clipping and remain D-pad/touch accessible.
- FILTER-UI-02: Draft edits show pending hint only when differing from normalized applied values; they never fetch automatically. Applied summary remains honest until submission.
- FILTER-UI-03: Uygula/IME applies full criteria once, hides pending once applied; invalid year preserves results and shows error. Clear resets/applies defaults. In-flight changes, cooldown/generation safeguards preserved.
- FILTER-UI-04: Recreated drafts retain correct pending/applied state; existing paging/Retry/image lifecycle unaffected. Static/fixture fit is not device screenshot or live provider proof.

## ARCHIVE-FILTER-001 — Year and sort

2026-10-30 user selected Archive year/sort filters. Analyst reviewed; Developer verified feasibility and implemented repository date range/finite sort, year/sort controls, explicit draft/application/reset/state handling, strings and focused tests. Existing uncommitted work preserved; Tester/PO/APK/device/live probes paused.

Developer ran `gradlew.bat --offline :app:compileDebugKotlin :app:testDebugUnitTest --tests 'com.yourname.app.data.archive.ArchiveRepositorySearchTest' --tests 'com.yourname.app.ui.archive.ArchiveCatalogFiltersTest' --tests 'com.yourname.app.ui.archive.ArchiveCardImageActivitiesTest'`: BUILD SUCCESSFUL, **23 tests, 0 failures/errors** (9 repository, 11 filter Activity, 3 existing image lifecycle). No retries. XML checked under `app/build/test-results/testDebugUnitTest/`. Local fake requests only; provider metadata/date sort and physical-device behavior NOT RUN. Independent QA rounds0, PO deferred; no APK/commit/push.

- FILTER-01: Optional four-digit year 1000–9999; invalid input leaves current criteria/results untouched. Year maps to Archive metadata date calendar range, not a verified release-year claim. Source dates can be missing/inaccurate.
- FILTER-02: Finite sorts Popular/downloads descending (existing default), date descending, date ascending; identifier ascending tie-break; fixed collection/media/license predicates and title escaping preserved. Primary query documentation: [Archive Advanced Search](https://archive.org/advancedsearch.php).
- FILTER-03: Title/year/sort drafts applied together explicitly; no per-keystroke/selection fetch. Changed criteria resets page/list/selection/grid and rejects stale responses; More/Retry uses applied criteria. Existing cooldown retained.
- FILTER-04: Clear resets all drafts/applied criteria to defaults coherently; same-criteria submission does not reset. Recreation/Details return preserves draft/applied state, results, pagination and appropriate control focus.
- FILTER-05: Accessible narrow/TV controls; image loading lifecycle preserved. Targeted URI and Activity checks; actual provider behavior/physical-device validation deferred.

## MYLIST-002 — Poster-only grid and selected-card focus correction

2026-10-30 user explicitly requested poster-only MyList without visible title/Open/Remove, and correction of the known focus failure. Poster opens Details; existing Details favorite toggle handles removal. This supersedes FAVORITES-001 list-row removal/Remove-focus contract. Analyst reviewed; Developer implemented poster grid, removed obsolete list removal state and corrected event-driven selected-card focus. Earlier focus blocker is resolved at Developer-check level under the new contract; independent QA/PO/APK/device remain paused.

Developer targeted compile/unit results: **29 tests, 0 failures/errors** (ArchiveMyListActivityTest14, ArchiveDetailsFavoritesTest7, ArchiveCardImagesTest3, ArchiveThumbnailCardsTest2, ArchiveCardImageActivitiesTest3). XML checked under `app/build/test-results/testDebugUnitTest/`; diff check passed. Strict tests require exact selected-card identity/focus after recreation/Details return and cover asynchronous loads, touch/user interaction, failed-focus pending retention, removed-selection fallback and compact/tablet/TV poster-only layout. Old Remove-button assertions were replaced to match explicitly changed UI, not relaxed to arbitrary focus. Source issue: provisional pre-attachment touch-mode check and one-shot layout attempt could leave pending restoration unresolved or clear it without successful focus; new attachment/layout/window events retain pending until correct holder takes focus. No physical device/native/network test, independent QA/PO, APK, commit or push.

Developer command: `gradlew.bat --offline :app:compileDebugKotlin :app:testDebugUnitTest --tests 'com.yourname.app.ui.archive.ArchiveMyListActivityTest' --tests 'com.yourname.app.ui.archive.ArchiveThumbnailCardsTest' --tests 'com.yourname.app.ui.archive.ArchiveCardImagesTest' --tests 'com.yourname.app.ui.archive.ArchiveCardImageActivitiesTest' --tests 'com.yourname.app.ui.archive.ArchiveDetailsFavoritesTest'`. BUILD SUCCESSFUL on first scoped run. Synchronous fixture captured `attached=false, touch=true` during loading, confirming the premature input-mode decision; strict final selected-poster focus assertions passed.

- LIST-01: Poster-only cards, immediate artwork fallback; title remains accessible through content description only. No per-card visible name or remove/open button. Compact/tablet/TV grid adapts without clipping. *(2026-11-02: superseded by CATALOG-TV-003 — `item_archive_my_list.xml:3` and `ArchiveMyListAdapter.kt:37` render a visible title below the poster; see `## LOCAL GATE — QA-007`.)*
- LIST-02: Card opens correct Details once; removal via Details updates list on return without losing progress; empty/error/Retry preserved.
- LIST-03: Exact selected identifier and focus restored after Details return/recreation, including delayed data/holder attachment. Restore is pending until successful, lifecycle/generation guarded. Removed selection falls back deterministically or Back when empty.
- LIST-04: Touch mode/user interaction is not overridden by delayed focus restoration; callbacks do not leak/retry indefinitely. Existing artwork lifecycle guards retained.
- LIST-05: Replace obsolete Remove-action assertions with strict selected-poster ID/focus assertions matching user requirement; do not relax to any-focus or hide unresolved failures. Targeted compile/unit only, actual physical input/native/device evidence deferred.

## ARTWORK-001 — Artwork on every movie card

2026-10-30 explicit user rule: Archive catalogue, Home and My List movie cards must show small artwork or a fallback when unavailable. Home demo art and Continue thumbnails existed; Analyst found Archive catalogue static-only and My List text-only. Developer completed those gaps using existing bounded thumbnail loader plus shared `ArchiveCardImages` holder helper. Catalogue/MyList adapter, Activity lifecycle and card layouts updated; action targets and destinations preserved. Known Favorites recreation-focus failure remains separately open; no focus PASS claim or speculative correction. Tester/PO/APK/device/live probes paused.

Developer command: `gradlew.bat --offline :app:compileDebugKotlin :app:testDebugUnitTest --tests 'com.yourname.app.ui.archive.ArchiveCardImagesTest' --tests 'com.yourname.app.ui.archive.ArchiveThumbnailCardsTest' --tests 'com.yourname.app.ui.archive.ArchiveCardImageActivitiesTest'`: BUILD SUCCESSFUL, **8 tests, 0 failures/errors** (3 helper, 2 layout/action, 3 Activity). `git diff --check` passed. Fake images only; live/redirect/physical behavior NOT RUN. Known failing focus class excluded, its strict assertion retained; overall Favorites acceptance remains BLOCKED. QA rounds 0; PO deferred; no APK/commit/push.

- ART-01: Every film card in these three surfaces has an image area; Archive IDs derive trusted thumbnails, immediate placeholder on absent/failed/redirected image.
- ART-02: Attached/visible holder loading with rebind/detach/recycle/stop/hidden cancellation and ID checks; existing network/decode/cache limits retained.
- ART-03: Catalogue/My List still open Details; My List Remove remains distinct; Continue still directly resumes playback. Image is not an extra focus target.
- ART-04: Focused fake-loader adapter/layout checks plus compilation; actual rendering/network/physical input and known recreation-focus failure remain unverified/open.

## FAVORITES-001 — Archive Favorites / My List

2026-10-30: User selected save/open/remove. Analyst `/root/archive_resume_analyst` inspected existing Room favorite field; Developer `/root/archive_resume_developer` verified feasibility and implemented store/DAO, metadata-independent Details toggle, new MyList Activity/adapter/layouts, four Home entries and non-exported manifest registration. Prior uncommitted resume/thumbnail work preserved; no schema/dependency changes. **BLOCKED: one strict recreation-focus test remains failing.** Tester/PO/APK/device work paused.

Developer initial command: `gradlew.bat --offline :app:compileDebugKotlin :app:testDebugUnitTest` scoped with `--tests` to ArchiveProgressStoreTest, ArchiveProgressDaoTest, ArchiveDetailsActivityTest, ArchiveDetailsFavoritesTest, ArchiveMyListActivityTest, ArchiveMyListHomeTest, ArchiveContinueHomeTest and CatalogActivitiesTest. Compile PASS, **56/57 tests PASS**. Final affected command: `gradlew.bat --offline :app:compileDebugKotlin :app:testDebugUnitTest --tests 'com.yourname.app.ui.archive.ArchiveMyListActivityTest'`: compile PASS, **6/7 tests PASS**. Same strict failure reproduced by focused diagnostics; successful initial checks were not broadly rerun.

Unresolved `ArchiveMyListActivityTest.kt:145`: after recreation, second-row Remove should regain focus; Back retains focus. Saved identity/Remove flag correct; lifecycle RESUMED/non-touch and restoration pending. Cause unproven; early touch-mode check before attachment is a hypothesis. Traversal/frame diagnostics did not resolve it; speculative pre-draw production experiment reverted. Assertion remains strict. Further blind correction stopped; do not mark FAV-05 or the full increment PASS. No independent QA rounds/PO/APK/device/network probe or commit/push. Actual disk reopening/process restart and physical inputs remain unverified. *(2026-11-02: the `:145` reference above is obsolete — see `## LOCAL GATE — QA-007` corrections; the Remove-button test now exists only in the staged index.)*

- FAV-01: Valid Archive identifier can be explicitly favorited/unfavorited from Details even when metadata fails or playback unavailable. Invalid identifiers cannot create rows; duplicate input guarded.
- FAV-02: Archive-only favorites persist in existing schema; store serialization preserves position/metadata. Removal changes favorite state only; progress saves retain favorite state. No legacy favorite leakage.
- FAV-03: Listem discoverable on compact/tablet/TV Home, with empty/error/Retry states. Rows open correct Details; removal updates list without deleting progress. Return refreshes list.
- FAV-04: Read/write errors surfaced honestly; lifecycle/cancellation/stale updates cannot show false success or restore removed entries. Pending persistence survives Activity teardown, subject to abrupt process-death limit.
- FAV-05: Home section/grid/focus and Continue direct resume preserved. List thumbnail loading, if used, remains bounded/cancelable; physical TV/touch/process restart and disk reopening deferred.

## RESUME-004 — Thumbnails and direct playback

2026-10-30, user explicitly requested thumbnails and direct resume instead of opening Details. Analyst `/root/archive_resume_analyst` reviewed; Developer `/root/archive_resume_developer` verified feasibility and implemented `ArchiveThumbnailLoader.kt`, artwork/title card+adapter, Home lifecycle integration and direct player intent. This supersedes RESUME-003's Details destination and local-only Home rule: bounded visible-card thumbnail requests are included; metadata/media resolution remains in the player. Tester/PO/APK/device paused.

Developer prechecks: offline compileDebugKotlin PASS. Scoped testDebugUnitTest initially 25/27; two decoder assertions failed under Robolectric legacy graphics. Only the loader test class switched to native graphics; affected `ArchiveThumbnailLoaderTest` rerun 6/6 PASS. Unchanged adapter 2, Home 7 and catalogue 12 tests passed in the initial run: final relevant evidence **27 passing tests across two runs**, not a fresh full-suite result. No production workaround or weakened assertion. Decoder/HTTP/cache/concurrency/cancellation and adapter rebind checks use fixtures, not live service. XML for the latest run contains only the 6 loader tests. No independent QA rounds/PO/APK/device/network probe or commit/push; live images and actual native resume remain unverified. Redirects deliberately fall back to placeholder. `git diff --check` passed.

- HOME-IMAGE-01: Validated identifier derives fixed Archive HTTPS thumbnail endpoint; placeholder for absent/failed images; no arbitrary stored URLs.
- HOME-IMAGE-02: Bounded download bytes, decode pixels, memory cache, concurrency/timeouts; no main-thread network/decode. Recycling/rebinding cannot apply another item's image; stopped/hidden rail cancels requests.
- HOME-IMAGE-03: Card opens identifier-only Archive player with startOver=false and fresh progress read, shared launch guard and restored rail focus.
- HOME-IMAGE-04: Artwork/title card remains accessible as one action, fits bounded rail height and compact/TV input; actual image service/native seek/device behavior deferred.

## RESUME-003 — Home Continue Watching

2026-10-30: Analyst `/root/archive_resume_analyst` reviewed; Developer `/root/archive_resume_developer` verified feasibility and completed the bounded Home rail. Changed DAO query, progress listing/title saving, player title propagation, shared Home layout/strings and Home focus/lifecycle handling; added `ArchiveContinueAdapter.kt` and `item_archive_continue.xml`. Prior resume/Details edits preserved; Tester/PO/APK/device work paused.

Developer executed `gradlew.bat --offline :app:compileDebugKotlin :app:testDebugUnitTest --tests 'com.yourname.app.data.archive.ArchiveProgressStoreTest' --tests 'com.yourname.app.data.archive.ArchiveProgressDaoTest' --tests 'com.yourname.app.ui.archive.ArchivePlayerActivityTest' --tests 'com.yourname.app.ui.catalog.ArchiveContinueHomeTest' --tests 'com.yourname.app.ui.catalog.CatalogActivitiesTest'`: BUILD SUCCESSFUL, **36 tests, 0 failures/errors** (store 8, actual Room DAO 1, player 9, Home rail 6, existing catalogue 12). XML: `app/build/test-results/testDebugUnitTest/`. `git diff --check` passed. No independent QA/PO, device/network, APK, commit or push. Offline rows are saved history, not proof of current availability. Process death, disk reopening and physical input/native playback remain unverified.

- HOME-RESUME-01: Bounded deterministic title/id list of positive Archive progress only; no schema/timestamp/recency claim. Completed zero-progress items disappear on refresh.
- HOME-RESUME-02: Resolved title saved with progress; older identifier-only rows remain usable. Metadata/favorites and legacy history preserved.
- HOME-RESUME-03: Home performs local reads only; item opens correct Archive Details with launch guard. Current availability is checked by Details, not inferred from saved history.
- HOME-RESUME-04: Rail visible only on Home with entries; refresh on return respects queued saves, lifecycle, generation and current focus. Existing category grid/scroll/selection/navigation retained.
- HOME-RESUME-05: Bounded rail height, compact/tablet/TV touch and D-pad traversal/return focus. Actual device/native playback verification deferred.

## RESUME-002 — Visible Continue / Start over actions

2026-10-30, source complete; builds on uncommitted RESUME-001. Analyst `/root/archive_resume_analyst` reviewed the bounded extension; Developer `/root/archive_resume_developer` verified feasibility and implemented Details loading/actions/refresh, one-shot player intent, stacked layout and Turkish labels. Added `ArchiveDetailsActivityTest.kt` and expanded player tests. Tester/PO, device work and APK generation remain paused.

Developer command: `gradlew.bat --offline :app:compileDebugKotlin :app:testDebugUnitTest --tests 'com.yourname.app.ui.archive.ArchiveDetailsActivityTest' --tests 'com.yourname.app.ui.archive.ArchivePlayerActivityTest' --tests 'com.yourname.app.data.archive.ArchiveProgressStoreTest'` BUILD SUCCESSFUL; **19 tests, 0 failures/errors** (Details 5, player 9, store 5). Local fixtures cover action states/intents/launch guard/refresh and pending restart recreation; they do not prove actual media seeking, physical inputs or database reopening. Independent QA rounds: 0; PO deferred; no APK/commit/push.

- RESUME-UI-01: Available item with no positive progress shows Oynat only; positive progress shows Devam et and Baştan başlat. Unavailable/loading/error states do not expose stale playback actions.
- RESUME-UI-02: Returning from the player refreshes progress/actions; asynchronous updates cannot overwrite a later details load or re-enable buttons during launch.
- RESUME-UI-03: Continue loads saved progress. Start over begins at zero once on the intentional fresh launch, preserving previous durable progress if resolution fails before playback.
- RESUME-UI-04: Start-over extra does not reset later Retry, background return or recreated playback; pending initial zero survives recreation before READY.
- RESUME-UI-05: Both actions share a rapid-launch guard; D-pad and touch can reach them at compact/TV widths without clipping. Actual native seek and device interaction remain deferred.

## RESUME-001 — Archive persistent playback progress

User-selected increment, 2026-10-30; baseline `e23e682`. Analyst `/root/archive_resume_analyst` inspected the current player and existing Room v1 history. Developer `/root/archive_resume_developer` confirmed feasibility and implemented `data/archive/ArchiveProgressStore.kt`, player integration and focused store/activity tests. No Home shelf, favorites, schema or dependency changes. Tester/PO, device work and APK generation remain paused.

Developer prechecks: `gradlew.bat --offline :app:compileDebugKotlin :app:testDebugUnitTest --tests 'com.yourname.app.data.archive.ArchiveProgressStoreTest' --tests 'com.yourname.app.ui.archive.ArchivePlayerActivityTest'` BUILD SUCCESSFUL: 12 tests, 0 failures/errors (5 store, 7 activity); result XML under `app/build/test-results/testDebugUnitTest/`. Tests cover in-memory DAO ordering/isolation/metadata/error/bounds and player fixture lifecycle/control behavior; they do not prove disk reopening or native decoding. Independent QA rounds: 0; PO deferred. No new APK. Abrupt process death preserves the last completed database sample; queued writes are not guaranteed on immediate termination.

Deferred independent/runtime acceptance checklist:

- RESUME-01: Leave and reopen the same Archive identifier; resume its saved position after fresh metadata/stream resolution.
- RESUME-02: Different identifiers have separate progress; Archive keys do not overwrite legacy history or favorite metadata.
- RESUME-03: Periodic saves, pause/background, configuration recreation and process recreation preserve valid progress. Writes already queued before Activity destruction are not canceled with its lifecycle.
- RESUME-04: Missing/invalid progress starts safely; completed playback restarts from zero; positions beyond a known duration do not trap playback at the end.
- RESUME-05: Failed resolution, pre-ready playback failure, Retry and stale callbacks do not erase or regress saved progress; storage failures do not prevent playback.
- RESUME-06: Existing TV D-pad/touch controls, FIT/ZOOM and Back remain usable. Live-device and native-decoding claims require later authorized runtime evidence.

## Current user direction

**Latest instruction supersedes historical entries:** Tester/PO and new APK generation are paused again. QA006 finished PASS for its executed seek/media-failure/Retry/audio-telemetry checks; final PO reassessment and the last TV emulator cleanup were not completed before interruption. Use [CURRENT_STATE.md](CURRENT_STATE.md) as the short operational entry point. Later references to "in progress" or APK authorization below describe historical stages, not permission to resume now.

- On 2026-10-30 the user resumed Tester/PO and defect correction. Independent QA-003 forced-rerun compilation, 40/40 tests and lint (0 errors/38 warnings) now PASS. PO `/root/resumed_acceptance_po` ACCEPTED the local gate but returned BLOCKED for full product acceptance because mandatory current-source device/network/native-playback behavior remains unverified. There were 3 fresh QA sessions (one environment-blocked, one failed, one local PASS), 1 Developer correction, and 1 PO review. Earlier deferred statuses below are historical.
- Development may continue within the user's requested scope. Keep this record current after each change so later QA can cover the complete accumulated diff.
- Feasible compilation, unit tests and lint are authorized again; use the existing wrapper/tasks and record exact evidence. APK-producing assembly/packaging/install and connected checks remain excluded while APK generation is suspended. Source/fixture checks must not be represented as actual decoding or device input tests. User manual observation on 2026-10-30: opening a film on TV shows a wide video with black bars at its edges. Device/API/artifact revision and media aspect ratio were not recorded; this is not full NAV/Archive acceptance evidence.
- User explicitly approved current debug APK generation and deployment to the existing TV emulator on 2026-10-30 to finish runtime validation. This authorizes necessary rebuilds in this validation/correction task; it is not publication or general release authorization. Historical APK suspension below applied before this approval.
- QA005 completed PASS for executed TV/phone/tablet/rotation/offline-retry criteria on verified APK `278758F1A29892E3CA538E28B3D2D153251A5188C508B34BDBB9A2BF2975C666`; prior focus finding was a timing confound, no focus patch made. Both owned no-audio AVD sessions were closed after settings restoration. PO still BLOCKED full acceptance for remaining media failure/retry and audio/physical-device evidence. Fresh QA006 is checking the feasible media/remote-seek/audio-path gaps on a new read-only TV session with normal audio enabled.
- This records the user's session-specific override; it does not replace AGENTS.md or .codex/WORKFLOW.md. When the user resumes QA, use a fresh Tester for each correction round and separate PO acceptance after QA.

## Recorded baseline

- First local commit: `20110e64d9955125e1ce98e88a0c24ca266c1624` (`20110e6`).
- Subject: `feat: initialize FilmHub catalog and Archive integration`.
- It contains CATALOG-001, NAV-001 and ARCHIVE-001. It is a source checkpoint, not a verified build or release.
- The commit was local only; no push was performed. This documentation update is subsequent to that commit.
- Product scope: Android phone, tablet and TV. Current online source support is Internet Archive Feature Films; series/season discovery and arbitrary website compatibility are not implemented.

## Completed work and evidence boundaries

| Work item | Implemented scope | Evidence already recorded | Still unverified |
| --- | --- | --- | --- |
| Structure / BUILD-001 | Kotlin package-path alignment, Gradle wrapper and initial Android build scaffold | Historical build/lint evidence | Current checkout must be checked again when authorized |
| TEST-001 | Pure HTML parsing seam and 11 deterministic parser tests | Historical parser test execution | Current regression result |
| CATALOG-001 | Offline 12-item film/series catalogue, details by stable ID, adaptive layouts and legacy URL entry | Historical 28/28 unit tests, build success, lint 0 errors / 36 warnings; independent QA and PO acceptance for that bounded prototype | Device rendering/input and actual playback were not validated; results predate NAV/Archive |
| NAV-001 | Home/Movies/Series sections (12/6/6), bottom navigation/rail/TV menu, per-section focus and scroll restoration | Developer static inspection and file-preservation records only | Compilation, navigation, restoration, input, device layouts; QA rounds: 0, PO: deferred |
| ARCHIVE-SOURCE-001 | Read-only provider feasibility research, before app integration existed | Independent Tester observed search/metadata HTTP 200 and a bounded MP4 request returning 302 then 206 with 1,024 bytes | No Android decoding/playback was tested; this does not validate ARCHIVE-001 |
| ARCHIVE-001 | Manual Archive URL recognition, canonical source persistence, real paginated catalogue/details, fresh MP4 resolution and isolated Media3 playback UI | Developer static inspection and file-preservation records only | Compilation, API integration, playback/seek/errors/lifecycle and phone/tablet/TV behavior; QA rounds: 0, PO: deferred |
| SOURCE-HOME-001 | Direct Archive add/open action in shared Home header, compatible canonical source store, source return-focus state and rapid-launch guard | Analyst design and Developer feasibility/implementation; root static diff review; 64 protected app/config originals and this turn's existing APK hash unchanged | Compilation, single-tap/D-pad interaction, short-screen/large-font geometry, Back/recreation and regression checks; QA rounds: 0, PO: deferred |
| SEARCH-001 | Explicit Archive title-phrase search/Clear, separate draft/applied query, query-bound pagination/state, cancellation generation and shared cooldown | Analyst design, Developer feasibility/implementation; source/diff/XML/whitespace review only | Compilation, provider phrase semantics, physical/IME keys, touch/D-pad/layout and recreation/request races; QA rounds: 0, PO: deferred |
| FULLSCREEN-001 | Full-window Archive video with inset-safe overlay controls, immersive player window, optional FIT/ZOOM toggle, crop notice and saved mode | User reported TV edge bars; Analyst/Developer reviewed actual code/cached APIs; source/diff/XML/whitespace inspection only | Compilation, video aspect/crop, TV input/focus, immersive transitions, Retry and recreation; QA rounds: 0, PO: deferred |

The historical provider report described a missing integration. ARCHIVE-001 subsequently added its source implementation; the old integration blocker is historical, while runtime verification remains outstanding. A catalogue record without playable files is an observed provider-data case that the implementation must handle.

Current tests under `app/src/test/java/com/yourname/app/`: `ContentScraperTest.kt` (11), `LocalDemoCatalogRepositoryTest.kt` (5), `CatalogActivitiesTest.kt` (12, including updated strict two-header D-pad coverage), plus `ArchiveSourceStoreTest.kt` (4), `ArchiveRepositorySearchTest.kt` (5) and `ArchivePlayerActivityTest.kt` (3). Total: 40. The 12 new tests cover source URL/preferences, bounded/escaped request construction and failed-state/no-network player UI fixtures; they do not execute provider responses, native decoding, actual video crop or active-playback controller timing. No instrumented test suite is present.

## Deferred scenarios

The rows below describe the accumulated acceptance targets, not observed passes. Initially all were NOT RUN; the resumed QA result record will identify checks actually executed and those still blocked. Prefer deterministic fixtures for failure/data cases; record bounded live checks separately from application validation.

| ID / priority | Input or steps | Expected outcome |
| --- | --- | --- |
| BUILD-01 / P0 | Discover current wrapper tasks; select relevant compilation, unit-test and lint tasks after authorization | Current source/resources compile; exact commands and results are recorded. Do not select assembly, packaging, installation or connected tests while APK generation remains suspended |
| NAV-01 / P1 | Open Home, Movies, Series; focus a menu item without activation; press OK/click; repeat active target | 12/6/6 correct demo records; focus alone does not switch; active-target repeat does not reset state |
| NAV-02 / P1 | Scroll/select in each section; open details and return; category Back; rapid section changes; recreate at same and changed widths | Return to originating section; category Back goes Home; per-section logical selection/focus/scroll restored appropriately; stale callbacks do not overwrite another section |
| UI-01 / P1 | Phone compact, tablet w600dp, TV mode including wide TV; touch and D-pad/OK | Correct bottom/rail/TV navigation, reachable controls, distinct focus/selection, usable safe areas; wide TV keeps TV resources |
| SRC-01 / P0 | Enter `https://archive.org/details/feature_films`, `https://archive.org/`, `archive.org`, `www.archive.org/details/feature_films` in Home -> URL ile oynat | Supported source opens real Archive catalogue; only canonical HTTPS source is remembered and prefills a fresh URL screen |
| SRC-02 / P1 | Archive URL with userinfo, nondefault port, unsupported path, query or fragment; lookalike host such as `archive.org.example.invalid`; unrelated site | Invalid Archive forms cannot enter the Archive provider; unrelated sites retain legacy routing; no arbitrary host is used for Archive API requests |
| ARC-01 / P0 | Open source, load additional pages through the fifth page | Real metadata replaces demo content in the Archive screen; 20 records requested per page, at most 100 rows/5 pages; duplicates removed; loading/empty/content/error states are coherent |
| ARC-02 / P1 | Open item and return after paging/scrolling; recreate catalogue; fail a later page and retry | Existing items, selection and position retained; retry does not duplicate cards or discard earlier pages; normal Back does not unnecessarily reload catalogue |
| ARC-03 / P0 | Details fixtures with available MP4, missing/private files, restricted/dark record, wrong collection, absent/malformed optional fields | Accurate metadata; Play offered only for an eligible public MP4; unavailable states understandable; missing optional metadata does not crash |
| ARC-04 / P1 | Malformed JSON, oversized body, timeout, connection loss, 403/404/429 and Retry-After; navigate away during request | Bounded requests, useful localized errors, manual retry/cooldown, no endless retry or stale UI update after cancellation |
| PLAY-01 / P0 | Eligible item -> Play -> wait for actual video/audio; pause/resume and seek | Fresh metadata resolves encoded HTTPS MP4 URL; real native decoding, sound and seeking work; playing status follows actual player events |
| PLAY-02 / P1 | Rapid Play taps; app background/foreground; rotate/recreate; Back Player -> Details -> catalogue | No duplicate player launch or hidden audio; player releases resources; position/play intent restored where intended; navigation state retained |
| PLAY-03 / P1 | Media HTTP error, unavailable file, unsupported codec, network loss and timeout; Retry | Correct error state and usable manual retry; no false playing indicator; a valid MP4 container is not treated as proof of codec support |
| LEGACY-01 / P1 | Start legacy URL resolution, then submit another URL or switch to Archive | Prior scrape/resolver callbacks cannot start stale playback behind the new flow; existing legacy entry and player behavior remain available |
| REG-01 / P1 | Run existing parser/repository/activity tests; inspect manifest/navigation and affected legacy player/PiP/Room boundaries | No regression in existing contracts; any pre-existing unsupported-site behavior is distinguished from a newly introduced defect |
| HOME-SRC-01 / P0 | Fresh Home with no saved source; activate Archive action with a single tap or D-pad/OK | Source action is visible alongside legacy URL entry; first tap opens without requiring a second tap to gain focus; stores only the canonical supported source and opens the existing Archive catalogue directly |
| HOME-SRC-02 / P1 | Existing `archive_source/last_source` saved by the manual URL flow; save from Home then open a fresh manual URL screen | Existing preference remains compatible; Home displays saved-state label; fresh URL input prefills the canonical source |
| HOME-SRC-03 / P1 | Stored source absent, unsupported/malformed, supported noncanonical form or wrong preference value type | Absent/invalid values show add state without crash or automatic writes; supported forms read as canonical; stored input never supplies an arbitrary network destination |
| HOME-SRC-04 / P1 | Activate source from each demo section; Back; recreate Home while Archive is in front; rapid activation before pending layout completes | No duplicate Archive screen; active section and grid state retained; logical source return target recorded for touch and visible source focus restored for D-pad; obsolete render work does not steal focus |
| HOME-SRC-05 / P1 | Return from manual URL flow after saving; resume Home offline | Only source label/accessibility and launch availability update; no Home network request, automatic navigation, grid refresh or focus reset |
| HOME-SRC-06 / P1 | Compact/short phone, tablet, TV and wide TV; larger fonts; empty demo list | Both action labels fit or wrap legibly, targets remain at least 48dp with visible keyboard/D-pad focus, grid stays usable; source and legacy entry remain reachable when demo data is empty |
| SEARCH-01 / P0 | Type a film title, submit by Search button or keyboard Search/Enter; type without submitting | Only explicit submission changes results; search targets Archive film titles as a phrase within existing collection/media/license filters; draft text does not relabel the active results |
| SEARCH-02 / P0 | Search A, rapidly submit B or Clear while A is pending; page results | Prior request is cancelled/invalidated; late responses cannot mix queries; new query starts at page 1, deduplicates and retains 20/page and 5-page limits; blank/Clear opens default catalogue |
| SEARCH-03 / P1 | Quotes, backslashes, operators (`OR`, `title:`, `*`, parentheses), whitespace/control characters, Unicode/Turkish title and overlong input | Input is bounded/normalized consistently; user text remains within literal title phrase and cannot replace fixed filters; URL encoding is separate from query escaping; no fuzzy/substring matching guarantee |
| SEARCH-04 / P1 | Type an unsent draft different from applied query; open details/Back; recreate while loading, after paging, after empty results or errors | Draft and applied query remain distinct; matching entries/page/failure/selection/scroll restore together; initial in-flight request restarts for applied query, loaded pages stay retained and More resumes pagination; Back does not reset loaded results |
| SEARCH-05 / P1 | First-page error/empty response; later-page failure/Retry; 429 with Retry-After then submit another query or Clear | Honest query-specific states and reachable Retry; later-page errors retain active results; cooldown is not bypassed by changing query; after expiry explicit Retry can progress |
| SEARCH-06 / P1 | Phone compact/landscape, tablet, TV D-pad/OK and IME; larger font; empty/error screen focus | Input/Search/Clear/Retry remain usable and restore appropriate focus; a single touch activates buttons; keyboard submission works; no per-keystroke network or extra provider/media work |
| FULLSCREEN-01 / P0 | Open an eligible Archive film on TV, phone and tablet; inspect viewport separately from video image aspect ratio | Player surface fills the available window without catalogue gutters/header reserving space; default FIT preserves the whole image, with natural letterboxing permitted |
| FULLSCREEN-02 / P1 | Activate Fill then Preserve ratio; try media with a different aspect ratio from display; recreate/resume | Fill uses aspect-preserving zoom/crop, never stretch; visible crop notice explains the tradeoff; switching back restores FIT; selected mode survives recreation |
| FULLSCREEN-03 / P0 | Wait during active playback; use D-pad/OK, touch and Back to show/operate controls | Normal playback controls/overlays can hide without shrinking video; remote/touch can recover controls, reach resize and exit; no hidden-focus trap or unexpected double launch |
| FULLSCREEN-04 / P1 | Resolving/buffering/pause/end; missing MP4, network/media failure and rate-limit Retry | Progress/status/error and Retry remain accessible over the video surface; error controls are not lost when Media3 controller hides; retry/lifecycle behavior preserved |
| FULLSCREEN-05 / P1 | Background/foreground, focus changes, rotation, Back to Details/catalogue; phone/tablet bars/cutouts | Immersive window behavior stays scoped to player; overlay controls respect safe areas; position/play intent and resize mode restore; ordinary system UI returns outside player |

## Resumed validation result — 2026-10-30

**Overall: BLOCKED for full product acceptance. Local executable gate: PASS.** This was the latest 2026-10-30 result; QA-007 (above) supersedes it for the local gate and leaves full product acceptance BLOCKED. It superseded the historical execution statuses without erasing them.

Independent Tester `/root/resumed_qa_003` ran the existing wrapper with JDK17 and the installed SDK, using scoped normal-Windows access to avoid sandbox cache/SDK restrictions:

```text
gradlew.bat --offline --no-daemon --max-workers=2 -Dorg.gradle.jvmargs=-Xmx2048m --console=plain :app:compileDebugKotlin :app:testDebugUnitTest :app:lintDebug --continue --rerun-tasks
```

- Compilation PASS; **40 tests, 0 failures/errors/skips**; lint **0 errors, 38 warnings**. No lint baseline/suppression or toolchain/dependency change was introduced.
- QA002-01 resolved as an obsolete single-header expectation: a diagnostic proved UP from the right card focuses the new Archive action. Production focus was not changed; the revised test strictly checks Archive/Legacy directions, both intents, duplicate-launch guard, Back/return focus and exact grid reentry.
- QA002-02 fixed with `app:tint` and its XML namespace. The repository URI code was extracted unchanged to an internal helper; 12 focused tests were added.
- A bounded public provider sample returned HTTP200 for fixed-filter `title:"Chaplin"` search (numFound10, 3 documents) and the first metadata request (MP4 listed). This was not a request executed through the Android Activity or proof of native playback.
- Existing host APK hash stayed `400AA07DF249EC37A543254E8E82546FB637E9E6F783F6C3B55E236EB6590EAB`. No APK assembly, installation, connected tests or emulator launch occurred.
- Root read-only device inspection found API35 emulator-5554 in normal UI mode `0x11`, with an installed package whose source revision is unknown. Existing AVDs include `Pixel_8a_API_35` and `Television_720p_API_30`; the TV AVD was not started.

| Backlog area | Actual evidence | Remaining coverage |
| --- | --- | --- |
| BUILD-01 / REG-01 | Fresh compile, all 40 tests and lint PASS | APK/release/instrumented checks excluded; warnings remain |
| NAV / UI / HOME-SRC-01,04,06 | Robolectric demo Activity layout/recreation and strict two-header D-pad route/activation/guard/return | Section-specific state, real touch/keyboard/TV focus and device rendering remain unverified |
| SRC-01,02 / HOME-SRC-02,03,05 | Source classification/canonical preference compatibility, unsafe URLs, wrong types, no-write reads and save invariants PASS in fixtures | Live manual-input prefill/routing and Home resume/no-network behavior are not full device-verified |
| SEARCH-03 / request boundary | Normalization, Unicode/controls, escaped literal query, fixed filters, paging/URI encoding PASS in fixtures; one remote title sample HTTP200 | Activity submit/Clear/IME, response parsing, cancellation races, paging/retry/cooldown and draft/applied restoration (SEARCH-01,02,04,05,06) remain unverified at runtime |
| ARC-01–04 / PLAY-01–03 | Small remote metadata sample only | App-to-provider catalogue/details integration and native audio/video/seek/error/lifecycle remain NOT RUN |
| FULLSCREEN-01,02,04 | TV-qualified Robolectric full-surface/insets geometry, FIT/ZOOM mode/label recreation, local invalid-ID/error control focus/Back PASS | Actual picture crop/letterboxing, media failures and phone/tablet/TV rendering remain NOT RUN |
| FULLSCREEN-03,05 | Static source plus bounded UI fixture observations | Active-playback auto-hide/recovery, physical TV input, immersive transitions and native lifecycle remain NOT RUN |

PO `/root/resumed_acceptance_po` reviewed independent QA evidence: **local gate ACCEPTED; full product BLOCKED**. Next action is authorized current-source runtime/device verification, including the existing TV AVD. The user's earlier APK restriction still prevents preparing/deploying the current test artifact; user authorization is needed before that step. Do not report all backlog scenarios complete based on the local gate.

Detailed local evidence (ignored by Git): `.gradle/resumed-qa003-evidence/report.md`, copied JUnit XML/lint/verification log; `.gradle/resumed-correction1-evidence/report.md` and diagnostics; `.gradle/resumed-qa002-evidence/device-environment-host.txt`; provider sample `.gradle/archive-source001-evidence/qa003-*`. PO decision is preserved here from its actual session report. A fresh clone will not contain these ignored logs.

Live sample history: `sex_madness` had a public MP4 in the earlier probe, while `HisNewJobCharlesChaplin-1915` had no video file. Neither is a guaranteed current fixture. Record actual identifier, metadata and timestamp for any future live observation. License fields are provider metadata, not independently verified rights determinations.

## Evidence locations and stale artifact warning

- Durable implementation details and user manual steps: [PROJECT_STRUCTURE.md](PROJECT_STRUCTURE.md).
- Product reference: [FilmHub_Codex_Blueprint.md](FilmHub_Codex_Blueprint.md).
- Historical local evidence: `.gradle/catalog001-evidence/`, `.gradle/nav001-evidence/`, `.gradle/archive-source001-evidence/QA-001-report.md`, `.gradle/archive001-evidence/developer-handoff.txt`.
- SOURCE-HOME-001 local static records: `.gradle/source-home001-evidence/developer-handoff.txt`, `preservation-scope.json`, `touch-focus-review.txt` and `artifact-comparison.json`. Source implementation touched four existing app files and added one store; test files were unchanged. Root separately updated the two tracking documents.
- FULLSCREEN-001 local static records: `.gradle/fullscreen001-evidence/` contains three before snapshots and `static-preservation.txt`. Developer changed only ArchivePlayerActivity/layout/source strings, preserving preexisting strings and lifecycle/release/error helpers; no test or build evidence is implied.
- These `.gradle` records are ignored by Git and may be absent in a fresh clone. Their absence does not turn historical claims into current evidence; retain the scope summaries here and collect fresh execution evidence when authorized.
- The historical CATALOG-001 APK at `app/build/outputs/apk/debug/app-debug.apk` predates NAV/Archive. Its SHA-256 was `E413B8CF3665ACCDDE3600A371F08A9C4D7C03F8A41EFCD090E02A182B7D67C1`. Do not use that artifact to validate newer source.
- Before SOURCE-HOME-001 edits, the local APK already had a different SHA-256: `400AA07DF249EC37A543254E8E82546FB637E9E6F783F6C3B55E236EB6590EAB` (recorded in `.gradle/source-home001-evidence/artifact-before.json`); the after hash matches. Its source revision, origin and runtime behavior were not verified; this is not new build evidence from the agents. Always match a future test artifact to its actual source revision.

## How to resume and keep the record useful

1. Wait for the user's instruction to resume the relevant checks/agents. Preserve the separate APK restriction unless explicitly lifted.
2. Capture the then-current commit plus uncommitted diff, available environment and exact scope. Include all development since this checkpoint, not only the last change.
3. Record authorized preliminary checks. Give a fresh Tester this backlog, original requirements, implementation diff, developer handoff and actual evidence. After each correction, use another fresh Tester; follow the three-failure checkpoint in the workflow.
4. Give PO the independent QA evidence and remaining untested scenarios only after QA passes and PO work is authorized. Do not interpret developer completion or user manual testing as independent QA/PO acceptance.
5. For each result record: scenario ID, source commit/diff, device/API/form factor, exact input/steps or command, expected vs observed result, PASS/FAILED/NOT RUN/BLOCKED, evidence path, defect owner and correction round. Record missing environment separately from work deliberately deferred by the user.
6. After each future development task, append its scope, affected paths, acceptance scenarios and known risks below; update this backlog even while QA is deferred. Do not overwrite historical results with newer assumptions.

## Runtime follow-up after APK approval — QA-004

Actual fresh Tester `/root/runtime_qa_004` exercised the installed current APK on API30 TV mode, with screenshots/XML in `.gradle/runtime-qa004-evidence/` and `report.md`.

- Live Home → Archive, title search `Chaplin` (10 results), Clear (20 first-page records), More (40 records), real Details and source URL prefill passed in the bounded run.
- `Sex Madness` showed moving native MP4 frames, playing/paused state and duration51:58; touch seek moved01:13→26:23, resume continued. This proves a bounded emulator video path; audible output was not checked.
- Full-window FIT and ZOOM/crop passed via touch injection, with the label returning to Preserve ratio. Controller auto-hide and remote OK recovery were observed. These do not prove remote access to the crop toggle.
- Player → same Details → same40-row catalogue → Home and a bounded Home/background/package foreground return passed. No rotation or async failure-race test was performed.
- QA004-01 reported P1: after controls hide, OK shows them but UP/RIGHT leaves surface focus and cannot reach top resize/Back via D-pad. `dpad-up.png`, `dpad-focus.xml`, `dpad-right.xml` preserved. Root noted XML contains only the surface while screenshot shows controls; UIAutomator idle time may outlast the5s timeout. Developer must independently confirm stable/paused actual focus before modifying production.
- Real phone/tablet rendering, physical hardware/remote, audible audio, rotation and injected network/media failure/retry cases remain NOT RUN. No app crash was reported in successful samples.

Current product acceptance remains pending the focus investigation and fresh QA/PO review. Do not overwrite this round with a PASS just because touch worked.

**Subsequent independent Developer diagnosis:** `/root/runtime_focus_developer` made no source/test edits. Stable paused XML showed native play/pause focus and UP→Resize. Normal playing wait7s→CENTER→UP→CENTER activated ZOOM, a repeat restored FIT, LEFT→CENTER activated header Back. Delayed playing UIAutomator XML independently reproduced the old surface-only snapshot because the5s timeout elapsed. Cached Media3 already transfers focus on show. Evidence `.gradle/runtime-correction2-evidence/report.md`, immediate screenshots and stable paused XML. QA004's P1 is therefore disputed pending NEW Tester QA005; no redundant focus patch was introduced.

**Fresh QA005 TV recheck:** `/root/runtime_qa_005` independently used immediate captures, activated ZOOM/FIT by remote after auto-hide and activated header Back, returning to Details and then the retained catalogue search/results. Pause state was observed; its seek attempt was inconclusive and is not counted as a new PASS. The prior P1 was NOT REPRODUCED and is resolved as a timing-confounded observation on this tested artifact. Existing QA004 touch-seek evidence remains separately scoped. Root then shut down only its owned read-only TV instance and prepared read-only API35 `Pixel_8a_API_35` on5558. Install/installed SHA match the exact same artifact; QA005 phone/tablet phase is in progress.

**QA005 phone/tablet completion:** The same artifact on API35 passed Movies/Series filters, Details→Back retaining filter, canonical URL prefill, live Archive `Chaplin` search10/Clear20, moving native video and touch FIT/ZOOM. Portrait→landscape briefly reloaded, then showed moving video at1:10 versus0:49 before rotation (not reset to start). Tablet override1600×2560@320 (~800dp) showed a navigation rail and4 columns in demo/Archive. An actual offline test (no active default network) showed timeout/network messages and Retry; after network restoration, Retry loaded20 records. Wi-Fi/data/airplane/rotation/display settings were restored; root independently checked1080×2400@420, airplane0, auto-rotation1 and closed its own read-only5558 session. No app data was wiped.

QA005 verdict: PASS for executed emulator criteria; physical hardware and audible output remain untested; its TV seek attempt is NOT VERIFIED. `.gradle/runtime-qa005-evidence/report.md` records exact scopes. Fresh PO `/root/runtime_acceptance_po` acknowledged these successful paths but returned full acceptance BLOCKED for media playback failure/retry, audio and physical-device gaps. Additional QA006 will attempt remaining feasible runtime gaps before the final summary; do not call all scenarios complete.

## Subsequent change log

| Date | Item | Changes | Validation status |
| --- | --- | --- | --- |
| 2026-10-27 | Deferred-validation record | Added this backlog and a discoverability link in PROJECT_STRUCTURE.md; recorded baseline `20110e6` | Documentation only; no tests/build/lint/network/device run, no Tester/PO session and no APK generation |
| 2026-10-27 | SOURCE-HOME-001 | User selected direct source access from Home. Analyst `/root/blueprint_analyst` proposed the design; Developer `/root/catalog_developer` reviewed feasibility and implemented the shared-header/store change in five app files. Static review led to avoiding touch-mode focusability and using current logical focus tokens. Added HOME-SRC-01 through HOME-SRC-06 for later verification | Source complete; execution NOT RUN; QA rounds: 0; PO: deferred; no new APK/commit/push |
| 2026-10-30 | SEARCH-001 | User selected Archive catalogue search. Analyst `/root/archive_search_analyst` analyzed scope; Developer `/root/archive_search_developer` reviewed feasibility and implemented four app files. Root recorded SEARCH-01 through SEARCH-06 and requested physical Enter handling during static source review. Official Archive Advanced Search/Lucene syntax documentation consulted; no live query/media probe | Source implemented; execution NOT RUN; QA rounds: 0; PO: deferred; no new tests/build/lint/device/APK/commit/push |
| 2026-10-30 | FULLSCREEN-001 | User reported TV edge black bars; Analyst `/root/fullscreen_analyst` distinguished possible natural letterboxing from avoidable player frame. Developer `/root/fullscreen_developer` reviewed feasibility and implemented full-window Archive surface, optional FIT/ZOOM, crop notice, saved mode and overlay focus/insets in three app files. Root recorded FULLSCREEN-01 through FULLSCREEN-05 | Source implemented; execution NOT RUN; reported bars' precise cause remains unverified; QA rounds: 0; PO: deferred; no test/build/lint/device/APK/commit/push |
| 2026-10-30 | RESUMED-QA / QA-001 | Fresh `/root/resumed_qa_001` reported sandbox/cache/SDK access blockers; compile/tests/lint NOT RUN. Root retried existing wrapper task discovery with scoped host access, JDK17 and existing SDK | QA-001 environment BLOCKED; root `:app:tasks --all` succeeded offline in 12s, log `.gradle/resumed-qa001-evidence/tasks-host.txt`; no APK |
| 2026-10-30 | RESUMED-QA / QA-002 | Fresh `/root/resumed_qa_002` executed current compilation, unit tests and lint using normal Windows SDK/cache access | FAIL: compileDebugKotlin PASS; testDebugUnitTest 27/28 PASS, one D-pad Legacy-focus expectation failed (actual target/root cause not yet established); lintDebug 1 error/38 warnings (`UseAppTint`). Preserved report/XML/logs under `.gradle/resumed-qa002-evidence/`. Read-only adb found emulator-5554; no current-source device test or new APK |
| 2026-10-30 | RESUMED-QA / correction 1 | `/root/qa_fixes_developer` confirmed actual UP focus is Archive, matching new header geometry. Replaced obsolete single-header test with strict two-action route/activation/return; fixed app:tint; extracted unchanged searchUri builder; added 12 focused tests. Initial new fixture incorrectly expected Back focus after local invalid-ID Retry; diagnostic proved visible PlayerView focus and the test now asserts it plus physical Back exit | Developer pretests PASS: compile + 40/40 tests + lint 0 errors/38 warnings. No production focus/player change or weakened either/or assertion. Evidence `.gradle/resumed-correction1-evidence/report.md`; APK unchanged. Independent QA still pending |
| 2026-10-30 | RESUMED-QA / QA-003 | Fresh `/root/resumed_qa_003` independently forced rerun, reviewed concrete assertions, and executed bounded provider search/metadata samples | LOCAL PASS: compile +40/40 tests +lint0 errors/38 warnings; remote samples HTTP200. PRODUCT runtime BLOCKED/NOT RUN; APK unchanged. Report `.gradle/resumed-qa003-evidence/report.md` |
| 2026-10-30 | RESUMED-QA / PO | Actual `/root/resumed_acceptance_po` reviewed original scope and QA-003 evidence | Local gate ACCEPTED; full product BLOCKED for mandatory current-source device/native playback/network/input evidence. Next: user authorization for current APK and TV runtime tests; no APK generated |
| 2026-10-30 | RESUMED-QA / QA-004 setup | User approved current debug APK and TV deployment. Root assembled offline in15s and installed to existing API30 TV read-only session; installed hash matches current278758F1... artifact. Fresh `/root/runtime_qa_004` started | Runtime checks in progress. Initial emulator SDK lookup failure resolved with process-only SDK root pointing to existing TV image; no config/image/data modification |
| 2026-10-30 | RESUMED-QA / QA-004 runtime | Actual `/root/runtime_qa_004` ran bounded live catalogue/search/details/native video/touch seek/crop/state/back tests on verified TV APK | FAIL: reported P1 remote focus cannot enter controls after auto-hide recovery; successful paths and untested cases preserved in runtime report. `/root/runtime_focus_developer` investigates actual focus/timing before edits |
| 2026-10-30 | RESUMED-QA / focus diagnosis | `/root/runtime_focus_developer` independently reproduced stable focus, remote crop toggles and header Back; delayed XML proved timeout confound | No production/test defect reproduced, no edits or rebuild; fresh QA005 required before resolving reported P1 |
| 2026-10-30 | RESUMED-QA / QA-005 TV | Fresh `/root/runtime_qa_005` independently activated remote crop/FIT/header Back after auto-hide; Details/retained catalogue return worked | Prior P1 NOT REPRODUCED, timing confound resolved without source patch; pause observed, seek inconclusive. Phone/tablet phase in progress on verified sameAPK5558 |
| 2026-10-30 | RESUMED-QA / QA-005 final | Same fresh Tester completed API35 phone/tablet/native-video/touch/rotation and actual offline Retry recovery; temporary settings restored | PASS for executed criteria; current-source AVDs closed. Physical hardware/audible audio NOT RUN; TV seek inconclusive. `.gradle/runtime-qa005-evidence/report.md` |
| 2026-10-30 | RESUMED-QA / runtime PO | Actual `/root/runtime_acceptance_po` reviewed QA003/004/005 and timing diagnosis | Full acceptance BLOCKED for media failure/retry and audio/physical evidence. No unsupported production claim |
| 2026-10-30 | RESUMED-QA / QA-006 | Fresh `/root/runtime_qa_006` receives verified sameAPK on new read-only TVAPI30 session (normal audio enabled); targets bounded remote seek and native media failure/Retry, available audio-path evidence | In progress; no new source/build result claimed |
| 2026-10-30 | RESUMED-QA / QA-006 result | Actual Tester confirmed remote seek00:12→00:27→00:22; offline media seek30:11 produced localized error/Retry; connectivity restoration and Retry produced video. AudioTrack and44.1kHz speaker route observed | PASS for executed emulator criteria; no source changes. Human-audible/physical hardware NOT VERIFIED. `.gradle/runtime-qa006-evidence/report.md` |
| 2026-10-30 | Pause and cost-control guidance | User paused Tester/PO/APK again and requested economical Markdown workflow. Compact CURRENT_STATE and evidence-reuse/session/checklist rules added | Documentation only; no specialist invocation, test/build/APK/device actions. Final PO/owned TV cleanup remain pending |
| 2026-11-02 | QA-007 local gate + PO | User explicitly ordered one Tester+PO round and asked for unexecuted checks to be recorded. Fresh Tester ran compile/full unit suite/lint on the uncommitted worktree using a redirected Gradle home; root reproduced the sandbox lock denial and re-verified every count; PO accepted the local gate, required this record, and returned full product BLOCKED for absent runtime evidence | Gate: 209/209 tests, lint 0 errors/41 warnings, tree unchanged. Device/APK/live provider NOT RUN. Docs corrected for the `:145` reference, MYLIST-002 title rule, stale 40-test claim and the on-disk APK hash |
