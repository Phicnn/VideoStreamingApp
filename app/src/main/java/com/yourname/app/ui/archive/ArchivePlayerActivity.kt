package com.yourname.app.ui.archive

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Base64
import android.view.View
import android.widget.ImageButton
import android.widget.LinearLayout
import android.view.LayoutInflater
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.ViewModelProvider
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.Tracks
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.yourname.app.BuildConfig
import com.yourname.app.R
import com.yourname.app.player.ExternalSubtitle
import com.yourname.app.player.ExternalSubtitleActions
import com.yourname.app.player.ExternalSubtitles
import com.yourname.app.player.PlayerTrackControls
import com.yourname.app.player.SubtitleBackground
import com.yourname.app.player.SubtitleFontSize
import com.yourname.app.player.SubtitlePreferences
import com.yourname.app.player.SubtitleUiActions
import com.yourname.app.data.archive.ArchiveFailure
import com.yourname.app.data.archive.ArchiveErrorKind
import com.yourname.app.data.archive.ArchiveProgressStore
import com.yourname.app.data.archive.ArchiveRepository
import com.yourname.app.data.archive.SubmittedUrlHistoryStore
import com.yourname.app.data.archive.ArchiveSource
import com.yourname.app.data.archive.PlaybackDescriptor
import com.yourname.app.data.catalog.SourceProgressStore
import com.yourname.app.data.catalog.SourceRegistryStore
import com.yourname.app.data.catalog.SourceResumeRef
import com.yourname.app.data.catalog.HomeSource
import com.yourname.app.data.catalog.HomeSourceItem
import com.yourname.app.data.catalog.WyzieMediaIdentity
import com.yourname.app.data.tmdb.TmdbRepository
import com.yourname.app.databinding.ActivityArchivePlayerBinding
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@androidx.annotation.OptIn(UnstableApi::class)
class ArchivePlayerActivity : AppCompatActivity() {
    private lateinit var binding: ActivityArchivePlayerBinding
    private val repository = ArchiveRepository()
    private var player: ExoPlayer? = null
    private var request: Job? = null
    private var progressUpdates: Job? = null
    private val progressStore by lazy { ArchiveProgressStore.get(applicationContext) }
    private val sourceProgress by lazy { SourceProgressStore.get(applicationContext) }
    private var progressLoaded = false
    private var positionReady = false
    private var playbackEnded = false
    private var resolvedTitle: String? = null
    private var generation = 0
    private var resumePosition = 0L
    private var resumeWhenReady = true
    private var failed = false
    private var retryAt = 0L
    private var playbackErrorMessage = R.string.archive_player_error
    private var fillScreen = false
    private var controllerVisible = false
    private lateinit var resizeButton: ImageButton
    private lateinit var tracksButton: ImageButton
    private var menuTimeout: Int? = null
    private lateinit var trackControls: PlayerTrackControls
    private var sessionTrackParameters: TrackSelectionParameters? = null
    private val subtitleState by lazy { ViewModelProvider(this)[ArchiveSubtitleState::class.java] }
    private val subtitleTmdb by lazy { TmdbRepository() }
    private val subtitlePreferences by lazy { SubtitlePreferences(applicationContext) }
    private val subtitleUi = object : SubtitleUiActions {
        override val fontSize get() = subtitlePreferences.fontSize
        override val background get() = subtitlePreferences.background
        override fun setFontSize(value: SubtitleFontSize) {
            subtitlePreferences.fontSize = value
            applySubtitleAppearance()
        }
        override fun setBackground(value: SubtitleBackground) {
            subtitlePreferences.background = value
            applySubtitleAppearance()
        }
        override fun selectedExternalLabel() = subtitleState.externalLabel
        override fun externalTrackId() = subtitleState.configuration?.id
        override fun clearExternalSubtitle() = removeExternalSubtitle()
    }
    private val directMode get() = intent.hasExtra(EXTRA_STREAM)
    private val directUrl get() = validatedStream(intent)
    private val sourceMode get() = !directMode && intent.hasExtra(EXTRA_SOURCE_RESUME)
    private val archiveMode get() = !directMode && !sourceMode
    private val sourceRef by lazy { validatedSourceResume(intent) }
    private var initialSourceUrlUsed = false
    private var sourceSeekPending = false
    private val identifier: String get() = intent.getStringExtra(EXTRA_ARCHIVE_IDENTIFIER).orEmpty()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.getBundle(TRACK_SELECTION)?.let { saved ->
            runCatching { TrackSelectionParameters.fromBundle(saved) }.getOrNull()
                ?.let {
                    sessionTrackParameters = if (savedInstanceState.getBoolean(HAD_EXTERNAL_SUBTITLE) && subtitleState.configuration == null) {
                        remapArchiveSubtitleParameters(it, enteringMerge = false)
                    } else it
                }
        }
        binding = ActivityArchivePlayerBinding.inflate(layoutInflater)
        setContentView(binding.root)
        val basic = binding.archivePlayerView.findViewById<LinearLayout>(androidx.media3.ui.R.id.exo_basic_controls)
        val extras = LayoutInflater.from(this).inflate(R.layout.archive_player_controls, basic, false) as LinearLayout
        var insertion = basic.indexOfChild(basic.findViewById<View>(androidx.media3.ui.R.id.exo_settings))
        while (extras.childCount > 0) {
            val control = extras.getChildAt(0)
            extras.removeView(control)
            basic.addView(control, insertion++)
        }
        resizeButton = binding.archivePlayerView.findViewById(R.id.archiveResize)
        tracksButton = binding.archivePlayerView.findViewById(R.id.archiveTracks)
        trackControls = PlayerTrackControls(tracksButton, menuVisibility = { opened ->
            val surface = binding.archivePlayerView
            if (opened) {
                if (menuTimeout == null) menuTimeout = surface.controllerShowTimeoutMs
                surface.controllerShowTimeoutMs = 0
                surface.showController()
            } else {
                menuTimeout?.let { surface.controllerShowTimeoutMs = it }
                menuTimeout = null
            }
        }, restoreControls = { binding.archivePlayerView.showController() }, subtitleUi = subtitleUi)
        configureFullscreen()
        applySubtitleAppearance()
        binding.archivePlayerView.addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
            if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) applySubtitleAppearance()
        }
        progressLoaded = directMode && sourceRef == null || savedInstanceState?.containsKey("position") == true
        initialSourceUrlUsed = savedInstanceState?.getBoolean("sourceStarted") == true
        resumePosition = ArchiveProgressStore.validPosition(savedInstanceState?.getLong("position") ?: 0)
        if (archiveMode && savedInstanceState == null && intent.getBooleanExtra(EXTRA_START_OVER, false)) {
            progressLoaded = true
            resumePosition = 0
        }
        resumeWhenReady = savedInstanceState?.getBoolean("playWhenReady", true) ?: true
        failed = savedInstanceState?.getBoolean("failed", false) ?: false
        retryAt = savedInstanceState?.getLong("retryAt") ?: 0
        playbackErrorMessage = savedInstanceState?.getInt("errorMessage", R.string.archive_player_error) ?: R.string.archive_player_error
        fillScreen = savedInstanceState?.getBoolean("fillScreen", false) ?: false
        updateResizeMode()
        binding.archivePlayerView.setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { visibility ->
            controllerVisible = visibility == View.VISIBLE
            updateChromeVisibility()
        })
        binding.archivePlayerView.findViewById<View>(androidx.media3.ui.R.id.exo_play_pause)
            .nextFocusUpId = R.id.archiveBack
        binding.archivePlayerView.findViewById<View>(androidx.media3.ui.R.id.exo_play_pause)
            .nextFocusDownId = R.id.archiveResize
        binding.archiveBack.setOnClickListener { finish() }
        binding.archiveRetry.setOnClickListener { startPlayback() }
        resizeButton.setOnClickListener {
            fillScreen = !fillScreen
            updateResizeMode()
            binding.archivePlayerView.showController()
        }
        // The surface is the primary control (play/pause), so a remote's first OK must not leave the player.
        // On a playback failure the error actions own focus instead.
        if (failed) binding.archiveBack.requestFocus() else binding.archivePlayerView.requestFocus()
        if (failed) showPlaybackError()
    }

    private fun configureFullscreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val gutter = resources.getDimensionPixelSize(R.dimen.catalog_gutter)
        val controller = binding.archivePlayerView.findViewById<View>(androidx.media3.ui.R.id.exo_controller)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val safe = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            binding.archivePlayerOverlays.setPadding(safe.left + gutter, safe.top + gutter, safe.right + gutter, safe.bottom + gutter)
            controller.setPadding(safe.left, safe.top, safe.right, safe.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(binding.root)
        hideSystemBars()
    }

    private fun hideSystemBars() {
        WindowCompat.getInsetsController(window, binding.root).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && ::binding.isInitialized) hideSystemBars()
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        if (::binding.isInitialized && controllerVisible && (binding.archivePlayerChrome.hasFocus() || resizeButton.hasFocus() || tracksButton.hasFocus())) {
            binding.archivePlayerView.showController()
        }
    }

    private fun updateResizeMode() {
        binding.archivePlayerView.resizeMode = if (fillScreen) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
        resizeButton.setImageResource(if (fillScreen) androidx.media3.ui.R.drawable.exo_ic_fullscreen_exit else androidx.media3.ui.R.drawable.exo_ic_fullscreen_enter)
        resizeButton.contentDescription = getString(if (fillScreen) R.string.archive_keep_aspect else R.string.archive_fill_screen_description)
        androidx.appcompat.widget.TooltipCompat.setTooltipText(resizeButton, resizeButton.contentDescription)
        androidx.appcompat.widget.TooltipCompat.setTooltipText(tracksButton, tracksButton.contentDescription)
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.action == android.view.KeyEvent.ACTION_DOWN && ::binding.isInitialized && !failed) {
            val surface = binding.archivePlayerView
            val playPause = surface.findViewById<View>(androidx.media3.ui.R.id.exo_play_pause)
            when {
                // The surface is the only focusable target by default, so a remote cannot reach the control
                // row at all. Down/Up open it and land on the first control the remote can focus.
                surface.hasFocus() &&
                    (event.keyCode == android.view.KeyEvent.KEYCODE_DPAD_DOWN ||
                        event.keyCode == android.view.KeyEvent.KEYCODE_DPAD_UP) -> {
                    pinController()
                    surface.showController()
                    val target = listOf(playPause, binding.archiveBack, tracksButton, resizeButton)
                        .firstOrNull { it?.isFocusable == true }
                    surface.post { if (::binding.isInitialized && !failed) target?.requestFocus() }
                    return true
                }
                // Up from the primary control returns to the surface instead of trapping the remote.
                event.keyCode == android.view.KeyEvent.KEYCODE_DPAD_UP && playPause?.hasFocus() == true -> {
                    surface.requestFocus()
                    unpinController()
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }
    private var pinnedTimeout: Int? = null

    /** Keeps Media3's controller visible while the remote is inside it. */
    private fun pinController() {
        if (pinnedTimeout != null) return
        val surface = binding.archivePlayerView
        pinnedTimeout = surface.controllerShowTimeoutMs
        surface.controllerShowTimeoutMs = 0
    }

    private fun unpinController() {
        val restore = pinnedTimeout ?: return
        pinnedTimeout = null
        if (::binding.isInitialized) binding.archivePlayerView.controllerShowTimeoutMs = restore
    }

    override fun onStop() {
        unpinController()
        stopPlayback()
        super.onStop()
    }
    private fun updateChromeVisibility() {
        val visible = controllerVisible || failed || player == null || binding.archivePlayerProgress.visibility == View.VISIBLE
        binding.archivePlayerChrome.visibility = if (visible) View.VISIBLE else View.GONE
        val downId = if (binding.archiveRetry.visibility == View.VISIBLE) R.id.archiveRetry else androidx.media3.ui.R.id.exo_play_pause
        binding.archiveBack.nextFocusDownId = downId
        if (!visible) binding.archivePlayerView.requestFocus()
    }

    override fun onStart() {
        super.onStart()
        if (!failed) startPlayback()
    }

    private fun startPlayback() {
        if (SystemClock.elapsedRealtime() < retryAt) {
            binding.archivePlayerStatus.setText(R.string.archive_error_rate_limit)
            updateChromeVisibility()
            return
        }
        stopPlayback()
        val ref = sourceRef
        if (directMode && directUrl == null || sourceMode && ref == null || archiveMode && !ArchiveSource.validIdentifier(identifier)) {
            failed = true
            binding.archivePlayerStatus.setText(R.string.archive_error_unavailable)
            binding.archivePlayerProgress.visibility = View.GONE
            binding.archiveRetry.visibility = View.GONE
            updateChromeVisibility()
            return
        }
        failed = false
        if (binding.archiveRetry.hasFocus()) binding.archiveBack.requestFocus()
        binding.archiveRetry.visibility = View.GONE
        binding.archivePlayerProgress.visibility = View.VISIBLE
        binding.archivePlayerStatus.setText(R.string.archive_resolving)
        updateChromeVisibility()
        val current = generation
        request = lifecycleScope.launch {
            try {
                val useInitialSourceUrl = ref != null && directMode && !initialSourceUrlUsed
                val registry = if (ref != null) SourceRegistryStore(applicationContext) else null
                fun enabledSources() = runCatching { registry?.enabledSources().orEmpty() }.getOrDefault(emptyList())
                if (!progressLoaded) {
                    val savedPosition = if (ref != null) sourceProgress.load(ref) else progressStore.load(identifier)
                    if (current != generation) return@launch
                    resumePosition = savedPosition
                    progressLoaded = true
                }
                val launchTitle = intent.getStringExtra(EXTRA_STREAM_TITLE).orEmpty()
                val descriptor = when {
                    archiveMode -> repository.resolvePlayback(identifier)
                    ref != null && useInitialSourceUrl -> {
                        initialSourceUrlUsed = true
                        val source = ref.enabledSource(enabledSources())
                        if (source == null || source.revision != intent.getLongExtra(EXTRA_SOURCE_REVISION, -1))
                            throw ArchiveFailure(ArchiveErrorKind.UNAVAILABLE)
                        null
                    }
                    ref != null -> ref.resolve(launchTitle, enabled = ::enabledSources)
                    else -> null
                }
                if (current != generation) return@launch
                sourceSeekPending = ref != null && resumePosition > 0
                val title = descriptor?.title ?: launchTitle
                binding.archivePlayerTitle.text = title
                resolvedTitle = title
                val instance = ExoPlayer.Builder(this@ArchivePlayerActivity).build()
                sessionTrackParameters?.let { instance.trackSelectionParameters = it }
                player = instance
                trackControls.attach(instance, subtitleActions(descriptor))
                binding.archivePlayerView.player = instance
                instance.addListener(object : Player.Listener {
                    override fun onTracksChanged(tracks: Tracks) {
                        if (player !== instance || current != generation || failed) return
                        val id = subtitleState.pendingTrackId ?: return
                        for (group in tracks.groups) {
                            if (group.type != C.TRACK_TYPE_TEXT) continue
                            val index = (0 until group.length).firstOrNull {
                                group.isTrackSupported(it) && group.getTrackFormat(it).id == id
                            } ?: continue
                            subtitleState.pendingTrackId = null
                            instance.trackSelectionParameters = instance.trackSelectionParameters.buildUpon()
                                .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, index)).build()
                            break
                        }
                    }

                    override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                        if (player !== instance || current != generation || failed) return
                        if (ref != null) { restoreSourcePosition(instance); return }
                        if (positionReady) return
                        if (ArchiveProgressStore.validPosition(resumePosition, instance.duration) != resumePosition) {
                            resumePosition = 0
                            instance.seekTo(0)
                        }
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (player !== instance || current != generation || failed) return
                        // A seek beyond the new media's duration may end before the first READY event.
                        if (ref == null && playbackState == Player.STATE_ENDED && !positionReady && resumePosition > 0) {
                            resumePosition = 0
                            saveProgress(0)
                            instance.seekTo(0)
                            return
                        }
                        if (playbackState == Player.STATE_READY) {
                            positionReady = true
                            playbackEnded = false
                            if (ref != null) restoreSourcePosition(instance)
                            else if (ArchiveProgressStore.validPosition(resumePosition, instance.duration) != resumePosition) {
                                resumePosition = 0
                                instance.seekTo(0)
                            }
                            rememberPosition()
                        } else if (playbackState == Player.STATE_ENDED) {
                            playbackEnded = true
                            resumePosition = 0
                            saveProgress(0)
                        }
                        binding.archivePlayerProgress.visibility = if (playbackState == Player.STATE_BUFFERING) View.VISIBLE else View.GONE
                        binding.archivePlayerStatus.setText(when (playbackState) {
                            Player.STATE_BUFFERING -> R.string.archive_buffering
                            Player.STATE_READY -> if (instance.isPlaying) R.string.archive_playing else R.string.archive_ready
                            Player.STATE_ENDED -> R.string.archive_ended
                            else -> R.string.archive_resolving
                        })
                        updateChromeVisibility()
                    }

                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        if (player !== instance || current != generation || failed || instance.playbackState != Player.STATE_READY) return
                        rememberPosition()
                        binding.archivePlayerStatus.setText(if (isPlaying) R.string.archive_playing else R.string.archive_paused)
                        updateChromeVisibility()
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        if (player !== instance || current != generation) return
                        rememberPosition()
                        failed = true
                        playbackErrorMessage = errorMessage(error)
                        showPlaybackError()
                    }
                })
                val item = MediaItem.Builder().setUri(descriptor?.uri ?: requireNotNull(directUrl)).setMimeType(descriptor?.mimeType)
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(title).build())
                    .setSubtitleConfigurations(listOfNotNull(subtitleState.configuration)).build()
                instance.setMediaItem(item)
                if (ref == null) instance.seekTo(resumePosition.coerceAtLeast(0))
                instance.playWhenReady = resumeWhenReady
                instance.prepare()
                progressUpdates = lifecycleScope.launch {
                    while (isActive) {
                        delay(5_000)
                        if (player === instance && current == generation && !failed && instance.playbackState == Player.STATE_READY) {
                            rememberPosition()
                        }
                    }
                }
            } catch (failure: ArchiveFailure) {
                if (current != generation) return@launch
                failed = true
                retryAt = SystemClock.elapsedRealtime() + (failure.retryAfterSeconds ?: 0) * 1000
                binding.archivePlayerProgress.visibility = View.GONE
                binding.archivePlayerStatus.text = archiveError(failure)
                binding.archiveRetry.visibility = View.VISIBLE
                updateChromeVisibility()
                binding.archiveRetry.requestFocus()
            }
        }
    }

    private fun subtitleActions(descriptor: PlaybackDescriptor?): ExternalSubtitleActions? {
        val enabled = BuildConfig.WYZIE_LOCAL_SUBTITLES && Build.HARDWARE in setOf("ranchu", "goldfish")
        if (!enabled) return null
        val archive = descriptor?.takeIf { isSubtitleArchiveLaunch(intent, enabled) }
        val knownMedia = if (archive != null) {
            (validatedSubtitleMovieId(intent, enabled) ?: subtitleState.resolvedMovieId(archive))
                ?.let { WyzieMediaIdentity.from(it.toString()) }
        } else if (descriptor != null) descriptor.subtitleIdentity else validatedSourceSubtitle(intent)
        if (knownMedia == null && (archive == null || !archive.canMatchSubtitleMovie() || !subtitleTmdb.configured)) return null
        val client = ExternalSubtitles()
        return ExternalSubtitleActions(lifecycleScope, search = {
            val media = knownMedia ?: archive?.let { subtitleState.resolveMovieId(it, subtitleTmdb::movie) }
                ?.let { WyzieMediaIdentity.from(it.toString()) }
            if (media != null) client.search(media) else null
        }, select = { subtitle ->
            val instance = player
            if (instance == null || failed) false else {
                val content = client.download(subtitle)
                player === instance && !failed && applyExternalSubtitle(instance, subtitle, content)
            }
        })
    }

    private fun applyExternalSubtitle(instance: Player, subtitle: ExternalSubtitle, content: ByteArray): Boolean {
        val item = instance.currentMediaItem ?: return false
        val uri = Uri.parse("data:${subtitle.mimeType};base64,${Base64.encodeToString(content, Base64.NO_WRAP)}")
        val configuration = MediaItem.SubtitleConfiguration.Builder(uri)
            .setMimeType(subtitle.mimeType).setLanguage("tr").setId(subtitle.id)
            .setLabel(getString(R.string.player_external_subtitle_track)).build()
        val position = if (positionReady) instance.currentPosition else resumePosition
        val playWhenReady = instance.playWhenReady
        val parameters = instance.trackSelectionParameters
        val mergedParameters = if (subtitleState.configuration == null) {
            remapArchiveSubtitleParameters(parameters, enteringMerge = true)
        } else parameters
        subtitleState.configuration = configuration
        subtitleState.pendingTrackId = subtitle.id
        subtitleState.externalLabel = subtitle.release.ifBlank { getString(R.string.player_external_subtitle_track) }
        resumePosition = position
        instance.setMediaItem(item.buildUpon().setSubtitleConfigurations(listOf(configuration)).build(), position)
        instance.trackSelectionParameters = mergedParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).build()
        instance.playWhenReady = playWhenReady
        instance.prepare()
        return true
    }

    /** Drops the downloaded subtitle so Off/Auto cannot resurrect it, keeping the position. */
    private fun removeExternalSubtitle() {
        val instance = player ?: return
        if (subtitleState.configuration == null) return
        val item = instance.currentMediaItem ?: return
        val position = if (positionReady) instance.currentPosition else resumePosition
        val playWhenReady = instance.playWhenReady
        val parameters = remapArchiveSubtitleParameters(instance.trackSelectionParameters, enteringMerge = false)
        subtitleState.configuration = null
        subtitleState.pendingTrackId = null
        subtitleState.externalLabel = null
        resumePosition = position
        instance.setMediaItem(item.buildUpon().setSubtitleConfigurations(emptyList()).build(), position)
        instance.trackSelectionParameters = parameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).build()
        instance.playWhenReady = playWhenReady
        instance.prepare()
    }

    /** Applies the persisted size/background to the live SubtitleView, in fullscreen too. */
    private fun applySubtitleAppearance() {
        val surface = binding.archivePlayerView
        val view = surface.subtitleView ?: return
        val density = resources.displayMetrics.density
        val height = surface.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
        val px = SubtitlePreferences.textSizePx(height, density, subtitlePreferences.fontSize)
        view.setStyle(SubtitlePreferences.styleFor(subtitlePreferences.fontSize, subtitlePreferences.background))
        view.setFixedTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, px)
        // Safe gutters keep long subtitle lines from touching the screen edges on phones.
        val gutter = (24 * density).toInt()
        view.setPadding(gutter, 0, gutter, 0)
        // Sit close to the bottom of the picture (the user prefers the lower position); the
        // player controls overlay the cue only while they are visible.
        view.setBottomPaddingFraction(0.03f)
        view.setApplyEmbeddedStyles(false)
        view.setApplyEmbeddedFontSizes(false)
    }

    private fun showPlaybackError() {
        binding.archivePlayerProgress.visibility = View.GONE
        binding.archivePlayerStatus.setText(playbackErrorMessage)
        binding.archiveRetry.visibility = View.VISIBLE
        updateChromeVisibility()
        binding.archiveRetry.requestFocus()
    }

    private fun errorMessage(error: PlaybackException): Int {
        val response = generateSequence(error.cause) { it.cause }.take(8)
            .filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
        if (response != null) return when (response.responseCode) {
            401, 403 -> R.string.archive_error_access
            404, 410 -> R.string.archive_error_unavailable
            429 -> R.string.archive_error_rate_limit
            else -> R.string.archive_error_network
        }
        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED -> R.string.archive_error_network
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> R.string.archive_error_timeout
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> R.string.archive_error_unavailable
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED -> R.string.archive_error_format
            else -> R.string.archive_player_error
        }
    }

    private fun rememberPosition() {
        player?.let {
            resumeWhenReady = it.playWhenReady
            // An unresolved or not-yet-ready player can report zero instead of the pending seek.
            if (!positionReady) return
            if (sourceRef != null && (sourceSeekPending || !canResumeSource(it))) return
            resumePosition = if (playbackEnded) 0 else ArchiveProgressStore.validPosition(it.currentPosition, it.duration)
            saveProgress(resumePosition)
        }
    }

    private fun restoreSourcePosition(instance: Player) {
        if (!sourceSeekPending || !canResumeSource(instance)) return
        sourceSeekPending = false
        resumePosition = ArchiveProgressStore.validPosition(resumePosition, instance.duration)
        if (resumePosition > 0) instance.seekTo(resumePosition)
    }

    private fun saveProgress(position: Long) {
        val ref = sourceRef
        val instance = player
        if (ref != null && instance != null && canResumeSource(instance)) {
            sourceProgress.save(ref, resolvedTitle.orEmpty(), position, instance.duration)
        } else if (archiveMode) {
            progressStore.save(identifier, position, resolvedTitle)
            progressStore.rememberFraction(identifier, position, instance?.duration ?: 0L)
        }
    }

    private fun stopPlayback() {
        generation++
        request?.cancel()
        progressUpdates?.cancel()
        rememberPosition()
        val previous = player
        previous?.let { sessionTrackParameters = it.trackSelectionParameters }
        if (::trackControls.isInitialized) trackControls.attach(null)
        player = null
        binding.archivePlayerView.player = null
        previous?.release()
        positionReady = false
        playbackEnded = false
    }

    override fun onPause() {
        rememberPosition()
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        rememberPosition()
        if (progressLoaded) outState.putLong("position", resumePosition)
        outState.putBoolean("playWhenReady", resumeWhenReady)
        outState.putBoolean("failed", failed)
        outState.putLong("retryAt", retryAt)
        outState.putInt("errorMessage", playbackErrorMessage)
        outState.putBoolean("fillScreen", fillScreen)
        if (sourceRef != null) outState.putBoolean("sourceStarted", initialSourceUrlUsed)
        outState.putBoolean(HAD_EXTERNAL_SUBTITLE, subtitleState.configuration != null)
        // Keep the audio/subtitle/quality choice across Activity recreation; before this the session
        // parameters only survived a normal background return.
        (player?.trackSelectionParameters ?: sessionTrackParameters)?.let {
            outState.putBundle(TRACK_SELECTION, it.toBundle())
        }
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        stopPlayback()
        super.onDestroy()
    }

    companion object {
        internal const val EXTRA_STREAM = "com.yourname.app.player.STREAM"
        private const val EXTRA_STREAM_TITLE = "com.yourname.app.player.TITLE"
        private const val EXTRA_SOURCE_RESUME = "com.yourname.app.player.SOURCE_RESUME"
        private const val EXTRA_SOURCE_REVISION = "com.yourname.app.player.SOURCE_REVISION"
        private const val EXTRA_SOURCE_SUBTITLE = "com.yourname.app.player.SOURCE_SUBTITLE"
        private const val TRACK_SELECTION = "com.yourname.app.player.TRACK_SELECTION"
        private const val EXTRA_SUBTITLE_MOVIE = "com.yourname.app.player.SUBTITLE_MOVIE"
        private const val HAD_EXTERNAL_SUBTITLE = "com.yourname.app.player.HAD_EXTERNAL_SUBTITLE"

        internal fun validatedStream(intent: Intent): String? {
            if (!intent.hasExtra(EXTRA_STREAM) || intent.hasExtra(EXTRA_ARCHIVE_IDENTIFIER) || intent.hasExtra(EXTRA_START_OVER)) return null
            return SubmittedUrlHistoryStore.validUrl(intent.getStringExtra(EXTRA_STREAM).orEmpty())
        }

        fun streamIntent(context: Context, url: String, title: String): Intent? = SubmittedUrlHistoryStore.validUrl(url)?.let {
            Intent(context, ArchivePlayerActivity::class.java).putExtra(EXTRA_STREAM, it)
                .putExtra(EXTRA_STREAM_TITLE, streamTitle(title))
        }

        internal fun sourceStreamIntent(context: Context, source: HomeSource?, item: HomeSourceItem, url: String = item.playbackUrl.orEmpty()): Intent? {
            val target = streamIntent(context, url, item.title) ?: return null
            if (item.identity.provider == com.yourname.app.data.catalog.ContentProvider.M3U) {
                item.subtitleIdentity?.let { media -> target.putExtra(EXTRA_SOURCE_SUBTITLE, Bundle().apply {
                    putString("id", media.id)
                    putString("season", media.season?.toString())
                    putString("episode", media.episode?.toString())
                }) }
            }
            if (source == null || source.revision <= 0) return target
            val ref = SourceResumeRef.forItem(source, item) ?: return target
            return target.putSourceResume(ref).putExtra(EXTRA_SOURCE_REVISION, source.revision)
        }

        internal fun sourceResumeIntent(context: Context, ref: SourceResumeRef, title: String) =
            Intent(context, ArchivePlayerActivity::class.java).putExtra(EXTRA_STREAM_TITLE, streamTitle(title)).putSourceResume(ref)

        private fun streamTitle(title: String) = title.map { if (it.isISOControl()) ' ' else it }.joinToString("").trim().take(240)

        private fun Intent.putSourceResume(ref: SourceResumeRef) = putExtra(EXTRA_SOURCE_RESUME, Bundle().apply {
            putString("provider", ref.provider.name)
            putString("source", ref.sourceDigest)
            putString("id", ref.itemId)
        })

        internal fun validatedSourceResume(intent: Intent): SourceResumeRef? {
            if (intent.hasExtra(EXTRA_ARCHIVE_IDENTIFIER) || intent.hasExtra(EXTRA_START_OVER)) return null
            val ref = intent.getBundleExtra(EXTRA_SOURCE_RESUME) ?: return null
            return SourceResumeRef.from(ref.getString("provider"), ref.getString("source"), ref.getString("id"))
        }

        internal fun validatedSourceSubtitle(intent: Intent): WyzieMediaIdentity? {
            if (validatedStream(intent) == null) return null
            val media = intent.getBundleExtra(EXTRA_SOURCE_SUBTITLE) ?: return null
            return WyzieMediaIdentity.from(media.getString("id"), media.getString("season"), media.getString("episode"))
        }

        internal fun canResumeSource(instance: Player): Boolean {
            if (instance.duration <= 0 || !instance.isCurrentMediaItemSeekable ||
                instance.isCurrentMediaItemLive || instance.isCurrentMediaItemDynamic) return false
            val timeline = instance.currentTimeline
            val index = instance.currentMediaItemIndex
            return index in 0 until timeline.windowCount && !timeline.getWindow(index, Timeline.Window()).isPlaceholder
        }

        internal const val EXTRA_START_OVER = "com.yourname.app.archive.START_OVER"

        internal fun isSubtitleArchiveLaunch(intent: Intent, enabled: Boolean): Boolean =
            enabled && !intent.hasExtra(EXTRA_STREAM) &&
                ArchiveSource.validIdentifier(intent.getStringExtra(EXTRA_ARCHIVE_IDENTIFIER).orEmpty())

        internal fun validatedSubtitleMovieId(intent: Intent, enabled: Boolean): Int? {
            if (!isSubtitleArchiveLaunch(intent, enabled)) return null
            return intent.getIntExtra(EXTRA_SUBTITLE_MOVIE, 0).takeIf { it > 0 }
        }

        fun intent(context: Context, identifier: String, startOver: Boolean = false, tmdbMovieId: Int? = null) =
            Intent(context, ArchivePlayerActivity::class.java)
            .putExtra(EXTRA_ARCHIVE_IDENTIFIER, identifier)
            .putExtra(EXTRA_START_OVER, startOver)
            .apply { if (tmdbMovieId != null && tmdbMovieId > 0) putExtra(EXTRA_SUBTITLE_MOVIE, tmdbMovieId) }
    }
}
