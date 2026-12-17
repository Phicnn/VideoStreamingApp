# Open validation backlog

Updated2026-12-17. PASS describes only actual observed scope; previous accepted evidence does not certify the accumulated worktree/current APK/media.

## Current: episode artwork OPEN; EART-SEC-001 targeted QA/review PASS

- EART-SEC-001: **INDEPENDENT TARGETED QA AND FOCUSED SECURITY REVIEW PASS — PENDING LIVE SOURCE/DEVICE VALIDATION**. Parent ANIME-EPISODE-ARTWORK-001 **OPEN — PENDING LIVE ARTWORK SOURCE AND TARGETED DEVICE VALIDATION**.
- Required: live response bytes, actual HTTP MIME, format/dimensions, genuine episode-frame content; Android TV rendering, scroll/ViewHolder recycling, fast member transitions, Back/focus/lifecycle. Phone/tablet outstanding; platform DNS cancellation cooperative.
- Developer final changed-class82/82 across two runs; broad146/150 with four failures, TLS fixture corrected7/7; three obsolete identity discovery fixtures still FAIL. No combined147/150 rerun. Independent combined82 and separate legacy15 PASS (97 across two invocations),0 failures/errors/skips,exit0; QA1/corrections0. Initial sandbox SDK denial pretests; authorized rerun succeeded. Local socket/TLS passed; unchanged pinnedRealTlsTest excluded; no external requests.
- Exact failures: discoveryUsesRawTypeAndOpaqueVideoId (empty-list NoSuchElementException); discoveryKeepsOnlyEligibleHttpsMediaMetadata (expected media, empty); discoveryRequiresOpaqueConfigurationBeforeClientLookup (expected1, got0). Do not weaken production authority/assertions to force green totals.
- PUBLIC_PROVIDER v1 implemented; previous manual per-CDN allowlist superseded. No global artwork security certification. [Transfer/evidence](WORKSTATION_TRANSFER_2026-12-17.md), [manifest](TRANSFER_EVIDENCE_MANIFEST_2026-12-17.md), [developer commands](evidence/EART-SEC-001-DEVELOPER-2026-12-17.md).
- Closed, never reopened here: ANIME-UNIFIED-SERIES-001, ANIME-ARTWORK-001, ANIME-SERIES-EXPANSION-001, ANIME-DETAIL-UI-001, ANIME-MULTI-HOP-EXPANSION-001; accepted scope/history in archives/index. ADUI-B1 and KitsuRelationClient B-1 preserved. Multi-hop numbering mapping PARTIAL; natural first regroup, later-page discovered-member dedup and deterministic later-hop cancellation limits retained.
- Retain N-1…N-5, B-1 evidence limits, historical W-1, loadManifest Elvis, obsolete fixture FAILs, unavailable/error/empty, cosmetic ellipsis, paddingHorizontal API26+/minSdk24, NATIVE resolvedDown/comment limits, Anime My List, Home artwork observation and rail-focus observation. Thumbnail parsing now implemented; live/device proof open.
- production() null; ANIME-PLAYBACK-001B/STREMIO-005B BLOCKED; SEC unchanged. No media ownership inferred from metadata. PO suspended. No automatic new package.
- Transfer only: source/test/docs/intended config checkpoint locally; no tests/build/install/ADB/emulator/network operations. Owner alone pushes. Next workstation setup and separately authorized live/device proof in transfer record.

## Previous: Stage 25 — TSFG-001, SCOPED-TRANSPORT-001, ANDROID-INSTRUMENTATION-001 CLOSED (scoped)
- Detay: `docs/archive/TRANSPORT-SECURITY-FINAL-GATE-001-2026-12-11.md`, `SCOPED-TRANSPORT-001-2026-12-11.md`, `ANDROID-INSTRUMENTATION-001-2026-12-11.md`.
## Previous: ANDROID-INSTRUMENTATION-001 — Android transport F-level evidence (CLOSED at Stage 25)

- Test-only infra recovered (androidx.test ext:junit 1.1.5 + runner 1.5.2, C7 runner → AndroidJUnitRunner,
  explicit friend path, test-only PKCS12) and a new `ScopedTransportAndroidTest` suite runs the **real**
  production transport on `emulator-5554`: **11/11 PASS** (3 developer runs + 1 independent run), F level.
  Detay: [ANDROID-INSTRUMENTATION-001 archive](archive/ANDROID-INSTRUMENTATION-001-2026-12-11.md).
- **Düzeltilen kök neden:** Stage 22’deki “androidTest derlenmiyor” bulgusu bayat Gradle daemon + eksik test
  bağımlılığıydı; `internal` görünürlüğü engel değildi (Kotlin eklentisi friend-path veriyor).
- **SEC-09 hâlâ PARTIAL (genel):** legacy `HttpURLConnection` pinsiz; ATV-07 çok-hop ve ATV-08 okuma
  sırasında expiry cihazda çalıştırılmadı; gerçek sağlayıcı yok. **Bekleyen:** Code Review (handoff §10).
  C7 legacy case boş MyList önkoşulu nedeniyle PASS değil (runner başlıyor). Gate kapatılmadı; 001F başlatılmadı.

## Previous: SCOPED-TRANSPORT-001 — CLOSED (accepted scope, 2026-12-11)
- Detay: `docs/archive/SCOPED-TRANSPORT-001-2026-12-11.md` (+ `-ANDROID-2026-12-11.md`).

## Previous: SCOPED-TRANSPORT-001 — scoped OkHttp transport + pre-connect binding (pending Code Review)

- Implementation + independent QA PASS (2026-12-11): pinned OkHttp 4.12.0, validated DNS set bound
  before connect, per-hop isolation, manual redirects, credential policy reuse, Media3 DataSource adapter.
  QA round 1 **FAILED** on a legacy redirect credential-stripping regression; recovery added a total
  fail-closed `sameRedirectOrigin` gate; **round 2: 254/254, exit 0**. Detay:
  [SCOPED-TRANSPORT-001 archive](archive/SCOPED-TRANSPORT-001-2026-12-11.md).
- **SEC-09 PARTIAL (improved):** pre-connect binding verified at controlled socket (D) and TLS (E) level;
  Android runtime (F) unverified; legacy `HttpURLConnection` path remains unpinned.
- **Bekleyen:** ayrı, bağımsız read-only Code Review oturumunda (GPT veya DeepSeek) inceleme (handoff §12) ve Owner onayı; cihaz
  doğrulaması ayrı yetki. Gate kapatılmadı; 001F ve ANIME-UNIFIED-SERIES-001 başlatılmadı.
- **Süreç:** W-1 bu pakette **önlendi** (371 dosyalık korumalı belge hash tabanı; 0 değişiklik); P-1 korundu.

## Previous: TRANSPORT-SECURITY-FINAL-GATE-001 — CLOSED (scoped, 2026-12-11)
- Detay: `docs/archive/TRANSPORT-SECURITY-FINAL-GATE-001-2026-12-11.md` (owner precedence, Referer gate, APE2-3).

## Previous: TRANSPORT-SECURITY-FINAL-GATE-001 — BLOCKED (GPT route unavailable, resolved by Owner reconnect)

- **BLOCKED before implementation (2026-12-11):** the mandated Senior Developer route
  (`senior-engineer · openai/gpt-6.1-sol#high`, OpenCode CLI) fails deterministically with
  "This ChatGPT sign-in has expired or was revoked. Connect again." (reproduced twice, incl. a minimal
  probe). No substitute model was used; no source/test changed. Detay:
  [TSFG-001 archive](archive/TRANSPORT-SECURITY-FINAL-GATE-001-2026-12-11.md).
- **Engel kaldırma:** Owner'ın OpenCode CLI'da ChatGPT'yi yeniden bağlaması (`opencode auth login`) ve
  `openai/gpt-6.1-sol#high` yolunu tek satırlık bir çalıştırmayla doğrulaması; ardından paket Stage 1'den
  sürdürülür (sınırlı prompt korunuyor).
- **Ön (doğrulanmamış) gözlemler:** HttpURLConnection tabanlı taşıma ve OkHttp/Ktor yokluğu → pre-connect
  adres bağlama ayrı mimari yetkilendirme gerektirebilir (SEC-09 PARTIAL kalır); APE2-3 büyük olasılıkla
  yeniden üretilemez (anahtarlar eviction'dan önce tombstone'lanıyor); APE3-1 ana uygulanabilir düzeltme;
  `Referer` PROTOCOL sınıfında URL gizliliği politikası gerekiyor.
- SEC sınıflandırması değişmedi; `production()` null; üretim oynatma BLOCKED; 001F başlatılmadı;
  ANIME-UNIFIED-SERIES-001 PLANNED.

## Previous: AUTHORIZED-PROVIDER-001E-3 — CLOSED (accepted scope, 2026-12-11)
- Detay: `docs/archive/AUTHORIZED-PROVIDER-001E-3-2026-12-11.md` (+ device archive).

## Accepted product-scope reference (not an open package)

ANIME-UNIFIED-SERIES-001 is CLOSED only within its accepted grouping/detail/navigation/validation scope.
The superseded planned entry and raw identity/provenance constraints are preserved in
[package archive](archive/ANIME-UNIFIED-SERIES-001-2026-12-16.md) §§15–16. No automatic next package.

## Previous: AUTHORIZED-PROVIDER-001E-3 — CLOSED (accepted scope, 2026-12-11)
- Detay: `docs/archive/AUTHORIZED-PROVIDER-001E-3-2026-12-11.md` (+ `-DEVICE-2026-12-11.md`).

## Previous: AUTHORIZED-PROVIDER-001E-2 — CLOSED (accepted scope, 2026-12-11)
- Detay: `docs/archive/AUTHORIZED-PROVIDER-001E-2-2026-12-10.md` (+ `-DEVICE-2026-12-11.md`).

## Previous: AUTHORIZED-PROVIDER-001E-1 — CLOSED (accepted scope, 2026-12-10)
- Detay: `docs/archive/AUTHORIZED-PROVIDER-001E-1-2026-12-10.md` (+ `-DEVICE-2026-12-10.md`); 174/174 QA, device 9 PASS + 1 NOT RUN.

## Previous: AUTHORIZED-PROVIDER-001D — CLOSED (scoped player bridge, 2026-12-10)
- Detay: `docs/archive/AUTHORIZED-PROVIDER-001D-2026-12-10.md`; scoped Anime candidates reach the player verifier with zero global grants.

## Previous: AUTHORIZED-PROVIDER-001C — CLOSED (authorization repository, 2026-12-10)
- Detay: `docs/archive/AUTHORIZED-PROVIDER-001C-2026-12-10.md` (+ device archive); production authority stays fail-closed.

## Earlier: AUTHORIZED-PROVIDER-001A — authority foundation PASS (archived)

- Detail and evidence: `docs/archive/AUTHORIZED-PROVIDER-001A-2026-12-10.md`; production authorization stayed blocked.

## Earlier: ANIME-PLAYBACK-001A — controlled integration; real media blocked

Accepted 2026-12-09 with independent **186/186** selected tests (21 suites), separate pinned TLS 1/1 and AP-TV-01…11.
Production owner stayed unavailable, so only unavailable-safe behaviour was proven; the `72A660E5…` artifact is
superseded by the 2026-12-10 AUTHORIZED-PROVIDER-001A build. Details, AP-01…26, AP-TV matrix and data hashes:
[ANIME-PLAYBACK-001A archive](archive/ANIME-PLAYBACK-001A-2026-12-09.md). Nothing here is a current-APK or
real-media acceptance claim; current blockers are in the Current section above.

## Historical deployment snapshot (DEVICE-001 / HARDENING-003) — archived
- Superseded; detail and screenshots kept under `docs/archive/`. Active baseline is the CURRENT_STATE checkpoint.

## TV data baseline — archived
- Historical before/after data baseline; the active baseline is the CURRENT_STATE checkpoint (registry 3/0/3/1, firstInstallTime 2026-12-03 09:30:16).

## DEVICE-001 outcome — real native TV D-pad/UI smoke (archived)
- Accepted historical TV evidence; superseded by later device archives under `docs/archive/`.

## HARDENING-004 — BUL-30/31 CLOSED (archived)
- Historical accepted TV proof; detail and screenshots live under `docs/archive/`. No re-opening implied.

## Preserved accepted results — no silent closure or re-opening

- **BUL-29 CLOSED** by discriminating tests and actual separate CLI `tester · deepseek-v4.1-flash`:
  lowercased-key strip, PolicyDataSource 7/7 + PlaybackSecurity 9/9 = **16/16**, negative gate found real
  original leak, zero corrections, automatic pinned TLS 1/1 separately. Root grant/host/HTTPS model unchanged.
- BUL-24…28 remain accepted from HARDENING-002: Boolean store outcomes, cancellation-safe dialogs, manifest
  network+parse deadline, provider-header precedence and declared bounded catalog recreation. Earlier **50/50**
  focused tests are historical targeted evidence only, not this round's full-suite or device acceptance.
- HARDENING-001 fail-closed store/read/write, format compatibility and preserved tolerant strict/write role
  stay intact. The TV loss cause **SOURCE-003 stays unproven**. Code profiles (FullHD/Diziyou/FilmDozu) are
  not silently treated as installed sources. Do not auto-repair a missing or malformed registry.
- **BUL-26 reported manifest-deadline evidence gap remains a separate verify-later note.** This deployment
  and UI smoke do not reopen, invalidate or silently close that question, and generate no new deadline proof.
- Older BUL-08…13, BUL-15 `CatalogHomeActivity` refactor, BUL-17 AndroidTest cleanup, BUL-21 folder cleanup,
  and HARDENING-001 LOW observations remain **unchanged, not asserted closed by this task**. No unrelated fixes.
- Opaque Stremio provider namespaces are kept separate from TMDb/IMDb identities; no external-identity
  conversion: opaque `kitsu:` ids, MAL/AniList/AniDB remain separate from TMDb/IMDb and exact episode names.

## Other open requirements carried forward

These remain open; they cannot be inferred as PASS from a compile, previous screenshot or unrelated targeted QA:

- Stage6 native Anime catalog/meta work is accepted for its recorded scope: real declared catalogs/meta,
  bounded timeout/disconnect, exact opaque ID/type, paging and restore. Previous bounds corrections are not reverted.
- Kitsu genre filtering and declared skip semantics were separately proven protocol-correct. For skip-ignoring
  providers dedup/no-new-id must end "More". This demonstrated graceful degradation, not universal backend support.
- `configurationRequired` is **closed as a deliberate decision**: protocol-correct skip, approved browser-configured
  URLs can still be added, in-app configuration isn't promised or silently invented. No configured deployment
  or entitlement is implied from provider installation or catalog presence.
- Earlier focused subtitle/resolver proof is retained as API/identity evidence, not first-frame or render proof.
  Live audio/format/quality switching, manual explicit override, track popup Back/timer/anchoring/recreation,
  default-cold track state and native subtitle visibility still need appropriate runtime evidence.
- Global timeout→failure and label-based Turkish selection branches are not fully observed runtime behavior.
  Socket blocking may exceed soft coroutine deadlines; compile-only checks don't resolve that limit.
- Next/last episodes, season boundaries, audio/quality/unsupported/errors, physical remote seek/back, production
  provider E2E and genuine episode-media acceptance remain open. Metadata alone cannot confirm playback readiness.
- Detailed Archive cinematic/art layout, synopsis/action focus, favorites/offline restart and phone/tablet variants
  remain independently unverified. Current empty Listem observation doesn't prove all previous Archive flows.
- My List phone/long-list/removal-return-focus and TV cold-start poster focus still need current scoped checks;
  older C7 screenshots are not proof of this approved APK's current behavior.
- Home/Keşfet/genre/paging cold/error/retry, TTL/rate-limit/exhaustion, full counts, layout comparison, real-TMDb
  focus restoration after touch→D-pad, corrected artwork/title identity and More navigation remain only partly covered.
- M3U/Tilvids Continue/search, malformed/large playlists, redirects, URL history/PiP, registry/evidence expiry
  and actual persistent catalog behavior are not comprehensively evaluated by this narrow deployment round.
- Physical TV/remote, dedicated tablet/phone hardware/TalkBack (excluded by prior user choice) remain NOT RUN.
  `TmdbSeriesListActivity` orphan keep/remove decision, legacy QA-05 ERROR and QA-07 subtitle legs stay open.
- Full suite, lint, Release, PO and unrelated cleanup were not rerun for transfer. Local commit is Owner-authorized; push remains Owner-only.
  Worktree preservation means the current Device report does not delete, stage or overwrite any older edits.

## Maintenance rule

Keep active requirements and limits; add PASS only when observed with real discriminating evidence and the
actual required role. Preserve historical decisions and count/hash semantics in `docs/archive/INDEX.md`.
New focused fixes and QA correction rounds must be separately requested; never convert an unavailable device,
empty catalog, disabled source, synthetic body/preflight result or launch success into native-playback PASS.
