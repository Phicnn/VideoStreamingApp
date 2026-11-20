# Current operational state

Updated: 2026-11-20. Read this record first; history is in `docs/archive/`.

## Checkpoint

- **UI 01–06 checkpoint:** `6e860f9` on `app/filmhub-new-architecture`.
- **UI 07 + UI 07.1 checkpoint:** `d0b0264`. No push; Stage 8 not started.
- **Data-safety checkpoint (BUL-06 + BUL-04):** `3251393`.
- **BUL-07 checkpoint:** `e48228d`.
- **BUL-01 checkpoint:** local commit immediately after `e48228d`; use `git log -1 --oneline`.
- Tester/PO remain suspended. Do not start UI 08, BUL-02, BUL-03 or BUL-05 without explicit direction.
- `opencode.json` was removed; no active build/script/CI/startup reference remains. Do not restore it.

## UI 07 — Film detail

- Poster/backdrop/TMDb metadata/overview/“Daha fazla”/director/cast retained.
- Primary action is **Oynat** or **Kaldığın Yerden Devam Et** (5+ seconds). **Baştan Başlat** and
  **Listeme Ekle** are secondary; **Kaynaklarda Ara** and **Kaynakları Yönet** are separate D-pad
  buttons. The redundant “Film Kaynakları” heading is removed.
- Playback, favourites, progress/resume are unchanged. Evidence: `docs/evidence/ui07-*.png`.

## UI 07.1 — Android TV source find and watch

- Flow: **Kaynaklarda Ara → Kaynak Seç → Bu Kaynaktan İzle → mevcut WebPlaybackActivity**.
- `TvSourcePickerDialog` is TV-only via `Configuration.UI_MODE_TYPE_TELEVISION`; phone/tablet retain
  the technical search dialog and responsive detail. One/multiple/no-source states work with D-pad.
- Sources persist by `tmdbId:providerId`; no Room schema/migration. TV may attempt a stored source
  when film match, valid provider URL and `WEBVIEW_EMBED` validate; mobile still requires
  `playbackUserConfirmed`. The stored row is re-read before launch.
- Discovery/playback never sets confirmation flags or treats page opening as playback proof.
  Advanced `FilmSourcesActivity` remains. Evidence: `docs/evidence/ui071-*.png`.

## Source data safety — BUL-06 / BUL-04

- BUL-06: every write uses strict `readForWrite()`. Malformed JSON, unsupported version, limits,
  invalid/duplicate rows and wrong preference type return `Result.failure`; the original document is
  not overwritten, repaired or reset. All film/site write paths are covered; valid empty stores work.
- BUL-04: `FilmSource.providerId` maps to `SiteSource.providerId`. `DISCOVERED` TV sources require a
  matching enabled site; disabled/deleted providers are excluded and rechecked before playback.
- Missing, corrupt or wrong-type site data fails open because it is not deletion evidence. A valid
  empty document or missing provider row means removal/disable. `MANUAL` rows bypass site state;
  re-enabling restores the same link without changing flags or deleting rows.
- Room v1, UI layouts, WebPlayback, resume/favourites, provider profiles and `applicationId` remain.

## BUL-07 — Episode titles

- `EpisodeTitleFormatter` builds new titles (`format`) and cleans stored/Home titles (`baseTitle`,
  `continueTitle`) using `Series · S1E2` formatting with an exact `S<season>E<episode>` marker.
- New titles preserve Turkish/Unicode text and the existing numbering format (`S1E2`, not zero
  padded). Episode names are retained where the existing playback path had them; empty names are
  safe. The old broad `[·ÂÃ]` regex is gone.
- Legacy Room rows are not deleted, migrated or bulk-rewritten. Only the known historical mojibake
  separators are recognized, so healthy `Â`/`Ã` and Turkish characters are preserved. Device data
  contained `Lost Ollie Â· S1E1`; it remains intact and Home now renders `Lost Ollie · S1E2` from
  the latest row.
- Known open item: a separate season-label comparison in `TmdbSeriesDetailsActivity` still contains
  a mojibake literal; it is outside BUL-07 and was not changed.

## BUL-01 — Obsolete source management removed

- `SourceManagementActivity`, its adapter, old layouts/dialog and its 21 tests were removed. The
  manifest no longer declares the activity; no active Kotlin/XML/intent/reflection reference remains.
- Active source management is `UnifiedSourcesActivity`; `FilmSourcesActivity` remains the separate
  debug film-source tool. `SourceCardText` was live for Unified and moved unchanged from the deleted
  adapter file to `app/src/main/java/com/beswatch/app/ui/SourceCardText.kt`.
- `item_source_registry.xml`, `dialog_source_details.xml`, `dialog_source_menu.xml`,
  `dialog_unified_source_edit.xml`, source stores/analyzers and live `source_management_*` resources
  remain. Only 73 verified-orphan resource definitions were removed; no resource file was bulk-deleted.
- Five TV sources remained intact; form/menu/details/filters/M3U/Archive and Back/D-pad passed.

## Verification

- BUL-01 focused: **17/17 PASS** (UnifiedSources 6, SourceHealthText 3, SourceCardImages 3,
  ArchiveSourceManagement 5). Full unit suite: **867/867 PASS** (888 − 21 removed old-screen tests).
- Debug **PASS**; Release **PASS** (unsigned); AndroidTest compile **PASS**.
- TV 720p source management **PASS**; Pixel 8a source screen/form/touch/Back **PASS**.
- BUL-07 focused **57/57 PASS** retained. Real playback/Next Episode/live resume and tablet AVD:
  **NOT RUN**. Lint baseline still has 5 pre-existing UI 05/06 `UseAppTint` errors.

## Open tests / work

- Real video/audio playback after UI 07.1; Next Episode and live resume.
- Physical Android TV/remote; 1080p/4K; dedicated tablet AVD; mobile-device regression.
- Playback-failure/alternate source; live deleted/disabled provider and modal-open provider change.
- Corrupt site registry on a real device.
- Season-label mojibake comparison in `TmdbSeriesDetailsActivity`.
- Diziyou/Next Episode live regression; Archive playback smoke.
- Independent Tester/PO review; BUL-02, BUL-03 and BUL-05 are not started.

## Next

- **UI 08 — Dizi Detay Ekranı**, only when requested. No UI 08 work has started.

## Reading

- Historical state: `docs/archive/`.
- Handoff: `docs/CODEX_HANDOFF.md` and `.dsh/agent-adapters.md`.
- Backlog/architecture: `docs/VALIDATION_BACKLOG.md`, `docs/PROJECT_STRUCTURE.md`.
