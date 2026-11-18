# Current operational state

Updated: 2026-11-16. Read this compact record first; history is in `docs/archive/`.

## Checkpoint and latest task

- **Stage 7D BESWatch branding is implemented and uncommitted.** FilmHub V4 now presents as
  **BESWatch** on Android TV and Pixel 8a. No commit/push was made.
- **Install identity is deliberately unchanged:** `applicationId = "com.yourname.app"`.
  This preserves the installed app, `firstInstallTime`, `/data/user/0/com.yourname.app` and all
  update/data behavior. The visible product is BESWatch; the technical install package is not.
- **Namespace and source package are new:** `namespace = "com.beswatch.app"`; Kotlin/debug/test/
  androidTest trees live under `app/src/*/java/com/beswatch/app/`. Old source/package refs are 0.
- Manifest/application label and all visible home/source-management brand strings are BESWatch.
- Launcher assets built from the supplied 512×512 logo:
  - navy adaptive background + transparent B/Play foreground (`ic_launcher_foreground`);
  - monochrome B/Play mask for small/themed icons;
  - legacy square/round PNGs at mdpi–xxxhdpi;
  - 640×360 (16:9) TV banner with BESWatch wordmark.
  The supplied logo design is unchanged; no replacement logo was drawn.
- `:app:lintDebug` is **PASS: 0 errors, 192 warnings**. The prior 13 lint errors were fixed
  (SuspiciousIndentation, AppCompat custom view, Media3 opt-in, app:tint). Warnings remain non-blocking.
- `BESWatch.apk` at the workspace root is the installable release APK signed with the local Android
  debug certificate (not a Play/production signing key). The unsigned normal release is
  `app/build/outputs/apk/release/app-release-unsigned.apk`.

## Verification (actual)

- **760/760 unit tests PASS**, 88 classes; no failures/errors/skips. Previous 760 tests preserved.
- Normal `:app:assembleDebug` and `:app:assembleRelease` PASS.
  - Release unsigned: **8,537,008 bytes**; signed personal `BESWatch.apk`: **8,646,755 bytes**.
  - Debug APK: **10,657,021 bytes**.
  - AndroidTest sources compile (`:app:compileDebugAndroidTestKotlin` PASS).
- Release APK: package `com.yourname.app`, label `BESWatch`, launchable activity
  `com.beswatch.app.ui.catalog.CatalogHomeActivity`; debug harness **absent** from release and
  `am start ...ControlledPlaybackActivity` fails with component-not-found on the installed release.
- TV launcher: BESWatch banner + BESWatch label visible in the leanback Favorite Apps row.
- Pixel 8a launcher: BESWatch adaptive B/Play icon and BESWatch label visible.
- TV/phone Home now shows the BESWatch wordmark (BES white, Watch turquoise); source management,
  Listem, series list/detail, season/episode, Movies and controlled Media3 playback were checked.
- **Data protection:** install was always `adb install -r`; no uninstall or data clear.
  Before/after `run-as` comparison found Room DB and all SharedPreferences byte-identical
  (TV 7 rows, phone 2 rows, 0 `tmdb:tv:` rows; Archive/TMDb favourites intact). After the release
  update, DB/SharedPreferences remained byte-identical. Only runtime profile/playability metadata
  changed, not user history. `firstInstallTime` and `dataDir` were preserved on both devices.
- Evidence: `docs/evidence/phase7d-*` (TV/phone launchers, TV banner, icons, home, screens, playback).

## Active restrictions / risks

- **Stop after Stage 7D.** Do not start Stage 8, add a real provider, change playback architecture,
  migrate Room, publish to Play, commit or push.
- `applicationId` remains `com.yourname.app` intentionally. Do not rename it without a data-migration
  decision; it would create a separate installed app/data area.
- `BESWatch.apk` is debug-certificate-signed for personal installation (same signature as the
  pre-existing debug install). It is not a production-signed release.
- `usesCleartextTraffic=true` remains OPEN. `fullhdfilmizlesene.now` remains BLOCKED.
- Internal compatibility identifiers remain intentionally: M3U attribute keys `filmhub-*`, resource
  names such as `filmhub_tv_brand`, and the legacy applicationId. They are not visible product brand.
- Physical remote/TalkBack, real authorized episode provider/media and independent QA/PO acceptance
  remain NOT RUN.

## Reading / maintenance

- `docs/VALIDATION_BACKLOG.md`: open requirements/evidence pointers.
- `docs/PROJECT_STRUCTURE.md`: implemented architecture and package/branding layout.
- History: `docs/archive/CURRENT_STATE_PRE_7D-2026-11-16.md`.
