# SCOPED-TRANSPORT-001-ANDROID — Targeted Android Transport Runtime Validation

Date: 2026-12-11 · Branch `app/filmhub-new-architecture` · HEAD `3aceff4` (unchanged)
Mode: VALIDATION ONLY — no source/test/doc change by the executor, no Git write, no uninstall,
no `pm clear`, no emulator wipe, no provider/registry change; only `assembleDebug` and four smoke cases.
Local Task Orchestrator: DSH Main Progress (DeepSeek V4.1 Flash, High)
Device Validation executor: **DeepSeek V4.1 Flash, reasoning Max** (delegated DSH session; requested Max,
runtime variant not independently verifiable)

## 0. Superseded (2026-12-11, same day)

ATV-01…10 were **unblocked** by ANDROID-INSTRUMENTATION-001: the real cause was a stale Gradle daemon plus missing JUnit/AndroidX test dependencies, not internal visibility. 11/11 Android instrumentation tests now pass at evidence level F. See [ANDROID-INSTRUMENTATION-001](ANDROID-INSTRUMENTATION-001-2026-12-11.md).

## 1. Verdict (as of Stage 22)

**SCOPED-TRANSPORT-001 — APPLICATION SMOKE PASS; ANDROID TRANSPORT VALIDATION BLOCKED.**

The installed application behaves correctly on the existing TV emulator and user data is intact, but
**no Android runtime evidence exists for the scoped OkHttp transport**: ATV-01…10 are BLOCKED by
instrumentation infrastructure limits (below). The overall Transport Security Final Gate is **not**
closed and SCOPED-TRANSPORT-001 is **not** formally closed.

## 2. Accepted Stage 21 verdicts

**A — APPROVE WITH NON-BLOCKING FINDINGS**; **B — SCOPED SEC-09 RESOLVED AT CONTROLLED D/E LEVEL**;
**C — PARTIAL / ANDROID TRANSPORT EVIDENCE REQUIRED**. Preserved findings: STC-1 (OkHttp 503 retry
mitigation is defensive, not a general follow-up guarantee), STC-2 (test-only socket/trust isolation
needs confirmation), STC-3 (Android runtime evidence missing), STC-4 (pooling, URL confidentiality,
provider composition, renderer limits).

**ST-31 corrected:** “No global Anime host or credential grants created” → **PASS at A/B level**; real
provider credential transmission remains a separate runtime limitation. The requirement text was not
altered to fit the evidence.

## 3. Android instrumentation feasibility (ATV-01…10) — BLOCKED

| Check | Result |
|---|---|
| Existing `androidTest` source set | present: `c7/C7MyListActivity.kt`, `c7/C7MyListErrorInstrumentation.kt` |
| Instrumentation runner | custom `com.beswatch.app.c7.C7MyListErrorInstrumentation` (a bare `Instrumentation()`, **not** an AndroidJUnitRunner) |
| `androidTest` dependencies | **none** — no `androidTestImplementation` at all (no androidx.test, no JUnit) |
| Transport seams | `ScopedOkHttpTransport`, `ScopedPlaybackDns`, `BoundPlaybackSocketFactory` are **`internal`** (module-private) |
| `internal` visibility from `androidTest` | not available (separate compilation unit); a probe referencing an internal symbol does not compile |
| `androidTest` compilation health | `:app:compileDebugAndroidTestKotlin` currently **fails** in this environment (task FAILED, exit 1) even for a probe touching only a **public** symbol, with no error line surfaced by the Gradle console |

Consequence: exercising the **actual** production scoped transport on-device would require at least one
of: (a) a production visibility/seam change, (b) new instrumentation dependencies and a runner
configuration change, or (c) an instrumentation harness built on the broken `androidTest` compile path.
All three are outside this package’s authorization (§6/§20: report the precise requirement instead of
modifying production or unapproved test configuration). **No production or test file was changed.**

Required to unblock (separate authorization): either a test-visible seam for the scoped transport
(e.g. an `androidTest`-visible factory) **or** approval to add `androidx.test` runner/JUnit test
dependencies plus a runner configuration, together with a fix for the current `androidTest` compile
failure. Until then ATV-01…10 remain **BLOCKED** — not PARTIAL, because no Android transport code ran.

## 4. Fixture isolation (STC-2) — static assessment

Controlled socket/TLS fixtures live only in `app/src/test` (JVM) and are compiled into the **debug unit
test** classpath, not the application APK. The loopback allowance is a test-harness constant; production
`PublicPlaybackAddress` still rejects loopback, link-local, private, multicast, unspecified and
IPv4-mapped addresses. No production trust material, certificate, network-security-config or trust-store
entry was added. This is a static (A) and fixture-level (B/C) assessment; no Android execution confirmed
it because ATV is blocked. STC-2 therefore remains **PARTIAL**.

## 5. Installed-application smoke (ST-TV-01…04) — PASS

| Case | Result | Evidence |
|---|---|---|
| ST-TV-01 installation + Home | **PASS** | `install -r` Success; `COLD`, TotalTime **2293 ms**; Home shelves render; Filmler, Diziler, Anime and Ayarlar reachable; no crash |
| ST-TV-02 Movie + Series | **PASS** | `TmdbMovieDetailsActivity` (“Avengers: Doomsday”, 2026, 2s 30dk, TMDB 7.9/10, genres, synopsis, cast, “Yetkili bir oynatma kaynağı bulunmuyor.”); `TmdbSeriesDetailsActivity` (“Simpsonlar”, 1989, 38 sezon, S1E1–S1E3); D-pad traversal and BACK verified; no playback |
| ST-TV-03 Anime safe unavailable | **PASS** | Anime → Black Clover 2nd Season → `AnimeDetailsActivity` → DOWN×3 → S1E2 ⇒ `Bölüm kaynağı kullanılamıyor.`, same activity, **no player activity**; BACK restored the catalog with **41/41 UI nodes identical** (PNG differs only by progressive poster loading); Home reachable |
| ST-TV-04 data + stability | **PASS** | 11/11 hashes identical; registry 3 / 0 / 3 / 1 unchanged; logcat window **14:06:55.724 → 14:10:31.719 (216 s)**: 0 FATAL, 0 ANR, 0 SQLite/AtomicFile, 0 `StremioSecurityException`, 0 player starts; crash buffer empty |

This smoke does **not** exercise the scoped OkHttp transport and is not Android transport evidence.

## 6. Build and installation

- `.\gradlew.bat -g .gradle-ci17 --console=plain :app:assembleDebug` → **exit 0**, **27.3 s** (no clean).
- APK **16,351,155 B**, SHA-256 **`8321010897777f2e5b316fb59f32042d7eb5e78e968baaabb64e641e813d60c1`**
  (larger than the previous 13,397,638 B artifact because OkHttp/Okio are now packaged).
- Signed `CN=Android Debug` (cert `68903065…1d1c`); package `com.yourname.app` 1.0 (1), minSdk 24 /
  targetSdk 34.
- Install Success (2.3 s); on-device `base.apk` SHA-256 identical; signature preserved;
  `firstInstallTime=2026-12-03 09:30:16` unchanged.

## 7. Deviations recorded (not failures)

Touch taps on the Anime grid only focused the RecyclerView, so the card was opened with D-pad focus +
`DPAD_CENTER`; one `DPAD_CENTER` briefly applied an “Adventure” genre filter that was reverted to
“Tüm Türler” with no persisted change; the logcat buffer was cleared once at 14:06:55 for a marker, so
the earlier smoke span is covered by the empty crash buffer plus live PID/focus checks rather than that
216 s buffer.

## 8. Findings and classifications

Cumulative SEC unchanged: CLOSED (SEC-01…05, 08, 10, 12, 14); PARTIAL (SEC-06, 07, 09, 11, 13, 15).
SEC-09 remains **PARTIAL**: resolved at controlled D/E level for the scoped path; **no Android runtime
evidence (F)**; legacy `HttpURLConnection` intentionally outside pre-connect binding.
APE1-1 / APE3-1 scoped closures preserved; APE2-3 corrected false-positive disposition preserved;
APE2-4, APE1-2, TFG-2 limitations preserved; W-1 historical findings and P-1 observation preserved.
`PlaybackCandidateProviders.production()` is `null`; production playback **BLOCKED**; STREMIO-005B and
ANIME-PLAYBACK-001B **BLOCKED**.

## 9. Evidence

`.gradle/sttv-2026-12-11/` (git-ignored): `EVIDENCE.md`, build/install logs, baseline and post MD5 sets,
launch records, screenshots and UI dumps for Home, Movie detail, Series detail, Anime catalog, Anime
detail, S1E2 result and final state.

## 10. Next steps

Separate authorization is required for an Android instrumentation path (test-visible seam or approved
instrumentation dependencies plus runner configuration, and a fix for the current `androidTest` compile
failure). Until then ATV-01…10 stay BLOCKED. SCOPED-TRANSPORT-001 and the Transport Security Final Gate
are **not** closed; 001F and ANIME-UNIFIED-SERIES-001 are not started.
