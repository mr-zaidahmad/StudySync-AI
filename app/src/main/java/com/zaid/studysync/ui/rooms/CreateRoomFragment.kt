package com.zaid.studysync.ui.rooms

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.android.material.button.MaterialButton
import com.zaid.studysync.R
import com.zaid.studysync.data.repository.YouTubePreview
import com.zaid.studysync.ui.session.RoomActivity
import com.zaid.studysync.utils.AnimationUtils
import com.zaid.studysync.utils.UiState
import com.zaid.studysync.utils.attachInputPolish
import com.zaid.studysync.utils.extractYouTubeVideoId
import com.zaid.studysync.utils.setLoadingState
import kotlinx.coroutines.launch

class CreateRoomFragment : Fragment() {

    private val viewModel: RoomsViewModel by viewModels()

    private lateinit var btnBack: View
    private lateinit var etRoomName: EditText
    private lateinit var etLectureUrl: EditText
    private lateinit var btnPreviewVideo: TextView
    private lateinit var frameVideoPreview: View
    private lateinit var ivLecturePreview: ImageView
    private lateinit var viewPreviewPlayBadge: View
    private lateinit var progressPreview: ProgressBar
    private lateinit var tvPreviewVideoTitle: TextView
    private lateinit var etSearchFriends: EditText
    private lateinit var rvFriendSearchResults: RecyclerView
    private lateinit var rvInvitedFriends: RecyclerView
    private lateinit var btnCreateStudyRoom: MaterialButton

    private lateinit var friendsAdapter: InviteFriendsAdapter
    private lateinit var searchResultsAdapter: FriendSearchResultsAdapter

    private var cachedPreview: YouTubePreview? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_create_room, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        btnBack = view.findViewById(R.id.btnBackCreateRoom)
        etRoomName = view.findViewById(R.id.etRoomName)
        etLectureUrl = view.findViewById(R.id.etLectureUrl)
        btnPreviewVideo = view.findViewById(R.id.btnPreviewVideo)
        frameVideoPreview = view.findViewById(R.id.frameVideoPreview)
        ivLecturePreview = view.findViewById(R.id.ivLecturePreview)
        viewPreviewPlayBadge = view.findViewById(R.id.viewPreviewPlayBadge)
        progressPreview = view.findViewById(R.id.progressPreview)
        tvPreviewVideoTitle = view.findViewById(R.id.tvPreviewVideoTitle)
        etSearchFriends = view.findViewById(R.id.etSearchFriends)
        rvFriendSearchResults = view.findViewById(R.id.rvFriendSearchResults)
        rvInvitedFriends = view.findViewById(R.id.rvInvitedFriends)
        btnCreateStudyRoom = view.findViewById(R.id.btnCreateStudyRoom)

        etRoomName.attachInputPolish()
        etLectureUrl.attachInputPolish()
        etSearchFriends.attachInputPolish()
        AnimationUtils.applyColoredShadow(btnCreateStudyRoom, R.color.primary_indigo)

        friendsAdapter = InviteFriendsAdapter(mutableListOf()) { friend ->
            friendsAdapter.removeFriend(friend)
        }
        rvInvitedFriends.layoutManager =
            LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false)
        rvInvitedFriends.adapter = friendsAdapter

        searchResultsAdapter = FriendSearchResultsAdapter { user ->
            friendsAdapter.addUser(user)
            etSearchFriends.setText("")
            rvFriendSearchResults.visibility = View.GONE
            searchResultsAdapter.submitList(emptyList())
        }
        rvFriendSearchResults.layoutManager = LinearLayoutManager(requireContext())
        rvFriendSearchResults.adapter = searchResultsAdapter

        btnBack.setOnClickListener {
            findNavController().navigateUp()
        }

        etLectureUrl.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                if (cachedPreview != null || tvPreviewVideoTitle.visibility == View.VISIBLE) {
                    resetVideoPreviewUi()
                    viewModel.clearPreview()
                }
            }
        })

        etSearchFriends.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                val query = s?.toString().orEmpty().trim()
                if (query.length < 2) {
                    rvFriendSearchResults.visibility = View.GONE
                    searchResultsAdapter.submitList(emptyList())
                } else {
                    viewModel.searchFriends(query)
                }
            }
        })

        val triggerPreview = {
            val url = etLectureUrl.text.toString().trim()
            val videoId = url.extractYouTubeVideoId()
            if (url.isEmpty()) {
                etLectureUrl.error = "Enter a YouTube URL to preview"
                etLectureUrl.requestFocus()
            } else if (videoId == null) {
                etLectureUrl.error = "Invalid YouTube link. Paste a youtube.com or youtu.be link"
                etLectureUrl.requestFocus()
            } else {
                etLectureUrl.error = null
                viewModel.fetchYouTubePreview(requireContext(), url)
            }
        }

        btnPreviewVideo.setOnClickListener { triggerPreview() }
        frameVideoPreview.setOnClickListener { triggerPreview() }

        btnCreateStudyRoom.setOnClickListener {
            val roomName = etRoomName.text.toString().trim()
            val url = etLectureUrl.text.toString().trim()
            if (roomName.length < 3) {
                etRoomName.error = "Room name must be at least 3 characters"
                etRoomName.requestFocus()
                return@setOnClickListener
            }
            if (url.extractYouTubeVideoId() == null) {
                etLectureUrl.error = "Enter a valid YouTube video URL"
                etLectureUrl.requestFocus()
                return@setOnClickListener
            }
            etRoomName.error = null
            etLectureUrl.error = null
            viewModel.createStudyRoom(
                context = requireContext(),
                roomName = roomName,
                rawVideoUrl = url,
                cachedPreview = cachedPreview,
                invitedUsers = friendsAdapter.getInvitedUsers()
            )
        }

        observeStates()
    }

    private fun resetVideoPreviewUi() {
        cachedPreview = null
        Glide.with(this).clear(ivLecturePreview)
        ivLecturePreview.setImageDrawable(null)
        tvPreviewVideoTitle.visibility = View.GONE
        tvPreviewVideoTitle.text = ""
        viewPreviewPlayBadge.visibility = View.VISIBLE
        progressPreview.visibility = View.GONE
    }

    private fun observeStates() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.previewState.collect { state ->
                        when (state) {
                            is UiState.Idle -> {
                                progressPreview.visibility = View.GONE
                                btnPreviewVideo.isEnabled = true
                                btnPreviewVideo.text = "Preview"
                            }
                            is UiState.Loading -> {
                                progressPreview.visibility = View.VISIBLE
                                viewPreviewPlayBadge.visibility = View.GONE
                                btnPreviewVideo.isEnabled = false
                                btnPreviewVideo.text = "..."
                            }
                            is UiState.Success -> {
                                progressPreview.visibility = View.GONE
                                viewPreviewPlayBadge.visibility = View.VISIBLE
                                btnPreviewVideo.isEnabled = true
                                btnPreviewVideo.text = "Preview"

                                val preview = state.data
                                cachedPreview = preview
                                tvPreviewVideoTitle.text = preview.title
                                tvPreviewVideoTitle.visibility = View.VISIBLE
                                Glide.with(this@CreateRoomFragment)
                                    .load(preview.thumbnailUrl)
                                    .centerCrop()
                                    .into(ivLecturePreview)
                            }
                            is UiState.Error -> {
                                progressPreview.visibility = View.GONE
                                viewPreviewPlayBadge.visibility = View.VISIBLE
                                btnPreviewVideo.isEnabled = true
                                btnPreviewVideo.text = "Preview"
                                Toast.makeText(requireContext(), state.message, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }

                launch {
                    viewModel.friendSearchState.collect { state ->
                        when (state) {
                            is UiState.Success -> {
                                val alreadyInvited = friendsAdapter.getInvitedUsers().map { it.uid }.toSet()
                                val filtered = state.data.filter { it.uid !in alreadyInvited }
                                searchResultsAdapter.submitList(filtered)
                                rvFriendSearchResults.visibility =
                                    if (filtered.isEmpty()) View.GONE else View.VISIBLE
                            }
                            is UiState.Error -> {
                                rvFriendSearchResults.visibility = View.GONE
                                searchResultsAdapter.submitList(emptyList())
                            }
                            else -> Unit
                        }
                    }
                }

                launch {
                    viewModel.createRoomState.collect { state ->
                        when (state) {
                            is UiState.Idle -> {
                                btnCreateStudyRoom.setLoadingState(false, "Create Study Room")
                            }
                            is UiState.Loading -> {
                                btnCreateStudyRoom.setLoadingState(true, "Create Study Room")
                            }
                            is UiState.Success -> {
                                val room = state.data
                                btnCreateStudyRoom.setLoadingState(false, "Create Study Room")
                                viewModel.resetCreateRoomState()

                                val intent = Intent(requireContext(), RoomActivity::class.java).apply {
                                    putExtra(RoomActivity.EXTRA_ROOM_ID, room.id)
                                    putExtra(RoomActivity.EXTRA_ROOM_TITLE, room.name)
                                    putExtra(RoomActivity.EXTRA_ROOM_CODE, room.code)
                                    putExtra(RoomActivity.EXTRA_START_IN_PLAYER, false)
                                }
                                startActivity(intent)
                                findNavController().navigateUp()
                            }
                            is UiState.Error -> {
                                btnCreateStudyRoom.setLoadingState(false, "Create Study Room")
                                Toast.makeText(requireContext(), state.message, Toast.LENGTH_LONG).show()
                                viewModel.resetCreateRoomState()
                            }
                        }
                    }
                }
            }
        }
    }
}
