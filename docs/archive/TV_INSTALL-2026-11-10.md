# User-requested TV emulator and latest debug install — 2026-11-10

- User explicitly requested emulator open and a new APK installation, superseding the earlier
  no-new-APK restriction for this operation. Tester/QA and PO remain suspended.
- Source HEAD `74e4300`; the pending test/documentation cleanup is preserved and uncommitted.
- Ran existing wrapper with process-only JDK 17, heap 2 GiB, offline/no-daemon/max-workers2:
  `:app:assembleDebug` **PASS in 12 s**, 37 tasks (1 executed, 36 up-to-date).
  Log `.gradle/tv-install-20261110-build.log`. No dependency/SDK/project configuration changes.
- APK `app/build/outputs/apk/debug/app-debug.apk`, SHA-256:
  `E0B3925D9F4FA64A46E251C051FEA864C40E7BD0D31BAADA7CFE985B1E33D18E`.
- Started visible `Television_720p_API_30`, serial `emulator-5554`, without loading/saving snapshots.
  Existing userdata preserved; process-only SDK root selects the existing API 30 TV system image.
  Logs `.gradle/tv-install-20261110-emulator{,-error}.log`.
- Device reported boot complete; UTC date `Tue Nov 10 07:02:07 UTC 2026`.
- `adb -s emulator-5554 install -r ...app-debug.apk`: **Success**, no uninstall/data clear.
- `am start -W -n com.yourname.app/.ui.catalog.CatalogHomeActivity`: **Status ok**, COLD,
  TotalTime 4481 ms. `dumpsys activity activities` confirms the same resumed Activity.
- Visible window title `Android Emulator - Television_720p_API_30:5554`; emulator left open for user.
- This proves build/install/launch only. No functional device matrix, playback/TMDB validation,
  independent QA/PO round or new commit was performed.
