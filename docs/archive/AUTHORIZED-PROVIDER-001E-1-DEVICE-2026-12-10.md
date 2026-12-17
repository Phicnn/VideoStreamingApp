# AUTHORIZED-PROVIDER-001E-1-DEVICE — Targeted Device Smoke Validation

Date: 2026-12-10 · Branch `app/filmhub-new-architecture` · HEAD `3aceff4` (unchanged)
Mode: VALIDATION ONLY — no source/test change, no Git write, no provider/consent change, no uninstall,
no `pm clear`, no emulator wipe, only `adb install -r`.
Owner: Berkay · External Technical Director: ChatGPT · Local Task Orchestrator: DSH Main Progress
(DeepSeek V4.1 Flash, High) · Device Validation executor: **DeepSeek V4.1 Flash, reasoning Max**
(delegated DSH subagent, 17:04–17:14 local).

## 1. Verdict

**SCOPED DISCOVERY & TRANSPORT PASS — PRODUCTION PLAYBACK STILL BLOCKED.**

All ten executed device cases PASS; DEVICE-08 is NOT RUN by definition. No regression, no crash, no
ANR, no security exception and no data change were observed. This validates application stability and
observable fail-closed behaviour only — it does not establish DNS pinning, TLS handshake behaviour,
connection pooling safety or authorized media transport.

## 2. Independent Code Review (recorded)

Dedicated Code Review DSH session (`infron/z-ai/glm-5.3:free`, strict read-only) reviewed the package
at HEAD `3aceff4` / worktree 172 entries: 0 defects, 0 security bypasses, 0 blocking findings →
**APPROVE WITH NON-BLOCKING FINDINGS**. Findings preserved: **APE1-1** unclassified non-`X-` credential
headers (001E-3), **APE1-2** Media3 HLS sub-role provenance unavailable (scoped HLS stays fail-closed),
**APE1-3** initial TCP may precede peer validation (SEC-09 PARTIAL), **APE1-4** generic rejection
diagnostics (maintenance), **W-1** Senior Developer documentation-ownership violation (corrected by the
orchestrator). The reviewer did not have the exact pre-change fixture baseline — preserved limitation.

## 3. Device and preflight

| Item | Observed |
|---|---|
| Device | `emulator-5554`, AOSP TV on x86, API 30, 1280×720, density 213 |
| Application | `com.yourname.app`, versionName 1.0, versionCode 1, targetSdk 34 |
| Signature | v2 `[7b915f8d]` unchanged |
| Install before | `firstInstallTime=2026-12-03 09:30:16`, `lastUpdateTime=2026-12-10 15:40:48` |
| Worktree | HEAD `3aceff4`, 172 porcelain entries, preserved before and after |

**Availability note:** no emulator was attached at session start. The existing AVD
`Television_720p_API_30` was booted with `-no-snapshot-load -no-boot-anim` — not recreated, not wiped,
userdata preserved (`sys.boot_completed=1`). This is the only operational deviation and it preserved
DATA-SAFETY-001.

## 4. Build and installation

- Command: `.\gradlew.bat -g .gradle-ci17 --console=plain :app:assembleDebug`
- Duration **41.5 s**, exit **0**, `BUILD SUCCESSFUL`, 4 executed / 33 up-to-date.
- APK `app/build/outputs/apk/debug/app-debug.apk`, **13,397,638 B**, SHA-256
  **`A1126943C1C5F7EDFE9376D7BE0E3088A5186CF84CE221A22148720294590BF3`**.
- Install: `adb install -r` → **Success**, 1.3 s. On-device `base.apk` hash and size identical.
- After: `firstInstallTime` preserved, `lastUpdateTime=2026-12-10 17:07:25`, signature unchanged.

## 5. DEVICE-01…10

| Case | Result | Evidence |
|---|---|---|
| 01 cold startup | PASS | COLD, TotalTime **1137 ms**, rail + `İzlemeye devam et` / `Keşfet` / `Filmler` shelves rendered, process alive |
| 02 Film | PASS | 10 genre chips, D-pad focus recorded (`Ana Sayfa`→`Tüm Türler`), BACK restored Home |
| 03 Series | PASS | 8 chips, focus chip→poster; `TmdbSeriesDetailsActivity` opened; BACK restored the same poster focus |
| 04 Anime | PASS | 12 posters rendered; Black Clover 2nd Season → `AnimeDetailsActivity` with title, `Bölümler`, S1E1 |
| 05 production fail-closed (S1E2) | PASS | `Bölüm kaynağı kullanılamıyor.`; still `AnimeDetailsActivity`; **0** player starts; **0** crashes; detail screen usable |
| 06 back / focus recovery | PASS | Anime catalog **byte-identical** (screenshot and UI-XML hashes) to entry state; focused node reported as the `GridView` container — container-level focus, not a specific poster |
| 07 restart | PASS | COLD TotalTime **1395 ms**, Home byte-identical to 01, registry hash unchanged, `no_backup` absent, S1E2 result byte-identical to 05 |
| 08 authorized playback | **NOT RUN** | no approved reference provider/media; production authorization not enabled |
| 09 data integrity + diagnostics | PASS | 11/11 file hashes identical; see §6 |
| 10 final state | PASS | COLD TotalTime **1127 ms**, `CatalogHomeActivity` resumed, emulator left running |

Observations, not failures: container-level grid focus after BACK from details (still a reported
focused node); after the Film case the rail indicator stayed on `Listem` while `Ana Sayfa` was
selected (cosmetic focus hint, navigation behaved correctly).

## 6. DATA-SAFETY-001 and diagnostics

Quiescent capture before install (17:07:13) and after validation (17:13:35): **all 11 files
byte-identical**, including `stremio_addons.xml` `af09ed8f…`, `source_registry.xml` `3191877e…`,
`film_source_registry.xml` `0d29f01b…`, `site_source_registry.xml` `0fedc11d…`, database
`7e858c40…`, `-wal` `1b5cbbdb…`, `-shm` `0436f47b…`; `no_backup` absent in both captures.

Logcat (`adb logcat -d`, 14,266 lines covering the session): `FATAL EXCEPTION` **0**, `ANR in` **0**,
`SQLiteException` **0**, `AtomicFile` **0**, `StremioSecurityException` **0**, `ArchivePlayerActivity`
**0**, `VideoPlayerActivity` **0**, `DirectWebPlayerActivity` **0**, player `START` **0**, crash buffer
empty. Only `CatalogHomeActivity` ×2, `TmdbSeriesDetailsActivity` ×1 and `AnimeDetailsActivity` ×2 were
started.

## 7. What this validation does not establish

Actual DNS pinning, pre-connection address enforcement, real TLS handshake behaviour, Android
connection-pooling safety, authorized scoped media transport, real discovery provenance end-to-end,
HLS sub-resource role enforcement and active playback revocation. Device-internal state (discovery
counters, global grant state) remains **NOT VERIFIED**; SEC-09 and SEC-13 stay PARTIAL and no security
finding is closed by the absence of device errors.

## 8. Evidence

`.gradle/ap001e1-device-2026-12-10/` (git-ignored): `EVIDENCE.md`, baseline and post captures,
package dumps, 72 files of screenshots, UI dumps and raw captures.
