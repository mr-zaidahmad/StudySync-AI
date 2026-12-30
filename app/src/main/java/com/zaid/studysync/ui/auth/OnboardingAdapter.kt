package com.zaid.studysync.ui.auth

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.zaid.studysync.R

data class OnboardingSlide(
    val title: String,
    val description: String,
    val imageResId: Int
)

class OnboardingAdapter(
    private val slides: List<OnboardingSlide>
) : RecyclerView.Adapter<OnboardingAdapter.OnboardingViewHolder>() {

    class OnboardingViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val ivIllustration: ImageView = itemView.findViewById(R.id.ivOnboardingIllustration)
        val tvTitle: TextView = itemView.findViewById(R.id.tvOnboardingTitle)
        val tvSubtitle: TextView = itemView.findViewById(R.id.tvOnboardingSubtitle)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): OnboardingViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_onboarding, parent, false)
        return OnboardingViewHolder(view)
    }

    override fun onBindViewHolder(holder: OnboardingViewHolder, position: Int) {
        val slide = slides[position]
        holder.ivIllustration.setImageResource(slide.imageResId)
        holder.tvTitle.text = slide.title
        holder.tvSubtitle.text = slide.description
    }

    override fun getItemCount(): Int = slides.size
}
