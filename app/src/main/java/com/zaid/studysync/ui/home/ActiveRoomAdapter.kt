package com.zaid.studysync.ui.home

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.android.material.imageview.ShapeableImageView
import com.zaid.studysync.R
import com.zaid.studysync.utils.attachInteractiveCardTilt

data class ActiveRoomUiItem(
    val id: String = "",
    val title: String = "",
    val hostName: String = "",
    val memberCount: Int = 0,
    val isLive: Boolean = false,
    val thumbnailUrl: String = "",
    val code: String = ""
)

class ActiveRoomAdapter(
    private var items: List<ActiveRoomUiItem>,
    private val onRoomClick: (ActiveRoomUiItem) -> Unit
) : RecyclerView.Adapter<ActiveRoomAdapter.ViewHolder>() {

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val ivRoomThumb: ShapeableImageView = itemView.findViewById(R.id.ivRoomThumb)
        val tvTitle: TextView = itemView.findViewById(R.id.tvActiveRoomTitle)
        val tvHost: TextView = itemView.findViewById(R.id.tvActiveRoomHost)
        val ivAvatarOne: ShapeableImageView = itemView.findViewById(R.id.ivAvatarOne)
        val ivAvatarTwo: ShapeableImageView = itemView.findViewById(R.id.ivAvatarTwo)
        val tvExtraMembers: TextView = itemView.findViewById(R.id.tvExtraMembers)
        val tvLiveBadge: TextView = itemView.findViewById(R.id.tvLiveBadge)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_active_room, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.tvTitle.text = item.title
        holder.tvHost.text = if (item.hostName.isNotEmpty()) "Host: ${item.hostName}" else ""

        if (item.thumbnailUrl.isNotBlank()) {
            Glide.with(holder.itemView.context)
                .load(item.thumbnailUrl)
                .centerCrop()
                .placeholder(R.drawable.ic_layers)
                .error(R.drawable.ic_layers)
                .into(holder.ivRoomThumb)
        } else {
            Glide.with(holder.itemView.context).clear(holder.ivRoomThumb)
            holder.ivRoomThumb.setImageResource(R.drawable.ic_layers)
        }

        holder.ivAvatarOne.visibility = if (item.memberCount >= 1) View.VISIBLE else View.GONE
        holder.ivAvatarTwo.visibility = if (item.memberCount >= 2) View.VISIBLE else View.GONE
        holder.tvExtraMembers.visibility = if (item.memberCount > 2) View.VISIBLE else View.GONE
        holder.tvExtraMembers.text = "+${(item.memberCount - 2).coerceAtLeast(0)}"
        holder.tvLiveBadge.visibility = if (item.isLive) View.VISIBLE else View.GONE

        holder.itemView.attachInteractiveCardTilt()
        holder.itemView.setOnClickListener { onRoomClick(item) }
    }

    override fun getItemCount(): Int = items.size

    fun updateItems(newItems: List<ActiveRoomUiItem>) {
        items = newItems
        notifyDataSetChanged()
    }
}
