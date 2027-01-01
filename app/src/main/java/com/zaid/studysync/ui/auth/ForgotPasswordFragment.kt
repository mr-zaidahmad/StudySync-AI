package com.zaid.studysync.ui.auth

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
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
import com.zaid.studysync.utils.UiState
import com.zaid.studysync.utils.attachInputPolish
import com.zaid.studysync.utils.isValidEmail
import com.zaid.studysync.utils.setLoadingState
import kotlinx.coroutines.launch

class ForgotPasswordFragment : Fragment() {

    private val viewModel: AuthViewModel by viewModels()

    private lateinit var btnBack: View
    private lateinit var etForgotEmail: EditText
    private lateinit var btnSendResetLink: MaterialButton

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_forgot_password, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        btnBack = view.findViewById(R.id.btnBack)
        etForgotEmail = view.findViewById(R.id.etForgotEmail)
        btnSendResetLink = view.findViewById(R.id.btnSendResetLink)

        etForgotEmail.attachInputPolish()
        AnimationUtils.applyColoredShadow(btnSendResetLink, R.color.primary_indigo)

        btnBack.setOnClickListener {
            findNavController().navigateUp()
        }

        btnSendResetLink.setOnClickListener {
            attemptPasswordReset()
        }

        etForgotEmail.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                attemptPasswordReset()
                true
            } else {
                false
            }
        }

        observeResetState()
    }

    private fun attemptPasswordReset() {
        val email = etForgotEmail.text.toString().trim()

        if (email.isEmpty()) {
            etForgotEmail.error = "Email is required"
            etForgotEmail.requestFocus()
            return
        }

        if (!email.isValidEmail()) {
            etForgotEmail.error = "Enter a valid email address"
            etForgotEmail.requestFocus()
            return
        }

        viewModel.sendPasswordReset(email)
    }

    private fun observeResetState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.resetState.collect { state ->
                    when (state) {
                        is UiState.Idle -> {
                            btnSendResetLink.setLoadingState(false, "Send Reset Link")
                        }
                        is UiState.Loading -> {
                            btnSendResetLink.setLoadingState(true, "Send Reset Link")
                        }
                        is UiState.Success -> {
                            Toast.makeText(
                                requireContext(),
                                "Reset link sent. Check your email",
                                Toast.LENGTH_LONG
                            ).show()
                            viewModel.resetStates()
                            findNavController().navigateUp()
                        }
                        is UiState.Error -> {
                            btnSendResetLink.setLoadingState(false, "Send Reset Link")
                            Toast.makeText(requireContext(), state.message, Toast.LENGTH_LONG).show()
                            viewModel.resetStates()
                        }
                    }
                }
            }
        }
    }
}
