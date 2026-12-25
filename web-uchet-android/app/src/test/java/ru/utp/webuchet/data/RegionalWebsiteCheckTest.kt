package ru.utp.webuchet.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class RegionalWebsiteCheckTest {
    @Test
    fun `regional origin strips path query and fragment`() {
        assertEquals(
            "https://example.org",
            regionalWebsiteOrigin("example.org/account?private=value#section"),
        )
        assertEquals("http://example.org", regionalWebsiteOrigin("http://example.org/path"))
        assertEquals("https://xn--e1afmkfd.xn--p1ai", regionalWebsiteOrigin("пример.рф/path"))
    }

    @Test
    fun `regional origin rejects unsafe authority and nonstandard ports`() {
        assertNull(regionalWebsiteOrigin("https://user:password@example.org/path"))
        assertNull(regionalWebsiteOrigin("https://example.org:8443/path"))
        assertNull(regionalWebsiteOrigin("ftp://example.org/file"))
        assertNull(regionalWebsiteOrigin(""))
    }

    @Test
    fun `regional response is parsed without retaining extra upstream fields`() {
        val parsed = parseRegionalWebsiteCheckResults(
            listOf(
                RegionalWebsiteCheckPayload(
                    regionId = "RU",
                    state = "checked",
                    reachable = true,
                    httpStatus = 200,
                    latencyMs = 52,
                    tlsValid = true,
                    tlsExpiresAt = 1_807_171_199_000L,
                    errorCode = null,
                ),
                RegionalWebsiteCheckPayload(
                    regionId = "DE",
                    state = "not_configured",
                    reachable = null,
                    httpStatus = null,
                    latencyMs = null,
                    tlsValid = null,
                    tlsExpiresAt = null,
                    errorCode = null,
                ),
            ),
            setOf(RegionalWebsiteRegion.RU, RegionalWebsiteRegion.DE),
        )

        assertEquals(2, parsed.size)
        assertEquals(RegionalWebsiteCheckState.CHECKED, parsed[0].state)
        assertEquals(200, parsed[0].httpStatus)
        assertEquals(52L, parsed[0].latencyMs)
        assertEquals(RegionalWebsiteRegion.DE, parsed[1].region)
        assertEquals(RegionalWebsiteCheckState.NOT_CONFIGURED, parsed[1].state)
    }

    @Test
    fun `regional response rejects missing or duplicate regions`() {
        val oneRegion = RegionalWebsiteCheckPayload(
            regionId = "RU",
            state = "checked",
            reachable = true,
            httpStatus = 200,
            latencyMs = 1,
            tlsValid = true,
            tlsExpiresAt = null,
            errorCode = null,
        )
        assertThrows(SamuraiSyncException::class.java) {
            parseRegionalWebsiteCheckResults(
                listOf(oneRegion),
                setOf(RegionalWebsiteRegion.RU, RegionalWebsiteRegion.DE),
            )
        }
        assertThrows(SamuraiSyncException::class.java) {
            parseRegionalWebsiteCheckResults(
                listOf(oneRegion, oneRegion),
                setOf(RegionalWebsiteRegion.RU),
            )
        }
    }
}
