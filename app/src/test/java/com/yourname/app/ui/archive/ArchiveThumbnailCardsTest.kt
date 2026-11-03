package com.yourname.app.ui.archive

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.view.View
import android.widget.FrameLayout
import com.yourname.app.data.archive.ArchiveEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h640dp-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class ArchiveThumbnailCardsTest {
    private val entries = listOf(ArchiveEntry("first", "First film", "1940"), ArchiveEntry("second", "Second film", null))

    @Test fun catalogueImageLoadsWithoutChangingAccessibleCardActionOrIdentity() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        val selected = mutableListOf<String>()
        val adapter = ArchiveCatalogAdapter(entries, scope, { bitmap }, {}, { selected.add(it.identifier) })
        val holder = adapter.onCreateViewHolder(FrameLayout(RuntimeEnvironment.getApplication()), 0)
        adapter.onBindViewHolder(holder, 0)
        layout(holder.itemView)
        assertNotNull(holder.binding.archiveCardImage.drawable)
        assertTrue(holder.binding.archiveCardImage.width > 0 && holder.binding.archiveCardImage.height > 0)
        assertFalse(holder.binding.archiveCardImage.isFocusable)
        assertTrue(holder.itemView.isFocusable)
        assertTrue(holder.itemView.contentDescription.toString().contains("First film"))
        adapter.setImagesEnabled(true)
        adapter.onViewAttachedToWindow(holder)
        assertSame(bitmap, (holder.binding.archiveCardImage.drawable as BitmapDrawable).bitmap)
        holder.itemView.performClick()
        assertEquals(listOf("first"), selected)
        adapter.onBindViewHolder(holder, 1)
        assertEquals("second", holder.itemView.tag)
        assertEquals("Second film", holder.binding.archiveCardTitle.text.toString())
        adapter.onViewRecycled(holder)
        assertFalse(holder.binding.archiveCardImage.drawable is BitmapDrawable)
        scope.cancel()
    }

    @Test fun myListPosterIsTheOnlyVisibleCardAndKeepsAccessibleOpenAction() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        val opened = mutableListOf<String>()
        val adapter = ArchiveMyListAdapter(entries, scope, { bitmap }, {}, onOpen = { opened.add(it.identifier) })
        val holder = adapter.onCreateViewHolder(FrameLayout(RuntimeEnvironment.getApplication()), 0)
        adapter.onBindViewHolder(holder, 0)
        layout(holder.itemView)
        assertTrue(holder.itemView is android.widget.LinearLayout)
        assertTrue(holder.itemView.isFocusable && holder.itemView.isClickable)
        assertTrue(holder.itemView.width >= 48 && holder.itemView.height >= 48)
        assertEquals("First film", holder.itemView.contentDescription)
        adapter.setImagesEnabled(true)
        adapter.onViewAttachedToWindow(holder)
        assertSame(bitmap, (holder.binding.myListImage.drawable as BitmapDrawable).bitmap)
        holder.itemView.performClick()
        assertEquals(listOf("first"), opened)
        adapter.setBusy(true)
        holder.itemView.performClick()
        assertEquals(1, opened.size)
        adapter.onViewRecycled(holder)
        assertFalse(holder.binding.myListImage.drawable is BitmapDrawable)
        scope.cancel()
    }

    private fun layout(view: View) {
        val height = view.layoutParams.height
        view.measure(View.MeasureSpec.makeMeasureSpec(320, View.MeasureSpec.EXACTLY),
            if (height > 0) View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY) else View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
    }
}
