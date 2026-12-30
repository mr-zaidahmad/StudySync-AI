package com.zaid.studysync.utils

object Constants {
    const val PREF_NAME = "studysync_prefs"

    const val KEY_IS_LOGGED_IN = "is_logged_in"
    const val KEY_USER_ID = "user_id"
    const val KEY_USER_NAME = "user_name"
    const val KEY_USER_EMAIL = "user_email"
    const val KEY_ACADEMIC_YEAR = "academic_year"
    const val KEY_PHOTO_BASE64 = "user_photo_base64"
    const val KEY_PROFILE_COMPLETED = "profile_completed"
    const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
    const val KEY_NOTIFICATIONS_ENABLED = "notifications_enabled"
    const val KEY_EMAIL_ALERTS_ENABLED = "email_alerts_enabled"
    const val KEY_SHOWN_NOTIF_IDS = "shown_local_notif_ids"

    const val KEY_THEME_MODE = "theme_mode"
    const val THEME_LIGHT = "light"
    const val THEME_DARK = "dark"
    const val THEME_SYSTEM = "system"

    const val COLLECTION_USERS = "users"
    const val COLLECTION_ROOMS = "rooms"
    const val SUBCOLLECTION_MEMBERS = "members"
    const val SUBCOLLECTION_MESSAGES = "messages"
    const val SUBCOLLECTION_SYNC = "sync"
    const val DOC_SYNC_STATE = "state"
    const val COLLECTION_DOUBTS = "doubts"
    const val COLLECTION_NOTES = "notes"
    const val COLLECTION_NOTIFICATIONS = "notifications"

    const val ROOM_STATUS_WAITING = "waiting"
    const val ROOM_STATUS_LIVE = "live"
    const val ROOM_STATUS_ENDED = "ended"

    const val ROLE_HOST = "host"
    const val ROLE_MEMBER = "member"

    const val NOTIF_TYPE_INVITE = "invite"
    const val NOTIF_TYPE_AI_REPLY = "ai_reply"
    const val NOTIF_TYPE_REMINDER = "reminder"

    const val NOTIFICATION_CHANNEL_ID = "studysync_notifications"
    const val NOTIFICATION_CHANNEL_NAME = "StudySync Updates"

    const val SUPPORT_EMAIL = "support@studysync.app"
    const val MAX_PHOTO_BASE64_LENGTH = 290_000
}
