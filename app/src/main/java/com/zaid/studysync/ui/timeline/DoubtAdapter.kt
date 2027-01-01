package com.zaid.studysync.ui.timeline

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import androidx.recyclerview.widget.RecyclerView
import com.zaid.studysync.R
import com.zaid.studysync.utils.attachInteractiveCardTilt

data class DoubtUiItem(
    val id: String = "",
    val timestamp: String = "",
    val title: String = "",
    val aiSnippet: String = "",
    val question: String = "",
    val aiAnswer: String = "",
    val askedByName: String = "",
    val roomName: String = "",
    val isMuted: Boolean = false
)

class DoubtAdapter(
    private var items: List<DoubtUiItem>,
    private var selectedIndex: Int = 0,
    private val onDoubtClick: (DoubtUiItem) -> Unit
) : RecyclerView.Adapter<DoubtAdapter.ViewHolder>() {

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val cardDoubt: LinearLayout = itemView.findViewById(R.id.cardDoubt)
        val layoutTile: LinearLayout = itemView.findViewById(R.id.layoutDoubtTile)
        val tvMinLabel: TextView = itemView.findViewById(R.id.tvDoubtMinLabel)
        val tvTimestamp: TextView = itemView.findViewById(R.id.tvDoubtTimestamp)
        val tvTitle: TextView = itemView.findViewById(R.id.tvDoubtTitle)
        val tvSnippet: TextView = itemView.findViewById(R.id.tvDoubtSnippet)
        val ivChevron: ImageView = itemView.findViewById(R.id.ivDoubtChevron)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_doubt, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        val context = holder.itemView.context
        val isSelected = position == selectedIndex

        holder.tvTimestamp.text = item.timestamp
        holder.tvTitle.text = item.title
        holder.tvSnippet.text = item.aiSnippet

        when {
            isSelected -> {
                holder.cardDoubt.setBackgroundResource(R.drawable.bg_doubt_card_selected)
                holder.cardDoubt.elevation = 6f
                holder.layoutTile.setBackgroundResource(R.drawable.bg_doubt_tile_active)
                holder.tvMinLabel.setTextColor(ContextCompat.getColor(context, R.color.primary_indigo_soft))
                holder.tvTimestamp.setTextColor(ContextCompat.getColor(context, R.color.white))
                holder.tvTitle.setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                holder.tvSnippet.setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                ImageViewCompat.setImageTintList(
                    holder.ivChevron,
                    ColorStateList.valueOf(ContextCompat.getColor(context, R.color.accent_violet))
                )
            }
            item.isMuted -> {
                holder.cardDoubt.setBackgroundResource(R.drawable.bg_card_white_20)
                holder.cardDoubt.elevation = 1f
                holder.layoutTile.setBackgroundResource(R.drawable.bg_doubt_tile)
                holder.tvMinLabel.setTextColor(ContextCompat.getColor(context, R.color.checkbox_border))
                holder.tvTimestamp.setTextColor(ContextCompat.getColor(context, R.color.checkbox_border))
                holder.tvTitle.setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                holder.tvSnippet.setTextColor(ContextCompat.getColor(context, R.color.text_muted))
                ImageViewCompat.setImageTintList(
                    holder.ivChevron,
                    ColorStateList.valueOf(ContextCompat.getColor(context, R.color.divider_color))
                )
            }
            else -> {
                holder.cardDoubt.setBackgroundResource(R.drawable.bg_card_white_20)
                holder.cardDoubt.elevation = 1f
                holder.layoutTile.setBackgroundResource(R.drawable.bg_doubt_tile)
                holder.tvMinLabel.setTextColor(ContextCompat.getColor(context, R.color.text_muted))
                holder.tvTimestamp.setTextColor(ContextCompat.getColor(context, R.color.accent_violet))
                holder.tvTitle.setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                holder.tvSnippet.setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                ImageViewCompat.setImageTintList(
                    holder.ivChevron,
                    ColorStateList.valueOf(ContextCompat.getColor(context, R.color.checkbox_border))
                )
            }
        }

        holder.cardDoubt.attachInteractiveCardTilt()
        holder.cardDoubt.setOnClickListener {
            setSelectedIndex(holder.bindingAdapterPosition)
            onDoubtClick(item)
        }
    }

    override fun getItemCount(): Int = items.size

    fun updateItems(newItems: List<DoubtUiItem>) {
        items = newItems
        selectedIndex = 0
        notifyDataSetChanged()
    }

    fun setSelectedIndex(index: Int) {
        if (index in items.indices && index != selectedIndex) {
            val prev = selectedIndex
            selectedIndex = index
            notifyItemChanged(prev)
            notifyItemChanged(selectedIndex)
        }
    }
}
