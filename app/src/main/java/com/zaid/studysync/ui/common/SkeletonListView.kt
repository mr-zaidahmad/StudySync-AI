package com.zaid.studysync.ui.common

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.content.ContextCompat
import com.zaid.studysync.R

/**
 * #5 Skeleton handoff: clean Slate-grey shimmering placeholder cards matching the exact geometry
 * of list cards across Home, Rooms, Doubt Timeline, Notes, and Notifications so screens never
 * flash or jump when Firestore data loads.
 */
class SkeletonListView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    enum class CardPreset {
        ACTIVE_ROOM,
        ROOM_CARD,
        DOUBT,
        NOTE,
        NOTIFICATION
    }

    private var preset: CardPreset = CardPreset.ACTIVE_ROOM
    private var itemCount: Int = 3

    private val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cardBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val shimmerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shimmerMatrix = Matrix()
    private val rect = RectF()
    private var shimmerShader: LinearGradient? = null
    private var shimmerProgress: Float = 0f

    private val shimmerAnimator = ValueAnimator.ofFloat(-1f, 2f).apply {
        duration = 1250L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener { anim ->
            shimmerProgress = anim.animatedValue as Float
            invalidate()
        }
    }

    private val density = resources.displayMetrics.density

    init {
        cardBgPaint.color = ContextCompat.getColor(context, R.color.card_background)
        cardBorderPaint.color = ContextCompat.getColor(context, R.color.card_border)
        cardBorderPaint.strokeWidth = 1f * density
    }

    fun configure(preset: CardPreset, count: Int = 3) {
        this.preset = preset
        this.itemCount = count.coerceIn(1, 6)
        requestLayout()
        invalidate()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        updateAnimatorState()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateAnimatorState()
    }

    override fun onDetachedFromWindow() {
        shimmerAnimator.cancel()
        super.onDetachedFromWindow()
    }

    private fun updateAnimatorState() {
        if (isAttachedToWindow && visibility == VISIBLE) {
            if (!shimmerAnimator.isRunning) shimmerAnimator.start()
        } else {
            shimmerAnimator.cancel()
        }
    }

    private fun cardHeightPx(): Int {
        val dp = when (preset) {
            CardPreset.ACTIVE_ROOM -> 96
            CardPreset.ROOM_CARD -> 132
            CardPreset.DOUBT -> 88
            CardPreset.NOTE -> 124
            CardPreset.NOTIFICATION -> 92
        }
        return (dp * density).toInt()
    }

    private fun cardGapPx(): Int = (14 * density).toInt()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val totalHeight = paddingTop + paddingBottom +
            (cardHeightPx() * itemCount) + (cardGapPx() * (itemCount - 1).coerceAtLeast(0))
        setMeasuredDimension(width, resolveSize(totalHeight, heightMeasureSpec))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0) {
            val baseColor = ContextCompat.getColor(context, R.color.input_background)
            val highlightColor = ContextCompat.getColor(context, R.color.divider_color)
            shimmerShader = LinearGradient(
                0f,
                0f,
                w * 0.7f,
                0f,
                intArrayOf(baseColor, highlightColor, baseColor),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
            shimmerPaint.shader = shimmerShader
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        if (w <= 0f) return

        shimmerShader?.let { shader ->
            shimmerMatrix.setTranslate(w * shimmerProgress, 0f)
            shader.setLocalMatrix(shimmerMatrix)
        }

        val left = paddingLeft.toFloat()
        val right = w - paddingRight.toFloat()
        val cardH = cardHeightPx().toFloat()
        val gap = cardGapPx().toFloat()
        val corner = 18f * density

        for (i in 0 until itemCount) {
            val top = paddingTop + i * (cardH + gap)
            val bottom = top + cardH
            rect.set(left, top, right, bottom)
            canvas.drawRoundRect(rect, corner, corner, cardBgPaint)
            canvas.drawRoundRect(rect, corner, corner, cardBorderPaint)

            drawPresetLines(canvas, left, top, right, bottom)
        }
    }

    private fun drawPresetLines(
        canvas: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float
    ) {
        val pad = 16f * density
        val rSmall = 6f * density
        val rMed = 14f * density
        val contentWidth = (right - left - pad * 2).coerceAtLeast(1f)

        when (preset) {
            CardPreset.ACTIVE_ROOM -> {
                val thumbSize = 64f * density
                val thumbTop = top + (bottom - top - thumbSize) / 2f
                drawBlock(canvas, left + pad, thumbTop, thumbSize, thumbSize, rMed)

                val textLeft = left + pad + thumbSize + 14f * density
                val textWidth = (right - pad - textLeft - 42f * density).coerceAtLeast(40f * density)
                drawBlock(canvas, textLeft, top + 18f * density, textWidth * 0.82f, 14f * density, rSmall)
                drawBlock(canvas, textLeft, top + 40f * density, textWidth * 0.56f, 11f * density, rSmall)
                drawBlock(canvas, textLeft, top + 60f * density, 72f * density, 16f * density, 8f * density)
                drawBlock(canvas, right - pad - 34f * density, top + (bottom - top - 34f * density) / 2f, 34f * density, 34f * density, 10f * density)
            }
            CardPreset.ROOM_CARD -> {
                val iconSize = 44f * density
                drawBlock(canvas, left + pad, top + pad, iconSize, iconSize, 12f * density)
                val textLeft = left + pad + iconSize + 12f * density
                val textWidth = (right - pad - textLeft - 56f * density).coerceAtLeast(40f * density)
                drawBlock(canvas, textLeft, top + pad + 4f * density, textWidth * 0.78f, 14f * density, rSmall)
                drawBlock(canvas, textLeft, top + pad + 26f * density, textWidth * 0.55f, 11f * density, rSmall)
                drawBlock(canvas, right - pad - 50f * density, top + pad + 8f * density, 50f * density, 20f * density, 10f * density)
                drawBlock(canvas, left + pad, bottom - pad - 40f * density, contentWidth, 40f * density, 12f * density)
            }
            CardPreset.DOUBT -> {
                val tileSize = 54f * density
                val tileTop = top + (bottom - top - tileSize) / 2f
                drawBlock(canvas, left + pad, tileTop, tileSize, tileSize, rMed)
                val textLeft = left + pad + tileSize + 14f * density
                val textWidth = (right - pad - textLeft - 20f * density).coerceAtLeast(40f * density)
                drawBlock(canvas, textLeft, top + 20f * density, textWidth * 0.85f, 14f * density, rSmall)
                drawBlock(canvas, textLeft, top + 42f * density, textWidth * 0.95f, 11f * density, rSmall)
                drawBlock(canvas, textLeft, top + 58f * density, textWidth * 0.65f, 11f * density, rSmall)
            }
            CardPreset.NOTE -> {
                drawBlock(canvas, left + pad, top + pad, 62f * density, 22f * density, 8f * density)
                drawBlock(canvas, right - pad - 70f * density, top + pad + 4f * density, 70f * density, 12f * density, rSmall)
                drawBlock(canvas, left + pad, top + 50f * density, contentWidth * 0.75f, 15f * density, rSmall)
                drawBlock(canvas, left + pad, top + 74f * density, contentWidth * 0.96f, 11f * density, rSmall)
                drawBlock(canvas, left + pad, top + 92f * density, contentWidth * 0.68f, 11f * density, rSmall)
            }
            CardPreset.NOTIFICATION -> {
                val iconSize = 44f * density
                drawBlock(canvas, left + pad, top + pad, iconSize, iconSize, 12f * density)
                val textLeft = left + pad + iconSize + 14f * density
                val textWidth = (right - pad - textLeft).coerceAtLeast(40f * density)
                drawBlock(canvas, textLeft, top + pad + 2f * density, textWidth * 0.65f, 14f * density, rSmall)
                drawBlock(canvas, textLeft, top + pad + 24f * density, textWidth * 0.92f, 11f * density, rSmall)
                drawBlock(canvas, textLeft, top + pad + 42f * density, textWidth * 0.55f, 11f * density, rSmall)
            }
        }
    }

    private fun drawBlock(
        canvas: Canvas,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        radius: Float
    ) {
        rect.set(x, y, x + w, y + h)
        canvas.drawRoundRect(rect, radius, radius, shimmerPaint)
    }
}
