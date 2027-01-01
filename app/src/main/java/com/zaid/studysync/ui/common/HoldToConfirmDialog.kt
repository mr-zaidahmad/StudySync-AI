package com.zaid.studysync.ui.common

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.animation.LinearInterpolator
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.zaid.studysync.R
import com.zaid.studysync.utils.AnimationUtils

/**
 * #2 Hold to delete: destructive confirmation dialog requiring an ~800ms press-and-hold
 * with a smooth horizontal progress fill and HapticFeedbackConstants.CONFIRM on completion.
 * Releasing early smoothly cancels and rewinds the progress fill.
 */
object HoldToConfirmDialog {

    private const val HOLD_DURATION_MS = 800L

    fun show(
        context: Context,
        title: String,
        message: String,
        holdLabel: String = "Hold to Delete",
        @DrawableRes iconResId: Int = R.drawable.ic_trash,
        onConfirmed: () -> Unit
    ) {
        val view = LayoutInflater.from(context)
            .inflate(R.layout.dialog_hold_to_confirm, null, false)

        val ivIcon = view.findViewById<ImageView>(R.id.ivHoldConfirmIcon)
        val tvTitle = view.findViewById<TextView>(R.id.tvHoldConfirmTitle)
        val tvMessage = view.findViewById<TextView>(R.id.tvHoldConfirmMessage)
        val btnHoldTrack = view.findViewById<View>(R.id.btnHoldConfirmTrack)
        val viewFill = view.findViewById<View>(R.id.viewHoldConfirmFill)
        val tvHoldLabel = view.findViewById<TextView>(R.id.tvHoldConfirmActionLabel)
        val btnCancel = view.findViewById<MaterialButton>(R.id.btnHoldConfirmCancel)

        ivIcon.setImageResource(iconResId)
        tvTitle.text = title
        tvMessage.text = message
        tvHoldLabel.text = holdLabel

        val dangerRed = ContextCompat.getColor(context, R.color.danger_red)
        val white = ContextCompat.getColor(context, R.color.text_white)

        viewFill.pivotX = 0f
        viewFill.scaleX = 0f

        var holdAnimator: ValueAnimator? = null
        var completed = false

        val dialog = Dialog(context).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(view)
            setCancelable(true)
            window?.apply {
                setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                val width = (context.resources.displayMetrics.widthPixels * 0.88).toInt()
                setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
        }

        fun cancelHold() {
            if (completed) return
            holdAnimator?.cancel()
            val current = viewFill.scaleX
            if (current > 0f) {
                holdAnimator = ValueAnimator.ofFloat(current, 0f).apply {
                    duration = 180L
                    interpolator = AnimationUtils.FAST_OUT_SLOW_IN
                    addUpdateListener { anim ->
                        val fraction = anim.animatedValue as Float
                        viewFill.scaleX = fraction
                        tvHoldLabel.setTextColor(if (fraction > 0.45f) white else dangerRed)
                    }
                    start()
                }
            } else {
                tvHoldLabel.setTextColor(dangerRed)
            }
        }

        btnHoldTrack.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (completed) return@setOnTouchListener true
                    holdAnimator?.cancel()
                    viewFill.pivotX = 0f
                    val startVal = viewFill.scaleX
                    val remainingDuration = ((1f - startVal) * HOLD_DURATION_MS).toLong().coerceAtLeast(120L)
                    holdAnimator = ValueAnimator.ofFloat(startVal, 1f).apply {
                        duration = remainingDuration
                        interpolator = LinearInterpolator()
                        addUpdateListener { anim ->
                            val fraction = anim.animatedValue as Float
                            viewFill.scaleX = fraction
                            tvHoldLabel.setTextColor(if (fraction > 0.45f) white else dangerRed)
                        }
                        addListener(object : AnimatorListenerAdapter() {
                            private var wasCancelled = false
                            override fun onAnimationCancel(animation: Animator) {
                                wasCancelled = true
                            }

                            override fun onAnimationEnd(animation: Animator) {
                                if (!wasCancelled && !completed) {
                                    completed = true
                                    AnimationUtils.performConfirmHaptic(v)
                                    dialog.dismiss()
                                    onConfirmed()
                                }
                            }
                        })
                        start()
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    cancelHold()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (event.x < 0 || event.x > v.width || event.y < 0 || event.y > v.height) {
                        cancelHold()
                    }
                    true
                }
                else -> false
            }
        }

        btnCancel.setOnClickListener {
            holdAnimator?.cancel()
            dialog.dismiss()
        }

        dialog.setOnDismissListener {
            holdAnimator?.cancel()
        }

        try {
            dialog.show()
        } catch (_: Exception) {
            // Host window already detached
        }
    }
}
