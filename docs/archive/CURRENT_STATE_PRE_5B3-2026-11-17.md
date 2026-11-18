# Current operational state

Updated: 2026-11-17. Read this compact record first; history is in `docs/archive/`.

## Checkpoint

- **Stage 5B.2 — WEB movie integration technical prototype — is implemented and uncommitted.**
  No commit/push was made. Stop after 5B.2; **Stage 8 was not started**.
- **Install identity:** `applicationId = "com.yourname.app"`; `namespace = "com.beswatch.app"`.
  BESWatch branding, Room v1 favourites/progress, Media3/resolver, source management and signing
  identity are preserved.
- Previous baseline **771/771** tests remains; **18 new tests** bring the suite to **789/789 PASS**,
  93 classes, 0 failures/errors/skips.

## Implemented in 5B.2

- **Read-only fullhdfilm discovery adapter** (debug prototype only): normal HTTPS GET to
  `www.fullhdfilmizlesene.now` autocomplete, strict host allowlist, no redirects, no page/embed/scx
  fetch, no JavaScript, no proxy, no Cloudflare fallback. It parses `baslik/altbaslik/yil/dizilink/
  prefix` and rejects ambiguous/wrong-year rows. The live attempt reached the site but received
  **HTTP 403 + Cloudflare challenge**; it reported `ERROR` and Play stayed disabled. No bypass was
  implemented.
- **Controlled end-to-end prototype:** `PrototypeMovieDetailsActivity` (debug only) shows a real
  TMDb movie detail, runs a deterministic fixture discovery, creates a `PlaybackCandidate`, resolves
  a **controlled HLS test asset** (`test-streams.mux.dev`), and reaches Media3
  `PLAYBACK_CONFIRMED`. TV and Pixel 8a both confirmed. This is not a fullhdfilm media stream.
- **Security fix:** new `PlaybackHostRegistry` requires each resolver's candidate + resolved hosts to
  be an explicit exact-host subset. A resolver can no longer add a new CDN host by returning it.
  Unknown resolver, extra host, wildcard/scheme/path hosts are rejected with `SECURITY`. Production
  has no host grant.
- **Fallback:** existing controlled candidate flow verified on TV: bad MP4 failed with `NETWORK`,
  second candidate resolved and reached `PLAYBACK_CONFIRMED`. The existing 3-candidate session cap
  and priority ordering are unchanged.
- **Production Play remains disabled:** normal `TmdbMovieDetailsActivity` still has empty discovery
  adapters and `PlaybackCandidateProviders.production() == null`; the debug prototype activity and
  its resolver are absent from the release APK. `am start` of the debug activity on release fails
  with component-not-found.
- No user favourites, Room data, or episode progress were changed by the prototype. The movie
  prototype writes no episode progress; controlled TV/phone playback was confirmed without a
  production source.

## Verification

- **789/789 unit tests PASS**, 93 classes; 18 new tests cover host authorization, exact/fuzzy
  title-year matching, wrong-year/unrelated rejection, fixture discovery, controlled candidate,
  host-subset enforcement, and foreign-source rejection.
- `:app:assembleDebug` PASS: **11,070,577 bytes**.
- `:app:assembleRelease` PASS: unsigned **8,548,484 bytes**.
  Signed personal [BESWatch.apk](BESWatch.apk): **8,654,947 bytes**, SHA-256
  `B46BF05A40D3D1E686D3DADA8D831B803AC74876B3BF092E3A11FF39A0422ED5`.
- `:app:lintDebug` PASS: **0 errors, 194 warnings**.
- Release installed with `adb install -r` on TV `emulator-5554` and Pixel 8a `emulator-5556`;
  `firstInstallTime` preserved. Normal Home and phone Listem (1 existing favourite) verified.
- Debug prototype:
  - TV and Pixel fixture flow: TMDb detail → **Kontrollü Prototip** source found → Play enabled →
    Media3 first frame → `PLAYBACK_CONFIRMED` (`positionMs=753` TV, `590` phone).
  - TV live mode: TMDb **Interstellar** detail loaded; fullhdfilm autocomplete returned **403
    Cloudflare challenge**; source row `Kaynak keşfi tamamlanamadı`, Play disabled, no media request.
  - TV fallback: `controlled-bad-mp4` failed, `controlled-mp4-fallback` confirmed (`1061 ms`).
- Evidence: `phase5b2-tv-fixture-detail.png`, `phase5b2-tv-prototype-playing.png`,
  `phase5b2-phone-prototype-playing.png`, `phase5b2-tv-live-discovery.png`,
  `phase5b2-release-emulator-*-home.png`, `phase5b2-release-production-play-disabled.png` in
  `docs/evidence/`.

## Remaining risks / not run

- **Real fullhdfilm media playback is NOT RUN:** site returns Cloudflare 403; no authorised stream,
  no bypass/proxy, no page/scx extraction. Real provider E2E remains unavailable.
- **Live fullhdfilm discovery is BLOCKED** by Cloudflare in this environment. The parser/matcher is
  fixture-tested only; no live FOUND result was observed.
- Direct `EXTRA_STREAM` mode still accepts user-entered HTTP URLs and does not use the new host
  registry; the resolved prototype path is protected, direct mode was not migrated in 5B.2.
- Production provider/resolver/host grants remain empty; no production Play enablement.
- Physical remote/TalkBack, independent QA/PO, real authorized episode/media remain NOT RUN.
- `usesCleartextTraffic=true` remains OPEN; `fullhdfilmizlesene.now` access is Cloudflare-gated.
- `BESWatch.apk` is debug-certificate-signed for personal install, not a Play/production key.

## Reading

- Pre-5B.2 state: `docs/archive/CURRENT_STATE_PRE_5B2-2026-11-17.md`.
- Open requirements/evidence: `docs/VALIDATION_BACKLOG.md`, `docs/PROJECT_STRUCTURE.md`,
  `docs/archive/INDEX.md`.
