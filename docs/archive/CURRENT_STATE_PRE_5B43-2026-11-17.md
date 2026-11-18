# Current operational state

Updated: 2026-11-17. Read this compact record first; history is in `docs/archive/`.

## Checkpoint

- **Stage 5B.4.2 — controlled HLS master / Media3 compatibility probe — implemented and uncommitted.**
  No commit/push. Stop after 5B.4.2; **Stage 5B.5 and Stage 8 were not started**.
- WebView player-only flow, TMDb mapping, production Play, Room and user data are untouched.
- Scope: controlled HLS fixtures, relevant manifest tests, debug build and TV probe. Full 792 suite,
  lint and Release are **NOT RUN** this round.
- **No real provider master URL was supplied**, so no real-film Media3 playback was attempted. No
  token extraction, URL rewriting or protected-media access was performed.

## Controlled fixture

A test master was generated locally (not committed to app source) and served only for the TV probe:

- `#EXT-X-VERSION:7`, one `EXT-X-STREAM-INF` (1920×1080) and one separate
  `EXT-X-MEDIA:TYPE=AUDIO` rendition.
- AV1 Main 1920×1080; `CODECS="av01.0.08M.08,mp4a.40.2"`.
- Video and audio media playlists each have `EXT-X-MAP`; segments are `.jpg` names containing fMP4.
- Init segments contain `ftyp` + `moov`; media segments contain `moof`.
- No `EXT-X-KEY`.
- A same-structure H.264/AAC control was generated to isolate structure from AV1 decoder support.
- `.jpg` was tested with both `image/jpeg` and `application/octet-stream`; Media3 1.2.1 parsed the
  fMP4 payload in both cases when the test HTTP server supported range/concurrency. The initial
  single-thread no-range server produced an HTTP `unexpected end of stream`, not a codec failure.

## Result matrix

| Criterion | Result | Evidence |
|---|---|---|
| `MASTER_PLAYLIST_VALID` | **PASS — controlled only** | 3 manifest tests; ExoPlayer loaded master + both media playlists. Real provider master **NOT RUN**. |
| `VIDEO_TRACK_DETECTED` | **PASS** | AV1 track `video/av01`, `av01.0.08M.08`, 1920×1080; player also reported an ID3 metadata track. |
| `AUDIO_TRACK_DETECTED` | **PASS** | `audio/mp4a-latm`, `mp4a.40.2`, 1 channel; separate audio playlist loaded. |
| `AV1_DECODER_SUPPORTED` | **FAIL** | `MediaCodecList` returned **no** `video/av01` decoder; ExoPlayer marked the AV1 track `supported=false`. |
| `FMP4_JPG_SEGMENTS_SUPPORTED` | **PASS — controlled** | Audio-only and H.264 control loaded `.jpg` fMP4 segments; `EXT-X-MAP`/moof path worked. Real provider MIME/URL **NOT RUN**. |
| `MEDIA3_VIDEO_CONFIRMED` | **FAIL for AV1** | No AV1 first frame; audio-only progression. H.264 control reached `FIRST_FRAME` (separate control, not AV1). |
| `MEDIA3_AUDIO_CONFIRMED` | **PASS — controlled** | Audio-only HLS: `musicActive=true`, `audioTrack=true`, AudioTrack delivered frames; position advanced. |
| `MEDIA3_PLAYBACK_CONFIRMED` | **FAIL for AV1 master** | AV1 master reached `STATE_ENDED` with audio but `firstFrame=false`; video track unsupported. H.264 control played video+audio, but is not AV1/real-film success. |

Pause, resume and seek were exercised on the H.264 control (`PAUSE pos=1597`, `RESUME`, `SEEK`).
Audio/video sync was not quantitatively measured; only same-player track progression is known.

## Technical conclusion

- The controlled manifest/packet structure matches the user's reported HLS layout: separate audio
  rendition, fMP4 in `.jpg` segments, `EXT-X-MAP`, AV1 1080p, no key.
- Media3 1.2.1's HLS parser detects both AV1 video and AAC audio; the `.jpg` segment names/MIME do not
  by themselves prevent fMP4 extraction.
- The blocking failure on this **Android TV API 30 x86 emulator** is the missing AV1 decoder, not the
  HLS master or fMP4-jpg container.
- A real-film Media3 result is **NOT RUN**; the controlled HLS result is **not** real-film success.

## Verification

- `HlsManifestProbeTest`: **3/3 PASS** (`MASTER_PLAYLIST_VALID`, AV1/audio fields, map/jpg/KEY,
  AVC control).
- `:app:assembleDebug` PASS; TV `emulator-5554` probe.
- Evidence: `phase5b42-tv-av1-master.png` (decoder NONE, video/audio tracks, no first frame),
  `phase5b42-tv-avc-control.png`, `phase5b42-tv-avc-controls.png`,
  `phase5b42-tv-audio-only.png` (musicActive true).
- Local fixture servers were stopped after the probe; generated ffmpeg/test assets remain under
  `app/build/` and are not production dependencies.
- Full 792 suite, lint, Release, Pixel test, physical remote/TalkBack and QA/PO **NOT RUN**.

## Remaining risks / open

- **AV1 decoder is unavailable on the tested TV emulator**; a device with an AV1 decoder must be used
  for AV1 video confirmation.
- Real provider master URL, audio group, actual MIME headers, token lifetime and auth/referer rules
  remain **NOT RUN**; no real master was supplied.
- `.jpg` fMP4 support depends on correct HTTP range/concurrency behaviour; the initial test server
  lacked it and produced a misleading network error.
- Audio was confirmed on the controlled audio-only stream; AV1-master audio also played, but A/V
  sync was not quantitatively measured.
- Production Play remains closed; debug-only probe is exported.
- `usesCleartextTraffic=true` and direct `EXTRA_STREAM` hardening remain open.
- Debug APK remains debug-certificate-signed for personal install.

## Reading

- Pre-5B.4.2 state: `docs/archive/CURRENT_STATE_PRE_5B42-2026-11-17.md`.
- Prior 5B.4.1 player-only evidence: `docs/evidence/phase5b41-*`.
- `docs/VALIDATION_BACKLOG.md`, `docs/PROJECT_STRUCTURE.md`, `docs/archive/INDEX.md`.
