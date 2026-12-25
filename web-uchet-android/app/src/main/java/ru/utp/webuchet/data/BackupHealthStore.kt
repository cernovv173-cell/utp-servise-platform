package ru.utp.webuchet.data

import android.content.Context

/** Small local marker for the latest successfully written and re-opened encrypted portable backup. */
class BackupHealthStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    val lastVerifiedAt: Long?
        get() = preferences.getLong(KEY_LAST_VERIFIED, 0L).takeIf { it > 0L }

    fun recordVerified(at: Long = System.currentTimeMillis()) {
        preferences.edit().putLong(KEY_LAST_VERIFIED, at).apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "verified_backup_health"
        const val KEY_LAST_VERIFIED = "last_verified_at"
    }
}
