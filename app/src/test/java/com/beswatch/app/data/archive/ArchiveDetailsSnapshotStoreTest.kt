package com.beswatch.app.data.archive

import android.graphics.Bitmap
import android.graphics.Color
import android.util.AtomicFile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ArchiveDetailsSnapshotStoreTest {
    @get:Rule val temporary = TemporaryFolder()
    private fun details(id: String = "film") = ArchiveDetails(ArchiveEntry(id, "Saved film", "1931"), "Synopsis", "01:23", "Public domain",
        listOf(ArchiveVideo("SECRET-download.mp4?token=SECRET", "mp4", 1, 1.0)), ArchiveAvailability.AVAILABLE)

    @Test fun newStoreInstanceRestoresOnlyDescriptiveFieldsAndSeparateBoundedCover() = runBlocking {
        val directory = temporary.newFolder()
        val store = ArchiveDetailsSnapshotStore(directory)
        assertTrue(store.save(details()))
        val bitmap = Bitmap.createBitmap(16, 8, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        assertTrue(store.saveCover("film", bitmap))
        val restored = ArchiveDetailsSnapshotStore(directory)
        assertEquals(ArchiveDetailsSnapshot.from(details()), restored.load("film"))
        val cover = restored.loadCover("film")!!
        assertEquals(16, cover.width); assertEquals(8, cover.height); assertEquals(Color.RED, cover.getPixel(0, 0))
        val metadata = directory.listFiles()!!.single { it.extension == "json" }.readText()
        assertFalse(metadata.contains("SECRET") || metadata.contains("availability") || metadata.contains("videos"))
        assertTrue(directory.listFiles()!!.all { it.name.matches(Regex("[a-f0-9]{64}\\.(json|png)")) })
        assertTrue(directory.listFiles()!!.single { it.extension == "png" }.length() <= ArchiveDetailsSnapshotStore.MAX_COVER_BYTES)
    }
    @Test fun invalidIdsAndRejectedWritesDoNotReplaceLastValidSnapshotOrCover() = runBlocking {
        val directory = temporary.newFolder()
        val store = ArchiveDetailsSnapshotStore(directory)
        store.save(details())
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        store.saveCover("film", bitmap)
        assertFalse(store.save(details().copy(entry = ArchiveEntry("film", "", null))))
        assertFalse(store.saveCover("film", Bitmap.createBitmap(1024, 2, Bitmap.Config.ARGB_8888)))
        for (id in listOf("../escape", "bad:id", "https://archive.org/film")) {
            assertFalse(store.save(details(id))); assertNull(store.load(id)); assertNull(store.loadCover(id)); assertFalse(store.saveCover(id, bitmap))
        }
        assertEquals("Saved film", store.load("film")!!.entry.title)
        assertNotNull(store.loadCover("film"))
        val blocked = temporary.newFile()
        assertFalse(ArchiveDetailsSnapshotStore(blocked).save(details()))
        assertNull(ArchiveDetailsSnapshotStore(blocked).load("film"))
    }
    @Test fun missingCorruptOversizedAndWrongIdentifierDataAreSafeMissesAndInterruptedWriteRecovers() = runBlocking {
        val directory = temporary.newFolder()
        val store = ArchiveDetailsSnapshotStore(directory)
        assertNull(store.load("film")); assertNull(store.loadCover("film"))
        store.save(details())
        val file = directory.listFiles()!!.single()
        val good = file.readBytes()
        for (bad in listOf("broken".toByteArray(), String(good).replace("film\"", "other\"").toByteArray(), ByteArray(ArchiveDetailsSnapshotStore.MAX_METADATA_BYTES + 1))) {
            file.writeBytes(bad); assertNull(store.load("film"))
        }
        file.writeBytes(good)
        // Simulate an interrupted write through the platform API, without committing it.
        AtomicFile(file).startWrite().use { it.write("partial write".toByteArray()) }
        assertEquals("Saved film", ArchiveDetailsSnapshotStore(directory).load("film")!!.entry.title)
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        store.saveCover("film", bitmap)
        val image = directory.listFiles()!!.single { it.extension == "png" }
        image.writeBytes(ByteArray(ArchiveDetailsSnapshotStore.MAX_COVER_BYTES + 1))
        assertNull(store.loadCover("film"))
    }
    @Test fun countAndAggregatePruningTouchOnlyOwnedCacheFiles() = runBlocking {
        val directory = temporary.newFolder()
        val unrelated = File(directory, "keep.txt").apply { writeText("untouched") }
        val store = ArchiveDetailsSnapshotStore(directory)
        for (index in 0..24) assertTrue(store.save(details("film$index")))
        assertTrue(directory.listFiles()!!.count { it.extension == "json" } <= ArchiveDetailsSnapshotStore.MAX_ENTRIES)
        assertNotNull(store.load("film24"))
        for (index in 0..12) File(directory, "%064x.png".format(index)).apply {
            writeBytes(ByteArray(ArchiveDetailsSnapshotStore.MAX_COVER_BYTES)); setLastModified(index.toLong() + 1)
        }
        assertTrue(store.save(details("latest")))
        assertTrue(directory.listFiles()!!.filter { it.name != "keep.txt" }.sumOf { it.length() } <= ArchiveDetailsSnapshotStore.MAX_TOTAL_BYTES)
        assertEquals("untouched", unrelated.readText())
    }
}
