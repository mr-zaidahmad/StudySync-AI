package com.zaid.studysync.utils

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.Editable
import android.text.SpannableString
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.text.style.LeadingMarginSpan
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import androidx.transition.ChangeBounds
import androidx.transition.Fade
import androidx.transition.TransitionManager
import androidx.transition.TransitionSet
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.button.MaterialButton
import com.google.android.material.progressindicator.CircularProgressIndicatorSpec
import com.google.android.material.progressindicator.IndeterminateDrawable
import com.zaid.studysync.R
import kotlin.math.abs

data class AnchoredMenuItem(
    val id: Int,
    val title: String,
    @DrawableRes val iconResId: Int? = null,
    val isDestructive: Boolean = false
)

object AnimationUtils {

    val FAST_OUT_SLOW_IN = FastOutSlowInInterpolator()
    val DECELERATE = DecelerateInterpolator()

    /**
     * #1 Toggle squash: subtle spring squash-and-stretch (~180ms settle) on switches and toggle buttons.
     */
    fun playToggleSquash(view: View) {
        view.scaleX = 1.10f
        view.scaleY = 0.86f

        val springX = SpringAnimation(view, DynamicAnimation.SCALE_X, 1f).apply {
            spring.stiffness = 700f
            spring.dampingRatio = 0.52f
        }
        val springY = SpringAnimation(view, DynamicAnimation.SCALE_Y, 1f).apply {
            spring.stiffness = 700f
            spring.dampingRatio = 0.52f
        }
        springX.start()
        springY.start()
    }

    /**
     * #3 Gliding tab: smoothly slides a pill indicator horizontally across segmented tabs (220ms).
     */
    fun glideTabIndicator(
        indicator: View,
        selectedIndex: Int,
        tabCount: Int,
        animate: Boolean = true
    ) {
        if (tabCount <= 0) return
        val parent = indicator.parent as? View ?: return

        val positionNow = {
            val availableWidth = parent.width - parent.paddingLeft - parent.paddingRight
            if (availableWidth > 0) {
                val tabWidth = availableWidth / tabCount
                val lp = indicator.layoutParams
                if (lp.width != tabWidth) {
                    lp.width = tabWidth
                    indicator.layoutParams = lp
                }
                val targetX = (selectedIndex * tabWidth).toFloat()
                if (animate) {
                    indicator.animate()
                        .translationX(targetX)
                        .setDuration(220L)
                        .setInterpolator(FAST_OUT_SLOW_IN)
                        .start()
                } else {
                    indicator.animate().cancel()
                    indicator.translationX = targetX
                }
            }
        }

        if (parent.width > 0) {
            positionNow()
        } else {
            parent.post { positionNow() }
        }
    }

    /**
     * #4 Menu from the button: animates a styled dropdown/popup outward from the anchor's corner
     * (scale 0.85 -> 1.0 + alpha 0 -> 1, 180ms).
     */
    fun showAnchoredMenu(
        context: Context,
        anchor: View,
        items: List<AnchoredMenuItem>,
        alignEnd: Boolean = true,
        matchAnchorWidth: Boolean = false,
        onSelected: (AnchoredMenuItem) -> Unit
    ): PopupWindow {
        val inflater = LayoutInflater.from(context)
        val root = inflater.inflate(R.layout.view_anchored_menu, null, false)
        val container = root.findViewById<LinearLayout>(R.id.layoutAnchoredMenuItems)

        val density = context.resources.displayMetrics.density
        val minWidthPx = if (matchAnchorWidth && anchor.width > 0) {
            anchor.width
        } else {
            (220 * density).toInt()
        }
        val popup = PopupWindow(
            root,
            if (matchAnchorWidth && anchor.width > 0) anchor.width else ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            true
        ).apply {
            isOutsideTouchable = true
            elevation = 10f * density
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }

        val primaryText = ContextCompat.getColor(context, R.color.text_primary)
        val dangerText = ContextCompat.getColor(context, R.color.danger_red)
        val secondaryIcon = ContextCompat.getColor(context, R.color.text_secondary)

        items.forEachIndexed { index, item ->
            val row = inflater.inflate(R.layout.item_anchored_menu, container, false)
            row.minimumWidth = minWidthPx
            val ivIcon = row.findViewById<ImageView>(R.id.ivAnchoredMenuIcon)
            val tvTitle = row.findViewById<TextView>(R.id.tvAnchoredMenuTitle)
            val divider = row.findViewById<View>(R.id.viewAnchoredMenuDivider)

            tvTitle.text = item.title
            tvTitle.setTextColor(if (item.isDestructive) dangerText else primaryText)

            if (item.iconResId != null) {
                ivIcon.visibility = View.VISIBLE
                ivIcon.setImageResource(item.iconResId)
                ivIcon.imageTintList = ColorStateList.valueOf(
                    if (item.isDestructive) dangerText else secondaryIcon
                )
            } else {
                ivIcon.visibility = View.GONE
            }
            divider.visibility = if (index < items.size - 1) View.VISIBLE else View.GONE

            row.setOnClickListener {
                popup.dismiss()
                onSelected(item)
            }
            container.addView(row)
        }

        root.measure(
            View.MeasureSpec.makeMeasureSpec(minWidthPx, if (matchAnchorWidth) View.MeasureSpec.EXACTLY else View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val popupWidth = root.measuredWidth.coerceAtLeast(minWidthPx)
        val xOff = if (alignEnd && !matchAnchorWidth) anchor.width - popupWidth else 0
        val yOff = (6 * density).toInt()

        root.alpha = 0f
        root.scaleX = 0.85f
        root.scaleY = 0.85f
        root.pivotX = if (alignEnd && !matchAnchorWidth) popupWidth.toFloat() else (popupWidth * 0.15f)
        root.pivotY = 0f

        popup.showAsDropDown(anchor, xOff, yOff)
        root.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(180L)
            .setInterpolator(FAST_OUT_SLOW_IN)
            .start()

        return popup
    }

    /**
     * #5 & #8 Cross-fade between Loading/Skeleton, Content, and Empty containers as a single unit (200ms).
     */
    fun crossFadeVisibility(
        showView: View,
        vararg hideViews: View,
        durationMs: Long = 200L
    ) {
        hideViews.forEach { view ->
            if (view !== showView && view.visibility == View.VISIBLE) {
                view.animate().cancel()
                view.animate()
                    .alpha(0f)
                    .setDuration(durationMs / 2)
                    .setInterpolator(DECELERATE)
                    .setListener(object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) {
                            view.visibility = View.GONE
                            view.alpha = 1f
                        }
                    })
                    .start()
            } else if (view !== showView) {
                view.visibility = View.GONE
            }
        }

        if (showView.visibility != View.VISIBLE) {
            showView.animate().cancel()
            showView.alpha = 0f
            showView.visibility = View.VISIBLE
            showView.animate()
                .alpha(1f)
                .setDuration(durationMs)
                .setInterpolator(FAST_OUT_SLOW_IN)
                .setListener(null)
                .start()
        } else if (showView.alpha < 1f) {
            showView.animate().alpha(1f).setDuration(durationMs).setListener(null).start()
        }
    }

    /**
     * #7 Search unroll: smoothly expands or collapses a search bar with ChangeBounds + Fade (220ms).
     */
    fun toggleSearchBar(
        sceneRoot: ViewGroup,
        searchContainer: View,
        searchEditText: EditText,
        expand: Boolean,
        onClosed: (() -> Unit)? = null
    ) {
        val transition = TransitionSet().apply {
            ordering = TransitionSet.ORDERING_TOGETHER
            addTransition(ChangeBounds())
            addTransition(Fade())
            duration = 220L
            interpolator = FAST_OUT_SLOW_IN
        }
        TransitionManager.beginDelayedTransition(sceneRoot, transition)

        if (expand) {
            searchContainer.visibility = View.VISIBLE
            searchEditText.requestFocus()
            searchEditText.post {
                val imm = searchEditText.context
                    .getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showSoftInput(searchEditText, InputMethodManager.SHOW_IMPLICIT)
            }
        } else {
            val imm = searchEditText.context
                .getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow(searchEditText.windowToken, 0)
            if (searchEditText.text.isNotEmpty()) {
                searchEditText.text.clear()
            }
            searchEditText.clearFocus()
            searchContainer.visibility = View.GONE
            onClosed?.invoke()
        }
    }

    /**
     * #8 Drag tilt PageTransformer for Onboarding ViewPager2 (subtle ±2.5° physics tilt).
     */
    fun createOnboardingTiltTransformer(): ViewPager2.PageTransformer {
        return ViewPager2.PageTransformer { page, position ->
            val clamped = position.coerceIn(-1f, 1f)
            page.pivotX = page.width * 0.5f
            page.pivotY = page.height * 0.85f
            page.rotation = (clamped * 2.5f).coerceIn(-2.5f, 2.5f)
            val absPos = abs(clamped)
            val scale = 1f - (absPos * 0.04f)
            page.scaleX = scale
            page.scaleY = scale
            page.alpha = 1f - (absPos * 0.25f)
        }
    }

    /**
     * #10 Liquid Save / Sparkle Pop: expanding violet fill + spring scale pop (1.0 -> 1.18 -> 1.0)
     * + haptic confirmation.
     */
    fun playLiquidSavePop(
        target: View,
        iconView: View? = null,
        fillColor: Int? = null
    ) {
        performConfirmHaptic(target)

        // Spring scale pop on button/icon
        val popView = iconView ?: target
        popView.scaleX = 1.18f
        popView.scaleY = 1.18f
        SpringAnimation(popView, DynamicAnimation.SCALE_X, 1f).apply {
            spring.stiffness = SpringForce.STIFFNESS_MEDIUM
            spring.dampingRatio = 0.42f
        }.start()
        SpringAnimation(popView, DynamicAnimation.SCALE_Y, 1f).apply {
            spring.stiffness = SpringForce.STIFFNESS_MEDIUM
            spring.dampingRatio = 0.42f
        }.start()

        if (iconView != null) {
            target.scaleX = 1.04f
            target.scaleY = 1.04f
            SpringAnimation(target, DynamicAnimation.SCALE_X, 1f).apply {
                spring.stiffness = SpringForce.STIFFNESS_MEDIUM
                spring.dampingRatio = 0.55f
            }.start()
            SpringAnimation(target, DynamicAnimation.SCALE_Y, 1f).apply {
                spring.stiffness = SpringForce.STIFFNESS_MEDIUM
                spring.dampingRatio = 0.55f
            }.start()
        }

        // Brief expanding soft violet liquid fill glow on the container background
        val accent = fillColor ?: ContextCompat.getColor(target.context, R.color.accent_violet_light)
        val stroke = ContextCompat.getColor(target.context, R.color.accent_violet)
        val density = target.resources.displayMetrics.density
        val originalBg = target.background
        val liquidBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 12f * density
            setColor(accent)
            setStroke((1f * density).toInt(), stroke)
        }
        target.background = liquidBg
        ValueAnimator.ofInt(0, 255).apply {
            duration = 240L
            interpolator = FAST_OUT_SLOW_IN
            addUpdateListener { anim ->
                liquidBg.alpha = anim.animatedValue as Int
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (originalBg != null) {
                        target.postDelayed({
                            if (target.isAttachedToWindow && target.background === liquidBg) {
                                target.background = liquidBg
                            }
                        }, 120L)
                    }
                }
            })
            start()
        }
    }

    /**
     * #17 Hang the quotes: optical hanging typographic quotation marks so wrapped lines align
     * cleanly underneath the first character of the sentence.
     */
    fun formatHangingQuote(textView: TextView, rawQuestion: String): CharSequence {
        val trimmed = rawQuestion.trim()
        if (trimmed.isEmpty()) return ""
        val quoted = "\u201C$trimmed\u201D"
        val paint: Paint = textView.paint
        val quoteWidth = paint.measureText("\u201C").toInt().coerceAtLeast(1)
        val accentColor = ContextCompat.getColor(textView.context, R.color.accent_violet)
        return SpannableString(quoted).apply {
            setSpan(
                LeadingMarginSpan.Standard(0, quoteWidth),
                0,
                length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            setSpan(
                ForegroundColorSpan(accentColor),
                0,
                1,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            setSpan(
                ForegroundColorSpan(accentColor),
                length - 1,
                length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
    }

    /**
     * Subtle confirmation haptic feedback (CONFIRM on API 30+, LONG_PRESS fallback on older APIs).
     */
    fun performConfirmHaptic(view: View) {
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        view.performHapticFeedback(constant)
    }

    /**
     * #16 Coloured shadows on API 28+ (Android 9+).
     */
    fun applyColoredShadow(view: View, @ColorRes colorResId: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val color = ContextCompat.getColor(view.context, colorResId)
            view.outlineSpotShadowColor = color
            view.outlineAmbientShadowColor = color
        }
    }
}

/**
 * #6 Button to progress: smoothly swaps a MaterialButton's label to a centered inline Material
 * CircularProgressIndicatorDrawable while loading, keeping button width rock-steady.
 */
fun MaterialButton.setLoadingState(
    loading: Boolean,
    idleText: String
) {
    val existingSpinner = getTag(R.id.tag_button_progress_drawable) as? IndeterminateDrawable<*>

    if (loading) {
        if (width > 0 && minimumWidth < width) {
            minimumWidth = width
        }
        isEnabled = false
        val spinner = existingSpinner ?: run {
            val density = resources.displayMetrics.density
            val spec = CircularProgressIndicatorSpec(context, null, 0).apply {
                indicatorSize = (20 * density).toInt()
                trackThickness = (2.5f * density).toInt().coerceAtLeast(2)
                indicatorColors = intArrayOf(currentTextColor)
            }
            IndeterminateDrawable.createCircularDrawable(context, spec).also {
                setTag(R.id.tag_button_progress_drawable, it)
            }
        }
        iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
        iconPadding = 0
        iconTint = ColorStateList.valueOf(currentTextColor)
        icon = spinner
        text = ""
        spinner.start()
        ObjectAnimator.ofFloat(this, View.ALPHA, 0.72f, 1f).apply {
            duration = 180L
            interpolator = AnimationUtils.FAST_OUT_SLOW_IN
            start()
        }
    } else {
        existingSpinner?.stop()
        icon = null
        text = idleText
        isEnabled = true
        alpha = 1f
    }
}

/**
 * #11 & #14 Input field polish: activates the parent container's 1.5dp Indigo focus outline when
 * focused and clears inline validation errors automatically as soon as the user starts typing.
 */
fun EditText.attachInputPolish(focusContainer: View? = parent as? View) {
    setOnFocusChangeListener { _, hasFocus ->
        focusContainer?.isActivated = hasFocus
    }
    addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
            if (error != null) {
                error = null
            }
        }
        override fun afterTextChanged(s: Editable?) = Unit
    })
}

/**
 * #8 Interactive drag tilt on list cards (up to ±2.5° horizontal touch tilt, springing back to 0°).
 * Never consumes click or vertical scroll gestures.
 */
fun View.attachInteractiveCardTilt() {
    val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    var downX = 0f
    var downY = 0f

    setOnTouchListener { v, event ->
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                v.pivotX = v.width * 0.5f
                v.pivotY = v.height * 0.5f
                v.animate().scaleX(0.985f).scaleY(0.985f).setDuration(110L).start()
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - downX
                val dy = event.y - downY
                if (abs(dx) > touchSlop * 0.5f && abs(dx) > abs(dy)) {
                    val width = v.width.coerceAtLeast(1)
                    val tilt = ((dx / width) * 6f).coerceIn(-2.5f, 2.5f)
                    v.rotation = tilt
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                SpringAnimation(v, DynamicAnimation.ROTATION, 0f).apply {
                    spring.stiffness = SpringForce.STIFFNESS_MEDIUM
                    spring.dampingRatio = 0.58f
                }.start()
                SpringAnimation(v, DynamicAnimation.SCALE_X, 1f).apply {
                    spring.stiffness = SpringForce.STIFFNESS_MEDIUM
                    spring.dampingRatio = 0.65f
                }.start()
                SpringAnimation(v, DynamicAnimation.SCALE_Y, 1f).apply {
                    spring.stiffness = SpringForce.STIFFNESS_MEDIUM
                    spring.dampingRatio = 0.65f
                }.start()
            }
        }
        false
    }
}
