# Clear removal and visible TV genre-overflow focus — 2026-11-10

## Request and scope

- User removed the requirement for Keşfet's **Filtreyi temizle** action and reported that TV focus on
  **Tüm türler** was hard to distinguish on the installed reference APK `E367983A…CAE3607`.
- Remove the view/string/listener, clear-specific focus token/restore/key paths. Keep Tür seç and
  existing layout/filter/summary behaviour; type Tümü and genre Tümü reset only their own filter.
- Make pinned Keşfet overflow and inline Movie/Series overflow visibly focused with light fill,
  contrasting dark text and accent stroke; idle remains dark/white. Normal genre selected-red
  styling unchanged; no scaling or geometry jumps. Clear default tint if it masks focus states.
- Overflow Up returns to selected type rather than a removed control. Panel Back restores overflow;
  old saved focus targets must fall back safely to visible controls.

## Ownership / evidence boundaries

- Existing real Developer `/root/remaining_test_cleanup` implements and runs affected prechecks;
  root maintains docs. Analyst/Tester/QA/PO remain suspended; no independent verdict.
- Preserve all earlier uncommitted edits. No new APK/device/live provider/TMDB/build configuration,
  dependency/schema change or commit/push for this task.
- Pre-change CURRENT_STATE, VALIDATION_BACKLOG and PROJECT_STRUCTURE copied byte-identically and
  SHA-256 checked; index points to all three snapshots. Earlier clear-action decision remains in
  `DISCOVER_REFERENCE_UI-2026-11-10.md` as historical scope superseded by this request.
- Planned bounded scope: existing CatalogDiscover8 + CatalogGenres8, strengthening relevant cases
  for clear absence, independent Tümü resets, pinned/inline focus enter/leave/contrast, drawer Back,
  navigation/restore and short-TV first-row geometry. No broad regression or preview loop planned.

## Developer verification

- Initial **15/16 PASS**, zero errors/skips: Discover8/1 failure, Genres8/0. Contrast, native/AppCompat
  tint removal, focus enter/leave, unchanged dimensions, Back restore and short-TV full row passed.
- Added legacy saved-target phase in `detailsReturnAndRecreationKeepKindGenreAndSelectedCard`
  exposed unknown `discover:clear` restoring without a visible focused view (test142). Correction
  normalizes unknown Discover control keys to the current selected kind token, preserving filters
  without retaining the deleted clear identifier or UI in production.
- Initial `.gradle/discover-overflow-focus-20261110/initial.log`, `initial-results/TEST-*.xml`;
  build failed in1m51s. Root read original suite counts. Only the same16 cases are rerun after fix.
- Correction1 still **15/16 PASS**, same legacy restored-focus assertion failed (1m42s).
  Color/tint/Back/dimensions/TV-row cases stayed green. Generic saved-key normalization alone did
  not establish a visible focus owner, so the issue is not marked fixed. Evidence `correction1.log`,
  `correction1-results/`. A failure-only focus/ancestor diagnostic is restricted to that one existing
  failing method before any further production correction; no broad unchanged-code rerun.
