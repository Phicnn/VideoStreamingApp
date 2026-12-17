# AUTHORIZED-PROVIDER-001E-2-DEVICE — Targeted Device Validation Gate

Date: 2026-12-11 · Branch `app/filmhub-new-architecture` · HEAD `3aceff4` (unchanged)
Mode: VALIDATION ONLY — no source/test/doc change by the executor, no Git write, no uninstall,
no `pm clear`, no emulator wipe, no provider/registry change, install only via `adb install -r`.
Local Task Orchestrator: DSH Main Progress (DeepSeek V4.1 Flash, High)
Device Validation executor: **DeepSeek V4.1 Flash, reasoning Max** (delegated DSH session, ~12 min)

## 1. Verdict

**AUTHORIZED-PROVIDER-001E-2 DEVICE VALIDATION PASS — PENDING TECHNICAL DIRECTOR AND OWNER CLOSURE.**

E2-TV-01…08: **8/8 PASS**. Build and install verified, provider records unchanged, 11/11 data hashes
identical, zero fatal exceptions, zero ANRs, zero player-activity starts. Production Anime playback
remains BLOCKED; `PlaybackCandidateProviders.production()` remains `null`.

This gate validates navigation, data integrity and the safe-unavailable fallback. It does **not**
prove renderer termination, transport cancellation, decoder teardown or authorized playback behaviour.

## 2. Accepted independent Code Review

Dedicated Code Review DSH session (`infron/z-ai/glm-5.3:free`, strict read-only): 0 confirmed defects,
0 confirmed authorization bypasses → **APPROVE WITH NON-BLOCKING FINDINGS**. External Technical
Director approved progression to the device gate.

Preserved findings: **APE2-1** presentation window between synchronous invalidation and main-thread
cleanup; **APE2-2** actual Android blocked-read/socket interruption unverified; **APE2-3** potential
re-registration of an evicted scope key (neither proven exploit nor proven safe); **APE2-4** replay
tombstone capacity exhaustion fails closed until process restart; **APE2-5** final candidate
publication not atomic with revocation (downstream boundaries revalidate). APD-1…5, APE1-1…4 and W-1
remain preserved and unchanged. No correction was implemented in this validation package.

## 3. Checkpoint and environment

| Item | Observed |
|---|---|
| Branch / HEAD / worktree | `app/filmhub-new-architecture` / `3aceff4` / 178 entries — identical at start (09:22) and end (09:35) |
| Source stability | `app/src` files modified in the last 12 h: **0** at start and at end |
| Device | `emulator-5554`, AOSP TV on x86, SDK 30, 1280×720, density 213 (existing AVD `Television_720p_API_30`, booted with `-no-snapshot-load -no-boot-anim`; not recreated, not wiped) |
| Package | `com.yourname.app` (`com.beswatch.app` namespace), versionName 1.0, versionCode 1 |

## 4. Build and installation

- `.\gradlew.bat -g .gradle-ci17 --console=plain :app:assembleDebug` → **exit 0**, **31 s**,
  5 executed / 32 up-to-date; no clean, no `--rerun-tasks`.
- APK `app/build/outputs/apk/debug/app-debug.apk`, **13,397,638 B**, SHA-256
  **`3643b6cec49ea223733b4c55888e93c8046e09e59891b982f5bb6e4d4e84671f`**.
- Signing: `CN=Android Debug`, v2, cert SHA-256 `68903065…da1d1c` (unchanged).
- `adb -s emulator-5554 install -r` → **Success** (1.5 s); on-device `base.apk` SHA-256 **identical**
  to the local APK; `firstInstallTime=2026-12-03 09:30:16` **unchanged**; `lastUpdateTime` →
  `2026-12-11 09:25:00` (expected).

## 5. Provider records and data integrity

Actual record counts: Stremio **3**, generic source registry **0**, film source registry **3**
(matching the historical expectation), plus `site_source_registry` = 1 (`site-fullhd`). No
discrepancy to flag.

Baseline (09:24) vs post (post-validation, quiescent): **11/11 identical** — all eight
`shared_prefs` files (`stremio_addons` `af09ed8f…`, `film_source_registry` `0d29f01b…`, etc.), the
database `7e858c40…`, `-wal` `1b5cbbdb…` and `-shm` `0436f47b…`. `no_backup` absent before and after.
The `-shm` modification time advanced while its content hash stayed identical — normal SQLite
re-touch, not user-data mutation.

## 6. E2-TV matrix

| # | Result | Evidence |
|---|---|---|
| E2-TV-01 installation + cold startup | **PASS** | `COLD`, TotalTime **1231 ms**; Home shelves `İzlemeye devam et` / `Keşfet` / `Filmler`; no crash |
| E2-TV-02 Movie navigation | **PASS** | Filmler → poster → `TmdbMovieDetailsActivity` "2 Aile Arasında" (2026, 2s 17dk, TMDB 7.9/10, director, cast); D-pad `Geri`→`Daha fazla`→`Oynat`; BACK restored Filmler and focus |
| E2-TV-03 Series navigation | **PASS** | Diziler → `TmdbSeriesDetailsActivity` "Law & Order: SVU", 1999 · 28 sezon; season tabs S0–S3, episodes S1E1–E3; D-pad into episode rows; BACK restored Diziler |
| E2-TV-04 Anime episode selection | **PASS** | Anime → *Black Clover 2nd Season* → DOWN×3 → **S1E2 · The Door to Hell** → tap ⇒ `Bölüm kaynağı kullanılamıyor.`; same `AnimeDetailsActivity` record; **no player activity** |
| E2-TV-05 back and focus recovery | **PASS** | Screen `51c6f7c9…` and UI-XML `f157bfd5…` byte-identical to the pre-selection capture; focus reported on `catalogGrid`; card present at the same bounds; no player launch |
| E2-TV-06 background/foreground | **PASS** | HOME → 3 s → `am start -W` without force-stop: **HOT 83 ms**, same pid 3175, no crash, no playback, safe state byte-identical (`aa060fa6…`), navigation usable |
| E2-TV-07 restart safety | **PASS** | force-stop → `COLD 1420 ms`; Home hash identical to the first cold start (`f15e261b…`); registry hashes unchanged; `no_backup` unchanged; repeated S1E2 gives the same message and screen hash; no stale playback |
| E2-TV-08 data integrity + stability | **PASS** | 11/11 hashes identical; bounded logcat clean (below) |

## 7. Runtime stability

Logcat interval **09:25:27 → 09:34:06** (~8 m 39 s, 1.34 MB / 4804 lines): `FATAL EXCEPTION` **0**,
`ANR in` **0**, `SQLiteException` **0**, `AtomicFile` **0**, `StremioSecurityException` **0**,
`ArchivePlayerActivity` **0**, `VideoPlayerActivity` **0**, `DirectWebPlayerActivity` **0**. The 345
`AndroidRuntime` lines are D/I VM-startup banners (none at E/F); the single app-referencing E line
(`InputDispatcher … Channel is unrecoverably broken`) was caused by the deliberate `force-stop`
(signal 9), not an application fault.

## 8. NOT RUN (explicitly out of scope)

Real Media3 playback · first rendered frame · buffered-media revocation · paused active-media
revocation · background expiry during authorized playback · decoder/renderer termination · real HTTP
socket interruption · real TLS connection cancellation · measured revocation latency.

No claim is made that the safe-unavailable UI demonstrates renderer termination or transport
cancellation: for S1E2 there is no authorized source at all (pre-playback fallback), and "no player
activity" only means no player Activity started.

## 9. Evidence

`.gradle/ap001e2-device-2026-12-11/` (git-ignored): `EVIDENCE.md`, `build.log`, `install.txt`,
`logcat_full.txt` + `logcat_counts.json`, baseline/post captures and inventories, start-time records,
16 screenshots and 15 UI dumps.

Final emulator state: running, application on `CatalogHomeActivity` (Home).
