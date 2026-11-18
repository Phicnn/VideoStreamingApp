package com.beswatch.app.data.catalog

import android.content.Context
import com.beswatch.app.data.archive.ArchiveErrorKind
import com.beswatch.app.data.archive.ArchiveFailure
import com.beswatch.app.data.archive.M3uCatalogItem
import com.beswatch.app.data.archive.M3uCatalogRepository
import com.beswatch.app.data.archive.TilvidsVideo
import com.beswatch.app.ui.archive.ArchivePlayerActivity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SourceProgressTest {
    private val playlist = HomeSources.fromUrl("https://fixture.invalid/list.m3u?sourceKey=hidden")!!.copy(revision = 1)
    private val tilvids = HomeSources.fromUrl("https://tilvids.com")!!.copy(revision = 2)
    private val uuid = "69aa37d5-f481-4d7c-98ad-729b764842ae"

    @Test fun separateEpisodesAndSourcesSaveAndHideWithoutPersistingAddresses() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val preferences = context.getSharedPreferences("source-progress-test", Context.MODE_PRIVATE)
        val store = SourceProgressStore(preferences)
        val first = SourceResumeRef.forId(playlist, "show-e1")!!
        val second = SourceResumeRef.forId(playlist, "show-e2")!!
        val other = SourceResumeRef.forId(HomeSources.fromUrl("https://other.invalid/list.m3u")!!, "show-e1")!!
        store.save(first, "Same title https://cdn.invalid/a.mp4?secret=abc", 1000, 4000)
        assertEquals(1000L, store.load(first))
        store.save(second, "Same title", 3000, 4000)
        store.save(other, "Same title", 2000, 4000)
        assertEquals(listOf(other, second, first), store.continuing().map { it.ref })
        assertEquals(0.25f, store.continuing().last().fraction, 0.001f)
        val saved = preferences.getString(SourceProgressStore.DOCUMENT, "")!!
        assertFalse(saved.contains("https")); assertFalse(saved.contains("sourceKey")); assertFalse(saved.contains("secret"))
        assertEquals("Same title", store.continuing().last().title)
        assertTrue(store.hide(first).await().isSuccess)
        assertEquals(listOf(other, second), store.continuing().map { it.ref })
        val reopened = SourceProgressStore(preferences)
        assertEquals(1000L, reopened.load(first))
        reopened.save(first, "Same title", 2000, 4000)
        reopened.save(second, "Same title", 0, 4000)
        assertEquals(listOf(first, other), reopened.continuing().map { it.ref })
    }

    @Test fun resolveUsesFreshProviderAddressAndRejectsMissingDuplicateOrChangedSource() = runBlocking {
        val first = SourceResumeRef.forId(playlist, "show-e1")!!
        var enabled = listOf(playlist)
        val initial = M3uCatalogRepository.parse("#EXTINF:-1 tvg-id='show-e1',Episode\na.mp4?sig=old", playlist.url).single()
        val fresh = first.resolve(initial.title, enabled = { enabled }, playlist = { url ->
            assertEquals(playlist.url, url)
            M3uCatalogRepository.parse("#EXTINF:-1 tvg-id='show-e1',Renamed\na.mp4?sig=new", url)
        })
        assertTrue(fresh.uri.endsWith("sig=new")); assertEquals("Renamed", fresh.title)
        assertEquals(ArchiveErrorKind.UNAVAILABLE, (runCatching {
            first.resolve(initial.title, enabled = { enabled }, playlist = { listOf(initial, initial.copy(videoUrl = fresh.uri)) })
        }.exceptionOrNull() as ArchiveFailure).kind)
        assertEquals(ArchiveErrorKind.NETWORK, (runCatching {
            first.resolve(initial.title, enabled = { enabled }, playlist = { throw IOException("fixture") })
        }.exceptionOrNull() as ArchiveFailure).kind)
        assertEquals(ArchiveErrorKind.UNAVAILABLE, (runCatching {
            first.resolve(initial.title, enabled = { enabled }, playlist = {
                enabled = listOf(playlist.copy(revision = 3)); listOf(initial)
            })
        }.exceptionOrNull() as ArchiveFailure).kind)
        enabled = emptyList()
        assertEquals(ArchiveErrorKind.UNAVAILABLE, (runCatching {
            first.resolve(initial.title, enabled = { enabled }, playlist = { throw AssertionError("Unexpected request") })
        }.exceptionOrNull() as ArchiveFailure).kind)
        val video = SourceResumeRef.forId(tilvids, uuid.uppercase())!!
        val resolved = video.resolve("Video", enabled = { listOf(tilvids) }, tilvids = { id ->
            assertEquals(uuid, id); "https://cdn.invalid/video.m3u8?sig=new"
        })
        assertTrue(resolved.uri.endsWith("sig=new"))
    }

    @Test fun normalAndContinueIntentsKeepResumeAndExplicitCaptionsIndependent() {
        val context = RuntimeEnvironment.getApplication()
        val media = WyzieMediaIdentity.from("tt0944947", "1", "2")!!
        val m3u = M3uCatalogItem("Episode", "https://cdn.invalid/a.mp4?sig=old", resumeId = "show-e2", subtitleIdentity = media)
        val item = HomeSources.playlistItem(m3u)
        val initial = ArchivePlayerActivity.sourceStreamIntent(context, playlist, item)!!
        val ref = ArchivePlayerActivity.validatedSourceResume(initial)!!
        assertEquals("show-e2", ref.itemId)
        assertEquals(m3u.videoUrl, ArchivePlayerActivity.validatedStream(initial))
        assertEquals(media, ArchivePlayerActivity.validatedSourceSubtitle(initial))
        val resume = ArchivePlayerActivity.sourceResumeIntent(context, ref, item.title)
        assertEquals(ref, ArchivePlayerActivity.validatedSourceResume(resume))
        assertNull(ArchivePlayerActivity.validatedStream(resume))
        assertNull(ArchivePlayerActivity.validatedSourceSubtitle(resume))

        val transient = ArchivePlayerActivity.sourceStreamIntent(context, playlist.copy(revision = 0), item)!!
        assertNull(ArchivePlayerActivity.validatedSourceResume(transient))
        assertEquals(m3u.videoUrl, ArchivePlayerActivity.validatedStream(transient))
        assertEquals(media, ArchivePlayerActivity.validatedSourceSubtitle(transient))
        val noId = ArchivePlayerActivity.sourceStreamIntent(context, playlist, HomeSources.playlistItem(m3u.copy(resumeId = null)))!!
        assertNull(ArchivePlayerActivity.validatedSourceResume(noId))
        assertEquals(media, ArchivePlayerActivity.validatedSourceSubtitle(noId))

        val video = HomeSources.tilvidsItem(TilvidsVideo(uuid, "Public Video"))!!
        val public = ArchivePlayerActivity.sourceStreamIntent(context, tilvids, video, "https://cdn.invalid/video.m3u8")!!
        assertEquals(uuid, ArchivePlayerActivity.validatedSourceResume(public)?.itemId)
        assertNull(ArchivePlayerActivity.validatedSourceSubtitle(public))
    }
}
