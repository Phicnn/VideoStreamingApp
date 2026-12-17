# AUTHORIZED-PROVIDER-001E-3 — Provider Authority & Credential Isolation

Date: 2026-12-11 · Branch `app/filmhub-new-architecture` · HEAD `3aceff4` (unchanged)
Mode: SCOPED SECURITY IMPLEMENTATION + independent QA · **PENDING INDEPENDENT CODE REVIEW**
Owner: Berkay · External Technical Director: ChatGPT · Local Task Orchestrator: DSH Main Progress
(DeepSeek V4.1 Flash, High)
Main Developer: **Kimi K3.1 Pro** (`infron/moonshotai/kimi-k3.1-pro:free`, fresh bounded DSH session,
requested reasoning High; the runtime did not expose a verifiable reasoning variant)
Recovery Developer (correction round 1): **DeepSeek V4.1 Flash, Max** (bounded DSH session)
Independent Tester: fresh `tester · opencode-go/deepseek-v4.1-flash#max` (OpenCode CLI), two rounds

## 1. Status

**CLOSED — ACCEPTED IMPLEMENTATION AND VALIDATION SCOPE. Production playback remains BLOCKED; implementation closure is not production playback certification.**

Credential classification (APE1-1), exact provider/host/role credential binding, redirect credential
confidentiality and targeted SEC-13 redaction are implemented. Production Anime playback remains
**BLOCKED**; `PlaybackCandidateProviders.production()` remains `null`. No device validation, APK build,
ADB, install or emulator operation was performed.

## 2. Confirmed initial gaps

- Header sensitivity was a short hard-coded list (`authorization`, `cookie`, `proxy-authorization`,
  `PolicyDataSource.kt:169/239`) plus a broad `X-` heuristic: unknown **non-`X-`** credential names
  could be treated as public, and provider metadata could override owner header values.
- Credentials had no explicit binding to a trusted provider identity, configuration revision, exact
  origin and request role; discovery and media credential scopes were not separable.
- Redirect destinations were admitted as network destinations, not as credential destinations.

## 3. Production changes (4 files, 1 new)

| File | Change |
|---|---|
| `data/playback/ScopedCredentialPolicy.kt` (new) | One case-insensitive five-class classifier (permitted non-sensitive protocol headers; standard sensitive headers; provider-declared custom credentials; unknown/unclassified → fail closed; prohibited transport-controlled names), HTTP-token name validation, bounded safe values, metadata merge that can add only permitted protocol headers, and per-authority-incarnation non-secret bindings. |
| `data/playback/ScopedTransportPolicy.kt` | Every scoped header decision delegates to the credential policy with live authority, exact origin and role checks; narrow injectable clock seam (`nowMillis` defaulting to `System::currentTimeMillis`) added for deterministic expiry testing. |
| `data/stremio/AnimeStreamDiscovery.kt` | Credential declarations bound only after validated trusted provider/discovery authority exists. |
| `data/stremio/AnimePlaybackOwner.kt` | Accepts trusted non-secret credential grants; provider metadata cannot introduce or override credentials. |

Nothing else changed: no docs, `AGENTS.md`, `.codex`, manifest, Room, dependencies, UI resources or
build files; the 179-entry dirty worktree was preserved and no Git command was run.

## 4. Credential classification contract (APE1-1)

- Classes: **A** permitted non-sensitive protocol headers, **B** standard sensitive headers
  (authorization, cookie, proxy-authorization and equivalents), **C** provider-defined custom
  credential headers only when declared by the trusted provider configuration, **D** unknown or
  unclassified scoped headers (fail closed unless trusted policy permits), **E** prohibited or
  transport-controlled names.
- Matching is case-insensitive on a validated token representation; conflicting case aliases are
  removed; malformed names, CR/LF and unsafe values are rejected; existing size limits and
  sensitive-header stripping are unchanged.
- Untrusted metadata or stream responses can augment only permitted protocol headers; they can never
  introduce credentials, override trusted values or reclassify a sensitive name as public.
- No global allow-list that implicitly authorizes provider credentials and no relaxation of legacy
  Movie/Series request semantics.

## 5. Binding, redirects and confidentiality

- Credentials attach only with a live validated authority context: provider namespace + trusted
  provider identity + configuration revision + lease/entitlement + exact initial origin + role.
- Provider A credentials cannot reach provider B; host A credentials cannot reach another host inside
  an otherwise valid scope; discovery and media credentials cannot cross in either direction; there
  is no wildcard destination, no application-global Anime credential and no legacy fallback.
- Redirects: destination admission stays separate from credential admission; credentials are never
  attached to redirect, segment or key requests, stripped credentials are never restored on later
  hops, and existing HTTPS/public-destination and redirect-count limits are untouched.
- Diagnostics: credential objects, grants, transport, resolved playback and diagnostics redact secret
  values; no new persistent credential record is written (verified by a preference scan in tests);
  synthetic secrets are used in every test.

## 6. Revocation compatibility

All accepted 001E-2 behaviour is preserved: synchronous invalidation, namespace generation, lease
expiry, monotonic deadline, in-flight cancellation, stale-result rejection, session isolation,
idempotent cleanup and main-thread player cleanup. Expired, revoked or configuration-obsolete
authority cannot attach credentials. No real socket, renderer, cancellation latency or buffered
playback behaviour is claimed by this package.

## 7. Verification

Developer (Kimi), mandated command — exit 0, 16 classes / **187 tests / 0 failures**, but the command
it chose omitted the modified `AnimePlaybackSelectionTest`.

Independent QA round 1 (fresh DeepSeek Max): the same suite **including** that class → **202 tests,
1 failure**, exit 1. Root cause: the fixture leased at `now = 1_000` (~epoch + 1 s) while
`ScopedTransportPolicy.forCandidate` used the wall clock, so the lease was long expired and the
policy returned `null`. A fixture clock-domain defect, not a credential leak — but the package could
not be accepted while its own modified suite was red.

Correction round 1 (Recovery Developer, DeepSeek Max): narrow injectable clock seam on `forCandidate`
(production default unchanged) plus the fixture using one realistic clock domain. Only two files
changed; no assertion relaxed; expiry, lifecycle and credential policy untouched.

Re-verification: **202/202, exit 0**.

Independent QA round 2 (fresh DeepSeek Max): **202 tests, 0 failures, 0 errors, 0 skipped, exit 0**;
the previously red class is 15/15 green; E3-01…E3-24 mapped with file:line evidence; scope limited to
the nine declared files. **QA rounds: 2 (1 correction).**

## 8. Requirement-to-test evidence (summary)

E3-01/07/12 exact authorized context only · E3-02/03 missing authority rejects before network and
credentials create no ownership/grant/lease/admission · E3-04/05 cross-provider, identity and revision
mismatch rejected · E3-06/07/08 standard and custom credential classification with case-insensitivity ·
E3-09 unknown scoped headers fail closed · E3-10 malformed/unsafe values rejected · E3-11 metadata
cannot downgrade or override · E3-13/14/15 cross-origin forwarding denied, redirect ≠ credential
authority, no restoration · E3-16/17 discovery↔media isolation both ways · E3-18/19 expired, revoked
and obsolete-configuration authority fails closed · E3-20 diagnostics expose no synthetic secrets ·
E3-21 no legacy fallback · E3-22 legacy Movie/Series contracts intact · E3-23/24 production ownership
absent and `production()` null.

## 9. Updated SEC classification

| Finding | Status |
|---|---|
| SEC-01, 02, 03, 04, 05, 08, 10, 12, 14 | CLOSED within accepted scope (unchanged) |
| SEC-06 | **PARTIAL** — credential/diagnostics improvements only; discovery integration still not end-to-end |
| SEC-07 | **PARTIAL** — scoped player boundary and candidate factory reject unscoped Anime; upstream legacy compatibility and production composition remain absent |
| SEC-09, SEC-11, SEC-15 | **PARTIAL** (unchanged; no new runtime evidence) |
| SEC-13 | **PARTIAL** — new credential paths redacted and non-persistent; pre-existing configured-URL surfaces and real socket logging unchanged |
| **APE1-1** | **CLOSED within the 001E-3 scoped credential contract**; not a claim that unscoped legacy traffic adopts the new classification |

Preserved: APD-1…5, APE1-2…4, APE2-1…5, W-1. APE2-3 remains for the Transport Security Final Gate.
No system-wide closure is claimed.

## 10. Remaining risks and deferred work

- Fixture-level evidence only: real providers, real TLS/socket behaviour, decoded media, renderer and
  device timing remain unverified.
- Discovery credential delivery is not exercised end-to-end (production composition is absent).
- Secure persistent credential provisioning for a future reference provider is a separate,
  documented requirement — no storage architecture was introduced.
- HLS sub-role architecture (APE1-2) and DNS pinning remain out of scope.

## 11. Independent Code Review handoff

Strict read-only review questions for the dedicated Code Review session (`infron/z-ai/glm-5.3:free`):

1. Trusted provider credential authority — can credentials ever attach without a live, validated
   provider identity, configuration revision and lease?
2. Provider and configuration isolation — can A's credentials reach B, or survive an invalidation?
3. Standard and custom header classification — is the five-class model complete and case-safe?
4. Unknown header fail-closed behaviour — any path that treats an unclassified header as public?
5. Case-insensitive validation — alias collisions, malformed names, unsafe values?
6. Redirect credential confidentiality — can any hop receive or restore stripped credentials?
7. Discovery/media credential isolation — any crossover?
8. Revocation compatibility — can expired/revoked/obsolete authority still attach credentials?
9. Diagnostic and secret confidentiality — any toString/log/exception/test path leaking secrets?
10. Legacy behaviour and production isolation — Movie/Series semantics untouched, `production()` null?
11. Test evidence quality — do the assertions prove the contracts, and was the omitted-class failure
    correctly fixed without weakening assertions?
12. Remaining SEC classification — is PARTIAL still honest for SEC-06/07/13?

## 11a. Independent Code Review — ACCEPTED (2026-12-11)

Dedicated Code Review DSH session (`infron/z-ai/glm-5.3:free`, strict read-only): zero confirmed
blocking findings, zero confirmed authorization bypasses, zero confirmed credential-confidentiality
defects → **APPROVE WITH NON-BLOCKING FINDINGS**. External Technical Director approved targeted device
validation. No correction is authorized in the device package.

| ID | Finding | Disposition |
|---|---|---|
| APE3-1 | Provider metadata may replace owner protocol header values, including User-Agent, Referer and Accept-family headers. | **OPEN — non-blocking, low severity**; not a proven credential leak. Tracked for the Transport Security Final Gate together with potentially sensitive URL information in protocol headers and trusted-owner precedence. |
| P-1 | The Main Developer omitted the modified `AnimePlaybackSelectionTest` from its run. | Process observation preserved; independent QA detected it, the targeted recovery fixed it, and the fresh 202/202 round is accepted. Not reopened. |

APD-1…5, APE1-2…4, APE2-1…5 and W-1 remain preserved; APE2-3 stays deferred to the Transport
Security Final Gate. **APE1-1 remains CLOSED only within the 001E-3 scoped credential contract** — not
extended to unscoped legacy traffic.

## 11b. Targeted device gate — PASS (2026-12-11)

Executor: **DeepSeek V4.1 Flash, Max** (delegated DSH session). Existing emulator `emulator-5554`
already running (nothing booted/wiped). Build `assembleDebug` **13 s**, exit 0; APK **13,397,638 B**,
SHA-256 **`bec5d08e4b6d147bfb62ea64d292542de19a6878b83f724cf907b5dec4082275`**; `install -r` Success,
on-device hash identical, signature `[7b915f8d]` and `firstInstallTime` preserved.

E3-TV-01…05 **5/5 PASS**: cold start 2056 ms; Movie "Odyssey" and Series "Stranger Things" detail
navigation with D-pad and BACK; Anime S1E2 → `Bölüm kaynağı kullanılamıyor.` with no player activity;
back to catalog byte-identical (UI-XML `f157bfd5…`, screenshot `51c6f7c9…`); 11/11 data hashes
unchanged; registry 3/0/3/1 unchanged; bounded logcat window 349.8 s with 0 FATAL / 0 ANR / 0 player
starts.

NOT RUN: provider authentication, discovery credential delivery, custom auth header transmission,
same-origin attachment, cross-origin stripping, redirect credential behaviour, credential removal
during revocation, real Media3 playback, first frame, socket/TLS cancellation, renderer termination,
measured revocation latency. Detail:
[device archive](AUTHORIZED-PROVIDER-001E-3-DEVICE-2026-12-11.md).

## 11c. Formal closure (2026-12-11)

External Technical Director decision: **APPROVED FOR CLOSURE**; Human Project Owner (Berkay)
authorized formal closure. Status:
**AUTHORIZED-PROVIDER-001E-3 — CLOSED within its accepted implementation and validation scope.**

Accepted evidence, with the QA sequence preserved exactly: Main Developer **187/187** (one modified
test class omitted); **independent QA round 1: 201/202** (fixture clock-domain failure — not a PASS);
Recovery Developer correction **202/202**; **fresh independent QA round 2: 202/202**; GLM Code Review
**APPROVE WITH NON-BLOCKING FINDINGS**; targeted device validation E3-TV-01…05 **PASS**; 11/11
user-data hashes unchanged; registry counts 3 / 0 / 3 / 1; bounded runtime observation 0 FATAL / 0 ANR.

Preserved unchanged: CLOSED within accepted scope — SEC-01, 02, 03, 04, 05, 08, 10, 12, 14; PARTIAL —
SEC-06, 07, 09, 11, 13, 15; **APE1-1 CLOSED only within the 001E-3 scoped credential contract** (not
extended to unscoped legacy traffic); **APE3-1 OPEN — non-blocking observation** (provider metadata may
replace trusted owner protocol header values; future assessment must weigh trusted-owner precedence,
Referer and other potentially sensitive URL values, and actual confidentiality implications — not a
confirmed credential leak without evidence); **P-1** process observation preserved. APD-1…5,
APE1-2…4, APE2-1…5 and W-1 preserved; APE2-3 deferred to the Transport Security Final Gate.

Remaining unverified: real provider authentication, end-to-end discovery credential delivery, real
credential transmission and stripping, real redirect credential behaviour, real Media3 playback,
buffered playback revocation, socket/TLS cancellation, renderer termination, measured revocation
latency and secure persistent credential provisioning.

`PlaybackCandidateProviders.production()` remains `null`; production Anime playback is **BLOCKED**;
STREMIO-005B is **BLOCKED — AUTHORIZED MEDIA REQUIRED**; ANIME-PLAYBACK-001B is **BLOCKED**.

## 12. Next steps

Await independent Code Review and Owner authorization. Device validation requires separate approval
after review. `AUTHORIZED-PROVIDER-001F` and the Transport Security Final Gate are **not** started.
STREMIO-005B and ANIME-PLAYBACK-001B remain **BLOCKED**; production playback remains **BLOCKED**.
