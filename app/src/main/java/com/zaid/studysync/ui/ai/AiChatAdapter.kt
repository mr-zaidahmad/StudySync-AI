package com.zaid.studysync.ui.ai

import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.zaid.studysync.R
import com.zaid.studysync.utils.AnimationUtils

sealed class AiChatItem {
    data class User(
        val id: String,
        val text: String,
        val time: String
    ) : AiChatItem()

    data class Ai(
        val id: String,
        val question: String,
        val text: String,
        val isSaved: Boolean = false
    ) : AiChatItem()

    object Thinking : AiChatItem()
}

class AiChatAdapter(
    private val items: MutableList<AiChatItem>,
    private val onSaveToTimelineClick: (AiChatItem.Ai) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        private const val TYPE_USER = 0
        private const val TYPE_AI = 1
    }

    class UserViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val tvUserMessage: TextView = itemView.findViewById(R.id.tvUserMessage)
        val tvUserTime: TextView = itemView.findViewById(R.id.tvUserTime)
    }

    class AiViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val layoutAiRow: View = itemView.findViewById(R.id.layoutAiRow)
        val tvAiMessage: TextView = itemView.findViewById(R.id.tvAiMessage)
        val btnSaveToTimeline: View = itemView.findViewById(R.id.btnSaveToTimeline)
        val ivSaveIcon: ImageView = itemView.findViewById(R.id.ivSaveToTimelineIcon)
        val tvSaveLabel: TextView = itemView.findViewById(R.id.tvSaveToTimelineLabel)
        val layoutThinking: View = itemView.findViewById(R.id.layoutThinking)
    }

    override fun getItemViewType(position: Int): Int {
        return when (items[position]) {
            is AiChatItem.User -> TYPE_USER
            is AiChatItem.Ai, AiChatItem.Thinking -> TYPE_AI
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_USER) {
            UserViewHolder(inflater.inflate(R.layout.item_user_message, parent, false))
        } else {
            AiViewHolder(inflater.inflate(R.layout.item_ai_message, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = items[position]) {
            is AiChatItem.User -> {
                val vh = holder as UserViewHolder
                vh.tvUserMessage.text = item.text
                vh.tvUserTime.text = item.time
            }
            is AiChatItem.Ai -> {
                val vh = holder as AiViewHolder
                val context = vh.itemView.context
                vh.layoutAiRow.visibility = View.VISIBLE
                vh.btnSaveToTimeline.visibility = View.VISIBLE
                vh.layoutThinking.visibility = View.GONE

                vh.tvAiMessage.text = formatMarkdownToSpannable(item.text)

                if (item.isSaved) {
                    vh.tvSaveLabel.text = "Saved to Timeline"
                    vh.tvSaveLabel.setTextColor(
                        ContextCompat.getColor(context, R.color.accent_violet)
                    )
                    vh.btnSaveToTimeline.setBackgroundResource(R.drawable.bg_ai_explained_pill)
                    vh.btnSaveToTimeline.isEnabled = false
                    vh.btnSaveToTimeline.setOnClickListener(null)
                } else {
                    vh.tvSaveLabel.text = "Save to Doubt Timeline"
                    vh.tvSaveLabel.setTextColor(
                        ContextCompat.getColor(context, R.color.text_label)
                    )
                    vh.btnSaveToTimeline.setBackgroundResource(R.drawable.bg_outline_white_12)
                    vh.btnSaveToTimeline.isEnabled = true
                    vh.btnSaveToTimeline.setOnClickListener {
                        AnimationUtils.playLiquidSavePop(vh.btnSaveToTimeline, vh.ivSaveIcon)
                        onSaveToTimelineClick(item)
                    }
                }
            }
            is AiChatItem.Thinking -> {
                val vh = holder as AiViewHolder
                vh.layoutAiRow.visibility = View.GONE
                vh.btnSaveToTimeline.visibility = View.GONE
                vh.layoutThinking.visibility = View.VISIBLE
            }
        }
    }

    override fun getItemCount(): Int = items.size

    fun submitItems(newItems: List<AiChatItem>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    private fun formatMarkdownToSpannable(raw: String): CharSequence {
        val cleaned = raw
            .replace(Regex("(?m)^\\s*[*-]\\s+"), "• ")
            .trim()
        val builder = SpannableStringBuilder()
        var idx = 0
        while (idx < cleaned.length) {
            val open = cleaned.indexOf("**", idx)
            if (open < 0) {
                builder.append(cleaned.substring(idx).replace("`", ""))
                break
            }
            if (open > idx) {
                builder.append(cleaned.substring(idx, open).replace("`", ""))
            }
            val close = cleaned.indexOf("**", open + 2)
            if (close < 0) {
                builder.append(cleaned.substring(open + 2).replace("`", ""))
                break
            }
            val term = cleaned.substring(open + 2, close).replace("`", "")
            val spanStart = builder.length
            builder.append(term)
            val spanEnd = builder.length
            builder.setSpan(StyleSpan(Typeface.BOLD), spanStart, spanEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            builder.setSpan(UnderlineSpan(), spanStart, spanEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            idx = close + 2
        }
        return builder
    }
}
