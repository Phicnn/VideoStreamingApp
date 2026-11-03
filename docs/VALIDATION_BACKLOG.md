# Deferred validation and development handoff

Last updated: 2026-11-03. This combines historical executed evidence and explicitly deferred acceptance checks. The V3 target design is in `FilmHub_V3_Urun_ve_Teknik_Tasarim.md` v0.2; documentation is not execution evidence. Historical gates below apply only to their stated source/artifact and scope.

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
