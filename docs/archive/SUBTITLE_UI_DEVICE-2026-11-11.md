# Subtitle panel — TV device evidence (2026-11-11)

Scope: redsigned subtitle panel in `ArchivePlayerActivity` / `PlayerTrackControls`, verified on
`emulator-5554` (Television_720p_API_30, 1280x720, density 213), APK `app-debug.apk` 10,202,062 bytes.

Session path: Home → Continue card "His Girl Friday" → player → tracks button → Altyazılar.
Local Wyzie proxy was already listening on `127.0.0.1:8787`; `WYZIE_LOCAL_SUBTITLES=true`.

## Observed (PASS)

- Panel hierarchy renders: `‹ Altyazılar`, **ALTYAZI SEÇİMİ** (Kapalı / Otomatik / selected file + ✓ /
  Altyazı Ara), **YAZI BOYU** (Küçük/Orta/Büyük), **ARKA PLAN** (Siyah/Şeffaf) and the auto-save note.
- **Altyazı Ara** triggered the real search; six Turkish SRT results were listed in the same popup.
- Selecting the second result downloaded it, restored playback at the same position, reopened the panel
  with the new release name + ✓, and the video rendered the downloaded subtitle (`En iyilerden.`).
- **Büyük + Siyah**: selectable state highlighted and the live cue became visibly larger with a black box.
- **Küçük + Şeffaf**: selection highlighted; cue rendered smaller without a background box (later frames).
- Fullscreen (resize/fill) kept the panel bounded and the same rows selectable.
- Opening another film ("Charlie Chaplin Festival") shows **Otomatik ✓** and no previous file name;
  Büyük/Siyah preferences persisted across the video change.
- Back closes the popup stage-by-stage (panel → categories → closed); no crash in `AndroidRuntime`.

Screenshots (ignored build artifacts): `app/build/sub-panel1.png`, `sub-search-results.png`,
`sub-panel-after-select.png`, `sub-panel-big-black.png`, `sub-big-black.png`,
`sub-panel-small-transparent.png` (attempt), `sub-small-transparent.png`, `sub-fullscreen-panel2.png`,
`sub-chaplin-panel2.png`, `sub-cue2.png`.

## Not verified

- Phone-sized player: after `wm size 540x960` / `wm density 240` the player surface rendered correctly
  but the simulated TV emulator did not reliably deliver taps to the track button; the panel could not
  be reached. Covered by the Robolectric narrow-window test instead (`w320dp-h640dp-port`, PASS).
- Physical remote key timing, TalkBack and subtitle clearance above the visible control bar.
- The short attempt to set Küçük/Şeffaf before reopening the panel clicked the video instead; the
  final state was re-applied through the panel and captured.

## Follow-up

Keep `VALIDATION_BACKLOG.md` §12 open for phone-device and physical-remote checks. The emulator was
restored to 1280x720 / density 213 after the session.

## Sizing correction after the first session (same day)

The first device pass showed Medium being too large and Large overflowing. Fix: fractions reduced to
0.025 / 0.032 / 0.040 of the player height with a 14–44 dp clamp, fixed-pixel text size, 24 dp horizontal
gutters and a small bottom fraction; the size is re-applied on every player layout change.

Re-checked on His Girl Friday with the same downloaded cue:
- Medium: two-line cue fits inside the video, no edge clipping (`size-medium2.png`, `size-medium-final.png`).
- Large: cue grows modestly and still fits (`size-large.png`).
- Small: clearly smaller and fully inside the frame (`size-small.png`).
- The panel shows the selected size with the white outline (`size-panel-small.png`).

## Position correction (same day)

The user asked for the cue to sit at the bottom of the picture instead of floating higher. Bottom pad was
changed from 0.12 to **0.03** and the 8 dp bottom view padding removed. Device re-check on His Girl Friday
shows the cue immediately above the lower frame edge (`subtitle-low3.png`), with the new size still fitting.
