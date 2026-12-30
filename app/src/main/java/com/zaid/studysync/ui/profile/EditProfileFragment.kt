package com.zaid.studysync.ui.profile

import android.app.AlertDialog
import android.content.res.ColorStateList
import android.graphics.Typeface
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
import androidx.navigation.fragment.findNavController
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.imageview.ShapeableImageView
import com.zaid.studysync.R
import com.zaid.studysync.utils.PreferenceManager
import com.zaid.studysync.utils.UiState
import com.zaid.studysync.utils.encodeImageToBase64
import com.zaid.studysync.utils.loadProfileAvatar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class EditProfileFragment : Fragment() {

    private val viewModel: ProfileViewModel by viewModels()

    private lateinit var ivEditProfilePhoto: ShapeableImageView
    private lateinit var etEditDisplayName: EditText
    private lateinit var layoutEditAcademicYear: LinearLayout
    private lateinit var tvEditAcademicYear: TextView
    private lateinit var chipGroupSubjects: ChipGroup
    private lateinit var btnSaveProfileChanges: MaterialButton

    private val academicYears = listOf(
        "Freshman (Year 1)",
        "Sophomore (Year 2)",
        "Junior (Year 3)",
        "Senior (Year 4)",
        "Final Year",
        "Graduate"
    )

    private val subjects = mutableListOf<String>()
    private var currentPhotoBase64: String = ""
    private var isEncodingPhoto: Boolean = false
    private var hasBoundInitialUser: Boolean = false

    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            ivEditProfilePhoto.setPadding(0, 0, 0, 0)
            ivEditProfilePhoto.scaleType = ImageView.ScaleType.CENTER_CROP
            ivEditProfilePhoto.setImageURI(uri)
            encodeSelectedPhoto(uri)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_edit_profile, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        ivEditProfilePhoto = view.findViewById(R.id.ivEditProfilePhoto)
        etEditDisplayName = view.findViewById(R.id.etEditDisplayName)
        layoutEditAcademicYear = view.findViewById(R.id.layoutEditAcademicYear)
        tvEditAcademicYear = view.findViewById(R.id.tvEditAcademicYear)
        chipGroupSubjects = view.findViewById(R.id.chipGroupSubjects)
        btnSaveProfileChanges = view.findViewById(R.id.btnSaveProfileChanges)

        val prefs = PreferenceManager(requireContext())
        if (prefs.getUserName().isNotEmpty()) {
            etEditDisplayName.setText(prefs.getUserName())
        }
        tvEditAcademicYear.text = prefs.getAcademicYear().ifBlank { academicYears.first() }
        currentPhotoBase64 = prefs.getPhotoBase64()
        ivEditProfilePhoto.loadProfileAvatar(
            currentPhotoBase64,
            prefs.getUserName().ifBlank { "Student" }
        )

        view.findViewById<View>(R.id.btnBackEditProfile).setOnClickListener {
            findNavController().navigateUp()
        }

        val openGallery: (View) -> Unit = {
            pickImageLauncher.launch("image/*")
        }
        view.findViewById<View>(R.id.frameEditAvatar).setOnClickListener(openGallery)
        view.findViewById<View>(R.id.tvChangePhoto).setOnClickListener(openGallery)

        layoutEditAcademicYear.setOnClickListener {
            showAcademicYearDropdown()
        }

        btnSaveProfileChanges.setOnClickListener {
            saveChanges()
        }

        renderSubjectChips()
        viewModel.loadUserOnce()
        observeStates()
    }

    private fun encodeSelectedPhoto(uri: Uri) {
        viewLifecycleOwner.lifecycleScope.launch {
            isEncodingPhoto = true
            btnSaveProfileChanges.isEnabled = false
            btnSaveProfileChanges.text = "Processing Photo..."
            val encoded = withContext(Dispatchers.IO) {
                requireContext().encodeImageToBase64(uri)
            }
            isEncodingPhoto = false
            btnSaveProfileChanges.isEnabled = true
            btnSaveProfileChanges.text = "Save Changes"
            if (encoded != null) {
                currentPhotoBase64 = encoded
            } else {
                Toast.makeText(
                    requireContext(),
                    "Could not process image. Please choose another photo.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun saveChanges() {
        if (isEncodingPhoto) {
            Toast.makeText(requireContext(), "Still processing photo, please wait...", Toast.LENGTH_SHORT).show()
            return
        }
        val name = etEditDisplayName.text.toString().trim()
        val year = tvEditAcademicYear.text.toString().trim().ifBlank { academicYears.first() }
        if (name.isEmpty()) {
            etEditDisplayName.error = "Display name is required"
            etEditDisplayName.requestFocus()
            return
        }
        etEditDisplayName.error = null
        viewModel.saveProfileChanges(
            fullName = name,
            academicYear = year,
            subjects = subjects.toList(),
            photoBase64 = currentPhotoBase64
        )
    }

    private fun observeStates() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.userState.collect { state ->
                        when (state) {
                            is UiState.Success -> {
                                if (hasBoundInitialUser) return@collect
                                val user = state.data ?: return@collect
                                hasBoundInitialUser = true
                                etEditDisplayName.setText(user.fullName)
                                tvEditAcademicYear.text = user.academicYear.ifBlank { academicYears.first() }
                                subjects.clear()
                                subjects.addAll(user.subjects)
                                renderSubjectChips()
                                currentPhotoBase64 = user.photoBase64
                                ivEditProfilePhoto.loadProfileAvatar(
                                    currentPhotoBase64,
                                    user.fullName.ifBlank { "Student" }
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
                    viewModel.updateProfileState.collect { state ->
                        when (state) {
                            is UiState.Idle -> {
                                btnSaveProfileChanges.isEnabled = !isEncodingPhoto
                                btnSaveProfileChanges.text = "Save Changes"
                            }
                            is UiState.Loading -> {
                                btnSaveProfileChanges.isEnabled = false
                                btnSaveProfileChanges.text = "Saving..."
                            }
                            is UiState.Success -> {
                                btnSaveProfileChanges.isEnabled = true
                                btnSaveProfileChanges.text = "Save Changes"
                                PreferenceManager(requireContext()).apply {
                                    saveUserName(etEditDisplayName.text.toString().trim())
                                    saveAcademicYear(tvEditAcademicYear.text.toString().trim())
                                    savePhotoBase64(currentPhotoBase64)
                                }
                                Toast.makeText(
                                    requireContext(),
                                    "Profile changes saved",
                                    Toast.LENGTH_SHORT
                                ).show()
                                viewModel.resetUpdateState()
                                findNavController().navigateUp()
                            }
                            is UiState.Error -> {
                                btnSaveProfileChanges.isEnabled = true
                                btnSaveProfileChanges.text = "Save Changes"
                                Toast.makeText(requireContext(), state.message, Toast.LENGTH_LONG).show()
                                viewModel.resetUpdateState()
                            }
                        }
                    }
                }
            }
        }
    }

    private fun renderSubjectChips() {
        chipGroupSubjects.removeAllViews()
        val ctx = requireContext()
        val indigo = ContextCompat.getColor(ctx, R.color.primary_indigo)
        val indigoTextAccent = ContextCompat.getColor(ctx, R.color.primary_indigo_text_accent)
        val indigoLight = ContextCompat.getColor(ctx, R.color.primary_indigo_light)
        val indigoSoft = ContextCompat.getColor(ctx, R.color.primary_indigo_soft)
        val white = ContextCompat.getColor(ctx, R.color.white)
        val muted = ContextCompat.getColor(ctx, R.color.text_muted)
        val subtle = ContextCompat.getColor(ctx, R.color.screen_background_subtle)
        val border = ContextCompat.getColor(ctx, R.color.checkbox_border)

        subjects.forEachIndexed { index, subject ->
            val isPrimary = index == 0
            val chip = Chip(ctx).apply {
                text = "$subject  ×"
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                isCheckable = false
                isClickable = true
                chipCornerRadius = 999f
                chipStartPadding = 12f
                chipEndPadding = 12f
                chipMinHeight = 36 * resources.displayMetrics.density
                ensureAccessibleTouchTarget(0)
                if (isPrimary) {
                    chipBackgroundColor = ColorStateList.valueOf(indigo)
                    setTextColor(white)
                    chipStrokeWidth = 0f
                } else {
                    chipBackgroundColor = ColorStateList.valueOf(indigoLight)
                    setTextColor(indigoTextAccent)
                    chipStrokeColor = ColorStateList.valueOf(indigoSoft)
                    chipStrokeWidth = 1 * resources.displayMetrics.density
                }
                setOnClickListener {
                    subjects.remove(subject)
                    renderSubjectChips()
                }
            }
            chipGroupSubjects.addView(chip)
        }

        val addChip = Chip(ctx).apply {
            text = "+  Add"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            isCheckable = false
            isClickable = true
            chipCornerRadius = 999f
            chipStartPadding = 14f
            chipEndPadding = 14f
            chipMinHeight = 36 * resources.displayMetrics.density
            ensureAccessibleTouchTarget(0)
            chipBackgroundColor = ColorStateList.valueOf(subtle)
            setTextColor(muted)
            chipStrokeColor = ColorStateList.valueOf(border)
            chipStrokeWidth = 1 * resources.displayMetrics.density
            setOnClickListener { showAddSubjectDialog() }
        }
        chipGroupSubjects.addView(addChip)
    }

    private fun showAddSubjectDialog() {
        val input = EditText(requireContext()).apply {
            hint = "Enter subject name"
            imeOptions = EditorInfo.IME_ACTION_DONE
            setSingleLine(true)
            setPadding(48, 32, 48, 32)
        }
        val dialog = AlertDialog.Builder(requireContext())
            .setTitle("Add Subject Interest")
            .setView(input)
            .setPositiveButton("Add") { _, _ ->
                val text = input.text.toString().trim()
                if (text.isNotEmpty() && subjects.none { it.equals(text, ignoreCase = true) }) {
                    subjects.add(text)
                    renderSubjectChips()
                }
            }
            .setNegativeButton("Cancel", null)
            .create()
        dialog.show()
    }

    private fun showAcademicYearDropdown() {
        val popup = ListPopupWindow(requireContext())
        popup.anchorView = layoutEditAcademicYear
        popup.width = layoutEditAcademicYear.width.coerceAtLeast(
            (220 * resources.displayMetrics.density).toInt()
        )
        popup.isModal = true
        popup.setBackgroundDrawable(
            ContextCompat.getDrawable(requireContext(), R.drawable.bg_dropdown_popup)
        )
        popup.verticalOffset = (4 * resources.displayMetrics.density).toInt()
        popup.setAdapter(ArrayAdapter(requireContext(), R.layout.item_dropdown_year, academicYears))
        popup.setOnItemClickListener { _, _, position, _ ->
            tvEditAcademicYear.text = academicYears[position]
            popup.dismiss()
        }
        popup.show()
    }
}
