# Current operational state

Updated: 2026-10-30. Start here; consult detailed history only for the affected task.

## Latest user direction

- Tester/PO work and new APK generation are PAUSED again until explicitly resumed by the user. Do not restart them from historical approvals.
- Development continues only for the requested increment; meaningful changes still use enabled workflow gates. Record pending checks while QA is paused.
- Current request: commit the completed application, test and guidance changes locally. No new agents, tests, builds or device actions; no push.
- Old `.opencode/agents/` deletions were intentional user changes; do not restore them.

## Latest verified checkpoint

- Local baseline commit `20110e6`; subsequent Archive source access, search, player, tests and guidance changes are included in the checkpoint commit containing this record. Existing user agent settings and intentional OpenCode agent deletions are preserved.
- Independent QA003: compilation PASS, 40/40 tests PASS, lint 0 errors / 38 warnings.
- QA005: executed API30 TV and API35 phone/tablet-width catalogue, source, search, native video, FIT/ZOOM, rotation and offline catalogue Retry checks PASS.
- QA006: remote seek 00:12→00:27→00:22 and actual offline media-fetch failure→Retry→video recovery PASS. AudioTrack/44.1kHz speaker-route telemetry observed; human-audible sound and physical hardware NOT VERIFIED.
- QA004 focus report was a measurement timing confound: UIAutomator outlasted the 5-second control timeout. Developer and fresh QA005 reproduced working remote controls; no focus patch was made.
- Latest APK: `app/build/outputs/apk/debug/app-debug.apk`; SHA256 `278758F1A29892E3CA538E28B3D2D153251A5188C508B34BDBB9A2BF2975C666`. Reuse only if artifact/source identity is unchanged and use is authorized.
- Last PO full-product verdict was BLOCKED before QA006. No final PO reassessment after QA006 occurred; do not invent approval.
- Last QA006 TV test emulator was not closed before interruption. Its process/device state has not been rechecked. Cleanup remains recorded; do not start new device work while paused.

## Known environment (reuse, verify only what may have changed)

- Wrapper8.2.1, AGP8.2.2, Kotlin1.9.22, minSdk24, compile/target34; single `:app`, XML/ViewBinding/Media3. No upgrades requested.
- JDK17: `C:/Program Files/Microsoft/jdk-17.0.9.8-hotspot`.
- Build SDK: `C:/Users/berkay.kivrak/AppData/Local/Android/Sdk` (existing local.properties).
- AVD system images are under `C:/Program Files (x86)/Android/android-sdk`; emulator process SDK root differs from build SDK. Use process-only environment variables, not config edits.
- SDK/Gradle cache may require scoped host access under the configured approval policy. Sandbox failures are not application failures. Do not repeat known-failing sandbox attempts or weaken permissions globally.
- Existing AVDs: `Television_720p_API_30`, `Pixel_8a_API_35`. Prefer read-only test instances; verify ownership before cleanup.
- Known tasks: `:app:compileDebugKotlin`, `:app:testDebugUnitTest`, `:app:lintDebug`, `:app:assembleDebug` (last task requires current APK authorization). Rediscover only when build setup changes.

## Evidence and next work

- Detailed criteria/history: `docs/VALIDATION_BACKLOG.md`; architecture/manual flows: `docs/PROJECT_STRUCTURE.md`.
- Local ignored reports: `.gradle/resumed-qa003-evidence/report.md`, `.gradle/runtime-qa005-evidence/report.md`, `.gradle/runtime-qa006-evidence/report.md`. A fresh clone may not contain them; absence is not fresh PASS evidence.
- When validation is resumed: reuse unchanged-source evidence; cover only missing or affected criteria; obtain final PO review after evidence is ready. Retain physical/audio/exhaustive-negative-case limits.
- Update this compact record after a meaningful change. Append only the result/delta to the historical backlog; avoid duplicating full reports.
