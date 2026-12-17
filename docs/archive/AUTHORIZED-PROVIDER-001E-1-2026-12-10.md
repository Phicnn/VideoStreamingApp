# AUTHORIZED-PROVIDER-001E-1 — Scoped Discovery & Transport Security

Date: 2026-12-10 · Branch `app/filmhub-new-architecture` · HEAD `3aceff4` (unchanged)
Mode: SCOPED SECURITY IMPLEMENTATION + independent QA + independent Code Review + device smoke · **PASS (device smoke included) — PRODUCTION PLAYBACK STILL BLOCKED**
Owner: Berkay · External Technical Director: ChatGPT · Local Task Orchestrator: DSH Main Progress (DeepSeek V4.1 Flash, High)
Senior Developer: `senior-engineer · openai/gpt-6.1-sol#high` (OpenCode CLI) — 24.7 min main pass + 7.1 min fixture adaptation
Independent Tester: fresh `tester · opencode-go/deepseek-v4.1-flash#max` (OpenCode CLI) — 22 min

## 1. Status

**SCOPED DISCOVERY & TRANSPORT IMPLEMENTATION READY FOR INDEPENDENT CODE REVIEW — PRODUCTION PLAYBACK STILL BLOCKED.**

The package implements scoped discovery provenance, role-aware host authorization, strengthened
DNS/connection binding, redirect role enforcement, header scope and URL redaction on the existing
transport stack. SEC-09 and SEC-13 remain **PARTIAL**. No device validation was performed: it is gated
behind the independent Code Review and Owner authorization.

## 2. Previous package closure

AUTHORIZED-PROVIDER-001D is **CLOSED**: independent Code Review (`infron/z-ai/glm-5.3:free`, dedicated
Code Review DSH session, strict read-only, HEAD `3aceff4`, worktree 169 entries unchanged) reviewed
15/15 requirements with 0 defects and 0 blocking findings → **APPROVE WITH NON-BLOCKING FINDINGS
(APD-1…5)**. Recorded in the 001D archive; no tests or sources were rerun for closure.

## 3. Changed files (14: 9 production, 5 test)

| File | Change |
|---|---|
| `data/playback/ScopedTransportPolicy.kt` (new) | Role + live-lease + header-scope admission for one request; validated peer-address comparison; fail-closed API. |
| `data/playback/PlaybackSecurity.kt` | Parsed IPv4/IPv6 classification, private/loopback/link-local/multicast/unspecified rejection, scoped HLS fail-closed when the child role is unknown. |
| `data/playback/BoundedPlaybackTransport.kt` | Per-hop scope/role validation with sensitive-header stripping and bounded redirects. |
| `data/playback/ScopedAuthorityLease.kt` | Redacted diagnostics only. |
| `data/playback/PlaybackModels.kt` | Carries the transport scope and redacted diagnostics. |
| `data/stremio/AnimeStreamDiscovery.kt` | Discovery bound to canonical snapshot, profile, current source and valid lease; unauthorized origin/identity rejected. |
| `data/stremio/AnimePlaybackOwner.kt` | Rejects Anime candidate creation from provenance-less metadata (legacy grant path closed). |
| `player/PolicyDataSource.kt` | Per-request scoped admission, header isolation, redirect/role checks in the Media3 data source. |
| `ui/archive/ArchivePlayerActivity.kt` | Minimal plumbing of the admitted scope to verifier/Media3. |
| Tests | `ScopedTransportPolicyTest` (30), `AnimeStreamDiscoveryTest` (16), `PolicyDataSourceTest` (11), and the two adapted fixtures `ProviderAuthorityContractTest` (9), `AnimePlaybackSelectionTest` (6). |

No manifest, Room, dependency, UI-resource or build-file change; `PlaybackCandidateProviders.production()`
is still `null`.

## 4. Implemented security contracts

- **Discovery provenance (SEC-06, PARTIAL):** discovery requires the canonical snapshot bound to the
  reviewed profile, the currently installed exact source, a live lease with matching revision and a
  media identity match. Installed configuration, credential, manifest capability or a returned URL
  alone authorizes nothing. Production controller wiring remains out of scope, so integration is
  partial.
- **Host-role enforcement (SEC-08):** discovery, media, redirect, segment and key roles are separate;
  cross-role reuse and unknown roles are rejected; exact-host matching only; no wildcard, no superset,
  no role escalation. Scoped HLS stays closed when a trusted child role cannot be established.
- **DNS/connection binding (SEC-09, PARTIAL):** addresses are parsed and classified for IPv4 and IPv6;
  the connected peer address is compared with the validated A/AAAA set per request and per redirect
  hop. The first TCP connect can precede the observation and Android socket pooling/platform TLS
  behaviour is not verified, so complete pinning is **not** claimed.
- **Redirects (SEC-10):** every hop validated against the redirect role and live scope; HTTPS
  downgrade rejected; loops/request limits preserved; no host expansion from `Location`.
- **Header scope (SEC-12):** sensitive headers (`Authorization`, `Cookie`, `Proxy-Authorization` and
  provider-reserved `X-` headers) are dropped for any hop that is not the exact authorized origin/role.
- **URL confidentiality (SEC-13, PARTIAL):** diagnostics are redacted and no transient stream URL or
  lease is persisted; the pre-existing configured-URL store/Intent/saved-state surfaces are unchanged.

## 5. Verification

Developer, operational command — **exit 0**:
```powershell
.\gradlew.bat -g .gradle-ci17 --console=plain -x pinnedRealTlsTest :app:testDebugUnitTest --tests "com.beswatch.app.data.playback.*" --tests "com.beswatch.app.data.stremio.AnimeStreamDiscoveryTest" --tests "com.beswatch.app.player.*" --tests "com.beswatch.app.ui.archive.ArchivePlayerAnimeActivityTest"
```
12 classes / **135 tests / 0 failures / 0 errors / 0 skipped**.

The stricter contract initially broke six dependent fixtures that still expected legacy-grant-only
Anime acceptance. They were adapted through the real provenance path with no assertion weakened — the
rejection and zero-discovery cases were asserted explicitly. After adaptation, both runs pass:

- A (above): 135 tests, exit 0.
- B: `StremioSecureMetadataTransportTest`, `StremioAnimeCatalogTest`, `StremioTurkishSubtitleTest`,
  `ProviderAuthorityContractTest`, `AnimePlaybackSelectionTest` — 39 tests, exit 0.

Independent Tester (`opencode-go/deepseek-v4.1-flash#max`, fresh session `ses_d9fdb6e3…`, 22 min):
A forced with `--rerun-tasks` (32 tasks executed, 4 m 33 s, exit 0), B executed and additionally
force-rerun, both green; **174 tests / 0 failures / 0 errors / 0 skipped**; 24/24 contract checks PASS
with file:line evidence; no assertion weakened; verdict **PASS (scoped contract)**.

Evidence limitation: unit/Robolectric/transport-fixture evidence only — not real TLS, not real media,
not a real-provider acceptance.

## 6. Cumulative SEC status (no system-wide closure claimed)

| Finding | Status |
|---|---|
| SEC-01 | CLOSED within player-admission scope |
| SEC-02, SEC-03, SEC-04, SEC-05, SEC-14 | CLOSED within the 001C scoped path |
| SEC-06 | **PARTIAL** — provenance enforced; production controller wiring out of scope |
| SEC-07 | PARTIAL — player boundary and candidate factory reject unscoped Anime; upstream compatibility unchanged |
| SEC-08 | CLOSED within the implemented role-enforcement scope; unsupported sub-roles remain fail-closed |
| SEC-09 | **PARTIAL** — peer-address binding, no proven TLS pinning |
| SEC-10 | CLOSED within the implemented redirect scope; discovery cross-host redirects remain closed |
| SEC-11, SEC-15 | **OPEN** — assigned to 001E-2 |
| SEC-12 | CLOSED within the explicitly classified header and origin/role scope |
| SEC-13 | **PARTIAL** — redaction done; legacy configured-URL surfaces unchanged |

## 7. Remaining blockers and limitations

- Production Anime playback stays fail-closed; `production()` null; no production owner composition.
- Real TLS/pinning behaviour, real media decode and real providers are unverified.
- Discovery composition is not covered end-to-end because the controller file is out of scope.
- Active playback revoke/expiry (SEC-11) and lifecycle races (SEC-15) remain open for 001E-2.
- 001D APD-1…5 remain non-blocking residual findings.

## 8. Independent Code Review handoff

Review request for the dedicated Code Review session (`infron/z-ai/glm-5.3:free`, strict read-only):

1. Does every scoped request path (discovery, media, redirect, segment, key) pass through
   `ScopedTransportPolicy`, or is any path reachable without admission?
2. Can a failed scope check fall back to an unscoped/legacy path anywhere?
3. Is the role separation complete, or can a host authorized for one role satisfy another (including
   through redirects or Media3 child requests)?
4. Is the peer-address comparison meaningful, and where can it be bypassed (connection reuse, pooled
   sockets, first-connect timing)?
5. Are IPv4/IPv6 classifications complete for private, loopback, link-local, multicast, unspecified
   and mapped forms?
6. Can a redirect cross into an unauthorized host or role without being rejected?
7. Are sensitive headers ever reachable by a non-origin host, including `X-` headers and DataSpec
   headers?
8. Do the adapted fixtures still assert the security behaviour rather than merely passing?
9. Is any production authorization or global grant introduced indirectly?
10. Do Film/Series/WEB/direct paths keep their previous behaviour?

## 8a. Independent Code Review — ACCEPTED (2026-12-10)

The dedicated **Code Review** DSH session completed its independent static review.

| Item | Result |
|---|---|
| Model / environment | `infron/z-ai/glm-5.3:free`, dedicated Code Review DSH session |
| Mode | Strict read-only |
| Branch / HEAD / worktree | `app/filmhub-new-architecture` / `3aceff4` / 172 entries, unchanged during review |
| Confirmed defects | 0 |
| Confirmed security bypasses | 0 |
| Blocking findings | 0 |
| Verdict | **APPROVE WITH NON-BLOCKING FINDINGS** |
| Test execution | none (no repeat of the 174/174 independent QA) |
| Source / documentation changes | none by the reviewer |

Non-blocking findings, preserved with their disposition:

| ID | Finding | Disposition |
|---|---|---|
| APE1-1 | Non-`X-` custom credential-bearing header names are not fully classified. | Proposed 001E-3 hardening |
| APE1-2 | Trusted Media3 HLS sub-role provenance is unavailable. | Scoped HLS stays intentionally fail-closed; separate unresolved technical requirement |
| APE1-3 | The initial TCP connection may precede peer validation; Android TLS and connection-pooling behaviour is unverified. | SEC-09 remains **PARTIAL**; no pinning claim |
| APE1-4 | Generic authorization rejection diagnostics. | Maintenance backlog |
| W-1 | Senior Developer modified operational documentation outside its permitted scope. | Corrected by the orchestrator; retained as a workflow finding |

Explicit limitations preserved: static review does not establish platform TLS, connection pooling or
connection-boundary behaviour; not every possible credential-bearing header name is proven protected;
the exact pre-change fixture baseline was unavailable to the reviewer.

## 8b. Device validation — PASS (2026-12-10)

Executor: **DeepSeek V4.1 Flash, reasoning Max** (delegated DSH subagent). Existing AVD
`Television_720p_API_30` booted without wipe or snapshot load (it was not running at start; userdata
preserved). Build 41.5 s exit 0; APK **13,397,638 B**, SHA-256
**`A1126943C1C5F7EDFE9376D7BE0E3088A5186CF84CE221A22148720294590BF3`**; `adb install -r` Success with
signature and `firstInstallTime` preserved.

DEVICE-01…10: 01 cold start 1137 ms PASS · 02 Film PASS · 03 Series PASS · 04 Anime + details PASS ·
05 S1E2 fail-closed (`Bölüm kaynağı kullanılamıyor.`, 0 player starts) PASS · 06 back/catalog restore
PASS (container-level grid focus) · 07 restart 1395 ms and repeated fail-closed PASS · 08 authorized
playback **NOT RUN** · 09 data integrity 11/11 identical and 0 FATAL/ANR/security/SQLite/player starts
PASS · 10 Home resumed PASS.

Device-internal state (discovery counters, global grants) remains **NOT VERIFIED**. Full detail:
[device archive](AUTHORIZED-PROVIDER-001E-1-DEVICE-2026-12-10.md).

## 8c. Final closure (2026-12-10)

External Technical Director verdict: **SCOPED DISCOVERY & TRANSPORT PASS — APPROVED FOR CLOSURE**,
and the Human Project Owner approved closure of AUTHORIZED-PROVIDER-001E-1. Evidence preserved
unchanged: independent QA 174/174, dedicated GLM Code Review APPROVE WITH NON-BLOCKING FINDINGS
(APE1-1…4, W-1), device validation 9 PASS + 1 NOT RUN, 11/11 identical data hashes, zero FATAL/ANR or
unexpected player launches, signing identity and `firstInstallTime` preserved, DEVICE-06 focus verified
at container level only, actual authorized playback NOT RUN. Production Anime playback remains
BLOCKED.

## 9. Next steps

Await independent Code Review and Owner authorization. Device validation follows only after that.
`AUTHORIZED-PROVIDER-001E-2` (runtime revocation and lifecycle) is **not** started.
STREMIO-005B and ANIME-PLAYBACK-001B remain **BLOCKED**.
