# Historical developer handoff (portable copy)

Copied from `.gradle/eart-sec-001/HANDOFF.md` on 2026-12-17. Its pending-independent-QA verdict and next steps are historical; independent QA subsequently passed. Current status is in `../CURRENT_STATE.md` and `../WORKSTATION_TRANSFER_2026-12-17.md`. Original commands and failures below are unchanged.

# EART-SEC-001 revised provider-based episode artwork — developer handoff

## Verdict

IMPLEMENTATION COMPLETE; DEVELOPER VALIDATION PARTIAL; PENDING INDEPENDENT QA.
No independent QA/reviewer/other agent was launched (0 QA rounds). Parent package remains open.
All seven changed test classes have passing final class evidence: 82 tests, 0 failures/errors/skips,
across the broad run and the corrected local TLS class run, NOT a new combined 82-test execution.
The broad 150-test run failed 4 tests: one new TLS fixture assertion, subsequently corrected and
rerun 7/7; three historical AnimeEpisodeIdentityTest discovery assertions remain FAIL, not PASS.
Final per-test evidence across runs: 147 passing / 3 historical failures, NOT a combined 147/150 run.

Route: session supplied as openai/gpt-6.1-sol#high, senior-engineer / Plus Account 1.
No alternate model or agent. Subscription quota percentage is not exposed by available tools.
Owner explicitly confirmed sufficient quota and responsibility for monitoring the >=30% reserve.
No invented remaining-quota percentage or independent serving-model attestation.

Start/end: app/filmhub-new-architecture; HEAD 3aceff477fcb5232b2429fccd2e57b573f11189e unchanged.
Porcelain entries 236 -> 244 (three new production files + five new test files; other edited files
already had dirty/untracked entries). Existing staged/unstaged/untracked work was not reverted.
No Git stage/commit/reset/stash/push, docs/** edits, installation, ADB or emulator operations.
JDK: Microsoft OpenJDK 17.0.9, JAVA_HOME configured; local sdk.dir points to installed Android SDK;
platform android-34 and build-tools 34.0.0 are present. No SDK/JDK/dependency changes.

## Changed files for this task (relative to app/src)

Production:
- main/java/com/beswatch/app/data/stremio/StremioCatalogModels.kt
- main/java/com/beswatch/app/data/archive/ArchiveThumbnailLoader.kt
- main/java/com/beswatch/app/data/archive/EpisodeArtworkPolicy.kt (new)
- main/java/com/beswatch/app/data/archive/ArtworkPublicAddress.kt (new)
- main/java/com/beswatch/app/data/archive/ArtworkOnlyConnection.kt (new)
- main/java/com/beswatch/app/ui/stremio/AnimeEpisodeAdapter.kt (pre-existing untracked file, modified)
- main/java/com/beswatch/app/ui/stremio/AnimeDetailsActivity.kt

Tests:
- test/java/com/beswatch/app/data/stremio/StremioAnimeCatalogTest.kt
- test/java/com/beswatch/app/ui/stremio/AnimeDetailsActivityTest.kt
- test/java/com/beswatch/app/data/archive/EpisodeArtworkPolicyTest.kt (new)
- test/java/com/beswatch/app/data/archive/ArtworkPublicAddressTest.kt (new)
- test/java/com/beswatch/app/data/archive/EpisodeArtworkLoaderTest.kt (new)
- test/java/com/beswatch/app/data/archive/ArtworkOnlyConnectionTest.kt (new)
- test/java/com/beswatch/app/ui/stremio/AnimeEpisodeArtworkAdapterTest.kt (new)

## Policy and implementation

PUBLIC_PROVIDER v1 is bound only by the admitted installed-provider/manifest/catalog metadata fetch
in AnimeDetailsActivity, not by a display-only show(meta) or an arbitrary image URL supplied by UI.
Requests retain exact metadata object membership, raw type/member/video ID, thumbnail URL,
provider/configuration fingerprint, metadata generation and existing provider invalidation generation.
Duplicate video IDs, normalized raw identities, missing/malformed thumbnails and legacy display-only
metadata stay placeholder-only. No title/year/season identity inference or persistent image mapping.

Dynamic public HTTPS CDN hosts require no registration, wildcard grants or provider-registry edits.
Up to five redirects (six response attempts), including cross-origin, with strict URL validation and
fresh whole-answer DNS admission per hop. Destination raw signed query/path is preserved; ambiguous
authority, userinfo, fragments, unsupported schemes and paths/queries the transport would rewrite
are rejected. No fanart rewrite on the episode path. Relative redirects use standard URI resolution;
the source query is not appended to a new destination.

ArtworkOnlyConnection adapts the existing shared loader HTTP loop to existing isolatedScopedClient
and BoundPlaybackSocketFactory primitives, without importing playback leases/authority. Every hop
uses a fresh request with Accept, truthful User-Agent, Accept-Encoding identity and normal generated
Host/connection headers. No provider/header/cookie/referrer inputs are copied. Ambient CookieHandler,
authenticators, proxies, automatic redirects/retries and HTTP cache cannot supply authority.

ARTWORK-IANA-1 is an offline, versioned, conservative classification policy, referencing official IANA
IPv4/IPv6 special-purpose registries in source. Whole special aggregates (including globally reachable
exceptions) are deliberately excluded. IPv6 admits only 2000::/3 minus listed special aggregates.
Mixed/non-public/malformed DNS answer sets fail closed. Numeric parsing cannot trigger hostname DNS.
One controlled resolution supplies a captured address set to the isolated Dns and bound socket
factory. Sockets reject unresolved/foreign address/port targets before connect and verify the peer
afterwards; the network interceptor rechecks the actual socket. Original hostname drives standard
TLS certificate/hostname checks and SNI. No trust-all, insecure fallback or URL.openConnection on
the episode path. This is not an independent security review or a guarantee of universal DNS/socket
termination: platform DNS can block and cancellation/deadlines are cooperative.

One existing Semaphore(2), one existing 4 MiB allocation-counted LRU, one shared decoder.
524288 response bytes, 20 million source pixels, <=512x512 decode, <=1048576 decoded allocation,
5000ms connect/read and 12000ms aggregate request timeout, unchanged legacy redirect limit.
Episode response MIME must be image/jpeg or image/png and match both magic bytes and decoder MIME.
Legacy load/loadUrl behavior, unsigned fanart preview behavior and existing consumers are preserved.
Policy-aware episode cache namespace cannot hit legacy weaker-policy entries.

ArchiveCardImages owns attached-holder jobs; adapter submit/rebind/recycle/detach/stop reset image
ownership/placeholders and reject late/non-cooperative results. Loading starts only attached rows,
not all long-list entries. Request admission and holder/state/map ownership are checked before
publication. Focus links, exact episode click ownership and layout are unchanged.

No playback discovery, media requests, grants, registry persistence, Room, manifest, dependencies or
AnimeEpisodeIdentity changes. PlaybackCandidateProviders.production() still returns null.
ANIME-PLAYBACK-001B and STREMIO-005B remain BLOCKED; SEC dispositions unchanged.

## Saved source evidence (read only, no downloads)

- .gradle/stremio-004/kitsu_meta_aot.json: series/kitsu:7442, 25 videos / 25 distinct thumbnails.
- .gradle/anime-artwork-001/kusuriya-meta.json: series/kitsu:50021, 12 / 12.
- .gradle/stremio-004/kitsu-death-note-meta.json: actual identity series/kitsu:87, 3 / 3.
- Field is meta.videos[].thumbnail. Example hosts media.kitsu.app / episodes.metahub.space are NOT
  a production allowlist. Bytes, MIME, dimensions and genuine episode-frame content remain unverified.
- Read AGENTS.md, .codex/WORKFLOW.md, docs/CURRENT_STATE.md, accepted artwork archive.
  Earlier EART review report was not found in searched repository/.gradle/.codex/.opencode text reports.
  Revised Owner task supersedes the rejected exact-origin proposal.

## Actual test commands / results

1. Preliminary targeted run (before new test classes), exit 0, 62/62:

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests com.beswatch.app.data.archive.ArchiveThumbnailLoaderTest --tests com.beswatch.app.data.stremio.StremioAnimeCatalogTest --tests com.beswatch.app.ui.stremio.AnimeDetailsActivityTest --rerun --console=plain -x :app:pinnedRealTlsTest
```

Log initial-targeted.log; fresh XML copied to initial-xml/ (2026-12-17T14:46:37..14:47:09).

2. Extended targeted command below: first attempt failed compilation (Dns is not a Kotlin fun
interface); fixed test fixture to implement object : Dns, with no production change. Log targeted.log.
Same command after that fixture correction executed 150 tests, 4 failures, exit 1:

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests com.beswatch.app.data.archive.EpisodeArtworkPolicyTest --tests com.beswatch.app.data.archive.ArtworkPublicAddressTest --tests com.beswatch.app.data.archive.EpisodeArtworkLoaderTest --tests com.beswatch.app.data.archive.ArtworkOnlyConnectionTest --tests com.beswatch.app.ui.stremio.AnimeEpisodeArtworkAdapterTest --tests com.beswatch.app.data.stremio.StremioAnimeCatalogTest --tests com.beswatch.app.ui.stremio.AnimeDetailsActivityTest --tests com.beswatch.app.data.archive.ArchiveThumbnailLoaderTest --tests com.beswatch.app.data.stremio.AnimeEpisodeIdentityTest --tests com.beswatch.app.ui.stremio.AnimeEpisodeSelectionControllerTest --tests com.beswatch.app.ui.archive.ArchiveCardImagesTest --tests com.beswatch.app.ui.archive.ArchiveThumbnailCardsTest --tests com.beswatch.app.ui.SourceCardImagesTest --tests com.beswatch.app.data.playback.ScopedOkHttpTransportTest --tests com.beswatch.app.ui.tmdb.TmdbMovieDetailsActivityTest.metadataAndUnavailablePlaybackAreRenderedHonestly --tests com.beswatch.app.ui.tmdb.TmdbSeriesDetailsActivityTest.rendersMetadataAndLoadsOnlySelectedSeasonLazily --rerun --console=plain -x :app:pinnedRealTlsTest
```

Log targeted-after-fixture-compile-fix.log; XML copied to targeted-first-xml/
(2026-12-17T14:55:07..14:56:36).

New TLS assertion failed because JSSE does not automatically send SNI for single-label localhost.
Reused the existing SCOPED_TLS_FIXTURE with media.fixture.test SAN, retained real certificate and
hostname/SNI assertions, and reran ONLY the affected class:

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests com.beswatch.app.data.archive.ArtworkOnlyConnectionTest --rerun --console=plain -x :app:pinnedRealTlsTest
```

Exit 0, 7/7, log local-tls-corrected.log, fresh XML local-tls-final-xml/
(2026-12-17T14:58:49). Local TCP/TLS only; no external TLS/provider calls.

Final class evidence (latest TLS result replaces its first result):

| Class | Tests | Failures |
|---|---:|---:|
| EpisodeArtworkPolicyTest (P-1) | 6 | 0 |
| ArtworkPublicAddressTest (P-1) | 4 | 0 |
| EpisodeArtworkLoaderTest (P-1) | 11 | 0 |
| ArtworkOnlyConnectionTest (P-1, corrected separate run) | 7 | 0 |
| AnimeEpisodeArtworkAdapterTest (P-1) | 5 | 0 |
| StremioAnimeCatalogTest (P-1) | 18 | 0 |
| AnimeDetailsActivityTest (P-1) | 31 | 0 |
| ArchiveThumbnailLoaderTest | 15 | 0 |
| ScopedOkHttpTransportTest | 16 | 0 |
| AnimeEpisodeIdentityTest | 23 | 3 |
| AnimeEpisodeSelectionControllerTest | 4 | 0 |
| ArchiveCardImagesTest | 3 | 0 |
| ArchiveThumbnailCardsTest | 2 | 0 |
| SourceCardImagesTest | 3 | 0 |
| TmdbMovieDetailsActivityTest (one selected smoke method) | 1 | 0 |
| TmdbSeriesDetailsActivityTest (one selected smoke method) | 1 | 0 |

All listed executed tests have 0 errors/skips.

Historical FAILs, unchanged and not rerun speculatively:
- AnimeEpisodeIdentityTest.discoveryUsesRawTypeAndOpaqueVideoId
- AnimeEpisodeIdentityTest.discoveryKeepsOnlyEligibleHttpsMediaMetadata
- AnimeEpisodeIdentityTest.discoveryRequiresOpaqueConfigurationBeforeClientLookup

These exact names were already documented in
docs/archive/ANIME-UNIFIED-SERIES-001-2026-12-16.md:187-188 and remain open in CURRENT_STATE.
They invoke discover() without the now-mandatory ScopedDiscoveryAuthority / still expect a lookup
or the obsolete configuration message. AnimeStreamDiscovery.kt and those tests were NOT modified.
Do not weaken production authority or those assertions to manufacture a green aggregate.

pinnedRealTlsTest wiring inspected: separate local PinnedHttpsAnalysisTransport JSSE fixture,
normally a dependency of testDebugUnitTest. Excluded explicitly because that transport is unchanged;
the new artwork wrapper's own real local TLS tests plus reused socket/client tests ran instead.
No external TLS test, full suite, lint, Release, APK build/install, ADB or device validation.
Targeted git diff --check had no whitespace errors (only pre-existing LF/CRLF notices).

## Next action / remaining proof

Owner decides disposition of historical 3-test debt and launches independent QA separately.
No blanket developer-validation PASS is claimed while the selected regression command contains
those failures. Independent review should inspect the new offline IP policy and provider binding.
After independent QA, separately authorize live provider image bytes/MIME/size/dimensions/content
validation and TV/phone/tablet rendering, focus/scroll/lifecycle proof. No real provider-frame,
device-rendering or playback proof is supplied by these fixtures. Do not close the parent package.
