package ru.utp.webuchet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockPolicyTest {
    private val pin = "4271"

    @Test
    fun `pin record verifies the original pin only`() {
        val record = AppLockPolicy.createRecord(pin, iterations = 1_000)

        assertEquals(4, record.pinLength)
        assertTrue(AppLockPolicy.verify(pin, record))
        assertFalse(AppLockPolicy.verify("4272", record))
        assertFalse(AppLockPolicy.verify("427", record))
        assertFalse(AppLockPolicy.verify("42710", record))
    }

    @Test
    fun `record keeps only a salted hash and never the pin`() {
        val first = AppLockPolicy.createRecord(pin, iterations = 1_000)
        val second = AppLockPolicy.createRecord(pin, iterations = 1_000)

        assertNotEquals(first.saltBase64, second.saltBase64)
        assertNotEquals(first.hashBase64, second.hashBase64)
        assertFalse(first.hashBase64.contains(pin))
        assertFalse(first.saltBase64.contains(pin))
    }

    @Test
    fun `format accepts four to eight digits`() {
        assertTrue(AppLockPolicy.isValidFormat("1234"))
        assertTrue(AppLockPolicy.isValidFormat("12345678"))
        assertFalse(AppLockPolicy.isValidFormat("123"))
        assertFalse(AppLockPolicy.isValidFormat("123456789"))
        assertFalse(AppLockPolicy.isValidFormat("12a4"))
        assertFalse(AppLockPolicy.isValidFormat(""))
    }

    @Test
    fun `simple codes are rejected as weak`() {
        listOf("0000", "1111", "999999", "1234", "4321", "345678", "8765").forEach { candidate ->
            assertTrue("$candidate should be weak", AppLockPolicy.isWeak(candidate))
        }
    }

    @Test
    fun `non sequential codes are not weak`() {
        listOf("4271", "1905", "246810", "5551").forEach { candidate ->
            assertFalse("$candidate should be accepted", AppLockPolicy.isWeak(candidate))
        }
    }

    @Test
    fun `invalid pin cannot be turned into a record`() {
        assertThrows(IllegalArgumentException::class.java) { AppLockPolicy.createRecord("12") }
        assertThrows(IllegalArgumentException::class.java) { AppLockPolicy.createRecord("12ab") }
    }

    @Test
    fun `damaged or foreign record is rejected`() {
        val record = AppLockPolicy.createRecord(pin, iterations = 1_000)

        assertFalse(AppLockPolicy.verify(pin, record.copy(version = 2)))
        assertFalse(AppLockPolicy.verify(pin, record.copy(iterations = 0)))
        assertFalse(AppLockPolicy.verify(pin, record.copy(saltBase64 = "not base64!")))
        assertFalse(AppLockPolicy.verify(pin, record.copy(hashBase64 = "")))
        assertFalse(AppLockPolicy.verify(pin, record.copy(pinLength = 6)))
        assertFalse(
            AppLockPolicy.verify(
                pin,
                record.copy(hashBase64 = record.hashBase64.dropLast(4) + "AAAA"),
            ),
        )
    }
}
