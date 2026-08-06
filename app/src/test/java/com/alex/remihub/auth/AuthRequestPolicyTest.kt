package com.alex.remihub.auth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthRequestPolicyTest {
    @Test
    fun currentRaceReadRequestsRemainPublic() {
        val publicRaceGets = listOf(
            "/race/getPools",
            "/race/getPoolAssignments",
            "/race/getDraftOrder",
            "/race/getCurrentPick",
            "/race/getRecentPicks",
            "/race/getDraftStatus",
            "/race/getLeaderboard",
            "/race/getStartingGridStatus",
            "/race/getArchives",
            "/race/getArchiveEntries",
        )

        publicRaceGets.forEach { path ->
            assertTrue(path, AuthRequestPolicy.isPublicRequest("GET", path))
            assertTrue(path, AuthRequestPolicy.isPublicRequest("get", path))
        }
    }

    @Test
    fun raceAdministrationRequestsRequireAuthentication() {
        val adminRacePosts = listOf(
            "/race/createPool",
            "/race/submitDraftOrder",
            "/race/resetStatus",
            "/race/startDraftNow",
            "/race/submitPick",
            "/race/startRace",
            "/race/stopRace",
        )

        adminRacePosts.forEach { path ->
            assertFalse(path, AuthRequestPolicy.isPublicRequest("POST", path))
        }
    }

    @Test
    fun unknownRaceRequestsRequireAuthentication() {
        assertFalse(AuthRequestPolicy.isPublicRequest("POST", "/race/futureMutation"))
        assertFalse(AuthRequestPolicy.isPublicRequest("GET", "/race/futureRead"))
        assertFalse(AuthRequestPolicy.isPublicRequest("GET", "/race/draft/123"))
        assertFalse(AuthRequestPolicy.isPublicRequest("GET", "/race"))
    }

    @Test
    fun unrelatedPathsRequireAuthentication() {
        assertFalse(AuthRequestPolicy.isPublicRequest("GET", "/app-update/latest"))
        assertFalse(AuthRequestPolicy.isPublicRequest("GET", "/finance/accounts"))
        assertFalse(AuthRequestPolicy.isPublicRequest("GET", "/agent/cards"))
        assertFalse(AuthRequestPolicy.isPublicRequest("GET", "/racer"))
    }
}
