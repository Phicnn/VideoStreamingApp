# AUTHORIZED-PROVIDER-001B — Production Authorization Architecture & Integration Plan

Date: 2026-12-10 · Branch `app/filmhub-new-architecture` · HEAD `3aceff4` (unchanged)
Mode: **READ-ONLY ARCHITECTURE ANALYSIS** — no production code, tests, configuration, provider
records, database schema, build, APK, ADB or emulator operation was touched.
Owner: Berkay · External Technical Director: ChatGPT · Local Task Orchestrator: root DSH session
Senior Developer / Integration Lead (delegated analysis): `openai/gpt-6.1-sol#high` via OpenCode CLI
`senior-engineer`.

Citation convention: `S/` = `app/src/main/java/com/beswatch/app/`, `T/` = `app/src/test/java/com/beswatch/app/`.

## 1. Executive verdict

**AUTHORITY FOUNDATION EXISTS; PRODUCTION AUTHORIZATION AND END-TO-END SCOPED PLAYBACK ARE NOT READY.**

1. The Anime catalog/meta path, explicit episode selection, provider-scoped identity, bounded
   discovery, candidate factory and typed session all exist. Production still constructs the
   selection controller without a policy and the default owner provider returns `null`, so a valid
   metadata record can never start a stream request (`S/ui/stremio/AnimeDetailsActivity.kt:74–76`;
   `S/ui/stremio/AnimeEpisodeSelectionController.kt:44–61,66–85`).
2. `AuthorityResolver` is **not** a trust or authentication source: it verifies externally supplied
   evidence and mints a local lease. No production issuer/evidence provider exists
   (`S/data/stremio/ProviderScopedAuthorization.kt:59–106,125–189`).
3. A second, previously undocumented gap: **a scoped-lease candidate still fails at the player**,
   because `ArchivePlayerActivity` re-checks only the legacy global grant
   (`authorizedHosts(resolver.id, …)`) and never `authorizedScopedHosts(...)`. Binding a policy alone
   would therefore not complete native playback
   (`S/ui/archive/ArchivePlayerActivity.kt:676–686`; `S/data/playback/PlaybackHostRegistry.kt:25–29,80–104`).
   The fix is scoped acceptance at the player, never a global grant.
4. Host roles are separated in the registry but the media transport receives a merged host set, and
   lease expiry/revocation is not watched after playback confirmation
   (`S/data/playback/ScopedAuthorityLease.kt:13–22`; `S/player/PolicyDataSource.kt:23–39,51–65`;
   `S/ui/archive/ArchivePlayerActivity.kt:828–852`).
5. Recommended direction: **narrow Option D (hybrid)**, with **Option C (controlled authorized
   reference provider)** as the first acceptance target. Reference-provider acceptance must not be
   presented as third-party Anime or STREMIO-005B acceptance.

No claim of production playback readiness, real media, subtitle rendering or new QA PASS is made.

## 2. Repository checkpoint

| Item | Verified state |
|---|---|
| Branch / HEAD | `app/filmhub-new-architecture` / `3aceff4` (unchanged) |
| Worktree | Pre-existing dirty tree preserved; no Git stage/commit/push/reset/clean/stash |
| Previous verdict | AUTHORITY FOUNDATION PASS — PRODUCTION AUTHORIZATION STILL BLOCKED |
| Contract facts | Room v1, application ID `com.yourname.app`, native Media3 |
| Workflow | WORKFLOW-003 closed; this package is a read-only analysis authorization |

## 3. Verified production call chain

Status: **implemented** (production code), **test-only** (primitive exists, trusted input only from a
fixture), **missing** (no production wiring/contract).

| Step | Reality |
|---|---|
| Add-on installation | Implemented: URL → `fetchManifest()` → normalize → `StremioAddonStore.addOrReplace()` (`S/ui/stremio/StremioAddonsActivity.kt:156–217`). Installation ≠ authorization. |
| Source configuration | Partial: configured base URL and declared catalog values only; no auth/entitlement model (`S/data/stremio/StremioAddonStore.kt:10–18`). |
| Manifest retrieval | Implemented, bounded JSON transport (`S/data/stremio/StremioClient.kt:85–93`). |
| Provider/catalog selection | Implemented via `enabled && hasCatalog && hasAnime` (`S/ui/catalog/CatalogHomeActivity.kt:252–260`). |
| Catalog retrieval | Implemented with declared catalogs/extras (`S/ui/stremio/AnimeCatalogController.kt:195–237`). |
| Provenance to details | Implemented; provider base + catalog id/type + item type/id + filters (`S/ui/stremio/AnimeHomeSection.kt:298–311`). |
| Metadata retrieval | Implemented with manifest/catalog membership checks (`S/ui/stremio/AnimeDetailsActivity.kt:111–137`). |
| Episode selection | Implemented; real video object, identity mapping, `show()` performs no discovery (`S/ui/stremio/AnimeEpisodeAdapter.kt:30–38`). |
| Eligibility | Implemented (enabled, namespace, manifest id, stream resource/type/prefix, required extras) — not entitlement (`S/data/stremio/AnimeEpisodeCompatibility.kt:12–49`). |
| **Owner authority resolution** | **Missing in production**: default `ownerProvider = { null }`, no policy bound (`S/ui/stremio/AnimeEpisodeSelectionController.kt:45,58–61,81–95`). |
| **Scoped lease issuance** | Primitive implemented; **test-only activation** (`S/data/stremio/ProviderScopedAuthorization.kt:111–189`). |
| Stream discovery | Implemented but gated behind owner; HTTPS `.mp4/.m3u8` only (`S/data/stremio/AnimeStreamDiscovery.kt:19–38`). |
| Candidate selection | Implemented; tested with synthetic owner (`S/data/stremio/AnimePlaybackOwner.kt:101–174`). |
| Typed session | Implemented; single selected candidate, ANIME payload, 60 s TTL (`S/data/stremio/StremioPlaybackSupport.kt:73–105`). |
| Anime resolver | Implemented; re-validates scope, no second lookup (`S/data/stremio/AnimePlaybackResolver.kt:11–36`). |
| **Player bridge** | **Missing**: player uses legacy `authorizedHosts` only → scoped-only candidate is rejected (`S/ui/archive/ArchivePlayerActivity.kt:676–686`). |
| Media3 preflight | Implemented (`PolicyDataSourceFactory` + verifier); no scoped Anime E2E evidence (`S/ui/archive/ArchivePlayerActivity.kt:687–704`). |
| Subtitles | Legacy Film/Series implemented; Anime produces no subtitle track and the lease has no subtitle role (`S/data/stremio/AnimePlaybackResolver.kt:30–35`; `S/data/playback/PlaybackModels.kt:158–159`). |
| Playback confirmation | Implemented (real first frame + ≥500 ms advancing position); real Anime media NOT RUN (`S/data/playback/PlaybackConfirmation.kt:30–68`). |

Film/Series Stremio call code exists but `PlaybackCandidateProviders.production()` is `null`, so
`candidates()` returns an empty list — code presence is not provider activation
(`S/data/playback/PlaybackModels.kt:310–315`).

## 4. Exact missing production integration points

| Missing point | Required connection |
|---|---|
| `OwnerAuthorityEvidenceProvider.evidenceFor()` | Production implementation backed by an independent trusted issuer or local Owner decision — never manifest/stream JSON (`S/data/stremio/ProviderScopedAuthorization.kt:79–85,125–129`). |
| Production `AuthorityResolver(...)` | Constructed once at application lifetime (`S/ui/stremio/AnimeDetailsActivity.kt:74–76` shows no construction). |
| `AnimeDetailsActivity.createSelectionController()` | Must bind the real policy through `setOwnerAuthorityPolicy(...)`. |
| `sourceRevision()` / `configurationDigest()` | Canonical, typed, labelled snapshot shared with the evidence producer; today private helpers (`S/data/stremio/ProviderScopedAuthorization.kt:192–224`). |
| `StremioAddonStore.onOwnerScopeInvalidated()` | Process-wide invalidation covering every successful mutation; the callback is instance-local (`S/data/stremio/StremioAddonStore.kt:29–35,58–93`). |
| `AnimeStreamDiscovery.discover()` | Lease-bound access context and current-authorization check at the real network boundary. |
| `ArchivePlayerActivity` scoped acceptance | Scoped host validation for Anime; never a global grant (`S/ui/archive/ArchivePlayerActivity.kt:676–686`). |
| `ResolvedStreamVerifier` / `PolicyDataSourceFactory` | Carry lease, live validity and host role instead of a flat `allowedHosts` (`S/player/PolicyDataSource.kt:23–39`). |
| Active playback revocation | Independent watcher and network cancellation after confirmation. |
| Anime subtitle scope | Exact raw identity/release binding and a separate subtitle host role. |

## 5. Authorization alternatives

| Criterion | A User-managed source authorization | B Provider-backed authorization | C Controlled authorized reference provider | D Hybrid |
|---|---|---|---|---|
| Trust boundary | Records intent; does not prove rights or issuer trust alone | Needs reviewed issuer and entitlement protocol; login ≠ entitlement | Reviewed provider, documented rights and fixed namespace/host policy are jointly inspectable | Requires intent **and** trusted entitlement; never falls back to the weaker arm |
| Complexity | Low UI/store, high risk if arbitrary hosts are opened | Highest (auth, tokens, entitlement, issuer keys, revocation) | Lowest uncertainty for a first narrow reference | Manageable start with A+C; B is a separate package |
| Stremio compatibility | Standard install preserved; authorization is a BESWatch layer | Standard manifest/stream is insufficient without provider-specific extension | Standard catalog/meta/stream endpoints with the existing client | Stremio data protocol preserved; authorization only through supported trust profiles |
| UX / Android TV | Control in user hands; technical host details mislead | Fine with device-code flows; error/expiry complexity | Small, honest "authorized reference source" | Short consent/revoke on TV; heavy login only where the provider supports it safely |
| Credentials | Easy for credential-free sources; configured URL may hide secrets | Requires secure token storage and destination-scoped headers | First reference can be credential-free | Credential-free first phase |
| Persistence | Local consent may persist; leases must not | Consent + credential handle persist; entitlement short-lived | Small consent record + reviewed profile revision | Same small store; secrets separate |
| Revocation / expiry | Local revoke possible; remote rights unknown | Bound to provider semantics | Local revoke and profile/licence change controllable | Immediate local revoke; explicit freshness bound for remote rights |
| Fit with existing architecture | Natural evidence provider; never mint host grants from a checkbox | Adapter-compatible, but no blocking login inside sync policy | Exercises identity/discovery/session/native chain with least ambiguity | Keeps `AuthorityResolver` and the scoped registry central |
| Real-media validation | Possible only if the user truly holds rights | Needs a real provider agreement and entitlement environment | Most feasible first E2E target; not yet available | Proves the platform first, then each third-party provider separately |

**Recommendation: narrow D with C as the first acceptance target.** Authorization is the conjunction
of explicit user intent, a currently installed source/configuration, trusted entitlement evidence,
exact provider/media identity and role-scoped network permission. If any conjunct is missing,
discovery or playback must not start; playback confirmation reports an observation and never grants
authority.

Why A alone is weaker: user consent records intent, not rights. Why B is not the first step: no
provider authentication/entitlement protocol exists in the repository; designing B now would invent
an authentication system. Why C alone is not the final product: a controlled reference cannot prove a
third-party Anime provider's namespace, entitlement, CDN, credential or release behaviour.

## 6. Proposed trust and authorization contract

**Seven concepts that must never be conflated:** source installation, source configuration, user
intent, provider authentication, media entitlement, network authorization, playback verification.
Each has its own trusted source and each alone grants nothing.

- **Trusted evidence origin.** `OwnerAuthorityEvidence` must come from an application-lifetime
  authorization repository that reads only pre-verified input. `opaqueIssuer`/`proofReference` must
  never be taken from manifest fields or stream responses.
- **Provider identity.** Persisted non-secret local source-instance ID + reviewed provider profile ID
  + exact normalized namespace + add-on ID together. Another host declaring the same add-on ID is not
  equivalent.
- **Manifest/configuration revision.** Typed, field-labelled, bounded canonical snapshot covering
  effective resource types/prefixes, selected catalog definition, configuration generation and
  auth-profile revision. No low-entropy plain hashes of secrets.
- **Catalog/media identity.** Provider namespace + exact catalog id/type + rawType/rawMetaId/rawVideoId;
  season/episode/title remain auxiliary; no cross-provider ID conversion.
- **Authorization scope.** Which source instance, catalog, video, operation, profile/configuration
  generation and lifetime the decision covers. `ownerInput` is not a username or token.
- **Discovery origin.** Authorized namespace, endpoint path and selected raw request identity;
  discovery origin never authorizes media.
- **Network roles.** Per request: host + port/origin + role (MEDIA, REDIRECT, SEGMENT, KEY, SUBTITLE)
  + credential scope. URL-extension guessing and `allHosts()` unions are not role enforcement; the
  HLS/subtitle branch must stay fail-closed until a trustworthy role hook exists.
- **Expiry / revocation / lifecycle.** Mandatory issued-at and expiry with a revocation generation;
  no unbounded re-lease from a null expiry; monotonic deadlines. Consent revoke, provider
  disable/remove, configuration change: bump generation → revoke leases → cancel pending
  discovery/picker/session → stop active requests/player. Re-enable must not resurrect authority.
- **Restart / process death.** Sessions, nonces and leases are never persisted; stored consent is not
  authentication or entitlement; a new explicit selection re-evaluates current source and evidence.
- **Credentials and privacy.** The first reference must be credential-free. Later credentials live in
  an approved store with Keystore protection and outside backup; consent records hold only opaque
  handles. Nothing in intents, saved state, logs or build config.

## 7. File-level production wiring plan

| File/class | Smallest responsibility |
|---|---|
| **New:** `S/data/stremio/ProviderAuthorizationRepository.kt` | The single production `OwnerAuthorityEvidenceProvider`: consent, current source generation, trusted profile/entitlement and expiry; no UI metadata, no blocking login/network. |
| **New:** `S/data/stremio/ProviderAuthorizationStore.kt` | Bounded, versioned, fail-closed local consent/revocation record; no secrets, leases or stream URLs; preferred `noBackupFilesDir` + AtomicFile. No Room change. |
| **New:** `S/data/stremio/AuthorizedProviderProfile.kt` | Owner-reviewed reference provider trust data: identity, namespace, rights revision, role policies. Never derived from the manifest's own claims. |
| `S/data/stremio/ProviderScopedAuthorization.kt` | Promote the canonical snapshot to one shared contract; mandatory freshness/revocation generation; immutable defensive copies. |
| `S/data/stremio/StremioPlaybackSupport.kt` | Construct the production `AuthorityResolver` once in a lazy `animeAuthorityPolicy(context)`; legacy `initialize()` must not activate the candidate factory. |
| `S/ui/stremio/AnimeDetailsActivity.kt` | `createSelectionController()` binds the policy via `setOwnerAuthorityPolicy(...)`; optional consent screen behind an explicit action; `show(meta)` stays display-only. |
| `S/ui/stremio/AnimeEpisodeSelectionController.kt` | Current-source/generation/lease validity at the discovery boundary; no unscoped fallback on the production Anime path. |
| `S/data/stremio/StremioAddonStore.kt` | Process-wide invalidation for every successful mutation; failed/no-op writes must not revoke; unrelated providers preserved. |
| `S/data/stremio/AnimeStreamDiscovery.kt` | Lease-bound discovery access context and request correlation before a socket is opened. |
| `S/data/stremio/AnimePlaybackOwner.kt` | Scoped-only production admission, provenance checks, immutable header/host snapshot. |
| `S/data/playback/ScopedAuthorityLease.kt`, `PlaybackHostRegistry.kt` | Subtitle role only in the package that needs it; running-lease lifetime and revoke notifications; immutable snapshots. |
| `S/data/playback/PlaybackModels.kt` | Production ANIME sessions require a complete scoped reference; legacy Movie/Series contracts preserved. |
| `S/ui/archive/ArchivePlayerActivity.kt` | Scoped acceptance for Anime, legacy acceptance for others; policy context to verifier/data source; live revoke/expiry watcher independent of confirmation. |
| `S/data/playback/PlaybackSecurity.kt`, `BoundedPlaybackTransport.kt`, `S/player/PolicyDataSource.kt` | Scoped role/current lease, destination-scoped headers, DNS/TLS verification bound to the real connection. Reuse the existing pinned-TLS primitive's parsed-address approach; do not build a second HTTP engine. |

**Must remain unchanged:** `PlaybackCandidateProviders.production()` stays `null`; Film/Series TMDb and
legacy session paths; WEB/direct player paths (no Anime fallback); Anime no-progress isolation.

## 8. Persistence and UI

Minimum: a small **authorization decision store** separate from the add-on registry and Room v1.

Storeable: non-secret source-instance/profile ID, consent scope and policy revision, configuration
generation, consent/revocation time and generation, opaque rights/proof reference with explicit
expiry. Never stored: lease/nonce, playback session, resolved URL, headers/tokens/cookies, raw
configured namespace, Anime progress, inferred TMDb identity.

Smaller temporary option: process-local consent re-confirmed on every restart (worse TV experience,
still needs a restart/revocation acceptance). This is an Owner product decision. The manifest currently
sets `allowBackup=true`; any new authorization/credential store must be outside backup.

Smallest compatible UI: authorization state plus **Authorize / Revoke** on the existing add-on manager
row; a short consent dialog in the existing theme; a separated availability state in the episode
details area (configuration required, user consent required, rights expired, provider disabled, source
unavailable); no technical host list or credential shown on TV; focus restored on cancel/back. No new
navigation, poster size, theme or layout change.

## 9. Security findings (static source findings, not exploits)

P1 = gate before production activation; P2 = must be completed before the related support widens.

| ID | Finding | Evidence |
|---|---|---|
| SEC-01 / P1 | **Scoped → player bridge missing.** A scoped-only accepted candidate stops at the legacy global grant check. Fail-closed, but blocks readiness. Add scoped acceptance; never "fix" it with a global grant. | `S/ui/archive/ArchivePlayerActivity.kt:678–685`; `S/data/playback/PlaybackHostRegistry.kt:25–29,34–53` |
| SEC-02 / P1 | **Forged-evidence boundary is caller trust.** Only non-empty issuer/proof strings are checked; issuer authenticity is not. Trusted repository/profile or a verified provider protocol is mandatory. | `S/data/stremio/ProviderScopedAuthorization.kt:59–77,125–129` |
| SEC-03 / P1 | **No replay/reissue semantics.** A valid evidence can mint a fresh UUID lease per resolve, and a null expiry yields a new 60 s lease each call; revoking a lease does not revoke consent/proof. | `S/data/stremio/ProviderScopedAuthorization.kt:156–188` |
| SEC-04 / P1 | **Disable/remove invalidation is not wired in production.** Callback is instance-local, the manager builds its own store, and selection evaluates a stale `AnimeSourceBinding`. | `S/data/stremio/StremioAddonStore.kt:29–35,58–92` |
| SEC-05 / P2 | **Revision scope is not the full canonical manifest.** Inherited resource/prefix fields are not bound directly; null/empty scopes flatten; collection boundaries are unlabelled. | `S/data/stremio/ProviderScopedAuthorization.kt:192–224` |
| SEC-06 / P2 | **Discovery-result provenance is narrow.** Scope identity matches, but the factory builds source labels without comparing add-on URL/ID to the owner. | `S/data/stremio/AnimePlaybackOwner.kt:124–172` |
| SEC-07 / P1 | **Cross-provider lease reuse is blocked, but the unscoped legacy Anime path is open.** All-null lease references return valid (`candidateScopeValid`), and the resolver then accepts a legacy global grant. | `S/data/playback/PlaybackModels.kt:182–210`; `S/data/stremio/AnimePlaybackResolver.kt:23–28` |
| SEC-08 / P1 | **Host-role confusion.** Media admission is MEDIA-checked, then the candidate carries `allHosts()` into preflight/Media3; key-only hosts are not separated per request. | `S/data/stremio/AnimePlaybackOwner.kt:156`; `S/player/PolicyDataSource.kt:23–39` |
| SEC-09 / P1 | **No DNS pinning against rebinding.** Policy checks DNS, then the connection resolves independently; private-address filtering is string-based and misses some IPv6/non-public forms. | `S/data/playback/PlaybackSecurity.kt:29–45`; `S/player/PolicyDataSource.kt:57–59` |
| SEC-10 / P1 | **Redirect host safety exists; authorization role does not.** Each hop is HTTPS/host/DNS checked, but the target's REDIRECT role and live lease are not enforced. | `S/data/playback/BoundedPlaybackTransport.kt:30–32,73–84` |
| SEC-11 / P1 | **Expired/revoked lease is not enforced during active playback.** The confirmation monitor stops on success and the data source does not know the lease. | `S/ui/archive/ArchivePlayerActivity.kt:828–852,984–996` |
| SEC-12 / P1 if credentials added | **Header scope missing.** One baseline header set is applied to every request; sensitive stripping happens only on redirect, so a segment/key/subtitle host can receive the same secrets. | `S/player/PolicyDataSource.kt:51–65` |
| SEC-13 / P2 | **Configured URL privacy risk.** Arbitrary paths are accepted and the full URL reaches the store JSON, edit field, details Intent and saved state. No leak observed; those surfaces are unsafe for secret-bearing configs. | `S/data/stremio/StremioAddonStore.kt:131–148` |
| SEC-14 / P2 | **Immutability assumption is incomplete.** `AuthorityContext` copies, but evidence/authorization/lease sets can reach the registry without defensive copies. | `S/data/stremio/ProviderScopedAuthorization.kt:52–56,153–185` |
| SEC-15 / P1 | **Lifecycle generations exist; the authorization race is open.** Disable/revoke can occur between owner check and discovery; discovery does not take the lease. | `S/ui/stremio/AnimeDetailsActivity.kt:201–215`; `S/data/stremio/AnimeStreamDiscovery.kt:19–34` |

Restart/process-death behaviour is currently fail-closed (no persisted session or grant). The existing
62-test independent PASS covers session/resolver but **not** SEC-01 or active-playback revocation, and
the pinned-TLS test covers `PinnedHttpsAnalysisTransport`, not the `HttpURLConnection` playback path.

## 10. Authorized reference-media validation

Two separate acceptance files are required: reference-provider acceptance and third-party Anime
acceptance. Reference success must never be reported as third-party or STREMIO-005B acceptance.

| Gate | Controlled reference provider | Third-party Anime provider |
|---|---|---|
| Rights/trust | Owner-approved rights record; fixed provider/profile/media revision | Real provider identity, user rights and entitlement contract verified separately |
| Protocol | Real HTTPS manifest/catalog/meta/stream; injected fixtures never count | Real declared resource/type/prefix/configuration behaviour |
| Identity | Real raw meta/video ID in a clearly labelled reference namespace | Real Anime catalog/meta/video IDs; no title/IMDb/TMDb conversion |
| Candidate/session | Production evidence → scoped lease → 1–3 sources → one selected session; no second discovery | Same mechanism with real provider results and failure modes |
| Transport | Scoped-only player path with role, DNS, redirect, credential and revoke negatives | Real discovery/CDN/segment/key/subtitle hosts reviewed separately |
| Video | Visible real frame + native first-frame callback + ≥500 ms real progress | Same proof on a real selected episode; a reference frame is insufficient |
| Subtitles | Known Turkish cues matching an owned reference release | Cues matching the real episode/release/version |
| Lifecycle | Pause/seek/Back/release, revoke, expiry, background, process death, new explicit selection | Same under real provider auth/expiry |
| Data | Zero Anime progress/history/favorite writes | Same isolation; Anime persistence stays a separate package |

## 11. Implementation roadmap (proposed, not started)

Stage 0 — Owner decisions and exact contract (D+C scope, reference rights, persistence, revoke
semantics). Gate: missing provider/rights/issuer data means no production gate.
Stage 1 — Authorization repository + canonical snapshot (forged issuer, empty/expired/revoked proof,
foreign same-ID namespace, configuration change, canonical collection separation, corrupt/oversized
store, restart). Gate: metadata/headers/configuration can never create evidence; secrets never on disk.
Stage 2 — Invalidation and race closure (same-store disable/remove, mutation during resolve, revoke
with picker open, configuration change and revert, re-enable, no-op writes). Gate: no new request after
revoke; old evidence cannot resurrect a lease; unrelated providers preserved.
Stage 3 — Scoped-only real player bridge. **Critical discriminator: a valid scoped candidate must
reach the correct verifier boundary with zero global Anime grants; forged/expired/revoked must not.**
Gate: no unscoped fallback for production Anime; Movie/Series legacy and `production() == null` kept.
Stage 4 — Transport roles and active revocation (public→private DNS change, mixed DNS, IPv6 private
forms, wrong key/segment/redirect role, unsafe redirect, cross-origin initial credential leak, revoke or
expiry during confirmed playback, open MP4 read cancellation). Gate: confirmation does not end
authorization monitoring; TLS hostname verification is never weakened.
Stage 5 — Narrow production composition and UI (policy really bound, no default authorization, consent
cancel/back/repeat/focus preserved, Home/navigation/poster design unchanged).
Stage 6 — Reference device acceptance, then separate subtitle/HLS and third-party gates (production UI
install/consent/selection → scoped-only native playback → real frame/progress → revoke/expiry/Back;
`install -r` only; structured baseline/hash/count).

Smart regression: run only affected tests; if the shared transport changes, include manifest/catalog/
meta/stream/subtitle and legacy resolved MP4/HLS consumers, plus the pinned-TLS tests when that
primitive changes. Historical 186/1175 matrices are not automatic. Implementer checks are not
independent QA: one fresh DeepSeek Tester per correction round, stop after three.

Stop conditions: unresolved rights/issuer/host; a need to pass via a global grant or private-address
exception; unestablishable role provenance; credential exposure; data loss; install/signature failure;
unverifiable device/runtime; any request to substitute fixture evidence for a real frame.

## 12. Remaining blockers

1. No production trusted authorization channel (policy/evidence/consent/entitlement + composition).
2. Scoped player bridge, transport roles and active revoke/expiry are missing — a policy binding alone
   is insufficient.
3. No approved reference or third-party media has been supplied/verified for this analysis.
4. **STREMIO-005B — BLOCKED, AUTHORIZED MEDIA REQUIRED** (Movie/Series real stream, native frame,
   advancing position, Turkish cue, progress/Continue, release).
5. **ANIME-PLAYBACK-001B — BLOCKED / NOT RUN** (bridge fixtures are not real provider acceptance).
6. Open validations preserved: AUTH-TV-02/06/08/09, real track/render behaviour, task restoration,
   schema-aware counts and the SOURCE-003 root cause.
7. No live device or current APK verification was performed in this session.

## 13. Decisions requiring Human Project Owner approval

1. Which narrow implementation package is authorized after this analysis.
2. D+C approach and the reference provider: operator/namespace, real media, rights record, exact host
   policy. No automatic provider selection.
3. Trust level of Option A: intent only, or additional rights evidence for explicitly reviewed
   user-owned sources. A generic checkbox must never authorize any provider.
4. First media scope: MP4-only reference sub-gate, or HLS/key/subtitle completion inside the first
   acceptance.
5. Consent persistence: process-local or a small non-backup store (separate from Room v1).
6. Running lease/renewal and revocation: maximum lifetime, provider revocation freshness, offline
   behaviour, re-consent after re-enable. Instant remote revocation cannot be promised without a
   provider protocol.
7. Credential support: stay credential-free first; Option B requires separate approval for provider
   auth, Keystore/backup and configured-URL privacy, with no automatic migration of user records.
8. Minimal UI exception: consent/revoke in the existing manager plus status text — not a redesign.
9. Shared transport security scope: DNS pinning/parsed-address and role-aware transport changes together
   with their affected-consumer regression scope.
10. Device and acceptance separation: reference provider, third-party Anime and STREMIO-005B approved
    as separate acceptance headings; device/install operations authorized separately.

## 14. Senior Developer runtime evidence

- Delegated role: Senior Developer / Integration Lead, read-only architecture analysis.
- Command executed by the orchestrator from the repository root:

```powershell
opencode --standalone --log-level warn run --agent senior-engineer `
  --model openai/gpt-6.1-sol#high --auto --title AP001B-readonly-design "<read-only analysis prompt>"
```

- Result: exit code 0, 10.9 minutes, runtime banner `senior-engineer · gpt-6.1-sol`, 470-line analysis
  returned. No file write, build, test, ADB or Git operation was performed by the agent; the
  orchestrator verified `app/` modification count 0 and an unchanged HEAD (`3aceff4`).
- The delegating orchestrator independently re-verified the load-bearing findings: `production() ==
  null` (`S/data/playback/PlaybackModels.kt:314–315`), default `ownerProvider = { null }` and no
  production `setOwnerAuthorityPolicy` call site (`S/ui/stremio/AnimeEpisodeSelectionController.kt:45,58–61`),
  no production `AuthorityResolver` construction, the legacy-only player check
  (`S/ui/archive/ArchivePlayerActivity.kt:678–685`) and the all-null scope acceptance
  (`S/data/playback/PlaybackModels.kt:192`).
- No new independent QA round: 0. Device validation: NOT RUN.

**Final verdict: PRODUCTION AUTHORIZATION DESIGN READY FOR OWNER REVIEW.**
