package ru.utp.webuchet.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Stores only the separately scoped Samurai sync token, encrypted with its own Android Keystore key. */
internal class SamuraiSyncTokenStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun readToken(): String? {
        val encodedIv = preferences.getString(IV_KEY, null) ?: return null
        val encodedCiphertext = preferences.getString(TOKEN_KEY, null) ?: return null
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                getOrCreateKey(),
                GCMParameterSpec(GCM_TAG_BITS, Base64.decode(encodedIv, Base64.NO_WRAP)),
            )
            String(cipher.doFinal(Base64.decode(encodedCiphertext, Base64.NO_WRAP)), StandardCharsets.UTF_8)
                .takeIf { TOKEN_PATTERN.matches(it) }
        } catch (_: Exception) {
            clearConnection()
            null
        }
    }

    fun saveToken(token: String) {
        require(TOKEN_PATTERN.matches(token))
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(token.toByteArray(StandardCharsets.UTF_8))
        preferences.edit {
            putString(IV_KEY, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            putString(TOKEN_KEY, Base64.encodeToString(encrypted, Base64.NO_WRAP))
            putBoolean(UPLOAD_CONSENT_KEY, false)
            putBoolean(AUTO_SYNC_ENABLED_KEY, true)
            putString(AUTO_SYNC_STATUS_KEY, SamuraiAutoSyncStatus.QUEUED.storedValue)
            putBoolean(REGIONAL_WEBSITE_CHECK_CONSENT_KEY, false)
            remove(LAST_SUCCESSFUL_SYNC_KEY)
        }
    }

    fun hasUploadConsent(): Boolean = preferences.getBoolean(UPLOAD_CONSENT_KEY, false)

    fun isAutoSyncEnabled(): Boolean = if (preferences.contains(AUTO_SYNC_ENABLED_KEY)) {
        preferences.getBoolean(AUTO_SYNC_ENABLED_KEY, false)
    } else {
        // Existing paired phones opt into automatic sync by default after this upgrade.
        readToken() != null
    }

    fun setAutoSyncEnabled(enabled: Boolean) {
        preferences.edit { putBoolean(AUTO_SYNC_ENABLED_KEY, enabled) }
    }

    fun autoSyncStatus(): SamuraiAutoSyncStatus =
        SamuraiAutoSyncStatus.fromStoredValue(preferences.getString(AUTO_SYNC_STATUS_KEY, null))

    fun setAutoSyncStatus(status: SamuraiAutoSyncStatus) {
        preferences.edit { putString(AUTO_SYNC_STATUS_KEY, status.storedValue) }
    }

    fun hasRegionalWebsiteCheckConsent(): Boolean =
        preferences.getBoolean(REGIONAL_WEBSITE_CHECK_CONSENT_KEY, false)

    fun grantRegionalWebsiteCheckConsent() {
        preferences.edit { putBoolean(REGIONAL_WEBSITE_CHECK_CONSENT_KEY, true) }
    }

    fun lastSuccessfulSyncAt(): Long? =
        if (preferences.contains(LAST_SUCCESSFUL_SYNC_KEY)) preferences.getLong(LAST_SUCCESSFUL_SYNC_KEY, 0L) else null

    fun recordSuccessfulSync(at: Long = System.currentTimeMillis()) {
        preferences.edit { putLong(LAST_SUCCESSFUL_SYNC_KEY, at) }
    }

    fun grantUploadConsent() {
        preferences.edit { putBoolean(UPLOAD_CONSENT_KEY, true) }
    }

    fun clearConnection() {
        preferences.edit {
            remove(IV_KEY)
            remove(TOKEN_KEY)
            remove(UPLOAD_CONSENT_KEY)
            remove(AUTO_SYNC_ENABLED_KEY)
            remove(AUTO_SYNC_STATUS_KEY)
            remove(REGIONAL_WEBSITE_CHECK_CONSENT_KEY)
            remove(LAST_SUCCESSFUL_SYNC_KEY)
        }
        runCatching {
            KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }.deleteEntry(KEY_ALIAS)
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val KEY_ALIAS = "ru.utp.webuchet.samurai-sync-token.v1"
        const val PREFERENCES_NAME = "samurai_sync_connection"
        const val IV_KEY = "iv"
        const val TOKEN_KEY = "encrypted_token"
        const val UPLOAD_CONSENT_KEY = "upload_consent"
        const val AUTO_SYNC_ENABLED_KEY = "auto_sync_enabled"
        const val AUTO_SYNC_STATUS_KEY = "auto_sync_status"
        const val REGIONAL_WEBSITE_CHECK_CONSENT_KEY = "regional_website_check_consent"
        const val LAST_SUCCESSFUL_SYNC_KEY = "last_successful_sync_at"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_BITS = 128
        val TOKEN_PATTERN = Regex("[A-Za-z0-9_-]{43}")
    }
}
