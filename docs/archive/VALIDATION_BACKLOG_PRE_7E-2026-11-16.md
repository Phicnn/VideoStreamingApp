# Open validation backlog

Last updated: 2026-11-16. This file lists **only what is still open or not verified**.
Executed evidence, corrections and superseded scenarios live in `docs/archive/`; use
`docs/archive/INDEX.md` to locate the relevant section instead of loading all history.

Status codes: **PASS** (observed with a discriminating check), **FAIL** (observed wrong), **BLOCKED**
(cannot run under current restrictions), **NOT RUN** (never executed). A static read is never PASS.

## Current global state

- Code HEAD `826a6ed`; **Stage 7E home rails/Listem/navigation is implemented and uncommitted**.
  ApplicationId intentionally remains `com.yourname.app`; namespace/source package is
  `com.beswatch.app`. Stage 7E evidence: `docs/evidence/phase7e-*` and `docs/CURRENT_STATE.md`.
- Full unit suite **770/770 PASS** (89 classes), lint **0 errors / 194 warnings**, normal release and
  debug builds PASS in the Stage 7E round. Release was installed with `-r` on TV and Pixel.
- The C7 eight-check TV batch (2026-11-05) remains accepted; it is historical, not open work.
- Tester/QA and PO remain **suspended**; no independent rounds exist for the 2026-11-06+ batches.
- The **C7 eight-check TV batch (2026-11-05) is ACCEPTED** with fixed APK `7F92BE7E…A7D`: details primary
  focus, My List cold poster, catalogue header, five rail labels, sentence-case retry, My List
  content/error status, player focus/first OK, source-row order. It is **not** open work.
- Device acceptance of C7 predates the TMDB, player-popup and TV reference-layout changes; those newer
  changes have their own open items below.

## 0. Stage 7E home, Listem and shared navigation — PASS on emulators; independent QA NOT RUN

- Home **Popüler Diziler** rail: real TMDb popular results/CDN posters, independent loading, error,
  Retry, card → series detail and **Tümünü gör** → `TmdbSeriesListActivity`; observed on TV and Pixel.
- Home preview, embedded Listem and full `ArchiveMyListActivity` share `LibraryList.merge` ordering for
  Archive + TMDb movie + TMDb series favourites. Only favourites are emitted; episode progress is
  excluded. Equal titles are deterministic; preview is the first full-list records.
- **Diziler** is a shared-shell section (`CatalogSection.TMDB_SERIES`) with the TV left rail and phone
  bottom nav retained; detail is full-screen and Back returns to the same grid/card. Source-catalogue
  series remain reachable from Keşfet's type filter.
- One wordmark is visible: TV Home content header when the rail is collapsed, full rail wordmark when
  expanded, compact two-line BES Watch in the icon-only rail outside Home; phone keeps its header.
- 770/770 unit tests, release/debug builds and emulator screenshots are **PASS**. Physical
  remote/TalkBack, real authorized episode media and independent QA/PO acceptance remain **NOT RUN**.
- Open risk: release APK is still debug-certificate-signed for personal install; `usesCleartextTraffic`
  remains open; no production provider/resolver.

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

## 1A. BESWatch branding — Stage 7D PASS; residual release/signing checks open

- Display name/label, home/source-management brand, adaptive phone icon, TV 16:9 banner, square legacy
  icon and B/Play monochrome asset are implemented from the supplied logo. TV/phone launcher screens
  were observed; evidence `docs/evidence/phase7d-*`.
- `applicationId` is explicitly frozen at `com.yourname.app` while namespace/source package is
  `com.beswatch.app`; `adb install -r` preserved `firstInstallTime`, dataDir, Room DB and prefs.
- Normal release unsigned **PASS**, lint **0 errors / 192 warnings**, 760/760 unit tests. Release has no
  debug harness.
- Open: `BESWatch.apk` is **debug-certificate-signed** for personal install, not production-signed;
  physical remote/TalkBack and independent QA/PO are still NOT RUN.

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

- Listem rail-retention fix: Developer **37/37 PASS** (RailFocus11/Sections12/Showcase14), first run.
  Empty/populated/loading/content-origin focus covered; APK/device recheck pending. Legacy external
  Activity MyListHome expectations excluded: `docs/archive/MYLIST_RAIL_FOCUS-2026-11-10.md`.
- Diziler empty-section rail focus fixed in code; Developer RailFocus4 + Sections12 + Showcase14 =
  **30/30 PASS**. Fix APK installed/open; functional recheck pending. Right uses modeled native traversal.
  Evidence: `docs/archive/SERIES_RAIL_FOCUS-2026-11-10.md`. QA/PO remain suspended.
- Keşfet-only warm TV sample executed on APK `29A95034…C6B2A37`: genre focus-vs-selection, Down/Up,
  panel open/Back/reset, card Details/Back and sampled scrolling observed working. Evidence and exact
  limits: `docs/archive/DISCOVER_DEVICE-2026-11-10.md`. No independent QA/PO acceptance.
- **Keşfet redesign implemented, runtime recheck pending:** in-page type/genre/search/summary;
  Filtreyi temizle was removed; the two Tümü choices reset their own filters independently.
  pinned genre overflow, six 2:3 cards and compact short-TV hierarchy. Scoped rail Right restores the
  selected card in fixtures. Developer54/54 PASS, two corrections; exact scope/history:
  `docs/archive/DISCOVER_REFERENCE_UI-2026-11-10.md`. New APK installed/open on Keşfet, without
  functional acceptance: `docs/archive/TV_DISCOVER_REFERENCE_INSTALL-2026-11-10.md`.
- **Mixed touch→D-pad fix, device recheck pending:** after tapping More, Down used to wrap to the Ana
  Sayfa rail. `handleHomeDpad` now claims Down for a touch-focused non-navigation row action and lands on
  the Listem row; `firstDownAfterTouchingMoreStaysInTheCatalogueRows` fails without the fix. Affected
  Developer checks 59/59 PASS (Showcase 15, Sections 12, RailFocus 11, Discover 8, Genres 8,
  SettingsNavigation 5); no device run authorized.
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
## 11. Kaynaklar redesign — device partial, phone/tablet open (2026-11-10)

Implemented and observed on the TV emulator (`emulator-5554`, 720p, adb-injected D-pad). Unit evidence:
`:app:testDebugUnitTest` — SourceManagement 18, ArchiveSource 5, SettingsNavigation 5 = **28/28 PASS**
(phone/tablet layouts + recreation restore included; earlier 13-test batch covered analysis/removal/filters).

- **Down** from the header (back/add/filters) enters the first card — **PASS** on device.
- Cards 1→2→3 with Up/Down and auto-scroll — **PASS** on device (white card frame, header stays visible).
- `⋯` opens with OK, options navigate; Back closes it, restores `⋯` and keeps the background unfocusable — **PASS**.
- Add modal opens on the URL field and details panel from the menu; Back returns focus to the opener — **PASS**.
- Phone (360 dp), wide (≥600 dp) layouts, and rotation keeping the filter/add-draft — **PASS** on device
  2026-11-11; menu/details/remove recreation remains unit-only.
- **NOT RUN:** touch, device deletion focus, long-list scroll/edges, physical-remote timing, TalkBack.

## 12. Subtitle panel redesign (2026-11-11) — device partial

Unit evidence: PlayerTrackControls 10, SubtitlePreferences 2, ArchivePlayerActivity 25 = **37/37 PASS**.
- TV device (11.11): search→selection→label/✓/rendered cue, size/background live, clamped sizes fit
  (Medium/Large/Small), fullscreen, video-change reset, persisted prefs — **PASS** (`SUBTITLE_UI_DEVICE-2026-11-11.md`).
- **NOT RUN:** phone-device panel (narrow Robolectric PASS), physical remote, TalkBack, control clearance.

## Evidence pointers

- Ignored local artifacts (`.gradle/…`) and historical commands/counts/hashes: `docs/archive/VALIDATION_BACKLOG-through-2026-11-06.md`.

## Maintenance rule

Add only genuinely open items here; close verdicts with evidence in the archive. Keep ≤200 lines.
