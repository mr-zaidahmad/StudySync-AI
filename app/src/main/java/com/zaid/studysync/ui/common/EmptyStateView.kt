package com.zaid.studysync.ui.common

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.zaid.studysync.R

class EmptyStateView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    private val progressEmptyState: ProgressBar
    private val frameEmptyIconTile: FrameLayout
    private val ivEmptyIcon: ImageView
    private val tvEmptyTitle: TextView
    private val tvEmptyMessage: TextView
    private val btnEmptyAction: MaterialButton

    init {
        LayoutInflater.from(context).inflate(R.layout.view_empty_state, this, true)
        progressEmptyState = findViewById(R.id.progressEmptyState)
        frameEmptyIconTile = findViewById(R.id.frameEmptyIconTile)
        ivEmptyIcon = findViewById(R.id.ivEmptyIcon)
        tvEmptyTitle = findViewById(R.id.tvEmptyTitle)
        tvEmptyMessage = findViewById(R.id.tvEmptyMessage)
        btnEmptyAction = findViewById(R.id.btnEmptyAction)
    }

    fun showLoading(message: String = "Loading...") {
        visibility = View.VISIBLE
        progressEmptyState.visibility = View.VISIBLE
        frameEmptyIconTile.visibility = View.GONE
        tvEmptyTitle.visibility = View.GONE
        tvEmptyMessage.visibility = View.VISIBLE
        tvEmptyMessage.text = message
        btnEmptyAction.visibility = View.GONE
    }

    fun showEmpty(
        @DrawableRes iconResId: Int,
        title: String,
        message: String,
        actionText: String? = null,
        @DrawableRes tileBgResId: Int = R.drawable.bg_icon_tile_indigo,
        onActionClick: (() -> Unit)? = null
    ) {
        visibility = View.VISIBLE
        progressEmptyState.visibility = View.GONE
        frameEmptyIconTile.visibility = View.VISIBLE
        frameEmptyIconTile.setBackgroundResource(tileBgResId)
        ivEmptyIcon.setImageResource(iconResId)

        tvEmptyTitle.visibility = View.VISIBLE
        tvEmptyTitle.text = title
        tvEmptyMessage.visibility = View.VISIBLE
        tvEmptyMessage.text = message

        if (!actionText.isNullOrBlank() && onActionClick != null) {
            btnEmptyAction.visibility = View.VISIBLE
            btnEmptyAction.text = actionText
            btnEmptyAction.setOnClickListener { onActionClick() }
        } else {
            btnEmptyAction.visibility = View.GONE
            btnEmptyAction.setOnClickListener(null)
        }
    }

    fun showError(
        message: String,
        title: String = "Something went wrong",
        retryText: String = "Retry",
        onRetryClick: (() -> Unit)? = null
    ) {
        visibility = View.VISIBLE
        progressEmptyState.visibility = View.GONE
        frameEmptyIconTile.visibility = View.VISIBLE
        frameEmptyIconTile.setBackgroundResource(R.drawable.bg_icon_tile_danger)
        ivEmptyIcon.setImageResource(R.drawable.ic_info)

        tvEmptyTitle.visibility = View.VISIBLE
        tvEmptyTitle.text = title
        tvEmptyMessage.visibility = View.VISIBLE
        tvEmptyMessage.text = message

        if (onRetryClick != null) {
            btnEmptyAction.visibility = View.VISIBLE
            btnEmptyAction.text = retryText
            btnEmptyAction.setOnClickListener { onRetryClick() }
        } else {
            btnEmptyAction.visibility = View.GONE
            btnEmptyAction.setOnClickListener(null)
        }
    }

    fun setDarkSurfaceStyle() {
        tvEmptyTitle.setTextColor(ContextCompat.getColor(context, R.color.dark_text_primary))
        tvEmptyMessage.setTextColor(ContextCompat.getColor(context, R.color.dark_text_secondary))
        frameEmptyIconTile.setBackgroundResource(R.drawable.bg_dark_toolbar_item)
    }

    fun hide() {
        visibility = View.GONE
    }
}
