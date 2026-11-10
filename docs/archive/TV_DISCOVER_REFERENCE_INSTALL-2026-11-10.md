# User-requested Keşfet reference APK install — 2026-11-10

- User explicitly requested APK installation after the reference redesign. Root built and installed;
  QA/PO remain suspended. All pending source/test/docs edits preserved, no commit or config changes.
- Existing JDK17/process heap2GiB, offline/no-daemon/max-workers2 wrapper `:app:assembleDebug`:
  **PASS in18s**,37tasks(4executed/33up-to-date).
  Log `.gradle/tv-discover-reference-install-20261110-build.log`.
- APK `app/build/outputs/apk/debug/app-debug.apk`, SHA-256:
  `E367983A33063A3A0B27C279A7709EC93E6B774B5C74470FED8C1159BCAE3607`.
- Existing visible Television_720p_API_30 / emulator-5554 online. `adb install -r`: **Success**,
  no uninstall/data clear; existing data retained. Force-stopped only FilmHub, then cold launch
  CatalogHomeActivity: **Status ok**,1682ms, same Activity confirmed resumed.
- Delivered the source-defined `catalog.destination=discover` intent with activity-single-top;
  UIAutomator confirmed `catalogHeading` text **Keşfet**. Evidence
  `.gradle/tv-discover-reference-install-20261110.xml`. Left app/emulator open on Keşfet.
- An earlier launch included an unused destination extra, ignored by the app; actual destination was
  subsequently opened using the verified key above. No source change or data loss.
- This verifies build/install/launch/page opening only. No new functional device matrix, live TMDB
  validation, full-suite/lint, independent QA/PO round or playback check.
