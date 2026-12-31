package com.alex.remihub

import com.alex.remihub.agent.AgentService
import com.alex.remihub.auth.AuthenticatedUser
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.http.GET

class QaCodexQuotaGuardTest {
    @Test fun fixtureRequiresExactDebugPackageAndOrigin() {
        assertTrue(isQaCodexFixtureBuild(true, "com.alex.remihub.qa", "https://qa.remillard.xyz/"))
        assertFalse(isQaCodexFixtureBuild(false, "com.alex.remihub.qa", "https://qa.remillard.xyz/"))
        assertFalse(isQaCodexFixtureBuild(true, "com.alex.remihub", "https://qa.remillard.xyz/"))
        assertFalse(isQaCodexFixtureBuild(true, "com.alex.remihub.qa", "https://hub.remillard.xyz/"))
    }

    @Test fun signedInGuestCanStayOnFixtureOnlyInExactQaBuild() {
        val guest = AuthenticatedUser("synthetic-guest", "guest@example.invalid", null, "member", emptyList())
        val qaGate = isQaCodexFixtureBuild(true, "com.alex.remihub.qa", "https://qa.remillard.xyz/")
        assertTrue(canKeepCurrentRoute(guest, QA_CODEX_QUOTA_ROUTE, true, qaGate))
        assertTrue(canKeepCurrentRoute(guest, QA_CODEX_QUOTA_ROUTE, false, qaGate))
        for (gate in listOf(
            isQaCodexFixtureBuild(false, "com.alex.remihub.qa", "https://qa.remillard.xyz/"),
            isQaCodexFixtureBuild(true, "com.alex.remihub", "https://qa.remillard.xyz/"),
            isQaCodexFixtureBuild(true, "com.alex.remihub.qa", "https://hub.remillard.xyz/")
        )) assertFalse(canKeepCurrentRoute(guest, QA_CODEX_QUOTA_ROUTE, true, gate))
        assertFalse(canKeepCurrentRoute(guest, Screen.Agent.route, true, qaGate))
        assertFalse(canKeepCurrentRoute(guest, Screen.CodexUsage.route, true, qaGate))
        val admin = guest.copy(role = "admin")
        assertTrue(canKeepCurrentRoute(admin, Screen.Agent.route, true, qaGate))
    }

    @Test fun productionQuotaWiringRemainsAgentEndpoint() {
        val method = AgentService::class.java.methods.single { it.name == "quota" }
        assertEquals("agent/usage/quota", method.getAnnotation(GET::class.java).value)
    }

}
