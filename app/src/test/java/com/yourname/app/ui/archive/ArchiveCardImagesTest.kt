package com.yourname.app.ui.archive

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Looper
import android.widget.ImageView
import androidx.recyclerview.widget.RecyclerView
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
class ArchiveCardImagesTest {
    private class Holder(val image: ImageView) : RecyclerView.ViewHolder(image)
    private fun holder() = Holder(ImageView(RuntimeEnvironment.getApplication()))
    private fun scope() = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Test fun boundCardsShowFallbackAndOnlyValidAttachedEnabledCardsLoad() {
        val scope = scope()
        val calls = mutableListOf<String>()
        val images = ArchiveCardImages<Holder>(scope, { calls.add(it); null }) { it.image }
        val holder = holder()
        images.bind(holder, "first")
        assertNotNull(holder.image.drawable)
        images.setEnabled(true)
        assertTrue(calls.isEmpty())
        images.attach(holder)
        assertEquals(listOf("first"), calls)
        assertFalse(holder.image.drawable is BitmapDrawable)
        images.setEnabled(false)
        images.bind(holder, "second")
        assertEquals(1, calls.size)
        images.setEnabled(true)
        assertEquals(listOf("first", "second"), calls)
        images.bind(holder, "bad:id")
        assertEquals(2, calls.size)
        images.clear()
        scope.cancel()
    }

    @Test fun lateReboundImageCannotReplaceCurrentIdentifierImage() {
        val scope = scope()
        val old = CompletableDeferred<Bitmap?>()
        val current = CompletableDeferred<Bitmap?>()
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        val images = ArchiveCardImages<Holder>(scope, { id ->
            withContext(NonCancellable) { (if (id == "first") old else current).await() }
        }) { it.image }
        val holder = holder()
        images.setEnabled(true)
        images.bind(holder, "first")
        images.attach(holder)
        images.bind(holder, "second")
        current.complete(bitmap)
        shadowOf(Looper.getMainLooper()).idle()
        assertSame(bitmap, (holder.image.drawable as BitmapDrawable).bitmap)
        old.complete(Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888))
        shadowOf(Looper.getMainLooper()).idle()
        assertSame(bitmap, (holder.image.drawable as BitmapDrawable).bitmap)
        images.recycle(holder)
        assertFalse(holder.image.drawable is BitmapDrawable)
        scope.cancel()
    }

    @Test fun disableDetachRecycleAndAdapterClearCancelOwnedRequests() {
        val scope = scope()
        val pending = CompletableDeferred<Bitmap?>()
        var started = 0
        var cancelled = 0
        val images = ArchiveCardImages<Holder>(scope, {
            started++
            try { pending.await() } finally { cancelled++ }
        }) { it.image }
        val holder = holder()
        images.bind(holder, "film")
        images.setEnabled(true)
        images.attach(holder)
        assertEquals(1, started)
        images.setEnabled(false)
        assertEquals(1, cancelled)
        images.setEnabled(true)
        images.detach(holder)
        assertEquals(2, cancelled)
        images.attach(holder)
        images.recycle(holder)
        assertEquals(3, cancelled)
        images.bind(holder, "other")
        images.attach(holder)
        images.clear()
        assertEquals(4, cancelled)
        assertEquals(started, cancelled)
        scope.cancel()
    }
}
