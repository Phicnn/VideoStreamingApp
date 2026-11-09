# Historical archive index

Purpose: locate historical detail without opening whole archives. Each row names the topic, the
date range, the archive file and the heading to jump to. Historical status is the status **at the
time it was written** — it is not a current claim.

| Topic | Date | Archive file | Heading |
| --- | --- | --- | --- |
| Operational record before approved compact Home design | 2026-11-09 | `CURRENT_STATE-before-compact-home-2026-11-09.md` | whole file |
| Open validation before approved compact Home design | 2026-11-09 | `VALIDATION_BACKLOG-before-compact-home-2026-11-09.md` | whole file |
| User-authorized latest TV debug APK build/install/open | 2026-11-09 | `TV_INSTALL-2026-11-09.md` | whole file |
| Implemented grid continuation and incremental Developer checks | 2026-11-09 | `CATALOGUE_GRID-2026-11-09.md` | `Scope and decisions`, `Actual verification sequence` |
| Architecture before catalogue paging UI/LEFT-only rail integration | 2026-11-09 | `PROJECT_STRUCTURE-before-grid-2026-11-09.md` | `Ana sayfa ve katalog yüzeyi`, `Gezinme ve arayüz yapısı` |
| DeepSeek grid handoff before Codex continuation (includes superseded checkpoint) | 2026-11-09 | `CURRENT_STATE-before-grid-2026-11-09.md` | `Next task — Codex handoff`, `Checkpoint and worktree` |
| Open validation register before grid continuation | 2026-11-09 | `VALIDATION_BACKLOG-before-grid-2026-11-09.md` | `Current global state`, `Home / catalogue surface` |
| Pre-compaction operational state (all earlier status entries) | 2026-10-30 → 2026-11-06 | `CURRENT_STATE-through-2026-11-06.md` | whole file (373 lines) |
| Original mixed structure/history document | 2026-10-30 → 2026-11-06 | `PROJECT_STRUCTURE-through-2026-11-06.md` | whole file (372 lines) |
| Original validation register (all gates, QA/PO rounds) | 2026-10-30 → 2026-11-06 | `VALIDATION_BACKLOG-through-2026-11-06.md` | whole file (1919 lines) |

## Where to look in the validation archive

| Subject | Archive file | Heading to search |
| --- | --- | --- |
| TV reference layout / His Girl Friday | `VALIDATION_BACKLOG-through-2026-11-06.md` | `TV reference alignment / His Girl Friday` |
| Settings gear and About/credits | `VALIDATION_BACKLOG-through-2026-11-06.md` | `Settings gear at bottom of left rail`, `Attribution relocation` |
| TMDB metadata integration | `CURRENT_STATE-through-2026-11-06.md` | `TMDB metadata integration` |
| TMDB credential preparation | `CURRENT_STATE-through-2026-11-06.md` | `TMDB credential preparation` |
| Player controls, tracks and popups | `VALIDATION_BACKLOG-through-2026-11-06.md` | `Anchored translucent player options`, `Player bottom controls correction` |
| Details layout/hierarchy | `VALIDATION_BACKLOG-through-2026-11-06.md` | `Cinematic movie details`, `Archive Details information hierarchy` |
| C7 eight TV device checks and gates | `VALIDATION_BACKLOG-through-2026-11-06.md` | `C7 — eight TV device checks and independent gates` |
| Unified catalogue and search surface | `VALIDATION_BACKLOG-through-2026-11-06.md` | `UNIFIED-CATALOGUE-001`, `SEARCH-*` headings |
| Home shelves, availability, Retry | `VALIDATION_BACKLOG-through-2026-11-06.md` | `V3-AVAILABILITY-*`, `F4/F5`, `F4-RESIDUAL-001` |
| Resume/progress and My List | `VALIDATION_BACKLOG-through-2026-11-06.md` | `RESUME-*`, `MYLIST-*`, `FAVORITES-001` |
| Source management, URL entry, M3U/Tilvids | `VALIDATION_BACKLOG-through-2026-11-06.md` | `SOURCE-*`, `URL-ENTRY-002`, `M3U-CATALOG-001`, `TILVIDS-001` |
| Device gates (emulator rounds) | `VALIDATION_BACKLOG-through-2026-11-06.md` | `DEVICE GATE — QA-0` prefix, e.g. `DEVICE GATE — QA-015` |

Note: some topics appear in both archives. `CURRENT_STATE-through-2026-11-06.md` holds the operational
summaries (including the full TMDB integration and credential-preparation entries), while
`VALIDATION_BACKLOG-through-2026-11-06.md` holds the executed evidence, counts and QA/PO rounds. Use the
archive named in the row above.

## Reading rules

1. Start from `docs/CURRENT_STATE.md`; it holds current restrictions and pending work.
2. For architecture, read the matching section of `docs/PROJECT_STRUCTURE.md`.
3. For open validation items, read the matching component section of `docs/VALIDATION_BACKLOG.md`.
4. Open an archive only when the task needs the history, and then read the named heading, not the file.
