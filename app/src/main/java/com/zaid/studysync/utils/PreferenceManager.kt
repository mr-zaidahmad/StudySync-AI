package com.zaid.studysync.utils

import android.content.Context
import android.content.SharedPreferences
import androidx.appcompat.app.AppCompatDelegate

class PreferenceManager(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        Constants.PREF_NAME,
        Context.MODE_PRIVATE
    )

    fun saveUserSession(
        uid: String,
        fullName: String = "",
        email: String = "",
        academicYear: String = "",
        photoBase64: String = getPhotoBase64(),
        profileCompleted: Boolean = false
    ) {
        prefs.edit()
            .putBoolean(Constants.KEY_IS_LOGGED_IN, uid.isNotEmpty())
            .putString(Constants.KEY_USER_ID, uid)
            .putString(Constants.KEY_USER_NAME, fullName)
            .putString(Constants.KEY_USER_EMAIL, email)
            .putString(Constants.KEY_ACADEMIC_YEAR, academicYear)
            .putString(Constants.KEY_PHOTO_BASE64, photoBase64)
            .putBoolean(Constants.KEY_PROFILE_COMPLETED, profileCompleted)
            .putBoolean(Constants.KEY_ONBOARDING_COMPLETED, true)
            .apply()
    }

    fun markProfileCompleted(
        uid: String,
        fullName: String,
        academicYear: String,
        email: String = getUserEmail(),
        photoBase64: String = getPhotoBase64()
    ) {
        prefs.edit()
            .putBoolean(Constants.KEY_IS_LOGGED_IN, uid.isNotEmpty())
            .putString(Constants.KEY_USER_ID, uid)
            .putString(Constants.KEY_USER_NAME, fullName)
            .putString(Constants.KEY_USER_EMAIL, email)
            .putString(Constants.KEY_ACADEMIC_YEAR, academicYear)
            .putString(Constants.KEY_PHOTO_BASE64, photoBase64)
            .putBoolean(Constants.KEY_PROFILE_COMPLETED, true)
            .putBoolean(Constants.KEY_ONBOARDING_COMPLETED, true)
            .apply()
    }

    fun isLoggedIn(): Boolean {
        return prefs.getBoolean(Constants.KEY_IS_LOGGED_IN, false) &&
            getUserId().isNotEmpty()
    }

    fun isLoggedInFor(uid: String): Boolean {
        return uid.isNotEmpty() && isLoggedIn() && getUserId() == uid
    }

    fun isProfileCompleted(): Boolean {
        return prefs.getBoolean(Constants.KEY_PROFILE_COMPLETED, false)
    }

    fun isProfileCompletedFor(uid: String): Boolean {
        return isLoggedInFor(uid) && isProfileCompleted()
    }

    fun getUserId(): String = prefs.getString(Constants.KEY_USER_ID, "").orEmpty()

    fun getUserName(): String = prefs.getString(Constants.KEY_USER_NAME, "").orEmpty()

    fun getUserEmail(): String = prefs.getString(Constants.KEY_USER_EMAIL, "").orEmpty()

    fun getAcademicYear(): String = prefs.getString(Constants.KEY_ACADEMIC_YEAR, "").orEmpty()

    fun getPhotoBase64(): String = prefs.getString(Constants.KEY_PHOTO_BASE64, "").orEmpty()

    fun saveUserName(fullName: String) {
        prefs.edit().putString(Constants.KEY_USER_NAME, fullName).apply()
    }

    fun saveAcademicYear(academicYear: String) {
        prefs.edit().putString(Constants.KEY_ACADEMIC_YEAR, academicYear).apply()
    }

    fun savePhotoBase64(photoBase64: String) {
        prefs.edit().putString(Constants.KEY_PHOTO_BASE64, photoBase64).apply()
    }

    fun setOnboardingCompleted(completed: Boolean) {
        prefs.edit()
            .putBoolean(Constants.KEY_ONBOARDING_COMPLETED, completed)
            .apply()
    }

    fun isOnboardingCompleted(): Boolean {
        return prefs.getBoolean(Constants.KEY_ONBOARDING_COMPLETED, false)
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(Constants.KEY_NOTIFICATIONS_ENABLED, enabled).apply()
    }

    fun isNotificationsEnabled(): Boolean {
        return prefs.getBoolean(Constants.KEY_NOTIFICATIONS_ENABLED, true)
    }

    fun setEmailAlertsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(Constants.KEY_EMAIL_ALERTS_ENABLED, enabled).apply()
    }

    fun isEmailAlertsEnabled(): Boolean {
        return prefs.getBoolean(Constants.KEY_EMAIL_ALERTS_ENABLED, false)
    }

    fun hasShownLocalNotification(notificationId: String): Boolean {
        val ids = prefs.getStringSet(Constants.KEY_SHOWN_NOTIF_IDS, emptySet()).orEmpty()
        return notificationId in ids
    }

    fun markLocalNotificationShown(notificationId: String) {
        val current = prefs.getStringSet(Constants.KEY_SHOWN_NOTIF_IDS, emptySet())
            ?.toMutableSet() ?: mutableSetOf()
        current.add(notificationId)
        if (current.size > 200) {
            current.clear()
            current.add(notificationId)
        }
        prefs.edit().putStringSet(Constants.KEY_SHOWN_NOTIF_IDS, current).apply()
    }

    fun saveThemeMode(mode: String) {
        prefs.edit()
            .putString(Constants.KEY_THEME_MODE, mode)
            .apply()
    }

    fun getThemeMode(): String {
        return prefs.getString(Constants.KEY_THEME_MODE, Constants.THEME_LIGHT)
            ?.ifEmpty { Constants.THEME_LIGHT }
            ?: Constants.THEME_LIGHT
    }

    fun applySavedTheme() {
        val targetMode = when (getThemeMode()) {
            Constants.THEME_DARK -> AppCompatDelegate.MODE_NIGHT_YES
            Constants.THEME_SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            else -> AppCompatDelegate.MODE_NIGHT_NO
        }
        if (AppCompatDelegate.getDefaultNightMode() != targetMode) {
            AppCompatDelegate.setDefaultNightMode(targetMode)
        }
    }

    fun clearUserSession() {
        prefs.edit()
            .remove(Constants.KEY_IS_LOGGED_IN)
            .remove(Constants.KEY_USER_ID)
            .remove(Constants.KEY_USER_NAME)
            .remove(Constants.KEY_USER_EMAIL)
            .remove(Constants.KEY_ACADEMIC_YEAR)
            .remove(Constants.KEY_PHOTO_BASE64)
            .remove(Constants.KEY_PROFILE_COMPLETED)
            .remove(Constants.KEY_SHOWN_NOTIF_IDS)
            .apply()
    }
}
