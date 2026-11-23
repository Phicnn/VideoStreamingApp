# Current operational state

Updated: 2026-11-23. Read this record first; history is in `docs/archive/`.

## Checkpoint

- **UI 01–06:** `6e860f9`. **UI 07 + UI 07.1:** `d0b0264`.
- **Data safety (BUL-06 + BUL-04):** `3251393`. **BUL-07:** `e48228d`. **BUL-01:** `26521a3`.
- **BUL-02:** `79f83fa`. **BUL-03:** `20abd55`. **BUL-05:** `4174b16`.
- **BUL-16:** `93bc3a9`. **S0 label fix:** `c8baa07`. **UI 08 B+:** `41fed9b`. **Parti 1+2:** `4e6a9e2` (PO accepted 2026-11-23).
- **Parti 1+2 done (`4e6a9e2`):** QA-06/13/08 + QA-10 by DeepSeek; QA-001/002 3/3 each, device TV720p+Pixel PASS,
  root targeted **21/21 + 22/22** verified, full **900/900**, lint **0/295**; Vestel NOT RUN. Evidence `.gradle/beswatch-parti1/` + `parti2/`.
  Other suspensions, UI 08.4, lint cleanup, unrelated refactoring barred; `opencode.json` not restored.

## UI 07 / 07.1

- Film detail keeps poster/backdrop/TMDb metadata, primary Play/Continue, secondary restart/list actions and
  the separate **Kaynaklarda Ara** / **Kaynakları Yönet** buttons.
- TV flow remains **Kaynaklarda Ara → Kaynak Seç → Bu Kaynaktan İzle → WebPlaybackActivity**;
  `TvSourcePickerDialog` is TV-only via `Configuration.UI_MODE_TYPE_TELEVISION`. Phone/tablet keep the
  technical search dialog. Sources persist by `tmdbId:providerId`; no Room schema or migration.
- TV may attempt a validated film-matched source; mobile still requires `playbackUserConfirmed`.
  Discovery/playback does not set confirmation flags, and page opening is not playback proof.
- Advanced `FilmSourcesActivity` remains. UI 01–07.1 layouts and playback/resume/favourites are unchanged.

## UI 08 B+ — Series detail

- One TMDb-backed view for all devices. Wide layouts place seasons beside episodes; narrow layouts use a
  swipeable season strip. First episode activation starts discovery; playback still needs the existing
  eligible route, with source status separate from confirmation.
- UI 08.3 adds a decor/root focus fallback for D-pad action focus; `nextPlayerResult...` reaches first
  play, Next Episode and the second session's own 37.000 ms position. The structural 720p geometry test
  passes; the old Robolectric viewport assertion is not reopened. Focused **20/20**, full **883/883**;
  Debug/Release/AndroidTest **PASS**; lint **0 errors, 295 warnings**; TV 720p and Pixel 8a **PASS**;
  prior 1080p/tablet-width simulation **PASS**. Dedicated tablet, physical TV/remote, real video/audio/
  subtitles, live Next Episode/resume: **NOT RUN**. This is a development checkpoint, not acceptance.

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

- BUL-01/02/03 dead-code cleanup remains recorded in handoff §§15–17 and `docs/archive/`; active
  resources, models and player paths were retained.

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

- Five `android:tint` attributes became `app:tint` in the two UI 05/06 layouts; no view, drawable, color,
  state-list or hierarchy change. Historical BUL-16 was 0/287; UI 08 supersedes it at 0/295; not cleaned.

## Verification

- UI 08 B+ evidence above is current: full **883/883**, lint **0 errors/295 warnings**, TV 720p + Pixel 8a
  **PASS**; real media, live Next Episode/resume, tablet, physical TV, instrumentation **NOT RUN**.

## Remaining work / limits

- Physical TV QA (Vestel report, old `826a6ed` APK → `41fed9b` map): decisions closed 2026-11-23 — QA-04 dual
  path (WEB→WebView/direct→Media3), QA-03 unhide=V3 §6, QA-08 https prefix, QA-10 Son kontrol, QA-07 audio out.
  Parti 1 (QA-06/13/08) + Parti 2 (QA-10) done; **Parti 3 (QA-11/05)** + QA-01/02/03/07/12 device retests pending.
- UI 08.4 live playback/subtitles/Next Episode; tablet + physical TV QA; 295 lint warnings; BUL-05 follow-ups.

## Reading

- Historical state: `docs/archive/`; handoff: `docs/CODEX_HANDOFF.md` and `.dsh/agent-adapters.md`.
- Backlog/architecture: `docs/VALIDATION_BACKLOG.md`, `docs/PROJECT_STRUCTURE.md`.
