package ru.utp.webuchet.data

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase as PlatformSQLiteDatabase
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import net.zetetic.database.sqlcipher.SQLiteDatabase as CipherSQLiteDatabase
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Key material for one LocalDatabase helper. The passphrase is never stored as plaintext. */
internal data class EncryptedDatabaseConfig(
    val databaseName: String,
    val passphrase: String,
    val legacyBackupToDelete: File? = null,
)

/**
 * Migrates the existing Android SQLite file into SQLCipher once. The old file is retained until
 * the encrypted copy has been opened successfully by LocalDatabase.
 */
internal object DatabaseEncryption {
    private const val DATABASE_NAME = "web_uchet_local.db"
    private const val STAGING_NAME = "web_uchet_local_migrating.db"
    private const val LEGACY_NAME = "web_uchet_local_legacy.db"
    private const val PREFERENCES_NAME = "encrypted_database_key"
    private const val KEY_ALIAS = "ru.utp.webuchet.database-key.v1"
    private const val IV_KEY = "iv"
    private const val CIPHERTEXT_KEY = "ciphertext"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val RAW_KEY_BYTES = 32
    private val tableOrder = listOf(
        "clients", "projects", "payments", "project_expenses", "project_tasks", "project_links",
        "project_attachments", "client_interactions", "service_renewals", "project_time_entries",
        "project_estimate_items",
    )

    @Synchronized
    fun prepare(context: Context): EncryptedDatabaseConfig {
        System.loadLibrary("sqlcipher")
        val appContext = context.applicationContext
        val database = appContext.getDatabasePath(DATABASE_NAME)
        val staging = appContext.getDatabasePath(STAGING_NAME)
        val legacyBackup = appContext.getDatabasePath(LEGACY_NAME)
        check(database.parentFile?.let { it.exists() || it.mkdirs() } == true) { "Не удалось подготовить защищённую папку базы данных." }

        var passphrase = readPassphrase(appContext)
        if (!database.exists() && legacyBackup.exists()) {
            check(legacyBackup.renameTo(database)) {
                "Не удалось безопасно вернуть исходную базу. Исходный файл сохранён."
            }
        }

        if (database.exists() && passphrase != null && isReadableEncrypted(database, passphrase)) {
            deleteSidecars(staging)
            staging.delete()
            val backupToDelete = legacyBackup.takeIf { it.exists() }
            return EncryptedDatabaseConfig(DATABASE_NAME, passphrase, backupToDelete)
        }

        if (database.exists()) {
            val plaintext = openLegacy(database)
            try {
                verifyPlaintext(plaintext)
                if (passphrase == null) {
                    passphrase = createPassphrase()
                    savePassphrase(appContext, passphrase)
                }
                migratePlaintext(appContext, plaintext, staging, passphrase)
                checkpointPlaintext(plaintext)
            } finally {
                plaintext.close()
            }
            replacePlaintextWithEncrypted(database, staging, legacyBackup)
            return EncryptedDatabaseConfig(DATABASE_NAME, passphrase, legacyBackup)
        }

        if (staging.exists()) {
            if (passphrase != null && isReadableEncrypted(staging, passphrase)) {
                check(staging.renameTo(database)) { "Не удалось завершить безопасную миграцию базы." }
                return EncryptedDatabaseConfig(DATABASE_NAME, passphrase)
            }
            throw IllegalStateException("Найдена незавершённая миграция базы. Файлы сохранены; повторная инициализация остановлена ради защиты данных.")
        }

        if (passphrase == null) {
            passphrase = createPassphrase()
            savePassphrase(appContext, passphrase)
        }
        return EncryptedDatabaseConfig(DATABASE_NAME, passphrase)
    }

    private fun openLegacy(file: File): PlatformSQLiteDatabase = try {
        PlatformSQLiteDatabase.openDatabase(file.absolutePath, null, PlatformSQLiteDatabase.OPEN_READWRITE)
    } catch (failure: Exception) {
        throw IllegalStateException(
            "Не удалось прочитать или безопасно расшифровать локальную базу. Исходный файл не изменён. " +
                "Если ключ приложения недоступен, восстановите данные из сохранённой копии .wubak.",
            failure,
        )
    }

    private fun verifyPlaintext(database: PlatformSQLiteDatabase) {
        val result = database.rawQuery("PRAGMA integrity_check", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else ""
        }
        check(result.equals("ok", ignoreCase = true)) { "Исходная база не прошла проверку целостности; она оставлена без изменений." }
        val tables = database.rawQuery(
            "SELECT name FROM sqlite_master WHERE type='table' AND name='clients'",
            null,
        ).use { it.moveToFirst() }
        check(tables) { "В исходной базе не найдены данные приложения; файл оставлен без изменений." }
    }

    private fun migratePlaintext(
        context: Context,
        plaintext: PlatformSQLiteDatabase,
        staging: File,
        passphrase: String,
    ) {
        deleteSidecars(staging)
        staging.delete()
        val stagedConfig = EncryptedDatabaseConfig(STAGING_NAME, passphrase)
        val staged = LocalDatabase(context, stagedConfig)
        try {
            val encrypted = staged.writableDatabase
            encrypted.beginTransaction()
            try {
                tableOrder.forEach { table -> copyTableIfPresent(plaintext, encrypted, table) }
                encrypted.setTransactionSuccessful()
            } finally {
                encrypted.endTransaction()
            }
            verifyEncrypted(encrypted)
            verifyCopiedRows(plaintext, encrypted)
        } catch (failure: Exception) {
            staged.close()
            deleteSidecars(staging)
            staging.delete()
            throw IllegalStateException(
                "Не удалось проверить зашифрованную копию. Исходная база оставлена без изменений.",
                failure,
            )
        }
        staged.close()
    }

    private fun checkpointPlaintext(database: PlatformSQLiteDatabase) {
        val journalMode = database.rawQuery("PRAGMA journal_mode", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else ""
        }
        if (!journalMode.equals("wal", ignoreCase = true)) return
        database.rawQuery("PRAGMA wal_checkpoint(FULL)", null).use { cursor ->
            check(cursor.moveToFirst() && cursor.getInt(0) == 0) {
                "Исходная база занята и не прошла проверку журнала. Она оставлена без изменений."
            }
        }
    }

    private fun replacePlaintextWithEncrypted(original: File, staging: File, legacyBackup: File) {
        deleteSidecars(original)
        check(!legacyBackup.exists() || legacyBackup.delete()) { "Не удалось подготовить безопасный откат базы." }
        check(original.renameTo(legacyBackup)) { "Не удалось сохранить исходную базу перед заменой." }
        if (!staging.renameTo(original)) {
            val restored = legacyBackup.renameTo(original)
            throw IllegalStateException(
                if (restored) "Не удалось завершить миграцию. Исходная база восстановлена без изменений."
                else "Не удалось завершить миграцию. Исходный файл сохранён как резервная база и будет возвращён при следующем запуске.",
            )
        }
        deleteSidecars(staging)
    }

    private fun copyTableIfPresent(
        source: PlatformSQLiteDatabase,
        destination: CipherSQLiteDatabase,
        table: String,
    ) {
        val exists = tableExists(source, table)
        if (!exists) return
        source.rawQuery("SELECT * FROM `$table`", null).use { cursor ->
            while (cursor.moveToNext()) {
                val values = cursor.toContentValues()
                if (values.size() > 0) destination.insertOrThrow(table, null, values)
            }
        }
    }

    private fun Cursor.toContentValues(): android.content.ContentValues = android.content.ContentValues().also { values ->
        for (index in columnNames.indices) {
            val name = columnNames[index]
            when (getType(index)) {
                Cursor.FIELD_TYPE_NULL -> values.putNull(name)
                Cursor.FIELD_TYPE_INTEGER -> values.put(name, getLong(index))
                Cursor.FIELD_TYPE_FLOAT -> values.put(name, getDouble(index))
                Cursor.FIELD_TYPE_STRING -> values.put(name, getString(index))
                Cursor.FIELD_TYPE_BLOB -> values.put(name, getBlob(index))
            }
        }
    }

    private fun verifyCopiedRows(source: PlatformSQLiteDatabase, destination: CipherSQLiteDatabase) {
        tableOrder.forEach { table ->
            val sourceCount = if (tableExists(source, table)) source.rawQuery("SELECT COUNT(*) FROM `$table`", null).use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0) else 0L
            } else 0L
            val destinationCount = destination.rawQuery("SELECT COUNT(*) FROM `$table`", null).use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0) else 0L
            }
            check(sourceCount == destinationCount) { "Не совпало число записей в таблице $table." }
        }
    }

    private fun tableExists(database: PlatformSQLiteDatabase, table: String): Boolean = database.rawQuery(
        "SELECT 1 FROM sqlite_master WHERE type='table' AND name=?",
        arrayOf(table),
    ).use { it.moveToFirst() }

    private fun verifyEncrypted(database: CipherSQLiteDatabase) {
        val result = database.rawQuery("PRAGMA integrity_check", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else ""
        }
        check(result.equals("ok", ignoreCase = true)) { "Зашифрованная база не прошла проверку целостности." }
    }

    private fun isReadableEncrypted(file: File, passphrase: String): Boolean = try {
        CipherSQLiteDatabase.openDatabase(
            file.absolutePath,
            passphrase,
            null,
            CipherSQLiteDatabase.OPEN_READWRITE,
            null,
        ).use { database ->
            database.rawQuery("SELECT count(*) FROM sqlite_master", null).use { cursor ->
                check(cursor.moveToFirst()) { "Зашифрованная база не открылась." }
            }
        }
        true
    } catch (_: Exception) {
        false
    }

    private fun createPassphrase(): String {
        val bytes = ByteArray(RAW_KEY_BYTES).also(SecureRandom()::nextBytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun savePassphrase(context: Context, passphrase: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKeystoreKey())
        val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
        val saved = preferences.edit()
            .putString(IV_KEY, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString(CIPHERTEXT_KEY, Base64.encodeToString(cipher.doFinal(passphrase.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP))
            .commit()
        check(saved) { "Не удалось защитить ключ базы данных в Android Keystore." }
    }

    private fun readPassphrase(context: Context): String? {
        val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
        val encodedIv = preferences.getString(IV_KEY, null) ?: return null
        val encodedCiphertext = preferences.getString(CIPHERTEXT_KEY, null) ?: return null
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                getOrCreateKeystoreKey(),
                GCMParameterSpec(GCM_TAG_BITS, Base64.decode(encodedIv, Base64.NO_WRAP)),
            )
            String(cipher.doFinal(Base64.decode(encodedCiphertext, Base64.NO_WRAP)), Charsets.UTF_8)
                .takeIf { it.length == RAW_KEY_BYTES * 2 }
                ?: throw IllegalStateException("Повреждён ключ зашифрованной базы данных.")
        } catch (failure: Exception) {
            throw IllegalStateException(
                "Ключ локальной зашифрованной базы недоступен. Данные не удалены; восстановите их из резервной копии .wubak.",
                failure,
            )
        }
    }

    private fun getOrCreateKeystoreKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }

    private fun deleteSidecars(file: File) {
        listOf("-wal", "-shm", "-journal").forEach { suffix -> File(file.path + suffix).delete() }
    }
}
