# ANIME-ARTWORK-001 — Artwork Transport Identification & Bounded Preview Selection

Date: 2026-12-17 · Branch `app/filmhub-new-architecture` · HEAD `3aceff4` (unchanged)
Mode: IMPLEMENTATION + independent QA + targeted device validation · **CLOSED within accepted scope**
Owner: Berkay · External Technical Director: ChatGPT · Local Task Orchestrator: DSH / Infron
DeepSeek V4.1 Flash (High)

## 1. Status

**ANIME-ARTWORK-001 — CLOSED WITHIN ACCEPTED ARTWORK TRANSPORT AND BOUNDED PREVIEW SCOPE.**
External Technical Director approved scoped closure; Human Project Owner Berkay authorized it.

Closure does **not** claim universal artwork reliability. Records whose provider supplies no artwork, or
whose artwork is restricted, still render a placeholder.

## 2. Problem and production change

The Anime card and detail artwork for `Kusuriya no Hitorigoto 3rd Season` (`kitsu:50021`) rendered a
placeholder. The provider-supplied fanart.tv original is **894,340 bytes**, above the existing
**524,288-byte** artwork response limit; the documented `bigpreview` derivative is **55,264 bytes**.

Only one production file changed: `app/src/main/java/com/beswatch/app/data/archive/ArchiveThumbnailLoader.kt`

- Sends a truthful `BESWatch/1.0 (Android)` User-Agent on each artwork hop.
- For an **exact-origin, unsigned, conventional** fanart.tv image URL, uses the documented bounded
  `bigpreview` derivative.
- The original provider URL remains the cache key; models and metadata are never rewritten.

No grouping, playback, provider-identity or navigation contract was intentionally changed.

## 3. Preserved quality evidence

| Stage | Result |
|---|---|
| Developer targeted regression | **42/42 PASS** |
| Final modified test classes | **30/30 PASS** |
| Independent Codex code review | **No blocking implementation findings** |
| Historical independent Codex test execution | **BLOCKED — SDK location not found**, exit 1, 0 tests, 0 new XML (environment failure, not an assertion failure) — preserved |
| Independent DSH recovery (this package) | **8 classes / 42 tests / 0 failures / 0 errors / 0 skips**, exit 0, BUILD SUCCESSFUL in 1m 23s; both modified test classes executed |

The blocked Codex attempt is retained in the execution history and is **not** reported as a test failure.

## 4. Targeted device validation (ART-TV-01…05) — 5/5 PASS

Evidence: `.gradle/anime-artwork-001-tv-2026-12-17/EVIDENCE.md` (19 screenshots, 83 UI dumps,
`logcat-full.txt`).

| Case | Result | Observed |
|---|---|---|
| ART-TV-01 previously missing artwork (`kitsu:50021`) | **PASS** | Card now renders its poster (previously a placeholder); detail renders the correct poster **and** background; identity 2026-, tt26743760, Drama/History; no wrong-record artwork. Device rendering evidence only — no HTTP size/header claim. |
| ART-TV-02 Kitsu positive comparison | **PASS** | One Piece (1999-, tt0388629) and Detective Conan (1996-, tt0131179) posters + backdrops correct; Black Clover card artwork correct; existing Home posters still functional; no new placeholder in any visited viewport. No host probe repeated. |
| ART-TV-03 unified member artwork | **PASS** | Kaynaklar → Stremio Add-on → Anime kataloğu → "Kitsu" search catalog → "Black Clover" (18 results). Member 1 `kitsu:13209` (2017-2021, tt7441658) → member 2 `kitsu:50024` (2026-, Action/Adventure) → back: poster and metadata changed per member and restored; no retention. **Backdrop identical across both — verified valid**: two bounded read-only metadata GETs show both records supply the same `assets.fanart.tv/.../black-clover-5adca073eeb21.jpg` background while posters differ. No playback. |
| ART-TV-04 scroll/recycle/Back | **PASS (artwork)** + 1 navigation observation | Scrolled beyond the initial viewport, cards recycled/loaded, returned: all posters correct, no stale assignment, no persistent erroneous placeholder. Opened a card from the scrolled viewport — correct focused card with its own artwork/identity; Back restored the same focus and viewport; responsive, no freeze. **Observation (not an artwork defect, not attributable to this package):** after scrolling, D-pad UP from the top visible row returns focus to the rail instead of scrolling further up, and the grid keeps its scroll position on re-entry. The only production change is the artwork loader, so it cannot cause this; the historical lower-viewport issue was **not** reopened. |
| ART-TV-05 shared-loader Movie/Series smoke | **PASS** | Movie *Avengers: Doomsday*: poster + backdrop correct (2026, TMDB 6.9/10), playback honestly unavailable. Series *Eşref Tek*: poster + backdrop correct (2026, 1 sezon, TMDb 8.9). Back restored focus in both. Note: Series S1E2/S1E3 episode stills show the generic placeholder — missing TMDb still data (provider-data limitation), not the loader; S1E1 had a real still. No playback. |

### Environment and integrity

- **Clock preflight:** host vs device difference **1.40 s** before and **1.55 s** after → `tools/fix-emulator-clock.ps1` **not run** (not needed). No network failure was interpreted before this check.
- **Build:** `.\gradlew.bat :app:assembleDebug --console=plain` → exit 0, **16.9 s**, APK **16,351,155 B**, SHA-256 **`FAAC54DC4A730DAF1ADBFAB4D3DB8130895AAFAE9E0407157F93074D50BD63B4`**.
- **Install:** `install -r` → Success; on-device `base.apk` hash equals the local APK; signatures `[7b915f8d]` unchanged; **`firstInstallTime=2026-12-03 09:30:16` preserved**; no uninstall or clear-data fallback.
- **Data preservation:** all 9 `shared_prefs` XML plus `video_app_database`, `-wal`, `-shm` content hashes **identical** before/after. `-shm` mtime advanced (SQLite SHM lifecycle) with unchanged content hash — not data loss. No unexplained content-hash change.
- **Bounded stability:** logcat window **2026-12-17 09:44:0x → 10:03:42**, 8,510 lines: **FATAL 0, ANR 0**, app-process error lines 0, **0 player Activity starts**. One `SecurityException` match belongs to GMS, not the app. Coverage limited to the retained buffer.

## 5. Security boundaries preserved

`PlaybackCandidateProviders.production()` = **null**. ANIME-PLAYBACK-001B and STREMIO-005B remain
**BLOCKED**. No new playback provider, authority or credential path; no episode activation. Existing SEC
classifications unchanged.

## 6. Remaining limitations and risks

- **No universal artwork reliability claim.** Records with no provider artwork, or with restricted access,
  still show a placeholder (e.g. TMDb episode stills absent for S1E2/S1E3).
- Device evidence is **rendering** evidence; HTTP status, response size and header values were not
  observed for the rendered images (the only direct HTTP evidence is the two disclosed metadata GETs).
- The previously observed Black Clover `Java/1.8.0_292` HTTP 403 versus truthful application User-Agent
  HTTP 200 remains **host-level** evidence; it is not claimed that every historical Kitsu 403 is resolved.
- The D-pad rail-focus/scroll-position observation in ART-TV-04 is outside this package and needs separate
  evaluation.
- Requested reasoning **Max** for the device session is recorded as requested/assigned, not verified.

## 7. Next planned product package (recorded, not started)

**ANIME-SERIES-EXPANSION-001 — PLANNED, PENDING SEPARATE AUTHORIZATION.**

- The left-navigation Anime screen is the primary user-facing Anime catalog.
- A franchise should appear as one card when reliable relationship evidence establishes its membership.
- Related seasons absent from the currently loaded catalog should be resolved through bounded,
  provider-verified metadata discovery.
- Existing original provider and episode identities must remain intact.
- No title-based heuristic merging.
- The technical Anime catalog remains available under advanced source management, not as a required
  daily-use navigation path.

No implementation or investigation of that package was started during this closure.
