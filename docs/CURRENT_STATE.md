# Current operational state

Updated: 2026-11-20. Read this record first; history is in `docs/archive/`.

## Checkpoint

- **UI 01–06:** `6e860f9`. **UI 07 + UI 07.1:** `d0b0264`.
- **Data safety (BUL-06 + BUL-04):** `3251393`. **BUL-07:** `e48228d`. **BUL-01:** `26521a3`.
- **BUL-02:** `79f83fa`. **BUL-03:** `20abd55`. **BUL-05:** `4174b16`.
- **BUL-16:** `93bc3a9`. **S0 label fix:** local commit immediately after `93bc3a9`; use
  `git log -1 --oneline`.
- Tester/PO suspended. UI 08 is handed to Codex; do not start it here. Do not start lint cleanup or
  unrelated refactoring without direction.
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
- The separate S0 label mojibake is fixed below; `EpisodeTitleFormatter` is unchanged.

## S0 special season label

- `TmdbSeriesDetailsActivity.seasonLabel` maps only the exact TMDb S0 mojibake `"Ã–zel GÃ¶sterim"` to
  `"Özel Gösterim"`. The Mentalist shows `S0 | Specials | Özel Gösterim | 2`; S1/S2 labels and episode
  lists are unchanged. The English `Specials` base remains for UI 08 design consideration.
- Focused **20/20 PASS**; full unit suite **878/878 PASS**; Debug/Release/AndroidTest **PASS**; lint
  **PASS — 0 errors, 287 warnings**; TV 720p and Pixel 8a S0/S1/S2 regressions **PASS**. Real playback,
  Next Episode, live resume, tablet, physical TV/1080p/4K and instrumentation: **NOT RUN**.

## Historical cleanup

- BUL-01/02/03 source, episode-sheet and catalog dead-code removals remain recorded in handoff §§15–17
  and `docs/archive/`; their active resources, models and player paths were retained.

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
- `lintDebug` now **PASS: 0 errors, 287 warnings**. Full unit suite **878/878 PASS**; Debug/Release/
  AndroidTest builds **PASS**; TV 720p and Pixel 8a search/source-form regressions **PASS**. The 287
  warnings were not cleaned up. Tablet/physical TV/1080p/4K, real playback and instrumentation: **NOT RUN**.

## Verification

- BUL-05 focused **16/16 PASS** (Unified 10, deduplicator 6); full **877/877 PASS**; Debug **PASS**,
  Release **PASS** (unsigned), AndroidTest compile **PASS**; TV and Pixel source-management **PASS**.
- BUL-16 lint **PASS — 0 errors, 287 warnings**; TV search/form and Pixel search/form **PASS**.
- S0 focused **20/20 PASS** (detail 15, formatter 5); full **878/878 PASS**; TV and Pixel S0/S1/S2 PASS.
- Real playback, Next Episode, live resume, tablet AVD, physical TV/1080p/4K and instrumentation:
  **NOT RUN**.

## Remaining work / limits

- Real playback/Next Episode/resume, tablet/physical TV, instrumentation; 287 warnings, BUL-05
  follow-ups and UI 08 remain untouched. UI 08 belongs to Codex.

## Reading

- Historical state: `docs/archive/`; handoff: `docs/CODEX_HANDOFF.md` and `.dsh/agent-adapters.md`.
- Backlog/architecture: `docs/VALIDATION_BACKLOG.md`, `docs/PROJECT_STRUCTURE.md`.
