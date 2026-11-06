package com.yourname.app.ui.archive

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Looper
import android.widget.ImageView
import android.view.View
import com.yourname.app.R
import com.yourname.app.data.archive.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@LooperMode(LooperMode.Mode.PAUSED)
class ArchiveDetailsCoverTest {
    @Before fun reset() {
        CoverDetailsFixture.calls = 0
        CoverDetailsFixture.handler = { null }
    }
    @Test fun coverSuccessDoesNotDependOnFailedMetadataAndNeverTakesFocus() {
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        val pending = CompletableDeferred<Bitmap?>()
        CoverDetailsFixture.handler = { pending.await() }
        val controller = screen()
        val activity = controller.get()
        val back = activity.findViewById<View>(R.id.archiveBack)
        assertTrue(back.requestFocusFromTouch())
        assertTrue(back.hasFocus())
        pending.complete(bitmap)
        shadowOf(Looper.getMainLooper()).idle()
        val cover = activity.findViewById<ImageView>(R.id.archiveCover)
        assertSame(bitmap, (cover.drawable as BitmapDrawable).bitmap)
        val backdrop = activity.findViewById<ImageView>(R.id.archiveBackdrop)
        assertSame(bitmap, (backdrop.drawable as BitmapDrawable).bitmap)
        assertFalse(backdrop.isFocusable)
        assertEquals(1, CoverDetailsFixture.calls)
        assertFalse(cover.isFocusable)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.archiveFavorite).visibility)
        assertTrue(activity.findViewById<View>(R.id.archiveFavorite).isEnabled)
        assertTrue(activity.findViewById<View>(R.id.archiveBack).hasFocus())
        controller.pause().stop().destroy()
    }
    @Test fun failureKeepsPlaceholderAndFavoriteAvailableWhileInvalidIdsNeverLoad() {
        CoverDetailsFixture.handler = { error("decode failure") }
        val failed = screen()
        assertFalse(failed.get().findViewById<ImageView>(R.id.archiveCover).drawable is BitmapDrawable)
        assertTrue(failed.get().findViewById<View>(R.id.archiveFavorite).isEnabled)
        failed.pause().stop().destroy()
        val calls = CoverDetailsFixture.calls
        val invalid = screen("bad:id")
        assertEquals(calls, CoverDetailsFixture.calls)
        assertFalse(invalid.get().findViewById<ImageView>(R.id.archiveCover).drawable is BitmapDrawable)
        invalid.pause().stop().destroy()
    }
    @Test fun successfulVisibleCoverSurvivesLaterFailedRequestOnReturn() {
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        CoverDetailsFixture.handler = { bitmap }
        val controller = screen()
        controller.pause().stop()
        CoverDetailsFixture.handler = { null }
        controller.restart().resume()
        assertSame(bitmap, (controller.get().findViewById<ImageView>(R.id.archiveCover).drawable as BitmapDrawable).bitmap)
        controller.pause().stop().destroy()
    }
    @Test fun stoppedOldCoverCannotOverwriteReturnAndNewRequestIsIndependent() {
        val old = CompletableDeferred<Bitmap?>()
        CoverDetailsFixture.handler = { withContext(NonCancellable) { old.await() } }
        val controller = screen()
        val request = org.robolectric.util.ReflectionHelpers.getField<kotlinx.coroutines.Job>(controller.get(), "coverRequest")
        controller.pause().stop()
        assertTrue(request.isCancelled)
        val fresh = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        CoverDetailsFixture.handler = { fresh }
        // Activity.performRestart already invokes onStart; calling start again fabricates a third request.
        controller.restart().resume()
        old.complete(Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(2, CoverDetailsFixture.calls)
        assertSame(fresh, (controller.get().findViewById<ImageView>(R.id.archiveCover).drawable as BitmapDrawable).bitmap)
        assertSame(fresh, (controller.get().findViewById<ImageView>(R.id.archiveBackdrop).drawable as BitmapDrawable).bitmap)
        controller.pause().stop().destroy()
    }
    private fun screen(id: String = "film") = Robolectric.buildActivity(CoverDetailsFixture::class.java,
        Intent(RuntimeEnvironment.getApplication(), CoverDetailsFixture::class.java).putExtra(EXTRA_ARCHIVE_IDENTIFIER, id)).setup().visible()
        .also { shadowOf(Looper.getMainLooper()).idle() }
}

class CoverDetailsFixture : ArchiveDetailsActivity() {
    override suspend fun loadTmdbDetails(details: ArchiveDetails): com.yourname.app.data.tmdb.TmdbMovie? = null
    override suspend fun loadSnapshot(): com.yourname.app.data.archive.ArchiveDetailsSnapshot? = null
    override suspend fun saveSnapshot(details: ArchiveDetails) = true
    override suspend fun loadCachedCover(id: String): android.graphics.Bitmap? = null
    override suspend fun saveCachedCover(id: String, bitmap: android.graphics.Bitmap) = true
    override suspend fun loadCover(identifier: String): Bitmap? { calls++; return handler() }
    override suspend fun loadArchiveDetails(): ArchiveDetails = throw ArchiveFailure(ArchiveErrorKind.NETWORK)
    override suspend fun loadFavorite() = false
    companion object {
        var calls = 0
        var handler: suspend () -> Bitmap? = { null }
    }
}
