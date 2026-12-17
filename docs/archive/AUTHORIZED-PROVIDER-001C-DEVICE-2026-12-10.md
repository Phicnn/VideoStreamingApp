# AUTHORIZED-PROVIDER-001C-DEVICE — Targeted Device Smoke Validation

Date: 2026-12-10 · Branch `app/filmhub-new-architecture` · HEAD `3aceff4` (unchanged)
Mode: VALIDATION ONLY — no production or test source change, no provider/consent change, no build
variant change beyond `assembleDebug`, no ADB data operation beyond `install -r` and app lifecycle.
Owner: Berkay · External Technical Director: ChatGPT · Local Task Orchestrator and device runner:
this DSH session (DeepSeek V4.1 Flash route). Senior Developer not invoked.

## 1. Verdict

**AUTHORIZED-PROVIDER-001C DEVICE SMOKE PASS — PRODUCTION PLAYBACK STILL BLOCKED.**

Application startup, navigation, restart and data integrity are verified on the existing TV emulator.
Unauthorized Anime playback remains blocked with the established safe-unavailable message and no
player launch. Two DEVICE-05 internal assertions (absence of discovery traffic, absence of a global
host grant) are **NOT VERIFIED**: they are in-process states that this validation harness cannot
observe reliably.

## 2. Preflight

| Item | Observed |
|---|---|
| Branch / HEAD | `app/filmhub-new-architecture` / `3aceff4`, 165 pre-existing dirty entries preserved |
| Emulator | `emulator-5554`, AOSP TV on x86, API 30, 1280×720, density 213 |
| Application ID | `com.yourname.app`, versionName `1.0` |
| Installed before | firstInstallTime `2026-12-03 09:30:16`, lastUpdateTime `2026-12-10 11:45:14`, signature `7b915f8d` v2 |
| Provider registry baseline | `stremio_addons.xml` md5 `af09ed8f…` (1 add-on record), `source_registry.xml` `3191877e…`, `film_source_registry.xml` `0d29f01b…`, `site_source_registry.xml` `0fedc11d…` |
| Authorization store baseline | `no_backup/` **absent** (no persisted consent/authorization state) |
| Database baseline | main `7e858c40…`, WAL `1b5cbbdb…`, SHM `0436f47b…` captured quiescent after `am force-stop` + 2 s |

## 3. Build and installation

- Command: `.\gradlew.bat -g .gradle-ci17 --console=plain :app:assembleDebug`
- Result: **BUILD SUCCESSFUL**, exit **0**, 1 min (37 tasks, 5 executed).
- APK: `app/build/outputs/apk/debug/app-debug.apk`, **13,397,638 B**, SHA-256
  **`F5500BC1B56969839742CC00C1D1D869B7EFE4ACA57EEF131CD8A685692A0C88`** (15:09:41).
- Install: `adb install -r` → **Success**. Signature unchanged (`7b915f8d` v2), versionName `1.0`,
  `firstInstallTime` unchanged, `lastUpdateTime` → `2026-12-10 15:09:57`. No uninstall, no data clear.

## 4. DEVICE-01…10

| Case | Result | Evidence |
|---|---|---|
| DEVICE-01 Startup | **PASS** | Cold `am start -W` → `Status: ok`, `LaunchState: COLD`, TotalTime 2684 ms; `CatalogHomeActivity` resumed; Home shelves rendered (`İzlemeye devam et`, `Keşfet`, `Filmler`); no FATAL/ANR. |
| DEVICE-02 Film navigation | **PASS** | D-pad rail navigation opened `Filmler` (genres `Tüm Türler`, `Aksiyon`, `Gerilim`, `Gizem`); RIGHT moved focus to `Aksiyon`; BACK restored Home. |
| DEVICE-03 Series navigation | **PASS** | `Diziler` section rendered (genre chips); RIGHT focused `Tüm Türler`; BACK restored Home. A Series details surface (Law & Order: SVU) also rendered correctly with `Oynat` focused during navigation. |
| DEVICE-04 Anime navigation | **PASS** | `Anime` catalog rendered (`Tür seç`, genre chips, posters incl. `Black Clover 2nd Season`); opening the poster reached `AnimeDetailsActivity` with title, metadata, synopsis and episode list. |
| DEVICE-05 Unauthorized playback blocked | **PASS (observable) / NOT VERIFIED (internal)** | Selecting non-first episode **S1E2 · The Door to Hell** produced `Bölüm kaynağı kullanılamıyor.` and stayed in `AnimeDetailsActivity`; 0 player-activity starts, 0 FATAL, 0 ANR, 0 `StremioSecurityException`. **NOT VERIFIED:** that the app issued zero discovery requests and created no global Anime host grant — both are in-process states with no device-observable surface. No provider configuration, consent or media was added. |
| DEVICE-06 Back navigation | **PASS** | BACK from details restored the Anime catalog with its genre chips and posters; focus remained on the `Tüm Türler` chip. |
| DEVICE-07 Restart | **PASS** | `am force-stop` + cold `am start` → `Status: ok`, COLD, TotalTime 1293 ms, Home rendered; add-on and film-source registry hashes unchanged; `no_backup/` still absent; re-selecting S1E2 again produced `Bölüm kaynağı kullanılamıyor.` with 0 player starts. This does **not** claim full repository persistence contracts; no production authorization path exists. |
| DEVICE-08 Data integrity | **PASS** | After quiescent capture: `stremio_addons.xml`, `source_registry.xml`, `film_source_registry.xml`, `site_source_registry.xml` md5 **identical**; database main/WAL/SHM md5 **identical**; `submitted_url_history.xml`, `source_health.xml`, `AwOriginVisitLoggerPrefs.xml` unchanged; `firstInstallTime` unchanged. Only the SHM file's modification time advanced while the app ran; its content hash is unchanged. |
| DEVICE-09 Runtime stability | **PASS** | 197-line logcat scan: **0** `FATAL EXCEPTION`, **0** `ANR in`, **0** authorization/repository errors, **0** persistence errors, **0** security exceptions; no player start recorded. |
| DEVICE-10 Final state | **PASS** | Emulator left running, `CatalogHomeActivity` resumed on Home. |

Observations outside the pass scope: one BACK at the end of an earlier navigation step exited to the
TV launcher (normal app exit, no crash); the app was relaunched and validation continued. During one
navigation attempt the poster tap landed before the catalog finished loading, so the step was
repeated after the grid rendered — no defect claimed.

## 5. Evidence artifacts

Screenshots, UI dumps and the final logcat are stored under the Git-ignored
`.gradle/ap001c-device-2026-12-10/` directory (home, films, series, anime, details, episode result,
back, restart result, final state). They are device evidence for this report, not source changes.

## 6. Restrictions honoured

No production/test source change (0 files), no Git operation, no provider/consent change, no
dependency upgrade, no Room migration, no UI change, no global Anime grant, no media discovery, no
DRM/embed bypass, no full suite/lint/Release, no automatic correction loop, and AUTHORIZED-PROVIDER-001D
was not started.

## 7. Residual limitations

- Process-local snapshot determinism, unpruned process-local invalidation/deadline maps and the
  persistence durability edge case remain as reported by the 001C implementation package.
- SEC-01, SEC-06…SEC-13 and SEC-15 remain open; device smoke does not close any of them.
- Discovery-traffic and global-grant absence are NOT VERIFIED at device level.
- No authorized media, no reference provider, no third-party Anime playback was exercised.
  STREMIO-005B and ANIME-PLAYBACK-001B remain **BLOCKED**.
