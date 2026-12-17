# SCOPED-TRANSPORT-001 — Isolated Scoped HTTP Transport & Pre-Connect Address Binding

Date: 2026-12-11 · Branch `app/filmhub-new-architecture` · HEAD `3aceff4` (unchanged)
Mode: SCOPED SECURITY IMPLEMENTATION + independent QA · **PENDING INDEPENDENT CODE REVIEW**
Owner: Berkay · External Technical Director: ChatGPT · Local Task Orchestrator: DSH Main Progress
(DeepSeek V4.1 Flash, High)
Senior Developer: `senior-engineer · openai/gpt-6.1-sol#high` (OpenCode CLI, fresh session) — **25.8 min**
Recovery Developer (correction round 1): **DeepSeek V4.1 Flash, Max** — ~12 min
Independent Tester: fresh `tester · opencode-go/deepseek-v4.1-flash#max` (OpenCode CLI) — 24.3 min + 23.3 min

## 1. Status

**CLOSED — ACCEPTED IMPLEMENTATION AND VALIDATION SCOPE (2026-12-11); Android transport validation later unblocked by ANDROID-INSTRUMENTATION-001.**

SEC-09's confirmed limitation is resolved **for the scoped transport**: the validated address set is
binding before connect, verified with controlled real sockets and controlled real TLS. The legacy
`HttpURLConnection` path remains unpinned by design, and no Android-runtime evidence exists — the overall
Transport Security Final Gate is **not** closed and no full SEC-09 closure is claimed.

## 2. Accepted Stage 19 verdicts and architecture decision

Stage 19: **A — APPROVE WITH NON-BLOCKING FINDINGS**, **B — PARTIAL / ARCHITECTURE APPROVAL REQUIRED**.
Owner approved the architecture direction: an **isolated OkHttp transport for scoped provider operations
only**; the legacy `HttpURLConnection` behaviour stays unchanged; no project-wide networking migration.

## 3. Dependency

| Item | Value |
|---|---|
| Added | `com.squareup.okhttp3:okhttp:4.12.0` (pinned), no other direct dependency |
| Compatibility | AGP 8.2.2, Kotlin 1.9.22, Java 8, compile/target 34, min 24 — resolved `org.gradle.jvm.version=8` |
| Resolution evidence | `--offline :app:dependencyInsight --configuration debugRuntimeClasspath --dependency com.squareup.okhttp3:okhttp` → exit 0, resolved 4.12.0 |
| Artifact | OkHttp JAR SHA-256 `B1050081B14BB7A3A7E55A4D3EF01B5DCFABC453B4573A4FC019767191D5F4E0` |
| Unchanged | Media3 1.2.1, AGP, Kotlin, SDK levels, signing; no second networking framework |

## 4. Architecture implemented

- **Routing:** validated scoped operations → `ScopedOkHttpConnection` (new `ScopedOkHttpTransport.kt`);
  legacy operations keep `HttpURLConnection`; invalid/missing/expired/revoked scoped authority is rejected
  and **never** falls back to legacy. A scoped transport object never implies authority.
- **Pre-connect binding (SEC-09):** one resolution through the existing conservative public-address
  policy; the whole answer set is validated (mixed/prohibited → reject); OkHttp `Dns` returns exactly the
  validated addresses; a socket guard rejects any target outside the approved set **before** `connect()`;
  the post-connect peer check is retained as defence in depth.
- **TLS:** logical HTTPS hostname preserved, platform `SSLSocketFactory`/trust/hostname verification/SNI
  untouched; no permissive trust manager, no verifier override, no raw-IP rewrite, no pinning.
- **Isolation:** per-hop client/dispatcher/pool, idle reuse disabled with eviction, `retryOnConnectionFailure(false)`,
  `Proxy.NO_PROXY`, `followRedirects(false)`, `followSslRedirects(false)`, `CookieJar.NO_COOKIES`, no
  authenticator; connections never shared across provider/authority/lease incarnation/origin/revision.
- **Extra finding and fix:** OkHttp 4.12 can still repeat a `503 + Retry-After: 0` request despite the
  retry flag; the transport suppresses the follow-up while preserving original response headers.
- **Redirects:** manual, revalidated per hop (authority, URI, host/origin, role, address binding, HTTPS,
  count limit) and credential stripping is never undone.
- **Credentials:** `ScopedCredentialPolicy` remains the single authority (five classes, unknown fail-closed,
  owner precedence, `Referer` origin/role gate); no new credential authority.
- **Cancellation:** lifecycle invalidation wired to `Call.cancel()` plus socket/stream closure and
  stale-result rejection; task cancellation is not presented as proof of socket interruption.
- **Media3:** integration at the existing DataSource boundary; open/read/close, Range/position/length,
  status/headers, streaming (no metadata size cap applied to media), timeouts, idempotent cleanup preserved.

## 5. Changes

Production (8): `data/playback/ScopedOkHttpTransport.kt` (new), `BoundedPlaybackTransport.kt`,
`ScopedTransportPolicy.kt`, `PlaybackSecurity.kt`, `data/stremio/StremioClient.kt` (scoped constructor +
transport wiring), `data/stremio/AnimeStreamDiscovery.kt`, `player/PolicyDataSource.kt`,
`app/build.gradle.kts` (pinned dependency + scoped test JVM isolation).

Tests (8): new `ScopedOkHttpTransportTest` (16), `ScopedBoundedTransportTest` (12), `ScopedTransportFixtures`,
`ScopedTlsFixture`; modified `ScopedTransportPolicyTest` (36), `ScopedCredentialPolicyTest` (14),
`ScopedTransportCancellationTest` (9), `PolicyDataSourceTest` (26).

Correction round 1 touched six permitted files only: `ScopedTransportPolicy.kt`, `PolicyDataSource.kt`,
`BoundedPlaybackTransport.kt` and three test classes.

**W-1 prevention:** a 371-file hash baseline of `docs/`, `AGENTS.md`, `.codex/`, `.dsh/`, `.opencode/`,
`opencode.jsonc` was captured before delegation and re-checked after: **0 protected files changed** by the
developer. No documentation violation this time; the developer reported documentation recommendations in
its handoff instead.

## 6. Verification

Developer: mandated command **exit 0**, 19 classes / **240 tests / 0 failures**, plus the focused
`pinnedRealTlsTest` **1/1**.

Independent QA round 1: suite green (240/240) but the tester **failed the package** on a real regression:
`ScopedTransportPolicy.origin()` is null for non-443 ports and fragments, and the new scoped helper was
used unconditionally for the **legacy** redirect credential comparison — `null != null` left
`Authorization`/`Cookie`/`Proxy-Authorization` intact across a cross-host legacy redirect.

Correction round 1 (Recovery, DeepSeek Max): new total `redirectOrigin()` + `sameRedirectOrigin()` gate
(scheme/host normalised, effective port 443/80, fragment/user-info ignored, IPv6 literals handled,
undeterminable → **fail closed**); both legacy call sites now strip unless the origins are provably equal;
`origin()`/`safeUri()` and every scoped decision left byte-identical. New tests cover non-443 ports,
fragments, uppercase/trailing-dot hosts, same-origin keep, and a scoped-redirect rejection case.

Independent QA round 2 (fresh session): forced **254/254, 0 failures/errors/skips, exit 0**; regression
fix verified at both call sites; scoped semantics unchanged; dependency check resolved only OkHttp 4.12.0.
**QA rounds: 2 (1 correction).**

## 7. Controlled transport evidence actually obtained

- Real listener on the approved loopback address received the request; a second listener on an alternate
  loopback address received **nothing** (ST-06/ST-07).
- The guard rejected alternate, unresolved and wrong-port targets **before** `connect()` (ST-08).
- Real TLS with a synthetic trusted certificate validated chain, logical `Host` and **`media.fixture.test`
  SNI**; hostname mismatch and untrusted certificate failed closed with no HTTP transmission (ST-10…ST-14).
- A blocked response read terminated through `Call.cancel()` plus socket cleanup (ST-24/ST-27).
- The loopback allowance exists **only** in the test harness; the production public-address policy still
  rejects loopback. Levels: D (controlled socket) and E (controlled TLS). **F (Android runtime) NOT RUN.**

## 8. ST-01…32 summary

PASS at B/C: ST-01, 02, 03, 04, 05, 09, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 28, 29, 30, 32.
PASS at D: ST-06, 07, 08, 27. PASS at E: ST-10, 11, 12, 13, 14.
**PARTIAL:** ST-15 (no cross-authority reuse observed, platform pooling not exhaustively exercised),
ST-23 (scoped only — legacy URL-bearing headers unchanged).
**BLOCKED:** ST-31 (real provider credential transmission — no authorized provider).
**NOT RUN:** ST-32-style Android renderer/buffer runtime behaviour (F).

## 9. Findings and classifications

| Item | Disposition |
|---|---|
| SEC-09 (scoped transport) | **Pre-connect binding implemented and verified at D/E**; Android runtime (F) unverified; legacy `HttpURLConnection` path remains unpinned by design → SEC-09 stays **PARTIAL** overall, scoped sub-contract improved |
| TFG-1 (architecture blocker) | **RESOLVED for the scoped path** by the approved OkHttp integration; legacy residual documented |
| APE2-3 | **CLOSED WITHIN EXISTING PROCESS-LOCAL CONTRACT — previous observation not reproducible** |
| APE3-1 | CLOSED within implemented scope (owner precedence preserved by the new transport) |
| APE1-1 | CLOSED within scoped credential contract (unchanged) |
| APE1-2 (HLS sub-roles) | unchanged, fail-closed |
| APE2-4 | 4096 tombstone capacity, fail-closed until process restart (unchanged) |
| TFG-2 | partially addressed: `Referer` gate preserved; other URL-bearing headers not comprehensively verified |
| W-1 | **prevented this package** (0 protected docs changed); historical recurrence preserved |
| P-1 | process observation preserved; every modified test class included in both runs |

Cumulative SEC unchanged: CLOSED (SEC-01…05, 08, 10, 12, 14); PARTIAL (SEC-06, 07, 09, 11, 13, 15).
`PlaybackCandidateProviders.production()` remains `null`; production playback **BLOCKED**.

## 10. Residual risks

Android-runtime (F) transport/TLS behaviour unverified; legacy path unpinned; `StremioClient`'s legacy JSON
path refactored onto `BoundedPlaybackTransport` (strengthened — DNS policy, redirect cap, MIME check — but
not byte-identical); legacy `Referer`/URL-bearing headers unchanged; OkHttp 503 retry workaround is a
defensive mitigation, not a guarantee; no end-to-end adapter TLS with a real provider.

## 11. Controlled playback readiness (001F)

Scoped transport now has pre-connect binding with controlled D/E evidence, credential isolation, lifecycle
integration and Media3 DataSource compatibility; remaining prerequisites are Android-runtime verification of
the scoped transport/TLS and renderer behaviour, plus secure credential provisioning and production provider
composition. 001F is **not** started.

## 11a. Stage 21 Code Review and Stage 22 Android gate (2026-12-11)

Stage 21 verdicts: **A** APPROVE WITH NON-BLOCKING FINDINGS, **B** scoped SEC-09 resolved at controlled
D/E level, **C** PARTIAL — Android transport evidence required. Findings STC-1…4 preserved; **ST-31**
corrected to “no global Anime host/credential grants created — PASS at A/B level”, with real-provider
credential transmission kept as a separate runtime limitation.

Stage 22 outcome: **application smoke PASS (ST-TV-01…04), Android transport validation BLOCKED.**
`androidTest` has no dependencies and a bare custom `Instrumentation` runner; the transport seams
(`ScopedOkHttpTransport`, `ScopedPlaybackDns`, `BoundPlaybackSocketFactory`) are `internal`, so the
actual transport cannot be exercised from `androidTest` without a production seam or approved
instrumentation dependencies plus runner configuration — and `:app:compileDebugAndroidTestKotlin`
currently fails even for a public-symbol probe. No production or test file was changed. ATV-01…10 are
**BLOCKED**; the gate is not closed. Detail:
[SCOPED-TRANSPORT-001-ANDROID](SCOPED-TRANSPORT-001-ANDROID-2026-12-11.md).

## 12. Independent Code Review handoff

For the dedicated GLM session (strict read-only): dependency suitability; scoped vs legacy routing; actual
pre-connect enforcement; DNS-to-connection linkage; multiple address attempts; proxy/retry behaviour; TLS
hostname/certificate validation; logical hostname and SNI; pooling/coalescing; redirect handling; credential
attachment/stripping; automatic headers/authentication; cancellation and resource cleanup; Media3 DataSource
behaviour; actual socket/TLS test evidence; authority contract preservation; SEC classification; 001F
prerequisites.

## 13. Evidence

`.gradle/st001-2026-12-11/` (bounded prompt, developer output, QA rounds, scope baseline hashes).
No device validation, APK build, ADB or emulator operation. Package **not** closed; 001F and
ANIME-UNIFIED-SERIES-001 not started.


## 14. Closure addendum (2026-12-11, STAGE 25)

Stage 24 Code Review: **APPROVE WITH NON-BLOCKING FINDINGS**. Technical Director: **APPROVED FOR SCOPED
CLOSURE**. Owner authorized closure. Status: **SCOPED-TRANSPORT-001 — CLOSED within its accepted
implementation and validation scope**.

Accepted evidence preserved exactly: developer 240/240, `pinnedRealTlsTest` 1/1, **independent QA round 1
FAIL** (legacy cross-host redirect credential-stripping regression — corrected, never reported as PASS),
recovery correction, **fresh independent QA round 2 254/254 PASS**, Code Review approval, controlled real
socket (D) and real TLS (E) evidence, and installed-application smoke ST-TV-01…04 = 4/4 PASS.

Corrected Android requirement classification (Stage 24, carried into closure):

| ATV | Classification |
|---|---|
| ATV-01 | PASS — F+B |
| ATV-02 | PASS — F+D |
| ATV-03 | PASS — F+D |
| ATV-04 | PASS — F+D |
| ATV-05 | PASS — F+E |
| ATV-06 | PASS — F+E |
| ATV-07 | **PARTIAL** — Android multi-hop stripping and return-to-origin restoration not fully exercised |
| ATV-08 | **PARTIAL** — direct connection cancellation and blocked-read interruption verified; end-to-end authority-triggered cancellation and expiry-during-read not verified on Android |
| ATV-09 | **PARTIAL** — isolation configuration verified; comprehensive cross-context reuse not exercised |
| ATV-10 | PASS within the reviewed fixture and production isolation scope |

So: 11/11 instrumentation methods passed, **seven** ATV categories accepted PASS and **three** PARTIAL —
ATV-01…10 is **not** a 10/10 full PASS. The Stage 22 "ANDROID TRANSPORT BLOCKED" verdict was superseded
the same day by ANDROID-INSTRUMENTATION-001; that historical state is preserved above.