package com.zaid.studysync.ui.rooms

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.zaid.studysync.R
import com.zaid.studysync.utils.AnimationUtils
import com.zaid.studysync.utils.attachInteractiveCardTilt

data class RoomUiItem(
    val id: String = "",
    val title: String = "",
    val subtitle: String = "",
    val status: String = "waiting",
    val code: String = "",
    val isActive: Boolean = true
)

class RoomsAdapter(
    private var items: List<RoomUiItem>,
    private val onJoinClick: (RoomUiItem) -> Unit
) : RecyclerView.Adapter<RoomsAdapter.ViewHolder>() {

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val frameRoomIcon: FrameLayout = itemView.findViewById(R.id.frameRoomIcon)
        val ivRoomIcon: ImageView = itemView.findViewById(R.id.ivRoomIcon)
        val tvRoomName: TextView = itemView.findViewById(R.id.tvRoomName)
        val tvRoomStudents: TextView = itemView.findViewById(R.id.tvRoomStudents)
        val tvStatusBadge: TextView = itemView.findViewById(R.id.tvRoomStatusBadge)
        val btnJoinRoomCard: MaterialButton = itemView.findViewById(R.id.btnJoinRoomCard)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_room, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        val context = holder.itemView.context

        holder.frameRoomIcon.setBackgroundResource(R.drawable.bg_icon_tile_indigo)
        holder.ivRoomIcon.setImageResource(R.drawable.ic_layers)
        holder.tvRoomName.text = item.title
        holder.tvRoomStudents.text = item.subtitle

        if (item.isActive) {
            holder.tvStatusBadge.text = if (item.status == "live") "LIVE" else "ACTIVE"
            holder.tvStatusBadge.setBackgroundResource(R.drawable.bg_badge_active)
            holder.tvStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.badge_active_text))
            holder.btnJoinRoomCard.text = if (item.status == "live") "Enter Session" else "Join Room"
        } else {
            holder.tvStatusBadge.text = "ENDED"
            holder.tvStatusBadge.setBackgroundResource(R.drawable.bg_badge_ended)
            holder.tvStatusBadge.setTextColor(ContextCompat.getColor(context, R.color.badge_status_text))
            holder.btnJoinRoomCard.text = "View Summary"
        }

        holder.itemView.attachInteractiveCardTilt()
        AnimationUtils.applyColoredShadow(holder.btnJoinRoomCard, R.color.primary_indigo)
        holder.btnJoinRoomCard.setOnClickListener { onJoinClick(item) }
    }

    override fun getItemCount(): Int = items.size

    fun updateItems(newItems: List<RoomUiItem>) {
        items = newItems
        notifyDataSetChanged()
    }
}
