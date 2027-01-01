package com.zaid.studysync.ui.notifications

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.zaid.studysync.R
import com.zaid.studysync.ui.common.EmptyStateView
import com.zaid.studysync.ui.common.SkeletonListView
import com.zaid.studysync.ui.session.RoomActivity
import com.zaid.studysync.utils.AnimationUtils
import com.zaid.studysync.utils.Constants
import com.zaid.studysync.utils.TimeFormatter
import com.zaid.studysync.utils.UiState
import kotlinx.coroutines.launch

class NotificationsFragment : Fragment() {

    private val viewModel: NotificationsViewModel by viewModels()

    private lateinit var rvNotifications: RecyclerView
    private lateinit var skeletonNotifications: SkeletonListView
    private lateinit var emptyNotifications: EmptyStateView
    private lateinit var adapter: NotificationAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_notifications, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        rvNotifications = view.findViewById(R.id.rvNotifications)
        skeletonNotifications = view.findViewById(R.id.skeletonNotifications)
        emptyNotifications = view.findViewById(R.id.emptyNotifications)

        skeletonNotifications.configure(SkeletonListView.CardPreset.NOTIFICATION, 4)

        adapter = NotificationAdapter(
            rows = mutableListOf(),
            onJoinInvite = { item ->
                viewModel.joinRoomFromInvite(item.id, item.relatedId)
            },
            onLaterInvite = { item ->
                viewModel.markAsRead(item.id)
            },
            onCardClick = { item ->
                if (item.isUnread) {
                    viewModel.markAsRead(item.id)
                }
            }
        )

        rvNotifications.layoutManager = LinearLayoutManager(requireContext())
        rvNotifications.adapter = adapter

        view.findViewById<View>(R.id.btnMarkAllRead).setOnClickListener {
            val unreadIds = adapter.getUnreadIds()
            if (unreadIds.isNotEmpty()) {
                viewModel.markAllAsRead(unreadIds)
                Toast.makeText(requireContext(), "All notifications marked as read", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(requireContext(), "All notifications are already read", Toast.LENGTH_SHORT).show()
            }
        }

        viewModel.startObserving()
        observeStates()
    }

    private fun observeStates() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.notificationsState.collect { state ->
                        when (state) {
                            is UiState.Loading, is UiState.Idle -> {
                                AnimationUtils.crossFadeVisibility(
                                    showView = skeletonNotifications,
                                    rvNotifications,
                                    emptyNotifications
                                )
                            }
                            is UiState.Error -> {
                                emptyNotifications.showError(
                                    message = state.message,
                                    onRetryClick = { viewModel.retry() }
                                )
                                AnimationUtils.crossFadeVisibility(
                                    showView = emptyNotifications,
                                    skeletonNotifications,
                                    rvNotifications
                                )
                            }
                            is UiState.Success -> {
                                val list = state.data
                                if (list.isEmpty()) {
                                    emptyNotifications.showEmpty(
                                        iconResId = R.drawable.ic_bell,
                                        title = "No notifications yet",
                                        message = "Study room invites and updates will appear here."
                                    )
                                    adapter.updateRows(emptyList())
                                    AnimationUtils.crossFadeVisibility(
                                        showView = emptyNotifications,
                                        skeletonNotifications,
                                        rvNotifications
                                    )
                                } else {
                                    val unread = list.filter { !it.read }
                                    val earlier = list.filter { it.read }
                                    val rows = mutableListOf<NotificationRow>()

                                    if (unread.isNotEmpty()) {
                                        rows.add(NotificationRow.Header("NEW"))
                                        unread.forEach { n -> rows.add(mapToUiRow(n)) }
                                    }
                                    if (earlier.isNotEmpty()) {
                                        rows.add(NotificationRow.Header("EARLIER"))
                                        earlier.forEach { n -> rows.add(mapToUiRow(n)) }
                                    }
                                    adapter.updateRows(rows)
                                    AnimationUtils.crossFadeVisibility(
                                        showView = rvNotifications,
                                        skeletonNotifications,
                                        emptyNotifications
                                    )
                                }
                            }
                        }
                    }
                }

                launch {
                    viewModel.joinInviteState.collect { state ->
                        when (state) {
                            is UiState.Loading -> {
                                Toast.makeText(requireContext(), "Joining study room...", Toast.LENGTH_SHORT).show()
                            }
                            is UiState.Success -> {
                                val room = state.data
                                viewModel.resetJoinInviteState()
                                val intent = Intent(requireContext(), RoomActivity::class.java).apply {
                                    putExtra(RoomActivity.EXTRA_ROOM_ID, room.id)
                                    putExtra(RoomActivity.EXTRA_ROOM_TITLE, room.name)
                                    putExtra(RoomActivity.EXTRA_ROOM_CODE, room.code)
                                    putExtra(
                                        RoomActivity.EXTRA_START_IN_PLAYER,
                                        room.status == Constants.ROOM_STATUS_LIVE
                                    )
                                }
                                startActivity(intent)
                            }
                            is UiState.Error -> {
                                Toast.makeText(requireContext(), state.message, Toast.LENGTH_LONG).show()
                                viewModel.resetJoinInviteState()
                            }
                            is UiState.Idle -> Unit
                        }
                    }
                }
            }
        }
    }

    private fun mapToUiRow(n: com.zaid.studysync.data.model.AppNotification): NotificationRow.Item {
        val isInvite = n.type == Constants.NOTIF_TYPE_INVITE
        val isAi = n.type == Constants.NOTIF_TYPE_AI_REPLY
        return NotificationRow.Item(
            id = n.id,
            relatedId = n.relatedId,
            title = n.title.ifBlank { "StudySync Update" },
            body = n.message,
            timeAgo = TimeFormatter.formatRelativeTime(n.createdAt),
            isInvite = isInvite,
            isUnread = !n.read,
            iconResId = when {
                isInvite -> R.drawable.ic_nav_rooms
                isAi -> R.drawable.ic_ai_spark
                else -> R.drawable.ic_bell
            },
            tileBgResId = when {
                isInvite -> R.drawable.bg_icon_tile_indigo
                isAi -> R.drawable.bg_resource_label
                else -> R.drawable.bg_icon_tile_emerald
            },
            iconTintResId = when {
                isInvite -> R.color.primary_indigo_text_accent
                isAi -> R.color.accent_violet
                else -> R.color.secondary_emerald
            }
        )
    }
}
