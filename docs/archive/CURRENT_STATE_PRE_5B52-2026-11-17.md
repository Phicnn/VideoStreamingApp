# Current operational state

Updated: 2026-11-17. Read this compact record first; history is in `docs/archive/`.

## Checkpoint

- **Stage 5B.5.1 — dynamic multi-provider film sources and FilmDozu test — implemented and uncommitted.**
  No commit/push. Stop after 5B.5.1; **Stage 5B.6 and Stage 8 were not started**.
- WebView player-only flow, production Play, Media3, Room, favourites, navigation and
  `applicationId=com.yourname.app` are preserved.
- Scope: targeted source/decoder-adjacent tests, debug build and TV acceptance. Full 792 suite,
  lint and Release are **NOT RUN**.

## Source architecture

- `FilmSource` fields: `tmdbId`, `title`, `year`, `providerId`, `providerName`, `pageUrl`,
  `filmMatchVerified`, `playbackVerified`, `lastVerifiedAt`.
- Identity is `tmdbId:providerId`; it is not a URL or title identity. Multiple providers are
  allowed for one film, with one row per film/provider.
- `FilmSourceStore` is an atomic JSON SharedPreferences registry (`film_source_registry`). It is
  separate from the existing home-source registry; **no Room migration or new table** was added.
- `WebProviderProfile` profiles keep page and player hosts separate:
  - FullHD: page `.fullhdfilmizlesene.now`; player `rapidvid.org`.
  - FilmDozu: page `filmdozu.com`; observed player `vidmoly.net` redirecting to `vidmoly.biz`.
- New/unreviewed hosts are not trusted. URL host/path, HTTPS, userinfo/query/fragment rules are
  enforced per provider.
- Debug XML `web_page_*` remains only a legacy seed/regression source; it is no longer the only
  way to add a source.
- Debug `FilmSourcesActivity` supports add, validate/save, edit, delete and playback-status marking;
  it is `exported=false`. The WebView player is also `exported=false`.

## Verification model

- **FILM_MATCH_VERIFIED** means the page’s title/year matched the TMDb movie through the page
  validator (or a previously reviewed legacy page). Reachability alone is not enough.
- **PLAYBACK_VERIFIED** is separate and is only marked after a real debug player test. FilmDozu
  remains unverified because its embed failed.
- Source selection lists every source and disables entries without playback verification. No
  automatic fallback to another provider.

## Result matrix

| Criterion | Result |
|---|---|
| `MULTI_PROVIDER_MODEL` | **PASS** — two providers for TMDb 157336; separate URL policies/statuses |
| `SOURCE_ADD_EDIT_DELETE` | **PASS** — FilmDozu added/validated, FullHD edited, FilmDozu deleted on TV |
| `SOURCE_PERSISTENCE` | **PASS** — two records survived app restart before delete test |
| `SOURCE_SELECTION` | **PASS** — two-source selector; FilmDozu disabled while unverified, FullHD played |
| `FILM_MATCH_VERIFIED` | **PASS** — FullHD legacy and FilmDozu page title/year |
| FullHD `PAGE_LOADED` | **PASS** |
| FullHD `PLAYER_ONLY_VIEW` | **PASS** |
| FullHD `REAL_WEB_PLAYBACK` | **PASS** — real RapidVid video/audio |
| FullHD `REMOTE_CONTROL` | **PASS** — D-pad pause/resume |
| FullHD `BACK_AND_AUDIO_CLEANUP` | **PASS** — same detail; audio focus empty |
| FilmDozu `PAGE_LOADED` | **PASS** — correct page/title |
| FilmDozu `FILM_MATCH_VERIFIED` | **PASS** — saved as verified |
| FilmDozu `PLAYER_ONLY_VIEW` | **PASS** — direct vidmoly embed, no site chrome |
| FilmDozu `REAL_WEB_PLAYBACK` | **FAIL** — Vidmoly controls report **“Unable to play media.”** |
| FilmDozu `REMOTE_CONTROL` | **FAIL** — cannot reach playable media |
| FilmDozu `BACK_AND_AUDIO_CLEANUP` | **PASS** — Back returns to manager/detail; audio focus empty |

Both providers require a user Play tap on their embed. FilmDozu did not play, so no playback
verification was recorded and no fake success was produced. The final debug store contains the
reviewed FullHD source after the delete/edit acceptance sequence.

## Verification

- Targeted tests **28/28 PASS** (`FilmSourceStoreTest`, `FilmSourceValidatorTest`,
  `WebPageCatalogTest`, `WebPrototypeConfigTest`, `WebViewPrototypePolicyTest`,
  `TmdbMovieDetailsActivityTest`).
- `:app:assembleDebug` PASS; TV `emulator-5554`.
- Evidence: `phase5b51-tv-source-manager.png`, `phase5b51-tv-filmdozu-source.png`,
  `phase5b51-tv-source-selector.png`, `phase5b51-tv-fullhd-regression.png`,
  `phase5b51-tv-filmdozu-player.png`, `phase5b51-tv-filmdozu-error-ui.xml`.
- Full 792 suite, lint, Release, Pixel re-test, physical remote/TalkBack and QA/PO **NOT RUN**.

## Remaining risks / open

- FilmDozu/Vidmoly playback is not usable on this TV WebView; cause not yet isolated (codec/player
  compatibility). It must not be marked playback-verified.
- Provider definition is limited to reviewed built-in profiles; arbitrary new hosts are not
  accepted for security.
- Dynamic source registry is debug-facing; production enablement/UI remains closed.
- FilmDozu source was deleted during the delete test; re-add through the manager for a final
  two-provider store.
- Second provider Play tap remains required; no auto-start.
- AV1/TV limitation and real-provider Media3 remain unchanged; `REAL_PROVIDER_MEDIA3` **NOT RUN**.
- Full suite/Release/lint, release signing and QA remain for production acceptance.

## Reading

- Pre-5B.5.1 state: `docs/archive/CURRENT_STATE_PRE_5B51-2026-11-17.md`.
- Prior source/player evidence: `docs/evidence/phase5b5-*`; FilmDozu evidence `phase5b51-*`.
- `docs/VALIDATION_BACKLOG.md`, `docs/PROJECT_STRUCTURE.md`, `docs/archive/INDEX.md`.
