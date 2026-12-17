# ANIME-UNIFIED-SERIES-001 — Evidence-Based Anime Series Grouping & Native Series Detail UI

Date: 2026-12-16 · Branch `app/filmhub-new-architecture` · HEAD `3aceff4` (unchanged)
Mode: PRODUCT METADATA + UI IMPLEMENTATION + independent QA · **PENDING INDEPENDENT CODE REVIEW**
Owner: Berkay · External Technical Director: ChatGPT · Local Task Orchestrator: DSH Main Progress
(Infron DeepSeek V4.1 Flash, High)
Senior Developer: `senior-engineer · openai/gpt-6.1-sol#high` (OpenCode CLI, Plus Account 1) —
31.3 min implementation + 2.0 min correction 1 + 2.5 min correction 2
Independent Tester: fresh DSH session, `infron/deepseek/deepseek-v4.1-flash-1017:free`, Max —
round 1 18.9 min, round 2 10.0 min

## 1. Status

**ANIME-UNIFIED-SERIES-001 — IMPLEMENTATION AND INDEPENDENT QA PASS — PENDING INDEPENDENT CODE REVIEW.**

Verified groups now render as one Anime card with a truthful member/season selector and per-member
episode list, reusing the existing native Series patterns. Production playback is untouched:
`PlaybackCandidateProviders.production()` is still `null` and unauthorized Anime episode selection still
fails closed. No device validation was performed.

## 2. Initial investigation (recorded evidence)

- **The installed Anime addon exposes no relation evidence.** Verified meta keys for `kitsu:50024`:
  `id, kitsu_id, type, animeType, name, slug, aliases, genres, logo, poster, background, description,
  releaseInfo, year, imdbRating, userCount, status, runtime, trailers, videos, links, imdb_id`. Grouping
  is therefore impossible from the addon alone.
- **Kitsu's own public API provides typed relations** (verified, one bounded request):
  `GET https://kitsu.io/api/edge/anime/{kitsuId}/media-relationships?include=destination` → 200,
  `application/vnd.api+json`; `data[].attributes.role` is typed (`prequel`, `sequel`, `adaptation`, …);
  `included[]` carries the destination resource. Example: anime 50024 ("Black Clover 2nd Season") →
  `prequel` → anime 13209 ("Black Clover"), plus `adaptation` → manga 27527.
- **Identity join is exact, no mapping needed:** the addon meta already carries `kitsu_id`, and catalog
  item ids are `kitsu:<id>`.
- Genuine multi-entry series confirmed: Black Clover (13209) + Black Clover 2nd Season (50024).

## 3. Grouping evidence source and limitations

- Source: Kitsu `media-relationships`, reached through the existing bounded JSON transport
  (`StremioClient.getJson` → `BoundedPlaybackTransport` with `PlaybackUrlPolicy(setOf(host))`): HTTPS-only,
  exact-host allow-listed, public-address validated, no user-info, bounded body, 4 s coroutine timeout.
  **Corrected (Stage 31 review):** this is the **legacy `HttpURLConnection`** path, not the scoped OkHttp
  transport; exact-host allow-listing is **not** pre-connect DNS pinning; the transport may process
  **bounded redirects** through its existing policy; and the coroutine timeout is **not** a guaranteed hard
  socket deadline. No allow-list widening and no change to any scoped playback/credential/lease contract.
- Bounded: `Semaphore(3)`, 4 s timeout, 512-id session cache (failures cached too), no recursion, no
  pagination, no persistence, fail-open (any error → original cards, never an empty screen).
- Limitation: Kitsu relations give **typed membership**, not numbered seasons. The selector therefore uses
  the member's **truthful provider label** (its own name + `releaseInfo`), never an invented "Season N".
  `parent_story` carries no direction, so ordering is release-year then raw id — not inferred chronology.

## 4. Grouping and fallback rules

- Grouping edges: **only** `prequel`, `sequel`, `parent_story`, and only between eligible Kitsu anime
  entries (single raw type, `type ∈ {anime, series}`, `animeType ≠ movie`), destinations `type == "anime"`.
- Everything else (`side_story`, `spin_off`, `alternative`, `adaptation`, `summary`, `full_story`,
  unknown/empty roles, movie flags) is recorded as an **unordered conflict pair**; any component containing
  a conflict pair is **not** grouped and its members are emitted separately (none dropped).
- Cycles (Kahn + processed-count check), self-edges, duplicates (`distinctBy`) and malformed payloads are
  handled safely; no title similarity is ever used; no season numbers are inferred.
- Presentation identity: SHA-256 over the sorted member id set — presentation/dedup only, provably absent
  from `AnimeEpisodeIdentity`, playback resolution, Intents and persistence.

## 5. Changes (15 files: 8 production, 2 resources, 5 tests)

Production: `data/stremio/KitsuRelationClient.kt` (new) · `data/stremio/AnimeSeriesGrouping.kt` (new) ·
`data/stremio/StremioClient.kt` (`fetchKitsuRelations` via the existing bounded transport) ·
`data/stremio/StremioCatalogModels.kt` (provider year / anime type) ·
`ui/stremio/AnimeCatalogController.kt` (accumulated-page grouping, async generation guard, member list) ·
`ui/stremio/AnimeCatalogActivity.kt` (card update + viewport restore) ·
`ui/stremio/AnimeDetailsActivity.kt` (member selector + per-member metadata) ·
`ui/catalog/AnimeHomeSection.kt` (grouped detail intent).
Resources: `res/layout/activity_anime_details.xml` (required native selector row) ·
`res/values/anime_stremio.xml` (empty-member message).
Tests: `AnimeSeriesGroupingTest` (14), `KitsuRelationClientTest` (6), `AnimeUnifiedCatalogTest` (3),
`AnimeCatalogActivityTest` (10), `AnimeDetailsActivityTest` (13).

Reused native Series components: the local `Button` selector pattern, `beswatch_series_season` drawable,
selected/focus styling, and the existing `AnimeEpisodeAdapter`/`RecyclerView` episode list.

No manifest, Room, dependency, build-file, signing, playback/security source or protected document changed.

## 6. Verification

Acceptance command (57 classes):
```powershell
.\gradlew.bat -g .gradle-ci17 --console=plain :app:testDebugUnitTest --tests "com.beswatch.app.data.stremio.*" --tests "com.beswatch.app.ui.stremio.*" --tests "com.beswatch.app.ui.catalog.*" --tests "com.beswatch.app.data.playback.*" --tests "com.beswatch.app.ui.tmdb.TmdbMovieDetailsActivityTest" --tests "com.beswatch.app.ui.tmdb.TmdbSeriesDetailsActivityTest"
```
Final independent run: **728 tests / 3 failures / 0 errors / 0 skipped**, exit 1 — the three failures are
the **pre-existing** `AnimeEpisodeIdentityTest` legacy-provenance failures (class last modified 2026-12-09;
the provenance gate landed 2026-12-11; untouched by this package). All AUS classes pass:
`AnimeSeriesGroupingTest` 14/0, `KitsuRelationClientTest` 6/0, `AnimeUnifiedCatalogTest` 3/0,
`AnimeCatalogActivityTest` 10/0, `AnimeDetailsActivityTest` 13/0. `pinnedRealTlsTest` 1/1.

**QA rounds: 2.** Round 1 PASSed the AUS scope but reported a confirmed defect (L1): non-main relations
were skipped without being recorded as conflicts, so `1→2 sequel, 2→3 sequel, 1→3 side_story` grouped all
three. Correction round 2 (two files) added unordered conflict pairs and a component-wide veto; round 2
independently re-verified (a)–(e) with file:line evidence and confirmed no regression.

## 7. AUS-01…08

| Criterion | Result | Level |
|---|---|---|
| AUS-01 verified grouping | **PASS** | fixture |
| AUS-02 unsafe grouping rejection | **PASS** (incl. the L1 conflict veto) | fixture |
| AUS-03 unknown/malformed/conflicting fallback | **PASS** | fixture + mocked |
| AUS-04 identity preservation | **PASS** | mocked/Robolectric + fixture |
| AUS-05 catalog stability | **PASS** | mocked/Robolectric |
| AUS-06 season switching / stale responses | **PASS** | mocked/Robolectric |
| AUS-07 TV navigation | **PASS at fixture level** — `focusSearch(RIGHT)` chain, selection, Back restoration; **real D-pad key delivery NOT RUN** (device gate) | Robolectric |
| AUS-08 regression/security isolation | **PASS** — Movie/Series 19/0 + 20/0, Anime fail-closed, no persistence, `production()` null | Robolectric + static |

## 8. Remaining limitations

Real D-pad key delivery and viewport behaviour remain device-gate items (the Robolectric fixture uses the
native `focusSearch` chain plus programmatic focus/click; ViewRootImpl key-to-focus translation is not
emulated). The conflict veto is deliberately component-wide, so one conflicting pair ungroups an entire
component (fail-safe, may over-separate). Kitsu relations were verified against mocked transport only, not
a live call from the app. The three pre-existing `AnimeEpisodeIdentityTest` failures remain open and out of
this package's scope. No provider coverage beyond Kitsu.

## 9. Evidence

`.dsh/aus001/` (prompts, developer outputs, correction diffs) and the Gradle XML results. Package **not**
closed; independent Codex App Code Review is the next gate (Codex App keeps ≥30% of its five-hour quota).

## 10. Stage 31 — B1/B2/B3 correction (2026-12-16)

Independent Codex Code Review returned **CHANGES REQUIRED**; the External Technical Director accepted the
findings and authorized a narrow correction of B1, B2 and B3 inside this package.

**Route:** Recovery Developer — fresh DSH session, `infron/deepseek/deepseek-v4.1-flash-1017:free`, Max
(13.5 min). Independent Tester — separate fresh DSH session, same model, Max (forced run, 2 m 53 s).
No GPT, Codex App, Kimi, GLM, Gemini or OpenCode Go was used.

### B1 — conservative grouping (PASS)

`parent_story` no longer authorizes a merge (it contributes no direction). Only consistent
`sequel`/`prequel` directions join; reciprocal agreement collapses to one direction, contradictions become
conflict pairs. Format gate: an entry joins only when it has at least one explicit format token and **all**
tokens are serialized main-series formats (`tv`, `ona`) — movie/OVA/special/music/remake/unknown/missing
never join, and ONA stays explicitly eligible. Ambiguous branching (a node with more than one successor or
predecessor, or a component that is not a simple directed path) stays separate. Cycles, conflict veto,
MAX_MEMBERS, deterministic ordering and never-drop-an-entry are preserved; no title/suffix/season inference.

### B2 — typed relation evidence (PASS)

`RelationEvidence { Complete(relations), Failed, Incomplete }`. `Complete(emptyList())` is a genuine empty
answer; `Incomplete` covers `links.next`, oversized payloads and truncated/malformed structures; `Failed`
covers non-Kitsu ids, timeout, IO/HTTP/MIME/body failures and parse exceptions. Cancellation still
propagates as cancellation. Failure states are cached as themselves (no retry loop, never as complete
success). A group is published only when **every** member is `Complete`; otherwise the component's members
stay as separate original cards, nothing is dropped and initial render is never blocked. Bounds unchanged
(Semaphore 3, 4 s timeout, 512-id cap, no pagination fetching).

### B3 — Home callback/regrouping (PASS)

Adapter click/focus callbacks now resolve `currentCard(index)` at callback time from the current
adapter-bound list cross-checked against `controller.entries`, rejecting a position whose bound record
changed. Selection/focus reconcile by logical membership (`selectedMemberIds` / `representativeFor`) rather
than assuming the hash or representative id is immutable; obsolete presentation identities are reconciled,
never treated as stable. No new persistent store. The required real-path regression
`AnimeHomeIntegrationTest.cor06RegroupedRepresentativeKeepsCardClickableAndStaleCallbackCannotOpenWrongRecord`
drives the real `CatalogHomeActivity` → `AnimeHomeSection` → `M3uCatalogAdapter` path: `[50024, 9]` →
page 2 adds `13209` → regrouped representative `13209`; a click listener captured **before** regrouping
opens `kitsu:13209` (explicitly not `50024`) with members `[13209, 50024]`.

### Changed files (9: 4 production, 5 test)

`data/stremio/AnimeSeriesGrouping.kt` · `data/stremio/KitsuRelationClient.kt` ·
`ui/stremio/AnimeCatalogController.kt` · `ui/catalog/AnimeHomeSection.kt` ·
`AnimeSeriesGroupingTest` (23) · `KitsuRelationClientTest` (7) · `AnimeUnifiedCatalogTest` (5) ·
`AnimeCatalogActivityTest` (10) · `AnimeHomeIntegrationTest` (16).
`StremioClient.kt`, `AnimeCatalogActivity.kt`, `AnimeDetailsActivity.kt` and the legacy identity test were
**not** touched.

### Verification

```powershell
.\gradlew.bat -g .gradle-ci17 --console=plain :app:testDebugUnitTest --tests "com.beswatch.app.data.stremio.AnimeSeriesGroupingTest" --tests "com.beswatch.app.data.stremio.KitsuRelationClientTest" --tests "com.beswatch.app.ui.stremio.AnimeUnifiedCatalogTest" --tests "com.beswatch.app.ui.stremio.AnimeCatalogActivityTest" --tests "com.beswatch.app.ui.stremio.AnimeDetailsActivityTest" --tests "com.beswatch.app.ui.catalog.AnimeHomeIntegrationTest"
```
Developer: exit 0, **74/74**. Independent forced re-run (`--rerun-tasks`, 33/33 executed): exit 0,
**74/74, 0 failures / 0 errors / 0 skipped** across the six classes. COR-01…COR-08 all mapped to executed
test methods.

### Legacy fixture classification (unchanged)

The three `AnimeEpisodeIdentityTest` discovery failures (`discoveryUsesRawTypeAndOpaqueVideoId`,
`discoveryKeepsOnlyEligibleHttpsMediaMetadata`, `discoveryRequiresOpaqueConfigurationBeforeClientLookup`)
remain **failed**, are **not** reported as PASS, and were not modified, disabled or weakened. They conflict
with the accepted `OwnerRequired` authority boundary; no ANIME-UNIFIED-SERIES-001 identity regression was
identified. Recorded in `docs/VALIDATION_BACKLOG.md`.

### Residual findings (not fixed here)

1. **`AnimeCatalogController.loadManifest` elvis-chain defect (confirmed, out of scope).** The expression
   parses as `A ?: (if (compactCategory) X else (null ?: B ?: C))`, so with `compactCategory = true` a
   manifest whose catalogs lack the `genre` extra selects nothing and the Home Anime section renders empty
   instead of falling back. The technical `AnimeCatalogActivity` (`compactCategory = false`) is unaffected,
   and every current Home fixture advertises genre+skip, so accepted AUS behaviour is unaffected. Needs a
   separate decision.
2. A cancelled owner caches `Failed`, so a concurrent waiter observes `Failed` rather than cancellation
   (the owner still throws cancellation — B2 satisfied).
3. COR-06 asserts `requestFocus()` returns true but not `hasFocus()` afterwards; selection reconciliation
   and click-through are fully asserted.
4. `releaseInfo` year is used for member **ordering only**, never membership.

### Remaining metadata evidence and device requirements

Before live device validation the following still need evidence: the intended metadata endpoint's
compatible usage terms, its actual response structure under real conditions, and the exact provider
identity join confirmed against a live call (all current Kitsu behaviour is mocked-transport evidence).
Device gate must also cover real D-pad key delivery, season switching and Back/viewport restoration.

**Status: ANIME-UNIFIED-SERIES-001 — B1/B2/B3 CORRECTION AND INDEPENDENT QA PASS — PENDING FOCUSED CODE RE-REVIEW.**
Package not closed; no APK, ADB, emulator, Codex App or Git write was used.
## 11. Stage 32 — B3 final callback-identity correction (2026-12-16)

The focused Code re-review accepted **B1** and **B2** but kept **B3** blocking: an obsolete adapter callback
captured only an adapter position, so after an unrelated record occupied that position the callback could
open the wrong detail. Comparing two current lists at the same index cannot prove which logical record owned
an old callback.

**Route:** Recovery Developer — fresh DSH session, `infron/deepseek/deepseek-v4.1-flash-1017:free`, Max
(~11 min, one bounded attempt with two diagnosed fixture/mechanism iterations). Independent Tester —
separate fresh DSH session, same model, Max (forced `--rerun-tasks`, 3 m 58 s). No GPT, Codex App, Kimi,
GLM, Gemini or OpenCode Go was used.

### Binding-identity mechanism

`M3uCatalogAdapter` gained optional identity callbacks
`focusedItem` / `selectedItem: ((adapter, position, item, bindGeneration) -> Unit)? = null`; when they are
`null` the legacy `focused(position)` / `selected(position)` path is executed unchanged. A `bindGeneration`
counter increments **only** in the full-refresh branch of `submit` (immediately before
`notifyDataSetChanged`), so a pure append keeps untouched holders valid. At bind time the adapter captures
the item and the generation.

`AnimeHomeSection` validates **four proofs** before any navigation: the callback came from the adapter
currently attached to the grid; the generation equals `adapter.currentBindGeneration`; the captured item
equals the record this render submitted; and the existing id/type cross-check against `controller.entries`
still holds. Any mismatch rejects — no navigation, no selection change. Focus and click share the same gate,
so focus cannot select an unrelated replacement either. Rejection is preferred over redirecting obsolete
listeners.

### Changed files (3)

`ui/M3uCatalogAdapter.kt` (optional identity callbacks + bind generation) ·
`ui/catalog/AnimeHomeSection.kt` (identity wiring + four-proof validation) ·
`test/.../AnimeHomeIntegrationTest.kt` (COR-06 rewritten to the reject contract; B3-R1/R3/R4/R5/R6 added).
`AnimeCatalogController.kt`, `AnimeSeriesGrouping.kt` and `KitsuRelationClient.kt` were **not** touched —
B1 and B2 were not reopened.

### Verification

```powershell
.\gradlew.bat -g .gradle-ci17 --console=plain :app:testDebugUnitTest --tests "com.beswatch.app.ui.catalog.AnimeHomeIntegrationTest" --tests "com.beswatch.app.ui.catalog.ArchiveMyListHomeTest" --tests "com.beswatch.app.ui.catalog.CatalogShowcaseTest" --tests "com.beswatch.app.ui.catalog.SourceSearchActivityTest"
```
Developer: exit 0, **66/66**. Independent forced re-run (`--rerun-tasks`, 33/33 executed): exit 0,
**66/66, 0 failures / 0 errors / 0 skipped** — `AnimeHomeIntegrationTest` 21, `ArchiveMyListHomeTest` 6,
`CatalogShowcaseTest` 15, `SourceSearchActivityTest` 24.

### B3-R1…R6

| Scenario | Result | Discriminating negative |
|---|---|---|
| B3-R1 valid current card opens detail | PASS | positive (path `kitsu:1`) |
| B3-R2 representative 50024 → 13209 | PASS | obsolete pre-regroup callback rejected (`assertNull` next activity); current card opens `kitsu:13209` with members `[13209, 50024]` |
| B3-R3 unrelated replacement | PASS | stale A rejected; current C opens `kitsu:300` |
| B3-R4 removed/recycled binding | PASS | stale rejected, occupying card still opens — **not discriminating** (the captured position no longer exists, so the legacy resolver would also reject) |
| B3-R5 stale query/filter generation | PASS | stale opens nothing and selection stays `kitsu:100`; no positive current-card assertion |
| B3-R6 raw identity + provenance | PASS | path `kitsu:13209`, members `[13209, 50024]`, no `anime-group:` in the intent |

### Residual limitations (none blocking)

Proofs 3 and 4 have no dedicated negative test (proofs 1/2 fire first in every negative scenario); B3-R4 is
not discriminating; B3-R5 lacks a positive current-card assertion and its selection assertion is
non-discriminating; B3-R2 is named `cor06*` with a `B3-R2` comment; `AnimeHomeSection` has a shadowed
`generation` lambda parameter (compiler warning, readability only); proof 3 compares presentation fields
(name/poster) as the captured-item proxy, which is unreachable today because the accumulated list is
append-only and any existing-position change bumps the generation; the legacy positional lambdas remain
wired as dead fallbacks, so a future edit dropping the identity callbacks would silently restore
position-only behaviour (maintainability risk, not a current defect).

### Unchanged classifications

The three legacy `AnimeEpisodeIdentityTest` discovery failures remain **failed** and are **not** reported as
PASS (independently re-run: 23 tests / 3 failures). The `loadManifest` elvis-chain finding remains open and
unfixed (device gate must check whether the installed provider is affected). `production()` is still `null`;
no playback/security source, protected document, manifest, Room or build file was modified.

**Status: ANIME-UNIFIED-SERIES-001 — B3 CALLBACK IDENTITY CORRECTION AND TARGETED INDEPENDENT QA PASS — PENDING FOCUSED RE-REVIEW.**
## 12. Stage 33 — B3 raw-identity append fix (2026-12-16)

The focused re-review found one remaining concrete B3 defect and the External Technical Director
escalated it to the GPT Senior Developer.

**Route:** Senior Developer — fresh OpenCode `senior-engineer`, `openai/gpt-6.1-sol#high`, Plus Account 1
(15.9 min). Independent Tester — separate fresh DSH session,
`infron/deepseek/deepseek-v4.1-flash-1017:free`, Max (forced `--rerun-tasks`, 6 m 3 s).

### Root cause

`M3uCatalogAdapter.submit()` decided "pure append" with
`newItems.subList(0, previous.size) == previous`, i.e. `M3uCatalogItem` data-class equality over
(title, url, poster). Two different provider records with identical title and poster therefore compared
equal, the adapter kept the existing holder bindings and did **not** advance `bindGeneration`, and
`AnimeHomeSection.cardOf()` had already dropped the raw identity — so the four-proof gate accepted a holder
bound to a previous logical record and an obsolete callback for D could open B.

### Identity-preserving append invariant

`M3uCatalogItem` gained `bindingId: String? = null`, which participates in data-class equality;
`AnimeHomeSection.cardOf()` now sets `bindingId = "${item.type}:${item.id}"` — the exact raw provider
identity, never a title, poster, inferred id or group hash. The adapter algorithm is unchanged: a prefix
whose identities are all unchanged still takes the insertion-only fast path and keeps the generation; any
prefix identity change falls into the existing full-refresh branch, which advances `bindGeneration` and
invalidates obsolete callbacks. Non-Anime consumers pass `bindingId = null`, so their equality and
behaviour are identical.

### Changed files (4)

`data/archive/M3uCatalogRepository.kt` (only the `bindingId` field on the model) ·
`ui/M3uCatalogAdapter.kt` (invariant documentation only — no algorithm change) ·
`ui/catalog/AnimeHomeSection.kt` (raw identity in `cardOf`) ·
`test/.../AnimeHomeIntegrationTest.kt` (raw-identity regression + append/generation assertions).
`AnimeSeriesGrouping.kt`, `KitsuRelationClient.kt`, `StremioClient.kt` and `AnimeCatalogController.kt`
were **not** touched — B1 and B2 were not reopened.

### Red-first and corrected evidence

RED (against the pre-fix implementation): `b3rawIncompleteContinuationRegroupRejectsPresentationEqualPrefixReplacement`
→ **exit 1, 1 test / 1 failure**:
`AssertionError: Obsolete D callback must not open presentation-equal B after regroup expected null, but was:<Intent … AnimeDetailsActivity>`.

GREEN (final):
```powershell
.\gradlew.bat -g .gradle-ci17 --console=plain :app:testDebugUnitTest --tests "com.beswatch.app.ui.catalog.AnimeHomeIntegrationTest" --tests "com.beswatch.app.ui.catalog.ArchiveMyListHomeTest" --tests "com.beswatch.app.ui.catalog.CatalogShowcaseTest" --tests "com.beswatch.app.ui.catalog.SourceSearchActivityTest"
```
Developer: exit 0, **67/67**. Independent forced re-run (`--rerun-tasks`, 33/33 executed): exit 0,
**67/67, 0 failures / 0 errors / 0 skipped** — `AnimeHomeIntegrationTest` 22, `ArchiveMyListHomeTest` 6,
`CatalogShowcaseTest` 15, `SourceSearchActivityTest` 24.

The regression reproduces the reviewer scenario exactly: accumulated `[A, B, D]`, A+B grouped so visible
`[A, D]`, B continues to C, a later page adds C with **incomplete** relationship evidence so the accepted
B2 fallback separates the group, visible becomes `[A, B, D, C]`, and B and D share identical title+poster
with different raw ids. It asserts the obsolete D callback cannot open B, that a full refresh occurred
(generation increased, one `onChanged`, no insertions), that obsolete focus cannot change selection, and
that the current B card opens `kitsu:200` and the current D card opens `kitsu:400`. The genuine-append case
remains covered: unchanged prefix → generation unchanged, zero refreshes, insertion only, focus and click
preserved.

### Residual limitations

RED is developer-reported: the independent Tester is read-only and could not revert the fix to reproduce it
(the discriminating assertions would fail under the old presentation-only equality, which the tester
reasoned through from the diff). The obsolete-callback rejection is enforced by the generation proof, which
increments only because `bindingId` made the prefix unequal; the identity proof itself is not exercised in
isolation. The three legacy `AnimeEpisodeIdentityTest` failures were not re-executed in this round (evidence
is the 14:21 XML plus unchanged sources since 2026-12-09/12-11) and remain **failed, not PASS**. The Anime
preview rail still passes `bindingId = null` but never calls `submit()` or the identity callbacks, so the
append fast path is not involved. Unit/Robolectric only — no device, APK or network.

**Status: ANIME-UNIFIED-SERIES-001 — B3 RAW IDENTITY APPEND CORRECTION AND TARGETED INDEPENDENT QA PASS — PENDING FOCUSED ACCEPTANCE.**
## 13. Stage 34 — Kitsu JSON:API Accept correction (2026-12-16)

The device gate (§11 of the device archive) failed because the live Kitsu relationship request returned
**HTTP 406**. The External Technical Director authorized a minimal endpoint-specific correction.

**Route:** Maintenance Developer — fresh DSH session,
`infron/deepseek/deepseek-v4.1-flash-1017:free`, Max. Independent Tester — separate fresh DSH session, same
model, Max (forced re-execution, 2 m 15 s).

### Correction

`StremioClient.getJson` gained a request-specific `accept` parameter whose **default is the previous
literal** `"application/json, application/*+json"`, so every existing call site (manifest, catalog, meta,
streams, subtitles) is byte-identical. `fetchKitsuRelations` now passes `JSON_API_ACCEPT =
"application/vnd.api+json"`. `jsonContentType` was **not** modified — it already accepts
`application/vnd.api+json` through the generic `application/*+json` rule, so no permissive MIME bypass was
introduced.

| Request | Previous | Corrected |
|---|---|---|
| Kitsu `media-relationships` | `application/json, application/*+json` → **406** | `application/vnd.api+json` → **200** (live, verified by the Orchestrator) |
| manifest / catalog / meta / streams / subtitles | `application/json, application/*+json` | **unchanged, byte-identical** |

### Changed files (3)

`data/stremio/StremioClient.kt` (accept parameter + `JSON_API_ACCEPT`) ·
`test/.../StremioSecureMetadataTransportTest.kt` (3 new tests + a `body` fixture parameter) ·
`test/.../KitsuRelationClientTest.kt` (**one line**, under explicit orchestrator authorization, because it
asserted the old defective header value).

### Verification

```powershell
.\gradlew.bat -g .gradle-ci17 --console=plain :app:testDebugUnitTest --tests "com.beswatch.app.data.stremio.StremioSecureMetadataTransportTest" --tests "com.beswatch.app.data.stremio.KitsuRelationClientTest"
```
Developer: exit 0, **14/14**. Independent forced re-execution: exit 0, **14/14, 0 failures / 0 errors /
0 skipped** — `StremioSecureMetadataTransportTest` 7 (4 pre-existing + 3 new), `KitsuRelationClientTest` 7.

The new tests assert the **actual captured outgoing header** at the transport boundary
(`assertEquals("application/vnd.api+json", connections.single().headers["Accept"])`), prove that
`fetchManifest`/`fetchMeta` still send the previous value, prove that a legitimate `application/vnd.api+json`
body reaches the bounded parser (`RelationEvidence.Complete([KitsuRelation("kitsu:13209","prequel",false,"TV")])`),
and prove that `text/html`, `text/plain` and `application/xml` are still rejected.

### Residual limitations

The fix is proven only at the unit/transport boundary (Robolectric + fake `HttpURLConnection`); the live
kitsu.io 200 was verified by the Orchestrator's direct preflight, **not** by the app on device, so the
device re-run remains required. `jsonContentType` "unmodified" and the single-line test change cannot be
byte-proven because both files are untracked in Git. The independent forced run needed
`-Pkotlin.daemon.jvmargs=-Xmx4g` (command-line only, no build-file edit) because the Kotlin compile daemon
OOM'd on this host; the plain `--rerun-tasks` attempt failed on compiler heap, not on a test.

**Status: ANIME-UNIFIED-SERIES-001 — KITSU JSON:API ACCEPT CORRECTION AND TARGETED INDEPENDENT QA PASS — PENDING FOCUSED ACCEPTANCE.**

## 14. Home Anime re-entry correction and independent Codex verification (2026-12-16)

This addendum records subsequent evidence; §§1–13 remain the historical record, including their failed
runs, review findings, correction rounds, compiler-heap failure and then-pending gates. No historical run
is retrospectively changed to PASS.

**Accepted device evidence before this correction:** `.gradle/aus-tv3-2026-12-16/EVIDENCE.md` demonstrated
the unified Black Clover search card, two real members, distinct episode lists, rapid switching,
grouped Back/focus/viewport and unauthorized episode rejection. Its **overall device gate was NOT PASSED**:
after an actual Anime → Home → Anime trip, CENTER on Kusuriya no Hitorigoto 3rd Season left Home resumed.
Restart recovered activation. Earlier attempted trips that actually selected Series/Discover are
distinguished in the developer evidence, not counted as Home round trips.

### Root cause and bounded correction

Developer route: primary **OpenCode CLI / `openai/gpt-6.1-sol#high` / ChatGPT Plus Account 1**; no child
agent, Infron or Codex App invocation by the developer. Source/test changes in that authorized correction
were only `AnimeHomeSection.kt` and `AnimeHomeIntegrationTest.kt`.

Home replaces the shared grid with another `M3uCatalogAdapter` carrying Home callbacks. Anime's cached
scope/filter survived departure, so the old reuse check accepted this same-class but foreign instance.
Submitting Anime rows did not install Anime callbacks; the retained Home callbacks rejected ANIME state.
This was **not** demonstrated to be a stale bind-generation failure or the separate lower-viewport defect.
The correction remembers the Anime-owned adapter and requires exact installed-instance ownership plus
existing scope/filter equality before reuse. Otherwise it installs the existing Anime callbacks on a new
owned adapter. No unconditional reload/recreation; raw binding identity, generation, bound-record,
installed-adapter, raw type/id and scope/filter rejection guards remain intact.

### Actual verification history (not rerun at closure)

| Evidence | Actual outcome |
| --- | --- |
| Developer RED, pre-production edit, three `reentry*` tests | **exit 1; 3 tests / 3 failures / 0 errors / 0 skips**. Initial entry worked; first Home return produced no detail Intent; unrelated/unified current-card positives also failed. |
| First full modified-class run | **exit 1; 25 tests / 1 failure**. Fixture directly changed controller selection while another card already had focus; repeated requestFocus produced no focus transition. This remains a failed run. |
| Fixture correction | Replaced artificial controller-only selection with actual card-0/card-1 focus transitions. Assertions retained; no additional production correction. |
| Final developer full class | **exit 0; 25/25 PASS, 0 failures/errors/skips**. Existing 22 regressions plus three new tests. |
| Fresh independent Codex App full class | **exit 0; 25/25 PASS, 0 failures/errors/skips**; verdict APPROVE FOR TARGETED DEVICE REVALIDATION. |

Developer full-class command (historical):
```powershell
.\gradlew.bat -g .gradle-ci17 --console=plain :app:testDebugUnitTest --tests "com.beswatch.app.ui.catalog.AnimeHomeIntegrationTest" -x :app:pinnedRealTlsTest
```
Independent command (historical):
```powershell
.\gradlew.bat -g .gradle-ci17 --console=plain :app:testDebugUnitTest --rerun --tests "com.beswatch.app.ui.catalog.AnimeHomeIntegrationTest" -x :app:pinnedRealTlsTest
```

Independent route was a **fresh Codex App / GPT-6 session**, not DSH, OpenCode, a developer self-check or an
automatically invoked child. Owner-controlled Plus Account 2 reserve: five-hour usage 7% → 9%, remaining
93% → 91% (≥30% reserve retained). One independent round, **0 independent-QA correction rounds** for this
Home correction; earlier package rounds remain separately recorded in §§6, 10–13. The first full-class
fixture failure is not an independent-QA round.

The independent run executed the test task (not UP-TO-DATE/FROM-CACHE), 29s build, XML timestamp
2026-12-16T14:05:25, 16.308s test time. It checked real Home/Anime nav listeners, two returns, detached and
unrelated stale-callback rejection, raw identity/member provenance, unchanged controller/query/request
count, true append vs replacement and preserved B3 guards. All 994 protected files and 16 retained
developer evidence files stayed unchanged. Four comment-only dash-encoding differences in retained test
diffs were recorded as artifact-only, not repaired; production diff matched.

Evidence: `.gradle/aus-home-reentry-2026-12-16/EVIDENCE.md`, retained RED/first-GREEN/final-GREEN XML/logs,
pre-edit sources/diffs; `.gradle/aus-home-reentry-independent-2026-12-16/VERIFICATION.txt`,
`independent.xml`, `independent.log`, `production.diff`, `tests.diff`. Legacy identity fixtures were not
rerun in this correction; their three historical failures remain FAIL.

## 15. Formal scoped closure (2026-12-16)

External Technical Director: **APPROVED FOR SCOPED CLOSURE**. Human Project Owner **Berkay** explicitly
authorized this documentation-only formal closure.

**ANIME-UNIFIED-SERIES-001 — CLOSED WITHIN ACCEPTED ANIME SERIES GROUPING, DETAIL PRESENTATION,
NAVIGATION AND VALIDATION SCOPE.**

WORKFLOW-003 remains the active standing engineering/validation policy; this package closure creates no
new workflow and does not rewrite the historical 2026-12-10 workflow-migration closure. No next package
is started or authorized by this record. PO remains suspended.

### Consolidated accepted evidence

| Scope | Accepted evidence and boundary |
| --- | --- |
| B1 conservative grouping | §10: explicit serialized TV/ONA format, consistent prequel/sequel simple path, conflict/cycle/branch rejection; parent_story alone never merges, no title/suffix inference. |
| B2 typed evidence | §10: `Complete` / `Failed` / `Incomplete` remain distinct; all members Complete before grouping, conservative original-card fallback otherwise. |
| B3 callback identity/generation | §11 supersedes the earlier §10 stale-callback redirect expectation: obsolete callbacks reject, current logical card remains usable. 66/66 developer and independent. Review caveats remain recorded. |
| Raw-identity append invariant | §12: raw type:id `bindingId` participates in equality; genuine unchanged raw-prefix append preserves bindings; identity replacement refreshes/generation-invalidates. RED 1/1 failure remains failed; subsequent 67/67 developer and independent PASS. |
| Kitsu JSON:API Accept | §13: endpoint-specific `application/vnd.api+json`, other requests/default unchanged, 14/14 developer and independent PASS at captured transport-header boundary. Successful device grouping is not a packet-level header/status capture. |
| Actual unified Anime detail | Device archive §12 / retained tv3: Black Clover representative in Kitsu search, two real member selectors, distinct episode lists and rapid switching without observed stale rows. |
| Grouped navigation | Device archive §12: Back restores search, logical Black Clover card, focus and viewport; unauthorized episode selection unavailable-safe, no player. |
| Home re-entry | §14: developer 25/25 and separate Codex App 25/25 PASS; final device archive §13: RE-TV-01…05 PASS, two Home round trips without app restart/force-stop between scenarios. |
| Final device/data/stability | `.gradle/re-tv-final-2026-12-16/EVIDENCE.md`: existing AVD preserved, current-card detail and Back/focus/viewport correct, lower position 13 opened, unified final detail, 12/12 data hashes equal, bounded FATAL/ANR/player starts 0; mandatory clock preflight and existing correction script. |
| Movie/Series smoke | Retained `.gradle/aus-tv2-2026-12-16/EVIDENCE.md` AUS-TV-07 (Recep İvedik 8 movie, Eşref Tek season/episodes), accepted by tv3 and final check; not repeated. |

Final accepted APK: **16,351,155 bytes**, SHA-256
**`7E1DECCE6F2B43902A860269531039140BF87B4CE5D38A705347B036CC913A03`**; local/installed base hashes match.
Package `com.yourname.app`, certificate SHA-256
`68903065a6d0b7e5dec1a9f56acfe34155d9b2587300ce988695254832da1d1c` and
`firstInstallTime=2026-12-03 09:30:16` preserved. Full final device details/screenshots are in device
archive §13. Temporary final device/closure executor: **OpenCode CLI / `openai/gpt-6.1-sol#high` /
Owner-designated ChatGPT Plus Account 1**. Independent Codex App verification is separate as recorded in §14.

### Explicit acceptance limits and unchanged backlog

- Presentation-only, evidence-based grouping is not universal franchise coverage, automatic discovery of
  seasons absent from loaded catalog scope, verified numerical season labels, or commercial metadata
  redistribution authorization.
- Home Top Airing's continuation-only Black Clover card is **not** the two-member search-catalog group.
- RE-TV-04 is one successful bounded observation at position 13, **not** resolution of every historical
  lower-viewport anomaly.
- Artwork placeholder/Java-UA HTTP 403, `loadManifest` compact-category Elvis fallback, three obsolete
  `AnimeEpisodeIdentityTest` fixture failures (**FAIL, not PASS**), remaining provider/metadata coverage
  and all existing security/playback backlog findings remain open and unchanged; none was fixed/reopened here.
- `PlaybackCandidateProviders.production()` remains `null`; **ANIME-PLAYBACK-001B and STREMIO-005B remain
  BLOCKED**. No provider authority, transport, credential, admission, revocation, persistence or playback
  contract change and no production Anime playback-readiness claim.
- Existing cumulative SEC classification is preserved from AUTHORIZED-PROVIDER-001F §13: CLOSED within
  accepted scope — SEC-01/02/03/04/05/08/10/12/14; PARTIAL — SEC-06/07/09/11/13/15.
  Controlled reference first-frame/progression/revocation/expiry evidence remains accepted **within its
  corrected limits** (001F §§12–13; device §C–D): no new in-flight cancellation guarantee, unresolved
  same-process composition repeatability not reclassified, all historical independent failures retained.

This closure edited only the six authorized operational records. No Gradle/test/build/lint/Release,
APK install, ADB/emulator action, network/media request, additional agent/model call, configuration or
Git write was performed. New QA rounds/corrections: **0**; prior accepted evidence was read, not rerun.

## 16. Superseded operational checkpoint preserved at closure (2026-12-16)

Before this closure, CURRENT_STATE and CODEX_HANDOFF still reported the §13 Accept correction as latest:
developer 14/14 and independent forced QA 14/14, AUS-TV-02/03/04/05 device re-run pending; emulator had
been ~107h48m behind, fixed to ~1s by the existing script, TMDb Home then loaded. VALIDATION_BACKLOG's
current heading repeated that gate and still had a **PLANNED — PENDING SEPARATE AUTHORIZATION** product
entry. These were historical checkpoints, now superseded by §§14–15 and device §§12–14, not failed runs
rewritten as PASS. Earlier HTTP 406/401 and device failures retain their original classifications.

The superseded planned entry requested one series card only where reliable relations exist, native
Series-style selector/per-member episode list and D-pad/Back/focus; preserved raw provider namespace,
type/meta/video IDs and episode provenance, Movie/Series canonical identity and scoped authorization;
prohibited title-only/remake/spin-off/movie/OVA merges and inferred playback IDs; required original-record
fallback and inspection of actual relation capabilities/Series UI rather than assuming a unified ID.
Suggested routing then was DSH DeepSeek Main Developer + independent Tester, GPT escalation for complex
identity architecture. This planning record does not authorize new work.

Superseded CURRENT_STATE artifact/preservation snapshot (2026-12-10, historical only):
`app-debug.apk` **13,397,638 B**, SHA-256
`E2E96F10B4AB781FB2C1376CDE5FB9AD7FE1B967C7143665ED42ED9ED37525DF`
(it had superseded `72A660E5…`); assembleDebug/install -r succeeded,
firstInstallTime 2026-12-03 09:30:16 unchanged, lastUpdate 2026-12-10 11:45:14.

| Historical registry | Before/after SHA-256 | Historical records |
| --- | --- | --- |
| stremio_addons.xml | 96ef90c80fac6edbfcde5e23901c18baaa6de55e3226608d7a91587deadacf34 | 3 → 3 |
| source_registry.xml | 09486c833b3cbf08c3c2742337c64b0c1f086f11a6ef13f4b83f06e4e0eed6af | 0 → 0 |
| film_source_registry.xml | 7dc9eb09f743486ddff061af50278050ad3f8e42fa9ec4654e5acf1919f72d9d | 3 → 3 |

At that checkpoint DB main/WAL/SHM hashes matched; 1 manual + 2 discovered film-source model retained;
schema-aware SQL counts NOT RUN because the TV lacked SQLite; no private progress export, Room v1/config/
application ID/auth policy change. These historical record counts are not claimed as final-APK counts.
Final acceptance uses its actual 12-file baseline/equality, not a substituted historical hash.
