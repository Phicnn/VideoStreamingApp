# AUTHORIZED-PROVIDER-001F-DEVICE — Controlled Real Android TV Playback & Revocation

Date: 2026-12-11 · Branch `app/filmhub-new-architecture` · HEAD `3aceff4` (unchanged)
Mode: REAL-MEDIA DEVICE VALIDATION — controlled reference asset only
Owner: Berkay · External Technical Director: ChatGPT · Orchestrator: DSH Main Progress
(DeepSeek V4.1 Flash, High)
Device Validation + test-only driver: **DeepSeek V4.1 Flash, Max** (~45 min, 6 instrumentation runs)
Independent verification: fresh `tester · opencode-go/deepseek-v4.1-flash#max` — 21.4 min

## 1. Verdict

**AUTHORIZED-PROVIDER-001F CONTROLLED AUTHORIZED PLAYBACK VALIDATION PASS — PENDING TECHNICAL DIRECTOR AND OWNER CLOSURE.**

- **CONTROLLED NATIVE MEDIA3 PLAYBACK PASS** — real decoded video rendered on `emulator-5554`, first frame
  captured, **540 ms** measured position advancement anchored after that frame.
- **CONTROLLED ACTIVE PLAYBACK REVOCATION PASS** — authority revocation during continuous playback stopped
  presentation through the real lifecycle path (no `player.stop()` shortcut).
- F-TV-01…06: **6/6 PASS**, with two honestly recorded limitations (buffered-state revocation NOT RUN;
  a second composition in the same process can return `null`).

No production source was modified for this gate; `PlaybackCandidateProviders.production()` remains `null`;
general production Anime playback remains **BLOCKED**.

## 2. Installed artifact

- `.\gradlew.bat -g .gradle-ci17 --console=plain :app:assembleDebug` → **exit 0**, **26 s**, APK
  **16,351,155 B**, SHA-256 **`934fad86…63011`**, `CN=Android Debug` (`689030…1d1c`), v2.
- `adb -s emulator-5554 install -r` → **Success** (2.6 s); on-device `base.apk` hash **equals** the local
  APK; signature unchanged; `firstInstallTime=2026-12-03 09:30:16` preserved.

## 3. Test-only driver (3 files, no production change)

`androidTest/.../ap001f/Ap001fPlayerActivity.kt` (observation subclass of the real `ArchivePlayerActivity`,
delegating to `super`, observing via `PlayerView.player` + a real `Player.Listener`) ·
`Ap001fPlaybackGateTest.kt` (F-TV-01…06 driver) ·
`C7MyListErrorInstrumentation.kt` (+5/−2: substitutes the subclass **only** when the launch intent carries
`com.beswatch.app.ap001f.SUBCLASS`; the C7 default path is unchanged).

Pre-existing seams only: `installForInternalValidation()` → `prepareSession()` → `ArchivePlayerActivity`
via `EXTRA_PLAYBACK_SESSION`, the protected `createResolvedDataSourceFactory`, the protected
`watchScopedAuthority`, and the real `composition.close()` for revocation. No fake player, no fake
DataSource, no simulated Media3 events, no bypass of `ScopedPlayerAdmission`.

## 4. Device matrix

| Case | Result | Observed values |
|---|---|---|
| F-TV-01 startup | **PASS** | `CatalogHomeActivity` shown and resumed; screenshot captured |
| F-TV-02 real playback | **PASS** | first rendered frame at **3,089 ms**; baseline position **0 ms**; later **540 ms**; **advancement 540 ms**; video **640×360**, duration 30,442 ms; `factory_calls=1`; scope live; screenshot of the decoded frame |
| F-TV-03 active revocation | **PASS** | revoked at position **1,601 ms**, buffered position **10,216 ms** of **30,442 ms** (see §C1 — this does **not** prove an active HTTP call); watcher fired **+2 ms**; `PLAYBACK_FAILED reason=SECURITY`; player detached **+106 ms**; surface INVISIBLE; status “İçerik veya dosya şu anda kullanılamıyor.”; lease/scope/session gone |
| F-TV-04 paused revocation | **PASS** | paused via real `DPAD_CENTER` at **919 ms**, drift **0 ms/1.2 s**, buffered 8,707 ms; watcher **+7 ms**; detach **+165 ms**; no resume through the invalidated session |
| F-TV-05 lease expiry | **PASS** | real lease deadline = install **+59,775 ms**; rendering advanced with two production seeks; 400 ms before deadline `READY`, position **22,265 ms**, `playing=true`; expiry processed **+35 ms after deadline**; cleanup observed |
| F-TV-06 isolation/stability | **PASS** | consumed composition → `null`; revoked relaunch → `player=null`, `factory_calls=0`, watchers 0, error+retry; `production()` **null**; prefs unchanged |

Logcat window **17:10:12 → 17:13:07**: **FATAL 0, ANR 0**; 17 `BESWatchPlayback` state lines across three
session lifecycles. User data: all 9 `shared_prefs/*.xml` and 3 `databases/*` MD5s **identical** before and
after; no permanent consent, no Anime progress, no Movie/Series history contamination, no registry change
(3/0/3/1).

## 5. Independent verification (fresh DeepSeek Max)

Re-inspected the driver for fake events (none), confirmed revocation goes through
`ReferencePlaybackComposition.close()` rather than `player.stop()`, confirmed no production change and
`production()` null, rebuilt/installed the test APK and re-ran the suite: **OK (5 tests), 79.1 s**, with
independently observed first-frame/position/revocation values consistent with the report. A **second**
full-class run in the same process produced 2 failures (`installForInternalValidation returned null`) —
reproducing an **unresolved same-process repeatability failure** (see §C2 — the code has no intentional process-wide single-install contract); targeted fresh-process runs pass.

## 6. Limitations (preserved)

- **Buffered-state revocation: NOT RUN** — no legitimate seam to force `STATE_BUFFERING` deterministically;
  paused revocation and active-rendering revocation were both executed.
- Byte-exact in-flight accounting: **PARTIAL** — the earlier `buffered < duration` inference is withdrawn (§C1); no direct cancellation evidence exists.
- A second composition in one process can return `null` (2 of 3 processes during the gate); cause not
  diagnosed; production untouched; recorded as a follow-up observation.
- A missing-session launch fails closed but shows the generic `archive_player_error` text instead of
  `archive_error_unavailable` (production observation only, not fixed).
- F-10 remains PARTIAL (descriptor + MEDIA preflight, no Stremio discovery round-trip); ATV-07/09 remain
  PARTIAL; TFG-2, STC-1/4, APE1-2, APE2-4, AIC-1…3 preserved.

## 7. Evidence

`.gradle/ap001f-device-2026-12-11/EVIDENCE.md` plus `evidence/` (instrument outputs, run events and
verdicts, screenshots incl. `runD2/ftv02_rendered_video.png` showing the decoded frame, revoked/paused/expiry
states, logcat windows, base APK before/after). Package **not** closed; 001F remains open pending Technical
Director and Owner closure.

## C. Stage 29 review corrections (2026-12-16, additive)

### C1 — In-flight network activity is NOT established

The earlier reading “`bufferedPosition < duration` → network IO in flight” is **withdrawn**. A buffered
position below the media duration does not prove an active HTTP call, a blocked socket read, or any
in-flight transport operation at the moment of revocation. Stage 28 therefore does **not** establish:

- active network activity at revocation,
- authority-triggered interruption of an active read,
- observed transport/socket closure.

The separate, previously accepted Android blocked-read cancellation experiment
(ANDROID-INSTRUMENTATION-001, ATV-08 component scope) remains valid **on its own**; the two experiments
must not be combined into an end-to-end cancellation guarantee.

### C2 — Same-process composition failure is unresolved, not by design

The second full-class run in one process failed 2 of 5 tests because
`installForInternalValidation()` returned `null`. The Stage 29 review established that the current code
contains **no intentional process-wide single-install contract**, so this is an **unresolved,
non-blocking repeatability finding**, not expected behaviour. Any earlier wording that described it as
“documented single-use/one-process flakiness” is corrected here.

### C3 — Corrected evidence classification (final)

| Item | Final disposition |
|---|---|
| F-TV-01 / F-TV-02 | **PASS** |
| F-TV-03 / F-TV-04 | **PASS** for active and paused player revocation; **in-flight network cancellation NOT demonstrated** |
| F-TV-05 | **PASS** for real lease expiry during active, fully buffered playback; the reported **+35 ms** is relative to the *calculated* deadline, **not** a direct reading of the internal monotonic deadline |
| F-TV-06 | **PASS** for demonstrated one-shot composition and expired-session isolation; deterministic same-process repeatability **unresolved** |
| F-10 | **PARTIAL** — no real Stremio discovery round-trip |
| F-16 | **PASS** within controlled scoped Media3/DataSource integration |
| F-19 / F-20 | **PASS** for actual first frame and frame-anchored progression ≥500 ms |
| F-21 / F-22 | **PASS** for demonstrated player/lifecycle cleanup; active network cancellation remains **PARTIAL** |
| ATV-07 / ATV-08 / ATV-09 | **PARTIAL** |
| `STATE_BUFFERING` revocation | **NOT RUN** |

Reported timings (3,089 ms first frame, 540 ms progression, 106 ms / 165 ms detachment, +35 ms expiry) are
**individual measurements, not universal latency guarantees**.

### C4 — Independent execution history (preserved exactly)

| Run | Result |
|---|---|
| Independent full-class run 1 | **5/5 PASS**, ≈**79.105 s** |
| Same-process full-class run 2 | **5 tests, 2 failures** — **not** a PASS |
| Fresh-process targeted t05+t06 | **2/2 PASS**, ≈**65.696 s** |

A shell exit code of 0 is **not** a successful instrumentation result when the instrumentation reports
failures. The first successful independent run has **no retained complete logcat window**, so no
independently verified zero-FATAL/zero-ANR claim is made for that specific window; the 17:10:12–17:13:07
window belongs to the implementer's runs.

### C5 — Open non-blocking findings carried forward

Unsupported in-flight IO inference and missing direct cancellation evidence · unresolved same-process
composition initialization failure · test static-state dependencies and repeatability limits · pause
timing measurement limits · pause/seek fallback limits · missing explicit revoked-session relaunch
evidence beyond the demonstrated expired-session case · generic unavailable/error-message presentation
issue · `STATE_BUFFERING` revocation coverage gap. TFG-2, STC-1/4, APE1-2, APE2-4 and AIC-1/2/3 remain
applicable. C7 stays: runner startup and Activity launch accepted, scenario failure due to its empty real
MyList precondition. None of these is fixed in this closure task.

## D. Stage 30 formal closure (2026-12-16)

External Technical Director: **APPROVED FOR SCOPED CLOSURE** after accepting the Stage 28 device evidence
and the Stage 29 independent Codex Code Review (**APPROVE WITH NON-BLOCKING FINDINGS**). Human Project
Owner authorized closure by submitting the Stage 30 instruction.

**AUTHORIZED-PROVIDER-001F — CLOSED WITHIN ACCEPTED CONTROLLED REFERENCE PLAYBACK AND LIFECYCLE VALIDATION SCOPE.**

Closure does **not** establish general production provider readiness, general Anime playback readiness,
system-wide network security certification, universal cancellation guarantees or complete Stremio
integration. `PlaybackCandidateProviders.production()` remains `null`; general production Anime playback,
STREMIO-005B and ANIME-PLAYBACK-001B remain **BLOCKED**.