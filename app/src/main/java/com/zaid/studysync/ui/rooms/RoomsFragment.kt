package com.zaid.studysync.ui.rooms

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.zaid.studysync.R
import com.zaid.studysync.data.model.StudyRoom
import com.zaid.studysync.ui.common.EmptyStateView
import com.zaid.studysync.ui.session.RoomActivity
import com.zaid.studysync.utils.Constants
import com.zaid.studysync.utils.UiState
import kotlinx.coroutines.launch

class RoomsFragment : Fragment() {

    private val viewModel: RoomsViewModel by viewModels()

    private lateinit var tabActive: TextView
    private lateinit var tabPastSessions: TextView
    private lateinit var etSearchRooms: EditText
    private lateinit var rvRooms: RecyclerView
    private lateinit var emptyRooms: EmptyStateView
    private lateinit var adapter: RoomsAdapter

    private var showActive = true
    private var activeList: List<StudyRoom> = emptyList()
    private var pastList: List<StudyRoom> = emptyList()
    private var activeState: UiState<List<StudyRoom>> = UiState.Loading
    private var pastState: UiState<List<StudyRoom>> = UiState.Loading

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_rooms, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        tabActive = view.findViewById(R.id.tabActive)
        tabPastSessions = view.findViewById(R.id.tabPastSessions)
        etSearchRooms = view.findViewById(R.id.etSearchRooms)
        rvRooms = view.findViewById(R.id.rvRooms)
        emptyRooms = view.findViewById(R.id.emptyRooms)

        adapter = RoomsAdapter(emptyList()) { room ->
            val intent = Intent(requireContext(), RoomActivity::class.java).apply {
                putExtra(RoomActivity.EXTRA_ROOM_ID, room.id)
                putExtra(RoomActivity.EXTRA_ROOM_TITLE, room.title)
                putExtra(RoomActivity.EXTRA_ROOM_CODE, room.code)
                putExtra(
                    RoomActivity.EXTRA_START_IN_PLAYER,
                    room.status == Constants.ROOM_STATUS_LIVE
                )
            }
            startActivity(intent)
        }
        rvRooms.layoutManager = LinearLayoutManager(requireContext())
        rvRooms.adapter = adapter

        tabActive.setOnClickListener {
            if (!showActive) {
                showActive = true
                updateTabsUi()
                renderCurrentTab()
            }
        }

        tabPastSessions.setOnClickListener {
            if (showActive) {
                showActive = false
                updateTabsUi()
                renderCurrentTab()
            }
        }

        etSearchRooms.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                renderCurrentTab()
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        viewModel.startObservingRooms()
        observeRooms()
    }

    private fun observeRooms() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.activeRoomsState.collect { state ->
                        activeState = state
                        if (state is UiState.Success) {
                            activeList = state.data
                        }
                        if (showActive) renderCurrentTab()
                    }
                }

                launch {
                    viewModel.pastRoomsState.collect { state ->
                        pastState = state
                        if (state is UiState.Success) {
                            pastList = state.data
                        }
                        if (!showActive) renderCurrentTab()
                    }
                }
            }
        }
    }

    private fun updateTabsUi() {
        val activeTextColor = ContextCompat.getColor(requireContext(), R.color.text_primary)
        val inactiveTextColor = ContextCompat.getColor(requireContext(), R.color.text_secondary)

        if (showActive) {
            tabActive.setBackgroundResource(R.drawable.bg_segmented_active)
            tabActive.elevation = 2f
            tabActive.setTextColor(activeTextColor)

            tabPastSessions.background = null
            tabPastSessions.elevation = 0f
            tabPastSessions.setTextColor(inactiveTextColor)
        } else {
            tabPastSessions.setBackgroundResource(R.drawable.bg_segmented_active)
            tabPastSessions.elevation = 2f
            tabPastSessions.setTextColor(activeTextColor)

            tabActive.background = null
            tabActive.elevation = 0f
            tabActive.setTextColor(inactiveTextColor)
        }
    }

    private fun renderCurrentTab() {
        val currentState = if (showActive) activeState else pastState
        when (currentState) {
            is UiState.Loading, is UiState.Idle -> {
                rvRooms.visibility = View.GONE
                emptyRooms.showLoading("Loading rooms...")
                return
            }
            is UiState.Error -> {
                rvRooms.visibility = View.GONE
                emptyRooms.showError(
                    message = currentState.message,
                    onRetryClick = { viewModel.retryRooms() }
                )
                return
            }
            is UiState.Success -> Unit
        }

        val query = etSearchRooms.text.toString().trim().lowercase()
        val source = if (showActive) activeList else pastList
        val filtered = if (query.isEmpty()) {
            source
        } else {
            source.filter { it.name.lowercase().contains(query) }
        }

        val uiItems = filtered.map { room ->
            val count = room.memberIds.size
            val memberLabel = "$count student${if (count == 1) "" else "s"}"
            val subtitle = if (room.status != Constants.ROOM_STATUS_ENDED) {
                "$memberLabel • Code ${room.code}"
            } else {
                "Host: ${room.hostName.ifBlank { "Unknown" }} • $memberLabel"
            }
            RoomUiItem(
                id = room.id,
                title = room.name,
                subtitle = subtitle,
                status = room.status,
                code = room.code,
                isActive = room.status != Constants.ROOM_STATUS_ENDED
            )
        }
        adapter.updateItems(uiItems)

        if (uiItems.isEmpty()) {
            rvRooms.visibility = View.GONE
            if (showActive) {
                emptyRooms.showEmpty(
                    iconResId = R.drawable.ic_layers,
                    title = if (query.isEmpty()) "No active rooms" else "No matching rooms",
                    message = if (query.isEmpty()) {
                        "You haven't joined any rooms yet. Create or join one to get started"
                    } else {
                        "No rooms match \"$query\""
                    },
                    actionText = if (query.isEmpty()) "Create Room" else null,
                    onActionClick = if (query.isEmpty()) {
                        { findNavController().navigate(R.id.createRoomFragment) }
                    } else null
                )
            } else {
                emptyRooms.showEmpty(
                    iconResId = R.drawable.ic_clock,
                    title = if (query.isEmpty()) "No past sessions yet" else "No matching sessions",
                    message = if (query.isEmpty()) {
                        "Completed study sessions will appear here"
                    } else {
                        "No sessions match \"$query\""
                    }
                )
            }
        } else {
            emptyRooms.hide()
            rvRooms.visibility = View.VISIBLE
        }
    }
}
