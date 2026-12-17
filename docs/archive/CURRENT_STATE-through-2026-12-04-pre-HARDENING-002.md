# Current operational state

Updated: 2026-12-04. Read this record first; history is in `docs/archive/`.

## WORKFLOW-002 — models and targeted checks (2026-12-03, unchanged)

- Orchestrator/Analyst/Developer/docs: `infron/moonshotai/kimi-k3.1-pro:free`.
- Independent Tester: `opencode-go/deepseek-v4.1-flash` (no `1017` suffix). The DSH subagent
  allow-list still rejects `opencode-go`; the independent route runs through a separate OpenCode
  CLI session with the real model (observed again in HARDENING-001, exit 0). PO suspended.
- RAPID DEVELOPMENT MODE: targeted unit/build/device checks after every behavior change; a fresh
  Tester per correction; full suite/lint/Release only when concretely required.

## DATA-SAFETY-001 — mandatory safeguards (2026-12-03 + TV-DATA-BASELINE)

- No uninstall/Clear Data/AVD wipe; updates only via `install -r`; STOP on signature/install
  errors. No automatic reset/repair of user sources, history, favourites, Room, preferences,
  progress. No Git reset/clean/stash/bulk rollback.
- **TV-DATA-BASELINE (new):** before and after any TV operation that must not change data, record
  the store document's SHA-256 and record count and compare; report hashes/counts only.
- The TV source-loss cause (SOURCE-003; `firstInstallTime=2026-12-03 06:30:16` fresh install)
  remains unproven; FullHD/Diziyou/FilmDozu remain code profiles, not installed sources. Pixel
  AVD is not started without approval.

## HARDENING-001 — Stremio data safety + BUL-19 verification (2026-12-04)

- **BUL-18 (store guard) IMPLEMENTED by Kimi:** `StremioAddonStore` now mirrors the
  `FilmSourceStore` fail-closed pattern — tolerant display `read()` vs strict `readForWrite()`;
  corrupt JSON, unreadable non-String values, invalid entries and documents over the 256 KiB
  ceiling REJECT every mutation (`addOrReplace`/`setEnabled`/`remove`) and leave the original
  bytes untouched; one companion-object lock serializes cross-instance read-modify-write. No
  format/migration/count-limit change; no auto-repair; URLs never logged.
- **BUL-19 CLOSED as a Stage-5 review artifact:** byte-level verification shows proper UTF-8
  `"türk"` (U+00FC; `74 C3 BC 72 6B`) in `StremioClient`/`StremioSubtitlesSupport`; the reported
  `"tÃ¼rk"` was a console-encoding artifact. No production change was made for BUL-19.
- **Independent DeepSeek TESTED (separate OpenCode run, `deepseek-v4.1-flash`, exit 0):**
  `StremioAddonStoreTest` **12/12 PASS**, `StremioTurkishSubtitleTest` **3/3 PASS**,
  0 failures/errors/skipped, `BUILD SUCCESSFUL` (XML in `app/build/test-results/`, copies in
  `.gradle/harden001/`). Turkish-first ordering before the 50-result cap is proven (60 English +
  4 Turkish → all 4 Turkish on top). No correction round was needed.
- Earlier HARDENING-001 Debug APK: **13,380,841 B**, SHA-256
  `19963593B4027B13FD07A279EE4AF0A00001AE703B84D308DCD64E898233DA7B`, installed with `install -r`
  on `emulator-5554`: **Success**. Data preserved: `stremio_addons.xml` SHA-256
  `96ef90c80fac6edbfcde5e23901c18baaa6de55e3226608d7a91587deadacf34` and **3 add-on records**
  identical before/after; `film_source_registry.xml`/`source_registry.xml` hashes unchanged;
  `firstInstallTime=2026-12-03 06:30:16` preserved.
- Non-blocking LOW observations recorded for a future maintenance round: `contains("turk")`
  also matches "Turkmen"-style labels; `remove()` returns true for absent URLs; strict decode
  lacks the FilmSourceStore duplicate-identity check.
- HEAD `3aceff4`; current `git status` snapshot: 83 entries including untracked package groups;
  earlier work is retained. No reset/clean/stash/commit/push.

## Current implemented app and latest evidence

- Normal flow is BESWatch → TMDb/detail → native Media3. `DirectWebPlayerActivity` stays a
  diagnostic/fallback. The Stremio layer (`StremioAddonStore`, `StremioClient`,
  `StremioIdentityMapper`, `StremioCandidateProvider`, `StremioPlaybackResolver`,
  `StremioSubtitlesSupport`, `StremioAddonsActivity`) connects TMDb IMDb subjects to
  `PlaybackSessionStore` + `ArchivePlayerActivity`; no second player engine exists.
- STREMIO-003.1's real resolver/subtitle integration and its independent 1/1 record are preserved;
  no playback/Media3 replacement occurred. See `.gradle/stremio-0031/` and the backlog.
- **STREMIO-004 native Anime catalogs (2026-12-04):** `StremioClient` + `StremioCatalogModels`
  parse actual manifest catalogs/extras and per-resource type/ID scopes. `fetchCatalog`/exact
  `fetchMeta` use UTF-8 path encoding, one `&`-joined extra segment, bounded timeouts/disconnect.
  Kitsu/MAL/AniList/AniDB opaque IDs are never converted using titles into TMDb/IMDb subjects.
- Existing add-on toolbar opens `AnimeCatalogActivity`/`AnimeDetailsActivity` in `ui/stremio`.
  TV grid cards and HTTPS image loading reuse existing Archive components and styling; TMDb
  catalog, themes, navigation and player are unchanged. No stream is created from a catalog item.
- **Real TV, current APK:** Kitsu search `attack` returned Attack No.1 titles; selected detail showed
  Attack No.1, 1969–1971, 24 min, IMDb 6.8, 104 real episodes and artwork. Back restores search.
  Highest Rating More grew **20→40** real results. Source-repeat pages stop without new IDs.
- Anime Catalogs currently advertises `catalogs:[]` and `configurationRequired`; it is skipped
  rather than given guessed endpoints. Genre selection/request works; provider filtering semantics
  are not claimed as verified. Phone/tablet and physical TV are NOT RUN; no Pixel AVD was started.
- **Independent Tester evidence:** a real separate OpenCode CLI `tester · deepseek-v4.1-flash`
  session verified the final guard and **16 catalog +12 store +3 subtitle=31/31** targeted checks
  (0 failures/errors/skipped). Earlier rounds caught URI-colon and multi-extra errors; corrected.
  `StremioAddonStore` and BUL-18 remain preserved; no Kimi check is called independent QA.
- Focused TMDb regression: CatalogRepository **8/8**, Client **5/5**; this is not a full suite.
  Debug APK **13,392,055 B**, SHA-256 **B6F3519486F6EDD241181ED0C617BAEC86F160B434C89D8263B925088D2F4BDC**,
  installed over TV `emulator-5554`; local/device hashes match. Screenshots/XML/build evidence:
  `app/build/stremio004_*.png`, `.gradle/stremio-004/`.
- TV-DATA-BASELINE holds exactly: 3 add-ons, `stremio_addons.xml` SHA **96ef90…acf34**;
  `source_registry.xml` SHA **09486c…6af**; **firstInstallTime=2026-12-03 06:30:16** unchanged.
  No uninstall/clear/wipe/record auto-repair or Room/preference migration occurred.

## Constraints and history

- Preserve existing code, Room v1, UI/UX FREEZE (no redesign), Application ID/signing. No
  dependency/SDK/Gradle/Kotlin/Media3 upgrade. CloudStream runtime stays deferred.
- Historical counts are not this APK's proof; archives are indexed in `docs/archive/INDEX.md`.

## Next constraint

- Actual native video/subtitle render still needs an authorized direct stream; do not invent one.
  Anime metadata is catalog information, not playback evidence. Full suite/lint/Release not run.
