# Current operational state

Updated: 2026-11-17. Read this compact record first; history is in `docs/archive/`.

## Checkpoint

- **Stage 5B.6.1 — M3U/Archive completion, technical-kind verification, safe names/categories and TV/phone polish — implemented and uncommitted.**
- Full unit suite **824/824**; Debug/Release/lint/AndroidTest compile pass. No commit/push; Stage 8 not started.
- QA/PO and physical-device/TalkBack gates were not run. Release APK remains unsigned.

## M3U and Internet Archive

- Unified `UnifiedSourcesActivity` now offers **İçeriği Gör** for Archive and for M3U/HLS/Tilvids.
  Archive opens `ArchiveCatalogActivity`; M3U opens `SourceResultsActivity`; both were exercised on TV.
- **Analiz Et** runs the existing `SourceAnalyzer` for M3U/Archive on a worker thread, then updates the
  existing `SourceRegistryStore` row through `analyzed(key, revision, count/error)`.
- Live TV analysis produced M3U **1 içerik** and Archive **20 içerik**. No new source system was built.
- Newly added M3U/Archive rows remain `UNANALYZED` with `count = null`; the card shows
  **“analiz edilmedi”**, never a fake 0/count.
- Analysis is per-row; failure updates only that row (`NETWORK`/`TIMEOUT`/etc.) and leaves the rest
  of the list intact.
- M3U/Archive playback was not re-run in this stage; their existing player/catalogue paths are
  unchanged.

## Technical-kind detection

- `TechnicalSourceDetector` still separates:
  - Archive canonical URL → ARCHIVE
  - `.m3u` / list body without HLS tags → M3U
  - `.m3u8` or body containing `#EXT-X-*` → HLS
  - HTML body / known reviewed profile → WEB
  - otherwise UNKNOWN with an explicit explanation; no guessed source is written.
- Added regression coverage for an HLS playlist body without a `.m3u8` suffix.
- HLS is treated as a single direct media source, not as a multi-item M3U catalogue.

## Names and categories

- `displayName`/`siteName` decoding now rejects a literal `"null"`; empty/null names fall back to
  **M3U Listesi**, **Internet Archive**, etc. User-saved names are not silently changed.
- Categories remain user-selected and persist across restart; `setPresentation` preserves both name
  and categories.
- The previously unclassified Archive row was given **Film + Video** through the UI; its count and
  source record were preserved. No record was deleted or guessed into a category.
- Tests cover name/category persistence and sanitising the `"null"` literal.

## TV / phone UI

- Dark BESWatch dialogs replace the white add/edit/delete panels; titles, fields and positive
  actions use the dark/red theme.
- Action buttons sit in a horizontal scroller, so long M3U/Archive action sets fit phone widths.
- URLs are capped at two lines with ellipsis; names fall back safely.
- Red focus/stroke state is applied to buttons; D-pad focus reached **Düzenle** and action rows.
- Filter row is horizontally scrollable on the Pixel; TV remains fully visible.

## Verification

- Unit: **824/824 PASS**, 0 failures.
- Lint: **0 errors, 308 warnings**.
- Debug `:app:assembleDebug` **PASS**; Release `:app:assembleRelease` **PASS** (unsigned,
  8,603,532 B); `:app:assembleDebugAndroidTest` **PASS**.
- Live TV: four sources in one screen; Archive content 20 films; M3U content list; M3U/Archive
  analysis counts; Archive Film+Video filter; dark add/edit dialogs; D-pad focus.
- Live FullHD regression: page/player loaded, real video captured.
- FilmDozu remains unverified/not playable; no false positive introduced.
- Evidence: `docs/evidence/phase5b61-*`.

## Data and security preserved

- `SourceRegistryStore`, `SiteSourceStore`, `FilmSourceStore`, Room v1, favourites, progress,
  TMDb catalogues and `applicationId=com.yourname.app` unchanged.
- No Room migration. Exact-host/page-player separation and `exported=false` retained.
- Release manifest contains `UnifiedSourcesActivity` and no debug harness activities.

## Remaining risks / open

- M3U/Archive playback and legacy player behaviour were not re-run after this UI change.
- Real series/video discovery still lacks a provider adapter (next combined stage).
- `Bağlantıyı Kontrol Et` for WEB sites remains informational; it is not a provider health probe.
- Release WebView playback remains debug-only and production Play closed.
- Old `SourceManagementActivity` remains as a legacy test harness, not user-navigable.
- FilmDozu HLS/MPEG-TS incompatibility is unchanged and intentionally not re-investigated.
- Release signing, physical TalkBack/remote matrix, QA and PO remain open.

## Reading

- Pre-5B.6.1 state: `docs/archive/CURRENT_STATE_PRE_5B61-2026-11-17.md`.
- `docs/VALIDATION_BACKLOG.md`, `docs/PROJECT_STRUCTURE.md`, `docs/archive/INDEX.md`.
