package com.beswatch.app.ui.stremio

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.TextUtils
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.Button
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.Chip
import com.beswatch.app.R
import com.beswatch.app.data.archive.ArchiveThumbnailLoader
import com.beswatch.app.data.archive.EpisodeArtworkPolicy
import com.beswatch.app.data.stremio.ProviderAuthorizationInvalidation
import com.beswatch.app.data.playback.PlaybackCandidate
import com.beswatch.app.data.stremio.AnimeCandidateDecision
import com.beswatch.app.data.stremio.AnimeCandidateFailure
import com.beswatch.app.data.stremio.AnimeEpisodeIdentity
import com.beswatch.app.data.stremio.StremioAddon
import com.beswatch.app.data.stremio.StremioAddonStore
import com.beswatch.app.data.stremio.StremioClient
import com.beswatch.app.data.stremio.StremioCatalogItem
import com.beswatch.app.data.stremio.AnimeSeriesGrouping
import com.beswatch.app.data.stremio.KitsuRelationClient
import com.beswatch.app.data.stremio.StremioMeta
import com.beswatch.app.data.stremio.StremioManifest
import com.beswatch.app.data.stremio.StremioMetaVideo
import com.beswatch.app.data.stremio.StremioPlaybackSupport
import com.beswatch.app.databinding.ActivityAnimeDetailsBinding
import com.beswatch.app.ui.tmdb.StremioSourcePickerDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

fun animeCatalogUri(
    base: String, type: String, id: String,
    catalogId: String? = null, catalogType: String? = null,
    appliedSearch: String? = null, appliedGenre: String? = null,
): Uri {
    fun part(value: String) = value.also {
        require(it.isNotBlank() && it.length <= 512 && !it.any(Char::isISOControl))
    }
    fun option(value: String) = value.also {
        require(it.length <= AnimeCatalogController.MAX_SEARCH_LENGTH && !it.any(Char::isISOControl))
    }
    require((catalogId == null) == (catalogType == null))
    return Uri.Builder().scheme("beswatch").authority("anime-catalog")
        .appendPath(part(base)).appendPath(part(type)).appendPath(part(id)).apply {
            catalogId?.let { appendQueryParameter("catalogId", part(it)) }
            catalogType?.let { appendQueryParameter("catalogType", part(it)) }
            appliedSearch?.let { if (it.isNotBlank()) appendQueryParameter("search", option(it)) }
            appliedGenre?.let { if (it.isNotBlank()) appendQueryParameter("genre", option(it)) }
        }.build()
}

open class AnimeDetailsActivity : AppCompatActivity() {
    private lateinit var binding: ActivityAnimeDetailsBinding
    private val client by lazy { createClient() }
    private val selection by lazy { createSelectionController() }
    private val thumbnailLoader by lazy { ArchiveThumbnailLoader() }
    private var request: Job? = null
    private var images: Job? = null
    private var metadataGeneration = 0
    private var selectionGeneration = 0
    private var source: AnimeSourceBinding? = null
    private var episodeArtwork: EpisodeArtworkPolicy? = null
    private var pending: Pending? = null
    private var picker: StremioSourcePickerDialog? = null
    private var lastSelected: StremioMetaVideo? = null
    private var launchCommitted = false
    private var members: List<StremioCatalogItem> = emptyList()
    private var selectedMember: StremioCatalogItem? = null
    private var summaryExpanded = false
    private var summaryOverflows = false
    private var summaryMeasurementPending = false
    private var summaryMeasurement: ViewTreeObserver.OnPreDrawListener? = null
    private var summaryGeneration = 0

    private class Pending(
        val token: Int,
        val video: StremioMetaVideo,
        var job: Job? = null,
        var identity: AnimeEpisodeIdentity? = null,
    )

    protected open fun createClient(): StremioClient = StremioClient()
    protected open fun installedAddons(): List<StremioAddon> = StremioAddonStore(this).read()
    protected open fun createSelectionController() = AnimeEpisodeSelectionController()
    protected open suspend fun fetchMemberMeta(
        addon: StremioAddon, manifest: StremioManifest, type: String, id: String,
    ): StremioMeta = client.fetchMeta(addon.url, manifest, type, id)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAnimeDetailsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        // Same compact hero as Series; on phones the synopsis moves below the poster/info pair.
        if (resources.configuration.screenWidthDp < 600) {
            binding.animeInfo.removeView(binding.animeSynopsis)
            binding.animeBody.addView(binding.animeSynopsis, 1)
            binding.animeMembersScroll.updateLayoutParams<LinearLayout.LayoutParams> {
                width = dp(112)
                marginEnd = dp(8)
            }
        }
        ViewCompat.setAccessibilityHeading(binding.animeDetailTitle, true)
        ViewCompat.setAccessibilityHeading(binding.animeEpisodesLabel, true)
        summaryExpanded = savedInstanceState?.getBoolean(SUMMARY_EXPANDED) == true
        binding.animeEpisodes.layoutManager = LinearLayoutManager(this)
        binding.animeEpisodes.itemAnimator = null
        binding.animeEpisodes.adapter = AnimeEpisodeAdapter(lifecycleScope, thumbnailLoader::loadEpisode).apply {
            onEpisodeClick(::selectEpisode)
            onEpisodeFocus(::episodeFocused)
        }
        binding.animeEpisodes.addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
            override fun onChildViewAttachedToWindow(view: View) = updateFocusLinks()
            override fun onChildViewDetachedFromWindow(view: View) = Unit
        })
        binding.animeBack.setOnClickListener { back() }
        binding.animeRetry.setOnClickListener { load() }
        binding.animeSummaryToggle.setOnClickListener {
            summaryExpanded = !summaryExpanded
            applySummary()
        }
        binding.animeSummaryToggle.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            updateFocusLinks()
        }
        members = readMembers()
        selectedMember = members.firstOrNull { it.id == savedInstanceState?.getString(MEMBER_SELECTED) }
            ?: members.firstOrNull()
        renderMembers()
        binding.animeBack.requestFocus()
        load()
    }

    private fun renderMembers() {
        binding.animeMembersScroll.visibility = if (members.size >= 2) View.VISIBLE else View.GONE
        binding.animeMembers.removeAllViews()
        members.forEach { member ->
            // Same native Button/selected-state drawable pattern as Series; no synthetic season number.
            val button = Button(this).apply {
                id = View.generateViewId()
                tag = member.id
                text = listOfNotNull(member.name, member.releaseInfo).joinToString(" · ")
                contentDescription = text
                minHeight = dp(36)
                minWidth = 0
                maxLines = 3
                ellipsize = TextUtils.TruncateAt.END
                setPaddingRelative(dp(9), dp(4), dp(9), dp(4))
                background = ContextCompat.getDrawable(this@AnimeDetailsActivity, R.drawable.beswatch_series_season)
                backgroundTintList = null
                stateListAnimator = null
                if (android.os.Build.VERSION.SDK_INT >= 26) defaultFocusHighlightEnabled = false
                setTextColor(ContextCompat.getColor(this@AnimeDetailsActivity, R.color.app_text_primary))
                isAllCaps = false
                isFocusable = true
                gravity = android.view.Gravity.START or android.view.Gravity.CENTER_VERTICAL
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                textSize = 13f
                isSelected = selectedMember == member
                setOnClickListener {
                    if (selectedMember == member || launchCommitted) return@setOnClickListener
                    selectedMember = member
                    summaryExpanded = false
                    for (i in 0 until binding.animeMembers.childCount) {
                        binding.animeMembers.getChildAt(i).isSelected = binding.animeMembers.getChildAt(i).tag == member.id
                    }
                    load()
                }
            }
            binding.animeMembers.addView(button, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = dp(6) })
        }
        updateFocusLinks()
    }

    private fun dp(value: Int) = (resources.displayMetrics.density * value).toInt()

    private fun selectedMemberControl(): View? = binding.animeMembers.children
        .firstOrNull { it.isSelected && binding.animeMembersScroll.isVisible }

    private fun summaryControlAvailable(): Boolean = binding.animeSummaryToggle.let {
        !summaryMeasurementPending && summaryOverflows && it.isVisible && it.width > 0 && it.height > 0
    }

    private fun headerControl(): View =
        if (summaryControlAvailable()) binding.animeSummaryToggle else binding.animeBack

    /** Native directional links, like Series; RecyclerView owns vertical episode traversal/recycling. */
    private fun updateFocusLinks() {
        val summaryAvailable = summaryControlAvailable()
        binding.animeSummaryToggle.isFocusableInTouchMode = false
        binding.animeSummaryToggle.isFocusable = summaryAvailable
        val header = headerControl()
        val buttons = binding.animeMembers.children.toList()
        val member = selectedMemberControl()
        val episodes = binding.animeEpisodes
        val hasEpisodes = episodes.isVisible && adapter().itemCount > 0
        val rows = episodes.children.filter { episodes.getChildAdapterPosition(it) != RecyclerView.NO_POSITION }.toList()
        val episode = rows.firstOrNull { it.hasFocus() } ?: rows.firstOrNull()
        val episodeId = if (hasEpisodes) episode?.id ?: episodes.id else View.NO_ID
        adapter().memberFocusId = member?.id ?: header.id
        adapter().headerFocusId = header.id
        for ((index, button) in buttons.withIndex()) {
            button.nextFocusUpId = buttons.getOrNull(index - 1)?.id ?: header.id
            button.nextFocusDownId = buttons.getOrNull(index + 1)?.id
                ?: if (binding.animeRetry.isVisible) binding.animeRetry.id else episodeId
            button.nextFocusRightId = episodeId
        }
        for (row in episodes.children) {
            row.nextFocusLeftId = adapter().memberFocusId
            val position = episodes.getChildAdapterPosition(row)
            row.nextFocusUpId = if (position == 0) header.id else View.NO_ID
        }
        val browserId = member?.id ?: episodeId
        binding.animeBack.nextFocusDownId = if (summaryAvailable)
            binding.animeSummaryToggle.id else if (browserId != View.NO_ID) browserId
            else if (binding.animeRetry.isVisible) binding.animeRetry.id else View.NO_ID
        binding.animeSummaryToggle.nextFocusUpId = binding.animeBack.id
        binding.animeSummaryToggle.nextFocusDownId =
            if (browserId != View.NO_ID) browserId else binding.animeBack.id
        binding.animeRetry.nextFocusUpId = member?.id ?: header.id
    }

    private fun applySummary() {
        binding.animeDescription.maxLines = if (summaryExpanded) Int.MAX_VALUE else 2
        binding.animeDescription.ellipsize = if (summaryExpanded) null else TextUtils.TruncateAt.END
        binding.animeSummaryToggle.setText(
            if (summaryExpanded) R.string.archive_summary_collapse else R.string.archive_summary_expand,
        )
        binding.animeSummaryToggle.isVisible = summaryOverflows
        updateFocusLinks()
    }

    private fun renderSummary(description: String?) {
        summaryGeneration++
        summaryMeasurement?.let {
            binding.animeDescription.viewTreeObserver.removeOnPreDrawListener(it)
        }
        summaryMeasurement = null
        binding.animeDescription.text = description.orEmpty()
        binding.animeDescription.isVisible = !description.isNullOrBlank()
        summaryOverflows = false
        summaryMeasurementPending = !description.isNullOrBlank()
        applySummary()
        if (summaryMeasurementPending) {
            val currentMetadata = metadataGeneration
            val currentSummary = summaryGeneration
            val observer = binding.animeDescription.viewTreeObserver
            val listener = object : ViewTreeObserver.OnPreDrawListener {
                private var measured = false

                private fun remove() {
                    if (observer.isAlive) observer.removeOnPreDrawListener(this)
                    if (summaryMeasurement === this) summaryMeasurement = null
                }

                override fun onPreDraw(): Boolean {
                    if (currentMetadata != metadataGeneration || currentSummary != summaryGeneration || isDestroyed) {
                        remove()
                        return true
                    }
                    val view = binding.animeDescription
                    val layout = view.layout
                    if (view.width <= 0 || layout == null || view.isLayoutRequested) return true
                    if (measured) {
                        val toggle = binding.animeSummaryToggle
                        if (toggle.isLayoutRequested || toggle.width <= 0 || toggle.height <= 0) return true
                        summaryMeasurementPending = false
                        updateFocusLinks()
                        remove()
                        return true
                    }
                    measured = true
                    // Same measured text/ellipsis contract as Series. Change GONE outside layout:
                    // doing it in the description's onLayout leaves the unmeasured sibling at 0x0.
                    val last = layout.lineCount - 1
                    summaryOverflows = layout.lineCount > 2 || last >= 0 && layout.getEllipsisCount(last) > 0
                    if (!summaryOverflows) summaryMeasurementPending = false
                    applySummary()
                    if (!summaryOverflows) remove()
                    // The newly visible sibling requested layout. Cancel this draw until that
                    // traversal has measured it; no sleeps, forced layout, retries or focus requests.
                    return !summaryOverflows
                }
            }
            summaryMeasurement = listener
            observer.addOnPreDrawListener(listener)
        }
    }

    private fun renderGenres(genres: List<String>) {
        binding.animeGenres.removeAllViews()
        genres.take(8).forEach { name ->
            binding.animeGenres.addView(Chip(this).apply {
                text = name
                isClickable = false
                isFocusable = false
                isCheckable = false
                setTextColor(ContextCompat.getColor(context, R.color.app_text_primary))
                chipBackgroundColor = android.content.res.ColorStateList.valueOf(
                    ContextCompat.getColor(context, R.color.app_surface),
                )
                chipStrokeColor = android.content.res.ColorStateList.valueOf(
                    ContextCompat.getColor(context, R.color.app_text_secondary),
                )
                chipStrokeWidth = resources.displayMetrics.density
                chipMinHeight = dp(21).toFloat()
                chipStartPadding = dp(6).toFloat()
                chipEndPadding = dp(6).toFloat()
                textStartPadding = 0f
                textEndPadding = 0f
                textSize = 11f
                setEnsureMinTouchTargetSize(false)
                chipCornerRadius = dp(12).toFloat()
            })
        }
        binding.animeGenres.isVisible = genres.isNotEmpty()
    }

    private fun load() {
        val target = target()?.let { original ->
            selectedMember?.let { original.copy(type = it.type, id = it.id) } ?: original
        }
        if (target == null) {
            failed()
            return
        }
        request?.cancel()
        images?.cancel()
        invalidateMetadata()
        val current = ++metadataGeneration
        if (members.isEmpty()) binding.animeBody.visibility = View.GONE
        binding.animePoster.setImageResource(R.drawable.catalog_movie_art)
        binding.animeBackdrop.visibility = View.GONE
        binding.animeProgress.visibility = View.VISIBLE
        binding.animeRetry.visibility = View.GONE
        binding.animeStatus.setText(R.string.anime_loading)
        binding.animeStatus.visibility = View.VISIBLE
        if (members.isNotEmpty()) {
            binding.animeBody.visibility = View.VISIBLE
            binding.animeDetailTitle.text = selectedMember?.name
            binding.animeMetadata.text = selectedMember?.releaseInfo.orEmpty()
            binding.animeMetadata.isVisible = !selectedMember?.releaseInfo.isNullOrBlank()
        }
        renderGenres(emptyList())
        renderSummary(null)
        binding.animeEpisodes.visibility = View.GONE
        binding.animeEpisodes.isFocusable = false
        binding.animeAvailability.visibility = View.GONE
        updateFocusLinks()
        request = lifecycleScope.launch {
            try {
                val addon = installedAddons().filter {
                    StremioAddonStore.normalizeBaseUrl(it.url) == target.namespace
                }.singleOrNull() ?: throw IllegalArgumentException("Provider missing")
                if (!addon.enabled || StremioAddonStore.normalizeBaseUrl(addon.url) != addon.url ||
                    addon.url != target.namespace) throw IllegalArgumentException("Provider invalid")
                val providerGeneration = ProviderAuthorizationInvalidation.generation(addon.url)
                val manifest = client.fetchManifest(addon.url)
                if (addon.id != manifest.id || installedAddons().filter {
                        StremioAddonStore.normalizeBaseUrl(it.url) == target.namespace
                    }.singleOrNull() != addon) throw IllegalArgumentException("Provider changed")
                val catalog = if (target.catalogId == null || target.catalogType == null) null else {
                    manifest.catalogs.filter { it.id == target.catalogId && it.type == target.catalogType }
                        .singleOrNull() ?: throw IllegalArgumentException("Catalog mismatch")
                }
                ensureActive()
                val meta = fetchMemberMeta(addon, manifest, target.type, target.id)
                ensureActive()
                if (current != metadataGeneration) return@launch
                val next = catalog?.let {
                    AnimeSourceBinding(
                        addon, target.namespace, manifest, it,
                        buildMap {
                            target.search?.takeIf { _ -> it.extra("search") != null }?.let { value -> put("search", value) }
                            target.genre?.takeIf { _ -> it.extra("genre") != null }?.let { value -> put("genre", value) }
                        }, meta,
                    )
                }
                // Binding originates ONLY in the admitted fetch path, never show(meta)/legacy UI.
                episodeArtwork = next?.let { bound ->
                    EpisodeArtworkPolicy.bind(
                        addon, manifest, bound.catalog, bound.values, meta, current, providerGeneration,
                    ) {
                        current == metadataGeneration && !isDestroyed &&
                            installedAddons().filter { it.url == addon.url }.singleOrNull() == addon
                    }
                }
                show(meta, next)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (current == metadataGeneration) failed()
            }
        }
    }

    private fun invalidateMetadata() {
        cancelPending()
        source = null
        episodeArtwork = null
        lastSelected = null
        if (::binding.isInitialized) {
            if (binding.animeEpisodes.hasFocus() || binding.animeSummaryToggle.hasFocus()) {
                (selectedMemberControl() ?: binding.animeBack).requestFocus()
            }
            adapter().clear()
            (binding.animeEpisodes.layoutManager as? LinearLayoutManager)?.scrollToPosition(0)
        }
    }

    private fun show(meta: StremioMeta, bound: AnimeSourceBinding?) {
        source = bound
        binding.animeProgress.visibility = View.GONE
        binding.animeRetry.visibility = View.GONE
        binding.animeStatus.visibility = View.GONE
        binding.animeBody.visibility = View.VISIBLE
        binding.animeDetailTitle.text = meta.name
        val information = buildList {
            meta.releaseInfo?.let(::add)
            meta.runtime?.let(::add)
            meta.imdbRating?.let { add(getString(R.string.anime_rating, it)) }
            // Display only; it does not reconstruct an opaque provider episode ID.
            meta.imdbId?.let { add(getString(R.string.anime_imdb_identity, it)) }
        }
        binding.animeMetadata.text = information.joinToString(" · ")
        binding.animeMetadata.isVisible = information.isNotEmpty()
        renderSummary(meta.description)
        renderGenres(meta.genres)
        binding.animeEpisodesLabel.visibility = View.VISIBLE
        binding.animeEpisodes.visibility = if (meta.videos.isEmpty()) View.GONE else View.VISIBLE
        binding.animeEpisodes.isFocusable = meta.videos.isNotEmpty()
        binding.animeAvailability.visibility = View.VISIBLE
        binding.animeAvailability.setText(
            if (meta.videos.isEmpty()) R.string.anime_member_empty else R.string.anime_episode_prompt,
        )
        adapter().submit(meta.videos, episodeArtwork.takeIf { bound != null })
        adapter().setImagesEnabled(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
        updateFocusLinks()
        // Rendering only: no discovery, implicit selection, session creation or player launch.
        val current = metadataGeneration
        images = lifecycleScope.launch {
            meta.poster?.let { url ->
                thumbnailLoader.loadUrl(url, sameOriginOnly = false)?.let { bitmap ->
                    if (current == metadataGeneration && !isDestroyed) binding.animePoster.setImageBitmap(bitmap)
                }
            }
            meta.background?.let { url ->
                thumbnailLoader.loadUrl(url, sameOriginOnly = false)?.let { bitmap ->
                    if (current == metadataGeneration && !isDestroyed) {
                        binding.animeBackdrop.setImageBitmap(bitmap)
                        binding.animeBackdrop.visibility = View.VISIBLE
                    }
                }
            }
        }
    }

    private fun selectEpisode(video: StremioMetaVideo) {
        val currentSource = source
        if (currentSource == null || currentSource.meta.videos.none { it === video }) {
            binding.animeAvailability.setText(R.string.anime_playback_unavailable)
            return
        }
        if (pending?.video === video) return
        if (isFinishing || isDestroyed || launchCommitted) return
        if (video.id.isNullOrBlank()) {
            binding.animeAvailability.setText(R.string.anime_playback_unavailable)
            return
        }
        cancelPending(showCancelled = false)
        lastSelected = video
        val token = ++selectionGeneration
        val operation = Pending(token, video)
        pending = operation
        binding.animeAvailability.setText(R.string.anime_episode_loading)
        operation.job = lifecycleScope.launch {
            try {
                val result = selection.selectEpisode(currentSource, video) ?: run {
                    if (active(operation)) {
                        cancelPending(); showFailure(AnimeCandidateFailure.UNAVAILABLE)
                    }
                    return@launch
                }
                if (!active(operation) || result.identity.rawVideoId != video.id) return@launch
                operation.identity = result.identity
                when (val decision = result.decision) {
                    is AnimeCandidateDecision.Unavailable -> {
                        cancelPending(); showFailure(decision.reason)
                    }
                    is AnimeCandidateDecision.Single -> launch(currentSource, operation, decision, result.identity, decision.candidate.candidateId)
                    is AnimeCandidateDecision.Multiple -> {
                        if (!validCandidates(decision.candidates, result.identity)) {
                            cancelPending(); showFailure(AnimeCandidateFailure.SECURITY)
                        } else showPicker(currentSource, operation, decision)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (active(operation)) {
                    cancelPending(); showFailure(AnimeCandidateFailure.UNAVAILABLE)
                }
            }
        }
    }

    private fun showPicker(currentSource: AnimeSourceBinding, operation: Pending, decision: AnimeCandidateDecision.Multiple) {
        if (!active(operation)) return
        val identity = operation.identity ?: return
        picker = StremioSourcePickerDialog(this, decision.candidates) { candidate ->
            // Only one exact input candidate ID can create the Anime session.
            launch(currentSource, operation, decision, identity, candidate.candidateId)
        }.apply {
            setOnCancelListener {
                if (active(operation)) cancelPending(showCancelled = true)
            }
            show()
        }
    }

    private fun launch(
        currentSource: AnimeSourceBinding, operation: Pending, decision: AnimeCandidateDecision,
        identity: AnimeEpisodeIdentity, candidateId: String,
    ) {
        val options = decision.candidates()
        if (!active(operation) || currentSource !== source || operation.identity != identity ||
            !validCandidates(options, identity) || options.count { it.candidateId == candidateId } != 1) return
        launchCommitted = true
        val handled = runCatching {
            StremioPlaybackSupport.launchAnime(
                this, decision, currentSource.meta.name, candidateId, startPositionMs = 0L,
            )
        }.getOrDefault(false)
        if (!handled) {
            launchCommitted = false
            cancelPending()
            showFailure(AnimeCandidateFailure.UNAVAILABLE)
        }
    }

    private fun AnimeCandidateDecision.candidates(): List<PlaybackCandidate> = when (this) {
        is AnimeCandidateDecision.Single -> listOf(candidate)
        is AnimeCandidateDecision.Multiple -> candidates
        is AnimeCandidateDecision.Unavailable -> emptyList()
    }

    private fun validCandidates(values: List<PlaybackCandidate>, identity: AnimeEpisodeIdentity): Boolean =
        values.size in 1..3 && values.map { it.candidateId }.distinct().size == values.size && values.all {
            it.anime?.identity == identity && it.subject == null &&
                it.kind == com.beswatch.app.data.playback.PlaybackSessionKind.ANIME &&
                it.resolverId == com.beswatch.app.data.playback.PlaybackSessionValidator.ANIME_RESOLVER_ID
        }

    private fun episodeFocused(video: StremioMetaVideo) {
        if (pending != null && pending?.video !== video && !launchCommitted) {
            cancelPending(showCancelled = true)
        }
        lastSelected = video
        updateFocusLinks()
    }

    private fun active(operation: Pending) = pending === operation && selectionGeneration == operation.token &&
        source?.meta?.videos?.any { it === operation.video } == true && !isFinishing && !isDestroyed &&
        !launchCommitted && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)

    private fun cancelPending(showCancelled: Boolean = false) {
        val awaiting = pending != null || picker != null
        selectionGeneration++
        pending?.job?.cancel()
        pending = null
        picker?.setOnCancelListener(null)
        picker?.dismiss()
        picker = null
        if (showCancelled && awaiting && ::binding.isInitialized) {
            binding.animeAvailability.setText(R.string.anime_selection_canceled)
            restoreFocus()
        }
    }

    private fun showFailure(reason: AnimeCandidateFailure) {
        if (isFinishing || isDestroyed || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        binding.animeAvailability.setText(when (reason) {
            AnimeCandidateFailure.OWNER_REQUIRED -> R.string.anime_owner_required
            AnimeCandidateFailure.TIMEOUT -> R.string.anime_playback_timeout
            else -> R.string.anime_playback_unavailable
        })
        restoreFocus()
    }

    private fun restoreFocus() {
        val selected = lastSelected ?: return
        binding.animeEpisodes.post {
            val position = source?.meta?.videos?.indexOfFirst { it === selected } ?: return@post
            if (position < 0) return@post
            binding.animeEpisodes.findViewHolderForAdapterPosition(position)?.itemView?.requestFocus()
        }
    }

    private fun back() {
        cancelPending()
        finish()
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() = back()

    override fun onStart() {
        super.onStart()
        adapter().setImagesEnabled(true)
        if (launchCommitted) {
            launchCommitted = false
            cancelPending()
            restoreFocus()
        } else if (pending == null && picker == null && source != null &&
            binding.animeAvailability.text.toString() == getString(R.string.anime_episode_loading)) {
            binding.animeAvailability.setText(R.string.anime_episode_prompt)
            restoreFocus()
        }
    }

    override fun onStop() {
        adapter().setImagesEnabled(false)
        // A committed startActivity transition does not cancel its own explicit launch.
        if (!launchCommitted && ::binding.isInitialized) cancelPending()
        super.onStop()
    }

    override fun onDestroy() {
        metadataGeneration++
        summaryGeneration++
        summaryMeasurement?.let {
            val observer = binding.animeDescription.viewTreeObserver
            if (observer.isAlive) observer.removeOnPreDrawListener(it)
        }
        summaryMeasurement = null
        cancelPending()
        request?.cancel()
        images?.cancel()
        adapter().clear()
        episodeArtwork = null
        source = null
        lastSelected = null
        super.onDestroy()
    }

    private fun failed() {
        source = null
        binding.animeProgress.visibility = View.GONE
        binding.animeBody.visibility = if (members.isEmpty()) View.GONE else View.VISIBLE
        binding.animeRetry.visibility = View.VISIBLE
        binding.animeStatus.visibility = View.VISIBLE
        binding.animeStatus.setText(R.string.anime_error)
        updateFocusLinks()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(MEMBER_SELECTED, selectedMember?.id)
        outState.putBoolean(SUMMARY_EXPANDED, summaryExpanded)
        super.onSaveInstanceState(outState)
    }

    private fun readMembers(): List<StremioCatalogItem> {
        val original = target() ?: return emptyList()
        val ids = intent.getStringArrayListExtra(MEMBER_IDS) ?: return emptyList()
        val types = intent.getStringArrayListExtra(MEMBER_TYPES) ?: return emptyList()
        val names = intent.getStringArrayListExtra(MEMBER_NAMES) ?: return emptyList()
        val releases = intent.getStringArrayListExtra(MEMBER_RELEASES) ?: return emptyList()
        if (ids.size !in 2..AnimeSeriesGrouping.MAX_MEMBERS || ids.distinct().size != ids.size ||
            types.size != ids.size || names.size != ids.size || releases.size != ids.size ||
            ids.any { !KitsuRelationClient.isKitsuId(it) } ||
            types.any { it !in setOf("anime", "series") } ||
            names.any { !validPart(it) } || releases.any { it.length > 512 || it.any(Char::isISOControl) } ||
            ids.indices.none { ids[it] == original.id && types[it] == original.type }) return emptyList()
        return ids.indices.map { StremioCatalogItem(ids[it], types[it], names[it], releases[it].ifBlank { null }) }
    }

    private fun adapter() = binding.animeEpisodes.adapter as AnimeEpisodeAdapter

    private fun target(): Target? {
        val uri = intent.data ?: return null
        if (uri.scheme != "beswatch" || uri.host != "anime-catalog") return null
        val parts = uri.pathSegments
        if (parts.size != 3 || parts.any { it.isBlank() || it.length > 512 || it.any(Char::isISOControl) }) return null
        val namespace = StremioAddonStore.normalizeBaseUrl(parts[0]) ?: return null
        val id = uri.getQueryParameter("catalogId")
        val type = uri.getQueryParameter("catalogType")
        if ((id == null) != (type == null) || id != null && !validPart(id) ||
            type != null && !validPart(type)) return null
        val search = uri.getQueryParameter("search")
        val genre = uri.getQueryParameter("genre")
        if (!validOption(search) || !validOption(genre)) return null
        return Target(namespace, parts[1], parts[2], id, type, search, genre)
    }

    private fun validPart(value: String) = value.isNotBlank() && value.length <= 512 && !value.any(Char::isISOControl)
    private fun validOption(value: String?) = value == null ||
        value.length <= AnimeCatalogController.MAX_SEARCH_LENGTH && !value.any(Char::isISOControl)

    private data class Target(
        val namespace: String, val type: String, val id: String,
        val catalogId: String?, val catalogType: String?, val search: String?, val genre: String?,
    )

    companion object {
        private const val MEMBER_IDS = "anime.members.ids"
        private const val MEMBER_TYPES = "anime.members.types"
        private const val MEMBER_NAMES = "anime.members.names"
        private const val MEMBER_RELEASES = "anime.members.releases"
        private const val MEMBER_SELECTED = "anime.member.selected"
        private const val SUMMARY_EXPANDED = "anime.summary.expanded"
        fun intent(
            context: Context, base: String, type: String, id: String,
            catalogId: String? = null, catalogType: String? = null,
            appliedSearch: String? = null, appliedGenre: String? = null,
            members: List<StremioCatalogItem> = emptyList(),
        ): Intent = Intent(context, AnimeDetailsActivity::class.java).setData(
            animeCatalogUri(base, type, id, catalogId, catalogType, appliedSearch, appliedGenre),
        ).apply {
            if (members.size in 2..AnimeSeriesGrouping.MAX_MEMBERS) {
                putStringArrayListExtra(MEMBER_IDS, ArrayList(members.map { it.id }))
                putStringArrayListExtra(MEMBER_TYPES, ArrayList(members.map { it.type }))
                putStringArrayListExtra(MEMBER_NAMES, ArrayList(members.map { it.name }))
                putStringArrayListExtra(MEMBER_RELEASES, ArrayList(members.map { it.releaseInfo.orEmpty() }))
            }
        }
    }
}
