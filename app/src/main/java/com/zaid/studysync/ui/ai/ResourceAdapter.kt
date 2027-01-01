package com.zaid.studysync.ui.ai

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.imageview.ShapeableImageView
import com.zaid.studysync.R
import com.zaid.studysync.utils.AnimationUtils
import com.zaid.studysync.utils.attachInteractiveCardTilt

data class ResourceUiItem(
    val id: String = "",
    val url: String = "",
    val reasonTag: String = "",
    val title: String = "",
    val meta: String = "",
    val duration: String = "",
    val matchPercent: String = ""
)

class ResourceAdapter(
    private var items: List<ResourceUiItem>,
    private val onResourceClick: (ResourceUiItem) -> Unit
) : RecyclerView.Adapter<ResourceAdapter.ViewHolder>() {

    private val bookmarkedIds = mutableSetOf<String>()

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val tvReason: TextView = itemView.findViewById(R.id.tvResourceReason)
        val cardResource: View = itemView.findViewById(R.id.cardResource)
        val ivThumb: ShapeableImageView = itemView.findViewById(R.id.ivResourceThumb)
        val btnBookmark: View = itemView.findViewById(R.id.btnBookmarkResource)
        val ivBookmark: ImageView = itemView.findViewById(R.id.ivBookmarkResource)
        val tvDuration: TextView = itemView.findViewById(R.id.tvResourceDuration)
        val tvTitle: TextView = itemView.findViewById(R.id.tvResourceTitle)
        val ivAuthorAvatar: ShapeableImageView = itemView.findViewById(R.id.ivResourceAuthorAvatar)
        val tvMeta: TextView = itemView.findViewById(R.id.tvResourceMeta)
        val tvMatchPercent: TextView = itemView.findViewById(R.id.tvMatchPercent)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_resource, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        val context = holder.itemView.context
        val key = item.id.ifBlank { item.title }
        val isSaved = bookmarkedIds.contains(key)

        holder.tvReason.text = item.reasonTag
        holder.tvDuration.text = item.duration
        holder.tvTitle.text = item.title
        holder.ivThumb.setImageResource(R.drawable.ic_book)
        holder.ivAuthorAvatar.setImageResource(R.drawable.ic_ai_spark)
        holder.tvMeta.text = item.meta
        holder.tvMatchPercent.text = item.matchPercent

        val tintColor = ContextCompat.getColor(
            context,
            if (isSaved) R.color.accent_violet else R.color.text_muted
        )
        ImageViewCompat.setImageTintList(holder.ivBookmark, ColorStateList.valueOf(tintColor))

        holder.btnBookmark.setOnClickListener {
            val nowSaved = if (bookmarkedIds.contains(key)) {
                bookmarkedIds.remove(key)
                false
            } else {
                bookmarkedIds.add(key)
                true
            }
            val nextColor = ContextCompat.getColor(
                context,
                if (nowSaved) R.color.accent_violet else R.color.text_muted
            )
            ImageViewCompat.setImageTintList(holder.ivBookmark, ColorStateList.valueOf(nextColor))
            if (nowSaved) {
                AnimationUtils.playLiquidSavePop(holder.btnBookmark, holder.ivBookmark)
            } else {
                AnimationUtils.playToggleSquash(holder.btnBookmark)
            }
        }

        holder.cardResource.attachInteractiveCardTilt()
        holder.cardResource.setOnClickListener { onResourceClick(item) }
    }

    override fun getItemCount(): Int = items.size

    fun updateItems(newItems: List<ResourceUiItem>) {
        items = newItems
        notifyDataSetChanged()
    }
}
