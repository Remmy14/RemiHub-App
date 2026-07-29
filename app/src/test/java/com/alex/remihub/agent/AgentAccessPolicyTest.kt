package com.alex.remihub.agent

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentAccessPolicyTest {
    @Test
    fun adminRoleCanSeeOperatorModule() {
        assertTrue(AgentAccessPolicy.isAdmin("admin"))
        assertTrue(AgentAccessPolicy.isAdmin(" ADMIN "))
    }

    @Test
    fun nonAdminRolesCannotSeeOperatorModule() {
        assertFalse(AgentAccessPolicy.isAdmin("user"))
        assertFalse(AgentAccessPolicy.isAdmin(""))
    }
}
