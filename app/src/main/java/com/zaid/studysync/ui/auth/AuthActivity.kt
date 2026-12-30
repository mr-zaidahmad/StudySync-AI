package com.zaid.studysync.ui.auth

import android.content.res.Configuration
import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowInsetsControllerCompat
import androidx.navigation.fragment.NavHostFragment
import com.zaid.studysync.R
import com.zaid.studysync.utils.PreferenceManager
import com.zaid.studysync.utils.applySystemBarsInsets

class AuthActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_START_DESTINATION = "extra_start_destination"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        PreferenceManager(this).applySavedTheme()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_auth)

        val isNightMode = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = !isNightMode
            isAppearanceLightNavigationBars = !isNightMode
        }

        findViewById<View>(R.id.layoutAuthContainer).applySystemBarsInsets(
            applyTop = true,
            applyBottom = true,
            includeIme = true
        )

        val navHostFragment = supportFragmentManager
            .findFragmentById(R.id.nav_host_fragment_auth) as NavHostFragment
        val navController = navHostFragment.navController

        val defaultDest = if (PreferenceManager(this).isOnboardingCompleted()) {
            R.id.loginFragment
        } else {
            R.id.onboardingFragment
        }
        val startDest = intent.getIntExtra(EXTRA_START_DESTINATION, defaultDest)

        val graph = navController.navInflater.inflate(R.navigation.nav_auth)
        graph.setStartDestination(startDest)

        if (savedInstanceState == null) {
            navController.graph = graph
        } else {
            try {
                navController.graph
            } catch (_: IllegalStateException) {
                navController.graph = graph
            }
        }
    }
}
