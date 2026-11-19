# Current operational state

Updated: 2026-11-19. Read this record first; history is in `docs/archive/`.

## Checkpoint

- **UI 01–06 checkpoint:** completed at commit `6e860f9` on `app/filmhub-new-architecture`.
- **UI 07 + UI 07.1 checkpoint:** completed in the local commit immediately following `6e860f9`.
  Use local `git log -1 --oneline` for the exact hash. No push; Stage 8 not started.
- Tester and PO remain suspended until the user re-enables them. Do not push or start another UI
  stage without explicit direction.
- `opencode.json` was unused and is removed from the project. Dependency check covered Gradle,
  scripts, CI, application startup and active documentation; no active reference remains.
  Historical mentions in `docs/archive/` are preserved as history. Do not restore the file.

## UI 07 — Film detail

- Film detail was simplified while retaining poster, backdrop, title, original title, year, runtime,
  TMDb rating/votes, genres, overview/“Daha fazla”, director and cast.
- One primary action is shown: **Oynat**, or **Kaldığın Yerden Devam Et** when saved progress is at
  least 5 seconds. **Baştan Başlat** and **Listeme Ekle** are secondary.
- **Kaynaklarda Ara** and **Kaynakları Yönet** remain separate, D-pad-focusable buttons. The
  redundant “Film Kaynakları” heading was removed; source discovery rows remain functional.
- Existing playback, favourites, progress and resume infrastructure is unchanged.
- The 720p TV, phone and focus evidence is under `docs/evidence/ui07-*.png`.

## UI 07.1 — Android TV source find and watch

- TV flow: **Kaynaklarda Ara → Kaynak Seç → Bu Kaynaktan İzle → mevcut WebPlaybackActivity**.
- New `TvSourcePickerDialog` is shown only when
  `Configuration.UI_MODE_TYPE_TELEVISION` is active. Phone/tablet keep the existing source search
  and technical AlertDialog; width alone never selects TV UI.
- The dialog supports one source, multiple selectable source cards, and a no-source state with
  **Yeniden Ara** / **Kapat**. It shows film name/year, source count, provider, short URL, `WEB`
  type, film-match status and whether playback was tried. Technical status codes are not shown.
- Initial focus is the primary action for one source, the first source card for multiple sources,
  and **Yeniden Ara** when none are found. D-pad up/down/left/right, close and Back work; closing
  restores focus to **Kaynaklarda Ara**. Underlying detail controls are blocked while the modal is
  open.
- A discovered page is persisted through the existing `FilmSourceStore` /
  `FilmDiscoveryService.persistFounds()` path. Rows remain keyed by `tmdbId:providerId`; no Room
  schema or migration was added.
- TV may attempt a stored source when its film match is verified, the provider page URL is valid,
  and the provider supports `WEBVIEW_EMBED`. `playbackUserConfirmed` is no longer a prerequisite
  for the TV attempt. Mobile still requires user confirmation.
- The existing `WebPlaybackActivity` opens the selected stored source. The TV-only
  `EXTRA_ALLOW_UNCONFIRMED` path is ignored on non-TV UI modes. The source is re-read before launch,
  so deleted or edited stale rows cannot be used.
- **Oynatımı Test Et** and **Oynatımı Doğruladım** are no longer required steps in the normal TV
  viewing flow. `FilmSourcesActivity` retains its advanced test/verify/edit/delete operations.
- Discovery or playback does not set `playbackUserConfirmed` or `playbackTechnicallyConfirmed`.
  Opening a provider page is not treated as proof that video playback succeeded.
- Next visit: Play/Continue uses the stored candidate without re-discovery. Multiple stored sources
  reopen the TV selector; confirmed sources are ordered first. A source is never selected by title
  alone and another film’s URL is not reused.
- Phone/tablet source search and film-detail layout are preserved. Pixel 8a verification showed the
  existing white technical dialog, not `TvSourcePickerDialog`.

## Preserved

- FullHD playback, Diziyou episode playback/next episode, subtitles, favourites, source registries
  and movie/series progress keys.
- Room v1 and `WatchHistoryEntity` schema; `applicationId=com.yourname.app`.
- UI 01–06 layouts/navigation and the UI 07 film-detail layout. No new player, provider or database.

## Verification

- UI 07.1 focused tests: **16/16 PASS**.
- Full unit suite: **871/871 PASS**.
- Debug **PASS**; Release **PASS** (unsigned); AndroidTest compile **PASS**.
- TV 720p emulator **PASS**; Pixel 8a **PASS**.
- Lint **FAIL — 5 existing `UseAppTint` errors in UI 05/06 layouts**
  (`activity_tmdb_search.xml`, `dialog_unified_source_edit.xml`). There are 321 warnings; no
  UI 07.1 source error. These pre-existing errors were not “fixed” for the checkpoint.
- Evidence: `docs/evidence/ui07-*.png`, `docs/evidence/ui071-*.png`.

## Open tests (NOT RUN)

- Physical Android TV and remote-control test.
- 1080p and 4K TV device verification.
- Dedicated tablet AVD verification.
- Real video/audio playback verification after UI 07.1 (page start is not playback proof).
- Playback failure and “try another source” path.
- Disabled/deleted source end-to-end scenario (stale-row guard is implemented but not manually run).
- Diziyou and Next Episode live regression; Archive playback smoke.
- Independent Tester and PO review.

## Next

- **UI 08 — Dizi Detay Ekranı**, only when the user requests it. No UI 08 work has started.

## Reading

- Historical state: `docs/archive/`.
- Handoff: `docs/CODEX_HANDOFF.md` and `.dsh/agent-adapters.md`.
- Backlog and architecture: `docs/VALIDATION_BACKLOG.md`, `docs/PROJECT_STRUCTURE.md`.
