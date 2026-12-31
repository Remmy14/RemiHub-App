package com.alex.remihub.settings

import com.alex.remihub.auth.AuthenticatedUser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsIdentityTest {
    @Test fun syntheticSettingsNeverExposeTheAuthenticatedIdentity() {
        val real = AuthenticatedUser("real-id", "person@example.com", "Personal name", "member", emptyList())
        val synthetic = settingsIdentity(real, "QA review account")
        assertEquals("QA review account", synthetic.name)
        assertNull(synthetic.email)
    }

    @Test fun productionDisplayRemainsTheSame() {
        val real = AuthenticatedUser("real-id", "person@example.com", "Personal name", "admin", listOf("*"))
        assertEquals("Personal name", settingsIdentity(real, null).name)
        assertEquals("person@example.com", settingsIdentity(real, null).email)
        assertEquals("person@example.com", settingsIdentity(real.copy(display_name = null), null).name)
        assertNull(settingsIdentity(real.copy(display_name = null), null).email)
    }
}
