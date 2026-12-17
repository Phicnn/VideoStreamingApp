# Current operational state

Updated: 2026-12-03. Read this record first; history is in `docs/archive/`.

## WORKFLOW-002 — models and targeted checks (2026-12-03)

- **Orchestrator / Analyst / Developer / documentation (Kimi):**
  `infron/moonshotai/kimi-k3.1-pro:free`.
- **Tester / targeted unit and regression QA (DeepSeek):**
  `opencode-go/deepseek-v4.1-flash`. The installed `opencode models` output did not include an ID
  ending in `1017`; that suffix was not appended or treated as a fabricated new model ID.
- `opencode.jsonc` maps build/analysis/development to Kimi and tester to DeepSeek v4.1; PO is
  disabled. OpenCode v2.4.0 `debug config` / `debug agents` reads those exact model assignments.
- Infron uses the existing DSH credential ref (`~/.dsh/.credentials.yaml` → `refs.INFRON_API_KEY`),
  never committed or printed. On 2026-12-03 Infron Kimi/GLM free routes were live-verified (HTTP 200).
  The paid `z-ai/glm-5.3` entry was removed at the user's request; `opencode reload` was executed.
- `.codex/agents/*.toml`, `.codex/WORKFLOW.md`, `AGENTS.md` and `.dsh/agent-adapters.md` mirror:
  Kimi develops/fixes; DeepSeek independently tests when applicable; PO is suspended.
- RAPID mode: targeted unit/build/device checks after changes and a fresh Tester after corrections.
  Broad QA is only when useful. Full suite/lint/Release only when specifically required.
- **Delegation fact:** the earlier config-only DSH run rejected `opencode-go`; a saved model ID is not
  provider authorization. Real independent runs require the configured Session policy, never a
  silent parent-model fallback. Config introspection alone is not a functional PASS.

## DATA-SAFETY-001 — mandatory safeguards (2026-12-03)

- Do not uninstall the app, clear storage or wipe an AVD. Never modify Application ID or signing;
  update only over the existing application. Stop on signature/install errors instead of retrying
  by clearing data.
- Do not automatically reset/repair user sources, history, favourites, Room, preferences or stored
  progress. Do not run Git reset/clean/stash or bulk rollback.
- The source-loss suspicion is not removed: the TV registry was observed empty/missing in SOURCE-003;
  FullHD/Diziyou/FilmDozu remain code profiles, not verified installed sources. Exact cause is not
  provable. Pixel AVD state is unknown; do not start it or inspect/modify its data without approval.
- TV `emulator-5554` uses `com.yourname.app`, user 0. Preserve every preexisting worktree change;
  HEAD is `3aceff4`; no commit/push is authorized.

## UI/UX FREEZE — permanent project constraint

- **Until the user explicitly approves unfreezing, preserve the existing BESWatch TV, phone and tablet UI/UX.** General design, theme, colors, navigation, menu structure, poster sizes and existing layouts must not change.
- Anime must use the existing BESWatch design components. Add only strictly required UI for the new function to work.
- No visual improvements, redesign or out-of-scope UI refactoring. This is a permanent project constraint, not a preference.

## Current implemented app and latest evidence

- Normal flow is BESWatch → TMDb/detail → native Media3. Do not develop normal WebView web
  navigation or virtual cursor flows; `DirectWebPlayerActivity` is only a diagnostic/fallback.
- Stremio is preserved: `StremioAddonStore`, `StremioClient`, `StremioIdentityMapper`,
  `StremioPlaybackResolver`, `StremioCandidateProvider`, `StremioMultiSourceEngine` and
  `StremioPlaybackSupport` connect TMDb IMDb subjects to `PlaybackSessionStore` and
  `ArchivePlayerActivity`; no alternate player has been created.
- STREMIO-003 recognizes stream/catalog/meta/subtitles (string/object resources), filters
  All/Film/Series/Anime/Subtitles, requests subtitle endpoints and feeds `ResolvedSubtitleTrack`
  into existing Media3 tracks, with Turkish preferred. Manifest registration, API subtitle results,
  filter contents and persistence are now verified in STREMIO-003.1; actual playback is separate.
- **STREMIO-003.1 (2026-12-03):** all three user-approved live manifests were registered through
  the normal Stremio add-on UI: OpenSubtitles v3 (`subtitles`, `movie/series`, `tt`), Anime Kitsu
  (`catalog/meta/subtitles`, `kitsu/mal/anilist/anidb`), Anime Catalogs (`catalog/meta`, `kitsu:`).
  TV displays `3 / 3 add-on`; Anime=2/3; Subtitles=2/3; Film/Series each=3/3. Force-stop plus native
  relaunch preserved all three and an identical SharedPreferences SHA-256.
- **Independent DeepSeek TESTED (granted user authorization):** actual separate OpenCode run used
  `tester · deepseek-v4.1-flash` = the GUI's **DeepSeek V4.1 Flash 1017**, provider OpenCode Go.
  DSH's own provider list still rejected opencode-go; that tool whitelist, not user authorization,
  caused the original denial. No model-ID change was made.
- Final focused resolver test XML **2026-12-03T14:03:41: 1/1 PASS**, failures/errors/skips 0:
  movie expected=actual 50 (Turkish 7), episode expected=actual 50 (Turkish 4). Earlier independent
  baseline/corrected manifest tests also returned positive. Kimi checks are not labelled DeepSeek.
- Production binding fixes: `StremioPlaybackResolver(appContext)` returns `ResolvedSubtitleTrack`
  via the independent `StremioSubtitlesSupport` endpoint path, passing the **root** IMDb `tt…` once;
  `SeriesEpisode` adds season/episode. Turkish sorting precedes output cap 50; actual provider
  subtitle MIME is SRT. First-frame/native-rendered subtitle is still not claimed.
- Earlier faults were substring/prefix rejection and slow cold-manifest timeouts (12–16 s), so
  separate manifest read bound is 20 s; streams/subtitles keep existing deadlines, no new player.
- **Still BLOCKED/NOT RUN:** real authorized direct stream → Media3 subtitle rendering, actual
  multi-stream selection and source playback. No eligible authorized stream was provided by these
  three add-ons; none was invented. SRT `application/x-subrip` header and code mapping are verified,
  but first-frame/subtitle UI are not claimed. Anime catalog content/configuration is also NOT RUN.
- Debug APK **13,380,841 B**, SHA-256
  `FC136C16B0079151D109F4701EAC3A6ACB3C05FD485C418D3053C1423A11AD24`, installed via `install -r`
  on `emulator-5554`, matching on-device base.apk. Final activity is `StremioAddonsActivity`, not
  empty. HEAD `3aceff4`; worktree snapshot 78 including the documentation archive, no commit.
  Three actual OpenCode tester rounds completed through the user's explicit authorization; the
  final correction has independent PASS. Full suite/lint/Release/PO were not run.

## Constraints and history

- Preserve existing code, Room schema and data. No Kotlin/Gradle/SDK/Media3/dependency upgrades.
  CloudStream runtime remains deferred; licensing/security is unresolved.
- Historic counts are not this APK's proof. Archives in `docs/archive/INDEX.md`, including the
  pre-WORKFLOW-002 `CURRENT_STATE` snapshot.

## Next constraint

- Actual native video/subtitle render still needs an authorized direct stream. Do not invent one.
  Pixel AVD and the legacy source-loss issue remain untouched.
