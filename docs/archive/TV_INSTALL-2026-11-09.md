# Latest TV APK installation — 2026-11-09

User explicitly requested opening the TV emulator and installing the latest APK. This superseded
the APK/device suspension for this build/install/open task only; QA/PO stayed suspended.

- Current uncommitted grid tree over c818749; no source edits during installation.
- Build: existing wrapper `--offline --no-daemon --max-workers=2 -Dorg.gradle.jvmargs=-Xmx2048m
  --console=plain :app:assembleDebug`, process-only known JDK17/AppData SDK settings.
- BUILD SUCCESSFUL21s;37tasks (4executed,33up-to-date).
  Log `.gradle/tv-latest-install-build.log`.
- APK `app/build/outputs/apk/debug/app-debug.apk`, SHA256
  `B1914CEFC83F195645E5F6CF5440BA6E13D7CD07C3E848BAA289543CAE30BA6C`.
- Opened Television_720p_API_30 with visible window and `-no-snapshot-save`; system image uses
  process-only old ProgramFiles SDK path. No AVD wipe, app-data clear, key deletion or SDK edits.
- `emulator-5554`, API30 TV; boot_completed=1. ADB `install -r` returned Success, preserving app data.
- `am start -W -n com.yourname.app/.ui.catalog.CatalogHomeActivity` returned Status:ok/COLD,
  TotalTime2907ms. This proves launch completion, not UI performance or functional acceptance.
- Emulator/app intentionally left open for user testing. No new independent QA/PO, remote navigation
  matrix, grid screenshots, live TMDB credential validation, commit or push.

Any normal provider loading caused by opening the app is part of the requested launch; no separate
provider/authentication measurement was run. Previous targeted fixture evidence remains scoped as recorded.
