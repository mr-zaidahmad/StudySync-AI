package com.zaid.studysync.ui.auth

import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.CheckBox
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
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
import com.zaid.studysync.utils.isValidEmail
import com.zaid.studysync.utils.isValidPassword
import com.zaid.studysync.utils.setLoadingState
import kotlinx.coroutines.launch

class SignUpFragment : Fragment() {

    private val viewModel: AuthViewModel by viewModels()

    private lateinit var etSignUpFullName: EditText
    private lateinit var etSignUpEmail: EditText
    private lateinit var etSignUpPassword: EditText
    private lateinit var cbTerms: CheckBox
    private lateinit var tvTermsText: TextView
    private lateinit var btnSignUp: MaterialButton
    private lateinit var tvGoToLogin: TextView

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_sign_up, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        etSignUpFullName = view.findViewById(R.id.etSignUpFullName)
        etSignUpEmail = view.findViewById(R.id.etSignUpEmail)
        etSignUpPassword = view.findViewById(R.id.etSignUpPassword)
        cbTerms = view.findViewById(R.id.cbTerms)
        tvTermsText = view.findViewById(R.id.tvTermsText)
        btnSignUp = view.findViewById(R.id.btnSignUp)
        tvGoToLogin = view.findViewById(R.id.tvGoToLogin)

        etSignUpFullName.attachInputPolish()
        etSignUpEmail.attachInputPolish()
        etSignUpPassword.attachInputPolish()
        AnimationUtils.applyColoredShadow(btnSignUp, R.color.primary_indigo)

        styleTermsText()

        tvGoToLogin.setOnClickListener {
            findNavController().navigateUp()
        }

        btnSignUp.setOnClickListener {
            attemptSignUp()
        }

        etSignUpPassword.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                attemptSignUp()
                true
            } else {
                false
            }
        }

        observeSignUpState()
    }

    private fun attemptSignUp() {
        val fullName = etSignUpFullName.text.toString().trim()
        val email = etSignUpEmail.text.toString().trim()
        val password = etSignUpPassword.text.toString()

        if (fullName.isEmpty()) {
            etSignUpFullName.error = "Full name is required"
            etSignUpFullName.requestFocus()
            return
        }

        if (email.isEmpty()) {
            etSignUpEmail.error = "Email is required"
            etSignUpEmail.requestFocus()
            return
        }

        if (!email.isValidEmail()) {
            etSignUpEmail.error = "Enter a valid email address"
            etSignUpEmail.requestFocus()
            return
        }

        if (!password.isValidPassword()) {
            etSignUpPassword.error = "Password must be at least 6 characters"
            etSignUpPassword.requestFocus()
            return
        }

        if (!cbTerms.isChecked) {
            Toast.makeText(
                requireContext(),
                "Please accept the Terms of Service and Privacy Policy",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        viewModel.signUp(fullName, email, password)
    }

    private fun observeSignUpState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.signUpState.collect { state ->
                    when (state) {
                        is UiState.Idle -> {
                            btnSignUp.setLoadingState(false, "Sign Up")
                        }
                        is UiState.Loading -> {
                            btnSignUp.setLoadingState(true, "Sign Up")
                        }
                        is UiState.Success -> {
                            val user = viewModel.currentUserProfile
                            val uid = user?.uid?.ifEmpty { viewModel.getCurrentUserId().orEmpty() }
                                ?: viewModel.getCurrentUserId().orEmpty()
                            PreferenceManager(requireContext()).saveUserSession(
                                uid = uid,
                                fullName = user?.fullName ?: etSignUpFullName.text.toString().trim(),
                                email = user?.email ?: etSignUpEmail.text.toString().trim(),
                                academicYear = "",
                                profileCompleted = false
                            )
                            viewModel.resetStates()
                            findNavController().navigate(R.id.action_signUp_to_profileSetup)
                        }
                        is UiState.Error -> {
                            btnSignUp.setLoadingState(false, "Sign Up")
                            Toast.makeText(requireContext(), state.message, Toast.LENGTH_LONG).show()
                            viewModel.resetStates()
                        }
                    }
                }
            }
        }
    }

    private fun styleTermsText() {
        val fullText = "By signing up, you agree to our Terms of Service and Privacy Policy."
        val spannable = SpannableString(fullText)
        val indigoColor = ContextCompat.getColor(requireContext(), R.color.primary_indigo)

        val termsStart = fullText.indexOf("Terms of Service")
        val termsEnd = termsStart + "Terms of Service".length
        if (termsStart >= 0) {
            spannable.setSpan(ForegroundColorSpan(indigoColor), termsStart, termsEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            spannable.setSpan(StyleSpan(Typeface.BOLD), termsStart, termsEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }

        val privacyStart = fullText.indexOf("Privacy Policy")
        val privacyEnd = privacyStart + "Privacy Policy".length
        if (privacyStart >= 0) {
            spannable.setSpan(ForegroundColorSpan(indigoColor), privacyStart, privacyEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            spannable.setSpan(StyleSpan(Typeface.BOLD), privacyStart, privacyEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }

        tvTermsText.text = spannable
    }
}
