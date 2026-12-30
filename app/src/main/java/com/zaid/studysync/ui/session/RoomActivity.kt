package com.zaid.studysync.ui.session

import android.content.res.Configuration
import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.navigation.fragment.NavHostFragment
import com.zaid.studysync.R
import com.zaid.studysync.utils.PreferenceManager
import com.zaid.studysync.utils.applySystemBarsInsets

class RoomActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_ROOM_ID = "extra_room_id"
        const val EXTRA_ROOM_TITLE = "extra_room_title"
        const val EXTRA_ROOM_CODE = "extra_room_code"
        const val EXTRA_START_IN_PLAYER = "extra_start_in_player"
        const val EXTRA_SEEK_TO_SECONDS = "extra_seek_to_seconds"
    }

    private val sessionViewModel: SessionViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        PreferenceManager(this).applySavedTheme()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_room)

        val rootContainer = findViewById<View>(R.id.layoutRoomContainer)
        rootContainer.applySystemBarsInsets(applyTop = true, applyBottom = true, includeIme = true)

        val roomId = intent.getStringExtra(EXTRA_ROOM_ID).orEmpty()
        if (roomId.isNotBlank()) {
            sessionViewModel.loadRoom(roomId)
        }

        val navHostFragment = supportFragmentManager
            .findFragmentById(R.id.nav_host_fragment_room) as NavHostFragment
        val navController = navHostFragment.navController

        val isAppNightMode = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val insetsController = WindowInsetsControllerCompat(window, window.decorView)
        navController.addOnDestinationChangedListener { _, destination, _ ->
            val isDarkScreen = destination.id == R.id.videoPlayerFragment ||
                destination.id == R.id.voicePanelFragment
            if (isDarkScreen) {
                val darkBg = ContextCompat.getColor(this, R.color.dark_background)
                rootContainer.setBackgroundColor(darkBg)
                window.statusBarColor = darkBg
                window.navigationBarColor = darkBg
                insetsController.isAppearanceLightStatusBars = false
                insetsController.isAppearanceLightNavigationBars = false
            } else {
                val lightBg = ContextCompat.getColor(this, R.color.screen_background)
                rootContainer.setBackgroundColor(lightBg)
                window.statusBarColor = lightBg
                window.navigationBarColor = lightBg
                insetsController.isAppearanceLightStatusBars = !isAppNightMode
                insetsController.isAppearanceLightNavigationBars = !isAppNightMode
            }
        }

        if (savedInstanceState == null && intent.getBooleanExtra(EXTRA_START_IN_PLAYER, false)) {
            navController.navigate(R.id.action_lobby_to_videoPlayer)
        }
    }

    override fun onDestroy() {
        if (isFinishing) {
            sessionViewModel.leaveVoiceChannel()
        }
        super.onDestroy()
    }
}
