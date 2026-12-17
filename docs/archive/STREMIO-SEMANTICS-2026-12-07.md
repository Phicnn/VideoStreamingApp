# STREMIO semantics resolution — genre filtering + configurationRequired (2026-12-07)

Coordinator-only analysis round (READ ONLY code verification + live network evidence).
No production code touched; closes the two open legs recorded in STREMIO-004 / HARDENING-002
follow-ups ("genre filtering backend semantics unproven", "`configurationRequired`
configuration"). Evidence folder: `.gradle/stremio-semantics-2026-12-07/`.

## Protocol format fact (root cause of the earlier doubt)

`StremioClient.catalogEndpoint` (`StremioClient.kt:118-152`) builds extras as **one
`&`-joined PATH segment** — `…/catalog/{type}/{id}/{search=…&genre=…&skip=N}.json` — which is
the Stremio v3 protocol form. Query-parameter probes (`?genre=…&skip=…`) are outside the
protocol: the provider correctly ignores them (all five rating probes byte-identical,
23,679 B, MD5 `C36B6D44…`). Earlier "genre unproven" doubt arose from testing the wrong
format; the app itself has always sent the correct form.

## Genre filtering — PROVEN working (live, 2026-12-07)

Against `anime-kitsu.strem.fun` (community.anime.kitsu v0.0.10), path-segment form:

- `kitsu-anime-popular.json` vs `/genre=Action.json`: **12/20 overlap — not identical**
  (popular list is action-heavy; filtering is real).
- `/genre=Romance.json`: **2/20** overlap (Your Name / Silent Voice style titles).
- `/genre=Comedy.json`: **9/20**; `Romance` vs `Action`: **1/20** overlap.
- Response sizes all distinct (43,585 / 47,867 / 42,113 / 47,164 B) — genuinely
  different payloads, not cache repeats (cache-buster probes included).

App side: `AnimeCatalogActivity` shows the genre spinner only when the manifest declares
`genre` (185-188), sends `extras = {"genre": …}` (242-243); option list comes verbatim from
the manifest (58 Kitsu options). No app change needed.

## skip / paging — PROVEN working on genre catalogs, graceful no-op on search

- `kitsu-anime-popular/skip=20.json` → the **next 20 distinct items** (first: "Nanatsu no
  Taizai: Imashime no Fukkatsu" vs plain "Attack on Titan"). Reconciles the STREMIO-004
  device observation "Highest Rating More grew 20→40".
- `kitsu-anime-list/search=naruto` vs `/search=naruto&skip=10` → identical (skip ignored
  by the provider on the search catalog). App degradation is safe: `loadNextPage`
  dedupes by id (245-246) and `nextSkipAfterResults` returns `null` when `addedCount == 0`
  (358-362), so "Daha fazla" disappears after a no-op press — no infinite empty requests.

## configurationRequired — decision: no production change

`Anime Catalogs` (org.stremio.animecatalogs v1.0.3, live manifest fetched 2026-12-07)
declares `behaviorHints: {configurable: true, configurationRequired: true}` + `catalogs: []`
— unusable unconfigured, by protocol. Verified app behavior is protocol-correct:

- `StremioAddonsActivity.openAnimeCatalog` excludes `animeCatalogs.isEmpty()` providers
  (line 74); `AnimeCatalogActivity` lists only manifest-declared catalogs; nothing guessed.
- `editAddon` accepts any manifest URL, so a **browser-configured** deployment URL (beamup
  emits a per-config subdomain) remains addable without code change.
- In-app configuration via WebView is BLOCKED by project constraints: `WebPlaybackActivity`
  accepts only validated tokens for approved WEB provider pages; no arbitrary navigation.
  The addon's root config page probed 504 anyway.
- A status hint ("yapılandırma gerekli") in the addons list is an enhancement, not strictly
  required for functionality → per the UI/UX FREEZE it is NOT implemented unless the user
  explicitly requests it.

## Verdict

- Genre filtering semantics: **CLOSED — provider filters correctly; app sends the
  protocol-correct path-segment form.**
- `configurationRequired`: **CLOSED as decision — current skip behavior is protocol-correct;
  out-of-app (browser) configuration path stays open via the existing add form; no code
  change.**
- Not covered by this round: a real configured Anime Catalogs deployment was not installed
  (would require an external browser session); physical-device legs unchanged.
