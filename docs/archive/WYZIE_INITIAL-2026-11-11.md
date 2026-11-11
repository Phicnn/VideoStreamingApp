# Initial Wyzie subtitle integration — 2026-11-11

- Archive Details passed a verified TMDB film ID to the debug emulator player. Wyzie search started in Turkish and offered English. The user subsequently limited external search to Turkish.
- Initial bilingual implementation passed five mock proxy tests, a loopback HTTP smoke test and 38 targeted Android unit tests across PlayerTrackControls, ArchivePlayerActivity and ArchiveDetailsTmdb.
- Generated BuildConfig had debug enabled and release disabled, with no Wyzie key field. Live Wyzie calls, APK installation and device playback were pending.

## Turkish-only APK and initial TV check

- The Turkish-only implementation passed the same three Android suites (38/38) and proxy suite (5/5). Build log `.gradle/wyzie-tv-build.log` records `:app:assembleDebug` in 19s. APK SHA-256 `49F4E3B693B1CA23815BD9019BD95E38769137808E0F5963CE4A98F2F6722EBF` installed successfully with `adb -s emulator-5554 install -r`.
- The TV reached the local proxy, which rejected an English query with HTTP 400. Initial Archive/TMDB DNS failed, so playback and subtitle rendering were not verified. The user paused device checks and then authorized a DNS-only restart. Android validated the network after restart, and Archive/TMDB/Wyzie names resolved. FilmHub opened on TV.
- Previous Listem-only APK `4A5D85A0…5FBD9C8` assembled in 18s, installed with `adb install -r` and cold-launched in 1121ms. Build log `.gradle/tv-mylist-install-20261111-build.log`. Earlier Series installation remains in `TV_SERIES_RAIL_INSTALL-2026-11-10.md`.

## Archive Continue subtitle fix

- Archive Details supplied a TMDB ID while the Continue entry sent only the Archive identifier. The player was updated to match the resolved title and year on an explicit subtitle search when the ID is missing, with positive session caching.
- Targeted offline `:app:testDebugUnitTest` passed 54/54 in 1m55s (PlayerTrackControls, ArchivePlayerActivity, ArchiveDetailsTmdb, ArchiveContinueHome and TmdbRepository), zero failures, errors or skips. The corrected APK and TV playback were pending.
