# ANDROID-INSTRUMENTATION-001 — Android Test Recovery & Scoped Transport Runtime Verification

Date: 2026-12-11 · Branch `app/filmhub-new-architecture` · HEAD `3aceff4` (unchanged)
Mode: TEST-ONLY INFRASTRUCTURE + Android runtime verification · **PENDING INDEPENDENT CODE REVIEW**
Owner: Berkay · External Technical Director: ChatGPT · Local Task Orchestrator: DSH Main Progress
(DeepSeek V4.1 Flash, High)
Maintenance Developer: **DeepSeek V4.1 Flash, Max** (OpenCode/DSh delegated session) — ~40 min
Independent Tester: fresh `tester · opencode-go/deepseek-v4.1-flash#max` (OpenCode CLI) — 13.1 min

## 1. Status

**CLOSED — ACCEPTED TEST INFRASTRUCTURE AND ANDROID TRANSPORT COMPONENT VALIDATION SCOPE (2026-12-11).**

Android scoped-transport runtime evidence now exists: **11/11 instrumentation tests pass on
`emulator-5554`** (three developer runs and one independent run), exercising the **real production**
transport classes at evidence level **F (Android runtime)**. No production source, trust policy,
manifest, Room, signing or dependency version changed. The overall Transport Security Final Gate is
**not** closed.

## 2. Corrected root-cause diagnosis

The Stage 22 report blamed Kotlin `internal` visibility. That was **wrong**:

1. `:app:compileDebugAndroidTestKotlin` succeeds whenever the Gradle daemon is healthy; the earlier
   "compile failure" (including the public-symbol probe) was **stale/blocked daemon state** — a forced
   recompile after `gradlew --stop` returned BUILD SUCCESSFUL.
2. `internal` transport types **are** visible from `androidTest` in this toolchain: the Kotlin Gradle
   plugin 1.9.22 already injects a friend path for `compileDebugAndroidTestKotlin` (proved by disabling
   the explicit grant and still compiling a probe against `ScopedOkHttpTransport`/`ScopedPlaybackDns`/
   `BoundPlaybackSocketFactory`, then restoring it).

The real `androidTest` blocker was therefore **no JUnit/AndroidX test dependencies and a bare
`Instrumentation` runner** — not visibility and not production seams.

## 3. Test-infrastructure changes (test-only)

| File | Change |
|---|---|
| `app/build.gradle.kts` | `androidTestImplementation("androidx.test.ext:junit:1.1.5")`, `androidTestImplementation("androidx.test:runner:1.5.2")`; explicit `-Xfriend-paths` (main Kotlin classes) for `compileDebugAndroidTestKotlin` as a revision-proof, test-only guarantee. `testInstrumentationRunner` unchanged (`com.beswatch.app.c7.C7MyListErrorInstrumentation`). |
| `androidTest/.../c7/C7MyListErrorInstrumentation.kt` | Superclass `Instrumentation` → `androidx.test.runner.AndroidJUnitRunner`; the explicit `start()` removed (it caused “Instrumentation already started”); `onStart` delegates to `super.onStart()` when `-e class/package/annotation` is present. All legacy overrides, staged awaits, proof capture and result bundle preserved. |
| `androidTest/.../data/playback/ScopedTransportAndroidTest.kt` (new) | 11 JUnit4 tests exercising the real production transport. |
| `androidTest/assets/scoped-tls-fixture.p12` (new, 2,652 B, SHA-256 `dafcd5fe…f43a19`) | Test-only trust material (RSA 2048, SANs `media.fixture.test`, `localhost`, 3650 days). Present only in the **test APK**; never installed into a device trust store; production trust untouched. |

Resolved dependency graph (test-only): `ext:junit 1.1.5` → junit 4.13.2, hamcrest 1.3, core 1.5.0,
monitor 1.6.1, annotation 1.0.1, services:storage 1.4.2; `runner 1.5.2` → same. Nothing added to
`debugRuntimeClasspath`.

## 4. Android runtime evidence (level F)

`.\gradlew.bat -g .gradle-ci17 --console=plain :app:assembleDebugAndroidTest` → BUILD SUCCESSFUL,
test APK 401,103 B.
`adb -s emulator-5554 install -r app-debug-androidTest.apk` → Success (installed hash matches).
`adb shell am instrument -w -e class com.beswatch.app.data.playback.ScopedTransportAndroidTest
com.yourname.app.test/com.beswatch.app.c7.C7MyListErrorInstrumentation` →
**`OK (11 tests)`, 0 failures, 0 ignored**, ~0.82 s per run.

| ATV | Result | Observed |
|---|---|---|
| 01 production transport executes on ART | **PASS** | `ScopedTransportPolicy`, `ScopedAuthorityLease`, `PlaybackHostRegistry`, `ScopedPlaybackDns`, `BoundPlaybackSocketFactory`, `isolatedScopedClient` executed unchanged; revoked authority rejected before DNS/connect (0 resolutions) |
| 02 approved endpoint receives connection | **PASS** | real TCP to approved loopback listener: hits 1/1, HTTP 200 body `controlled`, `Host: logical.fixture.test:<port>`, peer `127.0.0.1` |
| 03 unauthorized endpoint prevented | **PASS** | alternate / unresolved / wrong-port rejected **before connect**; both listeners 0 accepts; socket closed |
| 04 address-set containment | **PASS** | DNS rebound to `127.0.0.2` → rejected before connect (lookups=1, accepts=0/0); mixed answers rejected |
| 05 controlled TLS success | **PASS** | HTTP 200, certificate validated against the test PKCS12, `Host: media.fixture.test`, **SNI `media.fixture.test` observed**, peer `127.0.0.1` |
| 06 TLS rejection | **PASS** | hostname mismatch → `SSLException`, 0 HTTP hits; untrusted certificate → `SSLException`, 0 HTTP hits; no insecure fallback |
| 07 redirect + credentials | **PASS (executed scope)** | same-origin gate rejects host change and https→http; scoped filter strips `Authorization`/`Cookie`/`Referer` for the redirect origin, keeps `User-Agent`; real 302 not followed (1 hit, alternate 0 accepts) |
| 08 cancellation | **PASS (blocked-read)** | 30 s blocked read interrupted in <5 s, `call.isCanceled()` true, IOException, factory closed, worker dead; expiry-during-read not reachable through the loopback harness |
| 09 connection isolation | **PASS** | `NO_PROXY`, `NO_COOKIES`, `Authenticator.NONE`, no cache, no redirects, HTTP/1.1 only, distinct pool+dispatcher per hop |
| 10 fixture isolation + fail-closed | **PASS** | production DNS/`PublicPlaybackAddress` still reject loopback/private/link-local/mixed; PKCS12 present only in the test APK; no trust-store install; `production()` null |

## 5. Existing C7 instrumentation preserved

The legacy no-argument C7 run still starts (`case_count=1`, `proof_directory=files/c7-test-proof`), and
the runner instantiates `C7MyListActivity` to RESUMED. The C7 case itself reports
`case_passed=false` at `stage=real_favorites_loaded` because MyList is empty on this device — a **data
precondition**, not a regression; no favorites were added (data-safety). Runner start = PASS, case
assertions = NOT PASS due to missing precondition. Recorded honestly.

## 6. User data and artifacts

- `shared_prefs/*.xml` (9 files): **identical** before/after. `video_app_database` and `-wal`:
  **identical**. `-shm` changed (`cb3c4d8e…` → `177d5cfc…`) because the C7 case opened Room; the file is
  the SQLite WAL shared-memory index, transient and rebuilt from the unchanged WAL — **not data loss**.
  The transport test phase left all 12 files identical.
- `firstInstallTime=2026-12-03 09:30:16` unchanged; `lastUpdateTime` unchanged; the **production APK was
  not reinstalled** (16,351,155 B, SHA-256 `83210108…3d60c1`, mtime unchanged); only the test APK was
  installed with `install -r`.
- One transient crash from the duplicate-`start()` migration attempt (14:54) — fixed; the three final
  runs produced no crash or ANR.

## 7. Findings and classification

SEC-09 scoped evidence now includes **F-level Android runtime** for pre-connect rejection, approved
connection, TLS validation/SNI and blocked-read cancellation. SEC-09 remains **PARTIAL overall**: the
legacy `HttpURLConnection` path is still outside pre-connect binding, ATV-07 multi-hop credential
restore and ATV-08 expiry-during-read were not executed on device, and no real provider exists.
Other SEC classes unchanged (CLOSED: 01…05, 08, 10, 12, 14; PARTIAL: 06, 07, 09, 11, 13, 15).
STC-1/STC-4 preserved; STC-2 improved (fixture isolation verified on-device, test asset not in the app
APK); STC-3 **resolved** (Android evidence obtained); ST-31 stays PASS at A/B with real provider
credential transmission still unverified. APE1-1/APE3-1 scoped closures, APE2-3 correction, APE2-4,
APE1-2 and TFG-2 preserved. `PlaybackCandidateProviders.production()` is `null`.

**W-1:** protected-file baseline (725 files) hash-checked after the developer run — 0 protected files
changed. **P-1:** every new/modified androidTest class was executed by both the developer and the
independent tester.

## 8. Independent QA

Fresh `tester · deepseek-v4.1-flash#max`: rebuilt the test APK (exit 0), installed only the test APK,
ran the suite → **11 tests, 0 failed, 0 ignored**; verified the tests call the real production classes;
confirmed the task diff is test-only with no production or protected-document change; confirmed the C7
runner starts while its case fails on the empty-library precondition. **QA rounds: 1, no corrections.**

## 9. Remaining limitations

ATV-07 multi-hop hop-by-hop credential restore and ATV-08 expiry-triggered cancellation of an in-flight
request are not executable through the loopback harness (production connections are bound to :443 and
production DNS rejects loopback); the C7 case needs a MyList data precondition; fixture trust is
test-specific and does not certify every production Android trust configuration; no real provider
credential transmission or playback exists.

## 10. Independent Code Review handoff

For the dedicated GLM session (strict read-only): (1) is the runner migration behaviour-preserving for
C7? (2) is the friend-path grant test-only and non-leaking? (3) are the new test dependencies test-only
and pinned? (4) do the tests exercise the real transport rather than copies/mocks? (5) is the PKCS12
asset isolated from the production APK and trust store? (6) are the ATV evidence levels honest?
(7) does any test weaken production policy? (8) is `production()` still null and legacy routing intact?
(9) are the stated residual limitations accurate? (10) what is left for 001F?

## 11. Evidence

`.gradle/instr-2026-12-11/` (prompt, tester output, instrumentation logs). Package **not** closed; the
Transport Security Final Gate remains open; 001F and ANIME-UNIFIED-SERIES-001 not started.


## 12. Closure addendum (2026-12-11, STAGE 25)

Stage 24 Code Review: **APPROVE WITH NON-BLOCKING FINDINGS**; verdict B accepted the Android transport
evidence **with explicit scope limitations**; verdict C declared it ready for a scoped closure decision.
Technical Director: **APPROVED FOR SCOPED CLOSURE**; Owner authorized. Status:
**ANDROID-INSTRUMENTATION-001 — CLOSED within its accepted test-infrastructure and Android
transport-component validation scope.**

Preserved findings: **AIC-1** redundant test-only friend-path configuration (do not refactor in closure),
**AIC-2** historical Gradle-daemon root-cause inference without the original complete diagnostics,
**AIC-3** C7 scenario assertion failure due to the reported empty-MyList precondition. **STC-2 CLOSED**
within the instrumented-test fixture isolation scope; **STC-3 RESOLVED** within the controlled Android
transport component-verification scope.

**C7 preservation (reported separately):** runner startup **PASS**; `C7MyListActivity` launch **PASS**;
C7 scenario **FAIL at `real_favorites_loaded`** because the existing user MyList was empty. The scenario
itself is **not** PASS, no favorites were added and the case was not repeated; independent C7 scenario
acceptance was never established.

Closure is limited to test infrastructure and Android transport **component** verification. It is not
certification of real provider integration, real media rendering or system-wide destination binding.