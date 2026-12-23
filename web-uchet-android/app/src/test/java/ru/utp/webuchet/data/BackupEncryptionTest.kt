package ru.utp.webuchet.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupEncryptionTest {
    private val passphrase = "correct horse battery staple"

    @Test
    fun `encrypted backup round trips with correct passphrase`() {
        val original = ByteArray(16_384) { index -> (index * 31).toByte() }
        val encrypted = ByteArrayOutputStream()
        BackupEncryption.encrypt(ByteArrayInputStream(original), encrypted, passphrase)

        val backupBytes = encrypted.toByteArray()
        assertEquals(true, BackupEncryption.hasEncryptedHeader(backupBytes))
        assertEquals(600_000, readIterations(backupBytes))

        val restored = ByteArrayOutputStream()
        BackupEncryption.decrypt(ByteArrayInputStream(backupBytes), restored, passphrase)
        assertArrayEquals(original, restored.toByteArray())
    }

    @Test
    fun `wrong passphrase is rejected`() {
        val encrypted = ByteArrayOutputStream()
        BackupEncryption.encrypt(ByteArrayInputStream(byteArrayOf(1, 2, 3)), encrypted, passphrase)

        assertThrows(IllegalArgumentException::class.java) {
            BackupEncryption.decrypt(
                ByteArrayInputStream(encrypted.toByteArray()),
                ByteArrayOutputStream(),
                "different passphrase",
            )
        }
    }

    @Test
    fun `modified authentication tag is rejected`() {
        val encrypted = ByteArrayOutputStream()
        BackupEncryption.encrypt(ByteArrayInputStream(byteArrayOf(1, 2, 3)), encrypted, passphrase)
        val damaged = encrypted.toByteArray().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() }

        assertThrows(IllegalArgumentException::class.java) {
            BackupEncryption.decrypt(
                ByteArrayInputStream(damaged),
                ByteArrayOutputStream(),
                passphrase,
            )
        }
    }

    @Test
    fun `unsupported backup header is rejected before decryption`() {
        val encrypted = ByteArrayOutputStream()
        BackupEncryption.encrypt(ByteArrayInputStream(byteArrayOf(7)), encrypted, passphrase)
        val unsupported = encrypted.toByteArray().also { it[4] = 99 }

        val failure = assertThrows(IllegalArgumentException::class.java) {
            BackupEncryption.decrypt(
                ByteArrayInputStream(unsupported),
                ByteArrayOutputStream(),
                passphrase,
            )
        }
        assertEquals(true, failure.message?.contains("не поддерживается"))
    }

    private fun readIterations(bytes: ByteArray): Int =
        ((bytes[6].toInt() and 0xff) shl 24) or
            ((bytes[7].toInt() and 0xff) shl 16) or
            ((bytes[8].toInt() and 0xff) shl 8) or
            (bytes[9].toInt() and 0xff)
}
