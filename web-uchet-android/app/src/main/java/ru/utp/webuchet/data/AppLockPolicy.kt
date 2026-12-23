package ru.utp.webuchet.data

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Local app-lock PIN policy. Only a salted PBKDF2 hash is stored on the device;
 * the PIN itself never leaves the phone and is not part of portable backups.
 */
data class PinRecord(
    val version: Int,
    val pinLength: Int,
    val iterations: Int,
    val saltBase64: String,
    val hashBase64: String,
)

sealed interface PinCheckResult {
    data object Success : PinCheckResult
    data class Wrong(val remainingAttempts: Int) : PinCheckResult
    data class Locked(val remainingMillis: Long) : PinCheckResult
}

object AppLockPolicy {
    const val MIN_PIN_LENGTH = 4
    const val MAX_PIN_LENGTH = 8
    const val MAX_ATTEMPTS = 5
    const val LOCKOUT_MILLIS = 30_000L
    const val DEFAULT_ITERATIONS = 200_000

    private const val RECORD_VERSION = 1
    private const val SALT_BYTES = 16
    private const val HASH_BITS = 256
    private const val HASH_BYTES = HASH_BITS / 8
    private const val MAX_ITERATIONS = 2_000_000
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"

    fun isValidFormat(pin: CharSequence): Boolean =
        pin.length in MIN_PIN_LENGTH..MAX_PIN_LENGTH && pin.all { it in '0'..'9' }

    /** Rejects codes anyone would try first: 0000, 111111, 1234, 987654 and similar runs. */
    fun isWeak(pin: CharSequence): Boolean {
        val digits = pin.map { it - '0' }
        if (digits.isEmpty()) return true
        if (digits.distinct().size == 1) return true
        if (digits.size < 2) return false
        val step = digits[1] - digits[0]
        if (step != 1 && step != -1) return false
        return digits.zipWithNext().all { (left, right) -> right - left == step }
    }

    fun createRecord(
        pin: CharSequence,
        iterations: Int = DEFAULT_ITERATIONS,
        random: SecureRandom = SecureRandom(),
    ): PinRecord {
        require(isValidFormat(pin)) { "ПИН-код должен состоять из $MIN_PIN_LENGTH–$MAX_PIN_LENGTH цифр." }
        require(iterations in 1..MAX_ITERATIONS) { "Недопустимое число итераций." }
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val hash = derive(pin, salt, iterations)
        return PinRecord(
            version = RECORD_VERSION,
            pinLength = pin.length,
            iterations = iterations,
            saltBase64 = Base64.getEncoder().encodeToString(salt),
            hashBase64 = Base64.getEncoder().encodeToString(hash),
        )
    }

    fun verify(pin: CharSequence, record: PinRecord): Boolean {
        if (record.version != RECORD_VERSION) return false
        if (pin.length != record.pinLength) return false
        if (record.iterations !in 1..MAX_ITERATIONS) return false
        val salt = decode(record.saltBase64) ?: return false
        val expected = decode(record.hashBase64) ?: return false
        if (salt.size != SALT_BYTES || expected.size != HASH_BYTES) return false
        val actual = derive(pin, salt, record.iterations)
        return MessageDigest.isEqual(actual, expected)
    }

    private fun derive(pin: CharSequence, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(pin.toString().toCharArray(), salt, iterations, HASH_BITS)
        try {
            return SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun decode(text: String): ByteArray? = try {
        Base64.getDecoder().decode(text)
    } catch (_: IllegalArgumentException) {
        null
    }
}
