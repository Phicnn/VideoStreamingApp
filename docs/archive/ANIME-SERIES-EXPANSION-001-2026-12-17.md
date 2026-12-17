# ANIME-SERIES-EXPANSION-001 — Bounded Relationship Expansion for the Primary Anime Catalog

Date: 2026-12-17 · Branch `app/filmhub-new-architecture` · HEAD `3aceff4` (unchanged)
Mode: IMPLEMENTATION + independent QA + targeted Android TV validation · **CLOSED within accepted scope**
Owner: Berkay · External Technical Director: ChatGPT · Local Task Orchestrator: DSH / Infron
DeepSeek V4.1 Flash (High)

## 1. Status

**ANIME-SERIES-EXPANSION-001 — CLOSED WITHIN ACCEPTED BOUNDED RELATIONSHIP EXPANSION, PRIMARY ANIME CATALOG INTEGRATION AND VALIDATION SCOPE.**

External Technical Director: **APPROVED FOR SCOPED CLOSURE**; Human Project Owner Berkay authorized it.
Closure does **not** certify universal franchise expansion, production playback or system-wide security.

## 2. Product problem and objective

The primary left-navigation Anime catalog could contain only a continuation record (for example
`kitsu:50024` "Black Clover 2nd Season") while its verified predecessor (`kitsu:13209` "Black Clover") was
absent from the loaded page, so the franchise appeared as a standalone card. The previous grouping package
could only merge records already present in the loaded catalog. This package extends that scope: the primary
catalog must resolve a verified missing related member through the configured provider and present one
unified, root-represented card — without requiring the technical catalog under Sources.

## 3. Implementation

- **Discovered-member resolution:** when a validated relationship destination is absent from the loaded
  catalog, it is resolved through the configured provider's meta boundary using only the exact destination
  identity from the validated relationship record; the returned `id`/`type` must match exactly, the format
  must be a supported serialized one (`tv`/`ona`), and the member's own relationship evidence must be
  `Complete`.
- **Grouping admission:** discovered members participate in the existing conservative component computation
  (main-role edges only, format gate, conflict veto, cycle/branch rejection, `MAX_MEMBERS`); they are members,
  never extra visible cards.
- **Representative policy:** the verified main-series root of the directed continuation chain (no incoming
  continuation edge), deterministic tie-break by release year then raw id. A continuation never becomes the
  canonical representative when its verified prequel is present.
- **Bounded policy:** 4 discovered members per component · depth 1 · 8 relationship operations per expansion
  (including cache reads) · 4 metadata requests per expansion · shared `Semaphore(3)` (not raised) · 1 active
  worker + 10 queued · 8 s aggregate deadline · 4 s per request · 64 max group members · 512-id relationship
  and metadata caches. Initial render never waits for expansion; visible/focused records are prioritised.
- **Evidence and fallback:** a group is published only when the whole candidate component satisfies the
  conservative policy with `Complete` evidence; on `Failed`/`Incomplete`/ambiguity/conflict/budget
  exhaustion the original standalone cards remain, with their raw identities and no retry loop.
- **Pagination/filter semantics:** pagination accounting uses original catalog responses only; supporting
  members never become independent cards; a later page containing an already-expanded member reconciles by
  exact identity.
- **Callbacks/lifecycle:** the accepted B3 contracts (adapter instance, `bindGeneration`, raw `bindingId`,
  raw-identity append invariant, stale-callback rejection, same-group representative reconciliation, Home
  re-entry) are preserved.
- **No persistence:** no Room/preferences writes for expanded relationship metadata.

## 4. Preserved quality evidence (historical, not rewritten)

| Stage | Result |
|---|---|
| Developer targeted selection | **102/102 PASS** |
| First independent QA | **102/102 PASS**, but verdict **CHANGES REQUIRED — VERIFIED DEFECT** on B-1 |
| B-1 RED reproduction (developer) | **5 assertion failures** (plus an external-deadline RED) |
| B-1 correction, developer | **57/57 PASS**, exit 0 |
| B-1 independent QA | **57/57 PASS**, exit 0 (13 / 18 / 26) |
| ASE-13 | independently reassessed as **PASS** after B-1 |
| Focused independent Codex Code Review | **APPROVE FOR TARGETED DEVICE VALIDATION** |

**B-1 (corrected):** a cancelled in-flight relationship request was cached as terminal `Failed` for the
session, so a genre/search/catalog change during expansion silently prevented that unified card from ever
appearing again. The fix is confined to `KitsuRelationClient`: `abandon()` removes the entry only when
`cache[id] === result` inside `synchronized(cache)` and completes the abandoned entry **outside** the lock;
the client's own bounded timeout and genuine network/parse failures keep their cached `Failed`/`Incomplete`
classification; waiters retry at most once; cancellation is never swallowed. No query-reset cache clear was
added (it would delete genuine negative evidence). `AnimeCatalogController.kt` was not modified.

## 5. Essential product acceptance — demonstrated on the real device

Live `kitsu-anime-airing` returned **20** entries containing `kitsu:50024` and **no `kitsu:13209`**. Live
Kitsu relations for `50024`: `prequel → 13209` (TV) plus `adaptation → 27527` (manga, vetoed by role).
Component `{13209, 50024}`, both `TV` → serialized.

On the **primary left-navigation Anime screen**, captured without slowing the application:

| Time from cold start | Card 3 |
|---|---|
| 3,485 ms (593 ms after entering Anime) | **Black Clover 2nd Season** (2nd-season poster) |
| ≈4,200 ms | **Black Clover** (root poster) |

Because `13209` was never in the raw page, this is **derived expansion**, not grouping of loaded records,
reached purely through left-navigation Anime — no Sources, no technical catalog.

**Unified detail:** members `Black Clover · 2017-2021` (7.9, Comedy/Magic/Fantasy/Action, `S1E1 Asta and
Yuno`, `S1E2 The Boys' Promise`) and `Black Clover 2nd Season · 2026-` (8.4, Action/Adventure, `S1E1 The
Battle Begins`). Selection swaps title/metadata/genres/description/poster/episodes and re-selecting the root
restores them. Provider terminology is used — no invented season numbers. The background image does not
change between members (recorded, not fixed).

**Bounded observations preserved (not generalised):** `49752 → Ao no Hako`, `50827 → Koori no Jouheki`,
`46917 → Tensei Shitara Ken Deshita`, and `Ao no Orchestra 2nd Season → Ao no Orchestra` replaced in place.

## 6. Device dispositions (accurate, not eight unrestricted PASS)

| Case | Result |
|---|---|
| ASE-TV-01 entry from left navigation | **PASS** — rail `[11,406][74,481]` → (42,443); full page published at 3.5 s, expansion at ≈4.2 s, so rendering is not gated |
| ASE-TV-02 primary-catalog expansion (essential gate) | **PASS** |
| ASE-TV-03 async regrouping vs. focus | **PARTIAL** — no adverse effect observed; the ≈300 ms transition instant is not directly exercisable |
| ASE-TV-04 root + member detail | **PASS** |
| ASE-TV-05 pagination/dedup | **PASS within observed scope** — 30 distinct titles, no duplicate card; the later-page already-expanded-member subcase is **NOT RUN** |
| ASE-TV-06 two round trips | **PASS within observed scope** — non-first card opened the correct detail, the Home adapter defect did not recur; the second trip restored a valid earlier viewport, **not proven byte-identical** |
| ASE-TV-07 bounded context change | **PASS within observed scope** — Action → 3 results → Tüm Türler restored; BACK → Home without closing the Activity; deterministic in-flight B-1 cancellation was **not** reproduced on device |
| ASE-TV-08 artwork/Movie/Series/data/logcat | **PASS** |

## 7. Final artifact and data preservation

- APK **16,351,155 B**, SHA-256 **`EF32F59FB9FF956D7969F30924DFD08A951983C11FB7C37B35CF5CEEA3C7FDB8`**;
  local and installed `base.apk` hashes matched; `install -r` Success; signing `[7b915f8d]` and
  `firstInstallTime=2026-12-03 09:30:16` preserved.
- Clock preflight **0 s** before and after; `tools/fix-emulator-clock.ps1` not needed.
- **12/12** user-data content hashes unchanged (prefs/registries + DB main/WAL/SHM).
- Logcat window **12:10:12–12:26:21**, 6,247 lines: **0 FATAL, 0 ANR**, 0 SQLite/AtomicFile, 0 security/
  permission, **0 player Activity starts**, 0 genuine app `E/`. Two "app died, no saved state" warnings came
  from the validator's own `am force-stop`; a benign repeated `requestLayout()` warning appears on
  `catalogNavAnime`. Coverage is limited to the retained buffer.
- Existing AVD and user data preserved; no uninstall, `pm clear`, wipe or reset.

## 8. Acceptance limitations (intentional)

- Discovery depth **1**, maximum **4** discovered members, and the existing request/timeout/queue/concurrency/
  cache limits are accepted bounded-scope choices.
- **Kusuriya no Hitorigoto (`kitsu:50021`) remained standalone**: its live chain `47083 → 48649 → 50021 →
  50896` exceeds the depth-one boundary. This is an **accepted product coverage limitation**, not a resolved
  universal grouping result.
- Not every season of every franchise is available; no universal franchise expansion is claimed.
- Preserved findings: **N-1…N-5**, the B-1 non-blocking test-evidence limitations (generic `catch` path is
  hypothetical today; the client-owned timeout branch is verified by inspection; `corB103` does not isolate
  the identity guard; waiter retry bound 1), the historical **W-1** finding, the `loadManifest` Elvis issue,
  and the three obsolete `AnimeEpisodeIdentityTest` fixture failures (**FAIL, not PASS**).

## 9. Owner-observed UI concerns (recorded, not investigated)

- **A.** The Home Anime preview-rail screenshot shows placeholder artwork on its visible cards. This is an
  **observation only** — neither a confirmed regression nor a resolved issue, because no retained evidence
  establishes settled rendering behaviour for that rail.
- **B.** Anime detail backdrop readability and long vertically stacked episode descriptions require future
  UI attention.

Neither was investigated or fixed during closure; both are recorded as separate backlog items.

## 10. Security boundaries preserved

`PlaybackCandidateProviders.production()` = **null**. ANIME-PLAYBACK-001B and STREMIO-005B remain
**BLOCKED**. All existing SEC classifications unchanged. No production playback readiness or system-wide
security certification is claimed. Original provider, metadata and episode identities are preserved.

## 11. Next planned product backlog (recorded, not started)

- **ANIME-DETAIL-UI-001** — native Android TV Anime detail presentation aligned with the existing Series
  detail experience: readable backdrop and metadata, compact season/member selection, faster access to
  episode lists, appropriate episode information density, D-pad/focus/Back consistency.
- **ANIME-MULTI-HOP-EXPANSION-001** — safely bounded resolution of longer verified continuation chains
  (including current examples such as Kusuriya where supported); no title-based heuristics, no arbitrary
  resource-limit increases, no weakening of accepted evidence rules.
- **ANIME-HOME-ARTWORK-OBSERVATION** — determine whether the Home preview-rail placeholders are temporary
  loading states or a persistent artwork lifecycle issue; no implementation authorization yet.

The technical Anime catalog remains available for advanced source management; the left-navigation Anime
screen remains the primary user-facing catalog. None of these tasks was started during closure.
