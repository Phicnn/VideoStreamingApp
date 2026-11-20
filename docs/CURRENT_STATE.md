# Current operational state

Updated: 2026-11-20. Read this record first; history is in `docs/archive/`.

## Checkpoint

- **UI 01–06:** `6e860f9`. **UI 07 + UI 07.1:** `d0b0264`.
- **Data safety (BUL-06 + BUL-04):** `3251393`. **BUL-07:** `e48228d`. **BUL-01:** `26521a3`.
- **BUL-02:** `79f83fa`. **BUL-03:** `20abd55`. **BUL-05:** `4174b16`.
- **BUL-16:** local commit immediately after `4174b16`; use `git log -1 --oneline`.
- Tester/PO suspended. Do not start lint cleanup, the season-label fix or UI 08 without direction.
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

- Removed `SourceManagementActivity`, its adapter, old layouts/dialog, manifest entry and 21 obsolete tests.
  Active management is `UnifiedSourcesActivity`; `SourceCardText` is live in `ui/SourceCardText.kt`, and
  live dialogs/stores/`source_management_*` resources remain.

## BUL-02 — Legacy episode bottom sheet removed

- Deleted `EpisodeBottomSheet.kt`, `EpisodeAdapter.kt`, both layouts (149 lines) with no remaining
  Kotlin/XML/navigation/ViewBinding/test reference. Active selection is `TmdbSeriesDetailsActivity` with
  `ItemTmdbEpisodeBinding`; `EpisodeNavigation`, `EpisodeTitleFormatter` and the live `Series`/`Season`/
  `Episode` models (`Series` used by `ExoPlayerManager`) remain.

## BUL-03 — Obsolete catalog detail resources removed

- Removed four old `activity_catalog_details.xml` variants, `item_catalog.xml`, `catalog_series_art.xml`,
  3 strings, 8 `catalog_detail_art_*` dimens and unused `CatalogNavigationItem.Television` (176 lines).
- Active `CatalogHomeActivity`, Home/Keşfet/Filmler/Diziler/Listem, poster cards, TV navigation and the
  parent `CatalogNavigationItem` style remain. Focused **90/90**; full **867/867**; TV/Pixel **PASS**.

## BUL-05 — Duplicate WEB sources

- `UnifiedSourcesActivity.render()` hides only a legacy `SourceRegistryStore` WEB row equivalent to a
  `SiteSourceStore` card. This is display-only: both stores/rows/metadata are preserved; no migration,
  merge, rewrite or automatic repair.
- Equivalence is conservative: HTTPS, allowed host, default port, exact normalized path and no
  query/fragment. Different hosts, paths, queries or separate site provider/source IDs remain separate;
  site-site rows are not collapsed.
- The site card is canonical for name, categories, enabled, details, menu, edit, toggle, delete and check.
  Filters/counters run after dedupe. Hidden legacy data is untouched; deleting the site can reveal it,
  without an automatic loop. BUL-04/BUL-06/BUL-07 and store formats are unchanged.

## BUL-16 — AppCompat tint lint

- Replaced five `android:tint` attributes with `app:tint`: four in `activity_tmdb_search.xml` and one in
  `dialog_unified_source_edit.xml`; added the required `xmlns:app` namespace to the dialog. View types,
  drawables, colors, state-lists and hierarchy are unchanged.
- `lintDebug` now **PASS: 0 errors, 287 warnings**. Full unit suite **877/877 PASS**; Debug/Release/
  AndroidTest builds **PASS**; TV 720p and Pixel 8a search/source-form regressions **PASS**. The 287
  warnings were not cleaned up. Tablet/physical TV/1080p/4K, real playback and instrumentation: **NOT RUN**.

## Verification

- BUL-05 focused **16/16 PASS** (Unified 10, deduplicator 6); full **877/877 PASS**; Debug **PASS**,
  Release **PASS** (unsigned), AndroidTest compile **PASS**; TV and Pixel source-management **PASS**.
- BUL-16 lint **PASS — 0 errors, 287 warnings**; TV search/form and Pixel search/form **PASS**.
- Real playback, Next Episode, live resume, tablet AVD, physical TV/1080p/4K and instrumentation:
  **NOT RUN**.

## Remaining work / limits

- Real playback/Next Episode/resume, tablet/physical TV, instrumentation; season-label mojibake, 287
  warnings, BUL-05 follow-ups and UI 08 remain untouched.

## Reading

- Historical state: `docs/archive/`; handoff: `docs/CODEX_HANDOFF.md` and `.dsh/agent-adapters.md`.
- Backlog/architecture: `docs/VALIDATION_BACKLOG.md`, `docs/PROJECT_STRUCTURE.md`.
