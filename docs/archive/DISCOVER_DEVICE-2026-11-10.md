# Keşfet-only TV device review — 2026-11-10

## Authorization, artifact and scope

- User requested device testing/review of **Keşfet only**, to identify missing work. Root ran the
  bounded manual device review; no specialist Tester/QA/PO session or independent gate was started.
- Existing visible `Television_720p_API_30`, `emulator-5554`: 1280×720 pixels, density 213.
  Installed `base.apk` SHA-256 matched the last built artifact:
  `29A95034D6FF64718C7EDECCE1AD601D5C09C9B2E8C8CBF0A82E9B2F0C6B2A37`.
- Started in an already-open/warm Keşfet screen, using existing registered data. No cold restart,
  new APK, production/test edits, registry changes, data clear, network toggles or credentials output.
- Used actual screenshots and `uiautomator` focused-node queries after actions; synthetic D-pad
  injection alone was not treated as proof of where focus landed. More was deliberately tested by
  a tap, separately from D-pad paths. Only brief Details entry/Back was used to test Keşfet return;
  Details contents, player, Movies/Series, Settings and other modules were not reviewed.
- Device UTC time at start: `2026-11-10 07:47:28`. Local ignored evidence directory:
  `.gradle/discover-device-20261110/` (XML/PNG frames, capture.ps1 and AndroidRuntime log).

## Observed behaviour

| Check | Result | Evidence / limit |
| --- | --- | --- |
| Genre arrows vs OK | PASS | `genre-dram-focus.xml` kept Tümü selected while Dram focused; `genre-dram-selected.xml` selected Dram and changed rows. |
| Genre Down / grid Up | PASS | `genre-down-grid.xml` focused Sex Madness; `up-selected-genre.xml` returned to Dram. |
| Card horizontal navigation and Details Back | PASS | Right focused Sita Sings the Blues; Details opened; `detail-back.xml` restored that same card and Dram filter. |
| All-genres panel / Back | PASS | `genres-panel-open.xml/png` focused Dram ✓ in right panel; `genres-panel-back.xml` returned to Tüm türler. |
| Panel Tümü applies | PASS | `drawer-all-focus.xml` then `drawer-all-applied.xml` reset results and closed panel to its trigger. |
| Multirow D-pad scrolling | PASS for sampled rows | `paging-down*.xml`, `paging-end*.xml`: sequential cards reached through multiple rows without leaving Keşfet. Not whole-catalogue exhaustion. |
| Left boundary enters selected navigation route | PASS | `pure-down-card.xml` Tarzan and the Green Goddess → `pure-left-boundary.xml` Keşfet rail. |
| Return from rail to last content context | NEEDS IMPROVEMENT | Right returned to Dram pill in `pure-right-content.xml`, rather than the prior card. Scroll position and Tümü filter stayed unchanged. |
| More loading and viewport | PARTIAL | A tap on visible More showed `catalogMoreLoading` then More returned. `more-loading.xml/png`, `more-after.xml/png` kept the same visible titles/location. Actual appended count/new tail rows were not measured; no paging-success claim from the spinner alone. |
| Touch/mouse → D-pad focus recovery | ISSUE OBSERVED | After tapping More, first Down focused Ana Sayfa rail while Keşfet stayed open (`after-load-dpad.xml`). Initial touch/no-focus screen also did this (`down1.xml`). This is mixed input evidence, not proof of failure on a physical D-pad-only TV. |
| Crash monitoring | No crash observed | AndroidRuntime error capture contains only buffer headers; app remained CatalogHomeActivity. Does not prove every error path safe. |

## Prioritized findings / suggested work (no fixes made)

1. **Focus return:** preserve the last Keşfet card on rail Right return; recover focus into current
   content after touch-to-D-pad transition instead of Ana Sayfa. Keep pure D-pad and mixed-input
   evidence distinct in follow-up regression checks.
2. **Keşfet layout differs from the approved movie/series design:** five columns of short landscape
   images and wide empty gutters; brand + explanation + heading + repeated Tümü/Filmler/Diziler row
   consume vertical space. This is current scoped behaviour, not evidence the movie/series-only
   implementation failed. Suggest opt-in six 2:3 posters and compact Keşfet header.
3. **Genre overflow:** many inline genres require repeated Right presses before Tüm türler is
   visible. Dram selection can scroll offscreen. Suggest compact quick choices with an always-easy
   all-genres trigger and visible current selection, matching the proposed design.
4. **Artwork/title quality:** several source images look like video/title frames instead of posters;
   long visible titles ellipsize. HLS test-stream item has a fallback illustration/technical title.
   Suggest ensure late metadata poster results update displayed cards when actually available, retain
   truthful fallback, and provide a readable full-title affordance on focus. No live TMDB response
   was separately inspected, so missing match/download vs refresh cause is not established here.
5. **Repeated title:** Dram shows Sex Madness twice in the same visible grid (`genre-dram-selected.png`).
   Determine whether identities are the same film, variants or separate entries before grouping;
   do not deduplicate unrelated works by title alone. Make variants/sources distinguishable if retained.
6. **More affordance:** the persistent circle conveys direction but no visible loaded/total/new-item
   count. Consider clearer incremental-loading feedback and easier remote access/autoload policy;
   do not invent a total when the provider cannot supply one.

## Unexecuted / remaining boundaries

- Cold first-entry/loading race, empty/offline/error/Retry injection, TTL expiry, exhaustion/rate-limit
  boundaries, actual appended-item count, D-pad-only navigation all the way to the More button and
  physical remote/hardware were NOT RUN. No phone/TalkBack/PO review or separate TMDB auth check.
- No Movie/Series device acceptance is inferred. Earlier 47 unit checks remain a separate artifact
  and scope from this manual review; no extra Gradle tests or build were run here.
- App left on Keşfet with Tümü selected and grid at the top (`final-discover.xml/png`), resumed
  CatalogHomeActivity. Existing user data preserved; no playback started, no code fixes or commit.
