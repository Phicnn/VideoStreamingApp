package com.yourname.app.data.catalog

import org.junit.Assert.*
import org.junit.Test

class ContentIdentityTest {
    private val uuid = "12345678-1234-1234-1234-123456789abc"
    @Test fun archiveIdentityIsRepeatableScopedMovieAndHasExactLegacyAlias() {
        val first = SourceContentIdentity.archiveFeatureFilm("film_1")!!
        val again = SourceContentIdentity.archiveFeatureFilm("film_1")!!
        assertEquals(ContentKind.MOVIE, first.kind)
        assertFalse(first.isPending)
        assertEquals(first.content!!.id, again.content!!.id)
        assertEquals("archive.feature_films:film_1", first.content!!.id.toString())
        assertEquals("archive:film_1", first.legacyArchiveAlias)
        assertEquals(first.content!!.id, ContentId.fromLegacyArchiveAlias(first.legacyArchiveAlias!!))
        assertNull(SourceContentIdentity.archiveFeatureFilm("bad:id"))
    }
    @Test fun providerLocalUuidDoesNotImplySharedIdentityOrVideoClassification() {
        val archive=SourceContentIdentity.archiveFeatureFilm(uuid)!!
        val tilvids=SourceContentIdentity.tilvids(uuid.uppercase())!!
        assertEquals(archive.providerLocalId,tilvids.providerLocalId)
        assertNotEquals(archive.provider,tilvids.provider)
        assertEquals(ContentKind.UNKNOWN,tilvids.kind)
        assertTrue(tilvids.isPending); assertNull(tilvids.content); assertNull(tilvids.legacyArchiveAlias)
        assertNull(SourceContentIdentity.tilvids("https://example.org/video.mp4"))
        assertTrue(runCatching { tilvids.linkShared(ContentIdentity.shared("imdb","tt1234567",ContentKind.VIDEO)) }.isFailure)
    }
    @Test fun reliableCommonReferenceLinksOnlyKnownMatchingTypesAndNamespacesStaySeparate() {
        val first=SourceContentIdentity.archiveFeatureFilm("first")!!
        val second=SourceContentIdentity.archiveFeatureFilm("second")!!
        assertNotEquals(first.content!!.id,second.content!!.id)
        val reference=ContentIdentity.shared("IMDB","tt1234567",ContentKind.MOVIE)
        val same=ContentIdentity.shared("imdb","tt1234567",ContentKind.MOVIE)
        assertEquals(reference.id,same.id)
        assertTrue(first.linkShared(reference).content!!.sameContentAs(second.linkShared(same).content!!))
        assertEquals("archive:first",first.linkShared(reference).legacyArchiveAlias)
        assertNull(reference.id.legacyArchiveAlias)
        val series=ContentIdentity.shared("imdb","tt1234567",ContentKind.SERIES)
        assertNotEquals(reference.id,series.id)
        assertFalse(reference.sameContentAs(series))
        assertTrue(runCatching { first.linkShared(series) }.isFailure)
        assertNotEquals(ContentIdentity.shared("tmdb","123",ContentKind.MOVIE).id,ContentIdentity.shared("tmdb","123",ContentKind.SERIES).id)
        assertNotEquals(reference.id,ContentIdentity.shared("other","tt1234567",ContentKind.MOVIE).id)
        assertNotEquals(first.content!!.id,ContentIdentity.shared("archive.feature_films","first",ContentKind.MOVIE).id)
    }
    @Test fun sharedReferencesRejectUnknownTypesUrlsControlsAndDelimiterInjection() {
        for ((namespace,value) in listOf("bad:namespace" to "123", "" to "123", "tmdb" to "https://example.org/movie.mp4", "tmdb" to "a:b", "tmdb" to " ", "tmdb" to "line\nvalue")) {
            assertTrue(runCatching { ContentIdentity.shared(namespace,value,ContentKind.MOVIE) }.isFailure)
        }
        assertTrue(runCatching { ContentIdentity.shared("tmdb","123",ContentKind.UNKNOWN) }.isFailure)
    }
    @Test fun malformedLegacyAliasesNeverBecomeContentKeys() {
        for (alias in listOf("archive:","archive:archive:film","archive:../film","archive:film?other", "archive:film%3Aother","Archive:film","other:film","archive:film\n")) {
            assertNull(alias,ContentId.fromLegacyArchiveAlias(alias))
        }
    }
    @Test fun locatorOnlyProvidersRemainPendingWithoutAnyDurableOrProviderLocalKey() {
        for (provider in listOf(ContentProvider.M3U,ContentProvider.HLS)) {
            val identity=SourceContentIdentity.pending(provider)
            assertEquals(ContentKind.UNKNOWN,identity.kind)
            assertTrue(identity.isPending); assertNull(identity.content); assertNull(identity.providerLocalId); assertNull(identity.legacyArchiveAlias)
        }
    }
}
