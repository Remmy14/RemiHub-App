package com.alex.remihub.settings

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteSettingsContractTest {
    private val gson = Gson()

    @Test
    fun landingPageSettingsUseBackendFieldNames() {
        val settings = LandingPageSettings(showRaceCenter = false, showRaceDraft = true)
        assertEquals(
            "{\"show_race_center\":false,\"show_race_draft\":true}",
            gson.toJson(settings)
        )
        assertEquals(settings, gson.fromJson(gson.toJson(settings), LandingPageSettings::class.java))
    }

    @Test
    fun userAccessPayloadReplacesCompleteGrantSetIncludingUnknownKeys() {
        val user = gson.fromJson(
            """{"id":"1","firebase_uid":"abc","email":"member@example.com","role":"member","is_active":true,"modules":["pool","future_module"],"last_login_at":null}""",
            EnrolledUser::class.java
        )
        assertTrue(canEditAccess(user))
        assertTrue(grantOptions(user.modules).any { it.key == "future_module" })
        assertEquals(listOf("future_module", "pool"), replacementGrants(user.modules + "pool"))
        assertEquals("{\"is_active\":false,\"modules\":[\"future_module\",\"pool\"]}",
            gson.toJson(UpdateMemberAccessRequest(false, replacementGrants(user.modules))))
        assertEquals(emptyList<String>(), replacementGrants(emptyList()))
    }

    @Test
    fun administratorCannotBeEdited() {
        val admin = EnrolledUser("1", "uid", "admin@example.com", null,
            "admin", true, emptyList(), null)
        assertFalse(canEditAccess(admin))
    }
}
