# ANIME-MULTI-HOP-EXPANSION-001 — Scoped closure

Date: 2026-12-17. Human Project Owner: Berkay. External Technical Director: ChatGPT.

## 1. Decision and authority

**ANIME-MULTI-HOP-EXPANSION-001 — CLOSED WITHIN ACCEPTED BOUNDED MULTI-HOP RELATIONSHIP EXPANSION, PRIMARY ANIME CATALOG INTEGRATION AND TARGETED VALIDATION SCOPE.**

External Technical Director: **APPROVED FOR SCOPED CLOSURE**. Human Project Owner: **Closure authorized** by submitting the documentation-only closure task. PO remains suspended. This session transitioned from completed Codex App device validation to explicitly authorized temporary documentation orchestrator only; WORKFLOW-003 and permanent routing are unchanged. No additional agents were invoked.

This closure does not authorize production playback or certify system-wide security, universal franchise coverage, hard socket cancellation, complete pagination deduplication or unobserved timing scenarios. Next proposed package: **ANIME-EPISODE-ARTWORK-001 — NOT STARTED**, pending separate authorization.

## 2. Historical implementation and validation record

- Developer RED: **2 tests / 2 failures**.
- Final developer class evidence: **28 + 31 + 27 = 86/86 PASS** across class executions; **not one combined 86-test developer execution**.
- Fresh independent combined QA: **86/86 PASS, exit 0**.
- Focused Code Review: **PASS**. Blocking defects: **none reported**. QA correction rounds: **zero**.
- Independent QA's **MH-03/04/13/14/15 numbering mapping remains PARTIAL**. Relevant behavioral evidence was assessed separately; this closure does not upgrade that mapping.
- Targeted device validation: **PASS within observed and accepted scope**, with the individual dispositions in §5.
- The developer/QA/review record above is the historical acceptance record supplied by the Owner's closure instruction; no tests or reviews were rerun in this closure. Device acceptance was checked against the saved raw catalog/relationship/metadata and UI evidence listed below, rather than assuming a historical chain remained live.

## 3. Accepted architecture and actual prior restriction

The previous `resolveComponent()` followed missing continuation targets only through previously loaded records. The previous **`DISCOVERY_DEPTH=1` constant was not the actual enforced mechanism**. Earlier depth-one descriptions are retained as historical statements in §9 and previous package archives; the accepted correction is traversal behavior, not simply changing a constant.

The implementation uses iterative **FIFO BFS**, with each identity queued once and a maximum of **three relationship edges** for an expansion involving support metadata. Loaded members retain their actual depth and cannot reset it. Existing loaded-only grouping behavior is preserved. Exact provider-scoped metadata validation requires the returned raw ID/type, supported serialized **TV/ONA** format and **Complete** relationship evidence. A verified directional root represents the group. Conservative graph rejection, atomic candidate publication, blocked-component veto, adapter ownership and generation checks remain intact.

| Bound | Accepted value and scope |
| --- | --- |
| Relationship depth | 3 edges per candidate expansion attempt |
| Newly discovered members | 4 per candidate expansion attempt |
| Relationship operations | 8 per attempt, **including cache reads** |
| Metadata requests | 4 per attempt |
| Shared Semaphore | 3 for relationship and metadata IO |
| Expansion worker / queued requests | 1 / 10 |
| Aggregate deadline / individual operation timeout | 8 s / 4 s |
| Maximum grouping members | 64 |
| Relationship / metadata cache capacities | 512 / 512 identities per context session |

The operation and member budgets are cumulative within each candidate expansion attempt, **not a global eight-operation catalog budget**. Coroutine deadlines do not guarantee hard socket termination. No new persistent identity, registry change, transport relaxation or unbounded franchise crawl was introduced.

## 4. Recorded live main product gate

Authoritative evidence: `.gradle/amh001-tv-2026-12-17/EVIDENCE.md`, `catalog-page0-records.json`, `live-preflight-result.txt`, `relationship-47083.json`, `relationship-48649.json`, `relationship-50021.json`, `relationship-50896.json`, `relationship-summary.txt`, `relationship-structural-check.txt`, `meta-*.json`, `meta-extra-*.json`, paired PNG/XML captures. Paths in this paragraph are relative to the evidence directory. No fresh network requests were made for closure.

The actual enabled provider was **community.anime.kitsu 0.0.10**, with its fetched manifest's declared **kitsu-anime-airing** catalog. The saved page contains **20 series records**; the exact recorded IDs/titles/formats/releases are transcribed in §8. Within the relevant four-member component, **only kitsu:50021 is present**. Root **kitsu:47083** and support members **kitsu:48649 / kitsu:50896 are absent**.

The saved current continuation graph is **47083 → 48649 → 50021 → 50896**: 47083 declares sequel48649; 48649 declares prequel47083/sequel50021; 50021 declares prequel48649/sequel50896; 50896 declares prequel50021. Relationship data/included counts are **3/3, 3/3, 7/7, 2/2**, with no next links and matching included destination resources. Relevant continuation destinations are TV. Manga adaptations and side_story/other relations were not forced into the continuation component. These recorded pages satisfy the existing Complete structural contract.

From loaded seed **50021**, discovery of **47083** requires **two edges** through **48649**. The graph needs three absent support records and closure over all four endpoints; it fits the accepted bounds. These are graph requirements, not instrumented device request counts. This directly demonstrates discovery beyond the previous restriction, rather than grouping four already-loaded records.

`03-primary-anime.png/.xml` shows **Anime selected in the actual left navigation** and the root-represented card **Kusuriya no Hitorigoto**. `04-root-detail` opens the unified four-member detail, without the technical Sources catalog. The support members are selectors within that detail and do not appear as extra visible catalog cards in observed pages. `34/35` retain the root after ordinary pagination; `36→37→38` and `39→40→41` demonstrate two controlled Home → Anime → correct root-detail cycles.

| Raw returned identity | Selected title / release | Provider rows and first opaque video ID | Device evidence |
| --- | --- | --- | --- |
| kitsu:47083 | Kusuriya no Hitorigoto / 2023-2024 | 24; `kitsu:47083:1`, Maomao | `04-root-detail`, `10-return-root` |
| kitsu:48649 | Kusuriya no Hitorigoto 2nd Season / 2025 | 24; `kitsu:48649:1`, Maomao and Maomao | `07-member2` |
| kitsu:50021 | Kusuriya no Hitorigoto 3rd Season / 2026- | 12; `kitsu:50021:1`, Locusts | `08-member3` |
| kitsu:50896 | Kusuriya no Hitorigoto 3rd Season Part 2 / 2027 | 13; `kitsu:50896:1`, Episode 1 | `09-member4` |

All four returned metadata identities match exactly and declare TV. Actual D-pad member selection changes metadata, release information, artwork and the visible provider episode rows, then restores the verified root. Episode opaque identities are in provider evidence, not printed by the UI. The future fourth member actually returns generic Episode N rows: they were not invented, and their metadata receipt proves neither release nor playable media. No episode activation occurred. Poster rendering is accepted within observed scope; no image transport/pixel-equivalence certification is added.

Evidence handling limitations are preserved: restricted host TLS acquisition failed before HTTP; elevated metadata requests succeeded without TLS bypass. The initially wrong provider helper stopped on an absent catalog. Initial byte-array decoding produced invalid zero relationship-count diagnostics; saved bytes were decoded correctly and the corrected JSON/summary is authoritative. `live-preflight-initial-byte-decoding-diagnostic.txt` is not relationship evidence. None of these host/helper failures is silently relabeled as a product PASS or provider failure.

## 5. Exact device dispositions and limits

| Scenario | Accepted disposition | Preserved scope / limitation |
| --- | --- | --- |
| MH-TV-01 | **PARTIAL** | Natural first-render/regroup transition not captured; Home preview already expanded before the primary screenshot. No exact timing PASS. |
| MH-TV-02 | **PASS** | Main live four-member multi-hop discovery gate in §4. |
| MH-TV-03 | **PASS within observed scope** | Four member metadata/episode identities, artwork, selected focus and root restoration; not exhaustive episode scrolling or media acceptance. |
| MH-TV-04 | **PASS** | ADUI-B1/detail focus smoke: first-render Daha fazla 113×40 px, visible summary/member/episode focus, no invisible stop/trap on tested paths. |
| MH-TV-05 | **PASS within observed scope** | Bounded ordinary pagination, responsive navigation, no extra visible grouped-member card, root preserved. Host's actual skip20 page has 20 entries and zero component members; device offsets were not inferred from screenshots. |
| MH-TV-06 | **PASS within observed scope** | Two controlled root re-entry cycles, correct details, Action filter and All Genres restoration. Earlier cycles correctly reopened selected Chibi Maruko-chan, not falsely claimed as root reopens. No byte-identical viewport assertion. |
| MH-TV-07 | **PASS** | Black Clover root13209 + second member50024, changed real metadata/episodes, root restored; targeted smoke only. |
| MH-TV-08 | **PASS within observed scope** | 12/12 data hashes, registry/signing/firstInstallTime preserved; bounded stability evidence in §6. |

**NOT RUN:** later-page deduplication of an already-discovered support member; deterministic in-flight later-hop cancellation. **Natural regroup timing not directly captured.** All eight device cases are not unconditional PASS. Existing independent JVM evidence is retained, not replaced by screenshot inference. No artificial delay, synthetic metadata or open-ended alternative-candidate crawling was used.

## 6. Exact recorded artifact, clock and integrity

- Build command: `.\gradlew.bat -g .gradle-ci17 --console=plain :app:assembleDebug`. Exit **0**, measured duration **00:00:34.2019971**; Gradle **BUILD SUCCESSFUL in 33s**, 37 actionable tasks: 5 executed / 32 up-to-date. This was the prior device phase, not a closure build.
- Local APK: `app/build/outputs/apk/debug/app-debug.apk`, **16,351,155 B**; SHA-256 **`24B798C388082822C1437F37749CADF6983BD6DA8DB0FDD3FBC7B4B1169AA8A8`**.
- Recorded installed base.apk SHA-256: **`24b798c388082822c1437f37749cadf6983bd6da8db0fdd3fbc7b4b1169aa8a8`**, exactly equal. Prior installation used **install -r**, Success, exit0.
- Package `com.yourname.app`, version1 / 1.0, minSdk24 / targetSdk34. Android Debug signing certificate SHA-256 **`68903065a6d0b7e5dec1a9f56acfe34155d9b2587300ce988695254832da1d1c`**, signature `[7b915f8d]`, preserved. `firstInstallTime=2026-12-03 09:30:16`, preserved; `lastUpdateTime=2026-12-17 16:36:24`.
- Existing device: `emulator-5554` / Television_720p_API_30, AOSP TV x86, API30, 1280×720 / density213. It was initially stopped, then the existing AVD was started without wipe/reset; no replacement or Pixel AVD. Final screenshot `42-final-root.png` shows Kusuriya detail; app was subsequently force-stopped for quiescent hashing while the emulator remained running. No emulator operation in closure.
- Preflight device `2026-12-17 16:36:03 +03`, host `16:36:04.7610379 +03`; final host epoch1797515193, device epoch1797515192, **1 s drift**. Clock-fix script **NOT RUN**, within its 60 s threshold. No clock changes.
- **12/12 hashes identical** at baseline / after install / final, independently compared offline again for closure. Registry preserved. Exact MD5 values below are the same nine preferences and database/WAL/SHM set used in earlier accepted validation; this is not a claim of 12 SHA-256 hashes or schema-aware row counts.
- Bounded redacted logcat **16:36:24–16:47:07**, **5,567 retrieved lines**: **0 FATAL / 0 ANR / 0 SQLite-AtomicFile errors / 0 SecurityException / 0 InflateException / 0 unexpected player Activity starts**. No app E-level lines found for recorded PID2864. System installer/Finsky diagnostics exist; no application defect established. Ring-buffer retrieval is not a lossless whole-session or network trace.

```text
f3338165e303307d27815c7a4656880c  shared_prefs/AwOriginVisitLoggerPrefs.xml
ab08d7c97e2360f5a202e06f3a464414  shared_prefs/WebViewChromiumPrefs.xml
b3cb1dda17cadc3267ec4aa37a957c63  shared_prefs/film_source_registry.xml
0fedc11d87d9d62202c7f61e147f4101  shared_prefs/site_source_registry.xml
7184fd96261cb6c4b35a22830e17b576  shared_prefs/source_health.xml
3191877eacd9e4ed86a65d5106ba20be  shared_prefs/source_registry.xml
af09ed8fc29a8e46de304078b8befa72  shared_prefs/stremio_addons.xml
40db0dc89ca7c102657b8d11c5f093e6  shared_prefs/submitted_url_history.xml
0c4a393d776514e07eb9b850fc66a824  shared_prefs/tmdb_continue_hidden.xml
7e858c4054eb00fcddc653a04e5cd1c6  databases/video_app_database
659618c3e37fbda90d6addec9364bd71  databases/video_app_database-wal
177d5cfca85205adeb26a815a16850cf  databases/video_app_database-shm
```

## 7. Preserved contracts, checkpoint and handoff

Accepted ANIME-DETAIL-UI-001 and ADUI-B1 visibility/focus, B-1 relationship-cache cancellation fix, raw pagination accounting, adapter ownership/generation guards, raw metadata/video identities, artwork loader, transport security, provider scope, Room/user data and shared Movie/Series components remain accepted within their existing boundaries. `PlaybackCandidateProviders.production()` remains **null**. **ANIME-PLAYBACK-001B and STREMIO-005B remain BLOCKED**. SEC dispositions are unchanged: scoped CLOSED01/02/03/04/05/08/10/12/14; PARTIAL06/07/09/11/13/15. No production media authorization or security certification.

Open historical findings remain: **N-1 through N-5**, B-1 test-evidence limitations, historical **W-1**, compact-category `loadManifest` Elvis issue, three obsolete `AnimeEpisodeIdentityTest` fixtures (**FAIL, not PASS**); ADUI unavailable/error/empty device scenarios and phone/tablet NOT RUN, cosmetic ellipsis, API26+ paddingHorizontal/minSdk24, NATIVE resolvedDown artefact and test-comment inconsistency; no episode-thumbnail model or Anime My List; Home artwork observation and historical rail-focus observation remain uninvestigated, not silently fixed. Other unrelated backlog remains unchanged. Earlier depth-one coverage descriptions are historical and superseded only by this accepted bounded traversal.

Closure checkpoint: branch **app/filmhub-new-architecture**, HEAD **3aceff477fcb5232b2429fccd2e57b573f11189e**. Starting porcelain **235** entries. Final porcelain **236** entries: the one additional untracked closure archive; the four edited operational documents were already modified before closure. No stage/commit/push/reset/clean/stash or persistent Git configuration change. Existing source/test/config work is preserved.

Exactly five documents changed: this new archive, `docs/CURRENT_STATE.md`, `docs/CODEX_HANDOFF.md`, `docs/VALIDATION_BACKLOG.md`, `docs/archive/INDEX.md`. Superseded active text was copied to §9 before replacement. Earlier archives, device evidence, Phase1/2 snapshots and PROJECT_STRUCTURE were not edited. No production source, tests, build or workflow configuration edits. Closure performed **zero new tests/builds/installations/ADB/emulator/network operations**, zero additional QA/correction rounds and zero extra agents.

Documentation verification only: protected-file fingerprint over **571 source/test/config files** is identical before/after; final status adds only the new archive entry, with all 235 prior porcelain entries preserved. `git diff --check` for the four existing documents exited 0 (line-ending conversion notices only). CURRENT_STATE remains within 100 lines and VALIDATION_BACKLOG within 200 lines. These are static preservation/document checks, not new Android tests or independent QA.

Device-phase quota: 85% → 74% remaining; closure start **73% remaining**, final observable five-hour quota **99% remaining** (1% used). The tool's window reset timestamp changed from1797515961 to1797533991 during closure; the final reading belongs to the new window, not a same-window usage reduction. No manual reset or credits were used. Plus plan is observable; the Owner's Account2 label, exact serving model slug and requested High reasoning cannot be independently runtime-verified. No credentials/provider allow-lists were inspected or changed. Stop after this documentation-only closure; ANIME-EPISODE-ARTWORK-001 is proposed, not started.

## 8. Exact saved raw catalog page

The following table is transcribed from the saved actual page0 response, not a new provider request. All raw records are `type=series`; no support metadata is inserted in this table.

| Raw ID | Raw title | Format | Release |
| --- | --- | --- | --- |
| kitsu:50021 | Kusuriya no Hitorigoto 3rd Season | TV | 2026- |
| kitsu:12 | One Piece | TV | 1999- |
| kitsu:50024 | Black Clover 2nd Season | TV | 2026- |
| kitsu:210 | Detective Conan | TV | 1996- |
| kitsu:49752 | Ao no Hako 2nd Season | TV | 2026- |
| kitsu:50827 | Koori no Jouheki 2nd Season | TV | 2026- |
| kitsu:48036 | Xian Ni | ONA | 2023- |
| kitsu:43801 | Suponjibobu Anime | ONA | 2020- |
| kitsu:49877 | Seitokai ni mo Ana wa Aru! | TV | 2026- |
| kitsu:50471 | Hotaru no Yomeiri | TV | 2026- |
| kitsu:856 | Crayon Shin-chan | TV | 1992- |
| kitsu:43740 | Holo no Graffiti | ONA | 2019- |
| kitsu:11359 | Touhou Gensou Mangekyou: The Memories of Phantasm | OVA | 2011- |
| kitsu:49892 | Kun Tun Tianxia Zhi Zhang Men Guilai | ONA | 2025- |
| kitsu:50743 | Temppal: Item no Chikara | TV | 2026 |
| kitsu:5443 | Doraemon (2005) | TV | 2005- |
| kitsu:46917 | Tensei Shitara Ken Deshita 2nd Season | TV | 2026- |
| kitsu:49054 | Rock wa Lady no Tashinami Deshite | TV | 2025- |
| kitsu:4445 | Chibi Maruko-chan (1995) | TV | 1995- |
| kitsu:50520 | Doumo, Suki na Hito ni Horegusuri wo Irai sareta Majo desu. | TV | 2026- |

## 9. Superseded active text preserved before replacement

These are historical snapshots, not current restrictions or fresh evidence. In particular the depth-one mechanism description and next-package statuses are superseded by §§1–7.

### 9.1 CURRENT_STATE before this closure

````text
# Current operational state

Updated: 2026-12-17. **ANIME-DETAIL-UI-001 — CLOSED WITHIN ACCEPTED NATIVE ANIME DETAIL PRESENTATION, SUMMARY VISIBILITY, D-PAD NAVIGATION AND TARGETED VALIDATION SCOPE.** External Technical Director approved scoped closure; Human Project Owner Berkay authorized it. Production playback remains BLOCKED.

Workflow: **WORKFLOW-003 remains the active standing engineering/validation policy**; the historical workflow-migration closure (2026-12-10) is unchanged. This is the authorized documentation-only package closure, not a new workflow or authorization for a subsequent package.

Latest evidence/decision: [ANIME-DETAIL-UI-001 archive](archive/ANIME-DETAIL-UI-001-2026-12-17.md), `.gradle/adui001-tv-2026-12-17/EVIDENCE.md` and `.gradle/adui-b1-tv-2026-12-17/EVIDENCE.md`. The Anime detail now structurally matches the Series reference, and on the real device the synopsis shows a visible `Daha fazla` on the first frame (113×40 px) with no invisible D-pad focus stop; ADUI-TV-02 FAIL → PASS and ADUI-TV-04 PARTIAL → PASS on fresh evidence. APK `006C7BCD…C315`, 12/12 data hashes identical, 0 FATAL/0 ANR/0 player starts. Previous: ANIME-SERIES-EXPANSION-001 CLOSED (2026-12-17).

## ANIME-ARTWORK-001 accepted checkpoint (scoped closure 2026-12-17)

- **Accepted:** artwork transport identification (truthful `BESWatch/1.0 (Android)` User-Agent per hop) and documented bounded fanart.tv `bigpreview` selection for exact-origin unsigned conventional image URLs (original 894,340 B > the 524,288 B limit; preview 55,264 B). Original provider URL stays the cache key; models/metadata never rewritten. Only `ArchiveThumbnailLoader.kt` changed.
- **Evidence:** developer **42/42**, final modified test classes **30/30**, independent Codex review **no blocking findings**, independent DSH recovery **8 classes / 42 tests / 0 failures** (exit 0). Historical Codex test attempt **BLOCKED — SDK location not found** (0 tests) preserved as an environment failure.
- **Device (ART-TV-01…05, 5/5 PASS):** `kitsu:50021` card and detail now render poster + background; One Piece/Detective Conan/Black Clover artwork correct; unified Black Clover members `kitsu:13209`/`kitsu:50024` switch poster and metadata correctly (identical backdrop verified as valid provider data); scroll/recycle/Back artwork correct; Movie/Series shared-loader smoke correct. APK `FAAC54DC…63B4`, `install -r` with `firstInstallTime` preserved, 12/12 data hashes identical, logcat 0 FATAL / 0 ANR / 0 player starts. Clock preflight 1.40 s / 1.55 s — clock script not needed.
- **Limits:** no universal artwork reliability claim (records without provider artwork still placeholder, e.g. TMDb episode stills); device evidence is rendering evidence, not HTTP status/size; the Kitsu Java-UA 403 vs truthful-UA 200 remains host-level evidence only; the ART-TV-04 D-pad rail-focus/scroll observation is outside this package.
- **Subsequently authorized and implemented (2026-12-17), not independently accepted:** ANIME-SERIES-EXPANSION-001 — the primary Home/Anime controller now resolves exact relationship destinations through the configured provider and admits them as bounded group members.

## ANIME-SERIES-EXPANSION-001 accepted checkpoint (scoped closure 2026-12-17)

- **Accepted:** bounded relationship expansion for the primary Anime catalog — a verified missing related member is resolved through the configured provider (exact identity, serialized TV/ONA format, `Complete` evidence) and admitted as a group member; the representative is the verified main-series root; limits are 4 discovered members, depth 1, 8 relationship operations, 4 metadata requests, shared `Semaphore(3)`, 1 worker + 10 queued, 8 s deadline, 4 s per request, 512-id caches; failure/incompleteness keeps the original standalone cards; no persistence.
- **Historical quality record (not rewritten):** developer **102/102**; first independent QA **102/102** but **CHANGES REQUIRED** on B-1; B-1 RED **5 failures**; correction developer **57/57**; B-1 independent QA **57/57**; ASE-13 independently reassessed **PASS**; focused Codex review **APPROVE FOR TARGETED DEVICE VALIDATION**.
- **Essential device gate PASS:** live `kitsu-anime-airing` (20 entries) contained `kitsu:50024` and **no `kitsu:13209`**; on the primary left-navigation Anime screen card 3 showed "Black Clover 2nd Season" at 3,485 ms and the root "Black Clover" at ≈4,200 ms — derived expansion, not grouping of loaded records, with no Sources or technical catalog. Unified detail exposes `Black Clover · 2017-2021` and `Black Clover 2nd Season · 2026-` with genuine metadata, artwork and episode lists.
- **Device dispositions:** ASE-TV-01/02/04/08 **PASS**; ASE-TV-05/06/07 **PASS within observed scope**; ASE-TV-03 **PARTIAL** (the ≈300 ms regrouping instant is not directly exercisable). The later-page already-expanded-member subcase is **NOT RUN**; the second Home re-entry restored a valid earlier viewport, not proven byte-identical; deterministic in-flight B-1 cancellation was not reproduced on device.
- **Artifact/data:** APK **16,351,155 B**, SHA-256 **`EF32F59FB9FF956D7969F30924DFD08A951983C11FB7C37B35CF5CEEA3C7FDB8`**; `install -r` with identical on-device hash, signing and `firstInstallTime` preserved; clock **0 s** (script not needed); **12/12** data hashes unchanged; logcat 12:10:12–12:26:21 (6,247 lines) with **0 FATAL / 0 ANR / 0 player starts**.
- **Accepted limitations:** depth 1 and 4 discovered members are intentional; `kitsu:50021` (Kusuriya 3rd Season) stays standalone because its chain `47083→48649→50021→50896` exceeds depth one — a coverage limit, not a defect. No universal franchise expansion is claimed. N-1…N-5, the B-1 non-blocking test-evidence limits, historical W-1, the `loadManifest` Elvis issue and the three obsolete fixture failures (**FAIL, not PASS**) are preserved.
- **Owner UI observations (recorded, not investigated):** Home Anime preview-rail placeholder artwork (observation only — neither confirmed regression nor resolved); Anime detail backdrop readability and long stacked episode descriptions need future UI attention.
- **Next planned (not started):** ANIME-DETAIL-UI-001, ANIME-MULTI-HOP-EXPANSION-001, ANIME-HOME-ARTWORK-OBSERVATION. `production()` null; production playback, STREMIO-005B and ANIME-PLAYBACK-001B BLOCKED.
## ANIME-DETAIL-UI-001 accepted checkpoint (scoped closure 2026-12-17)

- **Accepted:** the native Anime detail is structurally aligned with the existing Series detail — compact hero (poster left; title, release info, IMDb-labelled rating, genre chips, two-line description right), `beswatch_series_*` dimensions and shade/fade backdrop, measured synopsis overflow with a `Daha fazla`/`Daha az` affordance available on first render, vertical 154dp member column with truthful labels, 280dp RecyclerView episode list with compact rows and safe placeholders, single-member full-width episode pane, and no toggle for short/absent descriptions. Structural alignment is accepted; pixel-identical parity is **not** claimed.
- **Historical record (preserved, not rewritten):** developer **67/70** (three NATIVE `requestFocus()` failures) → fixture-only correction **25/25** → independent QA **73/73** → device validation **ADUI-TV-02 FAIL / ADUI-TV-04 PARTIAL** → ADUI-B1 RED **29/5** → developer GREEN **30/30** → independent QA **30/30** → targeted device revalidation **TV-01…TV-04 PASS**. ADUI-TV-02 and ADUI-TV-04 are recorded as PASS after revalidation; their historical FAIL/PARTIAL verdicts remain in the device evidence. No fresh combined 78-test run is claimed.
- **ADUI-B1:** the toggle was `VISIBLE` but measured `0×0` with `focusable=true` because `GONE→VISIBLE` happened inside the layout pass after measurement. The fix uses pre-draw measurement with pending/generation guards, a geometry-ready `summaryControlAvailable()` predicate driving `isFocusable` and the focus links, a bounded listener lifecycle, stale-callback rejection and no `requestFocus` in layout callbacks.
- **Final device evidence:** incremental build exit 0 (6.7 s); APK **16,351,155 B**, SHA-256 **`006C7BCDCD0CF9BC72CF3A46803D62B44ACC8535762BD4DD31F91A9AC945C315`**; `install -r` with identical on-device hash, signing and `firstInstallTime` preserved; clock **0 s** (script not needed); **12/12** data hashes unchanged; logcat 15:32:00–15:48:21 (7,016 lines) with **0 FATAL / 0 ANR / 0 player starts**.
- **Open limitations:** unavailable/error/empty device scenarios **NOT RUN**; episode activation/playback **NOT RUN**; no episode thumbnail model support; no Anime My List; Kusuriya cosmetic ellipsis; `paddingHorizontal` API 26+ vs `minSdk` 24; phone/tablet **NOT RUN**; NATIVE `resolvedDown` fixture artefact and a non-blocking test comment inconsistency. All ANIME-SERIES-EXPANSION-001 limits and unresolved findings (depth 1, 4 discovered members, N-1…N-5, `loadManifest` Elvis, three obsolete fixtures) remain in force.
- **Boundaries:** `production()` null; ANIME-PLAYBACK-001B and STREMIO-005B BLOCKED; SEC classifications unchanged; no playback/provider/transport/identity/grouping/artwork-loader/manifest/dependency/persistence change. This closure is not playback authorization or a security certification.
- **Next planned (not started):** ANIME-MULTI-HOP-EXPANSION-001, ANIME-HOME-ARTWORK-OBSERVATION.
## Mandatory restrictions still in effect

- **WORKFLOW-003** is the active workflow (routing updated 2026-12-16). Human Project Owner: **Berkay**; External Technical Director: **ChatGPT**; the **Local Task Orchestrator** is the session that owns the assigned task, not permanently bound to a model. **Main Developer, Maintenance Developer, Recovery Developer, Analyst, Independent Tester and Device Validation** all run in DSH on `infron/deepseek/deepseek-v4.1-flash-1017:free` (Main Progress High; the rest Max). **Senior Developer / Integration Lead** is GPT `openai/gpt-6.1-sol#high` in OpenCode CLI (ChatGPT Plus Account 1); Codex App holds Plus Account 2 as an owner-controlled reserve (≤70% of the 5-hour quota consumed, ≥30% kept free; usable for independent read-only Code Review and owner-authorized critical development or recovery). **Inactive:** Kimi K3.1 Pro, GLM 5.3, OpenCode Go, Gemini, Google AI Pro, Antigravity. Infron quota: 1,000 requests/day shared. SMART REGRESSION TESTING and LOOP-PROTECTION-001 are mandatory. PO remains suspended.
- Rapid Development means focused changes/tests/device checks and a fresh Tester per correction, never hiding failures or treating root compilation as functional acceptance. Three unsuccessful correction rounds is the upper stop boundary.
- UI/UX/theme/poster/nav/focus freeze stands; only the required explicit episode row selection, status/error presentation and exact focus retention may change. No redesign/second player/new platform route.
- **DATA-SAFETY-001:** only `install -r`; no uninstall/Clear Data/wipe/signature repair/automatic migration. Preserve application ID, namespace, app signing, existing user work, favorites/history/preferences and Room v1.
- Do not log or export provider namespace URLs, stream URLs, configuration strings, headers/tokens/cookies or private stored rows. Only structured hashes/counts and public metadata evidence were used.
- Last observed TV state: existing `emulator-5554` / Television_720p_API_30, AOSP TV x86, 1280×720/density 213, left open on actual unified Black Clover detail. No Pixel/new/wiped/replacement AVD. Documentation closure performed no emulator operation; final authorized clock correction is recorded above.
- No Git stage/commit/push/reset/clean/stash. No SDK/Gradle/Kotlin/Media3 dependency/version upgrade, external resolver, embed/DRM bypass, new network-service stack or unauthorized platform catalog. Broad/full suite/lint/Release/PO have not been used as acceptance.
- Metadata and declarations do notAuthorize media. **STREMIO-005B remains BLOCKED — AUTHORIZED MEDIA REQUIRED.** ANIME-PLAYBACK-001B is also **BLOCKED / NOT RUN**. Do not start another package automatically; leave emulator open and stop.

## Implemented controlled integration

- Exact controller-selected catalog id/type plus bounded declared filters route into `AnimeDetailsActivity`. Legacy targets remain metadata-view-only. Real fetched manifest/addon membership validates before metadata; mismatched catalog never causes meta or stream requests. Selected video must be a member of the current immutable fetched video set. Titles and positions can never synthesize identity.
- `AnimeEpisodeSelectionController` maps raw provider namespace/meta type/meta.id/actual video.id using existing immutable identity. Missing/blank/foreign ids fail closed. No Title→Kitsu/MAL/AniList/IMDb/TMDb conversion or typed `PlaybackSubject` extension exists. `PlaybackCandidateProviders.production()` remains null.
- New minimal focusable `AnimeEpisodeAdapter` uses per-video actions; `show(meta)` remains display-only. Only explicit episode click activates compatibility/resource configuration checks. Explicit owner source is absent in production (`ownerProvider=null`), so even a valid metadata record without owner authorization leads OWNER_REQUIRED/unavailable rather than unapproved stream query/player launch.
- `AnimePlaybackOwner` now requires lease-bound `ScopedAnimeDiscovery` provenance, exact reviewed provider/canonical/live-source scope and public-DNS/direct HTTPS metadata. Bare metadata plus owner/global grant cannot mint an Anime candidate. Scoped HLS execution stays blocked without a reliable child-role hook; owner permission remains distinct from execution/renderability.
- One selected direct source is reused through `StremioPlaybackSupport.launchAnime`; multiple sources use existing D-pad `StremioSourcePickerDialog`. Cancellation ends without player or second lookup. No re-discovery after choosing, and repeated same pending click/late lifecycle callbacks cannot duplicate or launch stale actions.
- Explicit `PlaybackSessionKind` + `AnimePlaybackPayload` binds session and candidate identity beyond null-subject semantics. `PlaybackSessionValidator` rejects mixed/malformed/expired candidates/modes and is re-checked on player entry/attempt. Non-consuming valid reads/rotation, UUIDs, TTL60s, max 8 sessions and max 3 candidates are preserved. One selected candidate is used per controlled Anime handoff.
- `AnimePlaybackResolver` is a thin exact-host/directURI adapter into the existing verified native path. No fresh stream lookup, subtitle inference or independent player engine is introduced. Intents carry the opaque UUID/bounded title, never media/private provider namespace/config/keys.
- Shared `BoundedPlaybackTransport` now governs media preflight and provider JSON with exact-host HTTPS, public-DNS/private-IP defense, redirect cap/no downgrade, cancellation/disconnect handling, bounded headers/case-insensitive sensitive strip, timeout and 1 MiB body caps. HTML/invalid/non-json MIME rejects; valid bounded JSON with omitted MIME is still parsed compatibly. No host wildcard or automatic grants.
- Original one-argument `StremioClient`/trailing-lambda compatibility is retained and explicit test-wide DNS injection uses a distinct secondary constructor. Both proper real-DNS production boundaries and safe fixture substitution are covered. Provider-owner header baseline then bounded selected provider headers are preserved; header presence grants no authorization.
- `ArchivePlayerActivity` retains first real frame +≥500ms advancing-position confirmation. Explicit Anime session mode bypasses all memory/persistence sinks, resume sinks, seek/resume, pause/Back/stop/destroy/savedState positions and fallback history paths. No Movie/Episode/Room/series progress, favorites or new global Continue Watching writes. A fixture state never certifies a real first frame.

## Earlier controlled-integration results (historical, not current-APK blanket acceptance)

- Actual independent **186/186 tests in 21 selected suites: zero fail/error/skips**, with separate pinned TLS **1/1**. Includes previous identity security tests, current bounded discovery, typed sessions, catalog provenance, media network policy, asynchronous repeat/cancel and gallery lifecycle/WEB/subtitle behavior.
- Previous independent review found 151/154 failures in three fixtures (legacy binding assumption, double-destroy and paused-looper cancel). Correcting fixture harness/logic saved production owner rules. Fresh 184/184 review caught low stale-loading/catalog-proof residuals; minimal `onStart` stale-loading/focus fix +explicit wrong-catalog tests gave final **186/186**.
- AP-01…AP-26 all have focused isolated contract checks: metadata membership/provenance, no request under disabled/incompatibles/missing IDs, exact space/+///colon/percent encoding, 0/1/multi choice, single fetch/no duplicate, mixed/expired sessions, network/host/security, dedup/timeout/Back/focus, Movie canonical protection, no Anime persistence and Movie/Series/WEB/subtitle compatibility.
- Real TV AP-TV-01…11: Home; real Film details (`2 Aile Arasında`, 2026, `2s 17dk`, actual cast); Series (`Law & Order: Special Victims Unit`) seasons/episodes including S1E1/S1E2/S1E3; non-first Xian Ni details; explicit real S1E1 row selection; **“Bölüm kaynağı kullanılamıyor”** with no player; repeated pres snap and Back restores exact Xian Ni/bounds/viewport; Sources→actual StremioAddonsActivity→Back; correct bounded FATAL/ANR **0/0**.
- **Not a media-argE test.** TV result proves unavailable-safe behavior, not actual decoded/authd playback. Real-video and rendered-frame/subtitle verification were not run. TV usages do not claim legal owner rights.

## Final artifact and preservation

Final accepted `app/build/outputs/apk/debug/app-debug.apk` — **16,351,155 B**, SHA-256 **`7E1DECCE6F2B43902A860269531039140BF87B4CE5D38A705347B036CC913A03`**. One authorized assembleDebug succeeded; `install -r` succeeded; installed base APK hash matched. Package `com.yourname.app`, certificate SHA-256 `68903065a6d0b7e5dec1a9f56acfe34155d9b2587300ce988695254832da1d1c` and `firstInstallTime=2026-12-03 09:30:16` unchanged; lastUpdate=2026-12-16 17:17:11.

Final data/stability: **12/12 SHA-256 unchanged** (9 preferences/registries + DB main/WAL/SHM 3); quiescent pre-install baseline vs idle live detail. Bounded logcat **17:17:12–17:23:53, 6m41s, 4,608 lines: FATAL 0 / ANR 0 / player starts 0**. No direct heap/session-store inspection or media claim. Final device run preserved 994 protected files and 228 default porcelain entries (263 with -uall).

Evidence/screenshots: [device archive](archive/ANIME-UNIFIED-SERIES-001-DEVICE-2026-12-16.md) §13; `.gradle/re-tv-final-2026-12-16/31-final-unified-detail.png`. Superseded 2026-12-10 APK/registry/count snapshot is preserved in [package archive](archive/ANIME-UNIFIED-SERIES-001-2026-12-16.md) §16. No Room/user-config/identity/auth changes; no raw private-data export or newly claimed schema-aware SQL counts.

## 2026-12-10 AUTHORIZED-PROVIDER-001A authority foundation (recovery-verified)

- Production changes (Kimi, session stopped 11:24): `ProviderScopedAuthorization` + `ScopedAuthorityLease` (new), scoped grants in `PlaybackHostRegistry`, authority references in `PlaybackModels`/`PlaybackSessionValidator`, `StremioAddonStore.onOwnerScopeInvalidated`, plus `AnimePlaybackOwner`/`AnimePlaybackResolver`/`AnimeEpisodeSelectionController` wiring. Full detail: [AUTHORIZED-PROVIDER-001A archive](archive/AUTHORIZED-PROVIDER-001A-2026-12-10.md).
- **Production authorization remains unwired:** `ownerProvider = { null }`, `PlaybackCandidateProviders.production()` = `null`, zero `setOwnerAuthorityPolicy` call sites and no production `AuthorityResolver`. Only the fail-closed contract and enforcement exist; no trusted authorization channel is available.
- DeepSeek recovery: contract-test evidence expiry corrected to the resolver clock (`testNow + 30_000`, test-only); root full suite **143 suites / 1175 tests PASS** plus pinned TLS **1/1** — developer evidence, not independent QA.
- **Fresh independent QA: `tester · opencode-go/deepseek-v4.1-flash`, 9 classes / 62 tests / 0 failures, exit 0** (providers authority, selection controller, host registry, addon store, typed session, subject, details UI, security). AUTH-TV 01/03/04/05/07/10/11 observed; 02/06/08/09 **NOT RUN**.
- Final decision: **AUTHORITY FOUNDATION PASS — PRODUCTION AUTHORIZATION STILL BLOCKED.**
- Later **AUTHORIZED-PROVIDER-001F scoped controlled reference playback closure remains accepted**, including corrected first-frame/progression/revocation/expiry evidence and all limits/failures in [001F archive](archive/AUTHORIZED-PROVIDER-001F-2026-12-11.md) §§12–13 / device §C–D. SEC unchanged: scoped CLOSED 01/02/03/04/05/08/10/12/14; PARTIAL 06/07/09/11/13/15. No production readiness, universal cancellation or same-process repeatability claim.

## Remaining limits/debts

- Current production owner path deliberately remains unavailable by default. **Only a future explicitly authorized matching source/owner plus exact host grants may become a launchable candidate**. This request's synthetic owner fixtures do not legalize any real media; no domain/orthoresource authentication was invented.
- Future stable persistent identity must use privacy-safe provider identity +rawType+rawMetaId+rawVideoId. Season/episode numbers/titles remain auxiliary; no permanent schema/identity key persistence was introduced. Existing immutable identity equality is otherwise unchanged.
- Extensionless media URLs, opaque/missing protocol selector, no-owner and unsafe/CDN contexts are intentionally unsupported. Do not extend filters by weakening hosts or guessing IDs/URLs. `.strftimeDate`-like UClock fix rewrote no timestamps or registry fields.
- Current committed-launch return label may retain an old loading-text cosmetic residual; not a real media-return validation claim. On-cancel pending episodes do restore proper focus. No first-frame/subtitle/clarity claims from synthetic widgets.
- `UrlEntryActivityTest` was a **stale expectation, not a production regression**: `MainActivity.submit()` routes generic HTTPS pages to `DirectWebPlayerActivity` (DIRECT-PLAY-007). The assertion now expects that activity; existing evidence 12/12 PASS, deliberately not rerun in the independent pass.
- Stage 9 N-1…N-4 were mapped speculatively in the ANIME archive. AUTHORIZED-PROVIDER-001A supplied the original findings on 2026-12-10 and both archives now carry the corrected mapping (N-1 `production()` null intentional; N-2 identity equality vs auxiliary numbering; N-3 caller-side catalog obligation now server-enforced; N-4 discovery host/private-IP boundary). The original Stage 9 transcript is still **not** recovered.

Current scoped closure: [AUS package archive](archive/ANIME-UNIFIED-SERIES-001-2026-12-16.md) §15 and [device archive](archive/ANIME-UNIFIED-SERIES-001-DEVICE-2026-12-16.md) §14. Earlier [authority foundation](archive/AUTHORIZED-PROVIDER-001A-2026-12-10.md), [controlled integration](archive/ANIME-PLAYBACK-001A-2026-12-09.md) and other historical evidence remain indexed in [Archive Index](archive/INDEX.md). Stop; no automatic next package. STREMIO-005B and ANIME-PLAYBACK-001B remain **BLOCKED — AUTHORIZED MEDIA REQUIRED**.

````

### 9.2 Backlog current section before this closure

````text
## Current: ANIME-DETAIL-UI-001 CLOSED (accepted scope); planned backlog recorded

- **Kapanış (2026-12-17):** TD **APPROVED FOR SCOPED CLOSURE**; Owner Berkay yetkilendirdi. Kanıt:
  [ANIME-DETAIL-UI-001 archive](archive/ANIME-DETAIL-UI-001-2026-12-17.md),
  `.gradle/adui001-tv-2026-12-17/EVIDENCE.md`, `.gradle/adui-b1-tv-2026-12-17/EVIDENCE.md`.
- **Kabul edilen kapsam:** Anime detayı Series referansıyla **yapısal** olarak hizalı (kompakt hero, mevcut
  `beswatch_series_*` ölçüleri ve shade/fade backdrop, ölçümlü özet taşması, ilk render'da görünür
  `Daha fazla`/`Daha az`, dikey 154dp üye sütunu, 280dp RecyclerView bölüm listesi, tek üyede tam genişlik
  bölüm paneli, kısa/yok açıklamada toggle yok). Piksel-eş parite **iddia edilmiyor**.
- **Tarihsel kayıt (korunuyor):** developer **67/70** → fixture düzeltmesi **25/25** → bağımsız QA **73/73** →
  cihaz **ADUI-TV-02 FAIL / ADUI-TV-04 PARTIAL** → ADUI-B1 RED **29/5** → GREEN **30/30** → bağımsız QA
  **30/30** → cihaz yeniden doğrulaması **TV-01…TV-04 PASS**. ADUI-TV-02 ve ADUI-TV-04 yeniden doğrulama
  sonrası **PASS**; tarihsel FAIL/PARTIAL cihaz kanıtında kayıtlı. Yeni birleşik 78-test koşusu iddia
  edilmiyor.
- **ADUI-B1:** toggle `VISIBLE` ama `0×0` ve `focusable=true` idi (`GONE→VISIBLE` ölçümden sonra layout
  geçişi içinde). Düzeltme: pre-draw ölçüm + pending/generation guard'ları, `summaryControlAvailable()`
  yüklemi `isFocusable` ve odak bağlantılarını yönetiyor, sınırlı listener yaşam döngüsü, eski callback reddi,
  layout callback'lerinde `requestFocus` yok.
- **Açık kalanlar:** unavailable/error/empty cihaz senaryoları **NOT RUN**; bölüm aktivasyonu/oynatma
  **NOT RUN**; bölüm thumbnail modeli yok; Anime My List yok; Kusuriya kozmetik ellipsis; `paddingHorizontal`
  API 26+ / `minSdk` 24; telefon/tablet **NOT RUN**; NATIVE `resolvedDown` artefaktı ve non-blocking test
  yorum tutarsızlığı. ANIME-SERIES-EXPANSION-001 limitleri ve açık bulguları (derinlik 1, 4 üye, N-1…N-5,
  `loadManifest` elvis, üç obsolete fixture) yürürlükte.
- **Sınırlar:** `production()` null; ANIME-PLAYBACK-001B ve STREMIO-005B BLOCKED; SEC sınıfları değişmedi;
  playback/sağlayıcı/transport/kimlik/grouping/artwork loader/manifest/bağımlılık/persistence değişikliği yok.
- **Sıradaki planlanan (başlatılmadı):** **ANIME-MULTI-HOP-EXPANSION-001** (daha uzun doğrulanmış zincirlerin
  güvenli sınırlı çözümü; başlık-sezgisi yok, keyfî limit artışı yok) · **ANIME-HOME-ARTWORK-OBSERVATION**
  (Home önizleme rayı placeholder'ları geçici yükleme mi kalıcı yaşam döngüsü sorunu mu; uygulama yetkisi yok).

````

### 9.3 Handoff current entry before this closure

````text
- Current state (2026-12-17): **ANIME-DETAIL-UI-001 — CLOSED within accepted native Anime detail presentation, summary visibility, D-pad navigation and targeted validation scope** (TD approved, Owner authorized). The Anime detail structurally matches the Series reference; on the real device the synopsis shows a visible `Daha fazla` on the first frame (113×40 px) with no invisible focus stop, member switching recomputes overflow for the selected member, and the single-member layout plus a naturally short synopsis both behave correctly. ADUI-TV-02 FAIL → PASS and ADUI-TV-04 PARTIAL → PASS on fresh evidence; the historical 67/70, 73/73, FAIL/PARTIAL and RED 29/5 records are preserved. APK `006C7BCD…C315`, 12/12 data hashes identical, 0 FATAL/0 ANR/0 player starts. `production()` null; ANIME-PLAYBACK-001B and STREMIO-005B BLOCKED. Next planned: ANIME-MULTI-HOP-EXPANSION-001, ANIME-HOME-ARTWORK-OBSERVATION.
````
