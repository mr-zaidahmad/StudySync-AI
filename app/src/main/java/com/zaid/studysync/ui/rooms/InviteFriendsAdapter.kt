package com.zaid.studysync.ui.rooms

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.imageview.ShapeableImageView
import com.zaid.studysync.R
import com.zaid.studysync.data.model.User
import com.zaid.studysync.utils.loadProfileAvatar

data class InvitedFriendUiItem(
    val uid: String = "",
    val name: String = "",
    val photoBase64: String = "",
    val user: User = User(uid = uid, fullName = name, photoBase64 = photoBase64)
)

class InviteFriendsAdapter(
    private val friends: MutableList<InvitedFriendUiItem>,
    private val onRemoveClick: (InvitedFriendUiItem) -> Unit
) : RecyclerView.Adapter<InviteFriendsAdapter.ViewHolder>() {

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val ivAvatar: ShapeableImageView = itemView.findViewById(R.id.ivFriendAvatar)
        val tvName: TextView = itemView.findViewById(R.id.tvFriendName)
        val btnRemove: TextView = itemView.findViewById(R.id.btnRemoveFriend)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_invite_friend, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val friend = friends[position]
        holder.ivAvatar.loadProfileAvatar(friend.photoBase64, friend.name)
        holder.tvName.text = friend.name
        holder.btnRemove.setOnClickListener {
            onRemoveClick(friend)
        }
    }

    override fun getItemCount(): Int = friends.size

    fun addUser(user: User) {
        if (friends.any { it.uid == user.uid }) return
        friends.add(
            InvitedFriendUiItem(
                uid = user.uid,
                name = user.fullName.ifBlank { user.email.substringBefore("@") },
                photoBase64 = user.photoBase64,
                user = user
            )
        )
        notifyItemInserted(friends.size - 1)
    }

    fun removeFriend(friend: InvitedFriendUiItem) {
        val index = friends.indexOf(friend)
        if (index >= 0) {
            friends.removeAt(index)
            notifyItemRemoved(index)
        }
    }

    fun getInvitedUsers(): List<User> = friends.map { it.user }
}

class FriendSearchResultsAdapter(
    private val onUserClicked: (User) -> Unit
) : RecyclerView.Adapter<FriendSearchResultsAdapter.ViewHolder>() {

    private val results = mutableListOf<User>()

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val ivAvatar: ShapeableImageView = itemView.findViewById(R.id.ivSearchFriendAvatar)
        val tvName: TextView = itemView.findViewById(R.id.tvSearchFriendName)
        val tvYear: TextView = itemView.findViewById(R.id.tvSearchFriendYear)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_friend_search_result, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val user = results[position]
        val displayName = user.fullName.ifBlank { user.email.substringBefore("@") }
        holder.ivAvatar.loadProfileAvatar(user.photoBase64, displayName)
        holder.tvName.text = displayName
        holder.tvYear.text = user.academicYear.ifBlank { user.email }
        holder.itemView.setOnClickListener {
            onUserClicked(user)
        }
    }

    override fun getItemCount(): Int = results.size

    fun submitList(newResults: List<User>) {
        results.clear()
        results.addAll(newResults)
        notifyDataSetChanged()
    }
}
