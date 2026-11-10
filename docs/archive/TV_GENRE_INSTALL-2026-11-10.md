# User-requested genre/poster UI APK install — 2026-11-10

- User requested a new APK after the approved genre/poster implementation. Root performed routine
  build/install/launch; Analyst, Tester/QA and PO remain suspended. Pending source/tests/docs preserved.
- Existing wrapper/JDK 17/2 GiB process settings, offline/no-daemon/max-workers2:
  `:app:assembleDebug` **PASS in 20 s**, 37 tasks (4 executed/33 up-to-date).
  Log `.gradle/tv-genre-install-20261110-build.log`. No configuration/dependency changes.
- APK `app/build/outputs/apk/debug/app-debug.apk`, SHA-256:
  `29A95034D6FF64718C7EDECCE1AD601D5C09C9B2E8C8CBF0A82E9B2F0C6B2A37`.
- Existing visible `Television_720p_API_30`, `emulator-5554`, was already online.
- `adb -s emulator-5554 install -r ...app-debug.apk`: **Success**, existing data retained.
- Force-stopped only FilmHub, then `am start -W -n com.yourname.app/.ui.catalog.CatalogHomeActivity`:
  **Status ok**, COLD, TotalTime 1334 ms. `dumpsys` confirmed that Activity resumed.
- Emulator/app left open for user. No clear-data/uninstall, provider/TMDB sample, functional device
  matrix, extra unit/lint run, independent QA/PO verdict or commit.
