package com.yourname.app.ui

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Looper
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.yourname.app.R
import com.yourname.app.data.archive.M3uCatalogItem
import com.yourname.app.data.archive.TilvidsVideo
import kotlinx.coroutines.*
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
class SourceCardImagesTest {
    private class Cards(val tilvids: Boolean, load: suspend (String) -> Bitmap?) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val posters = listOf("https://tilvids.com/first.jpg", "https://tilvids.com/second.jpg", null)
        var selected = -1
        private val typed: RecyclerView.Adapter<out RecyclerView.ViewHolder> = if (tilvids)
            TilvidsAdapter(posters.mapIndexed { index, art -> TilvidsVideo("id$index", "Title $index", art) }, scope, load, {}, { selected = it })
        else M3uCatalogAdapter(posters.mapIndexed { index, art -> M3uCatalogItem("Title $index", "https://video.invalid/$index.mp4", art) }, scope, load, {}, { selected = it })
        @Suppress("UNCHECKED_CAST")
        val adapter = typed as RecyclerView.Adapter<RecyclerView.ViewHolder>
        val holder = adapter.onCreateViewHolder(FrameLayout(RuntimeEnvironment.getApplication()), 0)
        val image: ImageView get() = holder.itemView.findViewById(R.id.myListImage)
        fun enable(value: Boolean) { if (typed is TilvidsAdapter) typed.setImagesEnabled(value) else (typed as M3uCatalogAdapter).setImagesEnabled(value) }
        fun close() { adapter.onDetachedFromRecyclerView(RecyclerView(RuntimeEnvironment.getApplication())); scope.cancel() }
    }

    @Test fun bothCardsRenderCoverTitleAndKeepExplicitSelection() {
        for (provider in listOf(false, true)) {
            val calls = mutableListOf<String>()
            val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
            val cards = Cards(provider) { calls.add(it); bitmap }
            cards.adapter.onBindViewHolder(cards.holder, 0)
            cards.enable(true)
            assertTrue(calls.isEmpty())
            cards.adapter.onViewAttachedToWindow(cards.holder)
            assertEquals(listOf(cards.posters[0]), calls)
            assertSame(bitmap, (cards.image.drawable as BitmapDrawable).bitmap)
            assertEquals("Title 0", cards.holder.itemView.findViewById<TextView>(R.id.myListTitle).text.toString())
            assertEquals("Title 0", cards.holder.itemView.contentDescription)
            assertEquals(-1, cards.selected)
            cards.holder.itemView.performClick()
            assertEquals(0, cards.selected)
            cards.close()
        }
    }

    @Test fun bothAdaptersRejectLateImagesAfterRebindAndResetMissingArt() {
        for (provider in listOf(false, true)) {
            val old = CompletableDeferred<Bitmap?>()
            val fresh = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
            val cards = Cards(provider) { if (it.endsWith("first.jpg")) withContext(NonCancellable) { old.await() } else fresh }
            cards.enable(true)
            cards.adapter.onBindViewHolder(cards.holder, 0)
            cards.adapter.onViewAttachedToWindow(cards.holder)
            cards.adapter.onBindViewHolder(cards.holder, 1)
            assertSame(fresh, (cards.image.drawable as BitmapDrawable).bitmap)
            old.complete(Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888))
            shadowOf(Looper.getMainLooper()).idle()
            assertSame(fresh, (cards.image.drawable as BitmapDrawable).bitmap)
            cards.adapter.onBindViewHolder(cards.holder, 2)
            assertFalse(cards.image.drawable is BitmapDrawable)
            assertEquals("Title 2", cards.holder.itemView.contentDescription)
            cards.close()
        }
    }

    @Test fun bothAdaptersCancelForDisableDetachRecycleAndReplacement() {
        for (provider in listOf(false, true)) {
            var started = 0
            var cancelled = 0
            val cards = Cards(provider) { started++; try { awaitCancellation() } finally { cancelled++ } }
            cards.adapter.onBindViewHolder(cards.holder, 0)
            cards.enable(true)
            cards.adapter.onViewAttachedToWindow(cards.holder)
            cards.enable(false); assertEquals(1, cancelled)
            cards.enable(true)
            cards.adapter.onViewDetachedFromWindow(cards.holder); assertEquals(2, cancelled)
            cards.adapter.onViewAttachedToWindow(cards.holder)
            cards.adapter.onViewRecycled(cards.holder); assertEquals(3, cancelled)
            cards.adapter.onBindViewHolder(cards.holder, 1)
            cards.adapter.onViewAttachedToWindow(cards.holder)
            cards.close()
            assertEquals(4, started); assertEquals(started, cancelled)
        }
    }
}
