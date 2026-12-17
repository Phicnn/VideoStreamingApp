# Pre-transfer operational snapshots — 2026-12-17

Historical text, superseded only by the workstation-transfer checkpoint. No package closure is implied.

## docs/CURRENT_STATE.md

# Current operational state

Updated: 2026-12-17. **ANIME-MULTI-HOP-EXPANSION-001 — CLOSED WITHIN ACCEPTED BOUNDED MULTI-HOP RELATIONSHIP EXPANSION, PRIMARY ANIME CATALOG INTEGRATION AND TARGETED VALIDATION SCOPE.** External Technical Director: APPROVED FOR SCOPED CLOSURE; Human Project Owner Berkay: closure authorized. Production playback remains BLOCKED.

Workflow: **WORKFLOW-003 remains the active standing engineering/validation policy**; the historical workflow-migration closure (2026-12-10) is unchanged. This is the authorized documentation-only package closure, not a new workflow or authorization for a subsequent package.

Latest evidence/decision: [multi-hop closure archive](archive/ANIME-MULTI-HOP-EXPANSION-001-2026-12-17.md) §§1–8 and `.gradle/amh001-tv-2026-12-17/EVIDENCE.md`. Saved raw page0 has 20 records; among this chain only `kitsu:50021` occurs, with root `47083` and support `48649`/`50896` absent. Current recorded Complete TV chain `47083→48649→50021→50896` requires two hops from the loaded seed to root; primary left-menu Anime shows the unified root and all four member details. Previous accepted closures: ANIME-DETAIL-UI-001, ANIME-SERIES-EXPANSION-001. No new test/device/network work in documentation closure.

## ANIME-ARTWORK-001 accepted checkpoint (scoped closure 2026-12-17)

- **Accepted:** artwork transport identification (truthful `BESWatch/1.0 (Android)` User-Agent per hop) and documented bounded fanart.tv `bigpreview` selection for exact-origin unsigned conventional image URLs (original 894,340 B > the 524,288 B limit; preview 55,264 B). Original provider URL stays the cache key; models/metadata never rewritten. Only `ArchiveThumbnailLoader.kt` changed.
- **Evidence:** developer **42/42**, final modified test classes **30/30**, independent Codex review **no blocking findings**, independent DSH recovery **8 classes / 42 tests / 0 failures** (exit 0). Historical Codex test attempt **BLOCKED — SDK location not found** (0 tests) preserved as an environment failure.
- **Device (ART-TV-01…05, 5/5 PASS):** `kitsu:50021` card and detail now render poster + background; One Piece/Detective Conan/Black Clover artwork correct; unified Black Clover members `kitsu:13209`/`kitsu:50024` switch poster and metadata correctly (identical backdrop verified as valid provider data); scroll/recycle/Back artwork correct; Movie/Series shared-loader smoke correct. APK `FAAC54DC…63B4`, `install -r` with `firstInstallTime` preserved, 12/12 data hashes identical, logcat 0 FATAL / 0 ANR / 0 player starts. Clock preflight 1.40 s / 1.55 s — clock script not needed.
- **Limits:** no universal artwork reliability claim (records without provider artwork still placeholder, e.g. TMDb episode stills); device evidence is rendering evidence, not HTTP status/size; the Kitsu Java-UA 403 vs truthful-UA 200 remains host-level evidence only; the ART-TV-04 D-pad rail-focus/scroll observation is outside this package.
- **Subsequent accepted work:** ANIME-SERIES-EXPANSION-001 and ANIME-MULTI-HOP-EXPANSION-001 are scoped CLOSED; historical pre-closure statuses are preserved in their archives.

## ANIME-SERIES-EXPANSION-001 accepted checkpoint (scoped closure 2026-12-17)

- **Accepted historical scope:** bounded missing-member resolution through the configured provider (exact identity, TV/ONA, Complete evidence), verified-root representation, conservative failure and no persistence. The prior `resolveComponent()` followed missing continuation targets only through previously loaded records; nominal `DISCOVERY_DEPTH=1` was not the actual enforced mechanism. That traversal restriction is superseded by the accepted FIFO BFS below; earlier descriptions/budgets remain in the [series archive](archive/ANIME-SERIES-EXPANSION-001-2026-12-17.md).
- **Historical quality record (not rewritten):** developer **102/102**; first independent QA **102/102** but **CHANGES REQUIRED** on B-1; B-1 RED **5 failures**; correction developer **57/57**; B-1 independent QA **57/57**; ASE-13 independently reassessed **PASS**; focused Codex review **APPROVE FOR TARGETED DEVICE VALIDATION**.
- **Essential device gate PASS:** live `kitsu-anime-airing` (20 entries) contained `kitsu:50024` and **no `kitsu:13209`**; on the primary left-navigation Anime screen card 3 showed "Black Clover 2nd Season" at 3,485 ms and the root "Black Clover" at ≈4,200 ms — derived expansion, not grouping of loaded records, with no Sources or technical catalog. Unified detail exposes `Black Clover · 2017-2021` and `Black Clover 2nd Season · 2026-` with genuine metadata, artwork and episode lists.
- **Device dispositions:** ASE-TV-01/02/04/08 **PASS**; ASE-TV-05/06/07 **PASS within observed scope**; ASE-TV-03 **PARTIAL** (the ≈300 ms regrouping instant is not directly exercisable). The later-page already-expanded-member subcase is **NOT RUN**; the second Home re-entry restored a valid earlier viewport, not proven byte-identical; deterministic in-flight B-1 cancellation was not reproduced on device.
- **Artifact/data:** APK **16,351,155 B**, SHA-256 **`EF32F59FB9FF956D7969F30924DFD08A951983C11FB7C37B35CF5CEEA3C7FDB8`**; `install -r` with identical on-device hash, signing and `firstInstallTime` preserved; clock **0 s** (script not needed); **12/12** data hashes unchanged; logcat 12:10:12–12:26:21 (6,247 lines) with **0 FATAL / 0 ANR / 0 player starts**.
- **Historical coverage limit superseded only in accepted multi-hop scope:** the previous Kusuriya standalone observation and depth-one explanation are preserved in the archives; the nominal constant was not enforcement. No universal franchise expansion is claimed. N-1…N-5, B-1 non-blocking test-evidence limits, historical W-1, `loadManifest` Elvis and three obsolete fixture failures (**FAIL, not PASS**) remain open.
- **Owner UI observations (recorded, not investigated):** Home Anime preview-rail placeholder artwork (observation only — neither confirmed regression nor resolved); Anime detail backdrop readability and long stacked episode descriptions need future UI attention.

## ANIME-DETAIL-UI-001 accepted checkpoint (scoped closure 2026-12-17)

- **Accepted:** the native Anime detail is structurally aligned with the existing Series detail — compact hero (poster left; title, release info, IMDb-labelled rating, genre chips, two-line description right), `beswatch_series_*` dimensions and shade/fade backdrop, measured synopsis overflow with a `Daha fazla`/`Daha az` affordance available on first render, vertical 154dp member column with truthful labels, 280dp RecyclerView episode list with compact rows and safe placeholders, single-member full-width episode pane, and no toggle for short/absent descriptions. Structural alignment is accepted; pixel-identical parity is **not** claimed.
- **Historical record (preserved, not rewritten):** developer **67/70** (three NATIVE `requestFocus()` failures) → fixture-only correction **25/25** → independent QA **73/73** → device validation **ADUI-TV-02 FAIL / ADUI-TV-04 PARTIAL** → ADUI-B1 RED **29/5** → developer GREEN **30/30** → independent QA **30/30** → targeted device revalidation **TV-01…TV-04 PASS**. ADUI-TV-02 and ADUI-TV-04 are recorded as PASS after revalidation; their historical FAIL/PARTIAL verdicts remain in the device evidence. No fresh combined 78-test run is claimed.
- **ADUI-B1:** the toggle was `VISIBLE` but measured `0×0` with `focusable=true` because `GONE→VISIBLE` happened inside the layout pass after measurement. The fix uses pre-draw measurement with pending/generation guards, a geometry-ready `summaryControlAvailable()` predicate driving `isFocusable` and the focus links, a bounded listener lifecycle, stale-callback rejection and no `requestFocus` in layout callbacks.
- **Final device evidence:** incremental build exit 0 (6.7 s); APK **16,351,155 B**, SHA-256 **`006C7BCDCD0CF9BC72CF3A46803D62B44ACC8535762BD4DD31F91A9AC945C315`**; `install -r` with identical on-device hash, signing and `firstInstallTime` preserved; clock **0 s** (script not needed); **12/12** data hashes unchanged; logcat 15:32:00–15:48:21 (7,016 lines) with **0 FATAL / 0 ANR / 0 player starts**.
- **Open limitations:** unavailable/error/empty device scenarios **NOT RUN**; episode activation/playback **NOT RUN**; no episode thumbnail model support; no Anime My List; Kusuriya cosmetic ellipsis; `paddingHorizontal` API 26+ vs `minSdk` 24; phone/tablet **NOT RUN**; NATIVE `resolvedDown` fixture artefact and a non-blocking test comment inconsistency. N-1…N-5, `loadManifest` Elvis and three obsolete fixture FAILs remain; only the historical traversal restriction is superseded by multi-hop acceptance below.
- **Boundaries:** `production()` null; ANIME-PLAYBACK-001B and STREMIO-005B BLOCKED; SEC classifications unchanged; no playback/provider/transport/identity/grouping/artwork-loader/manifest/dependency/persistence change. This closure is not playback authorization or a security certification.

## ANIME-MULTI-HOP-EXPANSION-001 accepted checkpoint (scoped closure 2026-12-17)

- **Accepted:** iterative FIFO BFS, each identity queued once, loaded members never reset depth; exact provider metadata/TV-ONA/Complete evidence, verified directional root, conservative graph rejection, atomic publication and blocked-component veto. Existing loaded-only grouping, B-1 cancellation, pagination, adapter/generation, ADUI-B1, raw identities, artwork/transport/provider scope, Room and shared Movie/Series contracts preserved.
- **Bounds:** per candidate expansion attempt: depth **3**, newly discovered **4**, relationship operations **8 including cache reads**, metadata requests **4**, aggregate **8 s**; shared Semaphore **3**, worker **1** + queued **10**, individual timeout **4 s**, grouping max **64**, caches **512/512**. No global eight-op catalog budget, universal franchise expansion or hard socket termination guarantee.
- **History:** RED **2/2 failures**; developer class runs **28+31+27=86/86** (not a combined developer run); independent combined fresh QA **86/86 PASS, exit 0**; focused review **PASS**, no blocking defects, **0 QA correction rounds**. Independent QA **MH-03/04/13/14/15 numbering mapping PARTIAL**, behavioral evidence assessed separately.
- **Device:** MH-TV-01 **PARTIAL**; 02/04/07 **PASS**; 03/05/06/08 **PASS within observed scope**. Natural initial regroup transition not captured; later-page already-discovered-member dedup and deterministic in-flight later-hop cancellation **NOT RUN**. All four members select correctly, future `50896` returns real generic episode rows (not playable-media proof); two controlled Home re-entries and genre return correct.
- **Artifact/data:** APK **16,351,155 B**, SHA-256 **`24B798C388082822C1437F37749CADF6983BD6DA8DB0FDD3FBC7B4B1169AA8A8`**, local/installed equal; install-r/signing/firstInstallTime preserved; clock **1 s**, no clock fix; **12/12** MD5s identical; bounded 16:36:24–16:47:07 logcat **5,567** retrieved lines, **0 FATAL / 0 ANR / 0 player starts**. Build exit 0 / 34.2019971 s is prior device evidence, not a new closure run.
- **Checkpoint/next:** branch `app/filmhub-new-architecture`, HEAD `3aceff477fcb5232b2429fccd2e57b573f11189e`; closure starts at porcelain **235**, new archive adds one entry. Next proposed **ANIME-EPISODE-ARTWORK-001 — NOT STARTED**; Home artwork observation and all unrelated backlog remain open. No automatic next package; `production()` null, ANIME-PLAYBACK-001B/STREMIO-005B BLOCKED; SEC unchanged.

## Mandatory restrictions still in effect

- **WORKFLOW-003** is the active workflow (routing updated 2026-12-16). Human Project Owner: **Berkay**; External Technical Director: **ChatGPT**; the **Local Task Orchestrator** is the session that owns the assigned task, not permanently bound to a model. **Main Developer, Maintenance Developer, Recovery Developer, Analyst, Independent Tester and Device Validation** all run in DSH on `infron/deepseek/deepseek-v4.1-flash-1017:free` (Main Progress High; the rest Max). **Senior Developer / Integration Lead** is GPT `openai/gpt-6.1-sol#high` in OpenCode CLI (ChatGPT Plus Account 1); Codex App holds Plus Account 2 as an owner-controlled reserve (≤70% of the 5-hour quota consumed, ≥30% kept free; usable for independent read-only Code Review and owner-authorized critical development or recovery). **Inactive:** Kimi K3.1 Pro, GLM 5.3, OpenCode Go, Gemini, Google AI Pro, Antigravity. Infron quota: 1,000 requests/day shared. SMART REGRESSION TESTING and LOOP-PROTECTION-001 are mandatory. PO remains suspended.
- Rapid Development means focused changes/tests/device checks and a fresh Tester per correction, never hiding failures or treating root compilation as functional acceptance. Three unsuccessful correction rounds is the upper stop boundary.
- UI/UX/theme/poster/nav/focus freeze stands; only the required explicit episode row selection, status/error presentation and exact focus retention may change. No redesign/second player/new platform route.
- **DATA-SAFETY-001:** only `install -r`; no uninstall/Clear Data/wipe/signature repair/automatic migration. Preserve application ID, namespace, app signing, existing user work, favorites/history/preferences and Room v1.
- Do not log or export provider namespace URLs, stream URLs, configuration strings, headers/tokens/cookies or private stored rows. Only structured hashes/counts and public metadata evidence were used.
- Last recorded TV state: existing `emulator-5554` / Television_720p_API_30, AOSP TV x86, 1280×720/density 213; final Kusuriya root screenshot, then app force-stopped for quiescent hashes while AVD remained running. No Pixel/new/wiped/replacement AVD. Documentation closure performed no emulator operation; device clock drift 1 s needed no correction.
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

## Historical AUS artifact and preservation (superseded, not the current APK)

Earlier AUS artifact `7E1DECCE…913A03`, signing/firstInstallTime, 12/12 SHA-256 data preservation, 4,608-line logcat and 994-file/228-entry checkpoint remain historical evidence in [device archive](archive/ANIME-UNIFIED-SERIES-001-DEVICE-2026-12-16.md) §13 and [multi-hop archive](archive/ANIME-MULTI-HOP-EXPANSION-001-2026-12-17.md) §9.1 (full pre-closure snapshot). Current APK/data evidence is the multi-hop checkpoint above; no schema-aware row-count claim.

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

Current scoped closure: [multi-hop archive](archive/ANIME-MULTI-HOP-EXPANSION-001-2026-12-17.md). Earlier AUS, authority foundation, controlled integration and other accepted records remain indexed in [Archive Index](archive/INDEX.md). Stop; ANIME-EPISODE-ARTWORK-001 is proposed only. STREMIO-005B and ANIME-PLAYBACK-001B remain **BLOCKED — AUTHORIZED MEDIA REQUIRED**.


## docs/CODEX_HANDOFF.md

# BESWatch — Codex Handoff

Updated: 2026-12-17 (current-policy/closure section; historical body retained)
Repository: `C:\Users\berkay.kivrak\AndroidStudioProjects\AndroidVideoStreamingApp`
Branch: `app/filmhub-new-architecture`
Application ID: `com.yourname.app` (must be preserved)

Codex → DeepSeek Harness handoff after UI 07/07.1, BUL-06/BUL-04 data safety, BUL-07, BUL-01, BUL-02,
BUL-03, BUL-05, BUL-16, the S0 label fix and UI 08 B+. The UI 01–06 checkpoint is `6e860f9`; UI 07 +
UI 07.1 is `d0b0264`; data safety is `3251393`; BUL-07 is `e48228d`; BUL-01 is `26521a3`; BUL-02 is
`79f83fa`; BUL-03 is `20abd55`; BUL-05 is `4174b16`; BUL-16 is `93bc3a9`; S0 is `c8baa07`; the UI 08
checkpoint follows locally. Run `git log -1 --oneline` on the branch to identify the current
checkpoint. Start with `docs/CURRENT_STATE.md`. Read `.dsh/agent-adapters.md` when invoking a
specialist. Independent Tester and PO remain suspended until the user re-enables them. Do not push
without explicit direction; Stage 8, UI 08.4 live playback and warning cleanup have not started.

## 0. Precedence — current policy (2026-12-10, WORKFLOW-003)

This handoff is historical. Its dates, technical results, application facts and acceptance evidence
remain valid, but where it disagrees with current policy, **`AGENTS.md`, `.codex/WORKFLOW.md` and
`docs/CURRENT_STATE.md` take precedence**.

- Statements here and elsewhere that the **independent Tester is suspended** are superseded: under
  WORKFLOW-003 the Tester is active — a fresh independent session per correction round, with real
  runtime model evidence and PASS / FAIL / BLOCKED / NOT RUN reporting.
- **PO remains suspended** and starts only on a new explicit user instruction.
- Role hierarchy (routing updated 2026-12-16): **Human Project Owner — Berkay**, **External Technical
  Director — ChatGPT**, **Local Task Orchestrator — the assigned task session** (not permanently bound
  to a model). **Main Developer, Maintenance Developer, Recovery Developer, Analyst, Independent
  Tester and Device Validation** all run in DSH on `infron/deepseek/deepseek-v4.1-flash-1017:free`
  (Main Progress High; the rest Max). **Senior Developer / Integration Lead** is GPT
  `openai/gpt-6.1-sol#high` in a fresh OpenCode CLI session (ChatGPT Plus Account 1). **Reserve Senior
  Developer** is an Owner-selected GPT in Codex App (Plus Account 2, ≤70% of the 5-hour quota consumed
  with ≥30% kept free, owner-controlled, manual prompt/report transfer; usable for independent read-only
  Code Review and owner-authorized critical development or recovery). **Code Reviewer** is GPT or
  DeepSeek in an independent read-only session. **External Research Analyst** is Qwen 4 35B, external
  and research-only. PO suspended.
- **Inactive routes:** Kimi K3.1 Pro and GLM 5.3 (no longer available through Infron), OpenCode Go,
  Gemini, Google AI Pro and Antigravity. Infron is connected only to DSH (1,000 requests/day shared);
  OpenCode CLI is the only GPT route. Older sections that still name Kimi, GLM or `opencode-go` are
  historical and must not be used for new work.
- SMART REGRESSION TESTING and LOOP-PROTECTION-001 are mandatory active policies.
- Current state (2026-12-17): **ANIME-MULTI-HOP-EXPANSION-001 — CLOSED WITHIN ACCEPTED BOUNDED MULTI-HOP RELATIONSHIP EXPANSION, PRIMARY ANIME CATALOG INTEGRATION AND TARGETED VALIDATION SCOPE** (TD APPROVED FOR SCOPED CLOSURE; Owner closure authorized). [Closure archive](archive/ANIME-MULTI-HOP-EXPANSION-001-2026-12-17.md) §§1–8 and `.gradle/amh001-tv-2026-12-17/EVIDENCE.md`: actual page0 only `kitsu:50021`, missing root47083/support48649/50896, saved Complete TV continuation chain47083→48649→50021→50896; two-hop root discovery, primary unified root and four real member metadata/episode lists. FIFO BFS depth3, each identity queued once, no loaded-depth reset; cumulative per-attempt limits 4 discovered/8 relationship operations including cache reads/4 metadata/8s; shared semaphore3, worker1+queue10, request4s, grouping64, caches512/512. Old nominal depth1 was not the actual enforced mechanism: missing continuation traversal depended on previously loaded records. Developer RED2/2 failures; class runs28+31+27=86/86 (not combined), independent combined86/86 exit0; review PASS; no blocking defects, 0 QA correction rounds. QA MH-03/04/13/14/15 numbering mapping remains PARTIAL, behavioral evidence assessed separately. MH-TV-01 PARTIAL; 02/04/07 PASS; 03/05/06/08 PASS within observed scope; later-page discovered-member dedup and deterministic later-hop cancellation NOT RUN, natural regroup timing not captured. APK24B798C3…AA8A8 (16,351,155B), local/installed equal, signing/firstInstallTime preserved, 12/12 MD5s identical, clock1s/no fix, bounded5,567-line logcat FATAL/ANR/player starts0/0/0. Accepted ADUI-B1/B-1/pagination/adapter/generation/raw identity/artwork/transport/provider/Room/Movie-Series contracts preserved; production() null, ANIME-PLAYBACK-001B/STREMIO-005B BLOCKED, SEC unchanged. Temporary documentation orchestrator only; no permanent workflow change or new source/test/build/device/network/agent execution. Next proposed **ANIME-EPISODE-ARTWORK-001 — NOT STARTED**; Home artwork observation and historical N-1…N-5/Elvis/three obsolete fixture FAILs/ADUI findings remain open. Previous ANIME-DETAIL-UI-001/ANIME-SERIES-EXPANSION-001 closures and superseded current entries are preserved in archives; PO suspended.
- Accepted B1 conservative grouping, B2 typed Complete/Failed/Incomplete evidence, B3 callback identity/generation guards, raw-identity append invariant and endpoint-specific Kitsu JSON:API Accept correction (14/14 developer + independent). Historical review findings/correction rounds and failed runs remain intact in [package archive](archive/ANIME-UNIFIED-SERIES-001-2026-12-16.md) §§1–16.
- Home re-entry correction: owned-instance adapter reuse, no unconditional catalog reload, B3 guards retained. Developer RED **3/3 failures**; first full-class **25 tests / 1 fixture failure**; actual focus-transition fixture correction; final developer **25/25 PASS** and separate fresh **Codex App / GPT-6 independent 25/25 PASS**, zero failures/errors/skips. Independent Home QA: **1 round / 0 QA correction rounds**. Codex App Owner reserve remained ≥30% (usage 7% → 9%); not DSH/OpenCode self-QA.
- Temporary developer/final device/closure route: **OpenCode CLI / `openai/gpt-6.1-sol#high` / Owner-designated Plus Account 1**, no extra agent invoked. Final `.gradle/re-tv-final-2026-12-16/EVIDENCE.md`: **RE-TV-01…05 PASS**, two actual D-pad Anime → Home → Anime trips without restart/force-stop between scenarios, correct focused Kusuriya/One Piece detail and Back/focus/viewport; lower position **13** correct detail (bounded observation only).
- Unified Black Clover search card/detail, two real member selectors, distinct episode lists, rapid member switching, grouped Back/focus/viewport and unauthorized episode rejection remain accepted from tv3. Movie/Series content smoke retained from tv2 AUS-TV-07, not repeated. Final device left the preserved Television_720p_API_30/emulator-5554 on unified Black Clover detail; no current device operation in this closure.
- Final APK **16,351,155 B**, SHA-256 **`7E1DECCE6F2B43902A860269531039140BF87B4CE5D38A705347B036CC913A03`**, local/installed hashes matched; package/certificate/firstInstallTime preserved. Mandatory clock preflight: **109h49m31s behind**, existing script reused → 0s residual, final 1s ahead. **12/12 user-data hashes unchanged**; bounded 6m41s logcat FATAL/ANR/player starts **0/0/0**. Full artifact/signature/screenshots: [device archive](archive/ANIME-UNIFIED-SERIES-001-DEVICE-2026-12-16.md) §§12–14.
- Limits/open: presentation-only/evidence-based, no universal grouping/absent-season discovery/numerical season-label guarantee/commercial redistribution permission. Home Top Airing continuation-only card ≠ two-member search group; successful RE-TV-04 is not a universal lower-viewport fix. Artwork placeholder/HTTP403, compact-category `loadManifest` Elvis fallback, three obsolete `AnimeEpisodeIdentityTest` fixtures (**FAIL, not PASS**), provider/metadata coverage and security/playback backlog remain open, not fixed/reopened.
- `production()` remains null; ANIME-PLAYBACK-001B and STREMIO-005B remain BLOCKED. SEC classification and controlled reference playback acceptance/limits from AUTHORIZED-PROVIDER-001F §§12–13 / device §C–D remain unchanged (scoped CLOSED 01/02/03/04/05/08/10/12/14; PARTIAL 06/07/09/11/13/15). No authority/transport/credential/admission/revocation/persistence/playback contract change. Closure: **0 new QA/correction rounds**, no tests/build/ADB/emulator/network/additional agent/Git write; PO suspended. Stop, no automatic next package.
- Previous: **Stage 25 scoped closure.** TRANSPORT-SECURITY-FINAL-GATE-001, SCOPED-TRANSPORT-001 and ANDROID-INSTRUMENTATION-001 are **CLOSED within their accepted scopes** (Technical Director approved, Owner authorized). This is not production readiness, security certification, provider authentication or media certification. Next planned: AUTHORIZED-PROVIDER-001F and ANIME-UNIFIED-SERIES-001 — both pending separate authorization. Production playback remains BLOCKED and `production()` is null.
- Previous: ANDROID-INSTRUMENTATION-001 — Android transport runtime verification PASS at F level (11/11 instrumentation tests on emulator-5554), pending independent Code Review.** Test-only infra changes; production sources, trust, manifest, Room, signing and versions unchanged. SEC-09 stays PARTIAL overall (legacy path unpinned; ATV-07 multi-hop and ATV-08 expiry-during-read not executed on device). Production playback remains BLOCKED and `production()` is null.
- Previous: SCOPED-TRANSPORT-001 — application smoke PASS, ANDROID TRANSPORT VALIDATION BLOCKED (superseded) Code Review accepted (APPROVE WITH NON-BLOCKING FINDINGS). `androidTest` has no instrumentation dependencies and a bare runner, the transport seams are `internal`, and the androidTest compile currently fails, so ATV-01…10 are blocked pending separate authorization (test-visible seam or approved instrumentation deps/runner + compile fix). SEC-09 stays PARTIAL (D/E only). Production playback remains BLOCKED and `production()` is null.
- Previous: SCOPED-TRANSPORT-001 — implementation and independent QA PASS, pending independent Code Review Scoped provider transport is now an isolated pinned OkHttp 4.12.0 client with pre-connect address binding (controlled socket + TLS evidence), while legacy `HttpURLConnection` routing is unchanged; SEC-09 remains PARTIAL overall (no Android runtime evidence, legacy path unpinned). Production playback stays BLOCKED and `production()` is null.
- Previous: TRANSPORT-SECURITY-FINAL-GATE-001 — PARTIAL: owner header precedence and URL-bearing header confidentiality corrected, APE2-3 NOT REPRODUCIBLE, APE3-1 closed in scope; **SEC-09 pre-connect binding is BLOCKED on an architecture decision** (HttpURLConnection only, no OkHttp/Ktor) and the final gate is not closed. Independent QA 211/211. Next: independent Code Review (Owner submits), then device gate. Production playback remains BLOCKED and `production()` is null.
- Earlier blocker (resolved by Owner reconnect): TRANSPORT-SECURITY-FINAL-GATE-001 was **BLOCKED before implementation** — the required GPT Senior Developer route (`openai/gpt-6.1-sol#high` via OpenCode CLI) fails with an expired/revoked ChatGPT sign-in; no substitute model was used and no source changed. Owner must reconnect ChatGPT in OpenCode CLI before resuming. ANIME-UNIFIED-SERIES-001 stays PLANNED.
- Previous: AUTHORIZED-PROVIDER-001E-3 is **CLOSED** within its accepted implementation and validation scope (Technical Director approved, Human Project Owner authorized). Next: **Transport Security Final Gate** (security) and **ANIME-UNIFIED-SERIES-001** (product, planned) — both pending separate authorization. Production Anime playback remains BLOCKED and `production()` is null.
- Previous 001E-3 note: device gate **PASS** (E3-TV 5/5), pending Technical Director and Owner closure; APE1-1 CLOSED within the scoped credential contract, APE3-1 open (non-blocking), P-1 preserved. Production Anime playback remains BLOCKED and `production()` is null.
- Previous: AUTHORIZED-PROVIDER-001E-2 is **CLOSED** within its accepted implementation and validation scope (Technical Director approved, Human Project Owner authorized). Next planned package is **001E-3**, pending separate authorization. Production Anime playback remains BLOCKED and `PlaybackCandidateProviders.production()` is null. APE2-3 stays tracked for the Transport Security Final Gate.
- Previous Code Review note: AUTHORIZED-PROVIDER-001E-2 Code Review accepted (APPROVE WITH
  NON-BLOCKING FINDINGS, APE2-1…5); targeted device validation is the open gate and 001E-2 is not
  closed. Production Anime playback remains BLOCKED and `PlaybackCandidateProviders.production()` is
  null. Follow `docs/CURRENT_STATE.md` and the 001E-2 archive.

## 1. Architecture

- Single Android application module `:app`, Kotlin + XML layouts + ViewBinding.
- JDK 17; `minSdk 24`; `compileSdk`/`targetSdk 34`.
- No new module is required for normal UI changes.
- Package namespace: `com.beswatch.app`.
- Production application id: `com.yourname.app`.

Main layers:

- `data/catalog`: content identity, source registry, home shelves.
- `data/web`: WEB provider profiles, WEB site sources, FilmSource validation/catalog.
- `data/discovery`: FullHD and Diziyou discovery adapters, typed discovery coordinator.
- `data/library`: TMDb movie/series progress, canonical keys, series resume.
- `data/playback`: playback subjects, host/security, session/page token models.
- `data/archive`: Archive/M3U catalog and local archive progress.
- `player`: Media3/ExoPlayer controls and track preferences.
- `ui/catalog`: Home, Filmler, Diziler, Keşfet, unified source entry points.
- `ui/tmdb`: TMDb search/list/movie/series detail screens.
- `ui/archive`: Archive catalogue, details, My List, direct player.
- `ui/UnifiedSourcesActivity`: production-facing “Kaynaklar” screen.
- `ui/web/WebPlaybackActivity`: production WebView player for approved provider pages.

## 2. Playback paths

### Media3 / ExoPlayer

- Used by `ArchivePlayerActivity` for direct/archive/M3U playback.
- Controls: Play/Pause, ±10 s seek, Back, audio/subtitle/quality menus where the media exposes them.
- Progress is saved only after confirmed playback; no synthetic progress.
- Production player remains the existing Media3 path; no new decoder or playback engine was added.

### WebView

- Used for approved WEB provider pages (FullHD embed and Diziyou).
- `WebPlaybackActivity` accepts only a validated page token/URL from `FilmSourceStore` or a reviewed
  provider profile. `exported=false`; arbitrary external URLs are rejected.
- On Android TV only, a stored discovered source may be attempted without prior manual
  confirmation when the film match, provider URL and `WEBVIEW_EMBED` support validate. The
  `EXTRA_ALLOW_UNCONFIRMED` path is ignored outside television UI mode; mobile still requires
  `playbackUserConfirmed`. This does not mark either confirmation flag as true.
- The provider iframe `src`/`data-src` is read only from the parent DOM; cross-origin frames are not
  inspected for media URLs.
- Play/Pause, ±10 s seek, Back and provider audio cleanup are supported.
- D-pad center toggles playback; left/right seek; Back saves the final observed position.

## 3. Providers

### FullHD Filmizlesene

- `WebProviders.FULLHD`
- Page hosts: `www.fullhdfilmizlesene.now`, `fullhdfilmizlesene.now`
- Page path: `/film/`
- Player host: `rapidvid.org`
- Discovery: `fullhd-autocomplete`
- Category: film.
- Validated source is stored by `FilmSourceStore`. Phone/tablet production Play remains enabled only
  for user-confirmed sources. Android TV may attempt a discovered, film-matched source without the
  manual confirmation gate (UI 07.1); confirmation flags are never synthesized.
- FullHD real film playback and 23:17 resume are part of the reported baseline.

### Diziyou

- `WebProviders.DIZIYOU`
- Page hosts: `www.diziyou.one`, `diziyou.one`
- Page path prefix: `/`
- Player hosts: same host, player path prefix `/player/`
- Player selector: `#diziyouPlayer`
- Discovery: `diziyou-html-search`
- Category: **TV series only** (`ContentCategory.TV_SERIES`).
- Episode path patterns are validated against the exact season/episode number. Search results and
  `/player/<id>.html` pages are separate URL types (`playerPathPrefix`).
- Production playback uses the real Diziyou HLS/HTML5 page; no cross-origin access bypass and no
  hidden token/cookie extraction.

### FilmDozu

- Profile remains registered (`FILMDOZU`), but the provider is currently **FAIL/disabled** from the
  accepted baseline. Do not use it as a working reference.
- No new WEB provider was added.

## 4. Unified Kaynaklar screen

- `ui/UnifiedSourcesActivity` is the single production-facing source management screen.
- It merges:
  - legacy registered sources from `SourceRegistryStore` (M3U, Archive, local/direct),
  - WEB site sources from `SiteSourceStore`.
- Storage remains separate; the screen is a presentation/management layer, not a single database.
- Add-source flow detects the technical type from URL/content; the user is not asked to choose a
  technical source type.
- Filters: Tümü, Filmler, Diziler, Videolar, Etkin, Devre Dışı.
- Categories are modeled by `ContentCategory`: `MOVIE`, `TV_SERIES`, `VIDEO`.
- User-facing Film / Dizi / Video categories are deliberately separate from the technical playback
  format.
- Source data, favourites and user URLs must be preserved.

## 5. Progress and continue watching

### Keys / Room

- Room database version remains **v1**; no migration was added.
- `WatchHistoryEntity` columns remain:
  `id`, `title`, `posterUrl`, `currentPosition`, `seasonIndex`, `episodeIndex`, `isFavorite`.
- Canonical TMDb keys:
  - movie: `tmdb:movie:<id>`
  - series episode: `tmdb:tv:<id>:sXXeYY` (minimum 2-digit padding)
- `TmdbLibraryStore` owns movie/episode progress and favourites.
- `SeriesResumeStore` records the last-opened episode separately from verified position.
- `ArchiveProgressStore` remains the archive/M3U progress path.

### Home “İzlemeye Devam Et”

- `CatalogHomeActivity` combines:
  - `continuingMovies`,
  - `continuingEpisodes`,
  - legacy/source cards.
- Episode cards are reduced to one per series by `SeriesContinuePicker`:
  - last-opened episode from `SeriesResumeStore` wins,
  - otherwise highest season/episode is a deterministic fallback.
- The continue rail uses three-across card sizing so a movie card and a series card can both be
  visible.
- Home card carries series id + season + episode + verified position into
  `TmdbSeriesDetailsActivity`; the detail screen selects that episode and starts playback at the
  verified position.
- TMDb metadata failure does not hide the card: stored title/poster (or the normal placeholder) is
  used. No synthetic metadata is created.
- Movie `Yıldızlararası · 23:17` continue card is a required regression.
- FullHD film progress and Diziyou episode progress are isolated by their own keys.

## 6. Next episode

- `data/library/EpisodeNavigation` computes previous/next season/episode boundaries.
- `WebPlaybackActivity` exposes a native, D-pad-reachable **Sonraki Bölüm** button.
- Result handoff:
  - `WebPlaybackActivity.RESULT_NAV = "web.playback.nav"`
  - `NAV_NEXT = "next"`
- `TmdbSeriesDetailsActivity` receives the result, resolves the exact next episode, discovers its
  own page, and starts it. It never reuses the previous episode URL.
- Current episode position is saved before leaving.
- Target episode uses its own saved progress when available; otherwise starts at zero.
- Last-episode and real multi-season boundary remain open tests.

## 7. Subtitles

- Provider player pages expose public `trUrl` / `enUrl` VTT URLs.
- `ui/web/WebVttParser` parses WebVTT cues (BOM tolerated, malformed timings skipped).
- `WebPlaybackActivity` validates:
  - `https`,
  - host `storage.diziyou.one`,
  - path `/subtitles/...`,
  - `.vtt` suffix.
- A native overlay shows the active cue by matching the player's current time.
- Native **Altyazı** button cycles `Türkçe → English → Kapalı`.
- Provider video.js text tracks are disabled while the native overlay is in control to avoid
  duplicate subtitles.
- HTML5 `video.textTracks` has been observed empty while video.js exposes remote tracks; the native
  overlay is therefore the reliable render path.
- English provider VTT emits a video.js/Chrome parsing warning (files carry a UTF-8 BOM); the
  BESWatch parser strips the BOM and loads the cues. This is not an app-side parser failure.
- Audio-language and quality menus remain provider-only and are **UNSUPPORTED** in the BESWatch
  native controls.

## 8. Debug / Release

- Production classes are in `app/src/main`.
- Debug-only probes/harnesses live in `app/src/debug` and are excluded from Release:
  - `DiziyouProbeActivity`
  - `ControlledSubtitleActivity`
  - other controlled/probe activities.
- `app/src/debug/AndroidManifest.xml` only adds debug activities.
- Release dex must contain zero debug harness classes.
- Release is currently unsigned; signing keys must never be committed.

## 9. Build and test commands

Run from the repository root with the project JDK/Gradle wrapper:

```powershell
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:lintDebug
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:assembleRelease
.\gradlew.bat :app:assembleDebugAndroidTest
```

Useful focused checks:

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests "com.beswatch.app.ui.web.WebVttParserTest"
.\gradlew.bat :app:testDebugUnitTest --tests "com.beswatch.app.data.library.SeriesContinuePickerTest"
```

Do not assume a new dependency or SDK upgrade is allowed. Preserve the existing Gradle/AGP setup.

## 10. Playback baseline at `bbc55a7`

These results precede UI 01–06. UI verification is listed separately below.

- Unit tests: **838/838 PASS**.
- Debug build: **PASS**.
- Release build: **PASS** (unsigned).
- Lint: **0 errors, 316 warnings**.
- AndroidTest APK: compiled.
- FullHD real movie playback and resume: **PASS**.
- Diziyou real episode playback and resume: **PASS**.
- Episode 1 → Episode 2 transition: **PASS**.
- Turkish/English subtitle visibility: **PASS**.
- Home movie/series continue: **PASS**.
- TV emulator final install: **PASS**.
- Physical Android TV: **NOT RUN** (no physical device test has been performed).
- Pixel 8a final-code install: **NOT RUN**; an earlier baseline install passed.

Known evidence is under `docs/evidence/phase5b10.1-*`, `phase5b10-*`, and
`docs/evidence/phase5b9-diziyou-*`. `docs/CURRENT_STATE.md` is the compact operational source of
truth; historical snapshots are in `docs/archive/`.

## 11. Known technical gaps / risks

- English provider VTT warning is provider/video.js side; visible rendering passes.
- Controlled VTT harness uses a local audio/media timeline, not a local video file.
- Automatic next episode and real last-episode/season-boundary transition are not verified.
- Archive playback smoke is open; M3U has prior PASS.
- Audio-language/quality native controls are unsupported.
- Release signing, physical remote/TalkBack and QA/PO are open.
- Data-safety verification: focused **38/38 PASS** (FilmSourceStore 10, SiteSourceStore 10,
  TmdbMovieDetailsActivity 18); full unit suite **882/882 PASS**; Debug **PASS**. Release and
  AndroidTest were not re-run for the data-safety checkpoint.
- BUL-01 verification: focused **17/17 PASS**; full unit suite **867/867 PASS** after removing 21
  tests that belonged only to the obsolete SourceManagementActivity. Debug **PASS**, Release
  **PASS** (unsigned), AndroidTest compile **PASS**. TV 720p source management and Pixel 8a
  screen/form/touch/Back **PASS**. Five TV sources remained intact; tablet/instrumentation NOT RUN.
- BUL-02 verification: focused **31/31 PASS**; full unit suite remains **867/867 PASS** with no
  tests removed; Debug **PASS**, Release **PASS** (unsigned), AndroidTest compile **PASS**. TV 720p
  and Pixel 8a series/season/episode selection **PASS**; real playback/Next Episode/live resume,
  tablet and physical TV are **NOT RUN**. The four deleted files had no remaining Kotlin/XML/test/
  navigation reference.
- BUL-03 verification: focused catalog/Home **90/90 PASS**; full unit suite **867/867 PASS**; Debug
  **PASS**, Release **PASS** (unsigned), AndroidTest compile **PASS**. TV 720p and Pixel 8a Home/
  Keşfet/Filmler/Diziler/Listem, film/series detail and Back **PASS**. Six dead XMLs, 3 strings,
  8 dimension entries and the unused `CatalogNavigationItem.Television` child style were removed
  (176 lines); parent style and active catalog resources remain.
- BUL-03 lint: **FAIL** with the same 5 UI 05/06 `UseAppTint` errors and 287 warnings; no new
  BUL-03 error. `catalog_detail_metadata` remains an unused-resource warning outside the requested
  set. Real playback/Next Episode/live resume, tablet, physical TV and instrumentation are NOT RUN.
- BUL-05 verification: focused **16/16 PASS** (Unified 10, deduplicator 6); full **877/877 PASS**;
  Debug **PASS**, Release **PASS** (unsigned), AndroidTest compile **PASS**. TV 720p and Pixel 8a
  source-management basics **PASS**; the real device five-source data had no duplicate pair. The
  duplicate scenario is covered by isolated Robolectric stores. Real playback/Next Episode/live
  resume, tablet, physical TV and instrumentation are **NOT RUN**. Lint was not rerun for BUL-05.
- BUL-05 display policy: SiteSourceStore is canonical when a legacy `SourceRegistryStore` WEB row
  matches by HTTPS/allowed host/default port/exact path with no query/fragment. Different paths,
  queries, hosts or separate site IDs remain separate; filters/counts are after dedupe. Hidden
  legacy data is never migrated, rewritten or deleted, and deleting the site can reveal it again.
- Retain `Series`, `Season` and `Episode` in `data/model/MediaModels.kt`: `Series` is used by
  `ExoPlayerManager` and the model types remain live. Retain `EpisodeNavigation`,
  `EpisodeTitleFormatter`, `ItemTmdbEpisodeBinding` and `TmdbSeriesDetailsActivity`.
- Season-label mojibake was fixed separately after BUL-16; see §20. The formatter and navigation
  remain unchanged.
- BUL-07 verification: focused **57/57 PASS**, full unit suite **888/888 PASS** at its checkpoint,
  Debug **PASS**. TV 720p Home showed `Lost Ollie · S1E2`; the old device Room row
  `Lost Ollie Â· S1E1` was preserved. Real video/audio, Next Episode and live resume were **NOT RUN**.
- The title formatter must not use a broad strip of `Â`/`Ã`/`·`. It only recognizes exact known
  legacy separators plus a valid `S<number>E<number>` marker. The separate S0 display label is fixed
  by normalizing only the exact TMDb mojibake value; see §20.
- TV 720p data-safety smoke: active FullHD enabled Play/Continue, disabling it disabled both,
  re-enabling restored both; site was restored to enabled afterwards. UI 07.1 selector still opened.
- Lint is **PASS after BUL-16: 0 errors, 287 warnings**. The historical BUL-03 run had the 5
  `UseAppTint` errors in `activity_tmdb_search.xml` and `dialog_unified_source_edit.xml`; those were
  fixed. Do not report the remaining warnings as errors or bulk-clean them.
- S0 label fix verification: focused **20/20 PASS**, full **878/878 PASS**; Debug/Release/AndroidTest
  **PASS**; lint **PASS — 0 errors, 287 warnings**; TV 720p and Pixel 8a **PASS**. Real playback,
  Next Episode, live resume, tablet, physical TV/1080p/4K and instrumentation: **NOT RUN**.
- Data-safety NOT RUN: physical Android TV/remote, 1080p/4K, dedicated tablet AVD, real video/audio
  proof, playback-failure/alternate-source retry, live disabled/deleted provider end-to-end,
  provider change while the selector is open, corrupt-site device run, mobile device regression,
  Diziyou/Next Episode live regression, Archive smoke and independent Tester/PO.
- BUL-07 NOT RUN: real video/audio playback, Next Episode and live resume, plus mobile/tablet,
  physical TV and 1080p/4K verification. Old buggy rows are not rewritten in bulk.
- BUL-01 NOT RUN: instrumentation execution, tablet AVD, physical TV/1080p/4K. The removed activity
  must not be re-declared or linked from new code.
- BUL-02 NOT RUN: real video/audio playback, Next Episode, live resume, tablet AVD, physical
  TV/1080p/4K and instrumentation execution. The active episode selector was not rewritten.
- BUL-03 NOT RUN: real playback, Next Episode, live resume, tablet AVD, physical TV/1080p/4K and
  instrumentation execution. `catalog_detail_metadata` remains an unused-resource warning.
- BUL-05 NOT RUN: real duplicate-store device verification, real playback, Next Episode, live
  resume, tablet AVD, physical TV/1080p/4K and instrumentation execution.
- `Room v1` and all existing user data must remain untouched.
- Do not introduce a new WEB provider, decoder, torrent stack or playback engine.

## 12. UI checkpoint and next scope

- UI 01–06 shipped at checkpoint `6e860f9`: shared TV rail, Home shelves in Continue / Keşfet /
  Filmler / Diziler / Listem order, server-side TMDb filters, attribution, shared search and the
  unified source screen. Earlier focused evidence remains in the UI 01–06 records and local
  `.gradle` artifacts.
- **UI 07 shipped** in the current local checkpoint: simplified film detail, priority Continue
  action, compact secondary/source actions, removed redundant “Film Kaynakları” heading, preserved
  poster/backdrop/metadata, D-pad focus and phone responsive layout. Playback/favourites/progress
  code was not rewritten.
- **UI 07.1 shipped** in the same local checkpoint:
  - TV-only `TvSourcePickerDialog`; selection flow
    **Kaynaklarda Ara → Kaynak Seç → Bu Kaynaktan İzle → mevcut WebPlaybackActivity**.
  - One/multiple/no-source states; source name, short URL, `WEB` type, film-match status and
    “playback not tried” status; D-pad selection and focus restoration.
  - Detection is `Configuration.UI_MODE_TYPE_TELEVISION`, not screen width. Phone/tablet retain the
    existing technical search dialog and responsive film detail.
  - `FilmSourceStore` stores the discovered candidate by `tmdbId:providerId`; no Room schema or
    migration changed. Next visit can use Play/Continue without re-discovery.
  - TV permits a validated film-matched source attempt without the manual confirmation gate;
    `playbackUserConfirmed`/`playbackTechnicallyConfirmed` are not synthesized. Page opening is not
    proof of successful video playback.
  - Advanced `FilmSourcesActivity` test/verify/edit/delete operations remain available.
- Verification for the UI checkpoint: UI 07.1 focused **16/16 PASS**, Debug/Release **PASS**
  (Release unsigned), AndroidTest compile **PASS**, TV 720p and Pixel 8a **PASS**. Later checkpoints
  supersede the counts: data safety **38/38 focused, 882/882 full**; BUL-07 **57/57 focused, 888/888
  full**; BUL-01 **17/17 focused, 867/867 full**; BUL-02 **31/31 focused, 867/867 full**; BUL-03
  **90/90 focused, 867/867 full**; BUL-05 **16/16 focused, 877/877 full**; S0 **20/20 focused,
  878/878 full**; UI 08 B+ **20/20 focused, 883/883 full**. Debug passes; see §11. Lint is
  **PASS: 0 errors, 295 warnings** at UI 08 B+; see §22.
  Evidence: `docs/evidence/ui07-*.png`, `docs/evidence/ui071-*.png` and `.gradle/beswatch-ui08/validation.md`.
- BUL-07 completed after data safety; see §14. BUL-01 completed after BUL-07; see §15. BUL-02
  completed after BUL-01; see §16. BUL-03 completed after BUL-02; see §17. BUL-05 completed after
  BUL-03; see §18. BUL-16 completed after BUL-05; see §19. S0 completed after BUL-16; see §20.
  UI 08 B+ completed after S0; see §22. Next work: UI 08.4 live playback, only when requested.

## 13. Source data safety — BUL-06 / BUL-04

- **BUL-06 fail-closed writes:** `read()` retains tolerant display behavior, but all writes use
  `readForWrite()` with strict document decoding. Malformed JSON, unsupported version,
  document/entry limits, invalid/duplicate rows and wrong preference types return `Result.failure`
  before `write()`. Original bytes remain; there is no reset, repair or silent success.
- BUL-06 explicitly covers film `upsert`, `upsertDiscovered`, `delete`,
  `markPlaybackUserConfirmed`, `seedLegacy`; and site `upsert`, `delete`, `setEnabled`,
  `setCategories`. Valid empty stores/documents still allow writes.
- **BUL-04 provider eligibility:** `FilmSource.providerId` maps to `SiteSource.providerId`; no host
  or title guessing. A discovered film source requires a matching enabled site row. Disabled or
  deleted providers are excluded from `tvSourcesFor`/`playableSource` and rechecked in
  `openFilmSource()` immediately before playback.
- A missing site document means fresh install/legacy and fails open. An unreadable/corrupt/wrong-type
  site registry also fails open and is not evidence of deletion. A valid empty document, or a valid
  document with no matching provider row, means removal/disable.
- `origin=MANUAL` bypasses site eligibility; `origin=DISCOVERED` follows it. `seedLegacy` creates
  MANUAL rows. Site state is read-only for film rows: no flags are changed and re-enabling restores
  availability. FilmSource rows are never deleted because a site is disabled/deleted.
- Verification: focused **38/38 PASS**, full **882/882 PASS**, Debug **PASS**. TV 720p active →
  disabled → re-enabled Play/Continue transitioned as expected; UI 07.1 selector still opened.
- Open risks: valid-registry/no-row may block an imported DISCOVERED legacy row; corrupt registry
  fails open so disabled sites cannot be enforced until repaired; modal-open provider-change race
  has a code guard but was not live-tested; real video/audio and mobile-device runs are NOT RUN.
- Room v1, UI 01–07.1 layouts, WebPlayback, resume/favourites, provider flags and applicationId must
  remain unchanged by further work.

## 14. Episode titles — BUL-07

- `EpisodeTitleFormatter` is the single formatter for new episode titles and compatibility cleanup:
  `format(seriesTitle, season, episode, episodeName?)`, `baseTitle(storedTitle)` and
  `continueTitle(storedTitle, season, episode)`.
- New titles use the existing `Series · S1E2` format, preserve Turkish/Unicode and optional episode
  names, and keep the existing non-zero-padded season/episode numbering. Empty episode names do not
  add a trailing separator.
- Historical Room rows are not deleted, migrated or bulk-rewritten. `baseTitle` only removes a
  suffix when an exact known legacy mojibake separator (or the normal `·`) precedes a valid
  `S<number>E<number>` marker. It must not strip arbitrary `Â`, `Ã` or Turkish characters.
- `WebPlaybackActivity.progressTitle()` and `CatalogHomeActivity` both use the formatter; the old
  broad `[·ÂÃ]` regexes are removed. Existing records such as `Lost Ollie Â· S1E1` remain intact and
  render as `Lost Ollie · S1E1`/`Lost Ollie · S1E2` on the Home path.
- Tests: `EpisodeTitleFormatterTest` 5, `TmdbSeriesLibraryStoreTest` 6, `TmdbSeriesDetailsActivityTest`
  14, `TmdbHomeRailsTest` 32; focused **57/57**, full **888/888**, Debug **PASS**. TV 720p Home title
  PASS; real playback/Next Episode/live resume NOT RUN.
- Open: the separate season-label mojibake comparison in `TmdbSeriesDetailsActivity` remains; other
  unknown legacy mojibake variants are intentionally not guessed.

## 15. Source management cleanup — BUL-01

- Removed `SourceManagementActivity`, the `SourceRegistryAdapter` class, both
  `activity_source_management.xml` variants, `dialog_source_add.xml` and
  `SourceManagementActivityTest` (21 tests). The manifest declaration was removed.
- Active source management is `UnifiedSourcesActivity`. `FilmSourcesActivity` remains the separate
  debug film-source tool; `SourceHealthText`, stores, analyzers and the live dialogs/item layout
  remain. No production or user-data write path was changed.
- `SourceCardText` was still used by `UnifiedSourcesActivity` from the old adapter file. It was moved
  unchanged to `ui/SourceCardText.kt`; this is a live dependency, not dead code.
- Only 73 verified-orphan resource entries were removed (22 old form/filter strings, 20 legacy
  `registry_*` strings, 1 color, 30 dimension entries). Live `source_management_*` names were not
  renamed; `item_source_registry.xml` and all live modal/layout resources remain.
- Verification: focused **17/17**, full **867/867** (888 − 21 obsolete tests), Debug PASS, Release
  PASS (unsigned), AndroidTest compile PASS. TV 720p: five sources intact, filters/menu/details/form/
  M3U/Archive/Back/D-pad PASS. Pixel 8a screen/form/touch/Back PASS. Tablet/instrumentation NOT RUN.
- Do not re-add the removed activity or add a new source-management implementation. Keep
  `applicationId`, Room v1, BUL-04/BUL-06/BUL-07 behavior and the active UI 06 screen intact.

## 16. Episode bottom sheet cleanup — BUL-02

- Deleted `ui/bottomsheet/EpisodeBottomSheet.kt`, `ui/adapter/EpisodeAdapter.kt`,
  `layout/layout_episode_bottom_sheet.xml` and `layout/item_episode.xml` (**149 lines**). The only
  references were inside this four-file cluster; no manifest, Kotlin, XML, navigation, ViewBinding,
  reflection, debug/release or test reference remained.
- Active series detail remains `TmdbSeriesDetailsActivity` with `ItemTmdbEpisodeBinding`, season
  switching, episode rows, D-pad selection, source discovery and Back. `EpisodeNavigation`,
  `EpisodeTitleFormatter`, `TmdbLibraryStore`, `SeriesResumeStore`, Diziyou discovery,
  WebPlaybackActivity, ArchivePlayerActivity, Media3, subtitles, Next Episode and resume are kept.
- `Series`, `Season` and `Episode` in `data/model/MediaModels.kt` are live: `Series` is used by
  `ExoPlayerManager`, and the nested models are required by it. Do not delete or rename them as part
  of an episode-sheet cleanup.
- Verification: focused **31/31 PASS**, full **867/867 PASS**, Debug **PASS**, Release **PASS**
  (unsigned), AndroidTest compile **PASS**. TV 720p and Pixel 8a season/episode selection and Back
  PASS; Home continue card `Lost Ollie · S1E2` PASS. No test was removed.
- NOT RUN: real video/audio playback, Next Episode, live resume, tablet AVD, physical TV/1080p/4K
  and instrumentation execution. The active selector was not rewritten.
- Open separately: the S0 season-label mojibake comparison still shows `Özel Gösterim`; do not fold
  that fix into an unrelated episode-sheet change.

## 17. Catalog detail resource cleanup — BUL-03

- Removed four `activity_catalog_details.xml` variants, `layout/item_catalog.xml` and
  `drawable/catalog_series_art.xml`. No Kotlin/ViewBinding/manifest/navigation/test/dynamic reference
  remained; all were self-contained dead XML resources.
- Removed `catalog_back`, `catalog_unavailable`, `catalog_detail_notice`; eight
  `catalog_detail_art_width/height` entries across the four values variants; and the unused child style
  `CatalogNavigationItem.Television`. Total **176 lines** removed; no test removed.
- Preserve the parent `CatalogNavigationItem` style (used by active `activity_catalog_home.xml`), all
  live `catalog_*`/`filmhub_*` resources, Home/Keşfet/Filmler/Diziler/Listem, poster grids and TV nav.
- Verification: focused catalog/Home **90/90 PASS**, full **867/867 PASS**, Debug PASS, Release PASS
  (unsigned), AndroidTest compile PASS. TV 720p and Pixel 8a Home/sections/film/series detail/Back
  PASS. Its historical lint run had the same 5 UI 05/06 `UseAppTint` errors and 287 warnings; BUL-16
  later cleared the errors. `catalog_detail_metadata` is an unresolved unused-resource warning
  outside this scope.
- NOT RUN: real playback, Next Episode, live resume, tablet AVD, physical TV/1080p/4K and
  instrumentation execution. Do not remove the parent style or active catalog resources in follow-up.

## 18. Duplicate WEB sources — BUL-05

- `UnifiedSourcesActivity.render()` applies `LegacyWebSourceDeduplicator.withoutSiteDuplicates` to the
  legacy rows only. `SourceRegistryStore` and `SiteSourceStore` remain separate and untouched; no
  migration, merge, rewrite or auto-repair exists.
- Matching is conservative and display-only: HTTPS, an allowed host, default port, exact normalized
  path and no query/fragment. Different hosts/paths/queries and separate site provider/source IDs stay
  separate; site-site rows are never collapsed.
- The SiteSourceStore card is canonical for name, categories, enabled, details, menu, edit, toggle,
  delete and connection check. Hidden legacy metadata is not copied or mutated. Filters/counts run
  after dedupe. Deleting the site can reveal the preserved legacy card; no automatic loop.
- Verification: `UnifiedSourcesActivityTest` 10 and `LegacyWebSourceDeduplicatorTest` 6 = focused
  **16/16 PASS**; full **877/877 PASS**; Debug **PASS**, Release **PASS** (unsigned), AndroidTest
  compile **PASS**; TV 720p/Pixel 8a basic source management **PASS**. The real TV data had five
  distinct sources and no duplicate pair; duplicate behavior is covered by isolated Robolectric data.
- NOT RUN: real duplicate-store device verification, real playback, Next Episode, live resume, tablet,
  physical TV/1080p/4K and instrumentation. BUL-04/BUL-06/BUL-07 and store formats are unchanged.

## 19. AppCompat tint lint — BUL-16

- Replaced five `android:tint` attributes with `app:tint`: four in `activity_tmdb_search.xml`
  (`tmdbSearchBack`, search field icon, clear button, empty-state icon) and one in
  `dialog_unified_source_edit.xml` (close button). Added the required `xmlns:app` namespace to the
  dialog. No view types, drawables, colors, state-lists, `src`/`srcCompat` or hierarchy changed;
  no `tools:ignore` or suppression was used.
- `lintDebug` is **PASS: 0 errors, 287 warnings**. Remaining warnings are intentionally not cleaned.
  Full unit suite **877/877 PASS**; Debug PASS, Release PASS (unsigned), AndroidTest compile PASS.
  TV 720p and Pixel 8a search/source-form regressions PASS.
- NOT RUN: tablet AVD, physical TV/1080p/4K, real network search/playback and instrumentation.
  BUL-04/BUL-06/BUL-07, source data, Room v1 and applicationId are unchanged.

## 20. S0 special season label

- `TmdbSeriesDetailsActivity.seasonLabel` previously compared against a doubly-encoded literal that
  never matched TMDb's `"\u00C3\u2013zel G\u00C3\u00B6sterim"` (UTF-8 mojibake of `Özel Gösterim`).
  It now maps only that exact value, only for season number 0, to `"\u00D6zel G\u00F6sterim"`.
- The Mentalist renders `S0 | Specials | Özel Gösterim | 2`; S1/S2 labels, order and episode lists are
  unchanged. The English `Specials` base is retained; UI 08 may evaluate localized wording separately.
- Verification: focused **20/20 PASS** (`TmdbSeriesDetailsActivityTest` 15, `EpisodeTitleFormatterTest`
  5); full **878/878 PASS**; Debug **PASS**, Release **PASS** (unsigned), AndroidTest compile
  **PASS**; lint **PASS — 0 errors, 287 warnings**; TV 720p and Pixel 8a S0/S1/S2 regressions **PASS**.
- NOT RUN: real video/audio, Next Episode, live resume, tablet AVD, physical TV/1080p/4K and
  instrumentation. `EpisodeTitleFormatter`, `EpisodeNavigation`, resume keys, Room v1,
  `applicationId` and source stores are unchanged. BUL-04/BUL-06/BUL-07 protections and UI 08 B+ are
  preserved; see §22.

## 22. UI 08 B+ — responsive series detail

- One TMDb-backed detail for TV, phone and tablet. Wide layouts put the season pane beside full-width
  episode rows; narrow layouts use a horizontal season strip. The approved B+ hero, poster/backdrop,
  red selected season, white focus frame and resume action were retained; UI 07 film detail was not
  touched.
- UI 08.3 fixes D-pad action focus by falling back from `Activity.currentFocus` to
  `window.decorView.findFocus()` / root `findFocus()` when Robolectric or the window does not report
  the child focus. On-device current focus remains the first choice. The complete Test A flow now
  reaches play, Next Episode and the second episode's own 37.000 ms position.
  `tvPlacesEpisodeRowsBesideFullWidthSeasonControlsWithResumePresent` covers the structural 720p
  geometry; the old Robolectric viewport assertion is intentionally not reopened.
- Verification: UI 08 focused **20/20 PASS**, full **883/883 PASS**; Debug **PASS**, Release **PASS**
  (unsigned), AndroidTest compile **PASS**; lint **PASS — 0 errors, 295 warnings**; TV 720p and Pixel
  8a basic navigation **PASS**; prior 1080p TV and tablet-width simulation **PASS**. Dedicated tablet
  AVD, physical Android TV/remote, real video/audio/subtitles, live Next Episode and live resume:
  **NOT RUN**. This is a development checkpoint, not final acceptance.
- Preserved: UI 01–07.1, BUL-04/BUL-06 source safety, BUL-07 `EpisodeTitleFormatter`, S0 label fix,
  WebView/Media3 paths, Room v1, `applicationId` and user data. Tester/PO suspended.

## 23. Safe working rules

- Keep `applicationId=com.yourname.app`.
- Do not delete Room data or user progress.
- Preserve FullHD, Diziyou, M3U, source registries, favourites and the unified source screen.
- Do not commit build outputs, caches, `local.properties`, keystores, API keys or secrets.
- Work on the existing branch. Commit or push only when explicitly requested.
- `opencode.json` was removed as unused; no active build/script/CI/startup dependency was found.
  Do not restore it. Historical archive notes are not active configuration.
- Do not bypass `readForWrite()` or convert its failures into empty-list writes.
- Preserve the BUL-04 rule: MANUAL rows bypass site eligibility; DISCOVERED rows require a valid
  enabled provider, but unreadable site data fails open rather than mass-disabling candidates.
- Do not reintroduce broad episode-title stripping; use `EpisodeTitleFormatter`.
- If a check is not actually run, report **NOT RUN**, not PASS.


## docs/VALIDATION_BACKLOG.md

# Open validation backlog

Updated: 2026-12-17.
**BLOCKED** = required proof cannot currently be obtained; **NOT RUN** = not performed; **PASS** = observed
check only. Historical accepted findings are not a blanket current-APK, full-suite or media acceptance claim.

## Current: ANIME-MULTI-HOP-EXPANSION-001 CLOSED (accepted scope)

- **Kapanış (2026-12-17):** TD **APPROVED FOR SCOPED CLOSURE**; Owner Berkay yetkilendirdi. Kanıt:
  [multi-hop archive](archive/ANIME-MULTI-HOP-EXPANSION-001-2026-12-17.md) §§1–8,
  `.gradle/amh001-tv-2026-12-17/EVIDENCE.md`. Önceki ADUI/series/artwork kapanışları korunuyor; eski aktif metin §9'da.
- **Kabul:** FIFO BFS, en fazla 3 ilişki kenarı; kimlik bir kez kuyruğa girer, yüklenmiş üye derinliği sıfırlamaz.
  Eski nominal DISCOVERY_DEPTH=1 fiili mekanizma değildi; eksik devam hedefleri önceden yüklenmiş kayıtlar üzerinden izleniyordu.
  Sağlayıcı kapsamlı tam kimlik/TV-ONA/Complete kanıtı, doğrulanmış kök, tutucu ret, atomik yayın ve blocked-component veto.
  Aday denemesi başına kümülatif: 4 yeni üye, cache okuması dahil 8 ilişki işlemi, 4 metadata, 8sn; ortak Semaphore3,
  worker1+kuyruk10, tek işlem4sn, grup64, cache512/512. Global katalog bütçesi veya hard socket termination garantisi değil.
- **Kısa kabul kanıtı:** gerçek raw page0 yalnızca50021; kök47083/destek48649/50896 yok. Kayıtlı güncel TV zinciri
  47083→48649→50021→50896, köke iki hop; gerçek sol Anime menüsünde birleşik kök/dört üye/metadata/bölümler doğrulandı.
- **Tarihçe:** RED2/2 başarısız; developer ayrı sınıf koşuları28+31+27=86/86 (birleşik koşu değil);
  bağımsız birleşik fresh QA86/86 PASS exit0; review PASS; blocker yok; QA düzeltme turu0.
  Bağımsız QA MH-03/04/13/14/15 numara eşlemesi **PARTIAL**; davranış kanıtı ayrıca değerlendirildi.
- **Açık cihaz sınırları:** MH-TV-01 **PARTIAL** (doğal ilk render/regroup anı yakalanmadı); 02/04/07 **PASS**;
  03/05/06/08 **gözlenen kapsamda PASS**. Sonraki sayfada keşfedilmiş destek üye dedup'u ve deterministik
  in-flight later-hop iptal **NOT RUN**. Gelecek50896'nın gerçek generic Episode N metadata satırları medya kanıtı değil.
- **Korunan kanıt:** APK24B798C3…AA8A8; install-r/local-installed hash/imza/firstInstallTime; 12/12 MD5 aynı;
  saat1sn; sınırlı5,567 log satırında FATAL/ANR/player start0/0/0. Kapanışta yeni test/build/cihaz/ağ işlemi yok.
- **Açık bulgular:** N-1…N-5; B-1 test-kanıt sınırları; tarihsel W-1; loadManifest Elvis; üç obsolete fixture **FAIL**.
  ADUI unavailable/error/empty ve telefon/tablet **NOT RUN**; kozmetik ellipsis; paddingHorizontal API26+/minSdk24;
  NATIVE resolvedDown artefaktı/test yorum tutarsızlığı; bölüm thumbnail modeli ve Anime My List yok.
  Home artwork gözlemi ve önceki rail-focus gözlemi araştırılmadı; diğer backlog değişmedi.
- **Sınırlar:** ADUI-B1, B-1 iptal, pagination, adapter/generation, raw kimlikler, artwork loader, transport/provider,
  Room/veri ve Movie/Series sözleşmeleri korundu. production() null; ANIME-PLAYBACK-001B/STREMIO-005B **BLOCKED**;
  SEC değişmedi. Evrensel franchise/oynatma/güvenlik sertifikası yok; PO askıda.
- **Sıradaki önerilen:** **ANIME-EPISODE-ARTWORK-001 — BAŞLATILMADI**; ayrı yetkilendirme bekler.
  ANIME-HOME-ARTWORK-OBSERVATION açık; otomatik yeni paket yok.

## Previous: Stage 25 — TSFG-001, SCOPED-TRANSPORT-001, ANDROID-INSTRUMENTATION-001 CLOSED (scoped)
- Detay: `docs/archive/TRANSPORT-SECURITY-FINAL-GATE-001-2026-12-11.md`, `SCOPED-TRANSPORT-001-2026-12-11.md`, `ANDROID-INSTRUMENTATION-001-2026-12-11.md`.
## Previous: ANDROID-INSTRUMENTATION-001 — Android transport F-level evidence (CLOSED at Stage 25)

- Test-only infra recovered (androidx.test ext:junit 1.1.5 + runner 1.5.2, C7 runner → AndroidJUnitRunner,
  explicit friend path, test-only PKCS12) and a new `ScopedTransportAndroidTest` suite runs the **real**
  production transport on `emulator-5554`: **11/11 PASS** (3 developer runs + 1 independent run), F level.
  Detay: [ANDROID-INSTRUMENTATION-001 archive](archive/ANDROID-INSTRUMENTATION-001-2026-12-11.md).
- **Düzeltilen kök neden:** Stage 22’deki “androidTest derlenmiyor” bulgusu bayat Gradle daemon + eksik test
  bağımlılığıydı; `internal` görünürlüğü engel değildi (Kotlin eklentisi friend-path veriyor).
- **SEC-09 hâlâ PARTIAL (genel):** legacy `HttpURLConnection` pinsiz; ATV-07 çok-hop ve ATV-08 okuma
  sırasında expiry cihazda çalıştırılmadı; gerçek sağlayıcı yok. **Bekleyen:** Code Review (handoff §10).
  C7 legacy case boş MyList önkoşulu nedeniyle PASS değil (runner başlıyor). Gate kapatılmadı; 001F başlatılmadı.

## Previous: SCOPED-TRANSPORT-001 — CLOSED (accepted scope, 2026-12-11)
- Detay: `docs/archive/SCOPED-TRANSPORT-001-2026-12-11.md` (+ `-ANDROID-2026-12-11.md`).

## Previous: SCOPED-TRANSPORT-001 — scoped OkHttp transport + pre-connect binding (pending Code Review)

- Implementation + independent QA PASS (2026-12-11): pinned OkHttp 4.12.0, validated DNS set bound
  before connect, per-hop isolation, manual redirects, credential policy reuse, Media3 DataSource adapter.
  QA round 1 **FAILED** on a legacy redirect credential-stripping regression; recovery added a total
  fail-closed `sameRedirectOrigin` gate; **round 2: 254/254, exit 0**. Detay:
  [SCOPED-TRANSPORT-001 archive](archive/SCOPED-TRANSPORT-001-2026-12-11.md).
- **SEC-09 PARTIAL (improved):** pre-connect binding verified at controlled socket (D) and TLS (E) level;
  Android runtime (F) unverified; legacy `HttpURLConnection` path remains unpinned.
- **Bekleyen:** ayrı, bağımsız read-only Code Review oturumunda (GPT veya DeepSeek) inceleme (handoff §12) ve Owner onayı; cihaz
  doğrulaması ayrı yetki. Gate kapatılmadı; 001F ve ANIME-UNIFIED-SERIES-001 başlatılmadı.
- **Süreç:** W-1 bu pakette **önlendi** (371 dosyalık korumalı belge hash tabanı; 0 değişiklik); P-1 korundu.

## Previous: TRANSPORT-SECURITY-FINAL-GATE-001 — CLOSED (scoped, 2026-12-11)
- Detay: `docs/archive/TRANSPORT-SECURITY-FINAL-GATE-001-2026-12-11.md` (owner precedence, Referer gate, APE2-3).

## Previous: TRANSPORT-SECURITY-FINAL-GATE-001 — BLOCKED (GPT route unavailable, resolved by Owner reconnect)

- **BLOCKED before implementation (2026-12-11):** the mandated Senior Developer route
  (`senior-engineer · openai/gpt-6.1-sol#high`, OpenCode CLI) fails deterministically with
  "This ChatGPT sign-in has expired or was revoked. Connect again." (reproduced twice, incl. a minimal
  probe). No substitute model was used; no source/test changed. Detay:
  [TSFG-001 archive](archive/TRANSPORT-SECURITY-FINAL-GATE-001-2026-12-11.md).
- **Engel kaldırma:** Owner'ın OpenCode CLI'da ChatGPT'yi yeniden bağlaması (`opencode auth login`) ve
  `openai/gpt-6.1-sol#high` yolunu tek satırlık bir çalıştırmayla doğrulaması; ardından paket Stage 1'den
  sürdürülür (sınırlı prompt korunuyor).
- **Ön (doğrulanmamış) gözlemler:** HttpURLConnection tabanlı taşıma ve OkHttp/Ktor yokluğu → pre-connect
  adres bağlama ayrı mimari yetkilendirme gerektirebilir (SEC-09 PARTIAL kalır); APE2-3 büyük olasılıkla
  yeniden üretilemez (anahtarlar eviction'dan önce tombstone'lanıyor); APE3-1 ana uygulanabilir düzeltme;
  `Referer` PROTOCOL sınıfında URL gizliliği politikası gerekiyor.
- SEC sınıflandırması değişmedi; `production()` null; üretim oynatma BLOCKED; 001F başlatılmadı;
  ANIME-UNIFIED-SERIES-001 PLANNED.

## Previous: AUTHORIZED-PROVIDER-001E-3 — CLOSED (accepted scope, 2026-12-11)
- Detay: `docs/archive/AUTHORIZED-PROVIDER-001E-3-2026-12-11.md` (+ device archive).

## Accepted product-scope reference (not an open package)

ANIME-UNIFIED-SERIES-001 is CLOSED only within its accepted grouping/detail/navigation/validation scope.
The superseded planned entry and raw identity/provenance constraints are preserved in
[package archive](archive/ANIME-UNIFIED-SERIES-001-2026-12-16.md) §§15–16. No automatic next package.

## Previous: AUTHORIZED-PROVIDER-001E-3 — CLOSED (accepted scope, 2026-12-11)
- Detay: `docs/archive/AUTHORIZED-PROVIDER-001E-3-2026-12-11.md` (+ `-DEVICE-2026-12-11.md`).

## Previous: AUTHORIZED-PROVIDER-001E-2 — CLOSED (accepted scope, 2026-12-11)
- Detay: `docs/archive/AUTHORIZED-PROVIDER-001E-2-2026-12-10.md` (+ `-DEVICE-2026-12-11.md`).

## Previous: AUTHORIZED-PROVIDER-001E-1 — CLOSED (accepted scope, 2026-12-10)
- Detay: `docs/archive/AUTHORIZED-PROVIDER-001E-1-2026-12-10.md` (+ `-DEVICE-2026-12-10.md`); 174/174 QA, device 9 PASS + 1 NOT RUN.

## Previous: AUTHORIZED-PROVIDER-001D — CLOSED (scoped player bridge, 2026-12-10)
- Detay: `docs/archive/AUTHORIZED-PROVIDER-001D-2026-12-10.md`; scoped Anime candidates reach the player verifier with zero global grants.

## Previous: AUTHORIZED-PROVIDER-001C — CLOSED (authorization repository, 2026-12-10)
- Detay: `docs/archive/AUTHORIZED-PROVIDER-001C-2026-12-10.md` (+ device archive); production authority stays fail-closed.

## Earlier: AUTHORIZED-PROVIDER-001A — authority foundation PASS (archived)

- Detail and evidence: `docs/archive/AUTHORIZED-PROVIDER-001A-2026-12-10.md`; production authorization stayed blocked.

## Earlier: ANIME-PLAYBACK-001A — controlled integration; real media blocked

Accepted 2026-12-09 with independent **186/186** selected tests (21 suites), separate pinned TLS 1/1 and AP-TV-01…11.
Production owner stayed unavailable, so only unavailable-safe behaviour was proven; the `72A660E5…` artifact is
superseded by the 2026-12-10 AUTHORIZED-PROVIDER-001A build. Details, AP-01…26, AP-TV matrix and data hashes:
[ANIME-PLAYBACK-001A archive](archive/ANIME-PLAYBACK-001A-2026-12-09.md). Nothing here is a current-APK or
real-media acceptance claim; current blockers are in the Current section above.

## Historical deployment snapshot (DEVICE-001 / HARDENING-003) — archived
- Superseded; detail and screenshots kept under `docs/archive/`. Active baseline is the CURRENT_STATE checkpoint.

## TV data baseline — archived
- Historical before/after data baseline; the active baseline is the CURRENT_STATE checkpoint (registry 3/0/3/1, firstInstallTime 2026-12-03 09:30:16).

## DEVICE-001 outcome — real native TV D-pad/UI smoke (archived)
- Accepted historical TV evidence; superseded by later device archives under `docs/archive/`.

## HARDENING-004 — BUL-30/31 CLOSED (archived)
- Historical accepted TV proof; detail and screenshots live under `docs/archive/`. No re-opening implied.

## Preserved accepted results — no silent closure or re-opening

- **BUL-29 CLOSED** by discriminating tests and actual separate CLI `tester · deepseek-v4.1-flash`:
  lowercased-key strip, PolicyDataSource 7/7 + PlaybackSecurity 9/9 = **16/16**, negative gate found real
  original leak, zero corrections, automatic pinned TLS 1/1 separately. Root grant/host/HTTPS model unchanged.
- BUL-24…28 remain accepted from HARDENING-002: Boolean store outcomes, cancellation-safe dialogs, manifest
  network+parse deadline, provider-header precedence and declared bounded catalog recreation. Earlier **50/50**
  focused tests are historical targeted evidence only, not this round's full-suite or device acceptance.
- HARDENING-001 fail-closed store/read/write, format compatibility and preserved tolerant strict/write role
  stay intact. The TV loss cause **SOURCE-003 stays unproven**. Code profiles (FullHD/Diziyou/FilmDozu) are
  not silently treated as installed sources. Do not auto-repair a missing or malformed registry.
- **BUL-26 reported manifest-deadline evidence gap remains a separate verify-later note.** This deployment
  and UI smoke do not reopen, invalidate or silently close that question, and generate no new deadline proof.
- Older BUL-08…13, BUL-15 `CatalogHomeActivity` refactor, BUL-17 AndroidTest cleanup, BUL-21 folder cleanup,
  and HARDENING-001 LOW observations remain **unchanged, not asserted closed by this task**. No unrelated fixes.
- Opaque Stremio provider namespaces are kept separate from TMDb/IMDb identities; no external-identity
  conversion: opaque `kitsu:` ids, MAL/AniList/AniDB remain separate from TMDb/IMDb and exact episode names.

## Other open requirements carried forward

These remain open; they cannot be inferred as PASS from a compile, previous screenshot or unrelated targeted QA:

- Stage6 native Anime catalog/meta work is accepted for its recorded scope: real declared catalogs/meta,
  bounded timeout/disconnect, exact opaque ID/type, paging and restore. Previous bounds corrections are not reverted.
- Kitsu genre filtering and declared skip semantics were separately proven protocol-correct. For skip-ignoring
  providers dedup/no-new-id must end "More". This demonstrated graceful degradation, not universal backend support.
- `configurationRequired` is **closed as a deliberate decision**: protocol-correct skip, approved browser-configured
  URLs can still be added, in-app configuration isn't promised or silently invented. No configured deployment
  or entitlement is implied from provider installation or catalog presence.
- Earlier focused subtitle/resolver proof is retained as API/identity evidence, not first-frame or render proof.
  Live audio/format/quality switching, manual explicit override, track popup Back/timer/anchoring/recreation,
  default-cold track state and native subtitle visibility still need appropriate runtime evidence.
- Global timeout→failure and label-based Turkish selection branches are not fully observed runtime behavior.
  Socket blocking may exceed soft coroutine deadlines; compile-only checks don't resolve that limit.
- Next/last episodes, season boundaries, audio/quality/unsupported/errors, physical remote seek/back, production
  provider E2E and genuine episode-media acceptance remain open. Metadata alone cannot confirm playback readiness.
- Detailed Archive cinematic/art layout, synopsis/action focus, favorites/offline restart and phone/tablet variants
  remain independently unverified. Current empty Listem observation doesn't prove all previous Archive flows.
- My List phone/long-list/removal-return-focus and TV cold-start poster focus still need current scoped checks;
  older C7 screenshots are not proof of this approved APK's current behavior.
- Home/Keşfet/genre/paging cold/error/retry, TTL/rate-limit/exhaustion, full counts, layout comparison, real-TMDb
  focus restoration after touch→D-pad, corrected artwork/title identity and More navigation remain only partly covered.
- M3U/Tilvids Continue/search, malformed/large playlists, redirects, URL history/PiP, registry/evidence expiry
  and actual persistent catalog behavior are not comprehensively evaluated by this narrow deployment round.
- Physical TV/remote, dedicated tablet/phone hardware/TalkBack (excluded by prior user choice) remain NOT RUN.
  `TmdbSeriesListActivity` orphan keep/remove decision, legacy QA-05 ERROR and QA-07 subtitle legs stay open.
- Full suite, lint, Release, PO, unrelated low-maintenance cleanup and commits/pushes remain **NOT EXECUTED**.
  Worktree preservation means the current Device report does not delete, stage or overwrite any older edits.

## Maintenance rule

Keep active requirements and limits; add PASS only when observed with real discriminating evidence and the
actual required role. Preserve historical decisions and count/hash semantics in `docs/archive/INDEX.md`.
New focused fixes and QA correction rounds must be separately requested; never convert an unavailable device,
empty catalog, disabled source, synthetic body/preflight result or launch success into native-playback PASS.

