package com.beswatch.app.data.catalog

import android.util.AtomicFile
import com.beswatch.app.data.archive.ArchiveEntry
import com.beswatch.app.data.archive.M3uCatalogItem
import com.beswatch.app.data.archive.TilvidsVideo
import kotlinx.coroutines.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [AndroidAtomicRenameShadow::class])
class CatalogIndexStoreTest {
    @get:Rule val temporary=TemporaryFolder()
    private fun archive(revision:Long=1)=HomeSources.fromUrl("https://archive.org/details/feature_films")!!.copy(revision=revision)
    private fun items(title:String="Actual film")=HomeSources.archiveItems(listOf(ArchiveEntry("film",title,null)))
    private fun file(directory:File)=File(directory,"metadata.json")
    @Test fun restartRestoresTypedArchiveAliasSharedIdentityAndUnknownTilvidsWithoutPlayback()=runBlocking {
        val directory=temporary.newFolder()
        val tilvids=HomeSources.fromUrl("https://tilvids.com/")!!.copy(revision=2)
        val sources=listOf(archive(),tilvids)
        val store=CatalogIndexStore(directory,{sources})
        val shared=items().single().copy(identity=SourceContentIdentity.archiveFeatureFilm("film")!!.linkShared(ContentIdentity.shared("tmdb","123",ContentKind.MOVIE)))
        assertTrue(store.capture(archive(),listOf(shared),100))
        val uuid="12345678-1234-1234-1234-123456789abc"
        val video=HomeSources.tilvidsItems(listOf(TilvidsVideo(uuid,"Unknown classification","https://tilvids.com/static/thumbnails/public.jpg")))
        assertTrue(store.capture(tilvids,video,200))
        val snapshots=CatalogIndexStore(directory,{sources}).read()
        assertEquals(2,snapshots.size)
        val film=snapshots.single { it.provider==HomeProvider.ARCHIVE }
        assertEquals(100L,film.observedAt); assertEquals(1L,film.revision)
        assertEquals("archive:film",film.rows.single().identity.legacyArchiveAlias)
        assertEquals("external.tmdb.movie:123",film.rows.single().identity.content!!.id.toString())
        assertEquals("https://archive.org/services/img/film",film.rows.single().cover)
        val pending=snapshots.single { it.provider==HomeProvider.TILVIDS }.rows.single()
        assertEquals(uuid,pending.identity.providerLocalId); assertEquals(ContentKind.UNKNOWN,pending.identity.kind); assertNull(pending.identity.content)
        assertEquals("https://tilvids.com/static/thumbnails/public.jpg",pending.cover)
        assertFalse(file(directory).readText().contains("playback"))
    }
    @Test fun anonymousPlaylistAndHlsMetadataNeverPersistLocatorsSignedCoversOrSelectionIds()=runBlocking {
        val directory=temporary.newFolder()
        val playlist=HomeSources.fromUrl("https://source.invalid/list.m3u?token=SOURCE_SECRET")!!.copy(revision=1)
        val hls=HomeSources.fromUrl("https://source.invalid/live.m3u8?token=HLS_SECRET")!!.copy(revision=2)
        val store=CatalogIndexStore(directory,{listOf(playlist,hls)})
        val entries=HomeSources.playlistItems(listOf(M3uCatalogItem("Actual title","https://media.invalid/STREAM_SECRET.mp4?token=TOKEN_SECRET","https://art.invalid/LOGO_SECRET.jpg?signature=SIGNED_SECRET")))
        assertTrue(store.capture(playlist,entries,1)); assertTrue(store.capture(hls,HomeSources.load(hls),2))
        val body=file(directory).readText()
        for (secret in listOf("SOURCE_SECRET","HLS_SECRET","STREAM_SECRET","TOKEN_SECRET","LOGO_SECRET","SIGNED_SECRET","playbackUrl","localId\":\"https","source.invalid/list")) assertFalse(secret,body.contains(secret))
        store.read().flatMap { it.rows }.forEach { row -> assertNull(row.identity.content); assertNull(row.identity.providerLocalId); assertNull(row.cover) }
        val signed=items().single().copy(poster="https://archive.org/services/img/film?signature=SIGNATURE")
        val archiveStore=CatalogIndexStore(directory,{listOf(archive())})
        assertTrue(archiveStore.capture(archive(),listOf(signed),3)); assertNull(archiveStore.read().single().rows.single().cover)
        assertFalse(file(directory).readText().contains("SIGNATURE"))
    }
    @Test fun disabledRemovedReaddedAndForeignRevisionsAreExcludedThenPrunedOnlyFromOwnedIndex()=runBlocking {
        val directory=temporary.newFolder(); val unrelated=File(directory,"keep.txt").apply { writeText("untouched") }
        var enabled=listOf(archive())
        val store=CatalogIndexStore(directory,{enabled})
        assertTrue(store.capture(archive(),items(),1))
        enabled=emptyList(); assertTrue(store.read().isEmpty())
        assertTrue(store.reconcile()); assertTrue(store.read().isEmpty())
        enabled=listOf(archive(3)); assertFalse(store.capture(archive(1),items("Old"),2))
        assertTrue(store.capture(archive(3),items("New"),3))
        enabled=listOf(archive(4)); assertTrue(store.read().isEmpty())
        assertFalse(store.capture(archive(3),items("Stale"),4))
        assertEquals("untouched",unrelated.readText())
        assertTrue(store.reconcile()); assertFalse(file(directory).readText().contains("New"))
    }
    @Test fun fieldItemSourceAndByteBoundsAreEnforcedWithoutOverwritingInvalidDocuments()=runBlocking {
        val directory=temporary.newFolder()
        var enabled=(0..9).map { HomeSources.fromUrl("https://example.org/$it.m3u")!!.copy(revision=it.toLong()+1) }
        val store=CatalogIndexStore(directory,{enabled})
        val rows=HomeSources.playlistItems((0..14).map { M3uCatalogItem("Long\n"+"a".repeat(500),"https://example.org/$it.mp4") })
        enabled.forEach { assertTrue(store.capture(it,rows,1)) }
        assertEquals(10,store.read().size)
        assertTrue(store.read().all { it.rows.size==10 && it.rows.all { row -> row.title.length==240 && !row.title.contains('\n') } })
        assertTrue(file(directory).length()<=CatalogIndexStore.MAX_BYTES)
        val unicode=rows.take(1).map { it.copy(title="a".repeat(239)+"😀"+"\n".repeat(10_000)) }
        assertTrue(store.capture(enabled.first(),unicode,2))
        assertEquals("a".repeat(239),store.read().first { it.sourceDigest==CatalogIndexStore.digest(enabled.first().key) }.rows.single().title)
        val good=file(directory).readBytes()
        enabled=enabled+HomeSources.fromUrl("https://example.org/extra.m3u")!!.copy(revision=11)
        assertFalse(store.capture(enabled.last(),rows,2)); assertArrayEquals(good,file(directory).readBytes())
        enabled=enabled.take(10)
        val malformed=JSONObject(good.toString(Charsets.UTF_8)).apply { getJSONArray("sources").getJSONObject(0).getJSONArray("rows").getJSONObject(0).put("title","b".repeat(241)) }.toString().toByteArray()
        for (bad in listOf(malformed,ByteArray(CatalogIndexStore.MAX_BYTES+1))) {
            file(directory).writeBytes(bad)
            assertTrue(store.read().isEmpty()); assertFalse(store.capture(enabled.first(),rows,3)); assertArrayEquals(bad,file(directory).readBytes())
        }
    }
    @Test fun corruptUnknownVersionAndForgedIdentityFailClosedAndPreserveBytes()=runBlocking {
        val directory=temporary.newFolder(); val store=CatalogIndexStore(directory,{listOf(archive())})
        assertTrue(store.capture(archive(),items(),1)); val good=file(directory).readText()
        val forged=JSONObject(good).apply { getJSONArray("sources").getJSONObject(0).getJSONArray("rows").getJSONObject(0).getJSONObject("identity").getJSONObject("content").put("value","another-film") }.toString()
        for (bad in listOf("{broken",good.replace("\"version\":1","\"version\":2"),forged)) {
            file(directory).writeText(bad)
            assertTrue(store.read().isEmpty()); assertFalse(store.reconcile()); assertFalse(store.capture(archive(),items("Replacement"),2))
            assertEquals(bad,file(directory).readText())
        }
    }
    @Test fun failedAtomicWritePreservesPreviousAndInterruptedPlatformWriteRecovers()=runBlocking {
        val directory=temporary.newFolder(); val store=CatalogIndexStore(directory,{listOf(archive())})
        assertTrue(store.capture(archive(),items("Previous"),1)); val good=file(directory).readBytes()
        val failed=CatalogIndexStore(directory,{listOf(archive())}) { output,_ -> output.write("partial".toByteArray()); throw IOException("disk failure") }
        assertFalse(failed.capture(archive(),items("Replacement"),2)); assertArrayEquals(good,file(directory).readBytes())
        AtomicFile(file(directory)).startWrite().use { it.write("interrupted".toByteArray()) }
        assertEquals("Previous",CatalogIndexStore(directory,{listOf(archive())}).read().single().rows.single().title)
    }
    @Test fun cancelledWriteRollsBackAndOlderObservationCannotReplaceNewerMetadata()=runBlocking {
        val directory=temporary.newFolder(); val store=CatalogIndexStore(directory,{listOf(archive())})
        assertTrue(store.capture(archive(),items("Newer"),200))
        assertFalse(store.capture(archive(),items("Older"),100))
        val entered=CountDownLatch(1); val release=CountDownLatch(1)
        val blocked=CatalogIndexStore(directory,{listOf(archive())}) { output,bytes -> output.write(bytes); entered.countDown(); check(release.await(5,TimeUnit.SECONDS)) }
        val job=launch(Dispatchers.Default) { blocked.capture(archive(),items("Cancelled"),300) }
        try { assertTrue(entered.await(5,TimeUnit.SECONDS)); job.cancel() } finally { release.countDown() }
        job.join(); assertTrue(job.isCancelled)
        assertEquals("Newer",store.read().single().rows.single().title)
    }
    @Test fun registryChangeAtCommitCannotExposeOldRevisionAndReconcileRemovesObsoleteBytes()=runBlocking {
        val directory=temporary.newFolder()
        val current=java.util.concurrent.atomic.AtomicReference(listOf(archive()))
        val entered=CountDownLatch(1); val release=CountDownLatch(1)
        val store=CatalogIndexStore(directory,{current.get()}) { output,bytes -> output.write(bytes); entered.countDown(); check(release.await(5,TimeUnit.SECONDS)) }
        val job=async(Dispatchers.Default) { store.capture(archive(),items("Old revision"),100) }
        try { assertTrue(entered.await(5,TimeUnit.SECONDS)); current.set(listOf(archive(2))) } finally { release.countDown() }
        assertFalse(job.await())
        assertTrue(store.read().isEmpty())
        assertTrue(store.reconcile()); assertFalse(file(directory).readText().contains("Old revision"))
    }
}

/** Host-only: Windows File.renameTo cannot replace an existing file as Android's Linux rename does.
 * Keep all platform AtomicFile start/fail/read behavior; emulate only its atomic rename syscall.
 * The unmodified host diagnostic is preserved in .gradle/v3-catalog-store-diagnostic-atomic.log.
 */
@org.robolectric.annotation.Implements(AtomicFile::class)
class AndroidAtomicRenameShadow {
    companion object {
        @JvmStatic @org.robolectric.annotation.Implementation
        fun rename(source:File,target:File) {
            java.nio.file.Files.move(source.toPath(),target.toPath(),java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        }
    }
}
