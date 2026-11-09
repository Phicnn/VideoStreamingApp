# Current operational state

Updated: 2026-11-09. Read this file first; it is the compact operational record.
Everything older than the entries below lives in `docs/archive/` (see **Reading guide**).

## Next task — Codex handoff (2026-11-09)

The user asked for five UI changes on the Keşfet / Filmler / Diziler grid. They were implemented, then **reverted**: changing `CatalogHomeActivity.kt` and `catalog_home_content.xml` destabilised the grid (blank screen) and broke `CatalogShowcaseTest`. Re-apply them **one at a time**, running `CatalogShowcaseTest` + `CatalogSectionsTest` and a device screenshot after each step.

1. **Card text**: titles only. The map is `M3uCatalogItem(it.item.title + "\n" + it.source.label, ...)` in `renderSection` and again in `renderDiscoverRow`. Removing the label is safe (tests assert item counts only). Keep the label in `VerifiedCatalogue.Row.source` for routing.
2. **Loading indicator**: a 32 dp `ProgressBar` + label above `catalogEmpty`, shown while `!home && sectionCatalogue.all().isEmpty() && readHomeSources().isNotEmpty()`, and when it is visible set `catalogEmpty` to GONE. Verified working in isolation; the trap is touching the grid/empty visibility block at the same time.
3. **Row spacing**: `ItemDecoration` with `outRect.bottom = 10 dp`. Safe, verified.
4. **"More" arrow**: an `ImageButton` (`archive_glass_circle` + `archive_arrow_down`) **as a sibling after** `catalogGrid` — do **not** wrap the grid in a `FrameLayout`, that collapsed its height to zero. Visible when `rows.isNotEmpty() && sectionCatalogue.hasMore()`; click calls the loader.
5. **No scroll jump**: in the loader capture `findFirstVisibleItemPosition()` + top before `renderSection()` and `scrollToPositionWithOffset` after. Verified working.
6. **Rail opens only with LEFT** (user request): needs a fix first — after a cold start the window sometimes has no focused view, so D-pad presses are no-ops. Give the content initial focus, then expand the rail only when LEFT is pressed and `focusSearch(FOCUS_LEFT)` returns nothing outside the rail.

Backend groundwork is already in the tree and unused by the UI: `HomeSources.loadPage(source, page)` (Archive/Tilvids paging) and `VerifiedCatalogue.loadMore()/hasMore()/pageLoader`. Wire the UI to them only after steps 1–5 are stable.
## Checkpoint and worktree

- **HEAD `be074d8`** (`feat: enrich FilmHub details with TMDB and TV controls`), 67 files committed.
- Uncommitted (documentation only): `docs/CURRENT_STATE.md`, `AGENTS.md`, `.dsh/agent-adapters.md` and the new
  `docs/archive/` directory. Do not reset/reapply the worktree or index; no push.
- Last verified state (2026-11-07): `compileDebugKotlin` + `assembleDebug` pass and the TV emulator
  (`emulator-5554`) ran the installed debug APK for every change below. **No Gradle test run covers the
  latest Home/rail/progress batch** — the user paused test runs on purpose; the earlier player batch was
  green at 21/21 and the 10-suite checkpoint at 91/91. Device-verified since: collapsible rail (icon strip
  ↔ 176 dp labels), Home = İzlemeye devam et / Listem / Keşfet row, continue cards with a red watched
  fraction bar, player D-pad entry into the control row and the track menu, track choice surviving
  Activity recreation.

## Active restrictions (supersede older entries)

- **Developer-only.** Tester/QA and PO remain suspended; no independent rounds, no PO verdicts.
- **No APK, emulator/device, live-provider or TMDB API runs** without renewed user instruction.
- **No commit/push** unless the user asks. Preserve `local.properties` and all user changes.
- **TV is the device focus; phone is deferred.**
- Credentials live in ignored `local.properties`; never print, copy or commit them, and never log BuildConfig
  values or request URLs/headers.
- Use the wrapper offline/no-daemon/max-workers2 with `GRADLE_OPTS=-Xmx2048m`, and only affected tests.

## Product state (verified by code + fixtures, not by device)

- **Catalogue/Home**: verified-only content (`VerifiedCatalogue`), Keşfet/Filmler/Diziler filters, search surface
  with explicit catalogue search and paging. The TV rail is dynamic: a 64 dp icon strip while content has
  focus, expanding to 176 dp with the brand and all labels when the rail is focused. Home is content-first
  (İzlemeye devam et · Listem · Keşfet row); per-source shelves, the source card and the legacy URL/Archive
  buttons are gone from Home, and continue cards show the watched fraction as a red bar.
- **Details**: cinematic Archive layout (cover/backdrop/title/actions/chips), truthful source row that requires
  fresh enabled evidence for `Oynatılabilir kaynak mevcut` and is now **clickable**: opening it lists the
  sources that carried the title in this session (`SourceIndex`), with `· N kaynak` when there are several;
  single expandable synopsis; TMDB enrichment gated on unique normalized title + known year and reconfirmed
  by detail id/title/year.
- **Player**: focused playback surface, bottom controls, anchored translucent track menu (audio/subtitle) with
  native `TrackSelectionView`; choices survive background return.
- **Settings**: About + source credits (TMDB attribution lives here, not on Details).
- **Source management**: registered sources render directly under the explanation.

## Known boundaries / out of scope unless the user asks

- TMDB enrichment is Archive **movie Details only** — no series or catalogue-wide metadata.
- No persistent TMDB metadata cache, no identity migration, no stream-provider expansion.
- Player track choices now survive Activity recreation and process-death restore (saved instance state); a fresh cold start without restored state still begins from the stream defaults.
- TMDB live token validity, matching and artwork are **NOT RUN**; earlier device acceptance predates the
  TMDB/player/reference-layout work.
- TalkBack verification is out of scope by user decision.

## Pending / blocked

- **Blocked (device):** real-TV reference comparison with actual artwork/metadata, live TMDB auth/match/artwork,
  backdrop contrast, long-synopsis focus, action/genre wrapping, source-expiry captions, all seven sidebar routes
  and Back, popup track selection with real media, phone/tablet touch.
- **Accepted, not a blocker:** the **C7 eight-check TV device batch** (2026-11-05) passed on TV with the fixed
  APK `7F92BE7E…A7D` — details primary focus, My List cold poster, catalogue header, five rail labels,
  sentence-case retry, My List content/error status, player focus and source-row order. Captures live in the
  ignored `.gradle/c7-runtime/`; they are not portable proof in a clean clone. Phone, TalkBack and full PO
  acceptance of that wider scope remain out of scope, not open defects. See the C7 section of the backlog for
  the evidence table instead of reopening it.
- **Not started:** Keşfet-row "Tümünü gör" action; Gradle test run for the
  Home/rail/progress batch (the user paused tests) and the follow-up updates to `ArchiveProgressStoreTest`
  and the continue-card tests.

## Reading guide (selective, task-based)

- This file: current restrictions, checkpoint, evidence and pending work. Target ≤100 lines.
- `docs/archive/CURRENT_STATE-through-2026-11-06.md`: full pre-compaction history (all superseded entries).
- `docs/VALIDATION_BACKLOG.md`: executed evidence and deferred checks per feature — read only the section that
  matches the task; do not load it as default context.
- `docs/PROJECT_STRUCTURE.md`: architecture and manual flows — read only the affected area.
- `.codex/WORKFLOW.md`, `.dsh/agent-adapters.md`, `AGENTS.md`: process rules, not project history.

## Maintenance rule

Replace superseded entries instead of appending; move the replaced detail into `docs/archive/` with a dated file
name, and keep this file within ~100 lines. Historical test results and decisions are never deleted — only moved.
