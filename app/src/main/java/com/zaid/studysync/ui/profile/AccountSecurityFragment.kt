package com.zaid.studysync.ui.profile

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.google.android.material.button.MaterialButton
import com.zaid.studysync.R
import com.zaid.studysync.utils.AnimationUtils
import com.zaid.studysync.utils.PreferenceManager
import com.zaid.studysync.utils.UiState
import com.zaid.studysync.utils.attachInputPolish
import com.zaid.studysync.utils.isValidPassword
import com.zaid.studysync.utils.setLoadingState
import kotlinx.coroutines.launch

class AccountSecurityFragment : Fragment() {

    private val viewModel: ProfileViewModel by viewModels()

    private lateinit var tvSecurityEmail: TextView
    private lateinit var etCurrentPassword: EditText
    private lateinit var etNewPassword: EditText
    private lateinit var etConfirmPassword: EditText
    private lateinit var btnChangePassword: MaterialButton

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_account_security, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        tvSecurityEmail = view.findViewById(R.id.tvSecurityEmail)
        etCurrentPassword = view.findViewById(R.id.etCurrentPassword)
        etNewPassword = view.findViewById(R.id.etNewPassword)
        etConfirmPassword = view.findViewById(R.id.etConfirmPassword)
        btnChangePassword = view.findViewById(R.id.btnChangePassword)

        etCurrentPassword.attachInputPolish()
        etNewPassword.attachInputPolish()
        etConfirmPassword.attachInputPolish()
        AnimationUtils.applyColoredShadow(btnChangePassword, R.color.primary_indigo)

        val email = viewModel.getCurrentEmail().ifBlank {
            PreferenceManager(requireContext()).getUserEmail()
        }
        tvSecurityEmail.text = email.ifBlank { "Signed in account" }

        view.findViewById<View>(R.id.btnBackAccountSecurity).setOnClickListener {
            findNavController().navigateUp()
        }

        btnChangePassword.setOnClickListener {
            submitPasswordUpdate()
        }

        etConfirmPassword.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submitPasswordUpdate()
                true
            } else {
                false
            }
        }

        observePasswordState()
    }

    private fun submitPasswordUpdate() {
        val current = etCurrentPassword.text.toString()
        val newPass = etNewPassword.text.toString()
        val confirm = etConfirmPassword.text.toString()

        if (current.isEmpty()) {
            etCurrentPassword.error = "Current password is required"
            etCurrentPassword.requestFocus()
            return
        }
        if (!newPass.isValidPassword()) {
            etNewPassword.error = "Password must be at least 6 characters"
            etNewPassword.requestFocus()
            return
        }
        if (confirm != newPass) {
            etConfirmPassword.error = "Passwords do not match"
            etConfirmPassword.requestFocus()
            return
        }
        if (newPass == current) {
            etNewPassword.error = "Choose a different new password"
            etNewPassword.requestFocus()
            return
        }

        etCurrentPassword.error = null
        etNewPassword.error = null
        etConfirmPassword.error = null
        viewModel.changePassword(current, newPass)
    }

    private fun observePasswordState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.passwordState.collect { state ->
                    when (state) {
                        is UiState.Idle -> {
                            btnChangePassword.setLoadingState(false, "Update Password")
                        }
                        is UiState.Loading -> {
                            btnChangePassword.setLoadingState(true, "Update Password")
                        }
                        is UiState.Success -> {
                            btnChangePassword.setLoadingState(false, "Update Password")
                            etCurrentPassword.text.clear()
                            etNewPassword.text.clear()
                            etConfirmPassword.text.clear()
                            Toast.makeText(
                                requireContext(),
                                "Password updated successfully",
                                Toast.LENGTH_SHORT
                            ).show()
                            viewModel.resetPasswordState()
                        }
                        is UiState.Error -> {
                            btnChangePassword.setLoadingState(false, "Update Password")
                            Toast.makeText(requireContext(), state.message, Toast.LENGTH_LONG).show()
                            viewModel.resetPasswordState()
                        }
                    }
                }
            }
        }
    }
}
