package com.zaid.studysync.ui.notifications

import android.content.res.ColorStateList
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.imageview.ShapeableImageView
import com.zaid.studysync.R

sealed class NotificationRow {
    data class Header(val title: String) : NotificationRow()
    data class Item(
        val id: String,
        val relatedId: String,
        val title: String,
        val body: String,
        val timeAgo: String,
        val isInvite: Boolean = false,
        var isUnread: Boolean = false,
        val iconResId: Int? = null,
        val tileBgResId: Int? = null,
        val iconTintResId: Int? = null,
        val boldHighlight: String? = null,
        val indigoHighlight: String? = null
    ) : NotificationRow()
}

class NotificationAdapter(
    private val rows: MutableList<NotificationRow>,
    private val onJoinInvite: (NotificationRow.Item) -> Unit,
    private val onLaterInvite: (NotificationRow.Item) -> Unit,
    private val onCardClick: (NotificationRow.Item) -> Unit
) : RecyclerView.Adapter<NotificationAdapter.ViewHolder>() {

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val tvSection: TextView = itemView.findViewById(R.id.tvNotificationSection)
        val cardNotification: View = itemView.findViewById(R.id.cardNotification)
        val frameIcon: FrameLayout = itemView.findViewById(R.id.frameNotifIcon)
        val ivAvatar: ShapeableImageView = itemView.findViewById(R.id.ivNotifAvatar)
        val ivIcon: ImageView = itemView.findViewById(R.id.ivNotifIcon)
        val tvTitle: TextView = itemView.findViewById(R.id.tvNotifTitle)
        val tvTime: TextView = itemView.findViewById(R.id.tvNotifTime)
        val viewUnreadDot: View = itemView.findViewById(R.id.viewNotifUnreadDot)
        val tvBody: TextView = itemView.findViewById(R.id.tvNotifBody)
        val layoutActions: View = itemView.findViewById(R.id.layoutNotifActions)
        val btnJoinNow: MaterialButton = itemView.findViewById(R.id.btnNotifJoinNow)
        val btnLater: MaterialButton = itemView.findViewById(R.id.btnNotifLater)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_notification, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        when (val row = rows[position]) {
            is NotificationRow.Header -> {
                holder.tvSection.visibility = View.VISIBLE
                holder.tvSection.text = row.title
                holder.cardNotification.visibility = View.GONE
            }
            is NotificationRow.Item -> {
                val context = holder.itemView.context
                holder.tvSection.visibility = View.GONE
                holder.cardNotification.visibility = View.VISIBLE

                holder.cardNotification.setBackgroundResource(
                    if (row.isUnread) R.drawable.bg_notification_unread else R.drawable.bg_card_white_20
                )
                holder.viewUnreadDot.visibility = if (row.isUnread) View.VISIBLE else View.GONE

                holder.ivAvatar.visibility = View.GONE
                holder.ivIcon.visibility = View.VISIBLE
                if (row.tileBgResId != null) holder.frameIcon.setBackgroundResource(row.tileBgResId)
                if (row.iconResId != null) holder.ivIcon.setImageResource(row.iconResId)
                if (row.iconTintResId != null) {
                    ImageViewCompat.setImageTintList(
                        holder.ivIcon,
                        ColorStateList.valueOf(ContextCompat.getColor(context, row.iconTintResId))
                    )
                } else {
                    ImageViewCompat.setImageTintList(holder.ivIcon, null)
                }

                holder.tvTitle.visibility = View.VISIBLE
                holder.tvTitle.text = row.title
                holder.tvTitle.setTypeface(null, Typeface.BOLD)
                holder.tvTitle.textSize = 14f

                holder.tvTime.visibility = View.VISIBLE
                holder.tvTime.text = row.timeAgo

                holder.tvBody.visibility = View.VISIBLE
                holder.tvBody.text = buildStyledText(
                    row.body,
                    row.boldHighlight,
                    row.indigoHighlight,
                    ContextCompat.getColor(context, R.color.text_primary),
                    ContextCompat.getColor(context, R.color.primary_indigo_text_accent)
                )

                if (row.isInvite && row.relatedId.isNotBlank()) {
                    holder.layoutActions.visibility = View.VISIBLE
                    holder.btnJoinNow.setOnClickListener { onJoinInvite(row) }
                    holder.btnLater.setOnClickListener { onLaterInvite(row) }
                } else {
                    holder.layoutActions.visibility = View.GONE
                    holder.btnJoinNow.setOnClickListener(null)
                    holder.btnLater.setOnClickListener(null)
                }

                holder.cardNotification.setOnClickListener { onCardClick(row) }
            }
        }
    }

    override fun getItemCount(): Int = rows.size

    fun updateRows(newRows: List<NotificationRow>) {
        rows.clear()
        rows.addAll(newRows)
        notifyDataSetChanged()
    }

    fun getUnreadIds(): List<String> {
        return rows.mapNotNull { row ->
            if (row is NotificationRow.Item && row.isUnread) row.id else null
        }
    }

    private fun buildStyledText(
        fullText: String,
        boldPart: String?,
        indigoPart: String?,
        boldColor: Int,
        indigoColor: Int
    ): SpannableString {
        val spannable = SpannableString(fullText)
        if (!boldPart.isNullOrEmpty()) {
            val start = fullText.indexOf(boldPart)
            if (start >= 0) {
                spannable.setSpan(StyleSpan(Typeface.BOLD), start, start + boldPart.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                spannable.setSpan(ForegroundColorSpan(boldColor), start, start + boldPart.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        if (!indigoPart.isNullOrEmpty()) {
            val start = fullText.indexOf(indigoPart)
            if (start >= 0) {
                spannable.setSpan(StyleSpan(Typeface.BOLD), start, start + indigoPart.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                spannable.setSpan(ForegroundColorSpan(indigoColor), start, start + indigoPart.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        return spannable
    }
}
