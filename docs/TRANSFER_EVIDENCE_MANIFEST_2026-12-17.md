# Portable evidence manifest — 2026-12-17

## Transfer boundary

Tracked docs preserve essential commands/counts/verdicts/APK hashes; raw private responses/logs are not committed. All directories below are workstation-only until Owner separately backs up reviewed content. Existing .gitignore excludes .gradle/, .kotlin/, .gradle-*/, **/build/, stage caches, docs/evidence/*.log, .idea/, *.iml, local.properties, *.jks, *.keystore. Raw .dsh sessions/root QA logs are also excluded from staging even though not all are ignored. No broad ignore edit conceals work. No APK/cache/raw log/database/preferences/emulator data included.

Backup only to Owner-controlled secure storage after reviewing/redacting URLs, tokens, provider configuration, cookies, headers and personal data. Do not publish raw directories. Production signing keys excluded. Two synthetic public test-only PKCS12 fixtures explicitly approved by Owner for Git: app/src/androidTest/assets/scoped-tls-fixture.p12 and app/src/test/resources/poc02b/keystore.p12. They are test server fixtures, never production signing/trust.

| Local-only evidence | Availability |
|---|---|
| `.gradle/anime-artwork-001/` | present |
| `.gradle/anime-artwork-001-tv-2026-12-17/` | present |
| `.gradle/ase001-2026-12-17/` | present |
| `.gradle/ase001-tv-2026-12-17/` | present |
| `.gradle/adui001-tv-2026-12-17/` | present |
| `.gradle/adui-b1/` | present |
| `.gradle/adui-b1-tv-2026-12-17/` | present |
| `.gradle/amh001-tv-2026-12-17/` | present |
| `.gradle/eart-sec-001/` | present |
| `.gradle/re-tv-final-2026-12-16/` | present |
| `.gradle/stremio-004/` | present |

Artwork/source and device evidence: anime-artwork directories. Single-hop/B-1: ase001 directories. Original detail FAIL/PARTIAL: adui001-TV; ADUI-B1 RED/correction/revalidation: adui-b1 directories. Multi-hop raw page/relations/meta/captures: amh001-TV. Developer/independent episode-artwork logs/XML: eart-sec-001. Unified final device: re-tv-final. Original saved thumbnail provider metadata: stremio-004. These are local evidence directories, not build-cache backup instructions.

Device EVIDENCE.md records exact historical commands. Artwork build: .\gradlew.bat :app:assembleDebug --console=plain. Single-hop/ADUI-B1/multi-hop: .\gradlew.bat -g .gradle-ci17 --console=plain :app:assembleDebug. Historic installation: adb -s emulator-5554 install -r app/build/outputs/apk/debug/app-debug.apk. None executed for transfer.

| Accepted artifact | APK SHA-256 | Evidence |
|---|---|---|
| Artwork | FAAC54DC4A730DAF1ADBFAB4D3DB8130895AAFAE9E0407157F93074D50BD63B4 | ART-TV01…05 PASS |
| Single-hop | EF32F59FB9FF956D7969F30924DFD08A951983C11FB7C37B35CF5CEEA3C7FDB8 | essential missing-root gate PASS; partial/not-run limits in archive |
| ADUI-B1 | 006C7BCDCD0CF9BC72CF3A46803D62B44ACC8535762BD4DD31F91A9AC945C315 | TV01…04 revalidation PASS; original FAIL/PARTIAL preserved |
| Multi-hop | 24B798C388082822C1437F37749CADF6983BD6DA8DB0FDD3FBC7B4B1169AA8A8 | TV01 PARTIAL;02/04/07 PASS;03/05/06/08 observed-scope PASS |

Latest three APKs16,351,155B. Device archives preserve signing/firstInstallTime/install-r/hash/clock/logcat/data evidence;12/12 hashes unchanged;0 FATAL/ANR/player starts in recorded windows. They predate episode artwork and do not prove its live/runtime behavior. Earlier exact quality history and limitations preserved in closure archives and pre-transfer snapshot.

## Episode artwork validation

[Portable original developer commands/history](evidence/EART-SEC-001-DEVELOPER-2026-12-17.md): preliminary62/62; fixture compilation failure; broad146/150/four failures; corrected TLS7/7. Final changed-class82 across two runs; three obsolete identity fixtures FAIL. Original ignored HANDOFF.md unchanged; its pending-QA wording is historical.

Independent18:04:28–18:08:51 Istanbul: seven combined classes82 and separate legacy15, all0 failures/errors/skips/exit0. QA1/corrections0. Sandbox pretest SDK denial then authorized success; controlled local socket/TLS passed; unchanged pinnedRealTlsTest excluded; no external requests. XML timestamps15:06 etc. are UTC; directory suffix1506 is not Istanbul time. Verbatim independent shell transcript not present in the supplied XML directory; no invented shell flags. Actual selection was :app:testDebugUnitTest for seven classes below excluding :app:pinnedRealTlsTest, followed by separate ArchiveThumbnailLoaderTest. Developer exact original commands in portable report. No reruns for transfer.

Counts/hashes below read from saved .gradle/eart-sec-001/independent-qa-20261217-1506-xml/. Raw XML including host metadata remains local-only. Total97 spans two invocations.

| XML class | Tests | Failures/errors/skips | SHA-256 |
|---|---:|---|---|
| ArchiveThumbnailLoaderTest | 15 | 0/0/0 | 40da2a924ad49e0964914005b0598e9e589896274790a370d59d264c250db624 |
| ArtworkOnlyConnectionTest | 7 | 0/0/0 | ef7c4a7e13b3f7a04bfe3cf4ad6d55ef5177e41c1c427ffd166b552a7dd46d2b |
| ArtworkPublicAddressTest | 4 | 0/0/0 | 6b87fe710aabf6ebfc67c7693d2719066921022e6a6a024ba58271f42754b796 |
| EpisodeArtworkLoaderTest | 11 | 0/0/0 | 45fda18ef2b0654e43677dcb9b88bf32d0f6f9d576ac008c5044481765339197 |
| EpisodeArtworkPolicyTest | 6 | 0/0/0 | 85c02c4b2c2bcada7a35cb32ad72f818ed7ffd58c2c2c09cefa7e2c2009cc323 |
| StremioAnimeCatalogTest | 18 | 0/0/0 | bca1dee4511f233cd24222663c8dc8f12cb1fdedcf868ba76d1b98cfdbd4918e |
| AnimeDetailsActivityTest | 31 | 0/0/0 | ee36e2a13c2e17d4812449405ee5f3631ee271ea34f037647a17aac670528ad8 |
| AnimeEpisodeArtworkAdapterTest | 5 | 0/0/0 | bc22b1e234f25e45713edd7c603c55b213c307e40a82a8b79df5052da12a7227 |

## Remaining uncommitted session/evidence paths

73 expanded paths intentionally excluded and preserved. These are prompts/outputs/logs/raw QA XML, not omitted implementation. Separate reviewed secure backup if required.

- `.dsh/adui001/b1-err.txt`
- `.dsh/adui001/b1-out.md`
- `.dsh/adui001/b1-prompt.txt`
- `.dsh/adui001/b1-qa-prompt.txt`
- `.dsh/adui001/fix-prompt.txt`
- `.dsh/adui001/gpt-err.txt`
- `.dsh/adui001/gpt-out.md`
- `.dsh/adui001/probe3-err.txt`
- `.dsh/adui001/probe3-out.txt`
- `.dsh/adui001/prompt.txt`
- `.dsh/adui001/qa-prompt.txt`
- `.dsh/adui001/qa-run.log`
- `.dsh/ap001e3/tester-err.txt`
- `.dsh/ap001e3/tester-out.md`
- `.dsh/ap001e3/tester-prompt.txt`
- `.dsh/ap001e3/tester2-err.txt`
- `.dsh/ap001e3/tester2-out.md`
- `.dsh/ase001/b1-prompt.txt`
- `.dsh/ase001/b1-qa-exit.txt`
- `.dsh/ase001/b1-qa-prompt.txt`
- `.dsh/ase001/b1-qa-run.log`
- `.dsh/ase001/gpt-err.txt`
- `.dsh/ase001/gpt-out.md`
- `.dsh/ase001/probe-err.txt`
- `.dsh/ase001/probe-out.txt`
- `.dsh/ase001/probe2-err.txt`
- `.dsh/ase001/probe2-out.txt`
- `.dsh/ase001/prompt.txt`
- `.dsh/ase001/qa-prompt.txt`
- `.dsh/ase001/qa-run.log`
- `.dsh/aus001/accept-prompt.txt`
- `.dsh/aus001/b3-prompt.txt`
- `.dsh/aus001/b3-qa-fresh-xml/TEST-com.beswatch.app.ui.catalog.AnimeHomeIntegrationTest.xml`
- `.dsh/aus001/b3-qa-fresh-xml/TEST-com.beswatch.app.ui.catalog.ArchiveMyListHomeTest.xml`
- `.dsh/aus001/b3-qa-fresh-xml/TEST-com.beswatch.app.ui.catalog.CatalogShowcaseTest.xml`
- `.dsh/aus001/b3-qa-fresh-xml/TEST-com.beswatch.app.ui.catalog.SourceSearchActivityTest.xml`
- `.dsh/aus001/b3-qa-legacy/TEST-com.beswatch.app.data.stremio.AnimeEpisodeIdentityTest.xml`
- `.dsh/aus001/b3raw-err.txt`
- `.dsh/aus001/b3raw-out.md`
- `.dsh/aus001/b3raw-prompt.txt`
- `.dsh/aus001/cor-prompt.txt`
- `.dsh/aus001/fix-err.txt`
- `.dsh/aus001/fix-out.md`
- `.dsh/aus001/fix-prompt.txt`
- `.dsh/aus001/fix2-err.txt`
- `.dsh/aus001/fix2-out.md`
- `.dsh/aus001/fix2-prompt.txt`
- `.dsh/aus001/gpt-err.txt`
- `.dsh/aus001/gpt-out.md`
- `.dsh/aus001/prompt.txt`
- `.dsh/aus001/qa-cor-legacy.log`
- `.dsh/aus001/qa-cor-run1.log`
- `.dsh/aus001/qa-cor-run2-forced.log`
- `.dsh/aus001/qa-cor-xml/TEST-com.beswatch.app.data.stremio.AnimeSeriesGroupingTest.xml`
- `.dsh/aus001/qa-cor-xml/TEST-com.beswatch.app.data.stremio.KitsuRelationClientTest.xml`
- `.dsh/aus001/qa-cor-xml/TEST-com.beswatch.app.ui.catalog.AnimeHomeIntegrationTest.xml`
- `.dsh/aus001/qa-cor-xml/TEST-com.beswatch.app.ui.stremio.AnimeCatalogActivityTest.xml`
- `.dsh/aus001/qa-cor-xml/TEST-com.beswatch.app.ui.stremio.AnimeDetailsActivityTest.xml`
- `.dsh/aus001/qa-cor-xml/TEST-com.beswatch.app.ui.stremio.AnimeUnifiedCatalogTest.xml`
- `.dsh/aus001/qa-cor-xml/legacy/TEST-com.beswatch.app.data.stremio.AnimeEpisodeIdentityTest.xml`
- `.dsh/probe-err.txt`
- `.dsh/probe-out.txt`
- `qa-aus-accept-forced.log`
- `qa-aus-accept-forced2.log`
- `qa-aus-accept-forced3.log`
- `qa-aus-accept-forced4.log`
- `qa-aus-accept-run1.log`
- `qa-b3-forced-run.log`
- `qa-b3-fresh-run.log`
- `qa-b3raw-qa-forced.log`
- `qa-b3raw-qa-run1.log`
- `qa-round2-run1.log`
- `qa-run1.log`
