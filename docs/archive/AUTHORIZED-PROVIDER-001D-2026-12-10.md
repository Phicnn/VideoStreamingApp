# AUTHORIZED-PROVIDER-001D — Scoped Player Bridge

Date: 2026-12-10 · Branch `app/filmhub-new-architecture` · HEAD `3aceff4` (unchanged)
Mode: SCOPED SECURITY-CRITICAL IMPLEMENTATION + independent QA + security review + device smoke
Owner: Berkay · External Technical Director: ChatGPT · Local Task Orchestrator: root DSH session
Senior Developer: `senior-engineer · openai/gpt-6.1-sol#high` (OpenCode CLI)
Independent Tester: fresh `tester · opencode-go/deepseek-v4.1-flash` (OpenCode CLI)
Security Reviewer: GLM 5.3 (`infron/z-ai/glm-5.3:free`, read-only DSH subagent)

## 1. Verdict

**SCOPED PLAYER BRIDGE PASS — PRODUCTION PLAYBACK STILL BLOCKED.**

A valid scoped Anime candidate now reaches the existing verifier boundary with **zero global Anime host
grants**, while forged, expired, revoked, mismatched and incomplete scope is rejected without any
legacy fallback. Film/Series/WEB/direct behavior is unchanged and production authorization stays
fail-closed. No actual authorized media playback was exercised.

## 2. The gap and the change

Before this package `ArchivePlayerActivity` accepted a resolved candidate only through the legacy
global registry (`PlaybackHostRegistry.authorizedHosts`), so a scoped-only Anime candidate failed at
the player boundary even though `authorizedScopedHosts` existed (001B SEC-01).

| File | Change |
|---|---|
| `data/playback/ScopedPlayerAdmission.kt` (new, 34 lines) | Read-only admission helper. Requires ANIME kind, the exact resolver id, a non-null anime identity and all four scope references; validates `candidateScopeValid` and `validScope`; then requires `authorizedScopedHosts(...)` to return exactly the requested normalized host set. Any exception returns `null`. It never registers or reads global grants. |
| `ui/archive/ArchivePlayerActivity.kt` | The acceptance block now branches: ANIME → `ScopedPlayerAdmission.authorizedHosts(...)`, otherwise the previous legacy call unchanged. A `null` result keeps the existing `PlaybackFailureKind.SECURITY` failure path. |
| `data/playback/ScopedPlayerAdmissionTest.kt` (new) | 26 deterministic cases. |
| `ui/archive/ArchivePlayerAnimeActivityTest.kt` (extended) | Real-Activity boundary, invalidation, fallback and routing regressions. |

No other production or test file changed (verified by an independent hash comparison of every
git-listed file; reverting the added import and block reproduces the baseline SHA-256).

## 3. Scoped player verification contract

Admission succeeds only when **all** of these hold; any failure → `null` → security failure, never a
legacy retry:

1. session/candidate kind is ANIME and `resolverId` equals `PlaybackSessionValidator.ANIME_RESOLVER_ID`;
2. `anime.identity` is present;
3. `authorityLeaseId`, `authorityLeaseNonce`, `authoritySourceRevision` and
   `authorityConfigurationDigest` are all non-blank;
4. `PlaybackSessionValidator.candidateScopeValid(candidate, identity, now)` passes (scope identity,
   revision, digest and media host role);
5. `PlaybackHostRegistry.validScope(leaseId, nonce, identity, revision, digest, now)` passes (revocation
   and exclusive expiry);
6. `PlaybackHostRegistry.authorizedScopedHosts(...)` returns exactly the requested host set — no
   superset, no wildcard, no derived grant.

`PlaybackHostRegistry` remains the single owner of scoped grants; the bridge only reads.

## 4. Zero-global-grant evidence

- Unit level: global registry is `null` before and after admission; an explicitly pre-registered
  legacy grant does not admit an unscoped or forged candidate.
- Activity level: a scoped-only candidate reaches `resolvedVerifier.verify` exactly once with no
  global grant registered before, during or after.
- Static: `ScopedPlayerAdmission` contains no `register`, `authorizedHosts`, wildcard or host-minting
  call; it only calls `validScope` and `authorizedScopedHosts`.

## 5. Legacy compatibility

`PlaybackHostRegistry.authorizedHosts(resolver.id, requestedHosts)` remains byte-identical for
non-ANIME sessions. Film and Series verifier contracts, WEB → `DirectWebPlayerActivity` and
direct `.mp4/.m3u8` → `VideoPlayerActivity` routing are covered by unchanged assertions.

## 6. Verification evidence

Developer (Senior Developer, 13 min, exit 0): 8 classes / **73 tests / 0 fail / 0 error / 0 skip**.

Independent Tester (fresh DeepSeek, 5.2 min, exit 0): forced execution
`--rerun-tasks` (32 tasks executed, 1 m 53 s) so no cached result could pass; fresh XML 15:38:02,
same **73/0/0/0**; all 24 required items PASS with file:line evidence; change-set containment verified
by independent hash comparison (exactly four files).

Security review (GLM 5.3, read-only): **APPROVE**, no blockers. LOW observations only — the
defense-in-depth concentration of the all-null scope rejection at the player boundary, silent
rejection diagnostics, bounded lease eviction under pressure, and the standing dependency on the
existing `PlaybackUrlPolicy`/`PolicyDataSource` enforcement after admission (including the manifest's
`usesCleartextTraffic="true"` posture). None require a code change for this package.

**Independent Code Review — COMPLETED (2026-12-10).** The designated separate **Code Review** DSH
session reviewed this package in STRICT READ-ONLY mode.

| Item | Result |
|---|---|
| Model / environment | `infron/z-ai/glm-5.3:free`, dedicated Code Review DSH session |
| Mode | Strict read-only; no source modification, no new test execution |
| Checkpoint | HEAD `3aceff4`, worktree 169 entries, unchanged |
| Review requirements | 15 / 15 reviewed |
| Confirmed defects | 0 |
| Blocking findings | 0 |
| Verdict | **APPROVE WITH NON-BLOCKING FINDINGS** |
| Findings | APD-1…5 (non-blocking; carried as residual risks) |

The earlier Main Progress subagent review remains recorded above as supporting evidence only. With the
Code Review verdict and Human Project Owner approval, AUTHORIZED-PROVIDER-001D is **CLOSED** within its
accepted scope. Production playback remains BLOCKED and all unresolved limitations are preserved.
## 7. Device smoke (existing AOSP TV emulator, API 30, 1280×720)

- Build: `.\gradlew.bat -g .gradle-ci17 --console=plain :app:assembleDebug` → BUILD SUCCESSFUL,
  exit 0. APK **13,397,638 B**, SHA-256 **`C730A8B0883A25D782D5F8DA24FF026B71C967BC63E3D1595576AFDC1D9A01DE`**.
- Install: `adb install -r` → Success; signature `7b915f8d` v2 unchanged; `firstInstallTime`
  `2026-12-03 09:30:16` preserved; `lastUpdateTime` → `2026-12-10 15:40:48`.

| Case | Result |
|---|---|
| DEVICE-01 cold startup | PASS — COLD, TotalTime 1346 ms, Home shelves rendered |
| DEVICE-02 Film | PASS — section rendered, D-pad focus `Tüm Türler`, BACK restored Home |
| DEVICE-03 Series | PASS — section rendered, D-pad focus, BACK restored Home |
| DEVICE-04 Anime | PASS — catalog rendered, Black Clover details opened |
| DEVICE-05 non-first episode | PASS (observable) — `Bölüm kaynağı kullanılamıyor.`, stayed in details, 0 player starts, 0 FATAL/ANR/security exceptions. Internal zero-discovery and zero-global-grant remain **NOT VERIFIED at device level** (covered by automated tests) |
| DEVICE-06 back / focus | PARTIAL — catalog state restored; focus node not reported by the UI dump (NOT VERIFIED) |
| DEVICE-07 restart | PASS — COLD 1288 ms, config intact, repeated S1E2 selection still fail-closed |
| DEVICE-08 authorized playback regression | **NOT RUN** — no approved legitimate reference source is available |
| DEVICE-09 data safety / logs | PASS — provider registry and database main/WAL/SHM MD5 identical to baseline; `no_backup/` absent; 674 log lines: 0 FATAL, 0 ANR, 0 persistence errors, 0 security exceptions, 0 player starts |
| DEVICE-10 final state | PASS — emulator running, application on Home |

Evidence artifacts: `.gradle/ap001d-device-2026-12-10/` (screenshots, UI dumps, logcat).

## 8. Security finding status

| Finding | Status |
|---|---|
| SEC-01 scoped player bridge | **CLOSED for the player-admission boundary** — scoped-only candidates are admitted, invalid ones rejected, no legacy fallback, no global grant. |
| SEC-07 unscoped legacy Anime path | **PARTIALLY addressed** — the player boundary rejects unscoped/all-null Anime scope even when a legacy global grant exists; upstream validator/resolver compatibility was intentionally not rewritten, so the finding is not claimed fully closed. |
| SEC-02, SEC-03, SEC-04, SEC-05, SEC-14 | **CLOSED within the 001C scoped path** — preserved. The earlier 001D wording that listed them as open was a reporting inconsistency: no source change in this package touches provider-evidence trust, consent store, invalidation, canonical snapshot or immutability, and the 001C tests (including `ProviderAuthorizationRepositoryTest`, `CanonicalProviderSnapshotTest`, `StremioAddonStoreTest`) passed unchanged in the 001D run. No regression identified. |
| SEC-06, SEC-08, SEC-09, SEC-10, SEC-11, SEC-12, SEC-13, SEC-15 | **OPEN / unchanged** — transport roles, DNS pinning, redirect role, active playback revocation, header scope, URL confidentiality, discovery provenance and the network-boundary race remain future packages. |

### Cumulative status (reconciled 2026-12-10)

No system-wide security closure is claimed. Cumulative position across 001C and 001D, each within its
own scoped path:

| Finding | Cumulative status |
|---|---|
| SEC-01 | CLOSED within the player-admission scope |
| SEC-02, SEC-03, SEC-04, SEC-05, SEC-14 | CLOSED within the 001C authorization-repository / canonical-snapshot scope |
| SEC-07 | PARTIAL — player boundary rejects unscoped and all-null Anime scope; upstream validator/resolver compatibility intentionally preserved |
| SEC-06, SEC-08, SEC-09, SEC-10, SEC-11, SEC-12, SEC-13, SEC-15 | OPEN |
## 9. Remaining limitations

- No actual authorized media playback, no reference provider, no third-party Anime acceptance.
- Active playback revoke/expiry is not enforced after confirmation (SEC-11) — the next package's target.
- The device smoke cannot observe in-process discovery/grant state; those are proven only by tests.
- Existing residual notes from 001C (process-local snapshot determinism, unpruned in-memory maps,
  persistence durability corner) are unchanged.

## 10. Next package

**AUTHORIZED-PROVIDER-001E — Runtime Security & Revocation** (not started): role-aware transport,
DNS pinning, active playback revocation and the remaining network-boundary races.
STREMIO-005B and ANIME-PLAYBACK-001B remain **BLOCKED**.
