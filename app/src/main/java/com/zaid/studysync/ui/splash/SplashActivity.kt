package com.zaid.studysync.ui.splash

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.zaid.studysync.R
import com.zaid.studysync.data.repository.AuthRepository
import com.zaid.studysync.data.repository.UserRepository
import com.zaid.studysync.ui.auth.AuthActivity
import com.zaid.studysync.ui.main.MainActivity
import com.zaid.studysync.utils.PreferenceManager
import com.zaid.studysync.utils.applySystemBarsInsets
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@SuppressLint("CustomSplashScreen")
class SplashActivity : AppCompatActivity() {

    private lateinit var ivSplashIcon: ImageView
    private lateinit var tvSplashTitle: TextView
    private lateinit var tvSplashTagline: TextView
    private lateinit var layoutSplash: View

    private val handler = Handler(Looper.getMainLooper())
    private val autoAdvanceRunnable = Runnable { resolveSessionAndNavigate() }
    private var routingStarted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        PreferenceManager(this).applySavedTheme()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_splash)

        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        layoutSplash = findViewById(R.id.layoutSplash)
        layoutSplash.applySystemBarsInsets(applyTop = true, applyBottom = true)
        ivSplashIcon = findViewById(R.id.ivSplashIcon)
        tvSplashTitle = findViewById(R.id.tvSplashTitle)
        tvSplashTagline = findViewById(R.id.tvSplashTagline)

        // Tap to advance immediately without waiting for splash delay
        layoutSplash.setOnClickListener {
            resolveSessionAndNavigate()
        }

        handler.postDelayed(autoAdvanceRunnable, 1600)
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(autoAdvanceRunnable)
    }

    private fun resolveSessionAndNavigate() {
        if (routingStarted || isFinishing || isDestroyed) return
        routingStarted = true
        handler.removeCallbacks(autoAdvanceRunnable)

        val authRepository = AuthRepository()
        val prefs = PreferenceManager(this)
        val currentUser = authRepository.currentUser

        // No Firebase session: ensure stale prefs are cleared and route to Auth (Login or Onboarding)
        if (currentUser == null) {
            if (prefs.isLoggedIn()) {
                prefs.clearUserSession()
            }
            val startDest = if (prefs.isOnboardingCompleted()) {
                R.id.loginFragment
            } else {
                R.id.onboardingFragment
            }
            openAuth(startDest)
            return
        }

        // Fast local check via SharedPreferences: user is already signed in & completed setup
        if (prefs.isProfileCompletedFor(currentUser.uid)) {
            openMain()
            return
        }

        // Fallback sync with Firestore if user has an active Firebase session without cached prefs
        lifecycleScope.launch {
            val result = withTimeoutOrNull(3500L) {
                UserRepository().getUser(currentUser.uid)
            }
            val remoteUser = result?.getOrNull()
            if (isFinishing || isDestroyed) return@launch

            if (remoteUser != null && remoteUser.profileCompleted) {
                prefs.saveUserSession(
                    uid = currentUser.uid,
                    fullName = remoteUser.fullName.ifEmpty { currentUser.displayName.orEmpty() },
                    email = remoteUser.email.ifEmpty { currentUser.email.orEmpty() },
                    academicYear = remoteUser.academicYear,
                    photoBase64 = remoteUser.photoBase64,
                    profileCompleted = true
                )
                openMain()
            } else {
                prefs.saveUserSession(
                    uid = currentUser.uid,
                    fullName = currentUser.displayName.orEmpty(),
                    email = currentUser.email.orEmpty(),
                    academicYear = "",
                    profileCompleted = false
                )
                openAuth(R.id.profileSetupFragment)
            }
        }
    }

    private fun openMain() {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        startActivity(intent)
        finish()
    }

    private fun openAuth(startDestinationId: Int) {
        val intent = Intent(this, AuthActivity::class.java).apply {
            putExtra(AuthActivity.EXTRA_START_DESTINATION, startDestinationId)
        }
        startActivity(intent)
        finish()
    }
}
