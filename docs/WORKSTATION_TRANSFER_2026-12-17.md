# BESWatch workstation transfer — 2026-12-17

## Authority and checkpoint

Owner Berkay authorized this Codex App session as temporary documentation/transfer orchestrator after independent QA. Local stage/commit authorized; **no push or remote publication**. No new development/correction/validation cycle, additional agents, DeepSeek, developer/reviewer or PO. WORKFLOW-003 standing routing unchanged; its pre-existing configuration edits are accumulated work preserved by the checkpoint. No quota percentage was exposed or invented; Owner monitors reserve policy.

Repository AndroidVideoStreamingApp; branch `app/filmhub-new-architecture`; previous HEAD `3aceff477fcb5232b2429fccd2e57b573f11189e`. Initial default porcelain244 matches QA244→244; expanded untracked inventory302; index40 paths. OpenCode processes existed; Owner explicitly confirmed other sessions stopped and no writer remained. Per-file initial hashes support final drift inspection. No discarded work, branch change or history rewrite.

The checkpoint is the commit containing this document: `chore: preserve BESWatch development checkpoint for workstation transfer`. Obtain SHA with `git log -1 --format=%H`; final report supplies SHA/count. This document cannot embed its own commit hash. All legitimate accumulated source/tests/resources/docs/tooling/intended project configuration are included, including work predating transfer. Local session/raw evidence is excluded and preserved separately in the [manifest](TRANSFER_EVIDENCE_MANIFEST_2026-12-17.md).

## Architecture and implementation

Single Kotlin/XML/ViewBinding :app module; namespace com.beswatch.app; applicationId com.yourname.app; Roomv1. Native Media3 remains the existing player. Exact raw provider namespace/type/meta/video identity and immutable fetched membership govern Anime; no title-based external identity conversion. PlaybackCandidateProviders.production() remains null. Accepted authority/reference playback evidence is scoped historical acceptance, not production availability.

Catalog grouping uses verified directional roots and bounded FIFO BFS: depth3;4 newly discovered;8 relationship operations including cache reads;4 metadata requests;8s per attempt;Semaphore3;worker1/queue10;individual4s;group64;caches512/512. Atomic publication, conservative blocked-component veto, pagination and KitsuRelationClient B-1 cancellation semantics preserved. Detail retains Series-aligned structure and ADUI-B1 first-render synopsis geometry/focus protection.

Episode artwork consumes actual `meta.videos[].thumbnail`. Saved provider metadata established the field; live image bytes remain unverified. Owner's revised **PUBLIC_PROVIDER v1** supersedes exact-per-CDN origin allowlisting. Installed-provider/manifest/catalog admitted metadata binds EpisodeArtworkPolicy; display-only metadata/arbitrary UI URLs cannot mint requests. Cache provenance hashes provider/configuration/manifest/catalog/filter/generations plus exact raw member type/id, video id and URL. Exact object membership, unique raw video IDs, provider invalidation and holder/generation checks reject stale publication. No persistent image mappings.

Shared ArchiveThumbnailLoader → artwork-only connection → existing isolatedScopedClient/BoundPlaybackSocketFactory primitives, without playback authority. Dynamic public HTTPS CDN destinations need no manual allowlist. Five bounded cross-origin redirects/six attempts; each destination URL and full DNS answer set revalidated. Destination raw signed path/query preserved; source query not appended. Fresh bounded headers per hop; no source Cookie, Authorization, private credentials or sensitive Referer; no ambient cookie/authenticator/proxy/cache authority or automatic redirects/retries.

Versioned offline **ARTWORK-IANA-1** rejects nonpublic/mixed/malformed DNS sets. Captured DNS address set enforced before socket connect; peer/port checked after connect; original hostname/SNI and normal certificate/hostname validation. No uncontrolled second DNS lookup, trust-all or unsafe fallback. Platform DNS/blocking cancellation remains cooperative. No global artwork security certification.

Preserved limits:524,288 response bytes;20 million source pixels;512×512 decoded dimensions;1,048,576 decoded allocation;two shared permits;one allocation-counted4MiB LRU;5s connect/read;12s aggregate;existing allocation/timeout/redirect bounds. Episode JPEG/PNG MIME must match magic/decoder. Legacy artwork/fanart path preserved; policy namespace cannot hit weaker legacy cache entries. Attached-holder jobs handle submit/rebind/recycle/detach/stop with stale-result rejection, without eager long-list loading.

Latest production paths under app/src/main/java/com/beswatch/app/:

- data/stremio/StremioCatalogModels.kt
- data/archive/ArchiveThumbnailLoader.kt
- data/archive/EpisodeArtworkPolicy.kt
- data/archive/ArtworkPublicAddress.kt
- data/archive/ArtworkOnlyConnection.kt
- ui/stremio/AnimeEpisodeAdapter.kt
- ui/stremio/AnimeDetailsActivity.kt

Seven changed test classes: StremioAnimeCatalogTest, AnimeDetailsActivityTest, EpisodeArtworkPolicyTest, ArtworkPublicAddressTest, EpisodeArtworkLoaderTest, ArtworkOnlyConnectionTest, AnimeEpisodeArtworkAdapterTest. Source and tests are checkpointed.

## Accepted packages, validation and open gates

ANIME-UNIFIED-SERIES-001, ANIME-ARTWORK-001, ANIME-SERIES-EXPANSION-001, ANIME-DETAIL-UI-001 and ANIME-MULTI-HOP-EXPANSION-001 remain **CLOSED within accepted scope**. Archives/index preserve accepted boundaries, failed/partial historical runs and open limitations. No reopening or fresh combined validation of the accumulated worktree.

**EART-SEC-001: INDEPENDENT TARGETED QA AND FOCUSED SECURITY REVIEW PASS — PENDING LIVE SOURCE/DEVICE VALIDATION.**

**ANIME-EPISODE-ARTWORK-001: OPEN — PENDING LIVE ARTWORK SOURCE AND TARGETED DEVICE VALIDATION.** Neither closed; no false closure archive.

Developer changed-class82/82 across two runs, not combined. Broad146/150, four failures; initial Dns fixture compile error corrected; new TLS localhost/SNI fixture failure corrected using existing SAN fixture, affected class7/7. Three obsolete AnimeEpisodeIdentityTest failures retained: discoveryUsesRawTypeAndOpaqueVideoId (empty-list NoSuchElementException); discoveryKeepsOnlyEligibleHttpsMediaMetadata (expected media list, empty); discoveryRequiresOpaqueConfigurationBeforeClientLookup (expected1, got0). Final147 passes/3 failures spans runs; **no fresh combined147/150**. [Verbatim developer commands/history](evidence/EART-SEC-001-DEVELOPER-2026-12-17.md).

Independent QA/focused review18:04:28–18:08:51 Istanbul: fresh combined seven classes82,0 failures/errors/skips,exit0; separate ArchiveThumbnailLoaderTest15,0 failures/errors/skips,exit0. **97 passes across two invocations, never one97 run. QA rounds1; correction rounds0.** Initial sandbox SDK denial exited1 before tests; authorized SDK-access invocation succeeded. Controlled local artwork socket/TLS passed; unchanged pinnedRealTlsTest excluded; no external TLS/provider requests. No blocking security defect reported. Saved XML counts were inspected for transfer, not executed again. Owner supplied execution/verdict history; a verbatim independent shell transcript is not retained in the XML directory, so unknown shell flags are not invented. Actual class selection/exclusion preserved in manifest.

Required next proof: live response bytes, actual HTTP MIME, actual format/dimensions, genuine episode-frame content; real Android TV rendering, scrolling/ViewHolder recycling, fast member transitions, Back/focus/lifecycle. Phone/tablet outstanding. No live/device work authorized during transfer.

Preserve production() null; ANIME-PLAYBACK-001B/STREMIO-005B BLOCKED; SEC unchanged; ADUI-B1/relation B-1/grouping bounds; UI/UX freeze; native Media3/deferred CloudStream/no website navigation; provider registry/credentials/Room/signing/user data. Home artwork observation, My List, N-1…N-5, historical W-1, obsolete fixtures and all unrelated backlog remain open. PO suspended.

## Environment, push and restore

JDK17 (current evidence Microsoft OpenJDK17.0.9); SDK platform34/build-tools34.0.0; existing wrapper Gradle8.2.1, AGP8.2.2, Kotlin1.9.22. No upgrades. Java source/target and Kotlin jvmTarget1.8. IDE Gradle JDK must be17. Sandbox SDK access failure is an environment failure, not failed tests.

Create ignored local.properties per machine with sdk.dir. Restore authorized TMDB_READ_ACCESS_TOKEN/TMDB_API_KEY and optional WYZIE_LOCAL_SUBTITLES securely as needed; never commit/log values. Restore authorized configured provider URLs securely if necessary; no private URL in documentation. No credentials/registry changes here.

Owner only, after verifying local HEAD and status:

```powershell
git log -1 --oneline
git status --short
git push origin app/filmhub-new-architecture
git ls-remote origin refs/heads/app/filmhub-new-architecture
```

Compare remote SHA to checkpoint. These are instructions only; this session performs no push/network verification. Local commit is not a remote backup until Owner pushes. Separately back up reviewed evidence before shutdown; ignored evidence does not transfer through Git.

Replacement workstation first steps:

1. Obtain exact Owner-pushed branch and commit SHA. Clone the same private remote using Owner authentication, or fetch into the intended checkout without overwriting dirty work.
2. Verify branch/HEAD against Owner SHA; inspect git status --short, git show --stat HEAD and git fsck --full for integrity.
3. Configure local JDK17/SDK34/build-tools34.0.0 and machine-specific ignored local.properties. Keep versions/identity unchanged.
4. Restore authorized secrets/provider config securely if necessary. Git carries no user data/emulator state/production signing keys. Different debug signing cannot update existing installs: no uninstall/clear-data/signature repair; arrange separately authorized secure original signing setup if required.
5. Read CURRENT_STATE, CODEX_HANDOFF, this record, VALIDATION_BACKLOG and manifest; restore reviewed raw evidence from separate secure backup if available.
6. Obtain Owner authorization for bounded live episode-artwork source proof. Record bytes/MIME/format/dimensions/content without exposing signed URLs or credentials.
7. Obtain/confirm targeted device authorization; validate TV rendering/recycle/scroll/member switching/Back/focus/lifecycle under DATA-SAFETY-001. Phone/tablet remain separate gaps.
8. Assess scoped closure after required proof. Do not repeat completed independent QA without source/environment changes or a concrete unresolved finding.

No tests/build/install/ADB/emulator/network/development or new QA cycle during transfer. Final local Git inspection establishes checkpoint contents only, not functional acceptance. Stop after local checkpoint verification.

## Transfer inspection record

All intended complete file contents were scanned for high-confidence credential/token/JWT/private-key patterns, credential-like assignments and URL query/userinfo; flagged assignments/queries were synthetic test values. Intended paths and pre-existing HEAD/index/worktree diffs were inventoried. No real credentials found. This is a scoped content/path review, not a guarantee against every secret format or an audit of Git history/ignored raw evidence. Two binary TLS fixtures included only after explicit Owner approval. No local.properties, production signing key, user data, APK, cache or raw session log staged. Non-document source/config/test hashes matched initial inventory before staging; other writers stopped by Owner confirmation. Initial staged patch retained locally under .gradle/transfer-20261217/pre-transfer-index.patch.

Before staging new files, git diff --check reported two pre-existing EOF blank-line findings: app/src/test/java/com/beswatch/app/data/discovery/ArchiveMovieDiscoveryTest.kt:380 and app/src/test/java/com/beswatch/app/ui/tmdb/TmdbArchiveDiscoveryTest.kt:357. Kept unchanged because no correction work was authorized. Git ownership mismatch handled with per-command safe.directory, without modifying global configuration.

The complete staged diff check additionally found EOF blank lines in ScopedTransportPolicy.kt:257, ScopedTransportFixtures.kt:28, PinnedRealTlsTest.kt:81, PinnedTransportDeadlineTest.kt:343, archive/ANIME-PLAYBACK-001A-2026-12-09.md:214 and the preserved pre-transfer snapshot:877 (eight findings total including the two above). All are whitespace-only; original source/history preserved. Staged path allowlist exactly matched233 files:92 production,73 JVM-test,5 Android-test,49 documentation and14 configuration/tooling. Full staged content scan found no high-confidence real secret; existing synthetic test matches reviewed separately. No executable local Git hooks configured.
