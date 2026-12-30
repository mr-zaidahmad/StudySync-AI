package com.zaid.studysync.ui.profile

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.google.android.material.imageview.ShapeableImageView
import com.zaid.studysync.R
import com.zaid.studysync.data.repository.AuthRepository
import com.zaid.studysync.ui.auth.AuthActivity
import com.zaid.studysync.ui.main.MainActivity
import com.zaid.studysync.utils.PreferenceManager
import com.zaid.studysync.utils.UiState
import com.zaid.studysync.utils.loadProfileAvatar
import kotlinx.coroutines.launch

class ProfileFragment : Fragment() {

    private val viewModel: ProfileViewModel by viewModels()

    private lateinit var ivProfileAvatar: ShapeableImageView
    private lateinit var tvProfileName: TextView
    private lateinit var tvProfileSubtitle: TextView
    private lateinit var tvProfileRoomsCount: TextView
    private lateinit var tvProfileNotesCount: TextView
    private lateinit var tvProfileDoubtsCount: TextView

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_profile, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        ivProfileAvatar = view.findViewById(R.id.ivProfileAvatar)
        tvProfileName = view.findViewById(R.id.tvProfileName)
        tvProfileSubtitle = view.findViewById(R.id.tvProfileSubtitle)
        tvProfileRoomsCount = view.findViewById(R.id.tvProfileRoomsCount)
        tvProfileNotesCount = view.findViewById(R.id.tvProfileNotesCount)
        tvProfileDoubtsCount = view.findViewById(R.id.tvProfileDoubtsCount)

        val prefs = PreferenceManager(requireContext())
        bindUserHeader(
            fullName = prefs.getUserName(),
            academicYear = prefs.getAcademicYear(),
            photoBase64 = prefs.getPhotoBase64()
        )

        val openEditProfile: (View) -> Unit = {
            findNavController().navigate(R.id.action_profile_to_editProfile)
        }
        view.findViewById<View>(R.id.frameProfileAvatar).setOnClickListener(openEditProfile)
        view.findViewById<View>(R.id.btnEditProfileBadge).setOnClickListener(openEditProfile)

        view.findViewById<View>(R.id.cardStatRooms).setOnClickListener {
            (activity as? MainActivity)?.selectTab(R.id.roomsFragment)
        }

        view.findViewById<View>(R.id.cardStatNotes).setOnClickListener {
            findNavController().navigate(R.id.action_profile_to_notes)
        }

        view.findViewById<View>(R.id.cardStatDoubts).setOnClickListener {
            (activity as? MainActivity)?.selectTab(R.id.doubtTimelineFragment)
        }

        view.findViewById<View>(R.id.rowMyStudyRooms).setOnClickListener {
            (activity as? MainActivity)?.selectTab(R.id.roomsFragment)
        }

        view.findViewById<View>(R.id.rowMyDoubts).setOnClickListener {
            (activity as? MainActivity)?.selectTab(R.id.doubtTimelineFragment)
        }

        view.findViewById<View>(R.id.rowSettings).setOnClickListener {
            findNavController().navigate(R.id.action_profile_to_settings)
        }

        view.findViewById<View>(R.id.rowLogOut).setOnClickListener {
            AuthRepository().signOut()
            PreferenceManager(requireContext()).clearUserSession()
            val intent = Intent(requireContext(), AuthActivity::class.java).apply {
                putExtra(AuthActivity.EXTRA_START_DESTINATION, R.id.loginFragment)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            startActivity(intent)
            requireActivity().finish()
        }

        viewModel.startObservingProfile()
        observeProfile()
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshCounts()
    }

    private fun bindUserHeader(fullName: String, academicYear: String, photoBase64: String) {
        val cleanName = fullName.trim().ifEmpty { "Student" }
        tvProfileName.text = cleanName.uppercase()
        tvProfileSubtitle.text = academicYear.trim()
        ivProfileAvatar.loadProfileAvatar(photoBase64, cleanName)
    }

    private fun observeProfile() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.userState.collect { state ->
                        when (state) {
                            is UiState.Success -> {
                                val user = state.data ?: return@collect
                                PreferenceManager(requireContext()).apply {
                                    saveUserName(user.fullName)
                                    saveAcademicYear(user.academicYear)
                                    savePhotoBase64(user.photoBase64)
                                }
                                bindUserHeader(
                                    fullName = user.fullName,
                                    academicYear = user.academicYear,
                                    photoBase64 = user.photoBase64
                                )
                            }
                            is UiState.Error -> {
                                Toast.makeText(requireContext(), state.message, Toast.LENGTH_SHORT).show()
                            }
                            else -> Unit
                        }
                    }
                }

                launch {
                    viewModel.statsState.collect { state ->
                        if (state is UiState.Success) {
                            val stats = state.data
                            tvProfileRoomsCount.text = stats.roomsCount.toString()
                            tvProfileNotesCount.text = stats.notesCount.toString()
                            tvProfileDoubtsCount.text = stats.doubtsCount.toString()
                        }
                    }
                }
            }
        }
    }
}
