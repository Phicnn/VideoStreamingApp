# TRANSPORT-SECURITY-FINAL-GATE-001 — Scoped Transport Security & Replay Hardening

Date: 2026-12-11 · Branch `app/filmhub-new-architecture` · HEAD `3aceff4` (unchanged)
Mode: SCOPED SECURITY IMPLEMENTATION + independent QA · **PENDING INDEPENDENT CODE REVIEW**
Owner: Berkay · External Technical Director: ChatGPT · Local Task Orchestrator: DSH Main Progress
(DeepSeek V4.1 Flash, High)
Senior Developer: `senior-engineer · openai/gpt-6.1-sol#high` (OpenCode CLI) — first attempt **BLOCKED**
by an expired ChatGPT sign-in, resumed by the Owner; implementation run **8.5 min**
Independent Tester: fresh `tester · opencode-go/deepseek-v4.1-flash#max` (OpenCode CLI) — 10 min

## 1. Status

**CLOSED — ACCEPTED SCOPED TRANSPORT SECURITY IMPLEMENTATION AND VALIDATION (2026-12-11), after the pre-connect blocker was resolved by SCOPED-TRANSPORT-001.**

- SEC-09 / APE1-3: **BLOCKED (architecture decision required)** — no pre-connect address binding is
  expressible with the current dependency set. Pinning is **not** claimed.
- APE2-3: **NOT REPRODUCIBLE WITH SUPPLIED EVIDENCE** — no registry change needed.
- APE3-1: **corrected within the scoped credential contract** (owner precedence; augmentation ≠ replacement).
- URL-bearing protocol headers: conservative boundary applied to `Referer`.

Production Anime playback remains **BLOCKED**; `PlaybackCandidateProviders.production()` remains `null`.

## 2. Route interruption (recorded)

The mandated GPT route failed deterministically before the Owner reconnected ChatGPT in OpenCode CLI
(`This ChatGPT sign-in has expired or was revoked. Connect again.`, reproduced twice including a minimal
probe). Per policy no substitute model was used and no file changed. After the Owner's reconnect the
route probe returned `ROUTE-OK` and the package resumed with the preserved bounded prompt. Evidence:
`.gradle/tsfg-2026-12-11/`.

## 3. Pre-implementation plan (bounded, confirmed by inspection)

1. Reachable gap: `ScopedCredentialPolicy.candidateHeaders` allowed provider metadata to replace owner
   `PROTOCOL` values (`ScopedCredentialPolicy.kt:159-162`), and `Referer` was forwarded without an
   origin/role check (`:62-64`).
2. Unconfirmed risks: real socket/TLS/pooling, renderer stop and cancellation latency — not provable
   with JVM tests and not claimed.
3. Existing capabilities: five-class policy, alias rejection, origin/role-bound credential filter, live
   lease checks, monotonic expiry, redirect limits, redacted diagnostics.
4. Options: reserve normalised owner names so metadata can only add missing protocol names; gate
   `Referer` on the initial authorised origin and role.
5. Selected minimal approach: owner precedence + `Referer` context gate; no registry/transport-engine change.
6. Files: `ScopedCredentialPolicy.kt` plus four test classes.
7. Consumers: Anime candidate merge → scoped preflight/provider transport → Media3 `PolicyDataSource`;
   legacy Film/Series/WEB/direct untouched.
8. Verification: red-first boundary tests, then the mandated targeted suite.
9. Runtime limit: `HttpURLConnection` exposes no supported hook to bind the validated IP before the TCP
   connect; only the `SSLSocketFactory` hook after connect. **SEC-09 pre-connect is an architecture decision.**
10. Deferred: APE2-3 disposition (evidence-based), real TLS/socket/device evidence, production wiring.

## 4. Changes

| File | Change |
|---|---|
| `data/playback/ScopedCredentialPolicy.kt` | Provider metadata may add only **missing** protocol header names; normalised owner names can never be replaced through metadata or case aliases; invalid/empty owner values are not revived by metadata; `Referer` (and other URL-bearing protocol headers) kept only for the authorised initial origin and initial role, stripped for redirect/segment/key or another origin. |
| `ScopedCredentialPolicyTest.kt` | Precedence, augmentation, alias/classification and `Referer` boundaries. |
| `ScopedSessionLifecycleTest.kt` | Eviction-callback replay, expiry-extension attempts, 4096-tombstone capacity boundary. |
| `ScopedTransportPolicyTest.kt` | Connection/registry diagnostics carry no synthetic secrets or URLs. |
| `PolicyDataSourceTest.kt` | Media3 path: same-origin → other-origin → back must not re-send `Referer`. |

No manifest, Room, dependency, build or UI-resource change. **Process deviation:** the Senior Developer
also edited `docs/CURRENT_STATE.md` despite the explicit instruction, citing the project-wide
documentation-maintenance rule. The orchestrator replaced that section with its own authoritative text;
the recurrence of **W-1** is recorded.

## 5. Verification

Red-first evidence: the four modified test classes before the fix → **86 tests, 6 expected failures,
exit 1** (owner replacement and `Referer` forwarding were caught).

Final mandated command — **exit 0, 17 classes / 211 tests / 0 failures / 0 errors / 0 skipped**:

```powershell
.\gradlew.bat -g .gradle-ci17 --console=plain -x pinnedRealTlsTest :app:testDebugUnitTest --tests "com.beswatch.app.data.playback.*" --tests "com.beswatch.app.player.*" --tests "com.beswatch.app.data.stremio.AnimeStreamDiscoveryTest" --tests "com.beswatch.app.data.stremio.ProviderAuthorityContractTest" --tests "com.beswatch.app.data.stremio.AnimePlaybackSelectionTest"
```

All four modified test classes were included (the P-1 guard from 001E-3 was honoured).

Independent QA (`deepseek-v4.1-flash#max`, fresh, forced, 32/32 tasks executed): **211/211, exit 0**,
bounded change set verified (one production + four test files), no assertion weakened, production null.
The tester independently **downgraded TSG-04/TSG-05 to PARTIAL**, confirming that TCP target selection
and the connect-time DNS resolution stay platform-controlled, and confirmed the SEC-09 BLOCKED
disposition as honest rather than skipped.

## 6. TSG-01…28 evidence

| Level | Requirements |
|---|---|
| policy | TSG-02, 03, 04*, 05*, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 28 |
| policy / mocked | TSG-01, 06, 07, 08, 09, 10, 11, 12, 23, 24, 25, 26, 27 |
| mocked only (partial) | TSG-07/08 — hostname/cert verification and no-insecure-fallback asserted at fixture level, real TLS **NOT RUN** |
| runtime | TSG-09 pre-connect part — **BLOCKED** (SEC-09) |

*TSG-04/TSG-05: PARTIAL — the validated address set constrains peer acceptance, not the platform's
connect-time target selection.

## 7. Dispositions

| Finding | Disposition |
|---|---|
| APE2-3 (evicted-key reuse) | **NOT REPRODUCIBLE WITH SUPPLIED EVIDENCE** — `PlaybackHostRegistry.kt:54-62`: registration rejects a used key, then tombstones it, then evicts; eviction invalidates the state outside the lock; production has no `clear()`. No correction applied; boundary tests added. |
| APE3-1 (owner vs metadata protocol headers) | **CLOSED WITHIN IMPLEMENTED SCOPE** — metadata augmentation only, owner precedence enforced, alias bypass tested. |
| URL-bearing protocol headers | **PARTIAL** — `Referer` gated on the initial origin/role; other URL-semantic names stay closed; legacy unscoped forwarding is unchanged by design. |
| APE1-3 / SEC-09 | **DEFERRED — ARCHITECTURE APPROVAL REQUIRED** — pre-connect binding needs a transport/socket architecture decision or a new dependency, both excluded here. |
| APE2-1, APE2-2, APE2-4, APE2-5 | preserved unchanged (runtime evidence required / capacity bound documented and tested). |
| APD-1…5, APE1-2, APE1-4, W-1, P-1 | preserved; **W-1 recurred** in this package (documentation ownership) and is recorded. |

## 8. Cumulative SEC status

CLOSED within accepted scope: SEC-01, 02, 03, 04, 05, 08, 10, 12, 14.
PARTIAL: SEC-06, 07, 09, 11, 13, 15 — **unchanged**, including SEC-09 (no pinning claim) and SEC-13 (no
system-wide URL-confidentiality closure).

## 9. Controlled reference-provider readiness (for 001F)

- Implemented and independently verified: five-class credential model, provider/host/role isolation,
  owner header precedence, scoped admission, lifecycle invalidation/expiry/cancellation contracts,
  replay/eviction contract.
- Implemented but runtime verification required: TLS/peer enforcement on real connections, credential
  transmission, redirect behaviour, renderer stop, cancellation latency.
- Missing / blocked: pre-connect address binding (architecture decision), secure persistent credential
  provisioning, production provider composition.
- Intentionally fail-closed: unscoped Anime, unsupported HLS sub-roles, unknown headers, capacity exhaustion.

A controlled reference-provider package could proceed only with the pre-connect decision resolved or
explicitly accepted as a documented residual risk.

## 10. Independent Code Review handoff

Strict read-only questions for the dedicated GLM session: (1) DNS validation vs actual connection
selection; (2) pre-connect vs post-connect enforcement; (3) TLS hostname/certificate verification;
(4) multiple address attempts and resolution changes; (5) connection reuse/pooling; (6) redirect
destination revalidation; (7) credential transmission boundaries; (8) evicted-key reuse and replay
protection; (9) replay capacity/concurrency; (10) trusted owner header precedence; (11) URL-bearing
header confidentiality; (12) revocation/lifecycle preservation; (13) actual vs mocked transport
evidence; (14) legacy and production isolation; (15) cumulative SEC classifications; (16) controlled
reference-provider readiness.

## 11. Evidence

`.gradle/tsfg-2026-12-11/` — bounded prompt, route-blocked captures, resumed run output, QA output.
No device validation, APK build, ADB or emulator operation was performed. `AUTHORIZED-PROVIDER-001F`
and ANIME-UNIFIED-SERIES-001 remain **not started**; the package is **not** closed.


## 12. Closure addendum (2026-12-11, STAGE 25)

Stage 24 independent Code Review: **APPROVE WITH NON-BLOCKING FINDINGS**. External Technical Director:
**APPROVED FOR SCOPED CLOSURE**. Human Project Owner authorized formal closure by submitting the
closure instruction. Status: **TRANSPORT-SECURITY-FINAL-GATE-001 — CLOSED within its accepted scoped
implementation and validation scope**.

Accepted evidence preserved exactly: developer 211/211, independent QA 211/211, Code Review approval,
and the original pre-connect architecture blocker subsequently resolved by SCOPED-TRANSPORT-001
(TFG-1 → RESOLVED within the scoped pre-connect architecture and its accepted controlled verification).
The historical fails remain recorded (SCOPED-TRANSPORT-001 QA round 1 FAIL, legacy redirect
credential-stripping regression, then round 2 254/254).

Package dispositions at closure: **APE3-1 CLOSED** within the implemented scoped header-precedence
contract; **APE2-3 CLOSED** within the existing process-local replay contract (previous observation a
false positive); **APE1-1 CLOSED** within the scoped credential classification; **STC-1** remains a known
defensive 503 follow-up limitation; **TFG-2** URL-bearing header confidentiality remains open; **APE1-2**
HLS sub-role limitation, **APE2-4** replay-capacity limitation, **STC-4** provider/pooling/renderer
limitations preserved.

Closure is **not** production playback readiness, security certification, provider authentication or
media certification. `PlaybackCandidateProviders.production()` remains `null`; production Anime playback
remains **BLOCKED**.