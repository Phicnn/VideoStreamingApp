package com.beswatch.app.ui.archive

import android.graphics.Bitmap
import android.widget.ImageView
import androidx.recyclerview.widget.RecyclerView
import com.beswatch.app.R
import com.beswatch.app.data.archive.ArchiveSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Image ownership follows the bound holder, independently of its focus/click targets. */
internal class ArchiveCardImages<H : RecyclerView.ViewHolder>(
    private val scope: CoroutineScope,
    private val load: suspend (String) -> Bitmap?,
    private val validKey: (String) -> Boolean = ArchiveSource::validIdentifier,
    private val placeholder: Int = R.drawable.catalog_movie_art,
    private val image: (H) -> ImageView
) {
    private class State(var identifier: String?, var job: Job? = null)
    private val states = mutableMapOf<H, State>()
    private val attached = mutableSetOf<H>()
    private var enabled = false

    fun bind(holder: H, identifier: String?) {
        states[holder]?.job?.cancel()
        states[holder] = State(identifier)
        image(holder).setImageResource(placeholder)
        if (holder in attached) start(holder)
    }

    fun setEnabled(value: Boolean) {
        if (enabled == value) return
        enabled = value
        attached.forEach { holder ->
            states[holder]?.job?.cancel()
            if (enabled) start(holder)
        }
    }

    private fun start(holder: H) {
        if (!enabled) return
        val state = states[holder] ?: return
        val key = state.identifier?.takeIf(validKey) ?: return
        state.job?.cancel()
        state.job = scope.launch {
            val bitmap = load(key)
            if (isActive && enabled && holder in attached && states[holder] === state && bitmap != null) {
                image(holder).setImageBitmap(bitmap)
            }
        }
    }

    fun attach(holder: H) { attached.add(holder); start(holder) }

    fun detach(holder: H) {
        attached.remove(holder)
        states[holder]?.job?.cancel()
    }

    fun recycle(holder: H) {
        detach(holder)
        states.remove(holder)
        image(holder).setImageResource(placeholder)
    }

    fun clear() {
        setEnabled(false)
        states.values.forEach { it.job?.cancel() }
        attached.clear()
        states.clear()
    }
}
