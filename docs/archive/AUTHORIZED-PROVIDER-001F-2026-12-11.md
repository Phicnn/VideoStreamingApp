# AUTHORIZED-PROVIDER-001F — Controlled Reference Provider & Native Media3 Playback

Date: 2026-12-11 · Branch `app/filmhub-new-architecture` · HEAD `3aceff4` (unchanged)
Mode: IMPLEMENTATION GATE (JVM) + independent QA · **PENDING INDEPENDENT CODE REVIEW**
Owner: Berkay · External Technical Director: ChatGPT · Local Task Orchestrator: DSH Main Progress
(DeepSeek V4.1 Flash, High)
Senior Developer: `senior-engineer · openai/gpt-6.1-sol#high` (fresh OpenCode session) — **20.8 min**
Independent Tester: fresh `tester · opencode-go/deepseek-v4.1-flash#max` — 14.4 min

## 1. Status

**CLOSED WITHIN ACCEPTED CONTROLLED REFERENCE PLAYBACK AND LIFECYCLE VALIDATION SCOPE (2026-12-16).** Implementation + independent QA PASS; Stage 27 Code Review accepted; Stage 28 controlled authorized playback validation PASS; Stage 29 independent Codex review APPROVE WITH NON-BLOCKING FINDINGS; Stage 30 formal scoped closure.

The authorized Samplelib asset now flows through the real chain at JVM level: reference authority →
bounded scoped MEDIA preflight → candidate → typed session → `ScopedPlayerAdmission` → the existing
`ArchivePlayerActivity` factory (scoped `PolicyDataSource`) → native Media3. **No device playback was
performed** and none is claimed. `PlaybackCandidateProviders.production()` remains `null`; general
production Anime playback remains **BLOCKED**.

## 2. Authorized reference media (Owner-authorized, orchestrator preflight)

| Item | Value |
|---|---|
| URL | `https://samplelib.com/mp4/sample-30s-360p.mp4` |
| Origin | `https://samplelib.com:443`, direct 200, **no redirect** |
| DNS | `82.25.115.72` — public unicast, passes the existing public-address policy |
| HEAD | 200, `video/mp4`, `Content-Length 7,490,146`, `Accept-Ranges: bytes` |
| Range | 206, `Content-Range: bytes 0-65535/7490146` |
| Container / codecs | ISO BMFF (`isom`), faststart (`moov` at offset 36), **avc1 (H.264) + mp4a (AAC)** |
| Duration | **30.44 s** (`mvhd` timescale 1000 / duration 30442) |
| Credentials | **not required** (unauthenticated GET) |
| Permission | `samplelib.com/license.html` + `/terms.html` permit direct-URL use in apps/demos; load testing and production re-hosting are prohibited → bounded internal validation only |

Preflight was bounded (HEAD + two small range requests, ≤64 KiB each); no full download, no repeated
loops. Licensing/hosting evidence does not by itself prove runtime compatibility — device gate still
required.

## 3. Composition implemented

- **`ReferencePlaybackComposition`** (new, `data/playback/`): created only by an explicit programmatic
  `installForInternalValidation()` call; `prepareSession()` is one-shot and `close()` is revocable.
  Unreachable from normal UI, provider metadata, source registries or configuration; no
  “authorize-everything” flag; no debug bypass.
- **Authority:** genuine canonical snapshot, consent, entitlement evidence (Owner permission bound to the
  reference asset) and a ≤60 s lease are built through the existing repository/resolver contracts. No fake
  issuer, no unrestricted trusted owner; revision/snapshot/identity/host/role checks are unchanged.
- **Identity:** synthetic provider `beswatch-reference` with an explicit metadata id and a fixed opaque
  video id. Nothing is derived from a display title, catalog position, season number or external ID
  conversion; the asset is never presented as a commercial Anime episode.
- **Discovery/transport:** no fabricated Stremio endpoint. A locally reviewed descriptor is followed by a
  bounded scoped **MEDIA** preflight through the accepted bounded transport and scoped OkHttp client; no
  redirect authority; the media role only.
- **Player:** typed scoped session → `ScopedPlayerAdmission` → existing `ArchivePlayerActivity` →
  `PolicyDataSourceFactory` → native Media3. The `ArchivePlayerActivity` change is **observation-only**
  (records which factory/DataSource is actually selected) — no behaviour change to existing playback.
- **Revocation/expiry:** reuses the accepted 001E-2 registry/lease/lifecycle; revoke and expiry trigger
  session and player cleanup, including in-flight cancellation. No duplicate lifecycle manager.
- **Isolation:** no source-registry write, no persistent consent, no Anime progress/history/Room write;
  temporary in-memory position only. Movie/Series/WEB/direct and legacy `HttpURLConnection` untouched; no
  scoped→legacy fallback; no global Anime grants.

## 4. Changes (8 files: 3 production, 5 test)

Production: `data/playback/ReferencePlaybackComposition.kt` (new) · `data/stremio/ProviderAuthorizationRepository.kt`
(internal in-memory reader entry; existing store constructor and behaviour preserved) ·
`ui/archive/ArchivePlayerActivity.kt` (observation hook only).
Tests: `ReferencePlaybackCompositionTest` (10), `ReferencePlayerIntegrationTest` (2),
`ReferencePlaybackFixture`, `ReferencePlaybackRegressionTest`, `PlaybackConfirmationTest` (exact 499/500 ms
boundary and “READY/position alone is not a frame”).

No manifest, Room, dependency (OkHttp 4.12.0, Media3 1.2.1, AGP 8.2.2, Kotlin 1.9.22, SDK 34/24/34),
signing or UI-resource change.

## 5. Verification

Developer: mandated command **exit 0 — 24 classes / 325 tests / 0 failures / 0 errors / 0 skipped**
(323 → 325 after strengthening evidence); existing `PinnedRealTlsTest` 1/1 as a Gradle dependency.

Independent QA (fresh DeepSeek Max, forced): **325/325, exit 0, 0 corrections**; confirmed one-shot
isolation, genuine consent/entitlement/revision/snapshot construction (local-attestation caveat), synthetic
identity, scoped transport selection, observation-only Activity change, repository behaviour preservation,
and that the fixture performs **no real network access**. **QA rounds: 1.**

## 6. F-01…28

PASS at fixture/mocked level for F-01…F-28, with two honest caveats:

- **F-10:** the reference path issues a locally reviewed descriptor plus a bounded scoped MEDIA preflight;
  it does **not** execute an `AnimeStreamDiscovery` stream-endpoint round-trip (deliberate, to avoid
  inventing a provider endpoint).
- **F-16:** proves the exact production factory/DataSource selection and scoped engine path structurally at
  JVM level; real on-device DataSource selection is part of the device gate.

## 7. Remaining (device gate, NOT RUN)

Real `onRenderedFirstFrame`; position progression **≥500 ms** from a frame-anchored baseline; active
revocation/expiry during real playback with real IO/player cleanup; on-device confirmation that the scoped
`PolicyDataSource` is the one attached to the player; applicable ATV-08 coverage during controlled playback.

## 8. Findings and classification

SEC unchanged: CLOSED (SEC-01…05, 08, 10, 12, 14); PARTIAL (SEC-06, 07, 09, 11, 13, 15). No renderer,
active-revocation or real-provider-network evidence is claimed. ATV-07/08/09 still PARTIAL; TFG-2, STC-1/4,
APE1-2, APE2-4, AIC-1…3 preserved. W-1: **0 protected files changed** (orchestrator hash baseline re-checked
after the developer run). P-1: every modified test class executed by both developer and QA.

## 9. Independent Code Review handoff

For the dedicated GLM session (strict read-only): (1) reference-media authorization and its evidence;
(2) trusted reference-provider composition; (3) production/test isolation and one-shot reachability;
(4) identity provenance; (5) consent/entitlement/revision enforcement; (6) credential boundary (none
required — confirmed); (7) authorized discovery and its F-10 caveat; (8) scoped candidate/session/admission;
(9) actual Media3 DataSource selection; (10) pre-connect and TLS policy preservation; (11) first-frame
confirmation logic; (12) position-progression logic; (13) authority-triggered revocation; (14) expiry and
lifecycle; (15) progress/history isolation; (16) legacy compatibility; (17) test evidence quality;
(18) remaining Android playback requirements.

## 10. Evidence

`.gradle/ap001f-2026-12-11/` (prompt, developer output, QA output). Package **not** closed; 001F remains
open pending Code Review and the separate device gate. Production playback BLOCKED; STREMIO-005B and
ANIME-PLAYBACK-001B BLOCKED; ANIME-UNIFIED-SERIES-001 PLANNED.

## 11. Stage 28 device gate (2026-12-11)

Real native Media3 playback of the authorized Samplelib asset was demonstrated on `emulator-5554`: first rendered frame, **540 ms** position advancement after that frame, and authority-triggered termination during active playback (revocation at 1,601 ms with network IO in flight, watcher +2 ms, player detached +106 ms), plus paused revocation and real lease expiry (+35 ms after the deadline). F-TV-01…06 all PASS. Test-only driver (3 androidTest files); no production change; `production()` null. Independent verification: OK (5 tests, 79.1 s), repeated full-class run shows the documented single-use flakiness. Limitations: buffered-state revocation NOT RUN; byte-exact in-flight accounting PARTIAL. Detail: [001F device archive](AUTHORIZED-PROVIDER-001F-DEVICE-2026-12-11.md).

## 12. Stage 29 independent review acceptance (2026-12-16)

The Stage 29 independent Codex Code Review returned **APPROVE WITH NON-BLOCKING FINDINGS** and corrected
the evidence classification; the External Technical Director accepted it. The corrected dispositions are
recorded in the device archive §C3 and are summarised here:

- F-TV-01/02 **PASS**; F-TV-03/04 **PASS** for active and paused player revocation, with **in-flight
  network cancellation not demonstrated**; F-TV-05 **PASS** for real lease expiry during active, fully
  buffered playback (the +35 ms value is relative to the calculated deadline, not a direct reading of the
  internal monotonic deadline); F-TV-06 **PASS** for one-shot composition and expired-session isolation,
  with deterministic same-process repeatability unresolved.
- F-10 **PARTIAL** (no real Stremio discovery round-trip); F-16 **PASS** within controlled scoped
  Media3/DataSource integration; F-19/F-20 **PASS** for actual first frame and frame-anchored progression
  ≥500 ms; F-21/F-22 **PASS** for demonstrated player/lifecycle cleanup with active network cancellation
  **PARTIAL**; ATV-07/08/09 **PARTIAL**; `STATE_BUFFERING` revocation **NOT RUN**.
- The earlier inference that `bufferedPosition < duration` proves an active HTTP call or blocked socket is
  **withdrawn** (device archive §C1). The separate Android blocked-read cancellation experiment remains
  valid on its own and must not be combined into an end-to-end guarantee.
- The same-process `installForInternalValidation()` → `null` failure is an **unresolved repeatability
  finding**, not an intentional single-install contract (device archive §C2).
- Independent execution history preserved exactly: 5/5 PASS ≈79.105 s; same-process rerun 5 tests / 2
  failures (**not** PASS); fresh-process t05+t06 2/2 PASS ≈65.696 s. Shell exit 0 does not override an
  instrumentation failure report, and the first successful run has no retained complete logcat window, so
  no independently verified zero-FATAL/ANR claim is made for it.

Open non-blocking findings carried forward (not fixed here): unsupported in-flight IO inference and missing
direct cancellation evidence; unresolved same-process composition initialization failure; test static-state
dependencies and repeatability limits; pause timing measurement limits; pause/seek fallback limits; missing
explicit revoked-session relaunch evidence beyond the expired-session case; generic unavailable/error
message presentation; `STATE_BUFFERING` revocation gap. TFG-2, STC-1/4, APE1-2, APE2-4 and AIC-1/2/3 remain
applicable. C7 remains: runner startup and Activity launch accepted, scenario failure due to its empty real
MyList precondition.

## 13. Stage 30 formal closure (2026-12-16)

External Technical Director verdict: **APPROVED FOR SCOPED CLOSURE**. Human Project Owner (Berkay)
authorized formal closure by submitting the Stage 30 instruction.

**AUTHORIZED-PROVIDER-001F — CLOSED WITHIN ACCEPTED CONTROLLED REFERENCE PLAYBACK AND LIFECYCLE VALIDATION SCOPE.**

Preserved evidence: developer JVM matrix 325/325; independent JVM QA 325/325; `PinnedRealTlsTest` 1/1;
Stage 27 production Code Review acceptance; Stage 28 F-TV-01…06 PASS within the corrected boundaries;
genuine Media3 first rendered frame at 3,089 ms; frame-anchored progression 540 ms; video 640×360; active
authority-triggered revocation; observed active player detachment 106 ms and paused detachment 165 ms;
actual lease expiry during active, fully buffered playback; 12/12 unchanged user-data hashes within the
recorded file set; registry counts 3/0/3/1; installed artifact and `firstInstallTime` evidence; Stage 29
independent Codex review APPROVE WITH NON-BLOCKING FINDINGS. All timings are individual measurements, not
universal latency guarantees.

Cumulative security classification unchanged: **CLOSED within accepted scope** — SEC-01, SEC-02, SEC-03,
SEC-04, SEC-05, SEC-08, SEC-10, SEC-12, SEC-14; **PARTIAL** — SEC-06, SEC-07, SEC-09, SEC-11, SEC-13,
SEC-15.

Closure does **not** establish general production provider readiness, general Anime playback readiness,
system-wide network security certification, universal cancellation guarantees or complete Stremio
integration. `PlaybackCandidateProviders.production()` remains `null`; general production Anime playback,
STREMIO-005B and ANIME-PLAYBACK-001B remain **BLOCKED**.

Next planned product package: **ANIME-UNIFIED-SERIES-001 — PLANNED, PENDING SEPARATE AUTHORIZATION**
(unified Anime series card, evidence-supported season grouping, selected-season episode list, reuse of the
existing native Series detail UI). The independent Qwen ANIME-PROVIDER-RESEARCH-001 report is accepted as
research input with Technical Director corrections, **not** as implementation authorization.