package com.beswatch.app.ui.tmdb

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.beswatch.app.R
import com.beswatch.app.data.web.FilmSource
import kotlin.math.min

/**
 * TV-only source selection surface. Discovery produces candidates, not a verified playback result:
 * the primary action opens the existing player with the selected stored source.
 */
class TvSourcePickerDialog(
    context: Context,
    private val movieTitle: String,
    private val movieYear: String,
    private val sources: List<FilmSource>,
    private val onWatch: (FilmSource) -> Unit,
    private val onRetry: () -> Unit,
    private val onDismissAction: () -> Unit,
    private val emptyMessage: String? = null,
) : Dialog(context) {
    private val density = context.resources.displayMetrics.density
    private var selectedIndex = 0

    private fun dp(value: Int): Int = (value * density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        setCanceledOnTouchOutside(false)

        val width = min(dp(620), context.resources.displayMetrics.widthPixels - dp(48))
        val root = android.widget.FrameLayout(context)
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(20), dp(24), dp(18))
            background = ContextCompat.getDrawable(context, R.drawable.ui071_tv_dialog_background)
            elevation = dp(16).toFloat()
        }
        root.addView(
            card,
            android.widget.FrameLayout.LayoutParams(
                width,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_HORIZONTAL,
            ),
        )
        setContentView(root)
        window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.CENTER)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(0.72f)
        }

        val close = Button(context).apply {
            text = "×"
            contentDescription = context.getString(R.string.ui071_source_close_description)
            textSize = 20f
            setTextColor(ContextCompat.getColor(context, R.color.app_text_primary))
            background = ContextCompat.getDrawable(context, R.drawable.ui071_tv_control)
            isFocusable = true
            isFocusableInTouchMode = true
            minWidth = 0
            minHeight = 0
            setPadding(0, 0, 0, 0)
            id = View.generateViewId()
            setOnClickListener { dismiss() }
        }

        val eyebrow = TextView(context).apply {
            text = context.getString(R.string.ui071_source_eyebrow)
            setTextColor(ContextCompat.getColor(context, R.color.app_primary))
            textSize = 11f
            letterSpacing = 0.08f
        }
        val title = TextView(context).apply {
            text = context.getString(
                if (sources.isEmpty()) R.string.ui071_source_empty_title
                else R.string.ui071_source_title,
            )
            setTextColor(ContextCompat.getColor(context, R.color.app_text_primary))
            textSize = 22f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val countText = context.getString(R.string.ui071_source_count, sources.size)
        val subtitle = TextView(context).apply {
            text = when {
                sources.isEmpty() && movieYear.isBlank() ->
                    context.getString(R.string.ui071_source_subtitle_empty_no_year, movieTitle)
                sources.isEmpty() ->
                    context.getString(R.string.ui071_source_subtitle_empty, movieTitle, movieYear)
                movieYear.isBlank() ->
                    context.getString(R.string.ui071_source_subtitle_no_year, movieTitle, countText)
                else ->
                    context.getString(
                        R.string.ui071_source_subtitle,
                        movieTitle,
                        movieYear,
                        countText,
                    )
            }
            setTextColor(ContextCompat.getColor(context, R.color.app_text_secondary))
            textSize = 14f
        }
        val titleColumn = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(eyebrow)
            addView(title, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(4) })
            addView(subtitle, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(4) })
        }
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
            addView(titleColumn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(close, LinearLayout.LayoutParams(dp(40), dp(40)).apply {
                marginStart = dp(12)
            })
        }
        card.addView(header)

        if (sources.isNotEmpty()) {
            card.addView(TextView(context).apply {
                text = context.getString(R.string.ui071_source_found)
                setTextColor(ContextCompat.getColor(context, R.color.ui071_source_found))
                textSize = 13f
                background = ContextCompat.getDrawable(context, R.drawable.ui071_tv_found_banner)
                setPadding(dp(12), dp(9), dp(12), dp(9))
            }, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(14) })
        }

        val cards = mutableListOf<LinearLayout>()
        val primary: Button?
        val retry: Button
        if (sources.isNotEmpty()) {
            val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            val sorted = sources
            sorted.forEachIndexed { index, source ->
                val sourceCard = sourceCard(source) {
                    select(index, cards)
                }
                sourceCard.id = View.generateViewId()
                sourceCard.isSelected = index == 0
                cards += sourceCard
                list.addView(sourceCard, LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { bottomMargin = dp(8) })
            }
            val scroll = ScrollView(context).apply {
                isFillViewport = false
                addView(list, ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ))
            }
            card.addView(scroll, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                min(dp(250), (cards.size * dp(78)) + dp(4)),
            ).apply { topMargin = dp(10) })

            primary = actionButton(
                context.getString(R.string.ui071_source_watch),
                R.drawable.ui071_tv_primary,
                true,
            ) {
                val selected = sources.getOrNull(selectedIndex) ?: return@actionButton
                dismiss()
                onWatch(selected)
            }.also { it.id = View.generateViewId() }
            retry = actionButton(
                context.getString(R.string.ui071_source_retry),
                R.drawable.ui071_tv_control,
                false,
            ) {
                dismiss()
                onRetry()
            }.also { it.id = View.generateViewId() }
            val buttons = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(primary, LinearLayout.LayoutParams(0, dp(52), 1f))
                addView(retry, LinearLayout.LayoutParams(dp(178), dp(52)).apply {
                    marginStart = dp(10)
                })
            }
            card.addView(buttons, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(12) })
        } else {
            primary = null
            retry = actionButton(
                context.getString(R.string.ui071_source_retry),
                R.drawable.ui071_tv_primary,
                true,
            ) {
                dismiss()
                onRetry()
            }.also { it.id = View.generateViewId() }
            val closeBottom = actionButton(
                context.getString(R.string.ui071_source_close),
                R.drawable.ui071_tv_control,
                false,
            ) { dismiss() }.also { it.id = View.generateViewId() }
            card.addView(
                TextView(context).apply {
                    text = emptyMessage ?: context.getString(R.string.ui071_source_empty_message)
                    setTextColor(ContextCompat.getColor(context, R.color.app_text_primary))
                    textSize = 16f
                },
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = dp(18) },
            )
            card.addView(
                TextView(context).apply {
                    text = context.getString(R.string.ui071_source_empty_hint)
                    setTextColor(ContextCompat.getColor(context, R.color.app_text_secondary))
                    textSize = 13f
                },
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = dp(4) },
            )
            val buttons = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(retry, LinearLayout.LayoutParams(0, dp(52), 1f))
                addView(closeBottom, LinearLayout.LayoutParams(dp(160), dp(52)).apply {
                    marginStart = dp(10)
                })
            }
            card.addView(buttons, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(18) })
        }

        if (sources.isNotEmpty()) {
            card.addView(
                TextView(context).apply {
                    text = context.getString(R.string.ui071_source_footnote)
                    setTextColor(ContextCompat.getColor(context, R.color.app_text_secondary))
                    textSize = 12f
                },
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = dp(10) },
            )

            val first = cards.firstOrNull()
            if (first != null) {
                close.nextFocusDownId = first.id
                first.nextFocusUpId = close.id
                first.nextFocusDownId = primary?.id ?: retry.id
                primary?.nextFocusUpId = first.id
                primary?.nextFocusRightId = retry.id
                retry.nextFocusLeftId = primary?.id ?: first.id
                retry.nextFocusUpId = first.id
                cards.forEachIndexed { index, cardView ->
                    cardView.nextFocusDownId = if (index == cards.lastIndex) {
                        primary?.id ?: retry.id
                    } else {
                        cards[index + 1].id
                    }
                    cardView.nextFocusUpId = if (index == 0) close.id else cards[index - 1].id
                    val downTarget = if (index == cards.lastIndex) {
                        primary ?: retry
                    } else {
                        cards[index + 1]
                    }
                    cardView.setOnKeyListener { _, keyCode, event ->
                        if (event.action != android.view.KeyEvent.ACTION_DOWN) {
                            false
                        } else {
                            when (keyCode) {
                                android.view.KeyEvent.KEYCODE_DPAD_DOWN -> {
                                    downTarget.requestFocus()
                                    true
                                }
                                android.view.KeyEvent.KEYCODE_DPAD_LEFT,
                                android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                    primary?.requestFocus()
                                    true
                                }
                                else -> false
                            }
                        }
                    }
                }
                primary?.nextFocusLeftId = first.id
            }
            val initialFocus: View = if (sources.size == 1) {
                primary ?: retry
            } else {
                cards.firstOrNull() ?: retry
            }
            setOnShowListener { initialFocus.requestFocus() }
        } else {
            setOnShowListener { retry.requestFocus() }
        }
    }

    private fun select(index: Int, cards: List<LinearLayout>) {
        selectedIndex = index
        cards.forEachIndexed { i, view -> view.isSelected = i == index }
    }

    private fun sourceCard(source: FilmSource, onSelected: () -> Unit): LinearLayout {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isFocusable = true
            isFocusableInTouchMode = true
            isClickable = true
            background = ContextCompat.getDrawable(context, R.drawable.ui071_tv_source_card)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        val badge = TextView(context).apply {
            text = if (source.providerId.isNotBlank()) {
                context.getString(R.string.ui071_source_type_web)
            } else {
                context.getString(R.string.ui071_source_type_other)
            }
            gravity = Gravity.CENTER
            setTextColor(ContextCompat.getColor(context, R.color.ui071_source_badge_text))
            textSize = 11f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(ContextCompat.getColor(context, R.color.ui071_source_badge))
                cornerRadius = dp(7).toFloat()
            }
            isFocusable = false
        }
        card.addView(badge, LinearLayout.LayoutParams(dp(56), dp(38)).apply {
            marginEnd = dp(12)
        })
        val text = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(context).apply {
                text = source.providerName
                setTextColor(ContextCompat.getColor(context, R.color.app_text_primary))
                textSize = 16f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            })
            addView(TextView(context).apply {
                text = shortAddress(source.pageUrl)
                setTextColor(ContextCompat.getColor(context, R.color.app_text_secondary))
                textSize = 12f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            }, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(1) })
            addView(TextView(context).apply {
                text = context.getString(
                    if (source.playbackUserConfirmed) R.string.ui071_source_used_before
                    else R.string.ui071_source_not_tried,
                )
                setTextColor(
                    ContextCompat.getColor(
                        context,
                        if (source.playbackUserConfirmed) R.color.ui071_source_found
                        else R.color.app_text_secondary,
                    ),
                )
                textSize = 12f
            }, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(2) })
        }
        card.addView(text, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        card.contentDescription = "${source.providerName}, ${shortAddress(source.pageUrl)}"
        card.setOnClickListener { onSelected() }
        card.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) onSelected()
        }
        return card
    }

    private fun actionButton(
        label: String,
        backgroundRes: Int,
        primary: Boolean,
        action: () -> Unit,
    ): Button = Button(context).apply {
        text = label
        contentDescription = label
        isAllCaps = false
        textSize = if (primary) 15f else 13f
        setTypeface(typeface, if (primary) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
        setTextColor(Color.WHITE)
        background = ContextCompat.getDrawable(context, backgroundRes)
        isFocusable = true
        isFocusableInTouchMode = true
        minWidth = 0
        minHeight = 0
        setPadding(dp(12), 0, dp(12), 0)
        setOnClickListener { action() }
    }

    private fun shortAddress(pageUrl: String): String {
        val uri = runCatching { Uri.parse(pageUrl) }.getOrNull() ?: return pageUrl
        val host = uri.host.orEmpty()
        val path = uri.path.orEmpty().trimEnd('/')
        val result = "$host$path"
        return result.ifBlank { pageUrl }
    }

    override fun dismiss() {
        super.dismiss()
        onDismissAction()
    }
}
