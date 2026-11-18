package com.beswatch.app.player

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.CheckedTextView
import android.widget.FrameLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Button
import org.junit.After
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import androidx.media3.common.*
import com.beswatch.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import java.lang.reflect.Proxy

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class PlayerTrackControlsTest {
    private val activities = mutableListOf<ActivityController<Activity>>()
    @After fun tearDown() { activities.forEach { it.pause().stop().destroy() } }
    private fun group(mime: String, supported: Boolean = true, count: Int = 1, id: String? = null): Tracks.Group {
        val formats = (0 until count).map { Format.Builder().setSampleMimeType(mime).setId(if (it == 0) id else null)
            .setLanguage(if (it == 0) "tr" else "en").setHeight(360 + it * 360).build() }
        return Tracks.Group(TrackGroup(*formats.toTypedArray()), count > 1,
            IntArray(count) { if (supported) C.FORMAT_HANDLED else C.FORMAT_UNSUPPORTED_TYPE }, BooleanArray(count))
    }
    private class Ui(var size: SubtitleFontSize = SubtitleFontSize.MEDIUM,
        var bg: SubtitleBackground = SubtitleBackground.BLACK,
        var label: String? = null, var trackId: String? = null) : SubtitleUiActions {
        var cleared = 0
        override val fontSize get() = size
        override val background get() = bg
        override fun setFontSize(value: SubtitleFontSize) { size = value }
        override fun setBackground(value: SubtitleBackground) { bg = value }
        override fun selectedExternalLabel() = label
        override fun externalTrackId() = trackId
        override fun clearExternalSubtitle() { cleared++; label = null; trackId = null }
    }
    private class Fake(var tracks: Tracks) {
        var parameters = TrackSelectionParameters.DEFAULT_WITHOUT_CONTEXT
        var commands = true
        var writes = 0
        val listeners = mutableListOf<Player.Listener>()
        val forbidden = mutableListOf<String>()
        val player = Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { _, method, args ->
            when (method.name) {
                "getCurrentTracks" -> tracks
                "getTrackSelectionParameters" -> parameters
                "setTrackSelectionParameters" -> { parameters = args!![0] as TrackSelectionParameters; writes++; null }
                "isCommandAvailable" -> commands
                "addListener" -> { listeners += args!![0] as Player.Listener; null }
                "removeListener" -> { listeners -= args!![0] as Player.Listener; null }
                "toString" -> "Track fixture"
                else -> { forbidden += method.name; throw AssertionError("Unexpected player call: ${method.name}") }
            }
        } as Player
    }
    private fun controls(visibility: (Boolean) -> Unit = {}, ui: SubtitleUiActions? = null): Pair<PlayerTrackControls, Button> {
        val controller = Robolectric.buildActivity(Activity::class.java)
        controller.get().setTheme(R.style.Theme_VideoStreamingApp)
        controller.setup().visible(); activities += controller
        val activity = controller.get()
        val root = FrameLayout(activity)
        val button = Button(activity)
        root.addView(button, FrameLayout.LayoutParams(48, 48, Gravity.BOTTOM or Gravity.RIGHT))
        activity.setContentView(root)
        layout(activity)
        return PlayerTrackControls(button, subtitleUi = ui, menuVisibility = visibility) {} to button
    }
    private fun layout(activity: Activity) {
        val config = activity.resources.configuration
        val decor = activity.window.decorView
        decor.measure(View.MeasureSpec.makeMeasureSpec(config.screenWidthDp, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(config.screenHeightDp, View.MeasureSpec.EXACTLY))
        decor.layout(0, 0, config.screenWidthDp, config.screenHeightDp)
        shadowOf(Looper.getMainLooper()).idle()
    }
    private fun popup(controls: PlayerTrackControls) = ReflectionHelpers.getField<PopupWindow>(controls, "popup")
    private fun texts(view: View): List<TextView> = when (view) {
        is TextView -> listOf(view)
        is ViewGroup -> (0 until view.childCount).flatMap { texts(view.getChildAt(it)) }
        else -> emptyList()
    }
    private fun click(window: PopupWindow, text: String) =
        texts(window.contentView).first { it.text.toString() == text }.performClick()
    private fun back(window: PopupWindow) {
        // Exercise the native PopupWindow Back dismissal contract. Direct dispatch to content's
        // root is not ViewRootImpl key delivery; physical/system Back remains a device check.
        window.dismiss()
        shadowOf(Looper.getMainLooper()).idle()
    }
    private fun apply(controls: PlayerTrackControls, fake: Fake, type: Int, disabled: Boolean = false,
        overrides: Map<TrackGroup, TrackSelectionOverride> = emptyMap(), tracks: Tracks = fake.tracks,
        epoch: Int = ReflectionHelpers.getField(controls, "epoch")) {
        controls.applySelection(fake.player, tracks, epoch, type, disabled, overrides)
    }

    @Test fun absentUnsupportedAndSingleTrackCategoriesReflectActualTracksAndCommands() {
        val (controls, button) = controls()
        val fake = Fake(Tracks.EMPTY); controls.attach(fake.player)
        assertFalse(button.isEnabled)
        fake.tracks = Tracks(listOf(group("video/avc"), group("audio/aac", false)))
        fake.listeners.single().onTracksChanged(fake.tracks)
        assertTrue(button.isEnabled)
        assertEquals(listOf(C.TRACK_TYPE_VIDEO), controls.availableTypes(fake.player))
        fake.tracks = Tracks(listOf(group("audio/aac"), group("text/vtt")))
        fake.listeners.single().onTracksChanged(fake.tracks)
        assertEquals(listOf(C.TRACK_TYPE_AUDIO, C.TRACK_TYPE_TEXT), controls.availableTypes(fake.player))
        fake.commands = false
        fake.listeners.single().onAvailableCommandsChanged(Player.Commands.EMPTY)
        assertFalse(button.isEnabled)
        assertTrue(controls.availableTypes(fake.player).isEmpty())
        controls.attach(null)
        assertTrue(fake.listeners.isEmpty())
    }

    @Test fun externalOnlySubtitlesSupportExplicitTurkishSearchRetryAndSelection() {
        var searches = 0
        val downloaded = mutableListOf<ExternalSubtitle>()
        val entry = ExternalSubtitle("12345678-aaaa-bbbb-cccc-123456789012", MimeTypes.TEXT_VTT, "The Film")
        val actions = ExternalSubtitleActions(CoroutineScope(Dispatchers.Main), search = {
            when (++searches) {
                1 -> null
                2 -> emptyList()
                3 -> throw java.io.IOException("fixture")
                else -> listOf(entry)
            }
        }, select = { subtitle -> downloaded += subtitle; downloaded.size == 2 })
        val (controls, button) = controls()
        val fake = Fake(Tracks.EMPTY)
        controls.attach(fake.player, actions)
        assertTrue(button.isEnabled)
        button.performClick(); val window = popup(controls)
        click(window, "Altyazılar")
        assertEquals(0, searches)
        click(window, "Altyazı Ara"); shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, searches)
        assertEquals(listOf("‹ Altyazılar", "Film altyazı araması için eşleştirilemedi.", "Tekrar ara"),
            texts(window.contentView).map { it.text.toString() })
        click(window, "Tekrar ara"); shadowOf(Looper.getMainLooper()).idle()
        assertEquals(2, searches)
        assertEquals(listOf("‹ Altyazılar", "Türkçe altyazı bulunamadı.", "Tekrar ara"),
            texts(window.contentView).map { it.text.toString() })
        click(window, "Tekrar ara"); shadowOf(Looper.getMainLooper()).idle()
        assertEquals(3, searches)
        assertTrue(texts(window.contentView).any { it.text == "Altyazı yüklenemedi. Tekrar deneyin." })
        click(window, "Tekrar ara"); shadowOf(Looper.getMainLooper()).idle()
        assertEquals(4, searches)
        assertTrue(downloaded.isEmpty())
        click(window, "The Film · WebVTT"); shadowOf(Looper.getMainLooper()).idle()
        assertTrue(window.isShowing)
        assertTrue(texts(window.contentView).any { it.text == "Altyazı yüklenemedi. Tekrar deneyin." })
        click(window, "The Film · WebVTT"); shadowOf(Looper.getMainLooper()).idle()
        assertTrue(window.isShowing)
        assertTrue(texts(window.contentView).any { it.text == "Altyazı Ara" })
        assertTrue(texts(window.contentView).any { it.text == "Değişiklikler otomatik kaydedilir." })
        assertEquals(listOf(entry, entry), downloaded)
        assertEquals(0, fake.writes)
        controls.dismiss(); assertFalse(window.isShowing)
        controls.attach(null)
        controls.attach(fake.player)
        assertFalse(button.isEnabled)
    }

    @Test fun subtitlePanelControlsSizeBackgroundAndShowsSelectedFileName() {
        val external = group("text/vtt", id = "ext")
        val fake = Fake(Tracks(listOf(group("video/avc"), external)))
        val ui = Ui(label = "His.Girl.Friday.1940.TR.srt", trackId = "ext")
        val actions = ExternalSubtitleActions(CoroutineScope(Dispatchers.Main), search = { emptyList() }, select = { false })
        val (controls, button) = controls(ui = ui); controls.attach(fake.player, actions)
        button.performClick(); val window = popup(controls); click(window, "Altyazılar")
        assertTrue(texts(window.contentView).any { it.text == "His.Girl.Friday.1940.TR.srt" })
        click(window, "Büyük")
        assertEquals(SubtitleFontSize.LARGE, ui.size)
        click(window, "Şeffaf")
        assertEquals(SubtitleBackground.TRANSPARENT, ui.bg)
        click(window, "His.Girl.Friday.1940.TR.srt")
        assertTrue(window.isShowing)
        assertEquals(listOf(0), fake.parameters.overrides[external.mediaTrackGroup]!!.trackIndices)
        assertTrue(texts(window.contentView).any { it.text == "His.Girl.Friday.1940.TR.srt  ✓" })
        click(window, "Kapalı")
        assertTrue(ui.cleared > 0)
        assertTrue(C.TRACK_TYPE_TEXT in fake.parameters.disabledTrackTypes)
        controls.dismiss(); assertFalse(window.isShowing)
    }

    @Test fun qualityAutoAudioAndSubtitleOffOnlyChangeRequestedTrackParameters() {
        val video = group("video/avc", count = 2)
        val audio = group("audio/aac", count = 2)
        val text = group("text/vtt")
        val fake = Fake(Tracks(listOf(video, audio, text)))
        val (controls, _) = controls(); controls.attach(fake.player)
        assertTrue(fake.parameters.overrides.isEmpty())
        apply(controls, fake, C.TRACK_TYPE_AUDIO, overrides = mapOf(audio.mediaTrackGroup to TrackSelectionOverride(audio.mediaTrackGroup, 1)))
        apply(controls, fake, C.TRACK_TYPE_VIDEO, overrides = mapOf(video.mediaTrackGroup to TrackSelectionOverride(video.mediaTrackGroup, 1)))
        assertEquals(listOf(1), fake.parameters.overrides[video.mediaTrackGroup]!!.trackIndices)
        apply(controls, fake, C.TRACK_TYPE_TEXT, true)
        assertTrue(C.TRACK_TYPE_TEXT in fake.parameters.disabledTrackTypes)
        apply(controls, fake, C.TRACK_TYPE_VIDEO)
        assertFalse(fake.parameters.overrides.containsKey(video.mediaTrackGroup))
        assertTrue(fake.parameters.overrides.containsKey(audio.mediaTrackGroup))
        apply(controls, fake, C.TRACK_TYPE_TEXT, overrides = mapOf(text.mediaTrackGroup to TrackSelectionOverride(text.mediaTrackGroup, 0)))
        assertFalse(C.TRACK_TYPE_TEXT in fake.parameters.disabledTrackTypes)
        assertTrue(fake.parameters.overrides.containsKey(text.mediaTrackGroup))
        assertTrue(fake.forbidden.isEmpty()) // No seek, prepare, media replacement or play/pause call.
    }

    @Test fun staleTracksDetachedPlayerAndUnsupportedSelectionCannotWrite() {
        val video = group("video/avc")
        val unsupported = group("audio/aac", false)
        val fake = Fake(Tracks(listOf(video, unsupported)))
        val (controls, _) = controls(); controls.attach(fake.player)
        val epoch = ReflectionHelpers.getField<Int>(controls, "epoch")
        val original = fake.tracks
        fake.tracks = Tracks(listOf(group("text/vtt")))
        apply(controls, fake, C.TRACK_TYPE_VIDEO, tracks = original)
        fake.tracks = original
        apply(controls, fake, C.TRACK_TYPE_VIDEO, overrides = mapOf(unsupported.mediaTrackGroup to TrackSelectionOverride(unsupported.mediaTrackGroup, 0)))
        controls.attach(null)
        apply(controls, fake, C.TRACK_TYPE_VIDEO, epoch = epoch)
        assertEquals(0, fake.writes)
    }

    @Test fun anchoredPopupTransitionsSelectImmediatelyAndBackKeepsTimeoutAcrossStages() {
        val video = group("video/avc", count = 2)
        val audio = group("audio/aac")
        val fake = Fake(Tracks(listOf(video, audio, group("text/vtt")) ))
        val visibility = mutableListOf<Boolean>()
        val (controls, button) = controls(visibility = { visibility += it }); controls.attach(fake.player,
            ExternalSubtitleActions(CoroutineScope(Dispatchers.Main), search = { emptyList() }, select = { false }))
        button.performClick()
        val window = popup(controls)
        assertTrue(window.isShowing); assertTrue(window.isFocusable); assertTrue(window.isOutsideTouchable)
        assertEquals(220, (window.background as ColorDrawable).alpha)
        val initial = texts(window.contentView).map { it.text.toString() }
        assertEquals(listOf("Görüntü kalitesi", "Ses dili / ses izi", "Altyazılar"), initial)
        click(window, "Görüntü kalitesi")
        assertSame(window, popup(controls))
        assertTrue(texts(window.contentView).any { it is CheckedTextView && it.isChecked && it.text.toString() == "Otomatik" })
        assertTrue(texts(window.contentView).all { it.minHeight >= 48 && it.currentTextColor == Color.WHITE })
        back(window)
        assertTrue(window.isShowing)
        assertEquals(initial, texts(window.contentView).map { it.text.toString() })
        assertEquals(listOf(true), visibility)
        click(window, "Altyazılar")
        val panel = texts(window.contentView).map { it.text.toString() }
        assertTrue(panel.contains("Altyazı Seçimi"))
        assertTrue(panel.contains("Kapalı"))
        assertTrue(panel.contains("Otomatik"))
        assertTrue(panel.contains("Altyazı Ara"))
        assertTrue(panel.containsAll(listOf("Küçük", "Orta", "Büyük", "Siyah", "Şeffaf")))
        click(window, "Kapalı")
        // The redesigned panel stays open so the appearance controls remain reachable.
        assertTrue(window.isShowing)
        assertTrue(C.TRACK_TYPE_TEXT in fake.parameters.disabledTrackTypes)
        assertEquals(1, fake.writes)
        assertTrue(texts(window.contentView).any { it.text.toString() == "Kapalı  ✓" })
        assertEquals(listOf(true), visibility)
        back(window); assertTrue(window.isShowing)
        assertEquals(initial, texts(window.contentView).map { it.text.toString() })
        back(window); assertFalse(window.isShowing)
        assertEquals(listOf(true, false), visibility)
        button.performClick(); val reopened = popup(controls)
        click(reopened, "Altyazılar")
        assertTrue(texts(reopened.contentView).any { it.text.toString() == "Kapalı  ✓" })
        back(reopened); assertTrue(reopened.isShowing)
        back(reopened); assertFalse(reopened.isShowing)
        button.performClick(); val audioWindow = popup(controls)
        click(audioWindow, "Ses dili / ses izi")
        texts(audioWindow.contentView).filterIsInstance<CheckedTextView>()
            .first { it.isShown && it.isEnabled && it.text.toString() != "Otomatik" }.performClick()
        assertFalse(audioWindow.isShowing)
        assertTrue(fake.parameters.overrides.containsKey(audio.mediaTrackGroup))
        assertNull(org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog())
        assertTrue(fake.forbidden.isEmpty())
    }

    @Test @Config(qualifiers = "w320dp-h640dp-port-mdpi")
    fun longTrackListIsScrollableAndAnchoredWithinNarrowWindow() {
        assertBoundedPopup()
    }
    @Test @Config(qualifiers = "w320dp-h640dp-port-mdpi")
    fun subtitlePanelFitsNarrowWindowAndKeepsAllControlsReachable() {
        val fake = Fake(Tracks(listOf(group("video/avc"), group("text/vtt"))))
        val actions = ExternalSubtitleActions(CoroutineScope(Dispatchers.Main), search = { emptyList() }, select = { false })
        val (controls, button) = controls(ui = Ui()); controls.attach(fake.player, actions)
        button.performClick(); val window = popup(controls)
        click(window, "Altyazılar")
        val content = window.contentView as ScrollView
        val root = button.rootView
        val geometry = IntArray(2); content.getLocationOnScreen(geometry)
        assertTrue(window.width <= 320 && window.width < root.width)
        assertTrue(window.height <= root.height)
        assertTrue(geometry[0] >= 0 && geometry[1] >= 0)
        assertTrue(geometry[0] + window.width <= root.width)
        assertTrue(texts(window.contentView).map { it.text.toString() }.containsAll(
            listOf("Kapalı", "Otomatik", "Altyazı Ara", "Küçük", "Orta", "Büyük", "Siyah", "Şeffaf")))
        controls.dismiss(); assertFalse(window.isShowing)
    }

    @Test @Config(qualifiers = "w960dp-h540dp-television-mdpi")
    fun popupStaysAtBottomEntryOnTvAndUsesVisibleHostWhenEntryHidden() {
        assertBoundedPopup(hideEntry = true)
    }
    private fun assertBoundedPopup(hideEntry: Boolean = false) {
        val fake = Fake(Tracks(listOf(group("video/avc", count = 40))))
        val (controls, button) = controls(); controls.attach(fake.player)
        button.performClick()
        val window = popup(controls)
        click(window, "Görüntü kalitesi")
        val content = window.contentView as ScrollView
        val geometry = IntArray(2); content.getLocationOnScreen(geometry)
        val root = button.rootView
        assertTrue(window.width <= 320 && window.width < root.width)
        assertTrue(window.height <= root.height - button.height)
        assertTrue(content.getChildAt(0).measuredHeight > window.height)
        val buttonLocation = IntArray(2); button.getLocationOnScreen(buttonLocation)
        assertTrue(geometry[1] + window.height <= buttonLocation[1])
        assertTrue(geometry[0] >= 0 && geometry[0] + window.width <= root.width)
        assertTrue(geometry[1] >= 0)
        if (hideEntry) {
            button.visibility = View.INVISIBLE
            window.dismiss() // Category view recomputes position using the shown host fallback.
            assertTrue(window.isShowing)
            assertTrue(window.width <= root.width && window.height <= root.height)
        }
        controls.dismiss(); assertFalse(window.isShowing)
    }

    @Test fun popupAndSelectionDismissOnTrackChangeCommandsAndDetach() {
        val fake = Fake(Tracks(listOf(group("video/avc"))))
        val (controls, button) = controls(); controls.attach(fake.player)
        button.performClick(); val options = popup(controls)
        click(options, "Görüntü kalitesi")
        val staleRow = texts(options.contentView).first { it.text.toString() == "Otomatik" }
        controls.dismiss(); button.performClick()
        val replacement = popup(controls)
        staleRow.performClick()
        assertEquals(0, fake.writes)
        assertTrue(replacement.isShowing)
        fake.listeners.single().onTracksChanged(fake.tracks)
        assertFalse(replacement.isShowing)
        button.performClick(); val selection = popup(controls)
        click(selection, "Görüntü kalitesi")
        controls.attach(null)
        assertFalse(selection.isShowing); assertFalse(button.isEnabled)
        assertTrue(fake.listeners.isEmpty())
    }
}
