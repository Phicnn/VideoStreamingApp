# STAGE 6 — Independent READ ONLY code review record (2026-12-04)

Accepted by the coordinator. Every cited evidence line was re-verified against the current
tree before acceptance (BUL-24/25 verified in an interim round; BUL-26/27/28 in the final
round). No code/build/test ran during this review; this is static evidence, not device
reproduction. Superseded operational detail lives in
`CURRENT_STATE-through-2026-12-04-pre-HARDENING-002.md`.

## Verdict

**Kanıtlı hata VAR → HARDENING-002 gerekli.** Five evidenced findings, none fixed in this
review. Fix envelopes are deliberately minimal; no new auto-repair, no store format change,
no UI redesign, no host-grant opening.

## Findings

| BUL | Area | Severity | Evidence | Verdict |
|---|---|---|---|---|
| BUL-24 | Store write result handling in UI | ORTA | `setEnabled`/`remove` Boolean ignored | Fail-closed store intact, but rejected mutation is reported as success |
| BUL-25 | Manifest validation dialog cancel | ORTA | Dialog cancel does not cancel the Job | Manifest can be recorded after the user cancelled |
| BUL-26 | Manifest total deadline / test evidence | ORTA | `fetchManifest` has no total `withTimeout`; test reads constants only | Manifest operation not bounded by total time; constants test is not a deadline test |
| BUL-27 | Authorized-media preflight header use | ORTA | Preflight sends only UA/Accept/Range | Header-requiring authorized source can be stopped AUTH_REQUIRED before the player |
| BUL-28 | Anime catalog recreation state | DÜŞÜK | Only `selectedId` saved/restored | Configuration recreation loses type/catalog/search/genre selections |

## Evidence chains (coordinator-verified line ranges)

### BUL-24 — Store write result hidden from the user
- `app/src/main/java/com/beswatch/app/ui/stremio/StremioAddonsActivity.kt:124-127` —
  `store.setEnabled(...)` return value unused; no status set, only `render()`.
- `StremioAddonsActivity.kt:129-133` — `store.remove(...)` return value unused;
  `stremio_status_removed` set unconditionally after any outcome.
- `app/src/main/java/com/beswatch/app/data/stremio/StremioAddonStore.kt:60-73` —
  `setEnabled`/`remove` return `false` on normalize failure, strict-decode failure
  (fail-closed) or missing entry (setEnabled).
- `app/src/main/res/values/stremio.xml:9-13` — only a positive removal status exists.
- Preconditions: a malformed extra registry entry coexisting with a displayable row, or a
  commit failure. Data is NOT corrupted (fail-closed keeps original bytes); the UI hides
  the rejection. Toggle silently reverts to the old state.

### BUL-25 — Validation Job survives dialog cancel
- `StremioAddonsActivity.kt:152-205` — negative button is dismiss-only (`null` listener);
  the positive button starts `lifecycleScope.launch` (168-199) with no stored `Job`,
  no cancel listener, no generation guard; `store.addOrReplace` (180) runs regardless.
- Dialog dismissal does not destroy the Activity, so `lifecycleScope` keeps the Job alive.
- User cancels (Back/İptal) during a pending network validation → a returned valid manifest
  is still recorded. This is recording the result of a cancelled form, not a registry-guard
  failure.

### BUL-26 — Manifest fetch not time-bounded as a whole
- `app/src/main/java/com/beswatch/app/data/stremio/StremioClient.kt:75-81` — `fetchManifest`
  uses only `withContext(Dispatchers.IO)` + per-read `MANIFEST_READ_TIMEOUT_MS`.
- `StremioClient.kt:90-99, 106-112` — `fetchCatalog`/`fetchMeta` explicitly wrap in
  `withTimeout(API_TIMEOUT_MS)`; manifest does not.
- `StremioClient.kt:365-373` — connect 8 s / manifest read 15 s are phase timeouts, not a
  total deadline; slow-drip responses can stretch the total (read timeout applies per read).
- `app/src/test/java/com/beswatch/app/data/stremio/StremioAnimeCatalogTest.kt:227-232` —
  reflection asserts constants ≤ 15 000; it measures no real request time and is not a
  liveness proof.

### BUL-27 — Preflight does not use resolved playback headers
- `app/src/main/java/com/beswatch/app/ui/archive/ArchivePlayerActivity.kt:655-681` —
  `resolvedVerifier.verify(safe)` runs before `launchResolvedPlayer`; 401/403 →
  `AUTH_REQUIRED` → `finishResolvedFailure` (player never opens).
- `ArchivePlayerActivity.kt:742-744` — the player receives
  `PolicyDataSourceFactory(playback.allowedHosts, playback.headers)`.
- `app/src/main/java/com/beswatch/app/data/playback/PlaybackSecurity.kt:181-185, 189-200` —
  `fetch(...)` signature takes no headers; only `User-Agent`/`Accept`/conditional `Range`
  are sent.
- `app/src/main/java/com/beswatch/app/player/PolicyDataSource.kt:55-72` — the real data
  source applies `dataSpec.httpRequestHeaders` (64-65), confirming the inconsistency.
- Under a legitimate grant, a direct HTTPS source requiring `Authorization`/`Cookie`/
  `Referer` gets header-less preflight → 401/403 → content blocked before playback. No
  licence violation; an access the user's own source policy would allow is refused.
- Boundary: no production host-scoped auto-grant flow was verified; real user playback
  remains a separate NOT RUN/BLOCKED area.

### BUL-28 — Catalog recreation resets selections
- `app/src/main/java/com/beswatch/app/ui/stremio/AnimeCatalogActivity.kt:56-81` — only
  `selectedId` is restored from the Bundle; manifest load picks first type/catalog
  (111-140) and genre resets to first option (142-155).
- `AnimeCatalogActivity.kt:274-277` — `onSaveInstanceState` saves only `selectedId`.
- `app/src/main/res/layout/activity_anime_catalog.xml:24-26, 32-34, 40-43, 54-56` —
  type/catalog/search/genre all carry `saveEnabled="false"`.
- Scope: configuration recreation only; normal Back-return focus restoration is a
  separate, already-verified path.

## Verified clean areas (no finding)

- BUL-18 fail-closed guard intact (`StremioAddonStore.kt:34-73`, `MAX_DOCUMENT`, companion
  lock 110-135). BUL-24 is a manager-reporting defect, not data loss.
- `normalizeBaseUrl` HTTPS/user-info/query/fragment policy (`StremioAddonStore.kt:139-160`).
- BUL-19 Turkish ordering before the 50 cap (`StremioClient.kt:191-213`); the
  `contains("turk")` "Turkmen" note stays a LOW maintenance observation.
- `StremioIdentityMapper.kt:7-19` — only `tt…`/`PlaybackSubject`; no title-similarity
  fallback; season/episode added once.
- Metadata identity checks (`StremioCatalogModels.kt:94-128`); requested ID/type compared
  exactly, non-HTTPS artwork dropped, IMDb display-only.
- Catalog/meta resource eligibility and path encoding (`StremioClient.kt:114-150`).
- Paging generation control and opaque-ID deduplication (`AnimeCatalogActivity.kt:199-221`,
  294-298).
- Lifecycle/image cancellation in catalog and detail; existing components reused.
- `PlaybackSessionStore` process-memory, UUID+TTL, max 8, no URL/token/Cookie in Intent
  (`PlaybackModels.kt:117-160`).
- `PolicyDataSource` cross-host sensitive-header stripping (`PolicyDataSource.kt:88-98`);
  consistent with (not contradicted by) BUL-27.
- UI/UX FREEZE: Anime activities `exported="false"` (`AndroidManifest.xml:43-44`); existing
  grid/card/image components and styling; no theme or layout redesign found.
- Detail bottom-crop/contrast/`IMDb (yalnızca görüntüleme)` visual notes: wrap-content
  `ScrollView` (`activity_anime_details.xml:8-51`), existing `archive_details_shade`, label
  in real use — not converted into evidenced defects without runtime visual verification.

## Test evidence observed (not re-run)

- Recorded XML: `StremioAnimeCatalogTest` 16, `StremioAddonStoreTest` 12,
  `StremioTurkishSubtitleTest` 3 (31 total, 0 failures/errors/skipped); TMDb Client 5 +
  CatalogRepository 8 (13). Targeted sets, not a full suite.
- Live Kitsu line `kitsu:7442`/series/rating 8.4/25 videos in the recorded XML.
- BUL-26's constants test does not close the deadline question; runtime UI/recreation/header
  behavior is not covered by this set.
- `.gradle/stremio-004/` before/after SHA-256 pairs match textually; no fresh device SHA was
  computed in this review. JUnit XML alone does not prove which model ran a test.

## NOT RUN / BLOCKED (remains open)

- Build, tests, lint, Release, device install/ADB, live network query — not run.
- Real authorized media access, FIRST_FRAME, real Media3 video/subtitle render — absent.
- Physical TV/remote, phone/tablet — not run.
- D-pad scrolling to the end of the long episode list; runtime contrast acceptance — not proven.
- Anime Catalogs empty-catalog/`configurationRequired` real-user configuration — not run.
- Genre filtering actually applied backend-side — successful request only, not filtered results.
- All-provider live metadata/stream variations; post-process-death session behavior — not verified.
- `manifest.idPrefixes` opaque-prefix comparison variations; header-bearing provider/auth
  schemes; `PlaybackHostRegistry` end-to-end production behavior; BUL-22 historical
  acceptance detail (current code keys on URL only, keeps the first record, drops later
  same-URL ones — no evidence of header merging or cross-provider leakage) — seen statically,
  not converted into evidenced defects.

## Minimal fix envelopes (Kimi, not applied here)

1. **BUL-24:** use the `setEnabled`/`remove` Booleans in `StremioAddonsActivity` only;
   neutral "could not save" status on `false`; no store tightening/format change; targeted
   Robolectric tests for rejected toggle/remove UI state + original-record preservation.
2. **BUL-25:** per-form in-flight `Job` + generation; cancel on dialog cancel; active-form
   check before write; cancel/disable on repeated submit; controlled-factory test proving
   no store write after cancel.
3. **BUL-26:** total `withTimeout` around manifest network+parse only; other deadlines
   untouched; blocking-connection test proving the deadline fires and closes the connection.
4. **BUL-27:** pass resolved headers to `ResolvedStreamVerifier.fetch` (MP4+HLS);
   keep header count/size limits and no-logging; cross-host sensitive-header stripping stays
   mandatory and tested; no policy loosening or host-scoped auto-grant.
5. **BUL-28:** save catalog id/type, applied search, genre in the Bundle; restore only
   against still-declared options; bounded restore; Robolectric recreation test; no layout
   redesign, no new persistent store.
