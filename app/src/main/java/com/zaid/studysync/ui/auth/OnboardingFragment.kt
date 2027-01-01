package com.zaid.studysync.ui.auth

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.button.MaterialButton
import com.zaid.studysync.R
import com.zaid.studysync.utils.AnimationUtils
import com.zaid.studysync.utils.PreferenceManager

class OnboardingFragment : Fragment() {

    private lateinit var vpOnboarding: ViewPager2
    private lateinit var layoutIndicators: LinearLayout
    private lateinit var indicator0: View
    private lateinit var indicator1: View
    private lateinit var indicator2: View
    private lateinit var btnOnboardingAction: MaterialButton

    private val slides = listOf(
        OnboardingSlide(
            title = "Study Together, Stay in Sync",
            description = "Experience real-time synchronized playback and shared notes with your study group, no matter where you are.",
            imageResId = R.drawable.placeholder_onboarding_1
        ),
        OnboardingSlide(
            title = "Ask AI, Get Instant Answers",
            description = "Our advanced AI assistant analyzes your study material to provide instant explanations and solve complex doubts.",
            imageResId = R.drawable.placeholder_onboarding_2
        ),
        OnboardingSlide(
            title = "Never Lose a Doubt",
            description = "Track your learning journey with a dedicated doubt timeline. Revisit old queries and solidify your understanding.",
            imageResId = R.drawable.placeholder_onboarding_3
        )
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_onboarding, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        vpOnboarding = view.findViewById(R.id.vpOnboarding)
        layoutIndicators = view.findViewById(R.id.layoutIndicators)
        indicator0 = view.findViewById(R.id.indicator0)
        indicator1 = view.findViewById(R.id.indicator1)
        indicator2 = view.findViewById(R.id.indicator2)
        btnOnboardingAction = view.findViewById(R.id.btnOnboardingAction)

        vpOnboarding.adapter = OnboardingAdapter(slides)
        vpOnboarding.setPageTransformer(AnimationUtils.createOnboardingTiltTransformer())
        vpOnboarding.overScrollMode = View.OVER_SCROLL_ALWAYS

        vpOnboarding.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                super.onPageSelected(position)
                updateUiForPage(position)
            }
        })

        btnOnboardingAction.setOnClickListener {
            val currentItem = vpOnboarding.currentItem
            if (currentItem < slides.size - 1) {
                vpOnboarding.currentItem = currentItem + 1
            } else {
                PreferenceManager(requireContext()).setOnboardingCompleted(true)
                findNavController().navigate(R.id.action_onboarding_to_login)
            }
        }
    }

    private fun updateUiForPage(position: Int) {
        val indicators = listOf(indicator0, indicator1, indicator2)
        val density = resources.displayMetrics.density
        val activeWidth = (24 * density).toInt()
        val inactiveWidth = (6 * density).toInt()
        val height = (6 * density).toInt()
        val marginEnd = (6 * density).toInt()

        layoutIndicators.post {
            if (!isAdded) return@post
            indicators.forEachIndexed { index, indicatorView ->
                val isSelected = index == position
                val params = LinearLayout.LayoutParams(
                    if (isSelected) activeWidth else inactiveWidth,
                    height
                )
                if (index < indicators.size - 1) {
                    params.marginEnd = marginEnd
                }
                indicatorView.layoutParams = params
                indicatorView.setBackgroundResource(
                    if (isSelected) R.drawable.bg_indicator_active else R.drawable.bg_indicator_inactive
                )
            }
            layoutIndicators.requestLayout()
        }

        if (position == slides.size - 1) {
            btnOnboardingAction.text = "Get Started"
            btnOnboardingAction.backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(requireContext(), R.color.primary_indigo)
            )
            btnOnboardingAction.setTextColor(
                ContextCompat.getColor(requireContext(), R.color.text_white)
            )
            AnimationUtils.applyColoredShadow(btnOnboardingAction, R.color.primary_indigo)
        } else {
            btnOnboardingAction.text = "Next"
            btnOnboardingAction.backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(requireContext(), R.color.button_secondary_bg)
            )
            btnOnboardingAction.setTextColor(
                ContextCompat.getColor(requireContext(), R.color.text_primary)
            )
        }
    }
}
