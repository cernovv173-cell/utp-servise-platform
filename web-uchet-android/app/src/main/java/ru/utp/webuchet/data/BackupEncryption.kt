package ru.utp.webuchet.data

import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Authenticated, password-based encryption for portable WebUchet backup files. */
internal object BackupEncryption {
    const val MIN_PASSPHRASE_LENGTH = 12
    const val MAX_ENCRYPTED_BYTES = 110 * 1024 * 1024

    private const val VERSION = 1
    private const val KDF_PBKDF2_HMAC_SHA256 = 1
    private const val PBKDF2_ITERATIONS = 600_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val TAG_BYTES = TAG_BITS / 8
    private val MAGIC = byteArrayOf('W'.code.toByte(), 'U'.code.toByte(), 'B'.code.toByte(), 'K'.code.toByte())
    private const val HEADER_BYTES = 4 + 1 + 1 + 4 + SALT_BYTES + IV_BYTES
    private const val MAX_ARCHIVE_BYTES = MAX_ENCRYPTED_BYTES - HEADER_BYTES - TAG_BYTES

    fun hasEncryptedHeader(prefix: ByteArray): Boolean =
        prefix.size >= MAGIC.size && prefix.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)

    fun encrypt(input: InputStream, output: OutputStream, passphrase: String) {
        require(passphrase.length >= MIN_PASSPHRASE_LENGTH) {
            "Используйте парольную фразу длиной не менее $MIN_PASSPHRASE_LENGTH символов."
        }

        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val header = ByteBuffer.allocate(HEADER_BYTES).order(ByteOrder.BIG_ENDIAN)
            .put(MAGIC)
            .put(VERSION.toByte())
            .put(KDF_PBKDF2_HMAC_SHA256.toByte())
            .putInt(PBKDF2_ITERATIONS)
            .put(salt)
            .put(iv)
            .array()
        val cipher = createCipher(Cipher.ENCRYPT_MODE, passphrase, salt, iv)
        var totalInputBytes = 0L
        var totalOutputBytes = header.size.toLong()
        output.write(header)

        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (count == 0) continue
            totalInputBytes += count
            require(totalInputBytes <= MAX_ARCHIVE_BYTES) { "Резервная копия слишком велика." }
            val encrypted = cipher.update(buffer, 0, count)
            if (encrypted != null && encrypted.isNotEmpty()) {
                totalOutputBytes += encrypted.size
                require(totalOutputBytes <= MAX_ENCRYPTED_BYTES) { "Резервная копия слишком велика." }
                output.write(encrypted)
            }
        }
        val finalBytes = cipher.doFinal()
        totalOutputBytes += finalBytes.size
        require(totalOutputBytes <= MAX_ENCRYPTED_BYTES) { "Резервная копия слишком велика." }
        output.write(finalBytes)
        output.flush()
    }

    fun decrypt(input: InputStream, output: OutputStream, passphrase: String) {
        require(passphrase.isNotEmpty()) { "Введите парольную фразу от резервной копии." }
        val header = ByteArray(HEADER_BYTES)
        var headerOffset = 0
        while (headerOffset < header.size) {
            val count = input.read(header, headerOffset, header.size - headerOffset)
            if (count < 0) throw IllegalArgumentException("Файл резервной копии повреждён или обрезан.")
            if (count == 0) continue
            headerOffset += count
        }

        val headerBuffer = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN)
        val magic = ByteArray(MAGIC.size).also { headerBuffer.get(it) }
        require(magic.contentEquals(MAGIC)) { "Это не зашифрованная копия приложения «Жизнь самурая»." }
        val version = headerBuffer.get().toInt() and 0xff
        val kdf = headerBuffer.get().toInt() and 0xff
        val iterations = headerBuffer.int
        require(version == VERSION && kdf == KDF_PBKDF2_HMAC_SHA256 && iterations == PBKDF2_ITERATIONS) {
            "Эта версия зашифрованной копии не поддерживается. Обновите приложение «Жизнь самурая»."
        }
        val salt = ByteArray(SALT_BYTES).also { headerBuffer.get(it) }
        val iv = ByteArray(IV_BYTES).also { headerBuffer.get(it) }
        val cipher = createCipher(Cipher.DECRYPT_MODE, passphrase, salt, iv)

        var totalInputBytes = HEADER_BYTES.toLong()
        var totalOutputBytes = 0L
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (count == 0) continue
            totalInputBytes += count
            require(totalInputBytes <= MAX_ENCRYPTED_BYTES) { "Файл резервной копии слишком велик." }
            val plain = cipher.update(buffer, 0, count)
            if (plain != null && plain.isNotEmpty()) {
                totalOutputBytes += plain.size
                require(totalOutputBytes <= MAX_ARCHIVE_BYTES) { "Расшифрованная копия слишком велика." }
                output.write(plain)
            }
        }

        val finalBytes = try {
            cipher.doFinal()
        } catch (failure: AEADBadTagException) {
            throw IllegalArgumentException(
                "Не удалось расшифровать копию: проверьте парольную фразу или целостность файла.",
                failure,
            )
        } catch (failure: GeneralSecurityException) {
            throw IllegalArgumentException(
                "Не удалось расшифровать копию: проверьте парольную фразу или целостность файла.",
                failure,
            )
        }
        totalOutputBytes += finalBytes.size
        require(totalOutputBytes <= MAX_ARCHIVE_BYTES) { "Расшифрованная копия слишком велика." }
        output.write(finalBytes)
        output.flush()
    }

    private fun createCipher(
        mode: Int,
        passphrase: String,
        salt: ByteArray,
        iv: ByteArray,
    ): Cipher {
        val characters = passphrase.toCharArray()
        val spec = PBEKeySpec(characters, salt, PBKDF2_ITERATIONS, KEY_BITS)
        characters.fill('\u0000')
        return try {
            val keyBytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec)
                .encoded
            try {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(mode, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(TAG_BITS, iv))
                cipher
            } finally {
                keyBytes.fill(0)
            }
        } catch (failure: GeneralSecurityException) {
            throw IllegalStateException("На устройстве недоступно шифрование резервной копии.", failure)
        } finally {
            spec.clearPassword()
        }
    }
}
