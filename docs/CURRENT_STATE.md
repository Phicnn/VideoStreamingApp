# Current operational state

Updated: 2026-12-17 — workstation transfer, local checkpoint authorized; Owner push pending.
Read [CODEX_HANDOFF](CODEX_HANDOFF.md) and [transfer record](WORKSTATION_TRANSFER_2026-12-17.md) before continuing.

## Current package and next action

- **EART-SEC-001: INDEPENDENT TARGETED QA AND FOCUSED SECURITY REVIEW PASS — PENDING LIVE SOURCE/DEVICE VALIDATION.**
- **ANIME-EPISODE-ARTWORK-001: OPEN — PENDING LIVE ARTWORK SOURCE AND TARGETED DEVICE VALIDATION.** Neither package is closed.
- Next: after Owner authorization on the replacement workstation, bounded live artwork bytes/MIME/format/dimensions/genuine-frame validation, then targeted Android TV rendering/recycling/member-switch/Back/focus/lifecycle checks. Phone/tablet outstanding.
- No new development, correction, validation, JVM test, Gradle build, install, ADB, emulator or network operation authorized for this transfer.

## Accepted packages (scope and historical failures retained)

- ANIME-UNIFIED-SERIES-001 **CLOSED**: [package](archive/ANIME-UNIFIED-SERIES-001-2026-12-16.md), [device](archive/ANIME-UNIFIED-SERIES-001-DEVICE-2026-12-16.md).
- ANIME-ARTWORK-001 **CLOSED**: [archive](archive/ANIME-ARTWORK-001-2026-12-17.md); truthful UA + bounded unsigned fanart preview; developer42/42, independent42/42, TV5/5. No universal artwork guarantee.
- ANIME-SERIES-EXPANSION-001 **CLOSED**: [archive](archive/ANIME-SERIES-EXPANSION-001-2026-12-17.md); verified missing-member/root presentation. Developer102/102, QA102/102 but B-1 CHANGES REQUIRED, RED5, correction57/57 and independent57/57; essential live missing-root gate PASS. Original traversal limits superseded only in accepted multi-hop scope.
- ANIME-DETAIL-UI-001 **CLOSED**: [archive](archive/ANIME-DETAIL-UI-001-2026-12-17.md); Series-aligned structure, no pixel-identical claim. Developer67/70, fixture25/25, QA73/73, device FAIL/PARTIAL, ADUI-B1 RED29/5 then developer30/30 + independent30/30, targeted device01…04 PASS. No fresh combined78 run.
- ANIME-MULTI-HOP-EXPANSION-001 **CLOSED**: [archive](archive/ANIME-MULTI-HOP-EXPANSION-001-2026-12-17.md); RED2/2, separate developer28+31+27=86/86, independent combined86/86, review PASS, zero correction rounds. TV01 PARTIAL; 02/04/07 PASS; 03/05/06/08 observed-scope PASS. Later-page dedup and deterministic later-hop cancellation NOT RUN.
- FIFO BFS: depth3, identity queued once, no loaded-depth reset; per candidate4 discovered/8 relationship operations including cache reads/4 metadata/8s; Semaphore3, worker1+queue10, individual4s, group64, caches512/512. No global catalog budget or universal franchise guarantee.
- Existing closure archives/index remain authoritative. This task neither reopens closed packages nor validates the accumulated worktree as a whole.

## Revised episode artwork architecture

- Provider metadata field is meta.videos[].thumbnail. **PUBLIC_PROVIDER v1** supersedes manual exact-per-CDN origin allowlisting: admitted installed-provider/manifest/catalog metadata may name dynamic public HTTPS CDNs.
- Five bounded cross-origin redirects; every target revalidated. Destination-issued raw signed path/query preserved; source query not appended. No source Cookie, Authorization, private credentials or sensitive Referer forwarded.
- Offline **ARTWORK-IANA-1** rejects nonpublic/mixed/malformed DNS sets. Captured DNS addresses enforced before socket connect and peer checked after connect; original hostname/SNI uses normal certificate/hostname validation. No uncontrolled second DNS lookup or unsafe fallback.
- Shared ArchiveThumbnailLoader: 524,288 response bytes;20 million source pixels;512×512 decode;1 MiB decoded allocation;two permits;one allocation-counted4 MiB LRU;5s connect/read;12s aggregate. Existing allocation/timeout/redirect bounds preserved; JPEG/PNG MIME must match magic/decoder. Legacy shared artwork/fanart path preserved.
- Policy namespace/cache digest binds provider/config/manifest/catalog/filter/generations + raw member type/id + raw video id + exact URL. Object membership, unique raw video ids, configuration invalidation and holder/generation ownership prevent stale publication; display-only metadata cannot mint authority. No persistent image mapping.
- Platform DNS/blocking cancellation remains cooperative; no global artwork security certification.

## Latest validation (historical evidence, not rerun for transfer)

- Developer changed classes82/82 final class results **across two runs**, not combined. Broad invocation146/150, four failures; new TLS fixture corrected, affected class7/7. Three obsolete discovery fixtures remain FAIL; no fresh147/150 run.
- Independent QA + focused review18:04:28–18:08:51 Istanbul: combined seven classes82/82 (0 failures/errors/skips, exit0), separate legacy ArchiveThumbnailLoaderTest15/15 (exit0). **97 passes across two invocations**, not one97-test run. QA rounds1; correction rounds0; no blocking security defect reported.
- Initial sandbox SDK-access attempt exited1 before tests; subsequent authorized SDK access succeeded. Controlled local socket/TLS only; unchanged pinnedRealTlsTest excluded; no external provider/TLS requests.
- [Portable developer commands/history](evidence/EART-SEC-001-DEVELOPER-2026-12-17.md); [QA manifest](TRANSFER_EVIDENCE_MANIFEST_2026-12-17.md). Live bytes, MIME, format/dimensions, genuine episode frames and Android rendering remain unproven.

## Mandatory restrictions

- WORKFLOW-003 standing routing unchanged. This session is temporarily documentation/transfer orchestrator by Owner authorization only; no additional agents/DeepSeek/developer/reviewer/PO. PO suspended. Future routing per AGENTS.md and .codex/WORKFLOW.md; route declarations do not attest runtime availability. Codex reserve>=30%; Owner monitors quota; no quota percentage invented.
- UI/UX freeze: preserve TV/phone/tablet design/theme/navigation/poster sizes/layouts. Only separately authorized feature essentials; no redesign. Preserve ADUI-B1, KitsuRelationClient B-1, raw identities, pagination/generation and grouping bounds.
- PlaybackCandidateProviders.production() remains null. ANIME-PLAYBACK-001B and STREMIO-005B **BLOCKED — AUTHORIZED MEDIA REQUIRED**. SEC unchanged: scoped CLOSED01/02/03/04/05/08/10/12/14; PARTIAL06/07/09/11/13/15. Native Media3 and deferred CloudStream boundaries unchanged; no website navigation authorization.
- DATA-SAFETY-001: applicationId com.yourname.app; namespace com.beswatch.app; Roomv1/user data/signing preserved. Only install-r when separately authorized; no uninstall/Clear Data/wipe/migration/signature repair. No private URLs/tokens/cookies/headers/user rows in logs or Git.
- Last recorded device: emulator-5554 / Television_720p_API_30, preserved AOSP TV x86; app force-stopped for hashes, AVD left running. No transfer device operations or shutdown performed.
- Latest accepted device APK24B798C388082822C1437F37749CADF6983BD6DA8DB0FDD3FBC7B4B1169AA8A8 (16,351,155B); install-r/local-installed hash/signing/firstInstallTime preserved;12/12 MD5 same; clock1s; bounded5,567 log lines0 FATAL/ANR/player starts. This predates episode artwork and is not its runtime proof.
- SMART REGRESSION and LOOP-PROTECTION mandatory. No broad/full-suite/lint/Release rerun, upgrades, new playback authority/provider route, credentials/Room/signing edits. Stage/commit authorized **only for this local transfer**; push remains Owner-only. No reset/clean/stash/history rewrite or branch change.

## Checkpoint and retained debt

- Branch app/filmhub-new-architecture; previous HEAD3aceff477fcb5232b2429fccd2e57b573f11189e. Initial default porcelain244 (expanded302), staged40. Owner confirmed other sessions stopped writing. Checkpoint commit is the commit containing this document; use git log -1 and git show --stat. Exact SHA supplied in final report; no self-referential hash.
- Ignored raw evidence is workstation-only until separately backed up: [manifest](TRANSFER_EVIDENCE_MANIFEST_2026-12-17.md). Source/tests/docs/intended configuration transfer through the local commit; raw logs/caches do not.
- N-1…N-5, historical W-1, B-1 evidence limits, loadManifest Elvis, three obsolete discovery fixture FAILs, Home artwork observation, Anime My List, rail-focus observation, unavailable/error/empty/phone/tablet, cosmetic ellipsis, paddingHorizontal API26+/minSdk24 and NATIVE resolvedDown/test-comment limits remain open. Thumbnail parsing is now implemented; live thumbnail proof remains open.
- Other backlog and accepted authority/reference playback limitations remain in [VALIDATION_BACKLOG](VALIDATION_BACKLOG.md) and archives. [Pre-transfer snapshots](archive/WORKSTATION-TRANSFER-PRECHECKPOINT-2026-12-17.md) preserve all superseded operational detail.
