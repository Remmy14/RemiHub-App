package com.alex.remihub.auth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthRefreshSessionTest {
    @Test fun pendingCheckRetainsOnlyTheSameVerifiedSession() {
        val verified = AuthAccessSnapshot().verified("member-a")
        assertTrue(verified.ready)
        val pending = verified.pendingRefresh()
        assertTrue(pending.checking)
        assertTrue(pending.ready)
        assertFalse(pending.unavailable)
        assertTrue(verified.matches("member-a"))
        assertFalse(verified.matches("member-b"))
        assertFalse(AuthAccessSnapshot().matches("member-a"))
    }

    @Test fun failedCheckDropsPrivateAccessAndSuccessfulRetryRestoresIt() {
        val failed = AuthAccessSnapshot().verified("member-a").failed()
        assertFalse(failed.ready)
        assertTrue(failed.unavailable)
        assertFalse(failed.checking)
        assertFalse(failed.pendingRefresh().ready)
        val retried = failed.verified("member-a")
        assertTrue(retried.ready)
        assertFalse(retried.unavailable)
        assertFalse(retried.checking)
    }
}
