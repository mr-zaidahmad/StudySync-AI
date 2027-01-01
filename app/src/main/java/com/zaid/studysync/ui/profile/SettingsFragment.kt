package com.zaid.studysync.ui.profile

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.content.pm.PackageInfoCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.google.android.material.switchmaterial.SwitchMaterial
import com.zaid.studysync.R
import com.zaid.studysync.utils.AnimationUtils
import com.zaid.studysync.utils.Constants
import com.zaid.studysync.utils.PermissionHelper
import com.zaid.studysync.utils.PreferenceManager
import com.zaid.studysync.utils.UiState
import kotlinx.coroutines.launch

class SettingsFragment : Fragment() {

    private val viewModel: ProfileViewModel by viewModels()

    private lateinit var switchNotifications: SwitchMaterial
    private lateinit var switchEmailAlerts: SwitchMaterial
    private lateinit var viewThemeTabIndicator: View
    private lateinit var tabThemeLight: TextView
    private lateinit var tabThemeDark: TextView
    private lateinit var tabThemeSystem: TextView
    private lateinit var tvAppVersion: TextView
    private lateinit var preferenceManager: PreferenceManager

    private var ignoreSwitchEvents = false
    private var hasSyncedRemotePrefs = false

    private val requestNotificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            PermissionHelper.ensureNotificationChannel(requireContext())
            preferenceManager.setNotificationsEnabled(true)
            viewModel.saveNotificationPreferences(true, switchEmailAlerts.isChecked)
            Toast.makeText(
                requireContext(),
                "In-app notifications enabled (background push requires FCM later)",
                Toast.LENGTH_SHORT
            ).show()
        } else {
            setNotificationsSwitchChecked(false)
            preferenceManager.setNotificationsEnabled(false)
            viewModel.saveNotificationPreferences(false, switchEmailAlerts.isChecked)
            showNotificationPermissionDeniedDialog()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_settings, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        preferenceManager = PreferenceManager(requireContext())
        switchNotifications = view.findViewById(R.id.switchPushNotifications)
        switchEmailAlerts = view.findViewById(R.id.switchEmailAlerts)
        viewThemeTabIndicator = view.findViewById(R.id.viewThemeTabIndicator)
        tabThemeLight = view.findViewById(R.id.tabThemeLight)
        tabThemeDark = view.findViewById(R.id.tabThemeDark)
        tabThemeSystem = view.findViewById(R.id.tabThemeSystem)
        tvAppVersion = view.findViewById(R.id.tvAppVersion)

        val versionLabel = resolveAppVersionText()
        tvAppVersion.text = "VERSION ${versionLabel.uppercase()}"

        val initialNotifsOn = preferenceManager.isNotificationsEnabled() &&
            PermissionHelper.hasNotificationPermission(requireContext())
        setNotificationsSwitchChecked(initialNotifsOn)
        setEmailAlertsSwitchChecked(preferenceManager.isEmailAlertsEnabled())

        view.findViewById<View>(R.id.btnBackSettings).setOnClickListener {
            findNavController().navigateUp()
        }

        switchNotifications.setOnCheckedChangeListener { _, isChecked ->
            if (ignoreSwitchEvents) return@setOnCheckedChangeListener
            AnimationUtils.playToggleSquash(switchNotifications)
            if (isChecked) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !PermissionHelper.hasNotificationPermission(requireContext())
                ) {
                    requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    PermissionHelper.ensureNotificationChannel(requireContext())
                    preferenceManager.setNotificationsEnabled(true)
                    viewModel.saveNotificationPreferences(true, switchEmailAlerts.isChecked)
                    Toast.makeText(
                        requireContext(),
                        "In-app notifications enabled (background push requires FCM later)",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } else {
                preferenceManager.setNotificationsEnabled(false)
                viewModel.saveNotificationPreferences(false, switchEmailAlerts.isChecked)
                Toast.makeText(requireContext(), "Notifications muted", Toast.LENGTH_SHORT).show()
            }
        }

        switchEmailAlerts.setOnCheckedChangeListener { _, isChecked ->
            if (ignoreSwitchEvents) return@setOnCheckedChangeListener
            AnimationUtils.playToggleSquash(switchEmailAlerts)
            preferenceManager.setEmailAlertsEnabled(isChecked)
            viewModel.saveNotificationPreferences(switchNotifications.isChecked, isChecked)
            val msg = if (isChecked) {
                "Preference saved. Email delivery requires a backend server (Cloud Functions) later."
            } else {
                "Email alerts turned off"
            }
            Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
        }

        updateAppearanceTabUi(preferenceManager.getThemeMode(), animate = false)

        tabThemeLight.setOnClickListener { applyThemeSelection(Constants.THEME_LIGHT) }
        tabThemeDark.setOnClickListener { applyThemeSelection(Constants.THEME_DARK) }
        tabThemeSystem.setOnClickListener { applyThemeSelection(Constants.THEME_SYSTEM) }

        view.findViewById<View>(R.id.rowAccountSecurity).setOnClickListener {
            findNavController().navigate(R.id.action_settings_to_accountSecurity)
        }
        view.findViewById<View>(R.id.rowHelpCenter).setOnClickListener {
            findNavController().navigate(R.id.action_settings_to_helpCenter)
        }
        view.findViewById<View>(R.id.rowAboutApp).setOnClickListener {
            findNavController().navigate(R.id.action_settings_to_about)
        }

        viewModel.loadUserOnce()
        observeRemotePreferences()
    }

    private fun observeRemotePreferences() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.userState.collect { state ->
                    if (!hasSyncedRemotePrefs && state is UiState.Success) {
                        val user = state.data ?: return@collect
                        hasSyncedRemotePrefs = true
                        val canNotify = user.notificationsEnabled &&
                            PermissionHelper.hasNotificationPermission(requireContext())
                        preferenceManager.setNotificationsEnabled(canNotify)
                        preferenceManager.setEmailAlertsEnabled(user.emailAlertsEnabled)
                        setNotificationsSwitchChecked(canNotify)
                        setEmailAlertsSwitchChecked(user.emailAlertsEnabled)
                    }
                }
            }
        }
    }

    private fun setNotificationsSwitchChecked(checked: Boolean) {
        ignoreSwitchEvents = true
        switchNotifications.isChecked = checked
        ignoreSwitchEvents = false
    }

    private fun setEmailAlertsSwitchChecked(checked: Boolean) {
        ignoreSwitchEvents = true
        switchEmailAlerts.isChecked = checked
        ignoreSwitchEvents = false
    }

    private fun showNotificationPermissionDeniedDialog() {
        AlertDialog.Builder(requireContext())
            .setTitle("Notification Permission Required")
            .setMessage(
                "Notifications are blocked in Android system settings. Open App Settings > Notifications to enable alerts for StudySync AI."
            )
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Open Settings") { _, _ ->
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", requireContext().packageName, null)
                }
                startActivity(intent)
            }
            .show()
    }

    private fun resolveAppVersionText(): String {
        return try {
            val info = requireContext().packageManager.getPackageInfo(requireContext().packageName, 0)
            val versionName = info.versionName ?: "1.0"
            val versionCode = PackageInfoCompat.getLongVersionCode(info)
            "$versionName (Build $versionCode)"
        } catch (_: Exception) {
            "1.0"
        }
    }

    private fun applyThemeSelection(mode: String) {
        preferenceManager.saveThemeMode(mode)
        updateAppearanceTabUi(mode, animate = true)
        viewThemeTabIndicator.postDelayed({
            if (isAdded) {
                preferenceManager.applySavedTheme()
            }
        }, 230L)
    }

    private fun updateAppearanceTabUi(mode: String, animate: Boolean = true) {
        val selectedIndex = when (mode) {
            Constants.THEME_DARK -> 1
            Constants.THEME_SYSTEM -> 2
            else -> 0
        }
        val activeColor = ContextCompat.getColor(requireContext(), R.color.text_primary)
        val inactiveColor = ContextCompat.getColor(requireContext(), R.color.text_secondary)

        listOf(tabThemeLight, tabThemeDark, tabThemeSystem).forEachIndexed { idx, tab ->
            tab.setTextColor(if (idx == selectedIndex) activeColor else inactiveColor)
        }
        AnimationUtils.glideTabIndicator(
            indicator = viewThemeTabIndicator,
            selectedIndex = selectedIndex,
            tabCount = 3,
            animate = animate
        )
    }
}
