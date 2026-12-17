# AUTHORIZED-PROVIDER-001E-2 — Active Playback Revocation & Lifecycle

Date: 2026-12-10 · Branch `app/filmhub-new-architecture` · HEAD `3aceff4` (unchanged)
Mode: SCOPED SECURITY IMPLEMENTATION + independent QA + Code Review + targeted device gate
Owner: Berkay · External Technical Director: ChatGPT · Local Task Orchestrator: DSH Main Progress
(DeepSeek V4.1 Flash, High)
Senior Developer: `senior-engineer · openai/gpt-6.1-sol#high` (OpenCode CLI) — 25.8 min + 5.4 min
narrow follow-up
Independent Tester: fresh `tester · opencode-go/deepseek-v4.1-flash#max` (OpenCode CLI) — 20.7 min

## 1. Status

**CLOSED — ACCEPTED IMPLEMENTATION AND VALIDATION SCOPE. Production playback remains BLOCKED (implementation closure is not production readiness).**

SEC-11 and SEC-15 are implemented at contract/fixture level and independently verified as **PARTIAL**:
no real decoded/buffered media, real Media3 renderer stop, real socket/TLS cancellation or device
timing was exercised. Production Anime playback stays fail-closed; `production()` is still `null`.
No device validation was performed — it is gated behind the independent Code Review.

## 2. Previous package closure

AUTHORIZED-PROVIDER-001E-1 is **CLOSED** by Owner approval after the External Technical Director
verdict SCOPED DISCOVERY & TRANSPORT PASS. Evidence preserved: independent QA 174/174, dedicated GLM
Code Review APPROVE WITH NON-BLOCKING FINDINGS (APE1-1…4, W-1), device 9 PASS + 1 NOT RUN, 11/11 data
hashes, zero FATAL/ANR/unexpected player launches, signing and `firstInstallTime` preserved,
DEVICE-06 focus container-level only, authorized playback NOT RUN.

## 3. Changed files (15: 8 production, 7 test)

| File | Change |
|---|---|
| `data/playback/ScopedSessionLifecycle.kt` (new) | Monotonic expiry deadline (`SystemClock.elapsedRealtime`), cancellable timer, idempotent observer cleanup, one-way invalidation. |
| `data/playback/PlaybackHostRegistry.kt` | Active invalidation and eviction notification, replay rejection, immutable grant snapshots. |
| `data/playback/ScopedAuthorityLease.kt` | Namespace generation binding so late registrations are rejected. |
| `data/playback/ScopedTransportPolicy.kt` | Lifecycle subscription and scope hand-off from the discovery connection. |
| `data/playback/BoundedPlaybackTransport.kt` | In-flight cancel/disconnect and revalidation at response-publication boundaries. |
| `player/PolicyDataSource.kt` | Cancellation of prepared/open connections, stale-read rejection, idempotent close. |
| `ui/archive/ArchivePlayerActivity.kt` | Main-thread hide/pause/stop/release on invalidation, stale-callback guards, existing unavailable UI. |
| `data/stremio/AnimePlaybackOwner.kt` | Narrow follow-up: all DNS validation completes before any candidate is built, then authority is revalidated before every candidate and immediately before returning (closes the DNS-window publication race). |
| Tests | `ScopedSessionLifecycleTest` (23), `ScopedInvalidationIntegrationTest` (7), `ScopedTransportCancellationTest` (9), updated `ScopedTransportPolicyTest` (30), `PolicyDataSourceTest` (15), `ArchivePlayerAnimeActivityTest` (21), `AnimePlaybackSelectionTest` (15). |

No orchestrator-owned document, manifest, Room, dependency, UI-resource or build file changed.

## 4. Lifecycle contract implemented

- Registry invalidation makes the authority unreachable synchronously; callbacks run outside the
  registry/state locks.
- Expiry uses a monotonic `SystemClock.elapsedRealtime()` deadline and fires without any network read
  or position progress — buffered, paused, backgrounded and idle playback are all covered.
- Same-thread invalidation starts cleanup in the same call; other threads post to the main looper.
- Termination: stop presenting media, pause/stop/release the player on the main thread, cancel pending
  playback work, close data sources, clear transient scoped state, show the existing unavailable UI.
  Cleanup is idempotent; a released player or a replacement session cannot be affected by stale
  callbacks.
- **No millisecond upper bound is claimed**: dispatcher, looper and platform cleanup latency are not
  bounded by this implementation.
- Background `onStop` releases the player; returning revalidates authority. Already transmitted bytes
  cannot be recalled.

## 5. Verification

Developer, command A — exit **0**, 15 classes / **189 tests / 0 failures / 0 errors / 0 skipped**:
```powershell
.\gradlew.bat -g .gradle-ci17 --console=plain -x pinnedRealTlsTest :app:testDebugUnitTest --tests "com.beswatch.app.data.playback.*" --tests "com.beswatch.app.player.*" --tests "com.beswatch.app.ui.archive.ArchivePlayerAnimeActivityTest" --tests "com.beswatch.app.data.stremio.AnimeStreamDiscoveryTest"
```
Developer, command B (dependent consumers) — exit **0**, 4 classes / **65 tests**, all green
(`ProviderAuthorityContractTest`, `AnimePlaybackSelectionTest`, `ProviderAuthorizationRepositoryTest`,
`StremioAddonStoreTest`).

The first run failed 178/182 with four fixture defects (a consent fixture missing the AtomicFile
shadow; three Activity tests still expecting a cleared Job field). Fixtures were corrected without
weakening security assertions; an earlier race-fix attempt was validated by 8 of 15 tests failing on
the old code before the production fix.

Independent Tester (`tester · deepseek-v4.1-flash#max`, fresh session, 20.7 min): both commands forced
with `--rerun-tasks`; **A 189/189 and B 65/65, zero failures/errors/skips**, 30 contract items with
file:line evidence, no assertion weakened, change-set containment confirmed. The tester explicitly
noted the CLI did not print the reasoning variant and did not claim it independently.

## 6. Cumulative SEC status

| Finding | Status |
|---|---|
| SEC-01 | CLOSED within player-admission scope |
| SEC-02, 03, 04, 05, 14 | CLOSED within 001C scope |
| SEC-06, 07, 09, 13 | PARTIAL |
| SEC-08, 10, 12 | CLOSED within their explicitly implemented contracts |
| **SEC-11** | **PARTIAL** — contract and fixture-level active revocation/expiry implemented; real decoded/buffered media, renderer stop and device timing NOT verified |
| **SEC-15** | **PARTIAL** — in-flight cancellation, generation/owner guards and the DNS-window candidate race closed; the final return is not atomic with revocation and real socket/TLS cancellation is unverified |

No system-wide security closure is claimed. APD-1…5 and APE1-1…4 and W-1 are preserved.

## 7. Remaining limitations

- Real Media3 renderer stop on decoded/buffered media, real socket/TLS cancellation and device timing
  are **NOT RUN**.
- Invalidation-to-stop has no millisecond bound; platform latency is unbounded.
- The final candidate return is not atomic with a concurrently arriving revocation (downstream session
  and player checks still reject it).
- Snapshot changes rely on existing store notifications and repository-observed drift; no new watcher
  for unreported external changes.
- Replay history at 4096 keys rejects new scoped registrations fail-closed until process restart.
- SEC-09 PARTIAL and APE1-3 preserved; APE1-1 stays with 001E-3; APE1-2 remains an unresolved HLS
  sub-role requirement.

## 8. Independent Code Review handoff

Review request for the dedicated Code Review session (`infron/z-ai/glm-5.3:free`, strict read-only):

1. Can an invalidated or expired scoped session keep presenting buffered or decoded media?
2. Is expiry enforced without network activity, with a monotonic deadline, and can wall-clock changes
   or stale timers extend authority?
3. Is cleanup idempotent, main-thread-correct, and free of duplicate release, leaked listeners or
   leaked timers?
4. Can one session's invalidation stop an unrelated valid session?
5. Are there remaining races between revocation and registration/admission/initialization/publication?
6. Is the candidate-publication race genuinely closed at every publication point?
7. Are in-flight cancellation claims limited to what the platform provides (no claim that transmitted
   bytes are recalled)?
8. Do Film/Series/WEB/direct sessions keep their previous behaviour, with no Anime lifecycle rules
   leaking into them?
9. Are the security contracts from 001C…001E-1 preserved (identity, revision, admission, provenance,
   roles, redirects, headers, peer validation, zero global grants, no fallback)?
10. Do the tests prove the contracts rather than merely passing?

## 8a. Independent Code Review — ACCEPTED (2026-12-10)

Dedicated Code Review DSH session (`infron/z-ai/glm-5.3:free`), strict read-only: **0 confirmed
defects**, **0 confirmed authorization bypasses**, verdict **APPROVE WITH NON-BLOCKING FINDINGS**. The
External Technical Director approved progression to the device validation gate.

| ID | Finding | Disposition |
|---|---|---|
| APE2-1 | Presentation window between synchronous authority invalidation and main-thread player cleanup. | Preserved; security final gate |
| APE2-2 | Actual Android blocked-read/socket interruption behaviour remains unverified. | Preserved; SEC-15 stays PARTIAL |
| APE2-3 | Potential re-registration of an evicted scope key. | Preserved; not classified as exploit or as safe without further evidence |
| APE2-4 | Replay tombstone capacity exhaustion fails closed until process restart. | Preserved; documented limitation |
| APE2-5 | Final candidate publication is not atomic with revocation; downstream authority boundaries revalidate. | Preserved; SEC-15 PARTIAL |

APD-1…5, APE1-1…4 and W-1 remain preserved and unchanged. No correction is implemented in the device
validation package.

## 8b. Targeted device gate — PASS (2026-12-11)

Executor: **DeepSeek V4.1 Flash, reasoning Max** (delegated DSH session). Existing AVD
`Television_720p_API_30` booted without wipe or snapshot load. Build `assembleDebug` 31 s exit 0; APK
**13,397,638 B**, SHA-256 **`3643b6cec49ea223733b4c55888e93c8046e09e59891b982f5bb6e4d4e84671f`**;
`install -r` Success, on-device hash identical, `firstInstallTime` preserved; provider records 3/0/3
match history; 11/11 data hashes identical; logcat 0 FATAL/ANR/security/player starts.

E2-TV-01…08: **8/8 PASS** (startup 1231 ms; Movie and Series detail navigation with D-pad and BACK;
Anime S1E2 fails safe with no player; back/focus byte-identical; background→foreground HOT 83 ms same
pid; restart 1420 ms with repeated fail-closed; data and stability clean).

NOT RUN: real Media3 playback, first frame, buffered/paused revocation, background expiry on
authorized playback, decoder/renderer termination, real socket/TLS cancellation, measured revocation
latency. The gate does not prove renderer termination or transport cancellation. Detail:
[device archive](AUTHORIZED-PROVIDER-001E-2-DEVICE-2026-12-11.md).

## 8c. Formal closure (2026-12-11)

External Technical Director decision: **APPROVED FOR CLOSURE**; Human Project Owner (Berkay)
authorized formal closure by submitting the closure instruction. Status:
**AUTHORIZED-PROVIDER-001E-2 — CLOSED within its accepted implementation and validation scope.**

Accepted evidence: developer verification 254/254, fresh independent QA 254/254, GLM Code Review
APPROVED WITH NON-BLOCKING FINDINGS, targeted device validation E2-TV-01…08 PASS, 11/11 user-data
hashes unchanged, bounded runtime observation 0 FATAL / 0 ANR.

Preserved unchanged: security classifications **CLOSED within accepted scope** — SEC-01, SEC-02,
SEC-03, SEC-04, SEC-05, SEC-08, SEC-10, SEC-12, SEC-14; **PARTIAL** — SEC-06, SEC-07, SEC-09, SEC-11,
SEC-13, SEC-15; and all APD-1…5, APE1-1…4, APE2-1…5 and W-1 findings.

**APE2-3** (potential re-registration of an evicted scope key) remains tracked for the **Transport
Security Final Gate**; it is neither a proven exploit nor proven safe behaviour. Real renderer
termination, buffered playback revocation, socket/TLS cancellation and measured revocation latency
remain unverified.

`PlaybackCandidateProviders.production()` remains `null`. STREMIO-005B is **BLOCKED — AUTHORIZED MEDIA
REQUIRED**; ANIME-PLAYBACK-001B is **BLOCKED**; production Anime playback remains **BLOCKED**.

## 9. Next steps

Await independent Code Review and Owner authorization; device smoke follows only after both. No device
command, APK install or emulator operation was executed in this package.
`AUTHORIZED-PROVIDER-001E-3` is **not** started. STREMIO-005B and ANIME-PLAYBACK-001B remain **BLOCKED**.
