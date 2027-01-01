package com.zaid.studysync.ui.profile

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import androidx.transition.AutoTransition
import androidx.transition.TransitionManager
import com.zaid.studysync.R
import com.zaid.studysync.utils.AnimationUtils
import com.zaid.studysync.utils.Constants

class HelpCenterFragment : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_help_center, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        view.findViewById<View>(R.id.btnBackHelpCenter).setOnClickListener {
            findNavController().navigateUp()
        }

        setupFaq(
            card = view.findViewById(R.id.faqCard1),
            answer = view.findViewById(R.id.tvFaqAnswer1),
            chevron = view.findViewById(R.id.ivFaqChevron1)
        )
        setupFaq(
            card = view.findViewById(R.id.faqCard2),
            answer = view.findViewById(R.id.tvFaqAnswer2),
            chevron = view.findViewById(R.id.ivFaqChevron2)
        )
        setupFaq(
            card = view.findViewById(R.id.faqCard3),
            answer = view.findViewById(R.id.tvFaqAnswer3),
            chevron = view.findViewById(R.id.ivFaqChevron3)
        )
        setupFaq(
            card = view.findViewById(R.id.faqCard4),
            answer = view.findViewById(R.id.tvFaqAnswer4),
            chevron = view.findViewById(R.id.ivFaqChevron4)
        )

        view.findViewById<View>(R.id.btnContactSupport).setOnClickListener {
            val intent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("mailto:${Constants.SUPPORT_EMAIL}")
                putExtra(Intent.EXTRA_SUBJECT, "StudySync AI Support")
            }
            try {
                startActivity(Intent.createChooser(intent, "Contact Support"))
            } catch (_: Exception) {
                Toast.makeText(
                    requireContext(),
                    "Email support at ${Constants.SUPPORT_EMAIL}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun setupFaq(card: View, answer: TextView, chevron: ImageView) {
        card.setOnClickListener {
            val container = card.parent as? ViewGroup
            if (container != null) {
                TransitionManager.beginDelayedTransition(
                    container,
                    AutoTransition().apply {
                        duration = 200L
                        interpolator = AnimationUtils.FAST_OUT_SLOW_IN
                    }
                )
            }
            val expand = answer.visibility != View.VISIBLE
            answer.visibility = if (expand) View.VISIBLE else View.GONE
            chevron.animate()
                .rotation(if (expand) 180f else 0f)
                .setDuration(200L)
                .setInterpolator(AnimationUtils.FAST_OUT_SLOW_IN)
                .start()
        }
    }
}
