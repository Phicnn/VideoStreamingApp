package com.beswatch.app.ui.archive

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.util.Log
import android.view.View
import android.widget.Button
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
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.beswatch.app.data.library.EpisodeProgressSink
import com.beswatch.app.data.library.MovieProgressSink
import com.beswatch.app.data.library.TmdbEpisodeProgressSink
import com.beswatch.app.data.library.TmdbMovieProgressSink
import com.beswatch.app.data.library.TmdbLibraryStore
import com.beswatch.app.data.playback.PlaybackCandidate
import com.beswatch.app.data.playback.PlaybackConfirmation
import com.beswatch.app.data.playback.PlaybackFailureKind
import com.beswatch.app.data.playback.PlaybackHostRegistry
import com.beswatch.app.data.playback.PlaybackResolverRegistry
import com.beswatch.app.data.playback.PlaybackSession
import com.beswatch.app.data.playback.PlaybackSessionKind
import com.beswatch.app.data.playback.PlaybackSessionStore
import com.beswatch.app.data.playback.PlaybackSessionValidation
import com.beswatch.app.data.playback.PlaybackSessionValidator
import com.beswatch.app.data.playback.PlaybackSubject
import com.beswatch.app.data.playback.PlaybackState
import com.beswatch.app.data.playback.ResolvedPlayback
import com.beswatch.app.data.playback.ResolvedStreamVerifier
import com.beswatch.app.data.playback.ScopedPlayerAdmission
import com.beswatch.app.data.playback.ScopedSessionLifecycle
import com.beswatch.app.data.playback.ScopedTransportPolicy
import com.beswatch.app.player.PolicyDataSourceFactory
import com.beswatch.app.BuildConfig
import com.beswatch.app.R
import com.beswatch.app.player.ExternalSubtitle
import com.beswatch.app.player.ExternalSubtitleActions
import com.beswatch.app.player.ExternalSubtitles
import com.beswatch.app.player.PlayerTrackControls
import com.beswatch.app.player.SubtitleBackground
import com.beswatch.app.player.SubtitleFontSize
import com.beswatch.app.player.SubtitlePreferences
import com.beswatch.app.player.SubtitleUiActions
import com.beswatch.app.data.archive.ArchiveFailure
import com.beswatch.app.data.archive.ArchiveErrorKind
import com.beswatch.app.data.archive.ArchiveProgressStore
import com.beswatch.app.data.archive.ArchiveRepository
import com.beswatch.app.data.archive.SubmittedUrlHistoryStore
import com.beswatch.app.data.archive.ArchiveSource
import com.beswatch.app.data.archive.PlaybackDescriptor
import com.beswatch.app.data.catalog.SourceProgressStore
import com.beswatch.app.data.catalog.SourceRegistryStore
import com.beswatch.app.data.catalog.SourceResumeRef
import com.beswatch.app.data.catalog.HomeSource
import com.beswatch.app.data.catalog.HomeSourceItem
import com.beswatch.app.data.catalog.WyzieMediaIdentity
import com.beswatch.app.data.tmdb.TmdbRepository
import com.beswatch.app.databinding.ActivityArchivePlayerBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

@androidx.annotation.OptIn(UnstableApi::class)
open class ArchivePlayerActivity : AppCompatActivity() {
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
    private val directMode get() = !resolvedMode && intent.hasExtra(EXTRA_STREAM)
    private val directUrl get() = validatedStream(intent)
    private val sourceMode get() = !resolvedMode && !directMode && intent.hasExtra(EXTRA_SOURCE_RESUME)
    private val resolvedMode get() = intent.hasExtra(EXTRA_PLAYBACK_SESSION)
    private val archiveMode get() = !resolvedMode && !directMode && !sourceMode
    private val sourceRef by lazy { validatedSourceResume(intent) }
    private var initialSourceUrlUsed = false
    private var sourceSeekPending = false
    private var resolvedSession: PlaybackSession? = null
    private var resolvedCandidateIndex = 0
    private var resolvedAttemptJob: Job? = null
    private var resolvedMonitor: Job? = null
    private var resolvedConfirmation: PlaybackConfirmation? = null
    private var resolvedFinished = false
    private var resolvedSessionMissing = false
    private var resolvedCandidates: List<PlaybackCandidate> = emptyList()
    private var resolvedSubject: PlaybackSubject? = null
    private var resolvedAnime = false
    private val animeMode get() = resolvedAnime || resolvedSession?.kind == PlaybackSessionKind.ANIME
    private var scopedLifecycle: ScopedSessionLifecycle? = null
    @Volatile private var scopedOwner: Any? = null
    private val scopedCallbackLock = Any()
    private val applicationHandler = Handler(Looper.getMainLooper())
    private var scopedStop: Runnable? = null
    private var resolvedAttemptGeneration = 0
    private var resolvedConfirmed = false
    private var resolvedResumeLoaded = false
    private var resolvedProgressJob: Job? = null
    private val resolvedVerifier = ResolvedStreamVerifier()

    private fun currentValidResolvedSession(): PlaybackSession? {
        if (!resolvedMode) return null
        val id = intent.getStringExtra(EXTRA_PLAYBACK_SESSION).orEmpty()
        val current = PlaybackSessionStore.get(id)
        return current?.takeIf {
            PlaybackSessionValidator.validate(it) == PlaybackSessionValidation.VALID
        }?.also {
            resolvedSession = it
            resolvedAnime = it.kind == PlaybackSessionKind.ANIME
            resolvedSubject = it.subject
            resolvedSessionMissing = false
        }
    }

    /** Production uses the existing Room v1 store; debug/test harnesses may isolate progress. */
    protected open fun createEpisodeProgressSink(): EpisodeProgressSink? =
        TmdbEpisodeProgressSink(TmdbLibraryStore(this))

    protected open fun createMovieProgressSink(): MovieProgressSink? =
        TmdbMovieProgressSink(TmdbLibraryStore(this))

    protected open fun watchScopedAuthority(
        policy: ScopedTransportPolicy, onInvalidated: () -> Unit,
    ): ScopedSessionLifecycle = policy.watch(onInvalidated)

    /** One factory for resolved Media3 playback; fixtures can observe the actual selected path. */
    protected open fun createResolvedDataSourceFactory(playback: ResolvedPlayback): PolicyDataSourceFactory =
        PolicyDataSourceFactory(playback.allowedHosts, playback.headers, scope = playback.transportPolicy)

    private val episodeProgressSink: EpisodeProgressSink? by lazy { createEpisodeProgressSink() }
    private val movieProgressSink: MovieProgressSink? by lazy { createMovieProgressSink() }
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
        progressLoaded = resolvedMode || directMode && sourceRef == null || savedInstanceState?.containsKey("position") == true
        initialSourceUrlUsed = savedInstanceState?.getBoolean("sourceStarted") == true
        resumePosition = ArchiveProgressStore.validPosition(savedInstanceState?.getLong("position") ?: 0)
        if (resolvedMode) {
            // Resolved playback never falls back to direct/legacy mode, including malformed Anime sessions.
            resolvedCandidates = currentValidResolvedSession()?.candidates.orEmpty().sortedBy { it.priority }
            resumePosition = if (animeMode) 0L else savedInstanceState
                ?.takeIf { it.containsKey("position") }?.getLong("position")
                ?: resolvedSession?.startPositionMillis?.coerceAtLeast(0)
                ?: 0L
            progressLoaded = true
            if (resolvedSession == null) {
                resolvedSessionMissing = true
                playbackErrorMessage = R.string.archive_error_unavailable
            }
        }
        if (archiveMode && savedInstanceState == null && intent.getBooleanExtra(EXTRA_START_OVER, false)) {
            progressLoaded = true
            resumePosition = 0
        }
        resumeWhenReady = savedInstanceState?.getBoolean("playWhenReady", true) ?: true
        failed = savedInstanceState?.getBoolean("failed", false) ?: false
        if (resolvedSessionMissing) failed = true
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
        if (event.action == android.view.KeyEvent.ACTION_UP &&
            event.keyCode == android.view.KeyEvent.KEYCODE_BACK &&
            ::binding.isInitialized && !failed
        ) {
            if (::trackControls.isInitialized && trackControls.isOpen) {
                trackControls.dismiss()
                binding.archivePlayerView.requestFocus()
                return true
            }
            if (controllerVisible) {
                binding.archivePlayerView.hideController()
                unpinController()
                binding.archivePlayerView.requestFocus()
                return true
            }
        }
        if (event.action == android.view.KeyEvent.ACTION_DOWN && ::binding.isInitialized && !failed) {
            val surface = binding.archivePlayerView
            val playPause = surface.findViewById<View>(androidx.media3.ui.R.id.exo_play_pause)
            when {
                surface.hasFocus() && event.keyCode == android.view.KeyEvent.KEYCODE_DPAD_LEFT -> {
                    seekBy(-SEEK_STEP_MS)
                    return true
                }
                surface.hasFocus() && event.keyCode == android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    seekBy(SEEK_STEP_MS)
                    return true
                }
                surface.hasFocus() && event.keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER -> {
                    togglePlayPause()
                    return true
                }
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

    private fun togglePlayPause() {
        val instance = player ?: return
        if (instance.isPlaying) instance.pause() else instance.play()
        binding.archivePlayerView.showController()
        binding.archivePlayerView.requestFocus()
    }

    private fun seekBy(deltaMs: Long) {
        val instance = player ?: return
        if (!instance.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)) {
            binding.archivePlayerStatus.setText(R.string.archive_seek_unsupported)
            binding.archivePlayerView.showController()
            return
        }
        val target = (instance.currentPosition + deltaMs)
            .coerceIn(0L, instance.duration.coerceAtLeast(0L))
        instance.seekTo(target)
        binding.archivePlayerStatus.setText(
            getString(
                if (deltaMs < 0) R.string.archive_seek_back else R.string.archive_seek_forward,
                kotlin.math.abs(deltaMs) / 1000,
            ),
        )
        binding.archivePlayerView.showController()
        binding.archivePlayerView.requestFocus()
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
        if (resolvedMode) {
            startResolvedPlayback()
            return
        }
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

    private fun startResolvedPlayback() {
        resolvedAttemptJob?.cancel()
        resolvedMonitor?.cancel()
        resolvedProgressJob?.cancel()
        resolvedFinished = false
        resolvedConfirmed = false
        resolvedSessionMissing = false
        val session = currentValidResolvedSession()
        if (resolvedSessionMissing || session == null) {
            finishResolvedFailure(PlaybackFailureKind.SESSION_EXPIRED, R.string.archive_error_unavailable)
            return
        }
        resumePosition = if (animeMode) 0L else resumePosition
        resolvedResumeLoaded = animeMode
        val resolver = PlaybackResolverRegistry.find(session.resolverId)
        if (resolver == null) {
            finishResolvedFailure(PlaybackFailureKind.SECURITY, R.string.archive_error_unavailable)
            return
        }
        failed = false
        binding.archiveRetry.visibility = View.GONE
        binding.archivePlayerProgress.visibility = View.VISIBLE
        binding.archivePlayerStatus.setText(R.string.archive_resolving)
        updateChromeVisibility()
        resolvedCandidates = session.candidates.sortedBy { it.priority }.take(3)
        resolvedCandidateIndex = 0
        playResolvedCandidate()
    }

    private fun playResolvedCandidate() {
        val session = currentValidResolvedSession() ?: return finishResolvedFailure(
            PlaybackFailureKind.SESSION_EXPIRED, R.string.archive_error_unavailable,
        )
        val candidate = resolvedCandidates.getOrNull(resolvedCandidateIndex)
        if (candidate == null) {
            finishResolvedFailure(PlaybackFailureKind.ALL_CANDIDATES_FAILED, R.string.archive_error_unavailable)
            return
        }
        val resolver = PlaybackResolverRegistry.find(session.resolverId)
        if (resolver == null) {
            finishResolvedFailure(PlaybackFailureKind.SECURITY, R.string.archive_error_unavailable)
            return
        }
        if (candidate.authorization != com.beswatch.app.data.playback.PlaybackAuthorization.GRANTED) {
            finishResolvedFailure(PlaybackFailureKind.ACCESS, R.string.archive_error_access)
            return
        }
        if (session.subject != null && candidate.subject != null && session.subject != candidate.subject) {
            finishResolvedFailure(PlaybackFailureKind.SECURITY, R.string.archive_error_unavailable)
            return
        }
        if (session.tmdbKey.isNotBlank() && candidate.tmdbKey.isNotBlank() &&
            session.tmdbKey != candidate.tmdbKey
        ) {
            finishResolvedFailure(PlaybackFailureKind.SECURITY, R.string.archive_error_unavailable)
            return
        }
        if (candidate.capability == com.beswatch.app.data.playback.PlaybackCapability.DRM_REQUIRED) {
            finishResolvedFailure(PlaybackFailureKind.FORMAT, R.string.archive_error_format)
            return
        }
        if (candidate.capability == com.beswatch.app.data.playback.PlaybackCapability.UNSUPPORTED ||
            candidate.capability == com.beswatch.app.data.playback.PlaybackCapability.AUTH_REQUIRED
        ) {
            finishResolvedFailure(
                if (candidate.capability == com.beswatch.app.data.playback.PlaybackCapability.AUTH_REQUIRED)
                    PlaybackFailureKind.ACCESS else PlaybackFailureKind.SECURITY,
                if (candidate.capability == com.beswatch.app.data.playback.PlaybackCapability.AUTH_REQUIRED)
                    R.string.archive_error_access else R.string.archive_error_unavailable,
            )
            return
        }
        resolvedConfirmation = PlaybackConfirmation().also { it.start() }
        closeScopedLifecycle()
        resolvedAttemptJob?.cancel()
        val current = generation
        val attempt = ++resolvedAttemptGeneration
        val job = lifecycleScope.launch(start = CoroutineStart.LAZY) {
            try {
                val work = coroutineContext[Job]!!
                if (session.kind == PlaybackSessionKind.ANIME && candidate.authorityLeaseId != null) {
                    val scope = ScopedTransportPolicy.forCandidate(candidate, candidate.playerPageUrl.orEmpty())
                    if (scope == null) {
                        finishResolvedFailure(PlaybackFailureKind.SECURITY, R.string.archive_error_unavailable)
                        return@launch
                    }
                    val owner = Any()
                    synchronized(scopedCallbackLock) { scopedOwner = owner }
                    val watcher = watchScopedAuthority(scope) {
                        work.cancel(CancellationException("Scoped authority invalidated"))
                        val stop = Runnable {
                            if (scopedOwner === owner && current == generation && !isDestroyed) {
                                terminateScopedPlayback(session)
                            }
                        }
                        if (Looper.myLooper() == applicationHandler.looper) stop.run()
                        else synchronized(scopedCallbackLock) {
                            if (scopedOwner === owner) {
                                scopedStop = stop
                                applicationHandler.post(stop)
                            }
                        }
                    }
                    if (scopedOwner === owner) scopedLifecycle = watcher else watcher.close()
                    if (!scope.live()) return@launch
                }
                if (!animeMode && !resolvedResumeLoaded) {
                    resolvedResumeLoaded = true
                    if (resumePosition <= 0) {
                        resumePosition = when (val subject = resolvedSubject) {
                            is PlaybackSubject.Movie -> movieProgressSink?.loadMovieProgress(subject.tmdbId) ?: 0L
                            is PlaybackSubject.SeriesEpisode -> episodeProgressSink?.loadEpisodeProgress(
                                subject.seriesId, subject.seasonNumber, subject.episodeNumber,
                            ) ?: 0L
                            null -> 0L
                        }
                    }
                }
                val resolved = withTimeout(10_000) { resolver.resolve(candidate) }
                coroutineContext.ensureActive()
                if (current != generation || attempt != resolvedAttemptGeneration) return@launch
                Log.i(TAG, "resolved state=RESOLVED candidate=${candidate.candidateId}")
                val requestedHosts = (candidate.allowedHosts + resolved.allowedHosts)
                    .map { it.lowercase() }
                    .toSet()
                val hosts = if (session.kind == PlaybackSessionKind.ANIME) {
                    ScopedPlayerAdmission.authorizedHosts(candidate, resolver.id, requestedHosts)
                } else {
                    PlaybackHostRegistry.authorizedHosts(resolver.id, requestedHosts)
                }
                if (hosts == null) {
                    handleResolvedAttemptFailure(PlaybackFailureKind.SECURITY)
                    return@launch
                }
                val transportScope = if (session.kind == PlaybackSessionKind.ANIME) {
                    com.beswatch.app.data.playback.ScopedTransportPolicy.forCandidate(candidate, resolved.uri)
                        ?: run {
                            handleResolvedAttemptFailure(PlaybackFailureKind.SECURITY)
                            return@launch
                        }
                } else null
                val safe = resolved.copy(allowedHosts = hosts, transportPolicy = transportScope)
                val verified = resolvedVerifier.verify(safe)
                coroutineContext.ensureActive()
                if (current != generation || attempt != resolvedAttemptGeneration) return@launch
                if (transportScope != null && !transportScope.live()) return@launch
                when (verified) {
                    PlaybackState.STREAM_VERIFIED -> Unit
                    PlaybackState.AUTH_REQUIRED -> {
                        finishResolvedFailure(PlaybackFailureKind.ACCESS, R.string.archive_error_access)
                        return@launch
                    }
                    PlaybackState.DRM_REQUIRED -> {
                        finishResolvedFailure(PlaybackFailureKind.FORMAT, R.string.archive_error_format)
                        return@launch
                    }
                    else -> {
                        handleResolvedAttemptFailure(PlaybackFailureKind.NETWORK)
                        return@launch
                    }
                }
                Log.i(TAG, "resolved state=STREAM_VERIFIED candidate=${candidate.candidateId}")
                launchResolvedPlayer(safe, candidate)
            } catch (_: TimeoutCancellationException) {
                if (current == generation && attempt == resolvedAttemptGeneration) {
                    handleResolvedAttemptFailure(PlaybackFailureKind.TIMEOUT)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (current == generation && attempt == resolvedAttemptGeneration) {
                    handleResolvedAttemptFailure(PlaybackFailureKind.UNAVAILABLE)
                }
            }
        }
        resolvedAttemptJob = job
        job.start()
    }

    /** Called only on the application's/Media3 player's main looper, even after confirmation. */
    private fun terminateScopedPlayback(session: PlaybackSession) {
        binding.archivePlayerView.visibility = View.INVISIBLE // also hides the retained buffered frame
        stopPlayback()
        PlaybackSessionStore.remove(session.id)
        resolvedSession = null
        resolvedCandidates = emptyList()
        resolvedSubject = null
        resolvedConfirmation = null
        resolvedConfirmed = false
        resolvedSessionMissing = true
        resumePosition = 0
        sessionTrackParameters = null
        resolvedFinished = false // confirmation must not suppress terminal authorization failure
        finishResolvedFailure(PlaybackFailureKind.SECURITY, R.string.archive_error_unavailable)
    }

    private fun closeScopedLifecycle() {
        synchronized(scopedCallbackLock) {
            scopedOwner = null
            scopedStop?.let { applicationHandler.removeCallbacks(it) }
            scopedStop = null
        }
        val watcher = scopedLifecycle
        scopedLifecycle = null
        watcher?.close()
    }

    private fun resolvedSubtitleConfigurations(
        playback: ResolvedPlayback,
    ): List<MediaItem.SubtitleConfiguration> {
        if (playback.subtitleTracks.isNotEmpty()) {
            return playback.subtitleTracks.map { track ->
                val mime = when {
                    track.mimeType?.contains("vtt", ignoreCase = true) == true ->
                        androidx.media3.common.MimeTypes.TEXT_VTT
                    track.mimeType?.contains("subrip", ignoreCase = true) == true ||
                        track.url.contains(".srt", ignoreCase = true) ->
                        androidx.media3.common.MimeTypes.APPLICATION_SUBRIP
                    track.mimeType?.contains("ssa", ignoreCase = true) == true ||
                        track.url.contains(".ass", ignoreCase = true) ->
                        androidx.media3.common.MimeTypes.TEXT_SSA
                    // Stremio/OpenSubtitles responses can omit format and extentions;
                    // their standard textual subtitles use SRT, not VTT.
                    else -> androidx.media3.common.MimeTypes.APPLICATION_SUBRIP
                }
                MediaItem.SubtitleConfiguration.Builder(Uri.parse(track.url))
                    .setMimeType(mime)
                    .setLanguage(track.language ?: "und")
                    .setLabel(track.label ?: track.language ?: "Altyazi")
                    .apply {
                        if (isTurkishSubtitle(track.language, track.label)) {
                            setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                        }
                    }
                    .build()
            }
        }
        return playback.subtitles.map { url ->
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(url))
                .setMimeType(androidx.media3.common.MimeTypes.TEXT_VTT)
                .setLanguage("tr")
                .setLabel("Turkce")
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
        }
    }

    private fun isTurkishSubtitle(language: String?, label: String?): Boolean {
        val lang = language?.lowercase().orEmpty()
        if (lang in setOf("tr", "tur", "turkish", "tr-tr")) return true
        val text = label?.lowercase().orEmpty()
        return text.contains("turk") || text.contains("türk")
    }
    private fun launchResolvedPlayer(playback: ResolvedPlayback, candidate: PlaybackCandidate) {
        if (resolvedFinished || isFinishing || isDestroyed) return
        if (animeMode && (scopedLifecycle?.live() != true || playback.transportPolicy?.live() != true)) return
        val session = currentValidResolvedSession() ?: return finishResolvedFailure(
            PlaybackFailureKind.SESSION_EXPIRED, R.string.archive_error_unavailable,
        )
        installEpisodeNavigationIfNeeded()
        val instance = ExoPlayer.Builder(this@ArchivePlayerActivity)
            .setMediaSourceFactory(DefaultMediaSourceFactory(createResolvedDataSourceFactory(playback)))
            .build()
        player = instance
        binding.archivePlayerTitle.text = session.title
        binding.archivePlayerView.player = instance
        trackControls.attach(instance, subtitleActions(null))
        val confirmation = resolvedConfirmation ?: PlaybackConfirmation().also { it.start() }
        resolvedConfirmation = confirmation
        val current = generation
        instance.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (player !== instance || current != generation || resolvedFinished) return
                if (playbackState == Player.STATE_ENDED && !confirmation.isConfirmed) {
                    handleResolvedAttemptFailure(PlaybackFailureKind.NO_POSITION_PROGRESS)
                    return
                }
                if (playbackState == Player.STATE_READY) {
                    binding.archivePlayerStatus.setText(R.string.archive_ready)
                    confirmation.onSample(instance.currentPosition, instance.isPlaying, playbackState)
                } else if (playbackState == Player.STATE_BUFFERING) {
                    binding.archivePlayerStatus.setText(R.string.archive_buffering)
                    binding.archivePlayerProgress.visibility = View.VISIBLE
                }
                updateChromeVisibility()
            }

            override fun onRenderedFirstFrame() {
                if (player !== instance || current != generation || resolvedFinished) return
                confirmation.onFirstFrame(instance.currentPosition)
                Log.i(TAG, "resolved state=FIRST_FRAME candidate=${candidate.candidateId} positionMs=${instance.currentPosition} isPlaying=${instance.isPlaying}")
                binding.archivePlayerStatus.setText(R.string.archive_playing)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (player !== instance || current != generation || resolvedFinished) return
                if (isPlaying) binding.archivePlayerStatus.setText(R.string.archive_playing)
                updateChromeVisibility()
            }

            override fun onPlayerError(error: PlaybackException) {
                if (player !== instance || current != generation || resolvedFinished) return
                val failure = resolvedFailureKind(error)
                if (failure == PlaybackFailureKind.ACCESS || failure == PlaybackFailureKind.FORMAT) {
                    finishResolvedFailure(failure, errorMessage(error))
                } else {
                    handleResolvedAttemptFailure(failure)
                }
            }
        })
        val item = MediaItem.Builder().setUri(playback.uri).setMimeType(playback.mimeType)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(session.title).build())
            .setSubtitleConfigurations(resolvedSubtitleConfigurations(playback))
            .build()
        instance.setMediaItem(item)
        if (animeMode && (scopedLifecycle?.live() != true || playback.transportPolicy?.live() != true)) {
            terminateScopedPlayback(session)
            return
        }
        if (!animeMode && resumePosition > 0) instance.seekTo(resumePosition)
        instance.playWhenReady = true
        instance.prepare()
        Log.i(TAG, "resolved state=STARTING candidate=${candidate.candidateId}")
        binding.archivePlayerProgress.visibility = View.VISIBLE
        binding.archivePlayerStatus.setText(R.string.archive_starting)
        updateChromeVisibility()
        resolvedMonitor?.cancel()
        resolvedMonitor = lifecycleScope.launch {
            while (isActive) {
                delay(250)
                if (player !== instance || current != generation || resolvedFinished) return@launch
                if (currentValidResolvedSession() == null) {
                    finishResolvedFailure(PlaybackFailureKind.SESSION_EXPIRED, R.string.archive_error_unavailable)
                    return@launch
                }
                confirmation.onSample(instance.currentPosition, instance.isPlaying, instance.playbackState)
                when {
                    confirmation.isConfirmed -> {
                        resolvedFinished = true
                        resolvedConfirmed = true
                        saveResolvedProgress(instance.currentPosition)
                        startResolvedProgressUpdates()
                        Log.i(TAG, "resolved state=PLAYBACK_CONFIRMED candidate=${candidate.candidateId} positionMs=${instance.currentPosition} isPlaying=${instance.isPlaying}")
                        binding.archivePlayerProgress.visibility = View.GONE
                        binding.archivePlayerStatus.setText(R.string.archive_playback_confirmed)
                        setResult(
                            RESULT_OK,
                            Intent().putExtra(RESULT_PLAYBACK_STATE, PlaybackState.PLAYBACK_CONFIRMED.name)
                                .putExtra(RESULT_PLAYBACK_CANDIDATE, candidate.candidateId),
                        )
                        updateChromeVisibility()
                        return@launch
                    }
                    confirmation.state == PlaybackState.PLAYBACK_FAILED -> {
                        handleResolvedAttemptFailure(confirmation.failure ?: PlaybackFailureKind.UNAVAILABLE)
                        return@launch
                    }
                }
            }
        }
    }

    private fun installEpisodeNavigationIfNeeded() {
        if (animeMode || resolvedSubject !is PlaybackSubject.SeriesEpisode) return
        val overlays = binding.archivePlayerOverlays
        if (overlays.findViewWithTag<View>(EPISODE_NAV_TAG) != null) return
        val row = LinearLayout(this).apply {
            tag = EPISODE_NAV_TAG
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER
            setBackgroundColor(android.graphics.Color.argb(210, 18, 18, 18))
        }
        fun navButton(label: String, action: String) = Button(this).apply {
            text = label
            isFocusable = true
            setTextColor(android.graphics.Color.WHITE)
            textSize = 12f
            minWidth = 0
            minHeight = 0
            setPadding(18, 0, 18, 0)
            setBackgroundResource(R.drawable.catalog_card_background)
            setOnClickListener {
                if (action == EPISODE_NAV_RESTART) {
                    player?.seekTo(0)
                    player?.play()
                    return@setOnClickListener
                }
                setResult(
                    RESULT_OK,
                    Intent().putExtra(RESULT_EPISODE_NAV, action),
                )
                finish()
            }
            row.addView(this)
        }
        navButton("Önceki Bölüm", EPISODE_NAV_PREVIOUS)
        navButton("Sonraki Bölüm", EPISODE_NAV_NEXT)
        navButton("Bölüm Listesi", EPISODE_NAV_LIST)
        navButton("Baştan", EPISODE_NAV_RESTART)
        overlays.addView(
            row,
            android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                (56 * resources.displayMetrics.density).toInt(),
                android.view.Gravity.TOP,
            ).apply { topMargin = (132 * resources.displayMetrics.density).toInt() },
        )
    }

    private fun startResolvedProgressUpdates() {
        if (animeMode || resolvedSubject !is PlaybackSubject.SeriesEpisode &&
            resolvedSubject !is PlaybackSubject.Movie) return
        resolvedProgressJob?.cancel()
        resolvedProgressJob = lifecycleScope.launch {
            while (isActive) {
                delay(5_000)
                val instance = player ?: return@launch
                if (!resolvedConfirmed) return@launch
                saveResolvedProgress(instance.currentPosition)
            }
        }
    }

    /**
     * This is the only resolved-progress write entry. It is unreachable before a real
     * PLAYBACK_CONFIRMED state and is a no-op for sessions without a typed subject.
     */
    private fun saveResolvedProgress(position: Long) {
        if (animeMode || !resolvedConfirmed) return
        val session = resolvedSession ?: return
        val safePosition = position.coerceAtLeast(0)
        when (val subject = resolvedSubject) {
            is PlaybackSubject.SeriesEpisode -> {
                val sink = episodeProgressSink ?: return
                lifecycleScope.launch(Dispatchers.IO) {
                    runCatching {
                        sink.saveEpisodeProgress(
                            subject.seriesId,
                            subject.seasonNumber,
                            subject.episodeNumber,
                            safePosition,
                            session.title,
                            session.posterUrl,
                        )
                    }
                }
            }
            is PlaybackSubject.Movie -> {
                val sink = movieProgressSink ?: return
                lifecycleScope.launch(Dispatchers.IO) {
                    runCatching { sink.saveMovieProgress(subject.tmdbId, safePosition, session.title, session.posterUrl) }
                }
            }
            null -> Unit
        }
    }

    private fun saveResolvedEpisodeProgress(position: Long) = saveResolvedProgress(position)

    private fun handleResolvedAttemptFailure(kind: PlaybackFailureKind) {
        if (resolvedFinished || isFinishing || isDestroyed) return
        Log.i(TAG, "resolved state=PLAYBACK_FAILED candidate=${resolvedCandidates.getOrNull(resolvedCandidateIndex)?.candidateId} reason=${kind.name}")
        if (kind == PlaybackFailureKind.ACCESS || kind == PlaybackFailureKind.FORMAT) {
            finishResolvedFailure(kind, if (kind == PlaybackFailureKind.ACCESS) R.string.archive_error_access else R.string.archive_error_format)
            return
        }
        resolvedMonitor?.cancel()
        resolvedMonitor = null
        resolvedAttemptJob?.cancel()
        resolvedAttemptJob = null
        closeScopedLifecycle()
        val previous = player
        player = null
        binding.archivePlayerView.player = null
        if (::trackControls.isInitialized) trackControls.attach(null)
        previous?.release()
        resolvedCandidateIndex++
        if (resolvedCandidateIndex >= resolvedCandidates.size) {
            finishResolvedFailure(PlaybackFailureKind.ALL_CANDIDATES_FAILED, R.string.archive_error_unavailable)
        } else {
            playResolvedCandidate()
        }
    }

    private fun finishResolvedFailure(kind: PlaybackFailureKind, message: Int) {
        if (resolvedFinished) return
        resolvedFinished = true
        Log.i(TAG, "resolved state=PLAYBACK_FAILED reason=${kind.name}")
        resolvedAttemptJob?.cancel()
        resolvedMonitor?.cancel()
        closeScopedLifecycle()
        if (::trackControls.isInitialized) trackControls.attach(null)
        val previous = player
        player = null
        binding.archivePlayerView.player = null
        previous?.release()
        failed = true
        playbackErrorMessage = message
        setResult(RESULT_CANCELED, Intent().putExtra(RESULT_PLAYBACK_FAILED, kind.name))
        showPlaybackError()
    }

    private fun resolvedFailureKind(error: PlaybackException): PlaybackFailureKind {
        val response = generateSequence(error.cause) { it.cause }.take(8)
            .filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
        if (response != null) {
            return when (response.responseCode) {
                401, 403 -> PlaybackFailureKind.ACCESS
                429 -> PlaybackFailureKind.RATE_LIMIT
                404, 410 -> PlaybackFailureKind.UNAVAILABLE
                else -> PlaybackFailureKind.NETWORK
            }
        }
        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> PlaybackFailureKind.TIMEOUT
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED -> PlaybackFailureKind.NETWORK
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> PlaybackFailureKind.UNAVAILABLE
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED -> PlaybackFailureKind.FORMAT
            else -> PlaybackFailureKind.NETWORK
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
            if (resolvedMode) {
                // Anime never reads or writes a saved position, including periodic/lifecycle callbacks.
                if (!animeMode) {
                    resumePosition = it.currentPosition.coerceAtLeast(0)
                    if (resolvedConfirmed) saveResolvedProgress(it.currentPosition)
                }
                return
            }
            // An unresolved or not-yet-ready player can report zero instead of the pending seek.
            if (!positionReady) return
            if (sourceRef != null && (sourceSeekPending || !canResumeSource(it))) return
            resumePosition = if (playbackEnded) 0 else ArchiveProgressStore.validPosition(it.currentPosition, it.duration)
            saveProgress(resumePosition)
        }
    }

    private fun restoreSourcePosition(instance: Player) {
        if (animeMode || !sourceSeekPending || !canResumeSource(instance)) return
        sourceSeekPending = false
        resumePosition = ArchiveProgressStore.validPosition(resumePosition, instance.duration)
        if (resumePosition > 0) instance.seekTo(resumePosition)
    }

    private fun saveProgress(position: Long) {
        if (animeMode) return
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
        closeScopedLifecycle()
        generation++
        request?.cancel()
        progressUpdates?.cancel()
        resolvedAttemptJob?.cancel()
        resolvedMonitor?.cancel()
        resolvedAttemptJob = null
        resolvedMonitor = null
        rememberPosition()
        resolvedProgressJob?.cancel()
        resolvedProgressJob = null
        val previous = player
        previous?.let { sessionTrackParameters = it.trackSelectionParameters }
        if (::trackControls.isInitialized) trackControls.attach(null)
        player = null
        binding.archivePlayerView.player = null
        if (animeMode) {
            previous?.pause()
            previous?.stop()
            previous?.clearVideoSurface()
        }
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
        if (progressLoaded && !animeMode) outState.putLong("position", resumePosition)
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
        if (resolvedMode && !isChangingConfigurations) {
            PlaybackSessionStore.remove(intent.getStringExtra(EXTRA_PLAYBACK_SESSION).orEmpty())
        }
        super.onDestroy()
    }

    companion object {
        private const val TAG = "BESWatchPlayback"
        private const val SEEK_STEP_MS = 10_000L
        private const val EPISODE_NAV_TAG = "episode-nav"
        internal const val RESULT_EPISODE_NAV = "com.beswatch.app.player.EPISODE_NAV"
        internal const val EPISODE_NAV_PREVIOUS = "previous"
        internal const val EPISODE_NAV_NEXT = "next"
        internal const val EPISODE_NAV_LIST = "list"
        internal const val EPISODE_NAV_RESTART = "restart"
        internal const val EXTRA_STREAM = "com.beswatch.app.player.STREAM"
        internal const val EXTRA_PLAYBACK_SESSION = "com.beswatch.app.player.PLAYBACK_SESSION"
        internal const val RESULT_PLAYBACK_STATE = "com.beswatch.app.player.PLAYBACK_STATE"
        internal const val RESULT_PLAYBACK_CANDIDATE = "com.beswatch.app.player.PLAYBACK_CANDIDATE"
        internal const val RESULT_PLAYBACK_FAILED = "com.beswatch.app.player.PLAYBACK_FAILED"
        private const val EXTRA_STREAM_TITLE = "com.beswatch.app.player.TITLE"
        private const val EXTRA_SOURCE_RESUME = "com.beswatch.app.player.SOURCE_RESUME"
        private const val EXTRA_SOURCE_REVISION = "com.beswatch.app.player.SOURCE_REVISION"
        private const val EXTRA_SOURCE_SUBTITLE = "com.beswatch.app.player.SOURCE_SUBTITLE"
        private const val TRACK_SELECTION = "com.beswatch.app.player.TRACK_SELECTION"
        private const val EXTRA_SUBTITLE_MOVIE = "com.beswatch.app.player.SUBTITLE_MOVIE"
        private const val HAD_EXTERNAL_SUBTITLE = "com.beswatch.app.player.HAD_EXTERNAL_SUBTITLE"

        internal fun validatedStream(intent: Intent): String? {
            if (!intent.hasExtra(EXTRA_STREAM) || intent.hasExtra(EXTRA_ARCHIVE_IDENTIFIER) || intent.hasExtra(EXTRA_START_OVER)) return null
            return SubmittedUrlHistoryStore.validUrl(intent.getStringExtra(EXTRA_STREAM).orEmpty())
        }

        fun streamIntent(context: Context, url: String, title: String): Intent? = SubmittedUrlHistoryStore.validUrl(url)?.let {
            Intent(context, ArchivePlayerActivity::class.java).putExtra(EXTRA_STREAM, it)
                .putExtra(EXTRA_STREAM_TITLE, streamTitle(title))
        }

        /** Only the opaque in-memory session id crosses the Activity boundary. */
        fun resolvedIntent(context: Context, sessionId: String, title: String): Intent =
            Intent(context, ArchivePlayerActivity::class.java)
                .putExtra(EXTRA_PLAYBACK_SESSION, sessionId)
                .putExtra(EXTRA_STREAM_TITLE, streamTitle(title))

        internal fun sourceStreamIntent(context: Context, source: HomeSource?, item: HomeSourceItem, url: String = item.playbackUrl.orEmpty()): Intent? {
            val target = streamIntent(context, url, item.title) ?: return null
            if (item.identity.provider == com.beswatch.app.data.catalog.ContentProvider.M3U) {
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

        internal const val EXTRA_START_OVER = "com.beswatch.app.archive.START_OVER"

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
