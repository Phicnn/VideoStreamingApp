# ANIME-PLAYBACK-001A — Controlled Anime Playback Integration

Date: 2026-12-09. Explicitly controlled integration, not real-media certification.

## 1. Executive status

**CONTROLLED INTEGRATION: PASS within the tested scope.**
**AUTHORIZED REAL-MEDIA E2E: BLOCKED — AUTHORIZED MEDIA REQUIRED / NOT RUN.**

Explicit selection of an actual returned Anime video now has a typed, provider-scoped route into bounded discovery, owner/host checks, source selection, an in-memory typed session and the existing native resolved playback chain. No new player, network library, persistent Anime progress/resume/favorites/library work or identity conversion was added. There is no real first-frame, decode or rendered-subtitle PASS.

## 2. Initial checkpoint

Verified at start, not assumed from history: branch `app/filmhub-new-architecture`, HEAD `3aceff4`, and **134 worktree entries =45 modified /40 added /49 untracked**. Previous Debug SHA was `0E4DF91E939383AFC132845162FD8C6B4CCC2AE9734A42C5B5CC1EF6F3462A0D`. Actual machine was the existing `emulator-5554`, Television_720p_API_30, AOSP TV on x86, 1280×720/density 213.

Agent/workflow and current/backlog/archive/code contracts were read. No standalone CODE REVIEW STAGE 9 or N-1…N-4 source transcript was found. Supplied constraints were treated as task input, not recovered archival certainty. Preserve all uncommitted/staged/untracked user work; no Git reset/stage/commit/push/clean/stash.

## 3. Stage 9 finding dispositions and traceability

| Input | Corrected finding (supplied by AUTHORIZED-PROVIDER-001A §3, 2026-12-10) | Current status at 2026-12-10 |
| --- | --- | --- |
| Stage 9 N-1 | `PlaybackCandidateProviders.production()` returning null is an intentional existing contract; do not activate it casually. | Still `null` (`PlaybackModels.kt:314-315`); asserted by `PlaybackSessionStoreTest.productionProviderAndResolverAreEmpty` and `PlaybackSubjectTest`. Preserved, not changed. |
| Stage 9 N-2 | `AnimeEpisodeIdentity` equality includes optional season/episode metadata; future persistent identity must separate auxiliary numbering from identity. | Data class still compares `seasonNumber`/`episodeNumber`; no persistent Anime identity was implemented. Future decision (provider identity + rawType + rawMetaId + rawVideoId) remains open. |
| Stage 9 N-3 | Catalog ownership by the actual manifest was originally a caller-side design obligation. | Now enforced before discovery in `AuthorityResolver.resolveVerified` (addon id == manifest id, manifest version, catalog membership, `manifest.permits("stream", …)`, compatibility) instead of caller-only trust. Hardened by AUTHORIZED-PROVIDER-001A. |
| Stage 9 N-4 | Discovery originally lacked private-IP/exact-host enforcement; future integration must protect discovery and playback network boundaries. | `BoundedPlaybackTransport` + `PlaybackUrlPolicy` enforce HTTPS, exact host and private-address rejection for discovery JSON and media preflight; `AuthorityResolver` pins `discoveryOrigin` to the exact namespace. `PlaybackSecurityTest` 9/9. |

These findings were **not** available in this package; they were supplied explicitly by the AUTHORIZED-PROVIDER-001A task on 2026-12-10 and are recorded here as the corrected mapping. This is still **not** a recovered original Stage 9 transcript, and no unseen original closure is claimed.

## 4. Implemented playback architecture

Added `AnimeEpisodeSelectionController` and a real D-pad-capable `AnimeEpisodeAdapter`. Metadata arrival alone never starts discovery, and no ordinary catalog browsing triggers a stream query. Actual catalog id/type and bounded declared search/genre are carried from the controller to details; legacy three-part routes remain display-only without a bogus catalog binding.

`AnimeDetailsActivity` validates normalized enabled installed addon URL/namespace, fetched manifest id, and exact owned catalog membership **before metadata retrieval**. Wrong catalog stops after the manifest request. The video click must bind an object referentially belonging to the current returned metadata; titles/indexes/number suffixes never select identity. `AnimeEpisodeIdentity` maps its distinct meta ID/raw type/video ID and real nullable metadata numbers. No sealed `PlaybackSubject` expansion or invented TMDb equivalence occurred.

## 5. Episode selection call chain

Actual selected catalog/card → manifest/addon provenance validation and unique catalog id/type → validated fetched `StremioMeta` → exact selected `StremioMetaVideo` membership and nonblank id → immutable episode identity → required resource/type/prefix/configuration checks → optional explicit `ownerProvider`, default null → bounded discovery → owner/exact-host approval → zero/one/multiple selection → typed session with one selected candidate → `PlaybackHostRegistry` exact grants → thin directURI resolver → `ResolvedStreamVerifier` → `PolicyDataSource` → existing `ArchivePlayerActivity`/Media3.

There is **no owner authorization source in production**; the default `ownerProvider` returns null, so valid metadata alone can lead only to OWNER_REQUIRED/unavailable before performing a stream lookup. Explicit test-only owner markers and registered exact hosts are fixtures, not a conferred real license. No production `PlaybackHostRegistry.register` call was added as a result of catalog metadata.

## 6. Session and resolver architecture

Trailing new model fields preserve old API/defaults. `PlaybackSessionKind`, `AnimePlaybackPayload` and `PlaybackSessionValidator` distinguish controlled Anime from legacy by explicit kind and identity, not merely nullable subjects. Session and candidates each bind the exact immutable identity; mixed or resolver-mismatched instances, fake TMDb keys, empty candidate sets and modes are rejected.

`PlaybackSessionStore` keeps UUID IDs, non-consuming valid reads/rotation, TTL60s, eight sessions maximum and three candidates maximum. The selection flow creates one selected-candidate session. `AnimePlaybackResolver` (`stremio-anime`) validates its own typed conditions and uses shared direct-URI adapter only; no second discovery, new subtitle lookup, new media engine or schema migration. Host grants must already exist externally; discovery/resolution does not widen them. Intents carry the opaque session UUID and bounded title—not stream URLs/provider credentials/cookies/tokens/configuration secrets.

## 7. Network and playback security

Refactored shared `BoundedPlaybackTransport`: actual URL policy on each hop, HTTPS enforcement, DNS private-IP rejection, exact-host checks, no downgrade/unknown-host redirect, at most three redirects, time bounds, cancellation/disconnect handling, bounded headers/secret-stripping and the prior JSON/media response limits. The common metadata GET/OAuth context covers JSON family MIME when present, accepts valid bounded JSON with omitted MIME, rejects HTML/bad MIME/invalid JSON and enforces 1 MiB response cap. This is shared logic extracted from the existing verifier, not a second network stack.

`StremioClient` recovers its old one-argument primary constructor/trailing-lambda shape and has an unambiguous secondary constructor for injected test DNS. Production uses actual DNS and guarded transport for JSON streams and redirect chains. Absent metadata response types do not silently enable playback; HTML is not parsed as media data.

Cacheable owner approval is never inferred from `resource`, prefix, header presence or target hostname. Candidate generation requires matching namespace, approved host sets, exact external `PlaybackHostRegistry` grant, and public DNS. Candidate headers preserve bounded owner baseline, then selected provider header context with proper override/bounds enforcement; the always-required host permission is separate. Sensitive header names are stripped case-insensitively across host changes. Extensionless, HTTP and unsupported content remain excluded; no extension fallback was installed.

## 8. Movie/Series regression assessment

Original Movie/Series constructors, canonical keys, IMDb mapping, legacy discovery/resolver behavior, direct-source fallback hosts, confirmation and subtitle/WEB contracts are preserved. `PlaybackCandidateProviders.production()` is intentionally **null** throughout. Existing WEB controls and `StremioSubtitleSupportIntegrationTest`/`StremioTurkishSubtitleTest` pass; no unrelated WEB/player factory activation was sneaked in through Anime.

Selected checks also exercise the existing **26 ArchivePlayerActivity tests** and two new explicit Anime isolation tests. These are limited relevant regressions, not whole-app certification. A separate accidental full-suite run by one independent tester exposed an unrelated current-tree `UrlEntryActivityTest` failure expecting `SourceResultsActivity` while current DIRECT-PLAY-007 reaches `DirectWebPlayerActivity`; it is an open worktree regression, not silently made green or attributed to Anime.

## 9. Anime progress isolation

Typed Anime mode explicitly bypasses legacy resume loading, seek/resume restoration, periodic progress update, confirmed-position saves, pause/Back/stop/destroy persistence, legacy source fallback paths and position restoration to savedInstanceState. No MovieProgressSink/EpisodeProgressSink/TmdbLibraryStore/SeriesResumeStore/Room/history/favorites writes or fake canonical subject keys happen. No `Continue Watching` entry is created. `ArchivePlayerActivity` preserves explicit Media3 first-frame + advancing-position confirmation; no state ready/stream-verified shortcut was added for Anime. Fixtures demonstrating no sink writes are not claims that a real first frame rendered.

## 10. Modified files

Production: `data/playback/PlaybackModels.kt`, new `BoundedPlaybackTransport.kt`, `PlaybackSecurity.kt`; `StremioClient.kt`, `AnimeStreamDiscovery.kt`, `StremioPlaybackResolver.kt`, `StremioPlaybackSupport.kt`; new `AnimePlaybackOwner.kt`, `AnimePlaybackResolver.kt`, `StremioDirectPlaybackAdapter.kt`; `AnimeDetailsActivity.kt`, `AnimeCatalogActivity.kt`, `AnimeHomeSection.kt`, new `AnimeEpisodeSelectionController.kt`, `AnimeEpisodeAdapter.kt`; `activity_anime_details.xml`, new `item_anime_episode.xml`, limited text resources; targeted existing/new security/session/details/player/UI regression tests, plus coordinator documentation.

Other user changes and historical dirty files were not reverted. Package namespace/applicationId/signing/config stack/Room v1/registries remain intact. No dependency/SDK/Gradle version upgrade, second HTTP stack, WebView/new engine, JS extraction, MAL/AniList/IMDb conversion or global Anime search was introduced.

## 11. AP-01…AP-26 proof matrix

| ID | Evidence | Result |
| --- | --- | --- |
| AP-01 selected exact video | Own source binding → immutable raw meta/video identity from selected returned object | PASS |
| AP-02 foreign video | Referential membership of current returned videos rejects foreign/copy input before calls | PASS |
| AP-03 foreign catalog | Wrong id/type (including Unicode) ends at manifest only; no meta/stream query | PASS |
| AP-04 blank/missing id | Missing/nonmatching/null/blank id returns before owner/request | PASS |
| AP-05 disabled provider | Enabled and actual installed owner checks stop query | PASS |
| AP-06 catalog/meta only | No declared stream ⇒ no stream request | PASS |
| AP-07 resource/type/prefix/config | Incompatible declaration/allowed options/search closed | PASS |
| AP-08 namespace/provenance | Normalized addon URL/manifest/owner mismatch fails closed | PASS |
| AP-09 opaque transport | Space `%20`, plus `%2B`, slash `%2F`, colon `%3A`, percent `%25`, independent of title/index | PASS |
| AP-10 zero candidates | Explicit unavailable/owner-required states | PASS |
| AP-11 one candidate | Exact typed selected-candidate handoff, not a playback claim | PASS |
| AP-12 multiple candidates | Existing D-pad Stremio source picker, created from same discovery | PASS |
| AP-13 picker cancel | Callback subscription cleared; no player and no new fetch | PASS |
| AP-14 no redundant fetch | Chosen direct URI resolved locally, not queried again | PASS |
| AP-15 identity mismatch | Session/candidate identity or resolver mismatch fails closed | PASS |
| AP-16 missing/expired session | Current/load/retry checks reject missing/expired session | PASS |
| AP-17 mode isolation | Explicit Anime/LEGACY kind and identity prevents mixed state | PASS |
| AP-18 host/network admission | HTTP, private DNS, unsafe hosts/disabled owner blocked before connection | PASS |
| AP-19 redirect/header protection | Redirect/deadline/HTTPS/secret-header verification preserved | PASS |
| AP-20 timeout/cancellation | Separate timeout/provider/null cancellation and no stale launch | PASS |
| AP-21 repeat input | Same pending input coalesced; selection/focus change cancels old generation | PASS |
| AP-22 no Anime progress | Literal no-write checks during resume/confirmation/pause/back/destroy/saved state | PASS |
| AP-23 Back cancellation/focus | Pending stops prevent launch, cancel messages drain, exact video-focus/card-viewport restoration | PASS |
| AP-24 protected Film/Series | Canonical keys, constructors and `production()==null` unchanged | PASS |
| AP-25 legacy discovery/resolver/WEB | Shared direct URI, WEB controls and subtitle isolation regressions pass | PASS |
| AP-26 Anime navigation/UX | Ordinary Anime grid/details and D-pad/focus behavior remain native/preserved | PASS |

Twenty-one selected suites in the final matrix produce the full outcome. No actual authorized content/codec proof is inferred from this table.

## 12. Independent DeepSeek QA evidence

Actual route: `tester · deepseek-v4.1-flash`, provider `opencode-go/deepseek-v4.1-flash`. No Kimi substitution.

The final tester recompiled and invoked explicit filters for 21 classes only:

```powershell
.\gradlew.bat --offline --no-daemon --max-workers=2 --console=plain :app:cleanTestDebugUnitTest :app:testDebugUnitTest --tests <each of the 21 actual test class FQNs from current XML extraction>
```

Exact class filters and matches are retained in `.gradle/anime-playback001a-final-scoped-qa.log`. An explicit unfiltered full-suite run was not used as AP acceptance.

| Group | Count |
| --- | ---: |
| Previous protected foundation 106 plus relevant two explicit regressions (catalog route and raw-ID path encoding): 23 identity + 6 discovery + 17 catalog + 12 addon + 6 subjects + 4 session + 9 playback security + 7 policy + 15 home + 9 technical category | 108 |
| Additional typed selection | 5 |
| Secure metadata transport | 4 |
| Episode-selection controller | 4 |
| Details/provenance/cancellation | 9 |
| Anime player progress isolation | 2 |
| Existing player lifecycle | 26 |
| WEB health + UI + media-key | 10 + 8 + 4 |
| Stremio subtitle integration + Turkish behavior | 3 + 3 |
| **Final total** | **186** |

Final actual result: **186/186 PASS, 0 failure/error/skip** across those 21 suites. Separate `PinnedRealTlsTest`: **1/1**, never folded into that total. The SDK XML warning was not represented as false application pass evidence.

## 13. Engineering and correction rounds

Rapid build compatibility repairs were also recorded, not masked as testing success: constructor shape and secondary DNS wiring, legacy missing-MIME valid bounded JSON behavior, proper Robolectric Android JSON execution, lifecycle/accessor/resource-id test typing changes.

1. Independent run reproduced **151/154: three fixture failures** (metadata-only source expectation, double destroy, asynchronous cancel on paused looper). Corrected only those fixtures, re-proved metadata-only/no-query semantics, added raw literal plus/percent/stop coverage.
2. Fresh independent scoped run **184/184 PASS**, with two low residuals: catalog-mismatch explicit proof and a canceled-loading label/focus return issue; unrelated `UrlEntryActivityTest` separately identified as a current-tree/non-AP failure, not altered.
3. Minimal onStart correction resets only stale loading status and restores exact selected-video focus without restarting discovery. Added explicit wrong catalog id/type HTTP-path checks and resume-focus fixture. Fresh scoped DeepSeek response: **186/186 PASS**.

No independent QA round was replaced or downgraded. PO and broad release validation were not requested or used.

## 14. APK/build/install evidence

Debug build command: `:app:assembleDebug`, standard offline/workers/no-daemon options. Build success. Only existing emulators `emulator-5554`, `install -r`.

| Property | Final value |
| --- | --- |
| File | `app/build/outputs/apk/debug/app-debug.apk` |
| Bytes | **13,397,638** |
| SHA-256 | **72A660E57428EA5D520C70E8ED8420A0E3C3C4A58DE0DCC0BBF4AA54B13CBD4D** |
| Install | **Success** |
| Device base-APK hash | **matches local artifact** |
| firstInstallTime | **2026-12-03 09:30:16, unchanged** |
| lastUpdateTime | **2026-12-09 18:00:34** |

No uninstall, Clear Data, wipe, source repair, signature repair, new AVD/PPixel or migration.

## 15. Actual AP-TV-01…AP-TV-11 observations

| Case | Actual final-device result |
| --- | --- |
| AP-TV-01 normal Home | Native `CatalogHomeActivity`; startup verified. |
| AP-TV-02 Film | Real card and `TmdbMovieDetailsActivity`: `2 Aile Arasında`, 2026, `2s 17dk`, real displayed cast. No Play was used. |
| AP-TV-03 Series | `Law & Order: Special Victims Unit`; season list S0/S1/S2/S3 and actual episodes S1E1 44dk, S1E2/S1E3 43dk. No episode Play. |
| AP-TV-04 Anime card/detail | Non-first **Xian Ni**, original bounds `[106,234][280,545]`; actual real `AnimeDetailsActivity` and matching title. |
| AP-TV-05 episode-row selection | D-pad moved to real `S1E1 · Leaving Home` episode-row action; selected explicit episode, not automatic metadata discovery. |
| AP-TV-06 unsupported source response | Selected operation showed **“Bölüm kaynağı kullanılamıyor.”**; foreground remained detail, no player/picker. No authorized real media is testified or claimed. Current owner is unavailable and no stream declaration supplies an owner grant. |
| AP-TV-07 Back/focus/viewport | Returned to exactly Xian Ni, same bounds `[106,234][280,545]`, clickable true, Anime heading and same visible card sequence/viewport. |
| AP-TV-08 repetition/cancellation | Multiple CENTER repeats did not duplicate player/picker or produce stale session; Back canceled pending and restored the selected card. |
| AP-TV-09 Sources/Stremio | Verified `unifiedStremio` focus → actual `StremioAddonsActivity` → Back to UnifiedSources → normal Back to CatalogHome/Anime. No source add/edit/toggle/save/apply occurred. |
| AP-TV-10 bounded crash scan | Correct exact final scan **FATAL=0, APP ANR=0**. Effective UI goes back from Sources to an actual populated Anime grid; earlier **Sources screen/helper mismatch** was not mislabeled as Anime display. |
| AP-TV-11 data preservation | Three registry hashes/counts unchanged (3/0/3); DB main/WAL/SHM hashes exactly pre→post; firstInstallTime unchanged. Relevant progress schema/count inspection **LIMITED** because SQLite not installed; raw rows never exported. |

These are metadata/controlled-integration TV observations, not real-playback correctness. Earlier shell argument/clock/style helper mistakes were investigated as harness-only and are not counted as application faults or PMI crashes. A bounded No-stream/status check does not certify broad provider Authorization/ownership.

Relevant metadata captures: `app/build/device-001/AP-TV-02-film-metadata.png`, `AP-TV-03-season-episodes.png`, `AP-TV-05_06-selection-unavailable.png`, `AP-TV-07-back-restored.png`, `AP-TV-10-actual-anime-grid.png`. Sources-sensitive URL contents are not reproduced in this report; only activity/focus summaries are relied upon for its navigation proof.

## 16. DATA-SAFETY-001 results

| Document | Before → after status | Structured result |
| --- | --- | --- |
| `stremio_addons.xml` | same sha `96ef90c80fac6edbfcde5e23901c18baaa6de55e3226608d7a91587deadacf34` | 3 → 3 records |
| `source_registry.xml` | same sha `09486c833b3cbf08c3c2742337c64b0c1f086f11a6ef13f4b83f06e4e0eed6af` | 0 → 0 records |
| `film_source_registry.xml` | same sha `7dc9eb09f743486ddff061af50278050ad3f8e42fa9ec4654e5acf1919f72d9d` | 3 → 3, current 1 manual + 2 discovered retained |

Database `video_app_database`, `-wal`, `-shm` SHA values match initial controlled-run baselines:
`9010186c5c083155a45673017d1e31c2a178e63cc15a57bbffde4d1956a23dad`,
`854ac23b9dbef4b75ba4fea6fd31b4a4dd7123bea19dea4f1e5855990232e766`,
`39f39f61d19345ebf40ed6dee8fbd9d23de6a05543bd2b6977459d570795c5fb`.
This is privacy-preserving file-level evidence, not an export of rows or proof of an independently calculated table-row count. No SQLite reader exists on this device; **schema-aware count extraction: NOT RUN**. Room v1/code schema unchanged.

## 17. Remaining risks and limitations

- There is still **no user-authorized matching media, real owner-authority, exact-host grant or authorized release/subtitle execution**. Declared config/header content is not a valid authority or codec/ownership proof. Coloring metadata/eligible episode does not produce activation.
- Future permanent identity must use a stable **privacy-safe** provider identifier/rawType/rawMetaId/rawVideoId relationship. Title/season/episode are auxiliary presentation data, not required persistent identity parts. Existing immutable episode equality was not otherwise changed; no permanent schema was introduced now.
- A future real owner UI/permission provider must supply explicit legal owner approval through an appropriate trusted policy channel. Simply construct `AnimePlaybackOwner` from returned media JSON would be forbidden. Current default owner is null.
- Extensionless media and inadequate declarations/permissions remain unsupported intentionally. No host grant only because a CDN returned a media URL.
- `onStart` committed-launch branch may still retain a formerly available loading label (cosmetic/report concern from independent review). Real return-after-play cannot be exercised until real matching authorized content exists; do not infer real codec success.
- Original Stage 9/N-1…N-4 transcript not found; explicitly unconferred original-finding closures must not be invented. Original raw early environment SQLite source/table counts and broader unrelated current-tree guarantees are not claimed.
- Full suite, lint, Release, PO, unrequested UI redesign, global search/platform catalog, persistent progress/library/favorites, cross-provider identity federation and future title-based matching remain excluded. `UrlEntryActivityTest` is a separate known regression explicitly kept open.

## 18. Final HEAD / worktree

HEAD remains **`3aceff4`** on branch `app/filmhub-new-architecture`. Before coordinator docs there were **146** real entries, separating this work from the starting 134 without pretending all changes belong to this package. New archive adds one entry, final status **147** (45 modified /40 added /62 untracked if composition is computed from current porcelain). Existing user work was preserved; there was no Git stage, commit, push, reset, clean or stash.

## 19. STREMIO-005B status

**BLOCKED — AUTHORIZED MEDIA REQUIRED.** No matching content, legal owner-auth flags, first rendered frame, real advancing playback position, codec/legal caption release, matching subtitle timing/timing offset or production host grant was observed. Nothing in the new typed bridge or JSON/network changes removes that blocker.

## 20. ANIME-PLAYBACK-001B readiness

**BLOCKED / NOT RUN.** A user-authorized matching media source plus explicit owner approval, actual matching codec/subtitle delivery conditions and a separate real-media assessment are mandatory. Controlled gate/session/resolver fixtures cannot replace real rendered frame or position proof. Do not promote this to an authorized playback certification by UI metadata alone.

Emulator left **OPEN** on the actual ordinary Anime grid. **STOP after this package; do not start another package automatically.**

