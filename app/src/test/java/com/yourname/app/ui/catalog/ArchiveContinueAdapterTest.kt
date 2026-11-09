package com.yourname.app.ui.catalog

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Looper
import android.widget.FrameLayout
import com.yourname.app.data.archive.ArchiveEntry
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@LooperMode(LooperMode.Mode.PAUSED)
class ArchiveContinueAdapterTest {
    @Test fun removeIsIndependentAndBusyGuardBlocksBothActions() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        var opened = 0; var removed = 0
        val adapter = ArchiveContinueAdapter(listOf(entry("first")), scope, { null }, {}, { removed++ }, {}, fractionOf = { 0f }) { opened++ }
        val holder = adapter.onCreateViewHolder(FrameLayout(RuntimeEnvironment.getApplication()), 0)
        adapter.onBindViewHolder(holder, 0)
        adapter.onViewAttachedToWindow(holder)
        holder.binding.continueRemove.performClick()
        assertEquals(1, removed); assertEquals(0, opened)
        holder.itemView.performClick()
        assertEquals(1, opened)
        adapter.setBusy(true)
        holder.binding.continueRemove.performClick(); holder.itemView.performClick()
        assertEquals(1, removed); assertEquals(1, opened)
        assertTrue(holder.binding.continueRemove.contentDescription.contains("first"))
        scope.cancel()
    }
    @Test fun unattachedDisabledAndFailedCardsKeepPlaceholderWithoutLoading() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        var calls = 0
        val adapter = ArchiveContinueAdapter(listOf(entry("first")), scope, { calls++; null }, {}, onSelected = {})
        val holder = adapter.onCreateViewHolder(FrameLayout(RuntimeEnvironment.getApplication()), 0)
        adapter.onBindViewHolder(holder, 0)
        assertEquals(0, calls)
        adapter.setImagesEnabled(true)
        assertEquals(0, calls)
        adapter.onViewAttachedToWindow(holder)
        assertEquals(1, calls)
        assertFalse(holder.binding.continueThumbnail.drawable is BitmapDrawable)
        assertEquals("first", holder.itemView.contentDescription)
        assertTrue(holder.itemView.isFocusable)
        assertFalse(holder.binding.continueThumbnail.isFocusable)
        adapter.setImagesEnabled(false)
        adapter.onBindViewHolder(holder, 0)
        assertEquals(1, calls)
        adapter.onViewRecycled(holder)
        assertNull(holder.identifier)
        scope.cancel()
    }

    @Test fun reboundHolderRejectsLateOldImageAndDetachCancelsCurrentJob() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val old = CompletableDeferred<Bitmap?>()
        val current = CompletableDeferred<Bitmap?>()
        val detached = CompletableDeferred<Bitmap?>()
        var firstCalls = 0
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        val adapter = ArchiveContinueAdapter(listOf(entry("first"), entry("second")), scope,
            { id ->
                val request = if (id == "first") { if (firstCalls++ == 0) old else detached } else current
                withContext(NonCancellable) { request.await() }
            }, {}, onSelected = {})
        val holder = adapter.onCreateViewHolder(FrameLayout(RuntimeEnvironment.getApplication()), 0)
        adapter.setImagesEnabled(true)
        adapter.onBindViewHolder(holder, 0)
        adapter.onViewAttachedToWindow(holder)
        val oldJob = holder.imageJob!!
        adapter.onBindViewHolder(holder, 1)
        assertTrue(oldJob.isCancelled)
        current.complete(bitmap)
        shadowOf(Looper.getMainLooper()).idle()
        assertSame(bitmap, (holder.binding.continueThumbnail.drawable as BitmapDrawable).bitmap)
        old.complete(Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888))
        shadowOf(Looper.getMainLooper()).idle()
        assertSame(bitmap, (holder.binding.continueThumbnail.drawable as BitmapDrawable).bitmap)
        adapter.onBindViewHolder(holder, 0)
        val detachedJob = holder.imageJob!!
        adapter.onViewDetachedFromWindow(holder)
        assertTrue(detachedJob.isCancelled)
        detached.complete(null)
        shadowOf(Looper.getMainLooper()).idle()
        adapter.onViewRecycled(holder)
        assertFalse(holder.binding.continueThumbnail.drawable is BitmapDrawable)
        scope.cancel()
    }

    private fun entry(id: String) = ArchiveEntry(id, id, null)
}
