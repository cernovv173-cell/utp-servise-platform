package ru.utp.webuchet.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdatePolicyTest {
    @Test
    fun onlyFullAdministratorWithoutTemporaryPasswordCanConnectUpdates() {
        assertTrue(isFullAdministratorAccount("ADMIN", isAdminAssistant = false, mustChangePassword = false))
        assertFalse(isFullAdministratorAccount("ADMIN", isAdminAssistant = true, mustChangePassword = false))
        assertFalse(isFullAdministratorAccount("TECHNICIAN", isAdminAssistant = false, mustChangePassword = false))
        assertFalse(isFullAdministratorAccount("ADMIN", isAdminAssistant = false, mustChangePassword = true))
        assertFalse(isFullAdministratorAccount(null, isAdminAssistant = false, mustChangePassword = false))
    }

    @Test
    fun onlyHigherBuildNumbersAreOfferedAsUpdates() {
        assertTrue(isNewerAppBuild(currentVersionCode = 3, latestVersionCode = 4))
        assertFalse(isNewerAppBuild(currentVersionCode = 4, latestVersionCode = 4))
        assertFalse(isNewerAppBuild(currentVersionCode = 5, latestVersionCode = 4))
    }
}
