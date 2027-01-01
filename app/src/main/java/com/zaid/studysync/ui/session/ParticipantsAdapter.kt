package com.zaid.studysync.ui.session

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.imageview.ShapeableImageView
import com.zaid.studysync.R
import com.zaid.studysync.utils.AnchoredMenuItem
import com.zaid.studysync.utils.AnimationUtils
import com.zaid.studysync.utils.loadProfileAvatar

data class ParticipantUiItem(
    val uid: String = "",
    val name: String = "",
    val photoBase64: String = "",
    val isHost: Boolean = false,
    val isOnline: Boolean = true,
    var isMicOn: Boolean = false
)

class ParticipantsAdapter(
    private val items: MutableList<ParticipantUiItem>,
    private val onRemoveParticipant: (ParticipantUiItem) -> Unit
) : RecyclerView.Adapter<ParticipantsAdapter.ViewHolder>() {

    var isCurrentUserHost: Boolean = false
        set(value) {
            field = value
            notifyDataSetChanged()
        }

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val ivAvatar: ShapeableImageView = itemView.findViewById(R.id.ivParticipantAvatar)
        val viewOnlineDot: View = itemView.findViewById(R.id.viewOnlineDot)
        val tvName: TextView = itemView.findViewById(R.id.tvParticipantName)
        val tvRole: TextView = itemView.findViewById(R.id.tvParticipantRole)
        val ivMic: ImageView = itemView.findViewById(R.id.ivParticipantMic)
        val btnAction: FrameLayout = itemView.findViewById(R.id.btnParticipantAction)
        val ivActionIcon: ImageView = itemView.findViewById(R.id.ivParticipantActionIcon)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_participant, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        val context = holder.itemView.context

        holder.ivAvatar.loadProfileAvatar(item.photoBase64, item.name)
        holder.tvName.text = item.name
        holder.tvRole.text = if (item.isHost) "HOST" else "PARTICIPANT"

        holder.viewOnlineDot.setBackgroundResource(
            if (item.isOnline) R.drawable.bg_status_dot_online else R.drawable.bg_status_dot_offline
        )
        holder.tvName.setTextColor(ContextCompat.getColor(context, R.color.text_primary))
        holder.ivAvatar.alpha = 1f
        holder.tvRole.setTextColor(
            ContextCompat.getColor(
                context,
                if (item.isHost) R.color.primary_indigo_text_accent else R.color.text_muted
            )
        )

        holder.ivMic.alpha = 1f
        holder.ivMic.setImageResource(
            if (item.isMicOn) R.drawable.ic_mic_green
            else if (item.isHost) R.drawable.ic_mic_off
            else R.drawable.ic_mic_off_muted
        )

        if (isCurrentUserHost && !item.isHost) {
            holder.btnAction.visibility = View.VISIBLE
            holder.btnAction.setBackgroundResource(R.drawable.bg_icon_tile_danger)
            holder.ivActionIcon.setImageResource(R.drawable.ic_person_remove)
            holder.btnAction.setOnClickListener { anchor ->
                AnimationUtils.showAnchoredMenu(
                    context = context,
                    anchor = anchor,
                    items = listOf(
                        AnchoredMenuItem(
                            id = 1,
                            title = "Remove from Room",
                            iconResId = R.drawable.ic_person_remove,
                            isDestructive = true
                        )
                    ),
                    alignEnd = true,
                    matchAnchorWidth = false
                ) {
                    onRemoveParticipant(item)
                }
            }
        } else {
            holder.btnAction.visibility = View.GONE
            holder.btnAction.setOnClickListener(null)
        }
    }

    override fun getItemCount(): Int = items.size

    fun updateItems(newItems: List<ParticipantUiItem>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    fun muteAll() {
        items.forEach { if (!it.isHost) it.isMicOn = false }
        notifyDataSetChanged()
    }
}
