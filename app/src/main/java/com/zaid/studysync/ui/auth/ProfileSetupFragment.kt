package com.zaid.studysync.ui.auth

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.ListPopupWindow
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.button.MaterialButton
import com.google.android.material.imageview.ShapeableImageView
import com.zaid.studysync.R
import com.zaid.studysync.ui.main.MainActivity
import com.zaid.studysync.utils.AnchoredMenuItem
import com.zaid.studysync.utils.AnimationUtils
import com.zaid.studysync.utils.PreferenceManager
import com.zaid.studysync.utils.UiState
import com.zaid.studysync.utils.attachInputPolish
import com.zaid.studysync.utils.encodeImageToBase64
import com.zaid.studysync.utils.setLoadingState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ProfileSetupFragment : Fragment() {

    private val viewModel: AuthViewModel by viewModels()

    private lateinit var ivProfilePhoto: ShapeableImageView
    private lateinit var btnChangePhoto: View
    private lateinit var etDisplayName: EditText
    private lateinit var layoutAcademicYear: LinearLayout
    private lateinit var tvAcademicYear: TextView
    private lateinit var btnContinue: MaterialButton

    private val academicYears = listOf(
        "Freshman (Year 1)",
        "Sophomore (Year 2)",
        "Junior (Year 3)",
        "Senior (Year 4)",
        "Final Year",
        "Graduate"
    )

    private var encodedPhotoBase64: String? = null
    private var isEncodingPhoto: Boolean = false

    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            ivProfilePhoto.setPadding(0, 0, 0, 0)
            ivProfilePhoto.scaleType = ImageView.ScaleType.CENTER_CROP
            ivProfilePhoto.setImageURI(uri)
            encodeSelectedPhoto(uri)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_profile_setup, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        ivProfilePhoto = view.findViewById(R.id.ivProfilePhoto)
        btnChangePhoto = view.findViewById(R.id.btnChangePhoto)
        etDisplayName = view.findViewById(R.id.etDisplayName)
        layoutAcademicYear = view.findViewById(R.id.layoutAcademicYear)
        tvAcademicYear = view.findViewById(R.id.tvAcademicYear)
        btnContinue = view.findViewById(R.id.btnContinue)

        etDisplayName.attachInputPolish()
        AnimationUtils.applyColoredShadow(btnContinue, R.color.primary_indigo)

        val currentName = viewModel.getCurrentDisplayName()
        if (!currentName.isNullOrBlank() && etDisplayName.text.isNullOrBlank()) {
            etDisplayName.setText(currentName)
        }

        val openGallery: (View) -> Unit = {
            pickImageLauncher.launch("image/*")
        }
        ivProfilePhoto.setOnClickListener(openGallery)
        btnChangePhoto.setOnClickListener(openGallery)

        layoutAcademicYear.setOnClickListener {
            showAcademicYearDropdown()
        }

        btnContinue.setOnClickListener {
            attemptSaveProfile()
        }

        etDisplayName.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                attemptSaveProfile()
                true
            } else {
                false
            }
        }

        observeProfileState()
    }

    private fun encodeSelectedPhoto(uri: Uri) {
        viewLifecycleOwner.lifecycleScope.launch {
            isEncodingPhoto = true
            btnContinue.isEnabled = false
            val encoded = withContext(Dispatchers.IO) {
                requireContext().encodeImageToBase64(uri)
            }
            isEncodingPhoto = false
            if (viewModel.profileState.value !is UiState.Loading) {
                btnContinue.isEnabled = true
            }
            if (encoded != null) {
                encodedPhotoBase64 = encoded
            } else {
                Toast.makeText(
                    requireContext(),
                    "Could not process selected photo. Try another image.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun showAcademicYearDropdown() {
        val menuItems = academicYears.mapIndexed { idx, year ->
            AnchoredMenuItem(id = idx, title = year)
        }
        AnimationUtils.showAnchoredMenu(
            context = requireContext(),
            anchor = layoutAcademicYear,
            items = menuItems,
            alignEnd = false,
            matchAnchorWidth = true
        ) { selected ->
            tvAcademicYear.text = selected.title
        }
    }

    private fun attemptSaveProfile() {
        if (isEncodingPhoto) {
            Toast.makeText(requireContext(), "Processing photo, please wait...", Toast.LENGTH_SHORT).show()
            return
        }
        val fullName = etDisplayName.text.toString().trim()
        val academicYear = tvAcademicYear.text.toString().trim()

        if (fullName.isEmpty()) {
            etDisplayName.error = "Display name is required"
            etDisplayName.requestFocus()
            return
        }

        viewModel.saveProfile(
            fullName = fullName,
            academicYear = academicYear,
            photoBase64 = encodedPhotoBase64
        )
    }

    private fun observeProfileState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.profileState.collect { state ->
                    when (state) {
                        is UiState.Idle -> {
                            btnContinue.setLoadingState(false, "Continue")
                            btnContinue.isEnabled = !isEncodingPhoto
                        }
                        is UiState.Loading -> {
                            btnContinue.setLoadingState(true, "Continue")
                        }
                        is UiState.Success -> {
                            val user = viewModel.currentUserProfile
                            val uid = user?.uid?.ifEmpty { viewModel.getCurrentUserId().orEmpty() }
                                ?: viewModel.getCurrentUserId().orEmpty()
                            PreferenceManager(requireContext()).markProfileCompleted(
                                uid = uid,
                                fullName = user?.fullName ?: etDisplayName.text.toString().trim(),
                                academicYear = user?.academicYear ?: tvAcademicYear.text.toString().trim(),
                                email = user?.email ?: viewModel.getCurrentUserEmail().orEmpty(),
                                photoBase64 = user?.photoBase64 ?: encodedPhotoBase64.orEmpty()
                            )
                            viewModel.resetStates()
                            startActivity(Intent(requireContext(), MainActivity::class.java))
                            requireActivity().finish()
                        }
                        is UiState.Error -> {
                            btnContinue.setLoadingState(false, "Continue")
                            Toast.makeText(requireContext(), state.message, Toast.LENGTH_LONG).show()
                            viewModel.resetStates()
                        }
                    }
                }
            }
        }
    }
}
