# Current operational state

Updated: 2026-11-09. Read this compact record first; historical detail is in `docs/archive/`.

## Latest TV installation (user-authorized)

- User requested opening TV and installing latest APK. assembleDebug PASS21s; install-r Success on
  Television_720p_API_30 / emulator-5554, existing data preserved; launcher Status:ok. Emulator/app
  left OPEN for user. APK SHA256 B1914CEF…30BA6C; exact identity/logs: `docs/archive/TV_INSTALL-2026-11-09.md`.
- Permission covered this build/install/open only. QA/PO stayed suspended; grid remote/screenshot
  acceptance and separate live API/auth validation remain NOT RUN. No commit/push.

## Latest task — source settings placement, option C (2026-11-09)

- The header wrench (`catalogManageSource`) is gone; the rail's labelled **Kaynaklar** is now the single
  source-management entry and opens `SourceManagementActivity` directly (one hop, no focus island).
  `MainActivity` ("URL ile oynat") stays reachable from the footer link; the gear keeps app settings only.
- Added a television layout for `SourceManagementActivity` (48 dp paddings, 56 dp controls), a Back-first
  initial focus for the remote, and a pinned settings focus so returning from Settings keeps the gear.
- Device evidence on `emulator-5554`: Kaynaklar -> manager (focus `sourceRegistryBack`, DOWN -> first row
  action, system Back -> home with focus back on `catalogNavSources`).
- Suites: `CatalogSettingsNavigationTest` 5/5, `CatalogShowcaseTest` 14/14, `CatalogSectionsTest` 11/11,
  `SourceManagementActivityTest` 9/9. **Known failure:** `ArchiveSourceManagementTest`
  `homeIgnoresHistoryLoads...` still reloads every source after a revision bump (pre-existing catalogue
  reload logic, unrelated to this change). No commit/push.
## Latest task — grid handoff implemented (Developer-only)

- Reapplied the six DeepSeek handoff items incrementally: title-only cards on Home/section grids;
  32dp loading indicator with honest completion/empty state; one 10dp row decoration; glass More
  arrow as a sibling AFTER the original weighted grid; append viewport/card-focus preservation;
  visible initial TV content focus and rail entry only through LEFT at the content boundary.
- Connected existing `HomeSources.loadPage` / `VerifiedCatalogue.loadMore`. Paging now resets
  cursors/exhaustion on refresh, propagates cancellation, retains retry after transient errors,
  deduplicates IDs across pages and continues past duplicate-only pages. Existing provider caps
  return exhaustion without invalid requests. TTL pruning recalculates the next expiry.
- Fixed duplicate render-driven initial loading, a commented-out hidden-shelf visibility call,
  and discover-row verified-token focus restoration. No grid wrapper, dependencies or policy upgrades.
- Final Developer compile/unit: **32/32 PASS**,0 failures/errors/skips (Showcase13,Sections11,
  VerifiedCatalogue8), `.gradle/catalogue-final.log` (1m6s). Unchanged HomeSources6/6 passed the
  preceding four-suite36/36 run, `.gradle/catalogue-step6.log`; **38 unique checks across two runs,
  not a final38-test execution**. Root read final3XML/logs; no independent QA/PO.
- Step-by-step evidence/commands/corrections: `docs/archive/CATALOGUE_GRID-2026-11-09.md`.
  Device screenshots requested by the old plan are **BLOCKED/NOT RUN** under active restrictions.

## Checkpoint and worktree

- HEAD **`c818749`** (`feat: catalogue paging groundwork and a Codex handoff for the grid UX round`).
  Earlier `be074d8` checkpoint text was stale and is preserved in the pre-grid archive.
- Current grid implementation/tests and documentation/archive maintenance are **uncommitted**.
  Preserve all worktree/index changes; no reset, automatic commit or push.
- Earlier commits include `90ff59a` (Home/rail/progress) and `4c32b11` (Details source list).
  Their old device evidence does not validate this grid increment.

## Active restrictions

- **Developer-only:** Analyst/Tester/QA and PO are suspended; no independent rounds or PO verdict.
- Further APK/device tests or separate live-provider/TMDB validation need user instruction;
  latest requested TV build/install/open completed above. QA/PO remain suspended.
- **No commit/push** unless requested. TV is the device focus; phone and TalkBack are deferred.
- Credentials stay in ignored `local.properties`; never print/copy/commit values or generated
  BuildConfig/request headers/credential-bearing URLs. Preserve SDK configuration/user data.
- Use existing wrapper offline/no-daemon/max-workers2 and process-only Gradle/JVM2GiB settings.
  Run only affected checks; a host SDK/cache access issue gets one evidence-based retry.

## Implemented product / boundaries

- Home: continue, My List and verified Keşfet row; red watched-fraction bars. Registered source
  shelves/legacy entry buttons are not Home content. Source management remains in navigation.
- Keşfet/Filmler/Diziler share verified-only `VerifiedCatalogue`, local filters and explicit paging;
  provenance remains in `Row.source` although card text contains only the title. SERIES is not invented.
- TV navigation:64dp icon strip; LEFT boundary entry expands176dp labels; Settings pinned below.
  Touch/phone/tablet behaviour is not device-verified by this increment.
- Archive Details: cinematic real-cover/backdrop, expandable single synopsis, real genre chips;
  optional TMDB title/year-unique movie enrichment. No series/catalogue-wide TMDB, persistent TMDB
  metadata cache, identity migration or provider expansion. TMDB live validity remains NOT RUN.
- Details source row lists session carrying sources through `SourceIndex`; stronger playable text
  requires fresh enabled evidence. Multi-source real-title example remains NOT RUN.
- Player has anchored translucent native track menu/bottom controls. Choices survive restored
  Activity/process state; fresh cold start without saved state uses stream defaults.
- Settings holds About/source attribution; source management lists registered sources below its text.

## Pending / next owner

- Real TV/grid screenshots and remote flow after each logical step remain outstanding; latest APK
  is now installed/open for user testing. Build/install alone does not prove those checks.
- Broader Home/rail/progress tests still pending: `ArchiveProgressStoreTest`, continue-card fixtures,
  `CatalogSettingsNavigationTest`, `ArchiveMyListHomeTest` and player regressions for DeepSeek's batch.
  The current focused grid pass does not claim these or full-suite/lint coverage.
- Home Keşfet-row Tümünü gör action is not started. Real TMDB/media/multi-source/physical-device
  checks are listed in `docs/VALIDATION_BACKLOG.md`; do not reopen accepted C7 as a new blocker.
- C7 eight-check TV batch remains accepted for its 2026-11-05 artifact only; phone/wider PO out of scope.

## Reading / maintenance

- `docs/VALIDATION_BACKLOG.md`: open work and concise evidence pointers, target<=200 lines.
- `docs/PROJECT_STRUCTURE.md`: implemented architecture; V3 design remains a distinct target document.
- `docs/archive/INDEX.md`: dated history and pre-change snapshots; never overwrite Phase1/2 snapshots.
- Read AGENTS.md / .codex/WORKFLOW.md; DeepSeek also uses `.dsh/agent-adapters.md`.
- Replace superseded entries; archive detail before removing it. Keep this record<=100 lines.
