package com.alex.remihub.auth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthRequestPolicyTest {
    @Test
    fun raceApiPathsRemainPublic() {
        assertTrue(AuthRequestPolicy.isPublicPath("/race"))
        assertTrue(AuthRequestPolicy.isPublicPath("/race/getPools"))
        assertTrue(AuthRequestPolicy.isPublicPath("/race/draft/123"))
    }

    @Test
    fun unrelatedPathsRequireAuthentication() {
        assertFalse(AuthRequestPolicy.isPublicPath("/app-update/latest"))
        assertFalse(AuthRequestPolicy.isPublicPath("/finance/accounts"))
        assertFalse(AuthRequestPolicy.isPublicPath("/agent/cards"))
        assertFalse(AuthRequestPolicy.isPublicPath("/racer"))
    }
}
