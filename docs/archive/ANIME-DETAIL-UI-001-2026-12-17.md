# ANIME-DETAIL-UI-001 — Native Anime Detail UI Alignment with Existing Series Details

Date: 2026-12-17 · Branch `app/filmhub-new-architecture` · HEAD `3aceff4` (unchanged)
Mode: UI implementation + fixture correction + independent QA + targeted Android TV validation + ADUI-B1 correction
**CLOSED within accepted scope**
Owner: Berkay · External Technical Director: ChatGPT · Local Task Orchestrator: DSH / Infron
DeepSeek V4.1 Flash (High)

## 1. Status

**ANIME-DETAIL-UI-001 — CLOSED WITHIN ACCEPTED NATIVE ANIME DETAIL PRESENTATION, SUMMARY VISIBILITY, D-PAD NAVIGATION AND TARGETED VALIDATION SCOPE.**

External Technical Director: **APPROVED FOR SCOPED CLOSURE**; Human Project Owner Berkay authorized it by
submitting the closure task. ADUI-B1 is recorded as **resolved within this scope**. The Product Owner role
remains suspended. This closure is **not** production playback authorization and **not** a system-wide
security certification.

## 2. Product objective and accepted outcome

The native Anime detail screen had to provide the same coherent Android TV experience as the existing
BESWatch Series detail (reference: the Law & Order Series detail), without inventing a new design language.
The accepted outcome is **structural alignment**, not pixel-identical parity:

- Compact upper hero: poster left; title, release information, IMDb-labelled rating, genre chips and a
  compact description right.
- Existing darkened/fading backdrop treatment; the lower browser region keeps its own readable surface.
- Measured synopsis overflow with a visible `Daha fazla` / `Daha az` affordance, available on first render
  without user interaction.
- Lower two-column browser: compact vertical member selector left, compact episode list right.
- Single-member Anime hides the member column and gives the episode pane the full width.
- Short or absent descriptions expose no toggle, and the hidden toggle is skipped by navigation.
- Observed Back and catalog focus restoration.

## 3. Implementation summary

- **Reuse:** `BeswatchSeriesControl`, `BeswatchSeriesDetailText`, the `beswatch_series_*` dimensions
  (340dp backdrop, 18dp gutter, 94×141dp poster, 27sp title, 92×52dp still), the backdrop shade/fade,
  surface, season and episode drawables, and the native `nextFocus*` link pattern. The TMDb activity was
  **not** duplicated and Anime does **not** depend on TMDb identity models.
- **Member column:** 154dp vertical selector with genuine `name · releaseInfo` labels (e.g.
  `Black Clover · 2017-2021`, `Black Clover 2nd Season · 2026-`), no derived numeric seasons, long labels
  wrapped to three lines with the full label exposed as content description, selected (red) and focused
  (white ring) states distinct.
- **Episode browser:** 280dp RecyclerView with compact rows — genuine episode marker/runtime/title, no
  per-row synopsis blocks, safe placeholder artwork, recycling guards (`generation`, `bindingAdapterPosition`,
  object identity), no fabricated still and no decorative My List action.
- **Identity/lifecycle:** raw provider and opaque episode identities preserved, `metadataGeneration` /
  `selectionGeneration` / `launchCommitted` guards retained, obsolete metadata and artwork rejected.
- **Accepted scope limitation:** `StremioMetaVideo` has no thumbnail field, so episode stills remain a safe
  placeholder; the model was not expanded in this package.

## 4. Complete validation history (historical failures preserved, never rewritten)

| Stage | Result |
|---|---|
| Initial developer validation | **67/70**, exit 1 — three NATIVE-graphics `requestFocus()` failures in `AnimeDetailsActivityTest` (lines 131/570/603) |
| Fixture-only correction | **25/25 PASS** — NATIVE render/measure assertions separated from LEGACY focus assertions (22 → 25 cases) |
| Initial independent QA | **73/73 PASS**, exit 0 (25 / 4 / 18 / 26) |
| Initial device validation | **ADUI-TV-02 FAIL**, **ADUI-TV-04 PARTIAL**; TV-01/03/05/06/07/08 PASS |
| ADUI-B1 production correction RED | **29 tests / 5 failures** (plus a 6-failure first attempt with a fixture focus-start issue) |
| ADUI-B1 developer GREEN | **30/30 PASS**, exit 0 |
| ADUI-B1 independent QA | **30/30 PASS**, exit 0 |
| ADUI-B1 targeted device revalidation | **TV-01…TV-04 PASS** |

**ADUI-TV-02 and ADUI-TV-04 are recorded as PASS after targeted device revalidation; their historical
FAIL/PARTIAL verdicts remain recorded** in `.gradle/adui001-tv-2026-12-17/EVIDENCE.md`.

No fresh combined 78-test run is claimed. The unaffected 48-test evidence remains historical; the corrected
class was rerun independently with 30 tests.

## 5. ADUI-B1 defect and correction

**Verified device defect:** on first entry the synopsis was truncated at two lines with no visible
`Daha fazla`, and `DOWN` from `‹ Geri` reached an invisible focus stop that expanded the description when
activated.

**Measured root cause:** the toggle was `VISIBLE` but measured **`0×0`** with `focusable=true`, because the
`GONE→VISIBLE` transition happened inside the layout pass after measurement. The `doOnLayout` callback had
run and passed its generation guard, so "the callback never ran" was **not** the mechanism, and a GONE view
accepting focus is **not** claimed.

**Correction:** measurement moved to a pre-draw listener with `summaryMeasurementPending` and
`summaryGeneration` guards; `summaryControlAvailable()` requires
`!pending && overflows && isVisible && width > 0 && height > 0`; `updateFocusLinks()` derives the toggle's
`isFocusable` and the `nextFocus*` links from that predicate; the listener lifecycle is bounded (removed on
measurement, on no-overflow, on re-render and in `onDestroy`); stale callbacks are rejected; no
`requestFocus` was added to layout callbacks; the forced-relayout test helper was removed.

## 6. Final device evidence

- **Device:** existing `Television_720p_API_30`, AOSP TV on x86, API 30, 1280×720, density 213.
- **Build:** incremental `:app:assembleDebug`, exit 0, **6.7 s** (no clean).
- **APK:** **16,351,155 bytes**, SHA-256 **`006C7BCDCD0CF9BC72CF3A46803D62B44ACC8535762BD4DD31F91A9AC945C315`**;
  local and installed `base.apk` hashes matched; `install -r` successful; signing identity and
  `firstInstallTime=2026-12-03 09:30:16` preserved.
- **Clock:** delta **0 s** before and after; `tools/fix-emulator-clock.ps1` not needed.
- **Data:** **12/12** user-data hashes unchanged (9 `shared_prefs` + DB main/WAL/SHM) before install, after
  install, after force-stop and after relaunch; provider registry unchanged.
- **Stability:** logcat 15:32:00–15:48:21 (7,016 lines): **0 FATAL, 0 ANR**, 0 SQLite/AtomicFile,
  0 SecurityException, 0 InflateException, **0 player Activity starts**.
- **ADUI-B1-TV results:** TV-01 **PASS** (first frame: two ellipsized lines, `Daha fazla` at
  `[222,288][335,328]` = 113×40 px, focusable and drawn, focus on `‹ Geri`); TV-02 **PASS** (visible toggle
  reached by `DOWN`, expand to `Daha az` and collapse back with focus retained, no invisible stop or trap);
  TV-03 **PASS** (member switch without prior activation recomputes overflow for the selected member, no
  stale toggle/description/rows, repeat catalog entry shows the toggle on first render); TV-04 **PASS**
  (One Piece single-member full-width pane; naturally observed short synopsis has no toggle and `DOWN` goes
  straight to the member).

Evidence directories: `.gradle/adui001-tv-2026-12-17/` and `.gradle/adui-b1-tv-2026-12-17/` (EVIDENCE.md,
build logs, screenshots, UI dumps, bounded logcat).

## 7. Remaining limitations (explicitly open)

- Runtime unavailable/error/empty device scenarios were **NOT RUN** (fault injection out of scope).
- Episode activation and playback were **NOT RUN**.
- No actual episode thumbnail model support.
- No Anime My List implementation.
- Kusuriya cosmetic synopsis ellipsis (stray `…` on the second collapsed line) — separate cosmetic backlog.
- `android:paddingHorizontal` requires API 26 while `minSdk` is 24 (inherited from the Series reference;
  gutter 0 on API 24–25) — separate compatibility backlog.
- Phone/tablet validation **NOT RUN**.
- NATIVE `resolvedDown` fixture artefact and a non-blocking test comment/code wording inconsistency.
- All previously accepted ANIME-SERIES-EXPANSION-001 limits and unresolved findings remain in force
  (depth 1, 4 discovered members, Kusuriya chain beyond the bounded traversal, N-1…N-5, the `loadManifest`
  Elvis issue, the three obsolete `AnimeEpisodeIdentityTest` fixtures).

Untested device scenarios are **not** classified as PASS.

## 8. Security and playback boundaries

`PlaybackCandidateProviders.production()` remains **null**. ANIME-PLAYBACK-001B and STREMIO-005B remain
**BLOCKED**. No change to SEC dispositions, playback authority, providers, transport, identity, grouping,
artwork loader, manifest, dependencies or persistence. No production playback readiness or system-wide
security certification is claimed.

## 9. Next planned backlog (recorded, not started)

- **ANIME-MULTI-HOP-EXPANSION-001** — safely bounded resolution of longer verified continuation chains
  (including Kusuriya where supported); no title-based heuristics, no arbitrary limit increases, no
  weakening of accepted evidence rules.
- **ANIME-HOME-ARTWORK-OBSERVATION** — determine whether the Home preview-rail placeholders are temporary
  loading states or a persistent artwork lifecycle issue; no implementation authorization yet.
- Cosmetic/backlog items above (Kusuriya ellipsis, API 24–25 padding, phone/tablet validation).
