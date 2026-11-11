# User-requested Series rail-fix APK install — 2026-11-10

- User requested APK installation after the Diziler rail-focus fix. Root reused existing JDK17/
  SDK/process heap2GiB and wrapper offline/no-daemon/max-workers2 for `:app:assembleDebug`.
- Build **PASS in15s**,37tasks(4executed/33up-to-date); log
  `.gradle/tv-series-rail-install-20261110-build.log`.
- APK `app/build/outputs/apk/debug/app-debug.apk`, SHA-256:
  `0A30969BF6507D0D32F9FF0FFB9EA25A9CB20E946A687353B48F95690CD444C1`.
- Existing visible Television_720p_API_30 / emulator-5554 was online. `adb install -r`: **Success**;
  existing user data preserved. Only FilmHub was force-stopped/reopened.
- CatalogHomeActivity cold launch **Status ok**,1532ms; dumpsys confirmed the same Activity resumed.
  TV emulator/app left open. Phone remained closed.
- Build/install/launch only: no functional Series Enter/Right recheck, live-provider/TMDB test,
  extra unit/lint run or independent QA/PO. No project config change or commit.
