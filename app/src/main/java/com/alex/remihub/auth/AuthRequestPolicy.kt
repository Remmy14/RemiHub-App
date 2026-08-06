package com.alex.remihub.auth

object AuthRequestPolicy {
    private val publicRequests = setOf(
        RequestKey("GET", "/race/getPools"),
        RequestKey("GET", "/race/getPoolAssignments"),
        RequestKey("GET", "/race/getDraftOrder"),
        RequestKey("GET", "/race/getCurrentPick"),
        RequestKey("GET", "/race/getRecentPicks"),
        RequestKey("GET", "/race/getDraftStatus"),
        RequestKey("GET", "/race/getLeaderboard"),
        RequestKey("GET", "/race/getStartingGridStatus"),
        RequestKey("GET", "/race/getArchives"),
        RequestKey("GET", "/race/getArchiveEntries"),
    )

    fun isPublicRequest(method: String, encodedPath: String): Boolean {
        return RequestKey(method.uppercase(), encodedPath) in publicRequests
    }

    private data class RequestKey(
        val method: String,
        val encodedPath: String,
    )
}
