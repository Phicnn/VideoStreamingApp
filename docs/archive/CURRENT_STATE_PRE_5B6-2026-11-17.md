# Current operational state

Updated: 2026-11-17. Read this compact record first; history is in `docs/archive/`.

## Checkpoint

- **Stage 5B.5.3 — SITE_SOURCE discovery, automatic movie page search, and shared player strategies — implemented and uncommitted.**
  No commit/push. Stop after 5B.5.3; **Stage 5B.6 and Stage 8 were not started**.
- FullHD player-only flow, FilmDozu diagnosis, Media3/AV1 work, Room, favourites, navigation and
  `applicationId=com.yourname.app` are preserved.
- Full suite (792 baseline), lint and Release were **NOT RUN**.

## Site sources and discovery

- SITE_SOURCE fields: `sourceId`, `providerId`, `siteName`, `baseUrl`, `enabled`,
  `discoveryCapability`, `playerCapabilities`, `allowedHosts`, `lastCheckedAt`.
- Sites are stored in the separate `site_source_registry` SharedPreferences document; max 10.
  No Room change/migration.
- FullHD is saved as AUTOCOMPLETE with reviewed page hosts; FilmDozu as HTML_SEARCH. An unknown
  host is saved as UNSUPPORTED and is never auto-trusted.
- Discovery reuses `WebDiscoveryCoordinator` limits: max 10 sources, 4 concurrent, one host lock,
  15-second deadline. No guessed slugs are recorded.
- FullHD discovers through its public autocomplete result (`dizilink` from the provider); FilmDozu
  discovers through its `/ara?q=` result cards. Search/page discovery is not playback proof.
- Discovered film rows are `origin=DISCOVERED`; an existing manual row for the same provider is
  preserved and never silently replaced. Discovered rows keep user/technical confirmation only
  when the URL is unchanged.

## Live acceptance

- Added only base sites on TV: `https://www.fullhdfilmizlesene.now` and `https://filmdozu.com`.
- “Kaynaklarda Ara” found both:
  - `https://www.fullhdfilmizlesene.now/film/yildizlararasi-2/`
  - `https://filmdozu.com/film/yildizlararasi`
- FilmDozu was auto-populated as `DISCOVERED · HTML_SEARCH`.
- FullHD was found but the existing manual row was preserved; discovery reported that fact.
- After restart, both SITE_SOURCE rows and both film-source rows remained.
- Player strategy selected for both reviewed profiles: **WEBVIEW_EMBED**. No direct authorised
  media URL exists for a Media3 strategy in these tests.

## Result matrix

| Criterion | Result |
|---|---|
| `SITE_SOURCE_ADD` | **PASS** — two base sites, no film URLs entered |
| `SITE_SOURCE_PERSISTENCE` | **PASS** — survived restart |
| `AUTOMATIC_MOVIE_SEARCH` | **PASS** — live FullHD autocomplete + FilmDozu HTML search |
| `FILM_PAGE_DISCOVERED` | **PASS** — exact canonical URLs |
| `FILM_MATCH_VERIFIED` | **PASS** — title/year matching; no guessed slug |
| `FILM_SOURCES_AUTO_POPULATED` | **PASS** — FilmDozu auto row; FullHD manual preserved by design |
| `MULTI_PROVIDER_DISCOVERY` | **PASS** — both sites found |
| `PLAYBACK_STRATEGY_SELECTION` | **PASS** — WEBVIEW_EMBED for reviewed profiles; FilmDozu incompatibility remains |
| `FULLHD_PLAYBACK_REGRESSION` | **PASS** — real video/audio, D-pad, Back, audio cleanup |
| `FILMDOZU_COMPATIBILITY` | **FAIL** — Vidmoly HLS/MPEG-TS cannot play in TV WebView 139; “Unable to play media.” |
| `TV_REMOTE_AND_BACK` | **PASS** — FullHD; FilmDozu Back/cleanup pass, remote not runnable without media |

## FilmDozu compatibility detail

- Player is JW Player with `androidhls=true`; source is HLS v3 MPEG-TS, 1600x900 AVC High + AAC.
- Master/variant/first segment HTTP 200; duration displays (2:49:03), but no first frame/audio.
- The failure is the WebView HLS/MPEG-TS playback path; AVC/AAC codec support is not the blocker
  (FullHD H.264/AAC plays). No HLS.js fallback observed.
- `PLAYBACK_USER_CONFIRMED` and `PLAYBACK_TECHNICALLY_CONFIRMED` remain false for FilmDozu.
- Standard-browser and normal-page-vs-direct playback remain **NOT RUN**.

## Verification

- Targeted tests **59/59 PASS** across source/site/discovery/policy/detail classes, including
  site persistence, live-adapter parsers, auto persistence, and manual-row preservation.
- `:app:assembleDebug` PASS; TV `emulator-5554`.
- Evidence: `phase5b53-tv-discovery-report.png`, `phase5b53-tv-site-sources.png`,
  `phase5b53-tv-auto-sources.png`, `phase5b53-tv-source-selector.png`,
  `phase5b53-tv-fullhd-regression.png`; FilmDozu diagnosis under `phase5b52-*`.
- Full 792 suite, lint, Release, physical remote/TalkBack and QA/PO **NOT RUN**.

## Remaining risks / open

- HLS-capable WebView/player path is still needed for FilmDozu; no new player was added here.
- Unknown/custom sites are UNSUPPORTED by design; no per-site adapter or arbitrary host trust.
- Site edit/delete and enable/disable UI exists; only add/persistence was exercised on TV.
- FilmDozu HLS/browser/normal-page comparisons remain open.
- Production site-source UI, real provider auth/token/MIME, and general production Play remain closed.
- AV1/TV and real-provider Media3 remain unchanged; `REAL_PROVIDER_MEDIA3` **NOT RUN**.
- Full suite/Release/lint and release signing remain for 5B.6 acceptance.

## Reading

- Pre-5B.5.3 state: `docs/archive/CURRENT_STATE_PRE_5B53-2026-11-17.md`.
- Discovery evidence: `docs/evidence/phase5b53-*`; FilmDozu diagnosis `phase5b52-filmdozu-diagnosis.txt`.
- `docs/VALIDATION_BACKLOG.md`, `docs/PROJECT_STRUCTURE.md`, `docs/archive/INDEX.md`.
