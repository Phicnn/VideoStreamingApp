# AUTHORIZED-PROVIDER-001E-3-DEVICE — Targeted Device Validation Gate

Date: 2026-12-11 · Branch `app/filmhub-new-architecture` · HEAD `3aceff4` (unchanged)
Mode: VALIDATION ONLY — no source/test/doc change by the executor, no Git write, no uninstall,
no `pm clear`, no emulator wipe, no credential provisioning, no provider/registry change; only
`assembleDebug` and `adb install -r`.
Local Task Orchestrator: DSH Main Progress (DeepSeek V4.1 Flash, High)
Device Validation executor: **DeepSeek V4.1 Flash, reasoning Max** (delegated DSH session; requested
variant Max, runtime variant not independently verifiable)

## 1. Verdict

**AUTHORIZED-PROVIDER-001E-3 DEVICE VALIDATION PASS — PENDING TECHNICAL DIRECTOR AND OWNER CLOSURE.**

E3-TV-01…05: **5/5 PASS**. Installation and startup verified, Movie/Series navigation intact, Anime
S1E2 still fails safe with no player activity, catalog viewport byte-identical after back, and user
data unchanged. Production Anime playback remains **BLOCKED**; `production()` remains `null`.

The gate covers navigation, data integrity and the safe-unavailable fallback. It does **not** exercise
credential transmission, provider authentication, playback or cancellation.

## 2. Accepted quality evidence (preserved exactly)

| Stage | Result |
|---|---|
| Main Developer (Kimi) | **187/187** — but the modified `AnimePlaybackSelectionTest` was omitted from its run (process observation **P-1**) |
| Independent QA round 1 | **201/202** — one fixture clock-domain failure in the omitted class |
| Recovery Developer correction | **202/202** after a narrow clock seam + fixture fix |
| Independent QA round 2 (fresh) | **202/202**, zero failures/errors/skips |
| Independent Code Review (GLM 5.3, strict read-only) | **APPROVE WITH NON-BLOCKING FINDINGS** — 0 blocking findings, 0 confirmed bypasses, 0 credential-confidentiality defects |

Round 1 is **not** described as successful; the accepted independent result is round 2.

## 3. Checkpoint and environment

| Item | Observed |
|---|---|
| Branch / HEAD / worktree | `app/filmhub-new-architecture` / `3aceff4` / 183 entries, unchanged before and after |
| Source stability | newest `app/src` change 10:17:01; **0** files modified after the 10:20 gate |
| Device | `emulator-5554`, AVD `Television_720p_API_30`, AOSP TV on x86, SDK 30, 1280×720, density 213 (already running; nothing booted, wiped or recreated) |
| Application | `com.yourname.app` 1.0 (1), minSdk 24, targetSdk 34, namespace `com.beswatch.app` |

## 4. Build and installation

- `.\gradlew.bat -g .gradle-ci17 --console=plain :app:assembleDebug` → **exit 0**, **13 s**
  (4 executed / 33 up-to-date; no clean, no `--rerun-tasks`).
- APK `app/build/outputs/apk/debug/app-debug.apk`, **13,397,638 B**, SHA-256
  **`bec5d08e4b6d147bfb62ea64d292542de19a6878b83f724cf907b5dec4082275`** — measured independently;
  the previous 001E-2 artifact hash was not assumed.
- Signing: v2 only, `CN=Android Debug`, cert SHA-256 `68903065…da1d1c` (RSA 2048) — the key the
  installed app trusts.
- `adb -s emulator-5554 install -r` → **Success**; on-device `base.apk` SHA-256 identical to the local
  APK; `signatures:[7b915f8d]` preserved; `firstInstallTime=2026-12-03 09:30:16` **unchanged**;
  `lastUpdateTime` → `2026-12-11 10:44:16` (expected).

## 5. User-data integrity

Baseline (10:43, quiescent, app force-stopped) vs post-validation (10:50, quiescent): **11/11 MD5
identical** — database, `-wal`, `-shm` and eight `shared_prefs` files. The `-shm` modification time
advanced while its content hash stayed identical (normal mmap touch, not data loss). No `no_backup`
directory.

Registry records parsed from pulled XML: **Stremio 3** (three add-ons incl. `community.anime.kitsu`),
**generic 0**, **film 3** (tmdb 157336 / 1368337 / 1153576), **site 1** (`site-fullhd`) — all expected
and unchanged.

## 6. E3-TV matrix

| # | Result | Evidence |
|---|---|---|
| E3-TV-01 installation + cold startup | **PASS** | `LaunchState: COLD`, TotalTime **2056 ms**; Home shelves `İzlemeye devam et` / `Keşfet` / `Filmler`; 8 clickable rail items; identity `CatalogHomeActivity`; no crash, no player launch |
| E3-TV-02 legacy Movie + Series | **PASS** | `TmdbMovieDetailsActivity` ("Odyssey", 2026, 2s 53dk, TMDB 8.0/10, director/cast); D-pad `Back`→`Daha fazla`→`Kaynakları Yönet`; BACK → Filmler. `TmdbSeriesDetailsActivity` ("Stranger Things", 2016 · 5 sezon · TMDb 8.5, S1–S4 rail, S1E1–E3 rows); D-pad reached season rail then the episode row; BACK → Diziler. No playback |
| E3-TV-03 Anime episode selection | **PASS** | Anime → Black Clover 2nd Season → `AnimeDetailsActivity`; DOWN×3 scrolled S1E2 into view; tap → availability text changed to **`Bölüm kaynağı kullanılamıyor.`**; same activity, same pid; **no player activity**, no credentials created |
| E3-TV-04 back / focus / viewport | **PASS** | BACK → Anime catalog; UI-XML hash `f157bfd5…`, normalised UI hash `caaf4ee6…` and screenshot `51c6f7c9…` all **byte-identical** to the pre-selection capture; card present (`selected=false`), sole focused node `catalogGrid` identical; no player; navigation to Home restored |
| E3-TV-05 data integrity + stability | **PASS** | force-stop at 10:50:00, re-capture at 10:50:12 → **0 differing files**; logcat window clean (below) |

## 7. Bounded runtime observation

Window **10:44:32.530 → 10:50:22.304 (+03:00), 349.8 s, 2,214 lines**: `FATAL EXCEPTION` **0**,
`ANR in` **0**, `SQLiteException`/`AtomicFile` **0/0**, `StremioSecurityException` **0**,
`ArchivePlayerActivity` / `VideoPlayerActivity` / `DirectWebPlayerActivity` **0 occurrences and 0
starts**. Only Home, Movie detail, Series detail and Anime detail activities were started.

Observed non-blocking notes: catalog navigation performs read-only catalog/meta listing against the
already-configured add-ons and TMDB (`beswatch://anime-catalog/…` deep link); every registry remained
byte-identical. The two documentation files with a 10:42 mtime were written by the owning orchestrator
before the first device command and are outside the `app/src` gate.

## 8. NOT RUN (credential runtime limitations)

Actual provider authentication · end-to-end discovery credential delivery · actual custom
authentication header transmission · actual same-origin credential attachment · actual cross-origin
credential stripping · actual redirect credential behaviour · credential removal during a live
revocation event · real Media3 playback · first rendered frame · actual socket or TLS cancellation ·
actual renderer termination · measured revocation latency.

The observed UI — including `Bölüm kaynağı kullanılamıyor.` — does **not** prove credential
transmission or stripping. No debug-only credential authorization, artificial ownership, network
bypass or secret-bearing diagnostics was added.

## 9. Findings preserved

- **APE1-1:** CLOSED within the 001E-3 scoped credential contract only — not extended to unscoped
  legacy traffic.
- **APE3-1 (OPEN, non-blocking, low severity):** provider metadata may replace owner protocol header
  values (User-Agent, Referer, Accept-family). Not a proven credential leak; tracked for the Transport
  Security Final Gate together with potentially sensitive URL information in protocol headers and
  trusted-owner precedence.
- **P-1:** the Main Developer's omission of the modified test is preserved as a process observation;
  the recovery correction and fresh 202/202 result are accepted and not reopened.
- APD-1…5, APE1-2…4, APE2-1…5 and W-1 preserved; APE2-3 deferred to the Transport Security Final Gate.

## 10. Cumulative SEC classification

CLOSED within accepted scope: SEC-01, 02, 03, 04, 05, 08, 10, 12, 14.
PARTIAL: SEC-06, 07, 09, 11, 13, 15.
SEC-07 production-facing provider composition and credential provisioning remain unverified; SEC-13
historical configured-URL surfaces remain outside this package; SEC-09/11/15 runtime limitations
remain. `PlaybackCandidateProviders.production()` is `null`; production Anime playback is **BLOCKED**;
STREMIO-005B **BLOCKED — AUTHORIZED MEDIA REQUIRED**; ANIME-PLAYBACK-001B **BLOCKED**.

## 10a. Closure (2026-12-11)

This device evidence was accepted by the External Technical Director and the Human Project Owner as part of the formal closure of AUTHORIZED-PROVIDER-001E-3 (CLOSED within its accepted implementation and validation scope). Production Anime playback remains BLOCKED.

## 11. Evidence

`.gradle/ap001e3-device-2026-12-11/` (git-ignored): `EVIDENCE.md`, `build.log`, `install.txt`,
`apk-sha256.txt`, `apksigner.txt`, `apk-badging.txt`, `package_after_install.txt`, baseline/post
captures, launch records, 13 screenshots and 29 UI dumps.

Final emulator state: running, `CatalogHomeActivity` resumed, screen awake, no player on stack.
