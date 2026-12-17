# AUTHORIZED-PROVIDER-001C — Authorization Repository & Canonical Snapshot

Date: 2026-12-10 · Branch `app/filmhub-new-architecture` · HEAD `3aceff4` (unchanged)
Mode: SCOPED IMPLEMENTATION (stages 1–2 of the accepted 001B design)
Owner: Berkay · External Technical Director: ChatGPT · Local Task Orchestrator: root DSH session
Senior Developer / Integration Lead: `openai/gpt-6.1-sol#high` via OpenCode CLI `senior-engineer`
Independent Tester: fresh `tester · opencode-go/deepseek-v4.1-flash` via OpenCode CLI

## 1. Verdict

**AUTHORIZATION REPOSITORY & CANONICAL SNAPSHOT PASS — PRODUCTION PLAYBACK STILL BLOCKED.**

The package implements the trusted evidence boundary, the consent record, the reviewed provider
profile, the canonical snapshot and process-wide invalidation. It deliberately does not open any
production authority path: `PlaybackCandidateProviders.production()` is still `null`, no production
`setOwnerAuthorityPolicy` call site exists and no `AuthorityResolver` is constructed or wired into an
Activity. Production Anime playback remains fail-closed.

## 2. Scope implemented

| File | Change |
|---|---|
| `data/stremio/ProviderAuthorizationRepository.kt` (new) | The single production `OwnerAuthorityEvidenceProvider`. Requires consent **and** a currently installed exact source **and** independently trusted entitlement; verifies profile identity/namespace, add-on id, snapshot match, eligibility, consent scope/policy revision/configuration generation, evidence issuer and freshness; applies a monotonic deadline; re-reads store state after the trusted-cache call so a successful mutation cannot be bypassed. Public construction installs no profiles and no evidence source. |
| `data/stremio/ProviderAuthorizationStore.kt` (new) | Bounded, versioned, `AtomicFile` consent record under `noBackupFilesDir` (`provider_authorization_v1.json`). Stores only non-secret intent metadata (source instance, profile id, scope, policy revision, configuration generation, consent/revocation timestamps, opaque rights reference, expiry). Strict compact encoding, whole-document rejection, no repair; revoked consent never returns active. |
| `data/stremio/AuthorizedProviderProfile.kt` (new) | Owner-reviewed, non-secret trust contract: profile id, namespace, add-on id, issuer id, rights revision, role-separated host sets. Cannot be derived from a manifest's own claims; hosts are validated (no wildcard, scheme, path or port). |
| `data/stremio/ProviderScopedAuthorization.kt` | Adds `CanonicalProviderSnapshot` (deterministic source/configuration snapshot), configuration generation, `canonicalSnapshot`/`issuedAtMillis`/`revocationGeneration` on the evidence, `isCurrent()` revalidation, and invalidation bookkeeping. Existing resolver/tests keep their API. |
| `data/stremio/StremioAddonStore.kt` | Process-wide invalidation fired only after a **successful** mutation: add/replace (old and new namespace), enable change, removal. No-op and failed writes do not invalidate. |

Tests added/extended: `ProviderAuthorizationRepositoryTest` (26), `ProviderAuthorizationStoreTest`
(14), `CanonicalProviderSnapshotTest` (12), `StremioAddonStoreTest` (+ mutation/invalidation cases).

## 3. Trust boundaries enforced

| Concept | Where it lives | What it does not grant |
|---|---|---|
| Source installation | `StremioAddonStore` (unchanged contract) | Authentication, entitlement or host access |
| Source configuration | add-on record + canonical snapshot digest | Media rights |
| User intent | `ProviderConsentRecord` (consent store) | **Never entitlement** — the repository still requires trusted evidence |
| Provider authentication | not implemented in this package | — |
| Media entitlement | `TrustedProviderEvidenceSource` supplied only by reviewed composition | Network hosts on its own |
| Network authorization | reviewed `AuthorizedProviderProfile` host roles → existing resolver/registry | Playback verification |
| Playback verification | untouched (native confirmation) | Retroactive authority |

Consent alone, an enabled add-on, manifest capabilities, credentials or a returned stream URL cannot
produce `OwnerAuthorityEvidence`.

## 4. Canonical snapshot

- Deterministic for equivalent inputs within a process: collections are sorted/distinct and encoded
  length-prefixed; identifiers, effective manifest resources/types/prefixes, selected catalog
  id/type/extras, configuration values and configuration generation are bound.
- Configuration values are represented by an HMAC digest under a random **process-local** key; raw
  values are never stored, logged or exposed. Cross-process equality is intentionally not claimed —
  a restart requires fresh evidence.
- Immutable: private constructor, scalar-only fields; later mutation of input collections cannot
  change an accepted snapshot (defensive copies verified by tests).
- Fails closed on manifest id/version mismatch, substituted provider identity, or namespace mismatch.

## 5. Consent persistence

Only non-secret intent metadata is written; no lease, nonce, stream URL, host grant or credential.
Corrupt/incomplete/oversized documents are rejected without repair, so consent becomes unavailable
(no evidence) rather than guessed. A revocation is recorded with its timestamp and a re-consent must
be strictly newer; a revoked record is never restored as active. Room v1, the application ID, signing
and `AndroidManifest.xml` are unchanged; the file lives under `noBackupFilesDir`, outside Auto Backup.

## 6. Invalidation

Process-wide and generation-based: add/replace (both namespaces), enable change, removal, consent
revocation, and observed source-revision drift. Fired only after a successful mutation; unrelated
providers and legacy grants are unaffected; guarded by one lock and re-checked after the trusted
cache call. Active Media3 playback termination is **not** implemented — it stays a mandatory later
gate (SEC-11).

## 7. Security finding status

| Finding | Status after 001C |
|---|---|
| SEC-02 forged evidence boundary | **Addressed for the new path**: evidence can only come from a reviewed profile + trusted source; repository has no promote/submit API. |
| SEC-03 replay/reissue | **Addressed for the new path**: issued-at/expiry bounds, monotonic deadline per verified proof, revocation generation, live re-check. The injectable test-only API remains for compatibility. |
| SEC-04 disable/remove invalidation | **Addressed at store/repository layer**: cross-instance disable/remove/replace and failed-mutation cases covered. |
| SEC-05 revision scope | **Addressed for the new path**: canonical snapshot binds effective scopes, collections and configuration generation. |
| SEC-06 discovery provenance | **OPEN** — out of scope, unchanged. |
| SEC-14 immutability | **Addressed for the new repository/resolver flow**; the raw registry API was not redesigned. |
| SEC-01, SEC-07…SEC-13, SEC-15 | **OPEN** — player bridge, transport roles, active revocation and credential scope are later packages. |

## 8. Verification evidence

Developer (Senior Developer, `senior-engineer · gpt-6.1-sol`, 20.1 min, exit 0):
```powershell
.\gradlew.bat -g .gradle-ci17 --console=plain -x pinnedRealTlsTest :app:testDebugUnitTest --tests "com.beswatch.app.data.stremio.*"
```
12 suites / **136 tests / 0 failures / 0 errors / 0 skipped**, exit 0.

Independent QA (fresh `tester · opencode-go/deepseek-v4.1-flash`, 5.5 min, exit 0): the exact command
returned `UP-TO-DATE` (nothing executed), so the tester re-ran the identical filter with
`--rerun-tasks` — 32 tasks executed, BUILD SUCCESSFUL, fresh XML at 15:02:29 showing the same
**136/0/0/0**. All twenty contract checks (a–t) PASS with file:line evidence; production gates
confirmed: `production() == null`, no production policy call site, no `AuthorityResolver` instance,
no persisted lease/nonce/URL/credential, consent under `noBackupFilesDir`, manifest/Room/dependency/UI
unchanged by this package.

Residual observations from the tester: snapshot determinism is process-local by design; in-memory
invalidation/deadline maps are not pruned (bounded, memory-only); a theoretical failed-write durability
corner fails closed.

## 9. Deferred integration points

Scoped player bridge (SEC-01), role-aware transport (SEC-08/10), DNS pinning (SEC-09), active
playback revoke/expiry (SEC-11), header scope if credentials are added (SEC-12), configured-URL
privacy (SEC-13), discovery provenance (SEC-06), authorization UI, consent-driven production
composition, Room/identity changes. STREMIO-005B and ANIME-PLAYBACK-001B remain BLOCKED.

## 10. Next package

**AUTHORIZED-PROVIDER-001D — Scoped Player Bridge** (not started): make a valid scoped candidate
reach the verifier with zero global Anime grants, and keep forged/expired/revoked candidates out.
