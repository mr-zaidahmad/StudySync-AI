package com.zaid.studysync.ui.auth

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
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
import com.zaid.studysync.ui.main.MainActivity
import com.zaid.studysync.utils.AnimationUtils
import com.zaid.studysync.utils.PreferenceManager
import com.zaid.studysync.utils.UiState
import com.zaid.studysync.utils.attachInputPolish
import com.zaid.studysync.utils.isValidEmail
import com.zaid.studysync.utils.setLoadingState
import kotlinx.coroutines.launch

class LoginFragment : Fragment() {

    private val viewModel: AuthViewModel by viewModels()

    private lateinit var etLoginEmail: EditText
    private lateinit var etLoginPassword: EditText
    private lateinit var tvForgotPassword: TextView
    private lateinit var btnLogin: MaterialButton
    private lateinit var btnGoogleLogin: LinearLayout
    private lateinit var btnAppleLogin: LinearLayout
    private lateinit var tvGoToSignUp: TextView

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_login, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        etLoginEmail = view.findViewById(R.id.etLoginEmail)
        etLoginPassword = view.findViewById(R.id.etLoginPassword)
        tvForgotPassword = view.findViewById(R.id.tvForgotPassword)
        btnLogin = view.findViewById(R.id.btnLogin)
        btnGoogleLogin = view.findViewById(R.id.btnGoogleLogin)
        btnAppleLogin = view.findViewById(R.id.btnAppleLogin)
        tvGoToSignUp = view.findViewById(R.id.tvGoToSignUp)

        etLoginEmail.attachInputPolish()
        etLoginPassword.attachInputPolish()
        AnimationUtils.applyColoredShadow(btnLogin, R.color.primary_indigo)

        tvGoToSignUp.setOnClickListener {
            findNavController().navigate(R.id.action_login_to_signUp)
        }

        tvForgotPassword.setOnClickListener {
            findNavController().navigate(R.id.action_login_to_forgotPassword)
        }

        btnLogin.setOnClickListener {
            attemptLogin()
        }

        etLoginPassword.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                attemptLogin()
                true
            } else {
                false
            }
        }

        btnGoogleLogin.setOnClickListener {
            Toast.makeText(requireContext(), "Google sign-in is coming soon", Toast.LENGTH_SHORT).show()
        }

        btnAppleLogin.setOnClickListener {
            Toast.makeText(requireContext(), "Apple sign-in is not available", Toast.LENGTH_SHORT).show()
        }

        observeLoginState()
    }

    private fun attemptLogin() {
        val email = etLoginEmail.text.toString().trim()
        val password = etLoginPassword.text.toString()

        if (email.isEmpty()) {
            etLoginEmail.error = "Email is required"
            etLoginEmail.requestFocus()
            return
        }

        if (!email.isValidEmail()) {
            etLoginEmail.error = "Enter a valid email address"
            etLoginEmail.requestFocus()
            return
        }

        if (password.isEmpty()) {
            etLoginPassword.error = "Password is required"
            etLoginPassword.requestFocus()
            return
        }

        viewModel.logIn(email, password)
    }

    private fun observeLoginState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.loginState.collect { state ->
                    when (state) {
                        is UiState.Idle -> {
                            btnLogin.setLoadingState(false, "Log In")
                        }
                        is UiState.Loading -> {
                            btnLogin.setLoadingState(true, "Log In")
                        }
                        is UiState.Success -> {
                            val profileDone = state.data
                            val user = viewModel.currentUserProfile
                            val uid = user?.uid?.ifEmpty { viewModel.getCurrentUserId().orEmpty() }
                                ?: viewModel.getCurrentUserId().orEmpty()
                            PreferenceManager(requireContext()).saveUserSession(
                                uid = uid,
                                fullName = user?.fullName ?: viewModel.getCurrentDisplayName().orEmpty(),
                                email = user?.email ?: viewModel.getCurrentUserEmail().orEmpty(),
                                academicYear = user?.academicYear.orEmpty(),
                                profileCompleted = profileDone
                            )
                            viewModel.resetStates()
                            if (profileDone) {
                                startActivity(Intent(requireContext(), MainActivity::class.java))
                                requireActivity().finish()
                            } else {
                                findNavController().navigate(R.id.action_login_to_profileSetup)
                            }
                        }
                        is UiState.Error -> {
                            btnLogin.setLoadingState(false, "Log In")
                            Toast.makeText(requireContext(), state.message, Toast.LENGTH_LONG).show()
                            viewModel.resetStates()
                        }
                    }
                }
            }
        }
    }
}
