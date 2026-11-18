# Current operational state

Updated: 2026-11-17. Read this compact record first; history is in `docs/archive/`.
## Checkpoint

- **Stage 5B.6 — single Kaynaklar screen, content categories, automatic technical-kind
  detection and production wiring — implemented and uncommitted.**
- Debug, Release (unsigned), lint and AndroidTest compilation pass; full unit suite **822/822**.
- No commit/push. Stage 8 was not started. QA/PO and physical-device/TalkBack gates were not run.
## Single Kaynaklar screen

- New main-facing `UnifiedSourcesActivity` merges legacy `SourceRegistryStore` rows
  (M3U/Archive) and `SiteSourceStore` WEB rows into one dark/red TV-first list.
- It is the only screen reachable from the app navigation (`MainActivity`,
  `CatalogHomeActivity`); the old `SourceManagementActivity` remains only as a legacy test
  harness and is not launched by any production navigation.
- Cards show name, URL, category tags, enabled state, discovery/player capability, count when
  known and inline actions: Düzenle, Etkinleştir/Pasifleştir, Sil, İçeriği Gör (Archive),
  Bağlantıyı Kontrol Et.
- Filters: Tümü, Filmler, Diziler, Videolar, Etkin, Devre Dışı. Category filters use the user
  categories; enabled/disabled is a separate filter. TV and Pixel layouts were exercised.
- Four existing sources are preserved in the same screen: M3U, Internet Archive, FullHD
  Filmizlesene, FilmDozu. Site records remain in `site_source_registry`; legacy records remain
  in `source_registry`. No forced table merge and no Room migration.
## Categories and technical kind

- `ContentCategory` is `MOVIE`, `TV_SERIES`, `VIDEO`; multi-select is stored per source.
- The add form asks only **name, URL and content categories**. The old technical chips are not
  part of the new flow.
- `TechnicalSourceDetector` chooses the internal kind: archive canonical URL, `.m3u`/`.m3u8`
  extension, an `#EXTM3U` body sniff for ambiguous URLs, known reviewed WEB profiles, or HTML
  content as WEB. It reports UNKNOWN rather than guessing when it cannot verify.
- WEB rows are stored as `SiteSource`; M3U/HLS/Archive rows are stored as `RegisteredSource`.
  M3U/Archive added through the unified form are saved as `UNANALYZED` (no fake catalogue count).
- Known WEB site migrations receive `MOVIE`; unknown/uncertain legacy categories remain empty and
  are shown as **“Kategori seçilmedi — inceleme gerekli”**. No false category is forced.
- Editing name/categories is available for both kinds; enabling/disabling and deletion are
  available. Deleting a WEB site explains that discovered Film Sources are not deleted.
## Category-aware discovery

- `FilmDiscoveryService.discover(..., ContentCategory.MOVIE)` filters enabled sites by category
  **before** the coordinator runs; `SiteSourceEligibilityTest` proves A/B/C/D selection.
- Existing limits remain: 10 WEB sites, 4 concurrent discoveries, one host lock, 15 s deadline.
- Live TV discovery after category filtering still found:
  - `https://www.fullhdfilmizlesene.now/film/yildizlararasi-2/`
  - `https://filmdozu.com/film/yildizlararasi`
- FilmDozu auto-added as DISCOVERED/HTML_SEARCH; the existing FullHD manual row stayed preserved.
- There is no series/video provider adapter yet. Category eligibility is implemented and tested,
  but real `TV_SERIES`/`VIDEO` discovery is **NOT RUN**.
## Playback and production

- Player strategies remain WEBVIEW_EMBED/WEBVIEW_HTML5/MEDIA3_HLS/MEDIA3_MP4/UNSUPPORTED.
- FullHD player-only playback still PASS; source selection still disables unconfirmed FilmDozu.
- FilmDozu Vidmoly HLS/MPEG-TS remains **FAIL** in WebView 139 (“Unable to play media.”).
- Release contains `UnifiedSourcesActivity` and the production source-add path, with **no debug
  harness activities** in its manifest. Release APK is unsigned (`app-release-unsigned.apk`).
- Release exposes **Kaynaklarda Ara**; actual WebView playback remains debug-only and production
  Play is closed. This is a deliberate acceptance limitation, not a success claim.
- `applicationId=com.yourname.app` unchanged; favorites, progress, Room data and TMDb catalogs
  were not migrated.
## Result matrix

| Criterion | Result |
|---|---|
| Single Kaynaklar screen | **PASS** — unified TV/phone screen, four sources |
| Legacy M3U/Archive/WEB preserved | **PASS** — no replacement/deletion |
| Category model and multi-select | **PASS** — add/edit, category filters |
| No technical type selection | **PASS** — name/URL/categories only |
| Automatic technical detection | **PASS** — known profile, extension, content sniff, explicit unknown error |
| Movie-only discovery filter | **PASS** — live discovery; unit A/B/C/D |
| Series-only / video-only discovery | **Model/filter PASS; live discovery NOT RUN** (no adapter/provider) |
| FullHD regression | **PASS** — real video; selector and Back |
| FilmDozu status | **FAIL (playback)** — discovery PASS, playback unsupported |
| M3U/Archive playback regression | **NOT RUN this stage** |
| Debug build | **PASS** |
| Release build | **PASS** (unsigned) |
| Lint | **PASS** — 0 errors, 299 warnings |
| AndroidTest compile | **PASS** |
| Unit tests | **PASS — 822/822** |
| TV/Pixel UI | **PASS** screenshots; TalkBack/remote stress not run |
## Verification evidence

- `docs/evidence/phase5b6-*` (TV unified/legacy/add/filter/discovery/FullHD; phone unified).
- Tests: 822/0 failures; Release APK 8,599,824 B; AndroidTest APK compiled.
## Remaining risks / open

- Unified add of M3U/Archive saves an unanalyzed row; catalogue count/analysis and M3U
  content action are not yet wired into the new screen.
- Real series- and video-only discovery has no provider adapter yet.
- Release WebView playback remains closed; FilmDozu HLS still needs a capable player path.
- `Bağlantıyı Kontrol Et` currently reports the target, not a full provider analysis.
- Old `SourceManagementActivity` still exists for legacy tests; it is not user-navigable.
- M3U/Archive playback, physical remote/TalkBack, QA and PO were not re-run.
- Release APK is unsigned; no production signing/Play deployment.
- Full metadata/compatibility acceptance and Stage 8 remain out of scope.
## Reading

- Pre-5B.6 state: `docs/archive/CURRENT_STATE_PRE_5B6-2026-11-17.md`.
- `docs/VALIDATION_BACKLOG.md`, `docs/PROJECT_STRUCTURE.md`, `docs/archive/INDEX.md`.
