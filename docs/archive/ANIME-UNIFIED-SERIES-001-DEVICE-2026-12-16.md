# ANIME-UNIFIED-SERIES-001-DEVICE — Android TV Device Validation Gate

Date: 2026-12-16 · Branch `app/filmhub-new-architecture` · HEAD `3aceff4` (unchanged)
Mode: DEVICE VALIDATION ONLY — no source/test/doc change by the executor, no Git write, no uninstall,
no `pm clear`, no emulator wipe, no provider/registry change, no production playback.
Local Task Orchestrator: DSH / Infron DeepSeek V4.1 Flash (High)
Device Validation executor: fresh DSH session, `infron/deepseek/deepseek-v4.1-flash-1017:free`, Max
(~13 min wall clock; device logcat window 20 m 56 s)

## 1. Verdict

**DEVICE GATE FAILED — FUNCTIONAL BLOCKER FOUND. The unified Anime card is not produced on-device.**

The accepted grouping logic is correct and **fails closed** as designed, but the live relation request is
rejected by the provider: the app sends `Accept: application/json, application/*+json` and kitsu.io answers
**HTTP 406** requiring `application/vnd.api+json`. Relation evidence therefore resolves to `Failed`, and the
two Black Clover records correctly stay separate. No source change was made in this gate.

## 2. Confirmed defect (independently reproduced by the Orchestrator)

| Request | Result |
|---|---|
| `GET https://kitsu.io/api/edge/anime/13209/media-relationships?include=destination` with `Accept: application/json, application/*+json` | **406** — `{"errors":[{"title":"Not acceptable","detail":"All requests must use the 'application/vnd.api+json' Accept without media type parameters…"}]}` |
| Same URL with `Accept: application/vnd.api+json` | **200** |
| Same URL with `Accept: */*` | **200** |

Root cause: `StremioClient.getJson` passes `accept = "application/json, application/*+json"` for every JSON
call, including `fetchKitsuRelations`. The Kitsu JSON:API endpoint accepts only `application/vnd.api+json`
(or a wildcard). Unit tests mock the transport, so the mismatch was invisible until the real device run.

**Required correction (not applied — needs separate authorization):** send the JSON:API Accept header for
the Kitsu relation request only (or `*/*`), without changing the add-on metadata requests. This is a
one-line, transport-header-level change in `StremioClient.fetchKitsuRelations`/`getJson`, plus a test that
asserts the header actually sent.

## 3. Checkpoint and environment

| Item | Observed |
|---|---|
| Branch / HEAD / worktree | `app/filmhub-new-architecture` / `3aceff4` / **222** before and after |
| Device | `emulator-5554`, AOSP TV on x86, SDK 30, 1280×720, density 213 (existing AVD reused; it was not running, started without create/wipe) |
| Application | `com.yourname.app` v1.0, debug cert SHA-256 `68903065…1d1c` |

## 4. Build and installation

- `.\gradlew.bat -g .gradle-ci17 --console=plain :app:assembleDebug` → **exit 0**, **28.5 s** (no clean).
- APK **16,351,155 B**, SHA-256 **`4C88750E864C04FF73BA0275200FFB5BE5804FFC3C2A0B85ED415B07E977018B`**.
- `adb install -r` → **Success**; on-device `base.apk` SHA-256 identical; signature `[7b915f8d]` unchanged;
  `firstInstallTime=2026-12-03 09:30:16` preserved.

## 5. Scenario results

| Case | Result | Observed |
|---|---|---|
| AUS-TV-01 Home + provider | **PASS** | Home renders; the Anime section selects `kitsu-anime-airing` (Kitsu Top Airing) from the installed add-on and loads 20 cards. The `loadManifest` elvis path was **not** hit (baseUrl non-null) and the section does not stay empty. |
| AUS-TV-02 unified card | **FAIL** | Kitsu search "Black Clover" (20 results) shows **two separate cards**: "Black Clover" 2017-2021 (`kitsu:13209`) and "Black Clover 2nd Season" 2026- (`kitsu:50024`). No unified card; no title-based or fabricated mapping; unrelated cards remain visible. Live relation request returns 406 (§2). |
| AUS-TV-03 Series-style detail | **PARTIAL** | Both details captured: title, metadata (`13209`: "2017-2021 · 23 min · IMDb 7.9 · …tt7441658"; `50024`: "2026- · 23 min · IMDb 8.4 · …"), genres, description, readable episode rows, no clipping. **Member selector absent** (fewer than 2 members). Poster/backdrop show the placeholder: `media.kitsu.app` returns 200 with a Dalvik/browser UA but **403** with `Java/1.8.0_292` (the thumbnail loader sets no UA and `http.agent` is empty). Native Series comparison **NOT RUN** (TMDB 401, §7). |
| AUS-TV-04 member switching | **NOT RUN** | No grouped members exist to switch. The two raw records do have different episode lists (`13209` S1E1 "Asta and Yuno"; `50024` S1E1 "The Battle Begins"). |
| AUS-TV-05 navigation / Back / focus | **PARTIAL** | Separate card click opens the correct detail; Back restores the catalog with the same card focused and the same viewport; real D-pad events (19/20/21/22/23, BACK 4) delivered. Grouped-card checks not demonstrable; **no real regrouping observed**. Anomaly: in the Home Anime grid, position 0 opened its detail but cards below the initial viewport (positions 12+) did not open via D-pad ENTER or tap (one tap started `AnimeDetailsActivity` which finished immediately); the technical `AnimeCatalogActivity` grid worked reliably. |
| AUS-TV-06 fallback + isolation | **PASS** | The 406 is a **real** bounded metadata failure (not injected): original entries stayed separate and usable. Selecting an episode with no authorized provider shows `Bölüm kaynağı kullanılamıyor.`, no player activity starts, no new playback session or authorization is created. |
| AUS-TV-07 shared adapter smoke + data | **PARTIAL** | Filmler/Diziler render chrome and the existing connection-failure state; content-level smoke blocked because `TMDB_READ_ACCESS_TOKEN` returns **401** while `TMDB_API_KEY` returns 200 (the client prefers the token). Data: all 9 `shared_prefs` MD5s and all 3 DB MD5s identical to baseline; only `-shm` mtime changed (transient SQLite, content hash unchanged). Logcat window 03:27:26–03:48:22 (≈20 m 56 s): FATAL 0, ANR 0, SQLiteException 0, AtomicFile 0, StremioSecurityException 0, player-activity starts 0. |

## 6. Metadata eligibility and evidence boundaries

- Endpoint used by the implementation: `https://kitsu.io/api/edge/anime/{id}/media-relationships?include=destination`
  (exact host `kitsu.io`, HTTPS, no redirect, no `links.next` for these ids).
- Public accessibility is **not** a commercial licensing or redistribution guarantee; the bounded internal
  metadata validation is treated as metadata-only, cached in memory, never persisted, never used for media.
- Preflight evidence (Orchestrator, bounded): `13209` → `sequel` → `50024`; `50024` → `prequel` → `13209`;
  both `animeType TV`; add-on meta carries `kitsu_id`, `animeType`, `releaseInfo`, `videos`.
- **Distinction preserved:** the direct preflight used `application/vnd.api+json` and succeeded; the
  **application's own request** used the wrong Accept header and failed with 406. The device gate therefore
  reports the app-side failure, not a provider outage.

## 7. Environment findings (not this package's code)

- `TMDB_READ_ACCESS_TOKEN` → 401; `TMDB_API_KEY` → 200. The client prefers the token, so Movie/Series
  content cannot load in this environment.
- `media.kitsu.app` image host returns 403 for the `Java/1.8.0_292` UA, so posters fall back to placeholders.

## 8. Evidence

`.gradle/aus-tv-2026-12-16/`: `EVIDENCE.md`, `dpad-actions.log`, screenshots
`01_home_anime_section.png`, `02_anime_catalog_black_clover.png`, `03_detail_black_clover_top.png`,
`04_detail_episode_unavailable.png`, `05_detail_black_clover_2nd.png`, plus UI dumps.

Emulator left on **Home** (the gate did not succeed). No source/test/doc file changed; no Git, dependency,
manifest, Room, uninstall, `pm clear`, wipe, provider, credential or playback action was performed.

## 9. Next step

A separate authorization is required for the one-line Accept-header correction plus a test that asserts the
header actually sent. After that, the device gate must be re-run for AUS-TV-02/03/04/05 (unified card,
selector, member switching, grouped Back/focus) and the TMDB token environment issue must be resolved before
AUS-TV-07's content-level Movie/Series smoke can pass.

## 10. Addendum — emulator clock correction (2026-12-16, supplied evidence)

The emulator clock was approximately **107 hours 48 minutes behind the host**. The existing
`tools/fix-emulator-clock.ps1` restored synchronization to approximately **one second**, after which TMDb
Home content and posters loaded. This is **environmental recovery evidence**, not a complete Movie/Series
device smoke: TMDb authentication, credentials, token precedence, TLS verification and application
transport were **not** modified, and the earlier HTTP 401 observation is superseded by the clock fix rather
than by a code change.

Preserved as separate device observations (not fixed, not in this package's scope):

- Anime artwork host `media.kitsu.app` returns **403** for the `Java/1.8.0_292` user agent (posters fall
  back to placeholders); no generic User-Agent override was implemented.
- Home Anime grid positions below the initial viewport (12+) did not open via D-pad ENTER or tap, while the
  technical `AnimeCatalogActivity` grid worked reliably; no navigation correction was implemented.

**Requirement for the next device validation:** compare host and emulator clocks **before** any
network-related acceptance check, and reuse the existing authorized `tools/fix-emulator-clock.ps1` if
synchronization is needed. No new clock system or workflow is to be created.

## 11. Addendum — Kitsu Accept-header correction (2026-12-16)

The 406 blocker recorded in §2 was corrected in a separate narrow package step (see the package archive
§13): the Kitsu relationship request now sends `Accept: application/vnd.api+json` while every other Stremio
JSON request keeps the previous value. The fix is proven at the unit/transport boundary only; the
**device re-run of AUS-TV-02/03/04/05 remains required** and the gate stays failed until then.

## 12. Subsequent device evidence — unified UI accepted, Home re-entry still failed (2026-12-16)

Append-only reconciliation: §§1–11 describe the original gate and remain intact. Its HTTP-406 failure,
PARTIAL/NOT RUN dispositions and initial artwork/lower-viewport observations are **not** rewritten.
Subsequent retained evidence:

- `.gradle/aus-tv2-2026-12-16/EVIDENCE.md`: corrected-header APK build/install succeeded, SHA-256
  `047C090652F4668DD71EE9C4A5317E64470328673909ADCE75763FB4D11341E6`, 16,351,155 B. Top Airing contained
  `kitsu:50024` but not `kitsu:13209`; opening the single continuation was not proof of a unified group.
  Overall gate was **NOT PASSED**. Its assertion that the search catalog was unreachable was later
  disproved, not silently retained as a current limitation.
- Same tv2 AUS-TV-07 **PASS**: real Movie detail `Recep İvedik 8 - Bölüm 1: Veresiye` (2026, 1s28dk,
  genres/description/director/cast) and Series `Eşref Tek` (2026, one season, actual season/episode rows).
  This content smoke remains accepted; no repeat at final revalidation or closure.
- `.gradle/aus-tv3-2026-12-16/EVIDENCE.md`: DSH attempt interrupted by RATE_LIMIT; temporary primary
  **OpenCode CLI / `openai/gpt-6.1-sol#high` / Owner-designated Plus Account 1** recovered actual completed
  device results and finished the bounded checkpoint, without rerunning completed member-switch/smoke.
- Actual route: Home → Sources → UnifiedSourcesActivity → Stremio Add-on / Kaynak Ekle →
  StremioAddonsActivity → Anime catalog → AnimeCatalogActivity → Kitsu → search Black Clover.
  One representative Black Clover 2017–2021 card, **18 results**, two real members `13209` and `50024`;
  unrelated movies/specials stayed separate. AUS-TV-02/03 **PASS** within search/UI scope.
- AUS-TV-04 **PASS**: D-pad member 1 → 2 → 1 plus rapid switching ending on member 2. Distinct lists:
  member 1 **Asta and Yuno / The Boys' Promise**; member 2 **The Battle Begins / The Door to Hell**.
  No observed stale member-1 rows after final switch. Not a direct opaque-video-ID inspection.
- Grouped AUS-TV-05 **PASS**: episode-list/member focus reachable; Back restored AnimeCatalogActivity,
  search/18 results, logical Black Clover focus `[58,327][283,620]` and same viewport. Dynamic regrouping
  during Back was not observed. AUS-TV-06 **PASS**: episode action → `Bölüm kaynağı kullanılamıyor.`,
  stayed in AnimeDetailsActivity, no player.
- Home activation still **FAIL**: after an actual Anime → Home → Anime trip, CENTER twice on focused
  Kusuriya no Hitorigoto 3rd Season did not open a detail. Subsequent restart recovery was demonstrated,
  not counted as successful uninterrupted re-entry. Overall tv3 device gate **NOT PASSED**.
- tv2's generation-guard root-cause suggestion was not a runtime callback trace; the subsequent
  discriminating Home correction established **foreign same-class adapter ownership** as the cause
  (package archive §14). The separate historical lower-viewport anomaly was not assigned that cause.
- tv3 preservation: 9 preferences + 3 DB MD5 hashes equal; 6,914 retained log lines,
  16:19:40.524–16:44:36.001, FATAL/ANR/player starts 0 within that window only. First requested **6.513s
  missing**; no zero-error claim for it. Helper stderr/quoting failures are retained, not treated as PASS.

Screenshots remain under `.gradle/aus-tv3-2026-12-16/`: `02-search-results.png`,
`03-detail-selector.png`, `04-member1-episodes.png`, `05-member2-episodes.png`,
`06-rapid-switch-member2.png`, `07-no-provider.png`, `08-focus-up-to-selector.png`,
`09-back-restored-catalog.png`, `10-activation-regression.png`. Home correction RED/fixture failure and
developer/independent 25/25 results are in package archive §14; no historical failed device run is renamed.

## 13. Final targeted RE-TV-01…05 acceptance (2026-12-16)

Authoritative retained evidence: **`.gradle/re-tv-final-2026-12-16/EVIDENCE.md`** plus its XML/PNG,
clock/package/signing/hash, build/install, preservation and stability artifacts. This section consolidates
that completed run; **no device, network, build, install or test operation was performed at closure**.

Temporary executor: **OpenCode CLI / `openai/gpt-6.1-sol#high` / Owner-designated ChatGPT Plus Account 1**;
no additional agent/Infron/Codex App invocation in that device run. Route identity followed active runtime
context; local API metadata read required authentication and was not bypassed. Independent Home QA was
the separate fresh **Codex App / GPT-6** session (25/25, package §14), not this device executor.

Existing `Television_720p_API_30`, `emulator-5554`, AOSP TV x86/API30, 1280×720 was started with Owner
authorization, never created/wiped/replaced. Mandatory clock check **before network acceptance**:
initial **109h49m31s behind**, **109h49m32s** at correction invocation; existing
`tools/fix-emulator-clock.ps1` restored **0s** residual, confirmation/final **1s ahead**. No clock-policy,
credential, TLS or application-data change. Process-local PowerShell execution-policy handling ran the
existing unsigned script without changing its contents or machine policy.

| Final RE case | Disposition | Actual focused selection/result |
| --- | --- | --- |
| RE-TV-01 initial entry | **PASS** | Actual D-pad rail → Anime, Black Clover 2nd Season `[497,244][671,555]` → matching AnimeDetailsActivity, `kitsu:50024`. Continuation-only Top Airing, not a unified Home claim. |
| RE-TV-02 first Home round trip | **PASS** | Anime → Home → Anime; focused Kusuriya no Hitorigoto 3rd Season `[106,244][280,555]`, one CENTER → matching AnimeDetailsActivity, `kitsu:50021`. |
| RE-TV-03 second round trip / Back | **PASS** | Repeated Home → Anime, moved focus to current One Piece `[301,244][476,555]`, CENTER → matching AnimeDetailsActivity, `kitsu:12`; Back restored Anime, same logical card/focus/viewport. |
| RE-TV-04 lower viewport | **PASS — bounded observation** | Verified row transitions to **zero-based position 13**, Kun Tun Tianxia Zhi Zhang Men Guilai `[301,244][476,555]`; one CENTER → matching AnimeDetailsActivity, `kitsu:49892`. No input/focus loss, rejection or unintended Activity closure; Back restored lower card/focus/viewport. Not a universal fix. |
| RE-TV-05 minimal regression / preservation | **PASS within scope** | Home usable after round trips, normal Sources/search route opened actual unified Black Clover with two real selectors; 12/12 data hashes equal; bounded FATAL/ANR/player starts 0. Prior Movie/Series smoke retained, not repeated. |

**No force-stop, restart, install or process kill between initial entry, either Home round trip, lower
check and final unified detail.** Quiescent pre-install baseline alone used force-stop, before scenarios.
Final screen: Black Clover 2017–2021 with real selectors **Black Clover · 2017–2021** and
**Black Clover 2nd Season · 2026–**, reached through normal Kitsu search (18 results). No member-switch
or episode activation repeated solely for reporting. Emulator was left open on that actual detail.

### Final artifact and preservation

- Exactly one authorized historical `.\gradlew.bat -g .gradle-ci17 --console=plain :app:assembleDebug`:
  exit 0, 6s, 37 tasks (4 executed/33 up-to-date); `adb install -r` **Success**, launch **Status: ok**.
- APK **16,351,155 bytes**, SHA-256
  **`7E1DECCE6F2B43902A860269531039140BF87B4CE5D38A705347B036CC913A03`**;
  installed base.apk SHA-256 matched local APK.
- `com.yourname.app` versionCode 1/versionName 1.0, signing certificate SHA-256
  **`68903065a6d0b7e5dec1a9f56acfe34155d9b2587300ce988695254832da1d1c`** and signature `[7b915f8d]`
  unchanged; **firstInstallTime 2026-12-03 09:30:16 preserved**. lastUpdateTime after install
  2026-12-16 17:17:11; pre-install 2026-12-11 16:47:29 was the actual reopened AVD state.
- All **12 SHA-256 file hashes unchanged**: 9 preferences/registries and DB main/WAL/SHM 3.
  Baseline quiescent; final hashes captured live on idle detail, no restart needed.
- Bounded logcat **17:17:12–17:23:53 (+03:00), 6m41s**, 4,608 lines; oldest retained line predates
  start, first observed epoch 1797430632.001, last 1797431027.460. **FATAL 0, ANR 0, player STARTs 0**;
  SQLiteException/AtomicFile/StremioSecurityException 0. No direct heap/session-store inspection or
  real-media claim; no playback action invoked.
- Branch `app/filmhub-new-architecture`, HEAD `3aceff477fcb5232b2429fccd2e57b573f11189e`; **228**
  default porcelain entries (**263** with -uall, different counting convention). At final device run,
  all 994 protected files and before/after status lists were unchanged.

Actual final screenshots (relative to repository root):
`.gradle/re-tv-final-2026-12-16/09-round1-current-card.png` → `10-round1-detail.png`;
`13-round2-current-card.png` → `14-round2-detail.png` → `15-round2-back.png`;
`17-lower-confirmed-focus.png` → `18-lower-detail.png` → `19-lower-back.png`;
`30-unified-confirmed-focus.png` → **`31-final-unified-detail.png`**.

## 14. Formal scoped device acceptance and closure (2026-12-16)

External Technical Director **APPROVED FOR SCOPED CLOSURE**; Human Project Owner Berkay authorized
formal closure. **ANIME-UNIFIED-SERIES-001 — CLOSED WITHIN ACCEPTED ANIME SERIES GROUPING,
DETAIL PRESENTATION, NAVIGATION AND VALIDATION SCOPE.** The final run's
TARGETED DEVICE REVALIDATION PASS — PENDING SCOPED CLOSURE is now accepted for that scope; earlier
failed/partial/not-run results remain historical evidence, not converted to PASS.

Grouping is presentation-only/evidence-based, not universal franchise grouping, absent-season discovery,
verified numerical season labels, commercial metadata redistribution permission or production Anime
playback readiness. Home Top Airing's continuation-only card is not the search catalog's two-member group.
RE-TV-04 does not close every historical lower-viewport anomaly.

Artwork placeholder/HTTP 403, compact-category `loadManifest` Elvis fallback, three obsolete
AnimeEpisodeIdentityTest fixtures (**FAIL, not PASS**), remaining provider/metadata coverage and existing
security/playback backlog stay open, untouched and not reopened here. `PlaybackCandidateProviders.production()`
remains `null`; ANIME-PLAYBACK-001B and STREMIO-005B remain **BLOCKED**.

All SEC classifications and accepted controlled reference playback evidence remain unchanged, including
the corrected boundaries in AUTHORIZED-PROVIDER-001F §§12–13 / device §C–D (no demonstrated end-to-end
in-flight cancellation, unresolved same-process repeatability, individual timings not guarantees).
No authority/transport/credential/admission/revocation/persistence/playback contract change.
WORKFLOW-003 remains the active standing policy; no new workflow/package/PO invocation.
This documentation-only closure adds **0** QA/correction rounds and performs no device operation.
