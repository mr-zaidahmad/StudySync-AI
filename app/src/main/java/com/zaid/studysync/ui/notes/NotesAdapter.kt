package com.zaid.studysync.ui.notes

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.zaid.studysync.R
import com.zaid.studysync.utils.attachInteractiveCardTilt

data class NoteUiItem(
    val id: String = "",
    val roomId: String = "",
    val lectureTitle: String = "",
    val timestampSeconds: Int = 0,
    val timestamp: String = "",
    val dateLabel: String = "",
    val title: String = "",
    val content: String = ""
)

class NotesAdapter(
    private var items: List<NoteUiItem>,
    private val onNoteClick: (NoteUiItem) -> Unit
) : RecyclerView.Adapter<NotesAdapter.ViewHolder>() {

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val cardNoteItem: View = itemView.findViewById(R.id.cardNoteItem)
        val tvTimestamp: TextView = itemView.findViewById(R.id.tvNoteTimestamp)
        val tvDate: TextView = itemView.findViewById(R.id.tvNoteDate)
        val tvTitle: TextView = itemView.findViewById(R.id.tvNoteItemTitle)
        val tvSnippet: TextView = itemView.findViewById(R.id.tvNoteItemSnippet)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_note, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.tvTimestamp.text = item.timestamp
        holder.tvDate.text = item.dateLabel
        holder.tvTitle.text = item.title
        holder.tvSnippet.text = item.content
        holder.cardNoteItem.attachInteractiveCardTilt()
        holder.cardNoteItem.setOnClickListener { onNoteClick(item) }
    }

    override fun getItemCount(): Int = items.size

    fun updateItems(newItems: List<NoteUiItem>) {
        items = newItems
        notifyDataSetChanged()
    }
}
