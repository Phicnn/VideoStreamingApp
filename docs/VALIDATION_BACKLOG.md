# Open validation backlog

Last updated: 2026-11-17. This file lists **only what is still open or not verified**.
Executed evidence, corrections and superseded scenarios live in `docs/archive/`; use
`docs/archive/INDEX.md` to locate the relevant section instead of loading all history.

Status codes: **PASS** (observed with a discriminating check), **FAIL** (observed wrong), **BLOCKED**
(cannot run under current restrictions), **NOT RUN** (never executed). A static read is never PASS.

## Current global state

- Code HEAD `826a6ed`; **Stage 5B.10.1 visible subtitles and Home series continue is implemented and uncommitted**. AppId remains `com.yourname.app`; evidence `docs/evidence/phase5b10.1-*`.
- Full unit suite **838/838 PASS** (832 baseline + 6 new); Debug/Release/lint/AndroidTest compile PASS. Release APK is unsigned; QA/PO and physical-device gates were not run.
- The C7 eight-check TV batch (2026-11-05) is accepted historical evidence, not open work;
  Tester/QA and PO remain suspended, and newer batches are listed below.
- UI 03 TV catalogue filters: Debug, 112 targeted tests and 720p TV evidence in `.gradle/beswatch-ui03/`. Physical remote and phone device smoke remain NOT RUN. Empty state, Retry and phone touch have targeted automated coverage.
- UI 03.1 Keşfet: physical remote and dedicated 1080p/4K TV profiles remain NOT RUN. Native 720p, 1080p size override on the same AVD and Pixel 8a passed. The phone run covers touch filtering and genre scrolling for this screen. Evidence: `.gradle/beswatch-ui031/`.

## 0B. Stage 5B.10.1 subtitle visibility + Home series continue — PASS/PARTIAL
- **Subtitle:** provider public VTT loaded (tr=455, en=467 cues); native D-pad control; real TR cue `Hiç komik değil.` and EN cue `in that movie with the girl` visible; off clears. Controlled local VTT TR/EN/off visible in debug harness.
- **Track diagnosis:** HTML5 `video.textTracks` empty; video.js remote tracks exist but rendering inconsistent. Native overlay uses the provider's real VTT and disables provider tracks while selected. English BOM triggers provider video.js parser warning; app parser handles it.
- **Home series:** one card per series using SeriesResumeStore last-opened; 3-across rail; E02 card `Lost Ollie · S1E2` opens/resumes at 205691 ms; E01 card resumed at 933416 ms; movie 23:17 card preserved.
- **Metadata fallback:** Home card uses stored title/poster; no TMDb call and no synthetic data.
- **Still open:** controlled harness uses a local audio timeline, not a video file; automatic next/last episode/season boundary; audio/quality UNSUPPORTED; Archive NOT RUN; signing/TalkBack/QA.

## 0. Stage 7E home, Listem and shared navigation — accepted historical evidence

- Popular Diziler rail, unified LibraryList ordering across Archive/movie/series, shared-shell
  Diziler navigation and single-wordmark behavior were verified on TV/Pixel with 771/771 tests.
- Physical remote/TalkBack and independent QA/PO remain NOT RUN. Details are in
  `docs/archive/CURRENT_STATE_PRE_5B2-2026-11-17.md` and `docs/evidence/phase7e-*`.

## 1. TV reference layout (His Girl Friday scenario) — NOT RUN on device

Source: 2026-11-06 layout batch. Evidence so far is a synthetic 960×540 fixture render
(`.gradle/his-girl-friday-details-preview.png`), explicitly not real artwork or a device capture.

- Real His Girl Friday artwork/metadata comparison against the approved reference — **NOT RUN**.
- Backdrop contrast/readability with bright and dark real artwork — **NOT RUN**.
- Long synopsis: expand/collapse toggle, scroll and focus retention on a real TV — **NOT RUN**.
- Three-action row spacing and bookmark state at 960 dp, narrow and large-font profiles — **NOT RUN**.
- Real TMDB genre chips, including wrapping with many genres — **NOT RUN**.
- Source row wording on evidence expiry or registry disable, observed live — **NOT RUN**.
- All seven sidebar routes plus Back, and Settings return focus — **NOT RUN**.
- Phone/tablet touch variants of the new reference layout — **NOT RUN** (phone deferred by user).

## 2. TMDb — Stage 7B/7C controlled validation PASS; real provider pending

- Stage 7B real TMDb calls validated on TV and Pixel 8a: `/tv/popular`, real series detail,
  season 0 Specials, season 1 episodes and series search (2026-11-16). Credentials were not printed.
- Stage 7C typed movie/episode identity, exact season/episode discovery, typed provider/candidate,
  resolved Media3 confirmation and post-confirmation progress are implemented.
- Controlled debug HLS/MP4: TV HLS, fallback and 2 s resume PASS; Pixel 8a MP4 and a clean HLS retry
  PASS. The debug clip is labelled **Kontrollü Test - EPISODE**, not a real episode video; it uses
  an isolated progress sink and writes no user DB row.
- Production Oynat remains disabled: no production provider/resolver and no authorized source.
- Still open: real authorized provider E2E, real episode media, physical remote/TalkBack and direct
  seek on physical hardware. Persistent TMDb cache remains memory-only.

## 3. Player — track/quality menu — NOT RUN on device

- Player control row and track menu are **device-reachable with the remote** (2026-11-07, TV
  emulator): Down on the surface opens the controls, Right reaches the track button, Enter opens the
  menu, and the audio list shows `Otomatik` / `Stereo, 0.13 Mbps`. Actual media change and the
  post-recreation selection are still **NOT RUN** — the stream exposes one real audio track and the
  menu does not distinguish an explicit choice from `Otomatik`.
- System Back while the popup is open, and the category→close chain on a physical remote — **NOT RUN**.
- TV/touch appearance, anchoring when the entry is hidden by overflow, and timeout behaviour — **NOT RUN**.
- Track choice now survives Activity recreation and process-death restore via saved instance state
  (pinned by `trackSelectionSurvivesActivityRecreationThroughSavedState`); a cold start without restored
  state still uses stream defaults. Still NOT RUN on device: real media switching and system Back with
  the popup open.
- Wyzie debug subtitles: on TV, recheck Archive Details/Continue and explicit M3U movie/episode
  Turkish search, selection, seek and errors. Live playback NOT RUN. Hosting and other metadata remain open.

## 4. Details (Archive) — NOT RUN on device for the cinematic layout

- Cover/backdrop/title/action/chips hierarchy on a real TV — **NOT RUN**.
- Play-focus landing after the C7 fix — **PASS** in C7; the newer cinematic layout has not re-proven it.
- Offline snapshot and favourites state across process restart — **NOT RUN**.

## 5. My List — NOT RUN beyond the accepted C7 checks

- Cold-start poster focus and error/status line — **PASS** in C7 TV batch.
- Phone layout, long lists, and removal-then-return focus — **NOT RUN**.

## 6. Home / catalogue surface

- Keşfet-only warm TV sample executed on APK `29A95034…C6B2A37`: genre focus-vs-selection, Down/Up,
  panel open/Back/reset, card Details/Back and sampled scrolling observed working. Evidence and exact
  limits: `docs/archive/DISCOVER_DEVICE-2026-11-10.md`. No independent QA/PO acceptance.
- Keşfet redesign is implemented; runtime device recheck remains **NOT RUN**. Historical
  evidence: `docs/archive/DISCOVER_REFERENCE_UI-2026-11-10.md`.
- Mixed touch→D-pad Down-after-More fix is in code; device recheck remains **NOT RUN**.
- **Still open content quality:** frame-like fallback art/long titles, repeated Sex Madness title.
  Determine identities/metadata cause before grouping or changing cover policy; no artwork/dedup fix.
- **More partial:** spinner→idle and viewport preservation observed after tap; appended count and
  D-pad-only route through the whole catalogue to More remain NOT RUN.
- Compact Home first-fold/title clipping discrepancy between native fixture bitmap and positive
  geometry assertions needs actual TV comparison. Poster art, ambient cross-fade, genre filtering and
  background enrichment also need TV validation; no fresh APK/device work is authorized here.
- Approved Filmler/Diziler UI: actual TV comparison of six 2:3 posters/gutters/captions, genre-to-grid
  spacing, selected/focused pill contrast, right panel Back/restore and Details/recreation return —
  **NOT RUN on device**. Developer 47/47 affected checks passed; evidence and two corrections in
  `docs/archive/GENRE_POSTER_UI-2026-11-10.md`. Current UI APK installed/open per user request
  (`docs/archive/TV_GENRE_INSTALL-2026-11-10.md`); no functional device checks or bottom help legend.
- Cold entry, empty/failure/offline/Retry, TTL expiry, exhaustion/rate-limit, full appended-card count
  and physical remote remain **NOT RUN**; other modules' device acceptance stays separate.
- Earlier Keşfet overflow is addressed by fitted quick choices/pinned trigger in code; real TV check
  remains pending. Other sections' overflow remains NOT RUN; Home source shelves retired.
- Catalogue paging past page 2 and rate-limit cooldown behaviour on device — **NOT RUN**.
- Tilvids catalogue search and M3U/HLS catalogue cards with real providers on device — **NOT RUN**.
- Provider Continue on TV — **NOT RUN**: Tilvids/M3U rotation, hide/reopen, missing source and live exclusion. Legacy shelf/search tests: 19 baseline failures (`432dc76`).
- Verified-only rule under an expiring evidence set, observed on a device — **NOT RUN**.

## 7. Sources and URL entry

- Registered-source order (content directly under the explanation) — **PASS** in C7 TV batch; superseded
  by the 2026-11-10 card redesign, whose open checks are in §11.
- Malformed/huge M3U playlists, redirect chains and HTTPS downgrade refusal on device — **NOT RUN**.
- URL entry history, Back separation, PiP path — **NOT RUN** on device.

## 8. Accessibility

- TalkBack speech/announcement timing — **out of scope by user decision**; the code keeps polite live
  regions, content descriptions and headings, but no speech verification is planned.

## 9. Cross-cutting gaps

- Full `:app:testDebugUnitTest --rerun-tasks`, lint and release/signing builds were **not** run for the
  2026-11-06 batches; only affected suites were executed.
- Physical TV/phone hardware has never been used; every device statement so far is emulator-only.

## 9b. Details source row — device verified (2026-11-09)

- The row is reachable and usable with the remote on the TV emulator: Up reaches Back, Down reaches the
  row, OK opens the source list (`Internet Archive · feature_films`), OK again closes it, and no crash
  appears in `AndroidRuntime`. `SourceIndexTest` pins the Turkish-aware normalization and the per-source
  count.
- Still **NOT RUN**: a title that genuinely exists in **two** sources (the current catalogues have no
  duplicate), so the `· N kaynak` branch is covered by the unit test only.
## 9c. Keşfet grid continuation — device acceptance outstanding (2026-11-09)

- Six handoff changes are implemented with original weighted-grid structure preserved. Developer
  baseline17/17 and incremental/final checks passed; final32 + unchanged6 from a separate run.
  Accepted Developer evidence/commands/corrections: `docs/archive/CATALOGUE_GRID-2026-11-09.md`.
- **Required later:** unexecuted/failing checks listed in section6. The user-authorized 2026-11-10
  Keşfet warm device sample now has screenshots/focus evidence and open findings; it does not close
  cold/error/expiry/exhaustion or other modules. Independent QA/PO remain suspended.
- Pre-change reverted-plan/status detail is preserved byte-for-byte in
  `docs/archive/VALIDATION_BACKLOG-before-grid-2026-11-09.md` and the matching CURRENT_STATE snapshot.
## 10. Home / rail / continue-progress — remaining regression gaps

- `compileDebugKotlin` + `assembleDebug` pass; every change was exercised on the TV emulator.
- `:app:testDebugUnitTest` was **not** run for this batch (the user paused test runs on purpose), so these
  changes carry **device evidence only**: collapsible rail, Home = continue + list + Keşfet row, continue
  cards with the watched-fraction bar, player D-pad entry into the control row, track choice across
  recreation.
- Historical compact Home Developer checks ran on 2026-11-09: progress store 17 PASS baseline;
  final 44 PASS across Showcase/Sections/ContinueHome/ContinueAdapter/MyListHome/ThumbnailCards.
  Logs `.gradle/home-compact-baseline.log`, `.gradle/home-compact-final.log`; later fixture-only
  runs were repetitions, not extra unique coverage. These predate DeepSeek's poster/genre/window work.
- SettingsNavigation5 checks passed in the reference redesign's54-case run (see its archive).
  Still pending: player regression suites for the later DeepSeek batch, full-suite/lint coverage and
  current device comparison. Unit passes do not close device acceptance.
## 11. Kaynaklar redesign — validation evidence

Implemented and observed on the TV emulator (`emulator-5554`, 720p, adb-injected D-pad). Unit evidence:
`:app:testDebugUnitTest` — SourceManagement 18, ArchiveSource 5, SettingsNavigation 5 = **28/28 PASS**
(phone/tablet layouts + recreation restore included; earlier 13-test batch covered analysis/removal/filters).

- **Down** from the header (back/add/filters) enters the first card — **PASS** on device.
- Cards 1→2→3 with Up/Down and auto-scroll — **PASS** on device (white card frame, header stays visible).
- `⋯` opens with OK, options navigate; Back closes it, restores `⋯` and keeps the background unfocusable — **PASS**.
- Add modal opens on the URL field and details panel from the menu; Back returns focus to the opener — **PASS**.
- Phone (360 dp), wide (≥600 dp) layouts, and rotation keeping the filter/add-draft — **PASS** on device
  2026-11-11; menu/details/remove recreation remains unit-only.
- UI 06 responsive follow-up (2026-11-19): Debug and 32/32 targeted tests passed. Pixel 8a touch and
  portrait/landscape IME passed. 720p D-pad and 800×1067 dp simulated wide viewport passed.
  Evidence: `.gradle/beswatch-ui06/validation.md`.
- **NOT RUN:** dedicated tablet AVD (unavailable), device deletion focus, long-list scroll/edges, physical-remote timing, TalkBack.

## 12. Subtitle panel redesign (2026-11-11) — device partial

Unit evidence: PlayerTrackControls 10, SubtitlePreferences 2, ArchivePlayerActivity 25 = **37/37 PASS**.
- TV device (11.11): search→selection→label/✓/rendered cue, size/background live, clamped sizes fit
  (Medium/Large/Small), fullscreen, video-change reset, persisted prefs — **PASS** (`SUBTITLE_UI_DEVICE-2026-11-11.md`).
- **NOT RUN:** phone-device panel (narrow Robolectric PASS), physical remote, TalkBack, control clearance.

## Evidence pointers

- UI 08 B+ responsive series detail is implemented; UI 08.3's decor/root focus fallback fixes the
  Next Episode D-pad fixture. Focused **20/20**, full **883/883**, lint **0 errors/295 warnings**;
  TV 720p and Pixel 8a basic navigation PASS; prior 1080p/tablet-width simulation PASS. Dedicated
  tablet AVD, physical TV remote, live video/audio/subtitles, live Next Episode and live resume remain
  **NOT RUN**. This is a development checkpoint, not final acceptance. Emulator evidence:
  `.gradle/beswatch-ui08/validation.md`.

- Ignored local artifacts (`.gradle/…`) and historical commands/counts/hashes: `docs/archive/VALIDATION_BACKLOG-through-2026-11-06.md`.

## Maintenance rule

Add only genuinely open items here; close verdicts with evidence in the archive. Keep ≤200 lines.
