# Physical TV QA campaign — QA-01–QA-13 (accepted record)

Archived 2026-11-24 from `docs/CURRENT_STATE.md` (remaining-work detail) and
`docs/VALIDATION_BACKLOG.md` (§0B). Dates: 2026-11-23 → 24. Branch
`app/filmhub-new-architecture`; HEAD at archive time `03f9634`; no push.

Campaign checkpoints: static map at `41fed9b`; fixes committed `4e6a9e2` (Parti 1+2),
`857ed2d` (Parti 4), `9a81dcb` (Parti 5), `d0c1b36` (Parti 3).

## 1. Source and scope

- Source report: `C:\Users\berkay.kivrak\Downloads\BESWatch_TV_Test_Raporu.md` (2026-11-20,
  Vestel Cosmos TV over ADB Wi-Fi; OLD repo clone `...\Varsayılan Proje\VideoStreamingApp`
  at `826a6ed` — the installed APK came from that clone, not this repo).
- QA-01–13 were statically mapped to this repo (accepted after 1 correction round that fixed
  QA-03's product-decision classification, QA-04/09 documented-architecture framing, QA-10's
  partial menu read, and WP dependency limits). Agent model: DeepSeek (DSH) Developer + device
  agent persistent, fresh tester per round; root independent audit per party.

## 2. Product decisions (user, 2026-11-23/24)

- **QA-04:** dual playback path CONFIRMED — WEB providers → `WebPlaybackActivity`/WebView;
  direct/Archive → Media3. No migration; "all WEB → Media3" is out of scope.
- **QA-03:** re-watch unhides the continue row (approved V3 §6 semantics; now applies to
  Archive and TMDb alike; position is never silently destroyed).
- **QA-08:** scheme-less valid URLs get an automatic `https://` prefix; genuinely invalid
  input keeps the inline error and form state.
- **QA-10:** persistent "Son kontrol" field for measured WEB health checks.
- **QA-07:** audio-language selection stays out of scope (UNSUPPORTED); subtitles remain.

## 3. Retest round (2026-11-24, APK `97a861d`, emulator-only, `.gradle/beswatch-retest/`)

- QA-12 **PASS** (filter→card body focus; menu Back returns to the same ⋯); QA-03 Pixel
  Archive **PASS**.
- **QA-01 FAIL** — `TmdbLibraryStore` favorite-gated progress/continue since baseline
  `bbc55a7` (`:156`/`:174`); no documented product semantics. Not a Parti regression.
- **QA-02 FAIL** — embedded Listem cache (`CatalogHomeActivity`) not refreshed on detail
  return; the first static review had anchored on the unused standalone
  `ArchiveMyListActivity` (PROJECT_STRUCTURE §10: navigation does not call it).
- **QA-07 BLOCKED** — no playable Diziyou source found for the tested episode.
- Two weak-green pins were disclosed by the tester and superseded by Parti 4's
  discriminating tests.

## 4. Implemented parties (all PO-accepted; root independently re-ran targeted sets)

| Parti | Scope | Commit | Root-verified | Evidence |
| --- | --- | --- | --- | --- |
| 1+2 | QA-06 media keys, QA-13 contentDescription, QA-08 https prefix, QA-10 persistent Son kontrol | `4e6a9e2` | targeted 21/21 + 22/22; full 900/900 | `.gradle/beswatch-parti1/`, `.gradle/beswatch-parti2/` |
| 4 | QA-01(a) favorite-gates removed; QA-02 embedded Listem refresh + focus restore | `857ed2d` | targeted 128/128; full 907/907 | `.gradle/beswatch-parti4/` |
| 5 | QA-03 TMDb hide = Archive semantics (hidden prefs, unhide-on-save; series-detail default unchanged; `clearMovieProgress` removed) | `9a81dcb` | targeted 53/53; full 913/913 | `.gradle/beswatch-parti5/` |
| 3 | QA-05 pure `WebPlaybackHealth` + `Yükleniyor…` overlay + single-manual validated retry; QA-11 observation-only closed (no code change) | `d0c1b36` | targeted 22/22; full 931/931 | `.gradle/beswatch-parti3/` |

- Red-first discipline in every party (respectively 2, 3, 2, 3 FAIL-before-fix observed);
  fresh tester rounds QA-001…QA-008; party-internal corrections (QA-006 cross-instance
  hidden cache; QA-05 readyState-agnostic stall) were caught by tests, not by review.
- Device evidence is TV 720p (`Television_720p_API_30`) + Pixel 8a (`Pixel_8a_API_35`),
  APK SHA verified per round; Vestel deliberately not attempted (no physical TV available;
  user instruction).

## 5. Verification baseline at close

- Full unit suite **931/931**; `:app:lintDebug` **0 errors / 295 warnings** (2 GB heap OOMs —
  run lint with `GRADLE_OPTS=-Xmx4096m`); `assembleDebug` PASS; Release unsigned; AndroidTest
  compile not rerun during the campaign.

## 6. Honest open residues

- **QA-07 subtitle verification leg:** BLOCKED on device (no playable Diziyou source for the
  tested episode); retry with another series/episode pending. Audio out of scope by decision.
- **QA-05 ERROR path:** unit-verified only; a live provider media-error was not reproduced.
- All device evidence is emulator-only: physical Vestel, physical remote, dedicated tablet
  AVD, real-remote timing: **NOT RUN**.
- Long-Listem scroll/thumbnail refresh after the embedded reload: **NOT RUN**.
- Residual TV test data: `tmdb:tv:156935:s01e02` hidden key (no playable source to unhide;
  series-detail fallback unaffected; no user data deleted).
- Retest-era QA-02 caveats accepted by QA-005: focus falls to nav when the focused card
  itself is removed; Search-path re-favorite appears on the next panel open.

## 7. Stage 5B.10.1 block moved from backlog §0B

- Accepted evidence: provider public VTT (tr=455, en=467 cues); native D-pad control; real TR
  cue `Hiç komik değil.` and EN cue visible; off clears; controlled local VTT TR/EN/off in the
  debug harness. HTML5 `video.textTracks` empty; video.js remote tracks inconsistent → the
  native overlay is the render path; the EN BOM warning is provider-side. Home series continue
  via SeriesResumeStore; E02 `Lost Ollie · S1E2` resumed 205691 ms; movie 23:17 preserved;
  metadata fallback uses stored title/poster (no synthetic data).
- Still open from that block: automatic next/last episode/season boundary; audio/quality
  UNSUPPORTED; Archive subtitle flow NOT RUN; release signing; TalkBack speech verification
  remains out of scope by user decision.
