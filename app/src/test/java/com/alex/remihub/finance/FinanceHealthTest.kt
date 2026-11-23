package com.alex.remihub.finance

import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.alex.remihub.Screen
import com.alex.remihub.notifications.NotificationRouting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Retrofit
import retrofit2.HttpException
import retrofit2.converter.gson.GsonConverterFactory
import java.io.IOException
import retrofit2.http.GET
import retrofit2.http.POST

class FinanceHealthTest {
    private fun account(id: String, health: String, source: String = "plaid", included: Boolean = true) =
        FinanceAccountHealth(id, id, null, source, included, health, "STALE", null, null,
            null, emptyList(), "Server explanation", null)

    @Test fun serverHealthIsPreservedWhenLiveBalancesWereNotTested() {
        val cached = FinanceAccountVerification("UNKNOWN", "AVAILABLE", "UNKNOWN", null, null,
            "accounts_get", "VERIFIED", false, "VALID", "CACHED_INVENTORY_AVAILABLE")
        val healthy = account("cash", "HEALTHY").copy(verification = cached)
        assertEquals("HEALTHY", visibleHealthAccounts(listOf(healthy), "all", "").single().health)
        assertEquals("cash", visibleHealthAccounts(listOf(healthy), "healthy", "").single().accountId)
    }

    @Test fun filtersKeepExcludedAccountsInformationalAndSortIncludedAttentionFirst() {
        val rows = listOf(account("excluded", "BLOCKED", included = false),
            account("good", "HEALTHY"), account("problem", "BLOCKED"),
            account("manual", "WARNING", source = "manual"))
        assertEquals(listOf("problem", "manual", "good", "excluded"),
            visibleHealthAccounts(rows, "all", "").map { it.accountId })
        assertEquals(listOf("problem", "manual"), visibleHealthAccounts(rows, "attention", "").map { it.accountId })
        assertEquals(listOf("manual"), visibleHealthAccounts(rows, "manual", "man").map { it.accountId })
    }

    @Test fun configuredPlaidMetadataIsReachableForHealthyAndExcludedAccounts() {
        val configured = FinanceDirectoryAccount(
            id = "plaid-1", source = "plaid", sourceAccountId = "source-1",
            institutionLabel = "Bank", name = "Checking", officialName = null, mask = "1234",
            type = "depository", subtype = "checking", assetCategory = "cash",
            includeInNetWorth = true, displayName = null, displayOrder = null, updatedAt = null
        )
        val directory = listOf(configured)
        assertEquals(configured, configuredPlaidAccountForHealth(account("plaid-1", "HEALTHY"), directory))
        assertEquals(configured, configuredPlaidAccountForHealth(
            account("plaid-1", "HEALTHY", included = false), directory))
        assertEquals("finance/accounts/plaid-1", Screen.FinanceDirectoryAccount.routeFor(configured.id))
        assertEquals(null, configuredPlaidAccountForHealth(account("plaid-1", "HEALTHY", source = "manual"), directory))
        assertEquals(null, configuredPlaidAccountForHealth(account("different", "HEALTHY"), directory))
    }

    @Test fun monitoringOverviewCanExpandToEveryActiveIssue() {
        val issues = (1..5).map { number ->
            FinanceMonitorIssue("issue-$number", "PLAID_ACCOUNT_MISSING", "plaid", "warning",
                "account-$number", number, "2026-11-20T00:00:00Z", "2026-11-22T00:00:00Z")
        }
        assertEquals(3, visibleMonitoringIssues(issues, expanded = false).size)
        assertEquals(issues, visibleMonitoringIssues(issues, expanded = true))
        assertEquals("account-5", visibleMonitoringIssues(issues, expanded = true).last().sourceId)
    }

    @Test fun verificationTerminalAndConcurrentStatesAreDistinct() {
        fun run(status: String) = FinanceVerificationExecution(null, "manual", status, false, null, null,
            null, null, null)
        assertFalse(run("pending").isTerminal())
        assertFalse(run("running").isTerminal())
        assertTrue(run("completed").isTerminal())
        assertTrue(run("partially_completed").isTerminal())
        assertTrue(run("failed").isTerminal())
    }

    @Test fun tapDuringRunRestorationCannotSubmitAnotherVerification() {
        val restoring = FinanceHealthUiState()
        assertEquals(VerificationSubmission.RESTORING, verificationSubmission(restoring))
        assertEquals(VerificationSubmission.RESTORING, verificationSubmission(
            restoring.copy(savedRunId = "12345678-1234-1234-1234-123456789abc")))
        val restored = restoring.copy(runRestorePending = false,
            savedRunId = "12345678-1234-1234-1234-123456789abc")
        assertEquals(VerificationSubmission.RESUME, verificationSubmission(restored))
        assertEquals(VerificationSubmission.BUSY, verificationSubmission(restored.copy(verificationBusy = true)))
        assertEquals(VerificationSubmission.START, verificationSubmission(
            restoring.copy(runRestorePending = false)))
    }

    @Test fun idlessScheduledRunBlocksRepeatedTapsButAllowsLaterBackendCheckedAttempt() {
        val now = 1_800_000_000_000L
        val scheduled = FinanceVerificationExecution(null, "scheduled", "running", true,
            null, null, null, null, null)
        val retryAt = nonPollableRetryAt(scheduled, now)
        assertEquals(now + 5 * 60 * 1000L, retryAt)
        val active = FinanceHealthUiState(runRestorePending = false,
            verificationBusy = true).withNonPollableRun(scheduled, retryAt)
        assertEquals(scheduled, active.verification)
        assertTrue(active.nonPollableRunActive)
        assertFalse(active.verificationBusy)
        assertTrue(active.dashboardOutdated)
        assertEquals(null, active.verificationError)
        repeat(3) {
            assertEquals(VerificationSubmission.NON_POLLABLE_ACTIVE, verificationSubmission(active, now + it))
        }
        val refreshedWhileActive = active.afterNonPollableRefresh(retryAt - 1)
        assertEquals(VerificationSubmission.NON_POLLABLE_ACTIVE,
            verificationSubmission(refreshedWhileActive, retryAt - 1))
        val refreshedLater = active.afterNonPollableRefresh(retryAt)
        assertFalse(refreshedLater.nonPollableRunActive)
        assertEquals(null, refreshedLater.verification)
        assertEquals(VerificationSubmission.START, verificationSubmission(refreshedLater, retryAt))
    }

    @Test fun idlessScheduledRunGuardSurvivesRecreationUntilItsRetryTime() {
        val now = 1_800_000_000_000L
        val retryAt = now + 5 * 60 * 1000L
        val recreated = FinanceHealthUiState().withRestoredRun(null, retryAt, now + 1)
        assertEquals(VerificationSubmission.NON_POLLABLE_ACTIVE,
            verificationSubmission(recreated, now + 1))
        assertEquals(VerificationSubmission.NON_POLLABLE_ACTIVE,
            verificationSubmission(recreated.afterNonPollableRefresh(retryAt - 1), retryAt - 1))
        val reopenedLater = FinanceHealthUiState().withRestoredRun(null, retryAt, retryAt)
        assertEquals(VerificationSubmission.START, verificationSubmission(reopenedLater, retryAt))
        val serverRetryAt = FinanceVerificationExecution(null, "scheduled", "running", true,
            "2030-01-15T00:00:00Z", null, null, null, null)
        assertEquals(java.time.Instant.parse(requireNotNull(serverRetryAt.retryAt)).toEpochMilli(),
            nonPollableRetryAt(serverRetryAt, now))
    }

    @Test fun pendingSignOutCleanupCannotEraseNextAdministratorsRunOrRetryGuard() {
        val userKey = stringPreferencesKey("user_id")
        val runKey = stringPreferencesKey("execution_id")
        val retryKey = longPreferencesKey("non_pollable_retry_at_millis")
        val oldUser = "administrator-a"
        val newUser = "administrator-b"

        val runPreferences = mutablePreferencesOf()
        runPreferences[userKey] = oldUser
        runPreferences[runKey] = "old-run"
        // The next administrator's save completes before the old cleanup transaction.
        runPreferences[userKey] = newUser
        runPreferences[runKey] = "new-run"
        assertFalse(runPreferences.clearFinanceRunForUser(oldUser))
        assertEquals(newUser, runPreferences[userKey])
        assertEquals("new-run", runPreferences[runKey])

        val guardPreferences = mutablePreferencesOf()
        guardPreferences[userKey] = oldUser
        guardPreferences[retryKey] = 100L
        guardPreferences[userKey] = newUser
        guardPreferences[retryKey] = 200L
        assertFalse(guardPreferences.clearFinanceRunForUser(oldUser))
        assertEquals(newUser, guardPreferences[userKey])
        assertEquals(200L, guardPreferences[retryKey] ?: -1L)
        assertTrue(runPreferences.clearFinanceRunForUser(newUser))
        assertEquals(null, runPreferences[runKey])
    }

    @Test fun partialRunAccountDetailsRetainIssuesEvidenceAndActions() {
        val run = com.google.gson.Gson().fromJson(
            """{"execution_id":"12345678-1234-1234-1234-123456789abc","trigger":"manual","status":"partially_completed","reused":false,"results":{"connections":[],"accounts":[{"account_id":"account-1","display_name":"Checking","health":"BLOCKED","verification":{"connection_status":"AUTH_REQUIRED","inventory_status":"UNKNOWN","item_inventory_status":"UNKNOWN","attempted_at":"2026-11-22T00:00:00Z","succeeded_at":null,"method":"accounts_get","outcome":"AUTH_REQUIRED","live_balance_tested":false,"cached_balance_status":"UNKNOWN","collection_readiness":"BLOCKED"},"issues":[{"code":"PLAID_REAUTH_REQUIRED","description":"Bank sign-in is required.","action":"Reauthorize the bank."}],"recommended_action":"Use the authorized operator process."}]}}""",
            FinanceVerificationExecution::class.java
        )
        assertEquals("partially_completed", run.status)
        val account = run.results?.accounts?.single() ?: error("Missing account result")
        val details = verificationAccountDetailLines(account).joinToString("\n")
        assertTrue(details.contains("Health: BLOCKED"))
        assertTrue(details.contains("Connection: AUTH_REQUIRED"))
        assertTrue(details.contains("Cached balance: UNKNOWN"))
        assertTrue(details.contains("PLAID REAUTH REQUIRED: Bank sign-in is required."))
        assertTrue(details.contains("Recommended: Reauthorize the bank."))
        assertTrue(details.contains("Next: Use the authorized operator process."))
        assertTrue(details.contains("Live balance not tested"))
    }

    @Test fun onlyExistingFinanceVerificationRouteCanStartManualCheck() {
        // Suspend Retrofit methods also take the compiler-generated Continuation parameter on the JVM.
        val continuation = kotlin.coroutines.Continuation::class.java
        val method = FinanceService::class.java.getMethod(
            "startVerification", com.google.gson.JsonObject::class.java, continuation)
        assertEquals("/finance/verification/run", method.getAnnotation(POST::class.java).value)
        assertEquals("/finance/preflight", FinanceService::class.java.getMethod("getPreflight", continuation)
            .getAnnotation(GET::class.java).value)
        assertEquals("/finance/monitoring", FinanceService::class.java.getMethod("getMonitoring", continuation)
            .getAnnotation(GET::class.java).value)
        assertEquals("/finance/verification/runs/{run_id}", FinanceService::class.java
            .getMethod("getVerificationRun", String::class.java, continuation).getAnnotation(GET::class.java).value)
    }

    @Test fun verificationSubmissionUsesOnlyEmptyExistingRunContract() = runBlocking {
        var path = ""
        var method = ""
        var body = "not empty"
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            path = request.url.encodedPath
            method = request.method
            val buffer = okio.Buffer()
            request.body?.writeTo(buffer)
            body = buffer.readUtf8()
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(202).message("Accepted")
                .body("""{"success":true,"data":{"execution_id":"12345678-1234-1234-1234-123456789abc","trigger":"manual","status":"pending","reused":false,"summary":{},"results":{"connections":[],"accounts":[]}}}"""
                    .toResponseBody("application/json".toMediaType())).build()
        }.build()
        val service = Retrofit.Builder().baseUrl("https://example.invalid/").client(client)
            .addConverterFactory(GsonConverterFactory.create()).build().create(FinanceService::class.java)
        val run = FinanceHealthRepository(service).startVerification()
        assertEquals("POST", method)
        assertEquals("/finance/verification/run", path)
        assertEquals("{}", body)
        assertEquals("pending", run.status)
        assertFalse(run.isTerminal())
    }

    @Test fun cooldownAndAuthenticationFailuresAreActionable() {
        val cooldown = HttpException(retrofit2.Response.error<Any>(429,
            """{"detail":{"code":"FINANCE_VERIFICATION_COOLDOWN","retry_at":"2026-11-22T12:00:00Z"}}"""
                .toResponseBody("application/json".toMediaType())))
        assertTrue(financeHealthError(cooldown).contains("2026-11-22T12:00:00Z"))
        val unauthorized = HttpException(retrofit2.Response.error<Any>(401,
            "{}".toResponseBody("application/json".toMediaType())))
        assertTrue(financeHealthError(unauthorized).contains("Sign in again"))
        assertTrue(financeHealthError(IOException("offline")).contains("Check your connection"))
    }

    @Test fun financeHealthReminderRoutesOnlyToAdminHealthEntry() {
        assertTrue(NotificationRouting.isFinanceHealthPayload(mapOf(
            "type" to "finance_health_reminder", "destination" to "finance")))
        assertFalse(NotificationRouting.isFinanceHealthPayload(mapOf(
            "type" to "finance_snapshot", "destination" to "finance")))
        assertFalse(NotificationRouting.isFinanceHealthPayload(mapOf(
            "type" to "finance_health_reminder", "destination" to "other")))
        assertEquals("finance/health", Screen.FinanceHealth.route)
        assertEquals("finance/health/abc", Screen.FinanceHealthAccount.routeFor("abc"))
    }
}
