package com.zaid.studysync.ui.main

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.zaid.studysync.R
import com.zaid.studysync.ui.notifications.NotificationsViewModel
import com.zaid.studysync.utils.PermissionHelper
import com.zaid.studysync.utils.PreferenceManager
import com.zaid.studysync.utils.UiState
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_START_DESTINATION = "extra_start_destination"
    }

    private val notificationsViewModel: NotificationsViewModel by viewModels()

    private lateinit var rootContainer: View
    private lateinit var navHostView: View
    private lateinit var bottomNav: BottomNavigationView
    private lateinit var bottomNavDivider: View
    private lateinit var navController: NavController
    private lateinit var prefs: PreferenceManager

    override fun onCreate(savedInstanceState: Bundle?) {
        prefs = PreferenceManager(this)
        prefs.applySavedTheme()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        val isNightMode = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = !isNightMode
            isAppearanceLightNavigationBars = !isNightMode
        }

        rootContainer = findViewById(R.id.layoutMainContainer)
        navHostView = findViewById(R.id.nav_host_fragment_main)
        bottomNav = findViewById(R.id.bottomNav)
        bottomNavDivider = findViewById(R.id.bottomNavDivider)

        setupWindowInsets()

        val navHostFragment = supportFragmentManager
            .findFragmentById(R.id.nav_host_fragment_main) as NavHostFragment
        navController = navHostFragment.navController

        bottomNav.setupWithNavController(navController)

        navController.addOnDestinationChangedListener { _, destination, _ ->
            val showBottomNav = destination.id == R.id.homeFragment ||
                destination.id == R.id.roomsFragment ||
                destination.id == R.id.doubtTimelineFragment ||
                destination.id == R.id.profileFragment
            bottomNav.visibility = if (showBottomNav) View.VISIBLE else View.GONE
            bottomNavDivider.visibility = if (showBottomNav) View.VISIBLE else View.GONE
            ViewCompat.requestApplyInsets(rootContainer)
        }

        if (savedInstanceState == null) {
            handleDeepLink(intent)
        }

        PermissionHelper.ensureNotificationChannel(this)
        notificationsViewModel.startObserving()
        observeUnreadNotificationsForLocalAlerts()
    }

    private fun setupWindowInsets() {
        val baseBottomNavHeight = (68 * resources.displayMetrics.density).toInt()

        ViewCompat.setOnApplyWindowInsetsListener(rootContainer) { _, windowInsets ->
            val systemBars = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val imeInsets = windowInsets.getInsets(WindowInsetsCompat.Type.ime())

            rootContainer.setPadding(
                systemBars.left,
                systemBars.top,
                systemBars.right,
                0
            )

            bottomNav.layoutParams = bottomNav.layoutParams.apply {
                height = baseBottomNavHeight + systemBars.bottom
            }
            bottomNav.setPadding(0, 0, 0, systemBars.bottom)

            val bottomInset = if (bottomNav.isVisible) {
                (imeInsets.bottom - (baseBottomNavHeight + systemBars.bottom)).coerceAtLeast(0)
            } else {
                maxOf(systemBars.bottom, imeInsets.bottom)
            }
            navHostView.setPadding(0, 0, 0, bottomInset)

            windowInsets
        }
    }

    private fun observeUnreadNotificationsForLocalAlerts() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                notificationsViewModel.notificationsState.collect { state ->
                    if (state is UiState.Success &&
                        prefs.isNotificationsEnabled() &&
                        PermissionHelper.hasNotificationPermission(this@MainActivity)
                    ) {
                        state.data
                            .filter { !it.read && !prefs.hasShownLocalNotification(it.id) }
                            .forEach { notif ->
                                PermissionHelper.showLocalNotification(
                                    context = this@MainActivity,
                                    idSeed = notif.id,
                                    title = notif.title,
                                    message = notif.message
                                )
                                prefs.markLocalNotificationShown(notif.id)
                            }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleDeepLink(intent)
    }

    private fun handleDeepLink(intent: Intent?) {
        val destId = intent?.getIntExtra(EXTRA_START_DESTINATION, 0) ?: 0
        if (destId != 0 && navController.currentDestination?.id != destId) {
            navController.navigate(destId)
        }
    }

    fun selectTab(menuItemId: Int) {
        bottomNav.selectedItemId = menuItemId
    }
}
