package com.zaid.studysync.ui.session

import android.graphics.Typeface
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.imageview.ShapeableImageView
import com.zaid.studysync.R
import com.zaid.studysync.utils.loadProfileAvatar

data class LobbyMemberUiItem(
    val uid: String = "",
    val name: String = "",
    val photoBase64: String = "",
    val isHost: Boolean = false
)

class MemberAvatarAdapter(
    private var members: List<LobbyMemberUiItem>,
    private val onMemberClick: () -> Unit
) : RecyclerView.Adapter<MemberAvatarAdapter.ViewHolder>() {

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val ivAvatar: ShapeableImageView = itemView.findViewById(R.id.ivMemberAvatar)
        val frameHostCrown: FrameLayout = itemView.findViewById(R.id.frameHostCrown)
        val tvMemberName: TextView = itemView.findViewById(R.id.tvMemberName)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_member_avatar, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val member = members[position]
        val context = holder.itemView.context

        holder.ivAvatar.loadProfileAvatar(member.photoBase64, member.name)
        holder.tvMemberName.text = member.name

        if (member.isHost) {
            holder.frameHostCrown.visibility = View.VISIBLE
            holder.ivAvatar.strokeWidth = 2 * context.resources.displayMetrics.density
            holder.tvMemberName.setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            holder.tvMemberName.setTypeface(null, Typeface.BOLD)
        } else {
            holder.frameHostCrown.visibility = View.GONE
            holder.ivAvatar.strokeWidth = 0f
            holder.tvMemberName.setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            holder.tvMemberName.setTypeface(null, Typeface.NORMAL)
        }

        holder.itemView.setOnClickListener { onMemberClick() }
    }

    override fun getItemCount(): Int = members.size

    fun updateMembers(newMembers: List<LobbyMemberUiItem>) {
        members = newMembers
        notifyDataSetChanged()
    }
}
