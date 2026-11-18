# Current operational state

Updated: 2026-11-16. Read this compact record first; history is in `docs/archive/`.

## Checkpoint and latest task

- **Stage 7E — home rails, Listem consistency and shared navigation — is implemented and
  uncommitted.** FilmHub V4 presents as **BESWatch**. No commit/push was made.
- **Stop after Stage 7E.** Do not start Stage 8.
- **Install identity is deliberately unchanged:** `applicationId = "com.yourname.app"`.
  `namespace = "com.beswatch.app"`; Kotlin/debug/test/androidTest trees are under
  `app/src/*/java/com/beswatch/app/`.
- Source package rename, launcher assets, TV banner and BESWatch string branding from Stage 7D are
  retained. No new logo was drawn.

## Stage 7E behaviour

- Home now has an independent **Popüler Diziler** rail backed by `TmdbTvRepository.popular(1)`.
  It loads real TMDb CDN posters, has its own loading/error/Retry, opens
  `TmdbSeriesDetailsActivity` from a card and `TmdbSeriesListActivity` from **Tümünü gör**.
- Home preview and full Listem use the same `LibraryList.merge` ordering across Archive favourites,
  TMDb movie favourites and TMDb series favourites. Only favourites are listed; episode progress is
  never turned into a Listem row. Full `ArchiveMyListActivity` and the in-shell embedded Listem use
  the same merge, synthetic keys `tmdb:movie:<id>` / `tmdb:tv:<id>` and TMDb detail routing.
- **Diziler** is now a shared-shell section (`CatalogSection.TMDB_SERIES`), not a separate launch.
  Home, Filmler, Diziler, Keşfet and Listem remain in the same navigation; the left TV rail and phone
  nav remain. Series detail remains cinematic/full-screen; Back returns to the same Diziler grid and
  card. Source-catalogue series remain reachable through Keşfet's type filter, so nothing was removed.
- Exactly one BESWatch wordmark is visible. TV Home shows the content header while the rail is
  collapsed; focusing the rail hides the content header and shows the full rail wordmark. A compact
  two-line **BES Watch** mark is used in the icon-only rail outside Home. Phone keeps the content
  header. No duplicate header remains.

## Verification (actual)

- **771/771 unit tests PASS**, 89 classes; 0 failures/errors/skips. Baseline was 760; 11 regression
  tests were added. Covered: popular-series load/retry/card/all route, series shell navigation and
  Back, Listem merge/order and Archive+movie+series routing, brand visibility, phone responsive
  shell, D-pad traversal and shared-grid re-entry.
- `:app:testDebugUnitTest` and `:app:compileDebugAndroidTestKotlin` **PASS**.
- Normal `:app:assembleDebug` **PASS**: debug APK **11,070,571 bytes**.
- Normal `:app:assembleRelease` **PASS**: unsigned release **8,547,900 bytes**.
  Signed personal `BESWatch.apk`: **8,654,947 bytes**, SHA-256
  `C69788196FB483EB347F5711EB77C71A55C966EC931BB189E01423C0D8D5D2CE`.
  Release package `com.yourname.app`, label `BESWatch`, launchable
  `com.beswatch.app.ui.catalog.CatalogHomeActivity`.
- `:app:lintDebug` **PASS: 0 errors, 194 warnings** (non-blocking).
- Final **release** installed with `adb install -r` on TV `emulator-5554` and Pixel 8a
  `emulator-5556`; both launch and render the new 7E surfaces. `firstInstallTime` remained
  `2026-10-30` (TV) and `2026-11-05` (phone); no uninstall or data clear.
- TV favourites remained 4 Listem cards and phone 1; Home preview and full Listem matched in observed
  order. No episode-progress rows appeared. Room/SharedPreferences were not rewritten by the
  install; only normal runtime metadata can change.
- TV verified: real TMDb popular-series posters, Diziler in the shared rail (collapsed and expanded),
  series detail and Back to the same grid, series **Tümünü gör**, Listem order.
  Pixel verified: content header, Popüler Diziler rail, Diziler shell with bottom nav, Listem.
- Evidence: `docs/evidence/phase7e-tv-home.png`, `phase7e-tv-popular-series.png`,
  `phase7e-tv-diziler.png`, `phase7e-tv-diziler-expanded.png`,
  `phase7e-tv-series-detail.png`, `phase7e-tv-series-back.png`,
  `phase7e-tv-series-all.png`, `phase7e-tv-listem.png`, `phase7e-phone-home.png`,
  `phase7e-phone-popular-series.png`, `phase7e-phone-diziler.png`,
  `phase7e-phone-home-listem.png`, `phase7e-phone-listem.png`.
- APK build path: `BESWatch.apk` (workspace root, debug-certificate-signed personal install);
  unsigned normal release is `app/build/outputs/apk/release/app-release-unsigned.apk`.

## Active restrictions / risks

- `applicationId` remains `com.yourname.app` intentionally. Renaming it would create a separate
  installed app/data area and requires a migration decision.
- `BESWatch.apk` is **debug-certificate-signed**, not a Play/production signing key.
- `usesCleartextTraffic=true` remains OPEN. `fullhdfilmizlesene.now` remains BLOCKED.
- Production provider/resolver registries remain empty; real authorized episode streaming remains
  unavailable. Controlled playback architecture was not changed in 7E.
- Physical remote/TalkBack and independent QA/PO acceptance are **NOT RUN**. Unit and emulator
  evidence are not a substitute for those gates.
- TMDb credentials are not printed; TMDb data is network-backed. `applicationId`, Room v1,
  favourites/progress, Media3/resolver, source management and signing/update identity were not
  migrated or replaced in 7E.

## Reading / maintenance

- `docs/VALIDATION_BACKLOG.md`: open requirements and evidence pointers.
- `docs/PROJECT_STRUCTURE.md`: implemented architecture, packages and data flows.
- History and the pre-7E snapshot: `docs/archive/INDEX.md`.
