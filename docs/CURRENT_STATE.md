# Current operational state

Updated: 2026-11-20. Read this record first; history is in `docs/archive/`.

## Checkpoint

- **UI 01–06:** `6e860f9`. **UI 07 + UI 07.1:** `d0b0264`.
- **Data safety (BUL-06 + BUL-04):** `3251393`. **BUL-07:** `e48228d`. **BUL-01:** `26521a3`.
- **BUL-02:** `79f83fa`. **BUL-03:** local commit immediately after `79f83fa`; use `git log -1 --oneline`.
- Tester/PO suspended. Do not start BUL-05, the season-label fix, lint cleanup or UI 08 without direction.
- `opencode.json` removed; no active build/script/CI/startup reference remains. Do not restore it.

## UI 07 / 07.1

- Film detail keeps poster/backdrop/TMDb metadata, primary Play/Continue, secondary restart/list actions and
  the separate **Kaynaklarda Ara** / **Kaynakları Yönet** buttons.
- TV flow remains **Kaynaklarda Ara → Kaynak Seç → Bu Kaynaktan İzle → WebPlaybackActivity**;
  `TvSourcePickerDialog` is TV-only via `Configuration.UI_MODE_TYPE_TELEVISION`. Phone/tablet keep the
  technical search dialog. Sources persist by `tmdbId:providerId`; no Room schema or migration.
- TV may attempt a validated film-matched source; mobile still requires `playbackUserConfirmed`.
  Discovery/playback does not set confirmation flags, and page opening is not playback proof.
- Advanced `FilmSourcesActivity` remains. UI 01–07.1 layouts and playback/resume/favourites are unchanged.

## Source data safety — BUL-06 / BUL-04

- BUL-06: every film/site write uses strict `readForWrite()`. Malformed/oversized/unsupported/duplicate
  data and wrong preference types fail without overwriting, repairing or resetting the original document.
- BUL-04: `DISCOVERED` TV sources need a matching enabled `SiteSource.providerId`; disabled/deleted
  providers are excluded and rechecked before playback. Missing/corrupt site data fails open; a valid
  registry without the provider is removal/disable. `MANUAL` rows bypass site state.
- Re-enabling restores the same link; FilmSource rows, flags and user data are not deleted.

## BUL-07 — Episode titles

- `EpisodeTitleFormatter` builds `Series · S1E2` titles and cleans only exact known legacy mojibake
  separators. Turkish text, episode names and the existing non-zero-padded numbering are preserved.
- Old Room rows are not deleted/migrated/rewritten. `Lost Ollie Â· S1E1` remains intact and renders on
  Home as a clean `Lost Ollie · S1E2` latest card.
- Open: season-label comparison in `TmdbSeriesDetailsActivity` still contains a mojibake literal;
  BUL-02 observed `S0 | Specials | Özel Gösterim` on the season strip. Separate follow-up.

## BUL-01 — Obsolete source management removed

- `SourceManagementActivity`, its adapter class, old layouts/dialog, manifest entry and 21 obsolete tests
  were removed. Active management is `UnifiedSourcesActivity`; `FilmSourcesActivity` remains debug-only.
- `SourceCardText` is live and moved to `ui/SourceCardText.kt`. Live `item_source_registry.xml`, dialogs,
  stores/analyzers and `source_management_*` resources remain; only verified-orphan entries were removed.

## BUL-02 — Legacy episode bottom sheet removed

- Deleted `EpisodeBottomSheet.kt`, `EpisodeAdapter.kt`, `layout_episode_bottom_sheet.xml` and
  `item_episode.xml` (149 lines). No Kotlin, XML, navigation, manifest, ViewBinding or test reference
  remained; no test was removed and the 867-test total is unchanged.
- Active season/episode selection remains `TmdbSeriesDetailsActivity` with `ItemTmdbEpisodeBinding`.
  `EpisodeNavigation`, `EpisodeTitleFormatter`, `TmdbLibraryStore`, `SeriesResumeStore`, Diziyou discovery,
  WebPlayback/Archive players, Media3, subtitles, Next Episode and resume are untouched.
- `Series`, `Season` and `Episode` in `data/model/MediaModels.kt` are live (`Series` is used by
  `ExoPlayerManager`) and must not be deleted as part of this cleanup.

## BUL-03 — Obsolete catalog detail resources removed

- Removed six old XML resources: four `activity_catalog_details.xml` variants, `item_catalog.xml` and
  `catalog_series_art.xml`. Also removed 3 strings, 8 `catalog_detail_art_*` dimens definitions and the
  unused `CatalogNavigationItem.Television` child style (**176 lines** total).
- Active `CatalogHomeActivity`, Home/Keşfet/Filmler/Diziler/Listem, poster cards, TV navigation and the
  parent `CatalogNavigationItem` style remain. Resource references/ViewBinding build checks pass.
- Focused catalog/Home tests **90/90 PASS**; full suite **867/867 PASS**; Debug **PASS**; Release
  **PASS** (unsigned); AndroidTest compile **PASS**; TV 720p and Pixel 8a regressions **PASS**.
- Lint remains **FAIL**: the same 5 UI 05/06 `UseAppTint` errors, 287 warnings; no new BUL-03 error.
  `catalog_detail_metadata` remains an unused-resource warning and was left outside the requested set.
- Real playback, Next Episode, live resume, tablet AVD and physical TV/1080p/4K: **NOT RUN**.

## Verification

- BUL-02 focused **31/31 PASS**; full unit suite **867/867 PASS**; Debug **PASS**; Release **PASS**
  (unsigned); AndroidTest compile **PASS**. TV 720p and Pixel 8a series/season/episode selection **PASS**.
- TV: Diziler → The Mentalist → seasons S0–S7 → S2 → episodes; D-pad moved through episodes; selection
  expanded the row and started source discovery. Back returned to Diziler. Home `Lost Ollie · S1E2`
  continued card remained intact.
- Real video/audio, Next Episode, live resume, tablet AVD and physical TV/1080p/4K: **NOT RUN**.
- Lint baseline still has the 5 pre-existing UI 05/06 `UseAppTint` errors; not fixed here.

## Remaining work / limits

- Real playback, Next Episode, live resume, tablet/physical TV and instrumentation execution.
- Season-label mojibake comparison remains open; BUL-05 is not started.
- BUL-02 only deleted dead files; it did not redesign the active episode selector or player.

## Reading

- Historical state: `docs/archive/`.
- Handoff: `docs/CODEX_HANDOFF.md` and `.dsh/agent-adapters.md`.
- Backlog/architecture: `docs/VALIDATION_BACKLOG.md`, `docs/PROJECT_STRUCTURE.md`.
