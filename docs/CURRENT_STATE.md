# Current operational state

Updated: 2026-11-20. Read this record first; history is in `docs/archive/`.

## Checkpoint

- **UI 01–06 checkpoint:** completed at commit `6e860f9` on `app/filmhub-new-architecture`.
- **UI 07 + UI 07.1 checkpoint:** completed at commit `d0b0264`. No push; Stage 8 not started.
- **Data-safety checkpoint (BUL-06 + BUL-04):** completed in the local commit immediately following
  `d0b0264`; use `git log -1 --oneline` for the exact hash. No push.
- Tester and PO remain suspended until the user re-enables them. Do not start UI 08 or another
  review item without explicit direction.
- `opencode.json` was unused and is removed. No active Gradle/script/CI/startup reference remains;
  archive mentions are historical. Do not restore it.

## UI 07 — Film detail

- Poster, backdrop, TMDb metadata, overview/“Daha fazla”, director and cast are retained.
- One primary action is shown: **Oynat**, or **Kaldığın Yerden Devam Et** at 5+ seconds of progress.
  **Baştan Başlat** and **Listeme Ekle** are secondary.
- **Kaynaklarda Ara** and **Kaynakları Yönet** are separate D-pad buttons; the redundant
  “Film Kaynakları” heading is gone. Existing playback, favourites, progress and resume are intact.
- TV/phone evidence: `docs/evidence/ui07-*.png`.

## UI 07.1 — Android TV source find and watch

- TV flow: **Kaynaklarda Ara → Kaynak Seç → Bu Kaynaktan İzle → mevcut WebPlaybackActivity**.
- `TvSourcePickerDialog` is TV-only via `Configuration.UI_MODE_TYPE_TELEVISION`; phone/tablet retain
  the existing technical search dialog and responsive detail. Width alone never selects TV UI.
- One/multiple/no-source states are supported. D-pad up/down/left/right, source selection, close and
  Back work; closing restores focus to **Kaynaklarda Ara**. The modal shows source count, provider,
  short URL, `WEB` type, film-match and “playback not tried” status, without technical status codes.
- Discovered pages persist through `FilmSourceStore` / `FilmDiscoveryService.persistFounds()` with
  `tmdbId:providerId` identity. No Room schema or migration was added.
- TV may attempt a stored source when film match, provider URL and `WEBVIEW_EMBED` validate; manual
  confirmation is not required on TV. Mobile still requires `playbackUserConfirmed`.
- The existing `WebPlaybackActivity` is used; `EXTRA_ALLOW_UNCONFIRMED` is ignored outside TV UI.
  The stored row is re-read before launch, so deleted/edited stale rows are rejected.
- Discovery/playback never sets `playbackUserConfirmed` or `playbackTechnicallyConfirmed`; opening a
  provider page is not playback proof. Advanced `FilmSourcesActivity` test/verify/edit/delete remain.
- Next visit can use Play/Continue without re-discovery; multiple sources reopen the selector and
  confirmed sources are ordered first. Evidence: `docs/evidence/ui071-*.png`.

## Source data safety — BUL-06 and BUL-04

- **BUL-06 fail-closed writes:** `read()` keeps tolerant display behavior, but every write path uses
  `readForWrite()` with strict decoding. Malformed JSON, unsupported version, document/entry limit,
  invalid/duplicate rows and wrong preference type produce `Result.failure` and never call `write()`.
- BUL-06 covers film `upsert`, `upsertDiscovered`, `delete`, `markPlaybackUserConfirmed`,
  `seedLegacy`; and site `upsert`, `delete`, `setEnabled`, `setCategories`. Original bytes are kept;
  there is no automatic reset, repair or deletion. Valid empty stores and valid empty documents
  still allow writes.
- **BUL-04 provider eligibility:** discovered film sources are checked against
  `SiteSourceStore.providerId`; a valid registry row must be enabled. Disabled or deleted providers
  are excluded from TV candidates and rechecked by `openFilmSource()` before launching.
- No site document means fresh install/legacy, and an unreadable/corrupt/wrong-type registry also
  fails open: these are not treated as deletion and do not disable every discovered source.
  A valid empty document or a valid document without the provider row means removal/disable.
- `origin=MANUAL` film sources bypass site eligibility; `origin=DISCOVERED` follows it. Legacy
  `seedLegacy` rows are MANUAL. Site state is not copied into FilmSource, so re-enabling a site
  restores the same discovered link without changing match/confirmation flags.
- Room v1, `WatchHistoryEntity`, `applicationId=com.yourname.app`, UI 01–07.1 layouts, WebPlayback,
  resume/favourites and provider profiles are unchanged.

## Verification

- Source-safety focused tests: **38/38 PASS** — FilmSourceStore 10, SiteSourceStore 10,
  TmdbMovieDetailsActivity 18.
- Full unit suite: **882/882 PASS**.
- Debug **PASS**; Release/AndroidTest were not re-run for this data-safety checkpoint.
- TV 720p: active FullHD showed enabled Play/Continue; disabling it disabled Play/Continue;
  re-enabling restored them; UI 07.1 selector still showed its stored source. Site restored to
  enabled after the test.
- Phone/tablet: mobile rules unchanged; phone unit test PASS. Device UI was not re-run.
- Lint baseline remains **FAIL** with the 5 existing UI 05/06 `UseAppTint` errors and 321 warnings;
  not “fixed” here.

## Open tests (NOT RUN)

- Physical Android TV/remote; 1080p/4K and dedicated tablet AVD.
- Real video/audio playback after UI 07.1; playback failure/alternate source.
- Live deleted/disabled provider end-to-end and provider change while the modal is open.
- Corrupt `SiteSourceStore` on a real device; actual mobile device regression.
- Diziyou/Next Episode live regression; Archive playback smoke.
- Independent Tester/PO review.

## Next

- **UI 08 — Dizi Detay Ekranı**, only when requested. No UI 08 or BUL-07 work has started.

## Reading

- Historical state: `docs/archive/`.
- Handoff: `docs/CODEX_HANDOFF.md` and `.dsh/agent-adapters.md`.
- Backlog/architecture: `docs/VALIDATION_BACKLOG.md`, `docs/PROJECT_STRUCTURE.md`.
