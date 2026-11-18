# Current operational state

Updated: 2026-11-17. Read this compact record first; history is in `docs/archive/`.

## Checkpoint

- **Stage 5B.5 — general TMDb film → verified WEB page integration — implemented and uncommitted.**
  No commit/push. Stop after 5B.5; **Stage 8 was not started**.
- Player-only WebView, production Play, Media3/AV1 work, Room, favourites, navigation and
  `applicationId=com.yourname.app` are preserved.
- Scope: targeted mapping/security tests, debug build and TV acceptance. Full 792 suite, lint and
  Release are **NOT RUN** this round.

## General mapping architecture

- `WebPageCatalog` in main source reads four aligned resources:
  - `web_page_tmdb_ids`
  - `web_page_titles`
  - `web_page_years`
  - `web_page_urls`
- Main resources contain **no entries**. The debug resource overlay contains only explicitly
  reviewed entries; no new Room table and no production source-store change.
- A page is enabled only when **all** agree:
  - exact TMDb id
  - exact release year
  - exact normalized TMDb title or original title
  - HTTPS, trusted `.now` film host, `/film/` path, no userinfo/query/fragment
- There is no title-only or fuzzy fallback. Wrong id/title/year → Play stays disabled.
- `TmdbMovieDetailsActivity` sends both the verified TMDb id and exact URL in a package-scoped
  `WEB_PROTOTYPE` intent. The WebView re-resolves that TMDb id from the catalog and rejects any
  differing URL.

## Verified mappings

| Film | TMDb id | Page | Status |
|---|---:|---|---|
| Yıldızlararası | 157336 | `https://www.fullhdfilmizlesene.now/film/yildizlararasi-2/` | **Verified and played** |
| Tenet | 577922 | candidates `/film/tenet-fh/` returned **404** | **NOT RUN / no entry** |
| Aile Planı | — | fixture page URL returned **404** | **NOT RUN / no entry** |

Tenet detail opened in debug with **Oynat disabled**; no fake second mapping was added.

## Player-only behaviour (preserved)

- Fullhdfilm page is loaded invisibly; only the parent-owned provider iframe `src` is read.
- The WebView opens the provider embed (`rapidvid.org`) directly; site header/menu/search is absent.
- Default UI has no URL bar, debug buttons or status text.
- Back returns to the **same** `WebFilmDetailsActivity`/TMDb detail; audio focus is abandoned and
  the focus stack is empty.
- D-pad pause/resume works.
- The provider still requires a **second Play tap** after Oynat; one-tap autoplay is **NOT PASS**.

## Security

- `WebViewPrototypeActivity` is now `exported=false`; direct ADB launch is rejected with
  `SecurityException: not exported`.
- The WebView accepts only the catalog entry matching the supplied TMDb id **and** exact URL.
- Main navigation/content host is `.now`; player host remains `rapidvid.org`. No host is trusted
  automatically, and no wildcard/suffix matching is used.
- Popups, external/insecure navigation, mixed content, file/Content access and JavaScript bridges
  remain blocked/disabled. No Cloudflare/DRM bypass or token extraction.
- Media3 remains on 1.2.1; no AV1 build/upgrade in this stage.

## Verification

- Targeted tests: **21/21 PASS** across `WebPageCatalogTest`, `WebPrototypeConfigTest`,
  `WebViewPrototypePolicyTest`, `TmdbMovieDetailsActivityTest`.
- `:app:assembleDebug` PASS; TV `emulator-5554`.
- Real Interstellar flow: Oynat enabled → player-only embed → real video/audio → D-pad pause/resume
  → Back → same detail → audio focus empty.
- Evidence: `phase5b5-tv-play-enabled.png`, `phase5b5-tv-player-only-playback.png`,
  `phase5b5-tv-player-paused.png`, `phase5b5-tv-back-to-detail.png` in `docs/evidence/`.
- Full 792 suite, lint, Release, Pixel re-test, physical remote/TalkBack and QA/PO **NOT RUN**.

## Remaining risks / open

- Only **one** live film mapping is verified; a second verified page must be supplied/reviewed.
- Second provider Play tap remains required.
- Real provider URL/token/session lifetime and provider MIME/headers remain unverified.
- Production catalog is empty; production Play stays disabled.
- Debug `WebFilmDetailsActivity` is an exported test entry; release must not include it.
- Release/full-suite/lint and actual production signing remain for later acceptance.
- `usesCleartextTraffic` and direct `EXTRA_STREAM` hardening remain open.
- AV1/TV decoder limitation remains unchanged from 5B.4.3.

## Reading

- Pre-5B.5 state: `docs/archive/CURRENT_STATE_PRE_5B5-2026-11-17.md`.
- Prior player-only evidence: `docs/evidence/phase5b41-*`; HLS/AV1 evidence: `phase5b42-*`,
  `phase5b43-*`.
- `docs/VALIDATION_BACKLOG.md`, `docs/PROJECT_STRUCTURE.md`, `docs/archive/INDEX.md`.
