package com.zaid.studysync.ui.session

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.imageview.ShapeableImageView
import com.zaid.studysync.R
import com.zaid.studysync.utils.loadProfileAvatar

data class ChatMessageUiItem(
    val id: String = "",
    val senderName: String = "",
    val photoBase64: String = "",
    val timestamp: String = "",
    val message: String = "",
    val nameColorResId: Int = R.color.primary_indigo_text_accent
)

class ChatAdapter(
    private val items: MutableList<ChatMessageUiItem>
) : RecyclerView.Adapter<ChatAdapter.ViewHolder>() {

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val ivAvatar: ShapeableImageView = itemView.findViewById(R.id.ivChatAvatar)
        val tvSender: TextView = itemView.findViewById(R.id.tvChatSender)
        val tvTime: TextView = itemView.findViewById(R.id.tvChatTime)
        val tvBody: TextView = itemView.findViewById(R.id.tvChatBody)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_chat_message, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.ivAvatar.loadProfileAvatar(item.photoBase64, item.senderName)
        holder.tvSender.text = item.senderName
        holder.tvSender.setTextColor(ContextCompat.getColor(holder.itemView.context, item.nameColorResId))
        holder.tvTime.text = item.timestamp
        holder.tvBody.text = item.message
    }

    override fun getItemCount(): Int = items.size

    fun submitMessages(newMessages: List<ChatMessageUiItem>) {
        items.clear()
        items.addAll(newMessages)
        notifyDataSetChanged()
    }
}
