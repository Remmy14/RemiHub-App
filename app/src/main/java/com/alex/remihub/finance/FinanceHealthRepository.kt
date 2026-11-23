package com.alex.remihub.finance

import com.alex.remihub.common.RetrofitClient
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import retrofit2.HttpException
import java.io.IOException

interface FinanceHealthDataSource {
    suspend fun preflight(): FinanceHealthAssessment
    suspend fun monitoring(): FinanceMonitoring
    suspend fun directory(): List<FinanceDirectoryAccount>
    suspend fun snapshot(): FinanceSummary?
    suspend fun startVerification(): FinanceVerificationExecution
    suspend fun verificationRun(id: String): FinanceVerificationExecution
    suspend fun updateAccount(id: String, patch: JsonObject): FinanceDirectoryAccount
}

class FinanceHealthRepository(
    private val service: FinanceService = RetrofitClient.financeService
) : FinanceHealthDataSource {
    override suspend fun preflight() = service.getPreflight().checked("Preflight")
    override suspend fun monitoring() = service.getMonitoring().checked("Monitoring")
    override suspend fun directory() = service.getAccounts().checked("Account directory")
    override suspend fun snapshot(): FinanceSummary? = try {
        service.getSummary()
    } catch (error: HttpException) {
        if (error.code() == 404) null else throw error
    }
    override suspend fun startVerification() = service.startVerification(JsonObject()).checked("Verification")
    override suspend fun verificationRun(id: String) = service.getVerificationRun(id).checked("Verification")
    override suspend fun updateAccount(id: String, patch: JsonObject) =
        service.updateAccount(id, patch).checked("Account update")

    private fun <T> FinanceEnvelope<T>.checked(name: String): T {
        require(success) { "$name response was unsuccessful." }
        return requireNotNull(data) { "$name response was incomplete." }
    }
}

fun financeHealthError(error: Throwable): String {
    if (error is HttpException) {
        if (error.code() == 429) {
            val retryAt = runCatching {
                JsonParser.parseString(error.response()?.errorBody()?.string()).asJsonObject
                    .getAsJsonObject("detail")?.get("retry_at")?.asString
            }.getOrNull()
            return if (retryAt.isNullOrBlank()) "Verification cooldown is active. Try again later."
            else "Verification cooldown is active. Retry after $retryAt."
        }
        return when (error.code()) {
            401 -> "Your session expired. Sign in again."
            403 -> "Administrator access is required."
            404 -> "This verification run or account is unavailable. Refresh and try again."
            else -> "Finance request failed (${error.code()}). Try again."
        }
    }
    return when (error) {
        is IOException -> "Unable to reach RemiHub. Check your connection and try again."
        else -> "Finance response is unavailable. Try again."
    }
}

fun FinanceVerificationExecution.isTerminal(): Boolean =
    status == "completed" || status == "partially_completed" || status == "failed"

/** Presentation of the run's own account evidence, independent of a later preflight refresh. */
fun verificationAccountDetailLines(account: FinanceVerificationAccountResult): List<String> = buildList {
    add("Health: ${account.health}")
    val evidence = account.verification
    if (evidence != null) {
        add("Connection: ${evidence.connectionStatus} · Inventory: ${evidence.inventoryStatus}")
        add("Item inventory: ${evidence.itemInventoryStatus} · Cached balance: ${evidence.cachedBalanceStatus}")
        add("Method: ${evidence.method ?: "Unavailable"} · Outcome: ${evidence.outcome}")
        add("Collection readiness: ${evidence.collectionReadiness}")
        add("Last verification: ${evidence.attemptedAt ?: "Unavailable"}")
        add(if (evidence.liveBalanceTested) "Live balance tested" else "Live balance not tested")
    } else {
        add("Verification evidence unavailable")
    }
    if (account.issues.isNullOrEmpty()) add("No reported account issues")
    account.issues.orEmpty().forEach { issue ->
        add("${issue.code.replace('_', ' ')}: ${issue.description}")
        issue.action?.let { add("Recommended: $it") }
    }
    account.recommendedAction?.let { add("Next: $it") }
}

/** The server owns health; this helper only orders and filters its published classifications. */
fun visibleHealthAccounts(
    accounts: List<FinanceAccountHealth>, filter: String, search: String
): List<FinanceAccountHealth> {
    val order = mapOf("BLOCKED" to 0, "WARNING" to 1, "UNKNOWN" to 2, "HEALTHY" to 3)
    return accounts.filter { account ->
        val matchesFilter = when (filter) {
            "attention" -> account.includedInNetWorth && account.health in setOf("BLOCKED", "WARNING")
            "healthy", "unknown" -> account.health.equals(filter, ignoreCase = true)
            "plaid", "manual", "vehicle", "valuation" -> account.sourceType == filter
            else -> true
        }
        matchesFilter && (search.isBlank() || account.displayName.contains(search, ignoreCase = true) ||
            account.sourceType.contains(search, ignoreCase = true))
    }.sortedWith(compareBy<FinanceAccountHealth> { !it.includedInNetWorth }
        .thenBy { order[it.health] ?: 4 }.thenBy { it.displayName.lowercase() })
}

fun configuredPlaidAccountForHealth(
    account: FinanceAccountHealth, directory: List<FinanceDirectoryAccount>
): FinanceDirectoryAccount? = directory.firstOrNull {
    account.sourceType == "plaid" && it.source == "plaid" && it.id == account.accountId
}

fun visibleMonitoringIssues(issues: List<FinanceMonitorIssue>, expanded: Boolean): List<FinanceMonitorIssue> =
    if (expanded) issues else issues.take(3)
