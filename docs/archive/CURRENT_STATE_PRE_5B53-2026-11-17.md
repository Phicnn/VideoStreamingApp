# Current operational state

Updated: 2026-11-17. Read this compact record first; history is in `docs/archive/`.

## Checkpoint

- **Stage 5B.5.2 — FilmDozu/Vidmoly diagnosis and source-verification split — implemented and uncommitted.**
  No commit/push. Stop after 5B.5.2; **Stage 5B.6 and Stage 8 were not started**.
- FullHD player-only flow, production Play, Media3/AV1 work, Room, favourites and
  `applicationId=com.yourname.app` are preserved.
- Full suite (792 baseline), lint and Release were **NOT RUN**.

## FilmDozu diagnosis

- Page: `https://filmdozu.com/film/yildizlararasi`; correct film/year.
- Player iframe `#video-frame` points to `vidmoly.net`, which redirects to `vidmoly.biz`.
- JW Player UI loads and reports duration 2:49:03.
- Embed config declares `androidhls: "true"` and `hlshtml: "true"`.
- Source is HLS: master `RESOLUTION=1600x900`, `FRAME-RATE=23.974`,
  `CODECS="avc1.640028,mp4a.40.2"`, SDR; variant is HLS v3 with **MPEG-TS** segments.
- HTTP checks: master **200**, variant **200**, first segment **200 `video/MP2T`**.
- TV WebView: **139.0.7258.158**; FullHD H.264/AAC Web playback works, so AVC/AAC codec
  capability is not the differentiator.
- The concrete failure is the WebView HLS/MPEG-TS playback path: the JW player relies on native
  Android HLS and no HLS.js fallback was observed; it shows **“Unable to play media.”**
- A standard Chrome page load was observed on Pixel, but a provider popup/preland interrupted the
  check; standard-browser playback is **NOT RUN**.
- Normal page and direct embed use the same Vidmoly/JW player configuration; no contradictory
  evidence was found. No token/cookie/signed query is recorded.

## FilmDozu classification

| Criterion | Result |
|---|---|
| `PAGE_LOADED` | **PASS** |
| `PLAYER_LOADED` | **PASS** — player UI/duration; media not playable |
| `PLAY_CLICK_ACCEPTED` | **FAIL** — play tap did not enter playback |
| `MEDIA_REQUEST_STATUS` | **PASS** — master/variant/segment HTTP 200 |
| `CODEC_SUPPORTED` | **PASS** for AVC High/AAC; HLS/MPEG-TS WebView pipeline **FAIL** |
| `VIDEO_FIRST_FRAME` | **FAIL** |
| `AUDIO_PLAYBACK` | **NOT RUN** — no confirmed content audio |
| `REAL_WEB_PLAYBACK` | **FAIL** |
| `REMOTE_CONTROL` | **NOT RUN** — no playable media |
| `BACK_AND_AUDIO_CLEANUP` | **PASS** — Back returns; audio focus empty |

FilmDozu is deleted in the final store after the 5B.5.1 delete acceptance; no fake record was
recreated. Current store has the reviewed FullHD source only.

## Source verification split

`FilmSource` now separates:

- `filmMatchVerified`
- `playbackUserConfirmed`
- `playbackTechnicallyConfirmed`
- `lastVerifiedAt`

- The old `playbackVerified` JSON is migrated to user-confirmed only; technical remains false.
- Manual “Oynatımı doğruladım (kullanıcı)” sets only the user field.
- Cross-origin video progress is not observable; technical confirmation is **NOT OBSERVED** and
  never inferred from page load, iframe presence, or manual confirmation.
- Source selection requires film match + user confirmation; technical status is displayed separately.
- Current FullHD status: `FILM_MATCH_VERIFIED PASS`, `PLAYBACK_USER_CONFIRMED PASS`,
  `PLAYBACK_TECHNICALLY_CONFIRMED NOT OBSERVED`.
- FilmDozu was never marked confirmed.

## FullHD regression

- Page loaded; player-only view; real video/audio; D-pad pause/resume; Back to the same detail;
  audio focus empty. All **PASS**.
- Source manager migration from v1 to v2 preserved FullHD user confirmation.

## Verification

- Targeted tests **29/29 PASS**, including v1→v2 store migration.
- `:app:assembleDebug` PASS; TV `emulator-5554`.
- Evidence: `phase5b52-filmdozu-diagnosis.txt`, `phase5b52-pixel-chrome-filmdozu.png`,
  `phase5b52-tv-fullhd-regression.png`; prior FilmDozu player/error evidence remains under
  `phase5b51-*`.
- Full 792 suite, lint, Release, physical remote/TalkBack and QA/PO **NOT RUN**.

## Remaining risks / open

- FilmDozu requires an HLS-capable player path (e.g. HLS.js/Media3) or a provider embed that does
  not rely on native WebView HLS; this stage did not add such a player.
- Standard-browser playback and normal-page-vs-embed playback remain **NOT RUN**.
- Technical playback observation is not implemented; user confirmation and technical observation
  must not be conflated.
- FilmDozu source is currently deleted; re-add via the manager if needed.
- Production source UI/store and real provider auth/token/session remain closed.
- AV1/TV and real-provider Media3 remain unchanged; `REAL_PROVIDER_MEDIA3` **NOT RUN**.
- Full suite/Release/lint, release signing and QA remain for production acceptance.

## Reading

- Pre-5B.5.2 state: `docs/archive/CURRENT_STATE_PRE_5B52-2026-11-17.md`.
- Diagnosis: `docs/evidence/phase5b52-filmdozu-diagnosis.txt`.
- Prior source evidence: `docs/evidence/phase5b51-*`.
- `docs/VALIDATION_BACKLOG.md`, `docs/PROJECT_STRUCTURE.md`, `docs/archive/INDEX.md`.
