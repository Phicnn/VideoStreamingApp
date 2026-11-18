# Current operational state

Updated: 2026-11-17. Read this compact record first; history is in `docs/archive/`.

## Checkpoint

- **Stage 5B.4.3 — AV1 decoder/performance investigation — implemented and uncommitted.**
  No commit/push. Stop after 5B.4.3; **Stage 5B.5 and Stage 8 were not started**.
- WebView player-only flow, production Play, TMDb mapping, Room/favourites/navigation and
  `applicationId=com.yourname.app` are untouched.
- Scope: related HLS/decoder tests, debug build, TV and Pixel emulator probes. Full 792 suite,
  lint and Release are **NOT RUN** this round.

## Result matrix

| Criterion | Result | Evidence |
|---|---|---|
| `HARDWARE_AV1_AVAILABLE` | **FAIL** | TV API 30 x86 and Pixel API 35 x86_64 expose no hardware `video/av01` decoder. |
| `SOFTWARE_AV1_AVAILABLE` | **FAIL for TV; PASS on Pixel platform only** | Pixel API 35 has `c2.android.av1-dav1d.decoder` / `c2.android.av1.decoder`; TV has none. Official `Libdav1dVideoRenderer` was **not integrated**. |
| `AV1_FIRST_FRAME` | **PASS on Pixel; FAIL on TV** | Pixel software dav1d `FIRST_FRAME`; TV has no decoder and no first frame. |
| `AV1_AUDIO_PLAYBACK` | **PASS — controlled** | TV AV1 master audio and Pixel AV1 audio: `audioTrack=true`, `musicActive=true`, AudioTrack frames. |
| `AV1_1080P_PERFORMANCE` | **FAIL** | Pixel software decode: screenshot **~6.4 fps**, 20 frames in ~3 s, later **50 dropped frames**, repeated audio underruns. Not smooth. |
| `H264_REGRESSION` | **PASS** | TV H.264/AAC fMP4 `.jpg` control: `FIRST_FRAME`, video/audio tracks, 40 rendered frames, playing. |
| `REAL_PROVIDER_MEDIA3` | **NOT RUN** | No real provider master URL; real WebView codec is not verified. |

## Official Media3 AV1 extension evaluation

- Official source: `androidx/media/libraries/decoder_av1` → `Libdav1dVideoRenderer`.
- **`androidx.media3:media3-decoder-av1` is not published on Google Maven**: requested 1.9.0 POM/AAR
  returned HTTP 404. It must be built from AndroidX source.
- Official README requires:
  - Android **NDK r27** (tested version)
  - Meson, Ninja, nasm, CMake
  - Linux/macOS host; clone `cpu_features` and `dav1d`; run `build_dav1d.sh`
  - Native `.so` per ABI, then package the extension module.
- Current host has **no NDK, CMake, Meson, Ninja or nasm**; Docker is stopped and no usable Linux
  distro is present. A native build was **not attempted** rather than risking an unreviewed upgrade.
- Media3 **1.2.1** is the app baseline; `Libdav1dVideoRenderer` belongs to the later 1.9.0 line.
  Moving only a debug dependency would still require aligning Media3 modules, compileSdk/tooling and
  native ABI packaging; APK growth from native dav1d libraries was **not measured**.
- **No unconditional Media3 upgrade was made.** Production/release remains on 1.2.1.
- What did work is the **platform software decoder already present on Pixel API 35**; it is not the
  official Media3 extension and is absent on the TV image.

## Performance detail (Pixel API 35, controlled AV1 1080p + AAC)

- Decoder: `c2.android.av1-dav1d.decoder`
- First frame: present
- Screenshot: `state=3 pos≈2944/6000`, `fps=6.4`, `frames=20`, `musicActive=true`
- Logs: `DROPPED_FRAMES=50 elapsedMs=5395`; multiple `AUDIO_UNDERRUN` events
- Conclusion: **not smooth enough for 1080p PASS**. Track detection/first frame alone is not playback
  success.

## TV result

- AV1 track detected (`av01.0.08M.08`, 1920×1080) but `supported=false`.
- `AV1 decoders=NONE`; app displays:
  `ERROR=AV1 decoder yok: cihaz video/av01 desteklemiyor.`
- Audio continued (`musicActive=true`), no video first frame.
- H.264/AAC control on the same TV played with `FIRST_FRAME` and rendered frames.

## Verification

- `HlsManifestProbeTest` **3/3 PASS** (master fields, separate audio, map/jpg/no-key, AVC control).
- `:app:assembleDebug` PASS; TV `emulator-5554` and Pixel `emulator-5556` probes.
- Evidence: `phase5b43-tv-av1-unavailable.png`, `phase5b43-pixel-av1-platform.png`,
  `phase5b43-pixel-av1-performance.png`, `phase5b43-tv-h264-regression.png` in `docs/evidence/`.
- Controlled AV1/AVC fixtures and local HTTP servers were test-only and stopped; generated assets
  remain under `app/build/`, not production source.
- Full 792 suite, lint, Release, physical remote/TalkBack, independent QA/PO **NOT RUN**.

## Remaining risks / open

- TV has no AV1 decoder; a native dav1d extension build or an AV1-capable device is required.
- Pixel platform software AV1 has poor 1080p performance (dropped frames/audio underruns); do not
  treat it as a production-quality decoder.
- Real provider master/codec/MIME/session remains unverified; **REAL_PROVIDER_MEDIA3 NOT RUN**.
- Audio/video sync was not quantitatively measured.
- Media3 1.9.0 migration/compileSdk/NDK/native APK-size impact remains an open engineering decision.
- Debug probe is exported; `usesCleartextTraffic` and direct `EXTRA_STREAM` hardening remain open.
- Debug APK is debug-certificate-signed for personal install.

## Reading

- Pre-5B.4.3 state: `docs/archive/CURRENT_STATE_PRE_5B43-2026-11-17.md`.
- Prior HLS probe: `docs/evidence/phase5b42-*`; H.264 control remains the regression reference.
- `docs/VALIDATION_BACKLOG.md`, `docs/PROJECT_STRUCTURE.md`, `docs/archive/INDEX.md`.
