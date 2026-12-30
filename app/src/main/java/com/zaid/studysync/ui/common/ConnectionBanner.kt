package com.zaid.studysync.ui.common

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import com.zaid.studysync.R

class ConnectionBanner @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    enum class State {
        HIDDEN,
        SYNCING,
        RECONNECTING,
        LOST
    }

    private val cardContainer: LinearLayout
    private val frameBannerIcon: FrameLayout
    private val ivBannerIcon: ImageView
    private val tvBannerTitle: TextView
    private val tvBannerSubtitle: TextView
    private val btnRetryConnection: MaterialButton

    private var onRetryListener: (() -> Unit)? = null

    init {
        LayoutInflater.from(context).inflate(R.layout.view_connection_banner, this, true)
        cardContainer = findViewById(R.id.cardConnectionBanner)
        frameBannerIcon = findViewById(R.id.frameBannerIcon)
        ivBannerIcon = findViewById(R.id.ivBannerIcon)
        tvBannerTitle = findViewById(R.id.tvBannerTitle)
        tvBannerSubtitle = findViewById(R.id.tvBannerSubtitle)
        btnRetryConnection = findViewById(R.id.btnRetryConnection)

        btnRetryConnection.setOnClickListener {
            onRetryListener?.invoke()
        }
    }

    fun setOnRetryClickListener(listener: () -> Unit) {
        onRetryListener = listener
    }

    fun setState(state: State) {
        when (state) {
            State.HIDDEN -> {
                visibility = View.GONE
            }
            State.SYNCING -> {
                visibility = View.VISIBLE
                cardContainer.setBackgroundResource(R.drawable.bg_conn_banner_normal)
                frameBannerIcon.setBackgroundResource(R.drawable.bg_conn_tile_sync)
                ivBannerIcon.setImageResource(R.drawable.ic_sync)
                tvBannerTitle.text = "Syncing Session"
                tvBannerSubtitle.text = "Aligning video with others..."
                btnRetryConnection.visibility = View.GONE
            }
            State.RECONNECTING -> {
                visibility = View.VISIBLE
                cardContainer.setBackgroundResource(R.drawable.bg_conn_banner_normal)
                frameBannerIcon.setBackgroundResource(R.drawable.bg_conn_tile_warn)
                ivBannerIcon.setImageResource(R.drawable.ic_signal)
                tvBannerTitle.text = "Reconnecting..."
                tvBannerSubtitle.text = "Unstable internet connection"
                btnRetryConnection.visibility = View.GONE
            }
            State.LOST -> {
                visibility = View.VISIBLE
                cardContainer.setBackgroundResource(R.drawable.bg_conn_banner_lost)
                frameBannerIcon.setBackgroundResource(R.drawable.bg_conn_tile_lost)
                ivBannerIcon.setImageResource(R.drawable.ic_plug_off)
                tvBannerTitle.text = "Connection Lost"
                tvBannerSubtitle.text = "Please check your network"
                btnRetryConnection.visibility = View.VISIBLE
            }
        }
    }
}
