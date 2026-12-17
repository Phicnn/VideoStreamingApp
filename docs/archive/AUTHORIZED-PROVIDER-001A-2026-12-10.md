# AUTHORIZED-PROVIDER-001A — Production Provider Authority & Playback Readiness

Date: 2026-12-10 · Branch `app/filmhub-new-architecture` · HEAD `3aceff4` (unchanged)
Mode: RAPID DEVELOPMENT · Coordinator/Developer: **Kimi K3.1 Pro** (interrupted) · Recovery/verification: **DeepSeek (root)**

## 1. Executive status

**AUTHORITY FOUNDATION PASS — PRODUCTION AUTHORIZATION STILL BLOCKED.**

The package built a fail-closed provider-authority foundation (evidence verification, bounded scoped lease, exact-host grants, namespace invalidation) and wired it into the controlled Anime selection path. It deliberately did **not** create a production authorization channel: production still has no owner provider, no evidence source, and no `AuthorityResolver` instance. Real authorized-media playback therefore remains blocked.

## 2. Repository checkpoint

Verified, not assumed: HEAD `3aceff4`, branch `app/filmhub-new-architecture`; worktree **152 porcelain entries** at the end of this package (47 modified / 28 added / 12 added-modified / 65 untracked). Existing user work, staged entries, Room v1, application ID `com.yourname.app` and signing untouched. No Git stage/commit/push/reset/clean/stash was performed.

## 3. Production authority gap (task §4)

Before this package the only owner source was `AnimeEpisodeSelectionController(ownerProvider = { null })`, so every compatible Anime episode ended in `Unavailable(OWNER_REQUIRED)` before discovery. There was no production evidence channel, no scoped lease and no revocation path. A user-added URL/manifest/enable toggle was (and remains) **not** authorization.

## 4. Existing trusted authorization mechanism assessment

BESWatch has provider **configuration and installation** (add-on store, WEB sources, direct sources) but no explicit *media-use authorization* record. Installation, enabled state, manifest capabilities and credentials are configuration facts; none of them assert ownership or legal media rights. Consequently no existing record can be reused as trusted proof, and the package correctly stopped at prerequisite interfaces instead of inventing one.

## 5. Implemented production authority contract (Kimi production changes)

| File | Change |
| --- | --- |
| `data/stremio/ProviderScopedAuthorization.kt` (new, 229 lines) | `AuthoritySource`, `OwnerAuthorityEvidence`, `AuthorityOwnerPath`, `AuthorityResolver`, `OwnerPermission` (`Accepted` / `OwnerRequired` / `Rejected`). Verification order: normalized namespace, enabled add-on, add-on/manifest id+version equality, catalog membership, `manifest.permits("stream", …)`, `AnimeEpisodeCompatibility`, evidence field presence, source-revision and configuration digests, single exact owner path, exact `discoveryOrigin`; then expiry and lease issuance. |
| `data/playback/ScopedAuthorityLease.kt` (new, 22 lines) | Bounded local lease (identity, revision, configuration digest, discovery origin, role-separated host sets, expiry); explicitly not provider authentication or an endpoint-revocation protocol. |
| `data/stremio/AnimePlaybackOwner.kt` | Requires a verified scoped lease (or a legacy exact grant) before a candidate can exist; unknown/non-scoped hosts fail closed. |
| `data/stremio/AnimePlaybackResolver.kt` | Thin exact-host/direct-URI adapter; re-validates the lease, never re-discovers. |
| `ui/stremio/AnimeEpisodeSelectionController.kt` | Optional `setOwnerAuthorityPolicy(...)`; policy `Accepted` is cross-checked against binding/lease; default remains `ownerProvider = { null }`. |
| `data/playback/PlaybackHostRegistry.kt` (+147) | Scoped grants keyed by (owner nonce, lease id): `registerScope`, `scopedLease`, `validScope`, `authorizedScopedHosts`, `revokeScope`, `invalidateByNamespace`, with wildcard/scheme/path rejection. |
| `data/playback/PlaybackModels.kt` (+134) | Candidate carries `authorityLeaseId/Nonce/SourceRevision/ConfigurationDigest`; `PlaybackSessionValidator` rejects mixed or malformed scoped/legacy sessions and re-checks scope validity on entry. |
| `data/stremio/StremioAddonStore.kt` (+33) | Process-local `onOwnerScopeInvalidated` listener, fired only after a successful add/replace, enable change or remove; also corrected stream-URL encoding from `+` to `%20`. No lease/grant persisted. |
| `ui/stremio/AnimeDetailsActivity.kt` | `createSelectionController()` extension point for tests; production construction unchanged. |

## 6. Actual ownerProvider wiring status (task §2)

- **Production `ownerProvider`: still `{ null }`** — `AnimeEpisodeSelectionController.kt:44-45`.
- **`PlaybackCandidateProviders.production()`: still `null`** — `PlaybackModels.kt:314-315`.
- **No production `setOwnerAuthorityPolicy` call site** — zero references in `app/src/main`.
- **No production `AuthorityResolver` / `OwnerAuthorityEvidence` construction** — repository-wide matches are test-only (`ProviderAuthorityContractTest`).
- `AnimeDetailsActivity.kt:76` builds the controller with no policy, so `resolveOwner` falls through to `ownerProvider()` and returns `OWNER_REQUIRED`.

**Trusted production authorization channel: NOT AVAILABLE.** The package implemented the *contract and enforcement*, not a channel.

## 7. Provider and host authorization lifecycle

Covered by `ProviderAuthorityContractTest` (8/8): absent/malformed proof → `OwnerRequired`/`Rejected` with zero legacy grants and zero discoveries; rejecting policy → `OWNER_REQUIRED` before discovery; accepted lease separates media/redirect/segment/key hosts; wrong role or host denied; nonce/expiry/revocation revalidated for session and resolver; namespace invalidation preserves unrelated legacy grants and bounded retention; store notifications only after a real mutation, with no lease data persisted.

## 8. Shared transport security assessment (task §9)

`BoundedPlaybackTransport` (extracted in ANIME-PLAYBACK-001A, unchanged here) enforces HTTPS, exact-host allow-lists, public-DNS/private-address rejection, redirect cap with no downgrade, bounded headers with case-insensitive sensitive stripping, body/time limits and cancellation. `PlaybackSecurityTest` 9/9 and `PlaybackHostRegistryTest` 5/5 pass in the independent run. No host policy was widened.

## 9. UrlEntryActivityTest disposition (task §10)

**Stale test expectation, corrected — not a production regression.** `MainActivity.submit()` routes a generic HTTPS page to `DirectWebPlayerActivity.intent(...)` (lines 112-132) and direct media to `VideoPlayerActivity` (DIRECT-PLAY-007). The assertion expecting `SourceResultsActivity` was outdated; the test now expects `DirectWebPlayerActivity` (2-line change: import + assertion). Existing evidence: `UrlEntryActivityTest` **12/12 PASS** in the 2026-12-10 root suite; not rerun in the independent pass per smart-regression scope.

## 10. Stage 9 N-1…N-4 documentation correction (task §3)

The findings supplied by this task, and their current status, replace the earlier speculative table in the ANIME-PLAYBACK archive:

| Item | Supplied finding | Status at 2026-12-10 |
| --- | --- | --- |
| N-1 | `PlaybackCandidateProviders.production()` null gate is an intentional existing contract. | Preserved, still `null`; asserted by tests. |
| N-2 | `AnimeEpisodeIdentity` equality includes optional season/episode metadata; future persistent identity must separate auxiliary numbering. | Unchanged; no persistent identity implemented; decision remains open. |
| N-3 | Catalog ownership by the actual manifest was originally a caller-side obligation. | Now enforced server-side in `AuthorityResolver` before discovery. |
| N-4 | Discovery originally lacked private-IP/exact-host enforcement. | Enforced by shared transport + `PlaybackUrlPolicy` + exact `discoveryOrigin`; no widening. |

The original Stage 9 transcript was **not** recovered; this is a supplied-task mapping, not invented historical closure.

## 11. Evidence separation

| Source | What it actually proves |
| --- | --- |
| Kimi production changes (2026-12-10 09:38–11:17) | Files listed in §5; no separate Kimi acceptance was completed — the session looped on a failing fixture and was stopped at 11:24. |
| DeepSeek recovery (this acceptance) | Test-fixture expiry correction (`ProviderAuthorityContractTest` evidence now `testNow + 30_000`), rebuild, `install -r`, device smoke, documentation. **No production logic changed by recovery.** |
| Developer/root test evidence | Full suite 143 suites / 1175 tests, 0 fail/error/skip, plus `pinnedRealTlsTest` 1/1 (2026-12-10, root-run). Not independent QA. |
| Independent QA | Fresh OpenCode `tester · deepseek-v4.1-flash`, 9 classes / **62 tests / 0 failures**, exit 0. |

## 12. AUTH-01…AUTH-26 status

PASS = directly executed and asserted; INDIRECT = enforced in code, asserted through a neighboring case; NOT RUN = no executed case this round.

| Case | Status | Evidence |
| --- | --- | --- |
| AUTH-01 missing owner fails closed | PASS | `productionDefaultGatesOwnerBeforeDiscoveryAndCandidateCreation` |
| AUTH-02 explicit authorization reaches discovery | PASS | `explicitTrustedCallerReachesDiscoveryAndTypedSessionWithoutRediscovery` |
| AUTH-03 catalog-only provider not stream-authorized | PASS | `metadataWithoutOwnerOrExternalGrantCannotBecomeCandidate` |
| AUTH-04 disabled provider causes no request | INDIRECT | `ProviderScopedAuthorization.kt` enabled check; no dedicated case |
| AUTH-05 metadata cannot create authorization | PASS | same as AUTH-03 |
| AUTH-06 returned media URL cannot self-authorize | PASS | `namespaceAndResolvedHostMismatchFailClosed`, host-role cases |
| AUTH-07 provider identity mismatch rejected | PASS | `exactIdentitySourceAndConfigurationAreMandatory` |
| AUTH-08 manifest/catalog/video provenance mandatory | PASS | `returnedCatalogMismatchesFailClosedBeforeMetadataOrStreamRetrieval` |
| AUTH-09 incorrect discovery host rejected | INDIRECT | exact `discoveryOrigin` check |
| AUTH-10 unknown media host rejected | PASS | accepted-lease host separation cases |
| AUTH-11 private DNS destination rejected | PASS | `urlPolicyRejectsHttpPrivateAndUnlistedHosts` |
| AUTH-12 unsafe redirect / HTTPS downgrade rejected | PASS | `httpPrivateAndUnlistedReferencesAreRejected` |
| AUTH-13 cross-host sensitive headers stripped | PASS | `crossHostRedirectStripsSensitiveRequestHeaders` |
| AUTH-14 configuration does not substitute authorization | PASS | configuration-digest mismatch cases |
| AUTH-15 removed/disabled source cannot start playback | INDIRECT | `storeNotifiesOnlyAfterSuccessfulActualMutation…` + `invalidateByNamespace` |
| AUTH-16 changed configuration invalidates stale authorization | PASS | `exactIdentitySourceAndConfigurationAreMandatory` |
| AUTH-17 exact candidate enters typed session | PASS | `singleLaunchCarriesOnlyOpaqueTypedSessionAndOwnerIdentity` |
| AUTH-18 invalid/mismatched session fails closed | PASS | `nonceExpiryRevocationAndRolesAreRevalidatedForSessionAndResolver` |
| AUTH-19 no second discovery | PASS | `resolverDoesNoSecondLookupAndRequiresEveryTypedAssociation` |
| AUTH-20 cancellation prevents stale launch | PASS | `stopCancelsPendingSingleLookupWithoutStartingPlaybackOrCreatingSession` |
| AUTH-21 Anime progress isolation | NOT RUN | outside the 62-test scope |
| AUTH-22 canonical keys + `production()==null` | PASS | `PlaybackSubjectTest`, `productionProviderAndResolverAreEmpty` |
| AUTH-23 source registry contracts unchanged | PASS | `StremioAddonStoreTest` 12/12 |
| AUTH-24 shared transport regression | PASS | `PlaybackSecurityTest` 9/9 |
| AUTH-25 Film/Series/WEB playback regression | NOT RUN | smart-regression scope; earlier evidence retained |
| AUTH-26 UrlEntry finding resolved | PASS | 12/12 root run + routing contract (see §9) |

## 13. Independent DeepSeek QA evidence (task §14)

- Route: `opencode-go/deepseek-v4.1-flash`, `opencode v2.5.0`, agent `tester` (edit denied).
- Command: `.\gradlew.bat -g .gradle-ci16 --console=plain -x pinnedRealTlsTest :app:testDebugUnitTest` with nine `--tests` filters (ProviderAuthorityContractTest, AnimeEpisodeSelectionControllerTest, PlaybackHostRegistryTest, StremioAddonStoreTest, AnimePlaybackSelectionTest, PlaybackSessionStoreTest, PlaybackSubjectTest, AnimeDetailsActivityTest, PlaybackSecurityTest).
- Result: **BUILD SUCCESSFUL in 19s**, exit **0**, `testDebugUnitTest` executed, XMLs written 11:54:58.
- Totals: **62 tests, 0 failures, 0 errors, 0 skipped** (8 / 4 / 5 / 12 / 5 / 4 / 6 / 9 / 9).
- Verdict: **PASS** for the targeted scope; no fail-closed or security regression observed.
- Deliberately not run: full suite, PinnedRealTlsTest, lint, Release, device scenarios.

## 14. Correction rounds

**One** correction round, before independent QA: the contract test's evidence expiry used the `NOW` fixture epoch while `AuthorityResolver` reads wall-clock time, so an otherwise valid proof was rejected as expired (`Unavailable(OWNER_REQUIRED)`, `discoveries=0`). Correction was test-only (`testNow + 30_000`). Independent QA passed on the first run after that correction; **0 independent correction rounds**.

## 15. APK / build / install evidence

- `app/build/outputs/apk/debug/app-debug.apk`, **13,397,638 B**
- SHA-256 **`E2E96F10B4AB781FB2C1376CDE5FB9AD7FE1B967C7143665ED42ED9ED37525DF`**
- `assembleDebug` SUCCESS (2026-12-10); `install -r` SUCCESS at **11:45:14**
- `firstInstallTime=2026-12-03 09:30:16` unchanged; `lastUpdateTime=2026-12-10 11:45:14`
- The earlier `72A660E5…` artifact from ANIME-PLAYBACK-001A is superseded by this build.

## 16. AUTH-TV status (existing `emulator-5554`)

| Case | Status |
| --- | --- |
| AUTH-TV-01 normal Home startup | PASS (Home rails rendered) |
| AUTH-TV-02 Film and Series metadata | NOT RUN this round |
| AUTH-TV-03 Anime catalog + actual episode selection | PASS (non-first `Black Clover 2nd Season`) |
| AUTH-TV-04 missing authority safely unavailable | PASS (**“Bölüm kaynağı kullanılamıyor.”**) |
| AUTH-TV-05 no unauthorized player launch / auto grant | PASS (foreground stayed `AnimeDetailsActivity`) |
| AUTH-TV-06 repeat selection and cancellation | NOT RUN this round |
| AUTH-TV-07 Back restores exact card/episode focus | PASS (same bounds `[497,244][671,555]`) |
| AUTH-TV-08 Sources/Stremio navigation | NOT RUN this round |
| AUTH-TV-09 URL entry navigation | NOT RUN this round |
| AUTH-TV-10 bounded fatal/ANR scan | PASS (`FATAL=0`, `ANR=0`) |
| AUTH-TV-11 registry/progress/install integrity | PASS (hashes identical, `firstInstallTime` unchanged, schema-aware SQL counts **NOT RUN**) |

Screenshots: `.gradle/anime-playback/device/`. These are unavailable-safe observations, not real-media playback evidence.

## 17. DATA-SAFETY-001

Baseline captured before install and compared after: eight preference files and DB main/WAL/SHM **byte-identical**. Registry: `stremio_addons.xml` `96ef90c8…` 3 records, `source_registry.xml` `09486c83…` 0, `film_source_registry.xml` `7dc9eb09…` 3. `applicationId`, namespace, signing and Room v1 untouched. No uninstall/Clear Data/wipe/signature repair.

## 18. Remaining prerequisites for authorized real media

1. A real, explicit trusted authorization channel (user/owner consent) that produces `OwnerAuthorityEvidence`; none exists today.
2. Persisted scope decision: which provider, which media, which discovery/media/redirect/segment/key hosts, and revocation/expiry policy.
3. Production binding of that channel to `AnimeEpisodeSelectionController.setOwnerAuthorityPolicy(...)`/`ownerProvider`, plus the UI or configuration decision the task deliberately deferred.
4. An actually authorized matching media item with host grants; then first-frame + ≥500 ms advancing position proof.
5. STREMIO-005B and ANIME-PLAYBACK-001B prerequisites remain independent and unmet.

## 19. Final HEAD / worktree

HEAD `3aceff4`; worktree 152 entries; no Git stage/commit/push/reset/clean/stash. Emulator left open on the ordinary Anime grid.

## 20. Final decision

**AUTHORITY FOUNDATION PASS — PRODUCTION AUTHORIZATION STILL BLOCKED.**

- STREMIO-005B: **BLOCKED — AUTHORIZED MEDIA REQUIRED**.
- ANIME-PLAYBACK-001B: **BLOCKED — AUTHORIZED MEDIA REQUIRED**.
- Actual real-media playback: **NOT RUN / NOT CLAIMED**.
- Required trusted inputs: explicit owner authorization record + exact host grants + authorized matching media.
