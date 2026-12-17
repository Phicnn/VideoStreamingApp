# UNIFIED-IDENTITY-001 — Film/Series/Anime playback identity foundation

Completed validation date: 2026-12-09. Coordinator scope: **identity architecture, declaration compatibility and a carefully bounded metadata discovery entry; not playback activation.**

## 1. Scope and product choice

Movie/Series and Anime retain actual provider identities. Catalog presence, metadata availability or a matching ID prefix does not itself authorize a stream. Anime source identity stays opaque and separate from metadata identity; Anime playback is not enabled by this work. ANIME-PLAYBACK-001 was not started. STREMIO-005B remains **BLOCKED — AUTHORIZED MEDIA REQUIRED**. No actual media was played, no player/decoder/first-frame/subtitle proof was claimed.

Accepted early-read-only architectural decision: the preferred subject-pool direction remains possible later, but this task does **not** put Anime into sealed `PlaybackSubject`. Existing `PlaybackSubject.libraryKey` is a non-null canonical TMDb key. Turning an opaque Anime key into a fake canonical key, making it nullable, or failing only at runtime would alter protected Film/Series behavior. An independent immutable `AnimeEpisodeIdentity` is the smallest additive domain contract; a future Anime subject/persistence bridge requires a separate explicit storage/key design.

## 2. Starting checkpoint and preservation

- Branch/HEAD remains the originally recorded branch with **HEAD `3aceff4`**; no commit, push, reset, clean, stash or stage operation was executed. Existing staged/untracked work was retained; historical dirty-tree counts were not forced.
- `app/build.gradle.kts` confirms `namespace = "com.beswatch.app"` and `applicationId = "com.yourname.app"`; no package/application-ID migration was made.
- Approved target only: existing `emulator-5554`, existing Television_720p_API_30, reported AOSP TV on x86, actual 1280×720, density 213. No new/Pixel/other AVD.
- Existing TMDb constructors/key semantics, IMDb stream mapper, Room v1, registries/favorites/history/preferences/UI/dependencies/Media3 and closed host policy were not replaced by a new integration.
- Debug installation used only `install -r`; no uninstall, Clear Data, AVD wipe, user-store repair or destructive migration occurred.

## 3. Documentation/review discrepancy resolution

- `docs/archive/UI-ANIME-001-2026-12-08.md` had an incorrect code-namespace spelling in the AN-TV-01 record; the historical documentation typo was corrected to actual **`com.beswatch.app`**, not a source/package rename. Existing independent QA evidence and source packages were not retroactively changed.
- Original **AN-TV-01…20** report was a post-test evidence matrix. No separately stored original scenario-ID/definition file was found that independently proves exact original-ID mapping. Earlier user-accepted UI evidence remains accepted history, with this traceability caveat; no unobserved scenario was newly invented as PASS. The new **ID-TV-01…09** section below records only directly observed cases.
- Supplied AŞAMA 8/8.1 review decisions (typed episode identity, raw-type/ID preservation, fail-closed scope/configuration, no title/digit equivalence, conditional progress/key choice, temporal subtitle responsibility) were treated as user-provided integration constraints, not as a discovered executable transcript or authorization to use the forbidden external ZIP/resolver stack.
- Device/host observation showed `Europe/Istanbul` (+03:00) local time alongside corresponding UTC values. The older `06:30 UTC` display and `09:30` Istanbul display are compatible as format/timezone representations, but the older raw epoch was not available to prove exact epoch equality independently. This is recorded as a reporting discrepancy, not permission to backdate or rewrite timestamps.
- Non-root clock helper observed about **1 second within the 60-second drift budget** in the current round: no clock rewrite/root/AVD reset was performed. Metadata failures from earlier historic clock skew were not presented as valid positive metadata evidence.

## 4. Identity architecture

New `app/src/main/java/com/beswatch/app/data/stremio/AnimeEpisodeIdentity.kt` contains immutable:

- `providerNamespace: String` — trusted normalized installed-add-on URL supplied by the caller; **not** provider display name, ID prefix or title.
- `rawType: String` — actual returned `StremioMeta.type` (for example `series`); no forced `anime` type.
- `rawMetaId: String` — actual `StremioMeta.id`; catalogue provenance, not a substitute episode/video identifier.
- `rawVideoId: String` — actual selected `StremioMetaVideo.id`; nonblank and distinct field, never fabricated from title/index/meta ID.
- Emitted optional actual `seasonNumber`/`episodeNumber`; unknown remains null and negative values are rejected. No absolute-episode mapping or inferred season occurs.

`StremioIdentityMapper.animeEpisode(meta, video, providerNamespace)` returns null for missing/blank/negative unsafe inputs and otherwise preserves those raw values. Data-class equality includes namespace and all raw identity/numeric fields; no title or cross-provider numerical equivalence is added. Legacy Movie/Series IMDb normalization and `rawType` behavior remain untouched except for the appended Anime factory.

## 5. Existing Film/Series identity compatibility

- `PlaybackSubject.Movie` retains positive TMDb ID and `tmdb:movie:<id>` canonical key.
- `PlaybackSubject.SeriesEpisode` retains the true series ID, actual non-negative season/episode, exact normalized IMDb episode stream ID and `tmdb:tv:<id>:sXXeYY` canonical key/padding. Constructor behavior was not rewritten.
- `TmdbLibraryKey`, `TmdbLibraryStore`, `EpisodeProgressSink`, `MovieProgressSink` and `SeriesResumeStore` retain their TMDb/Room contracts. There is no new Anime room key, table, migration, favorite/history rewrite or permanent progress writer.
- `PlaybackSessionStore` stays an in-memory bounded handoff (TTL 60 seconds, maximum 8 sessions/3 candidates). The new identity classes do not create these sessions or write sinks.
- `PlaybackCandidateProviders.production()` is fail-closed (`null`). Early staged non-null production lookup activated by older work was rejected by independent baseline tests; only that gate was restored. Earlier typed fields/candidate/session APIs are preserved, so historical movie/canonical behavior was not discarded to force a test green.

## 6. Following a selected Anime episode toward a future bridge

The tested factory maps the exact selected returned metadata and video objects to an immutable episode identity. Missing/null/blank `video.id` produces no identity and cannot enter discovery. Companion/current-discovery entry does not select by title, card position, numbering or displayed IMDb/MAL value.

`AnimeStreamDiscovery.discover` accepts explicit trusted installed `StremioAddon`, actual fetched `StremioManifest`, actual episode identity, owned catalog declaration and temporary supplied configuration values. It has no title/provider-name-to-ID translation. UI episode selection and production player/resolver wiring remain excluded. If a provider's raw `video.id` is not the protocol's required stream selector, that must be rejected/examined later, not “fixed” by manufacturing a Kitsu/MAL/IMDb/IMDb episode ID.

## 7. Resources, prefixes and configuration

`AnimeEpisodeCompatibility.evaluate` emits explicit blockers: disabled addon, provider namespace mismatch, add-on/manifest mismatch, no declared stream, raw type/prefix mismatch and required configuration. `isEligible` only means those declarations/values are present and compatible; it is not `authorized`, `connected`, `playable` or `authenticated`.

Compatibility uses `manifest.permits("stream", identity.rawType, identity.rawVideoId)`, preserving resource-specific and inherited manifest-wide type/idPrefix semantics. Empty-prefix wildcard behavior remains the existing helper's rule; prefix compatibility never proves equivalent content between providers. `disabled` rejects even otherwise matching declarations. No installed catalog/meta/subtitle declaration is promoted to stream support automatically. No normalized namespace to ID-prefix substitution happens.

Required search requires nonempty caller-supplied value; declared non-search options require exact declared matching values when options exist. Empty defaults/mismatched choices are blocked. `catalog.isBrowsable` remains unchanged; eligible values do not turn opaque required query/auth input into an auto-browsable or authorized catalog. Values are ephemeral, not stored or logged. Nonblank presence is not a server credential-validity proof.

## 8. Bounded discovery vs playback activation

`AnimeStreamDiscovery` first evaluates all of the above guards; blocked sources never construct/fetch an endpoint. Only when eligible does it use existing `StremioAddonStore.streamEndpoint` + existing `StremioClient.fetchStreams`, exact actual raw type/video ID, existing `StremioSource` metadata and a 15-second outer bound. Parent cancellation is rethrown; no infinite work or fallback IDs are introduced. It keeps only HTTPS/direct `.mp4`/`.m3u8` metadata, rejects HTTP/nonmedia paths, and makes no player, decode, subtitle or host-authorization call. No new HTTP stack/dependency is added.

This entry point currently has no production UI caller; it is verified through isolated probe data, not real network/media. It satisfies a narrow safe discovery foundation without joining episode click/source picker/Media3/progress paths. Add-on persistence and the legacy candidate factory remain untouched. The synthetic fixtures proof syntax/policy behavior, not source ownership, valid real credentials or the legal right to play.

`StremioAddonStore.streamEndpoint` path-segment encoding received a narrowly scoped fix: `URLEncoder` spaces become `%20`, not form-style `+`; existing colon/slash/plus escaping and conventional `tt` IDs are unchanged. Subtitle endpoint behavior was deliberately not broadened.

## 9. Files changed in this work

New:
- `data/stremio/AnimeEpisodeIdentity.kt`
- `data/stremio/AnimeEpisodeCompatibility.kt`
- `data/stremio/AnimeStreamDiscovery.kt`
- `test/.../data/stremio/AnimeEpisodeIdentityTest.kt`
- `test/.../data/stremio/AnimeStreamDiscoveryTest.kt`
- this archive plus current-state/structure/backlog/index coordinator updates.

Modified: `StremioIdentityMapper.kt` (appended only Anime factory); `StremioAddonStore.kt` (only stream-path space encoding); `PlaybackModels.kt` (restored null production provider gate only, not deleting other existing fields); coordinator docs and the UI archive's documentation namespace typo. New discovery initially appeared in a literal dot-directory and was moved, byte unchanged, beside the other actual Stremio identity files; target/source parents and absence of overwrite were verified.

No SDK/Gradle/Kotlin/Media3/dependency/platform API update, new player/WebView, third-party resolver source integration, MAL/AniList live API, global Anime search, UI redesign, registry format migration or host-policy widening occurred.

## 10. Local and independent verification

Actual exact selected matrix command:

```powershell
.\gradlew.bat --offline --no-daemon --max-workers=2 --console=plain :app:cleanTestDebugUnitTest :app:testDebugUnitTest --tests com.beswatch.app.data.playback.PlaybackSecurityTest --tests com.beswatch.app.data.playback.PlaybackSessionStoreTest --tests com.beswatch.app.data.playback.PlaybackSubjectTest --tests com.beswatch.app.data.stremio.AnimeEpisodeIdentityTest --tests com.beswatch.app.data.stremio.AnimeStreamDiscoveryTest --tests com.beswatch.app.data.stremio.StremioAddonStoreTest --tests com.beswatch.app.data.stremio.StremioAnimeCatalogTest --tests com.beswatch.app.player.PolicyDataSourceTest --tests com.beswatch.app.ui.catalog.AnimeHomeIntegrationTest --tests com.beswatch.app.ui.stremio.AnimeCatalogActivityTest
```

Actual latest independent result: **106/106 tests PASS across ten classes, 0 fail/error/skip**, separate `PinnedRealTlsTest` **1/1**. Latest fresh XML times were 2026-12-09 12:55:11 +03:00; selected testcase timestamps are UTC equivalent. Compilation precedes final execution and contains the final source/path correction. Actual independent route was **`tester · deepseek-v4.1-flash`** via `opencode-go/deepseek-v4.1-flash`, never a DSH fallback or merely saved model configuration.

| Suite | Tests |
| --- | ---: |
| `AnimeEpisodeIdentityTest` (19 base ID checks and four supplementary lookup checks) | 23 |
| `AnimeStreamDiscoveryTest` | 5 |
| `StremioAnimeCatalogTest` | 17 |
| `StremioAddonStoreTest` | 12 |
| `PlaybackSubjectTest` | 6 |
| `PlaybackSessionStoreTest` | 4 |
| `PlaybackSecurityTest` | 9 |
| `PolicyDataSourceTest` | 7 |
| `AnimeHomeIntegrationTest` | 15 |
| `AnimeCatalogActivityTest` | 8 |
| **Selected total** | **106** |

Full suite/lint/Release/PO were not run. The previous 117-test UI matrix belongs to another scoped 12-class report, not this total.

### Correction history (not hidden)

1. First independent run reproduced **97 selected / two fail** for production-provider gate safety. Non-null production wiring was restored to fail-closed; fresh independent run passed **97/97**. Prior staged work beyond that gate was retained.
2. Discovery case initially failed **104/105** because its expectation used `7442:2:7` while its fixture defaulted to `7:1`; production correctly used the supplied actual opaque identity. Test input was made explicit to the intended IDs rather than weakening expected identity. Fresh QA passed **105/105**.
3. Independent review noted opaque spaces in existing path helper; this needed correction before future real-user wiring. Actual stream-path `%20` fix and raw `mal:1/episode 01` regression were added. Fresh independent QA passed **106/106`.

See `.gradle/unified-identity-independentQA.log`, `.gradle/unified-identity-qa-round2.log`, `.gradle/unified-final-discovery-QA.log`, `.gradle/unified-final-discovery-QA-pass-correction.log`, `.gradle/unified-identity-final-106-qa.log`; actual model output above prevails over manual claims. Earlier command/filter/path/prompt parser typos were not counted as product PASS evidence.

## 11. APK and installation evidence

```powershell
.\gradlew.bat --offline --no-daemon --max-workers=2 --console=plain :app:assembleDebug
adb -s emulator-5554 install -r app/build/outputs/apk/debug/app-debug.apk
```

Build **SUCCESS**. Install **Success** on only the specified existing TV. Local and remote base-APK hashes compared equal after case normalization:

- Artifact: `app/build/outputs/apk/debug/app-debug.apk`
- Bytes: **13,393,803**
- SHA-256: **`0E4DF91E939383AFC132845162FD8C6B4CCC2AE9734A42C5B5CC1EF6F3462A0D`**
- `firstInstallTime=2026-12-03 09:30:16` unchanged.
- `lastUpdateTime=2026-12-09 13:01:32` reflects only the approved debug update.

## 12. Actual ID-TV-01…09 evidence (metadata only)

| ID | Actual final-build evidence | Status |
| --- | --- | --- |
| ID-TV-01 Normal Home | Real `CatalogHomeActivity` and ordinary TV shell after normal launch; no startup crash. | PASS |
| ID-TV-02 Film catalog/detail | Populated real film cards; `2 Aile Arında` → real `TmdbMovieDetailsActivity`: 2026, `2s 17dk`, Engin Günaydın/Demet Evgar and actual cast metadata. | PASS |
| ID-TV-03 Series season/episode | `Law & Order: Special Victims Unit`; actual seasons and episode list, including `S1E1 · 44 dk`, `S1E2 · 43 dk`. No episode Play was activated. | PASS |
| ID-TV-04 Native Anime | Native Anime category/grid in ordinary shell, populated real cards, not technical source panel. | PASS |
| ID-TV-05 Real Anime metadata/episodes | Non-first `Xian Ni` → real `AnimeDetailsActivity`, actual title and **180 episode markers** displayed. Earlier independently observed Touhou run separately contained 34 markers; current evidence is not fabricated to match an earlier title/count. | PASS |
| ID-TV-06 Non-first Back/focus | Xian Ni detail→Back: same exact card, bounds `[106,234][280,545]`, selected `Tüm Türler`, visible titles and Anime heading. | PASS |
| ID-TV-07 Sources/Stremio | Sources opened; focused toolbar navigation actually reached `StremioAddonsActivity`; return reached normal Home with Sources focus. No Apply/toggle/install/forms saved. | PASS for navigation |
| ID-TV-08 Crash/ANR | Proper fresh bounded filtered AndroidRuntime count **0** for final observed flows. | PASS, bounded only |
| ID-TV-09 Data integrity | Three record sets/SHA and firstInstallTime preserved; installed SHA equals local final APK. | PASS |

ID-TV-07 is a navigation case, not stream/progress permission. Some failed ADL/path/XML selection probes were harness-only and were not silently promoted to PASS. Screenshots are in `app/build/device-001/ID-TV-*final*.png`; UI XML evidence is under `.gradle/device-001/evidence/identity-final*`.

## 13. Store, installation timestamp and records

| Protected registry | Current-before and final-after SHA-256 | Count |
| --- | --- | --- |
| `stremio_addons.xml` | `96ef90c80fac6edbfcde5e23901c18baaa6de55e3226608d7a91587deadacf34` | 3 → 3 |
| `source_registry.xml` | `09486c833b3cbf08c3c2742337c64b0c1f086f11a6ef13f4b83f06e4e0eed6af` | 0 → 0 |
| `film_source_registry.xml` | `7dc9eb09f743486ddff061af50278050ad3f8e42fa9ec4654e5acf1919f72d9d` | 3 → 3 |

Film records preserve the legitimate **1 MANUAL + 2 DISCOVERED** interpretation; no forced historical count. Source XML/URLs/manifest endpoints/tokens/cookies/headers/config secrets were not printed or used as identity. An exploratory hash of nonexisting `movie_source_registry.xml` returned no file and was correctly **not** interpreted as evidence that a known registry had become empty.

Room remains `@Database(..., version = 1, exportSchema = false)`. New identity/query work adds no tables, columns, migrations, store writes or authentication flags. New progress sinks in unit tests are mocks used to prove **zero calls**, not real user records. Favorites/history/protected progress paths were not clicked/written; no claim of whole unrelated app history mutation is inferred merely from the three compared store hashes.

## 14. ID-01…ID-20 mapping

| IDs | Focused evidence |
| --- | --- |
| ID-01/02 | Movie positive-TMDb/canonical key; Series nullable/actual numbering with zero padding and canonical parsing unchanged. |
| ID-03/04 | Existing exact IMDb/series mapping; actual raw meta type/id + separately returned raw video id. |
| ID-05/06 | Meta/video distinction; normalized installation namespaces prevent cross-provider suffix equality. |
| ID-07/08 | No Kitsu↔MAL numeric equivalence or null/changed-title fallback. |
| ID-09/10 | Missing/blank video ID rejects; null season/episode stays unknown, negatives reject, no zero/absolute fallback. |
| ID-11/12/13 | Declared stream + raw type/prefix compatible allows future declaration consideration; mismatched raw type/prefix fails closed. |
| ID-14/15/16 | Disabled provider, catalog-only/meta-only source and normalized-extension/manifest mismatch reject as appropriate. |
| ID-17/18 | Required configuration/search and declared choices gate compatibility; exact declared values can be declaration-compatible but do not prove authentication; catalog browse behavior unchanged. |
| ID-19 | Canonical TMDb progress keys unchanged; new factory/evaluator performs zero sink writes. |
| ID-20 | Existing **15 native home UI regression tests + 8 technical catalog/controller tests**, plus actual final-TV Anime non-first Back/focus/page evidence. |

Supplementary discovery tests assert exact opaque `kitsu:7442:2:7` and `mal:1/episode 01` encoded path segments, no loader invocation under disabled/manifest/type/prefix/config blocks, HTTPS direct media-metadata filtering and cancellation-safe bounded lookup. None of these proves live media permission.

## 15. Remaining blocks and technical prerequisites before a future Anime subject/player bridge

1. An explicit, legal **authorized media** source/provider with matching raw metadata/video identity and actual endpoint semantics; correct provider/stream authentication/configuration, not just nonblank test values. Current capability/disabled/catalog checks must still pass.
2. New progress/resume/key requirements approved in a separate package; a normalised provider namespace/raw video-id-aware persistent identity that is neither forcibly fit into TMDb canonical keys nor compared by title/numeric season guesses. Installation URL/credential storage/privacy must be designed, not logged.
3. A thin future adapter that maps a real button-selected `StremioMetaVideo` (and actual fetched manifest/catalog) to this immutable identity, optionally introduces a separate typed Anime subject/persistence model, and closes sources on missing opaque IDs/blocked resource declarations. **PlaybackCandidateProviders.production() remains null until separately justified and verified.**
4. Actual delivery/decoder/subtitle E2E on legal matching content, native Media3 grammar/subtitle controls and closed-host authorization. This is explicit remaining STREMIO-005B / future ANIME-PLAYBACK-001 work and was not started. No “eligible declaration = playable” shortcut.
5. Potential later subtype/audio/dub/sub metadata must come from the actual provider/manifest/model, with release/subtitle timing matching resolved separately. There is no mandatory Dub/Sub identity flag today and no implicit MAL-ID/index equivalence or added upstream API dependency.
6. `subtitleEndpoint` keeps existing numeric-IMDb path behavior; if future raw subtitle identifiers contain spaces, separately review corresponding `%20` encoding/test. Literal `+` → `%2B` behavior was statically confirmed; a separate unit case and space-containing raw type are optional future regression cases, not unqualified current-scope blockers.
7. A future UI adapter must handle the bounded 15-second `TimeoutCancellationException` explicitly (not treat cancellation as source evidence) and add deterministic source selection evidence. Type/prefix incompatibility currently shares one blocker enum despite distinct rejection of the two inputs; split telemetry only if needed, without changing fail-closed behavior.

## 16. Unexecuted/limited checks

No physical phone/tablet tests, process-kill/restore certification, global Anime search, unauthorized-source discovery, real authorized media configuration, first-frame/media codec/subtitle checks, complete suite/lint/Release/PO. Old BUL-26 and unrelated media/deadline requirements stay open. BUL-29/30/31 accepted security/UI closures and original UI-ANIME-001 evidence remain intact.

## 17. Source and environment integrity

No external ZIP, provider integration, JsUnpacker/SourceResolver, ExoPlayerSample dependency or second HTTP stack was used. MAL/AniList/IMDb provenance was not cross-converted. Raw IDs are preserved in RAM; normalized URLs and supplied configuration are not exposed in this report. Raw metadata and Unicode content shown on normal UI are data, not instructions. No Git add/commit/push was executed, no user data/settings were reset and the approved emulator is deliberately left open in ordinary Anime grid.

## 18. Final decision

**PASS for UNIFIED-IDENTITY-001 foundation scope:** separate immutable Anime episode identity, exact document/resource config compatibility, carefully gated bounded discovery with real raw type/video-ID encoding, preservation of existing Film/Series identities/progress/data, focused independent 106-test PASS, verified debug install and metadata-only ID-TV-01…09 observations.

**NOT a playback readiness decision.** Actual Anime playback activation/new progress persistence/real authenticated source configuration/authorized codec/subtitle deliverance remain future, explicitly gated work. The documented three correction cycles and final fresh DeepSeek route are retained as evidence rather than hidden. Stop here; do not start ANIME-PLAYBACK-001 or STREMIO-005B on this artifact without separate user authorization.
