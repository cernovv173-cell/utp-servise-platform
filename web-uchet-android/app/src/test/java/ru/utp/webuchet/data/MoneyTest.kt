package ru.utp.webuchet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyTest {
    @Test
    fun parsesRublesToExactKopecks() {
        assertEquals(125_050L, parseMoneyKopecks("1 250,50"))
        assertEquals(99L, parseMoneyKopecks("0,99"))
        assertEquals(42_000L, parseMoneyKopecks("420"))
    }

    @Test
    fun rejectsInvalidOrRoundedMoney() {
        assertNull(parseMoneyKopecks(""))
        assertNull(parseMoneyKopecks("0"))
        assertNull(parseMoneyKopecks("-5"))
        assertNull(parseMoneyKopecks("1,009"))
        assertNull(parseMoneyKopecks("сто"))
    }

    @Test
    fun formatsWholeAndFractionalAmounts() {
        assertEquals("1 200 ₽", formatMoney(120_000))
        assertEquals("1 200,50 ₽", formatMoney(120_050))
        assertEquals("−5,25 ₽", formatMoney(-525))
    }

    @Test
    fun normalizesWebsiteAndPhone() {
        assertEquals("https://example.ru", normalizeWebsite("example.ru"))
        assertEquals("+74951234567", normalizePhoneKey("+7 (495) 123-45-67"))
        assertNull(normalizeWebsite("not a url"))
    }
}
