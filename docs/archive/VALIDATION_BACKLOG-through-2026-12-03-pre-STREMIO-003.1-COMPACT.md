# Open validation backlog

Last updated: 2026-12-03. This file lists **only what is still open or not verified**.
Executed evidence, corrections and superseded scenarios live in `docs/archive/`; use
`docs/archive/INDEX.md` to locate the relevant section instead of loading all history.

Status codes: **PASS** (observed with a discriminating check), **FAIL** (observed wrong), **BLOCKED**
(cannot run under current restrictions), **NOT RUN** (never executed). A static read is never PASS.

## Current global state

- Code HEAD `3aceff4` with 56 uncommitted worktree entries (no push). AppId remains `com.yourname.app`.
- Physical TV QA campaign closed 2026-11-24: 12/13 PO-accepted (`4e6a9e2`, `857ed2d`, `9a81dcb`, `d0c1b36`);
  accepted record: `docs/archive/PHYSICAL_TV_QA-2026-11-24.md`.
- Full unit suite **931/931 PASS**; lint **0 errors/295 warnings** (run lint with `-Xmx4096m`); Debug PASS;
  Release unsigned; AndroidTest compile not rerun in the campaign.
- The C7 eight-check TV batch (2026-11-05) is accepted historical evidence, not open work.
- UI 03 TV catalogue filters: Debug, 112 targeted tests and 720p TV evidence in `.gradle/beswatch-ui03/`. Physical remote and phone device smoke remain NOT RUN. Empty state, Retry and phone touch have targeted automated coverage.
- UI 03.1 Keşfet: physical remote and dedicated 1080p/4K TV profiles remain NOT RUN. Native 720p, 1080p size override on the same AVD and Pixel 8a passed. The phone run covers touch filtering and genre scrolling for this screen. Evidence: `.gradle/beswatch-ui031/`.

## 0B. Stage 5B.10.1 residues (accepted detail → archive §7)
- Open: automatic next/last episode/season boundary; audio/quality UNSUPPORTED; Archive subtitle flow
  NOT RUN; release signing; TalkBack (speech out of scope by user decision).

## 0C. Physical TV QA campaign (2026-11-23→24) — residues
- QA-07 subtitle leg BLOCKED (no playable Diziyou source); retry pending; audio out of scope by decision.
- QA-05 ERROR live NOT RUN (unit-verified); long-Listem scroll/thumbnail refresh after embedded reload NOT RUN.
- Campaign device evidence is emulator-only (TV 720p + Pixel 8a); physical Vestel/remote/tablet NOT RUN.
- Series-shortcut removal (2026-11-25, uncommitted): tablet layout NOT RUN; `TmdbSeriesListActivity`
  production-unreachable (pre-existing; only self/test references) — keep-or-remove decision pending.
- Accepted record: `docs/archive/PHYSICAL_TV_QA-2026-11-24.md`.

## 0. Stage 7E home/Listem/navigation — accepted historical

- Popular Diziler rail, unified LibraryList ordering, shared-shell Diziler navigation and single-wordmark
  verified on TV/Pixel with **771/771**; archive: `CURRENT_STATE_PRE_5B2-2026-11-17.md`, `evidence/phase7e-*`.
  Physical remote/TalkBack and independent QA/PO remain NOT RUN.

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

- Physical phone hardware has never been used. The only physical-TV run is the 2026-11-20 Vestel report
  (OLD clone APK `826a6ed`); no physical run of this repo's APK exists yet.

## 9b. Details source row — device verified (2026-11-09)

- TV remote flow PASS (backlog archive); `SourceIndexTest` pins normalization/counts. Still **NOT RUN**:
  a title genuinely in **two** sources; the `· N kaynak` branch is unit-covered only.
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

- Accepted TV evidence (search→select→render, size/background, fullscreen, persistence) and **37/37** unit:
  archive `SUBTITLE_UI_DEVICE-2026-11-11.md`.
- **NOT RUN:** phone-device panel (narrow Robolectric PASS), physical remote, TalkBack, control clearance.

## DIRECT-PLAY-006 — native-player preference (2026-12-03)

- Real authorized direct MP4/HLS on `https://www.dizibox.live` → automatic Media3 playback:
  **BLOCKED** — authorization cannot be verified; do not extract protected links or bypass access
  controls. Code path and APK exist; no live playback proof.
- Provider fullscreen + cursor overlay + Back-exits-fullscreen-first: **NOT RUN/BLOCKED** — requires
  authorized playback. Code-level callback/Back fix exists but is not PASS.
- Control-panel D-pad focus visibility and cursor-click navigation on dizibox: **NOT RUN** in this
  increment; prior 005.2 observations remain partial (focus escaped to WebView).
- Debug APK `39AD3B73A458FC97803E5114B86B250AEBA3A5B650F7E371A050D61C7013F9FA` installed on TV
  `emulator-5554`; full suite/lint/Release/QA/PO intentionally not run.

## DIRECT-PLAY-007 — native playback decision (2026-12-03)

- **PASS (temporary direct URL):** authorized Internet Archive public-domain The General (1926)
  direct HTTPS MP4 → native `VideoPlayerActivity`; real frame + time `0:11 / 78:52` on TV
  `emulator-5554`; app left on native player.
- **BLOCKED/NOT RUN:** TMDb detail → source discovery → Play E2E on the TV: source registry showed
  **0 sources**; no source/provider authorization exists to test. Do not treat the direct-URL step
  as this E2E proof.
- **BLOCKED/NOT RUN:** native playback controls/seek/track selection beyond visible time, fullscreen
  and episode/season flow; full suite, lint, Release, QA/PO and new tests are suspended.
- **OPEN SUSPICION:** old-session UI/source-registry information may have been lost or reset.
  Investigate later; do not silently repair or repopulate user data.
- Normal product flow is native BESWatch playback; web navigation/cursor/TV keyboard are not normal
  flow (DirectWebPlayer remains diagnostic/fallback only).

## STREMIO-001 — add-on integration (2026-12-03)

- **BLOCKED/NOT RUN:** real authorized Stremio manifest → `/stream` → direct HTTPS MP4/HLS →
  native resolve → first frame. No manifest URL was supplied; no third-party add-on was invented.
  App was left on the empty Stremio Add-on / Kaynak Ekle screen.
- **PASS (limited):** build/install/navigation to add-on manager, empty state; HTTPS-only
  manifest/store/stream code and production provider/resolver/session wiring compile and are
  connected. This is not playback proof.
- **NOT RUN:** add/edit/enable/disable/remove with a real manifest; movie and series-episode
  end-to-end; playback failure/fallback messages; per-add-on stream selection beyond the first
  enabled add-on.
- Debug APK `280F7BFCB4157B4518E55B06173D596E4F35FA7868C65D119E6F0F0C17834132` installed on
  TV `emulator-5554`; full suite/lint/Release/QA/PO and new tests intentionally suspended.
- Old-session/source-loss suspicion remains open; not repaired.

## STREMIO-002 — multi-source engine (2026-12-03)

- **BLOCKED/NOT RUN:** real multi-add-on discovery, source picker, selected-source native playback
  and post-failure re-selection. No authorized manifest URL supplied; no fake add-on/stream used.
  App left on empty Stremio Add-on / Kaynak Ekle screen.
- **Code-level:** `StremioMultiSourceEngine` parallel (max 4), per-add-on 7 s/global 15 s,
  failure isolation, URL dedupe, movie/episode separation; `StremioCandidateProvider.candidatesFor`,
  direct-candidate resolver and `StremioSourcePickerDialog` are wired into movie/episode Play.
- **NOT RUN:** actual TV D-pad/OK/Back picker behavior with >1 source, one-source direct path,
  per-add-on timeout/failure display, disabled-add-on exclusion, and other-source return after
  failure. These remain pending until a user-provided authorized manifest exists.
- APK `8B8FA2CAAF84F84E77F0D292FB3D25A891DCD038B7A7B515D629CA4396C59B03` installed TV
  `emulator-5554`; RAPID mode tests/QA/lint/Release suspended. Old-session/source-loss suspicion
  remains open.

## STREMIO-003.1 — real manifests/subtitles (2026-12-03)

- **Kimi PASS (limited):** three approved real manifests registered through StremioAddOnsActivity
  and persisted; resource/types/idPrefixes shown on TV as 3/3, Anime 2/3, Subtitles 2/3, film/series
  3/3. Force-stop + native relaunch: identical store SHA-256 and all three sources.
- **Kimi PASS (targeted):** `StremioSubtitleSupportIntegrationTest` 1/1. Independent of stream,
  OpenSubtitles movie `tt15239678` and episode `tt0903747:1:1` give Turkish 7 and 4 respectively.
  Total responses are capped at 50 in client; no stream/video started. SRT header
  `application/x-subrip; charset=UTF-8` verified; player fallback/MIME mapping aligned.
- **BLOCKED/NOT RUN:** subtitle rendering in native Media3, selected direct stream playback and
  picker with actual candidates (these add-ons have no `stream` resource). Anime catalog content
  and its `configurationRequired` workflow also NOT RUN. Do not call manifest acceptance playback.
- **BLOCKED:** independent DeepSeek test could not run in this DSH session; separate prepared
  `.gradle/stremio-0031/DEEPSEEK_TEST_PROMPT.md`. No DeepSeek PASS or QA round is claimed.
- Fixing proven prefix rejection, slow cold-manifest bounded read timeout and SRT mapping involved
  `StremioClient`, `StremioSubtitlesSupport`, `StremioPlaybackResolver` and
  `ArchivePlayerActivity`; no dependencies/player/user-data resets.
- Current APK `7EF6C0EFBB9CB8627C08C6A0A243C70F1ACE4E5EF39B8E77724EE0C008B7B151` on TV
  `emulator-5554`. Older legacy source-loss suspicion remains open; no restore/repair. Full
  suite/lint/Release/PO remain suspended.

## Evidence pointers

- UI 08 B+ (committed `41fed9b`): its 883-era checkpoint evidence is superseded by the campaign baseline
  (**931/931**, lint 0 errors/295 warnings); dedicated tablet/physical/live-media checks remain NOT RUN.
  Emulator evidence: `.gradle/beswatch-ui08/validation.md`.

- Ignored local artifacts (`.gradle/…`) and historical commands/counts/hashes: `docs/archive/VALIDATION_BACKLOG-through-2026-11-06.md`.

## Maintenance rule

Add only genuinely open items here; close verdicts with evidence in the archive. Keep ≤200 lines.
