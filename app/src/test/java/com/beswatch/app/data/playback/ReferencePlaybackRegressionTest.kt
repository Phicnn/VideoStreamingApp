package com.beswatch.app.data.playback

import com.beswatch.app.data.stremio.CanonicalProviderSnapshotTest
import com.beswatch.app.data.stremio.ProviderAuthorizationRepositoryTest
import com.beswatch.app.ui.archive.ArchivePlayerAnimeActivityTest
import org.junit.runner.RunWith
import org.junit.runners.Suite

/** Reuse existing authority/player regressions within the bounded 001F verification command. */
@RunWith(Suite::class)
@Suite.SuiteClasses(
    CanonicalProviderSnapshotTest::class,
    ProviderAuthorizationRepositoryTest::class,
    ArchivePlayerAnimeActivityTest::class,
)
class ReferencePlaybackRegressionTest
