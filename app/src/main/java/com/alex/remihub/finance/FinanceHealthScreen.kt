package com.alex.remihub.finance

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.gson.JsonObject
import kotlinx.coroutines.delay

private fun healthLabel(value: String?): String = when (value) {
    "READY" -> "Ready by current evidence"
    "HEALTHY" -> "Healthy by available evidence"
    "WARNING" -> "Needs review"
    "BLOCKED" -> "Verified blocker"
    "UNKNOWN", null -> "Evidence unknown"
    else -> value.replace('_', ' ')
}

@Composable
private fun HealthCard(content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() } }
}

@Composable
private fun ErrorLine(message: String?, retry: () -> Unit) {
    if (message != null) {
        Text(message, color = MaterialTheme.colorScheme.error)
        TextButton(onClick = retry) { Text("Retry") }
    }
}

@Composable
fun FinanceHealthScreen(
    userId: String, viewModel: FinanceHealthViewModel,
    onBack: () -> Unit, onAccount: (String) -> Unit
) {
    val state by viewModel.state.collectAsState()
    var filter by remember { mutableStateOf("all") }
    var search by remember { mutableStateOf("") }
    var monitoringExpanded by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(userId) { viewModel.open(userId) }
    LaunchedEffect(userId, state.nonPollableRetryAtMillis, state.nonPollableRunActive) {
        val retryAt = state.nonPollableRetryAtMillis
        if (state.nonPollableRunActive && retryAt != null) {
            delay((retryAt - System.currentTimeMillis()).coerceAtLeast(0L))
            viewModel.reconcileRetryWindow()
        }
    }
    val assessment = state.assessment
    val accounts = visibleHealthAccounts(assessment?.accounts.orEmpty(), filter, search)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            TextButton(onClick = onBack) { Text("Back to Finance") }
            Text("Account Health", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Current account evidence before the next monthly snapshot. Verification does not collect live balances or create a snapshot.")
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { viewModel.refresh(manual = true) }, enabled = !state.refreshing) {
                    Text(if (state.refreshing) "Checking…" else "Run Preflight")
                }
                OutlinedButton(onClick = viewModel::startVerification,
                    enabled = !state.verificationBusy && !state.runRestorePending && !state.nonPollableRunActive) {
                    Text(if (state.runRestorePending) "Restoring run…" else if (state.verificationBusy) "Verifying…"
                        else if (state.nonPollableRunActive) "Scheduled check running"
                        else if (state.savedRunId != null) "Check Run" else "Verify Connections")
                }
            }
            state.runRestoreError?.let { error ->
                Text("Saved verification status unavailable: $error", color = MaterialTheme.colorScheme.error)
                TextButton(onClick = viewModel::retryRunRestoration) { Text("Retry status restoration") }
            }
            if (state.dashboardOutdated) Text("Assessment may predate the latest verification. Refresh after the run completes.",
                color = MaterialTheme.colorScheme.tertiary)
        }
        if (state.loading && assessment == null) item { Text("Checking account evidence…") }
        item { ErrorLine(state.preflightError, { viewModel.refresh() }) }
        if (assessment != null) {
            item {
                HealthCard {
                    Text(healthLabel(assessment.readiness), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(assessment.snapshot.explanation)
                    Text("Snapshot target: ${assessment.snapshot.snapshotMonth} · ${healthLabel(assessment.snapshot.readiness)}")
                    if (!assessment.sufficientEvidence) Text("Current evidence is insufficient to confirm readiness.")
                    Text("Assessed ${assessment.assessedAt} · Snapshot evidence ${assessment.dataAsOf ?: "unavailable"}")
                    state.manualPreflightAt?.let { Text("Last manual preflight: $it") }
                    Text("Included accounts: ${assessment.accounts.count { it.includedInNetWorth && it.health == "HEALTHY" }} healthy · " +
                        "${assessment.accounts.count { it.includedInNetWorth && it.health in listOf("WARNING", "BLOCKED") }} need attention · " +
                        "${assessment.accounts.count { it.includedInNetWorth && it.health == "UNKNOWN" }} unknown")
                    Text("Current snapshot: ${state.snapshot?.let { if (it.status == "success" && it.snapshotMonth.take(7) == assessment.snapshot.snapshotMonth.take(7)) "Complete" else "Not confirmed complete" } ?: "Unavailable"}. Future collection remains unverified.")
                    (assessment.snapshot.blockingConditions + assessment.snapshot.warnings).distinctBy { it.code to it.description }.forEach {
                        Text("${it.code.replace('_', ' ')}: ${it.description}")
                        it.action?.let { action -> Text("Recommended: $action") }
                    }
                }
            }
        }
        item {
            HealthCard {
                Text("Persisted monitoring", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                ErrorLine(state.monitoringError, { viewModel.refresh() })
                val monitoring = state.monitoring
                if (monitoring?.assessedAt == null) Text("Not yet assessed automatically.")
                else {
                    Text("${healthLabel(monitoring.readiness)} · Assessed ${monitoring.assessedAt}")
                    monitoring.previousReadiness?.let { Text("Previous readiness: ${healthLabel(it)}") }
                    Text("${monitoring.outstandingIssues.size} active issue records")
                    visibleMonitoringIssues(monitoring.outstandingIssues, monitoringExpanded).forEach { issue ->
                        Text("${issue.code.replace('_', ' ')} · ${issue.severity}", fontWeight = FontWeight.SemiBold)
                        Text("${issue.sourceType} · ${issue.sourceId} · Seen ${issue.lastSeenAt} · ${issue.occurrence} occurrence(s)")
                    }
                    if (monitoring.outstandingIssues.size > 3) {
                        TextButton(onClick = { monitoringExpanded = !monitoringExpanded }) {
                            Text(if (monitoringExpanded) "Show fewer active issues" else "Show all ${monitoring.outstandingIssues.size} active issues")
                        }
                    }
                    if (monitoring.history.isNotEmpty()) {
                        Text("Recent monitoring activity", fontWeight = FontWeight.SemiBold)
                        monitoring.history.take(12).forEach { event ->
                            Text("${event.eventType.replaceFirstChar { it.uppercase() }} · ${event.targetMonth ?: ""} · ${event.createdAt}")
                        }
                    }
                }
            }
        }
        if (state.verificationBusy || state.nonPollableRunActive || state.verification != null || state.verificationError != null) item {
            HealthCard {
                Text("Connection verification", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (state.nonPollableRunActive) {
                    Text("An existing scheduled verification has no status ID to check. Refresh account health later to see updated evidence and enable another backend-checked attempt after the retry window.")
                    state.nonPollableRetryAtMillis?.let {
                        Text("Retry window opens ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it))}")
                    }
                    state.verificationError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    TextButton(onClick = { viewModel.refresh() }, enabled = !state.refreshing) {
                        Text(if (state.refreshing) "Refreshing health…" else "Refresh account health")
                    }
                } else {
                    ErrorLine(state.verificationError, viewModel::startVerification)
                }
                state.verification?.let { run ->
                    Text("${run.status.replace('_', ' ')}${if (run.reused) " · Existing run" else ""}")
                    run.completedAt?.let { Text("Completed $it") }
                    run.summary?.connectionsChecked?.let { Text("$it connections checked") }
                    run.summary?.connectionsWithProblems?.let { Text("$it connections with problems") }
                    run.summary?.connectionsUncertain?.let { Text("$it connections with incomplete evidence") }
                    run.summary?.includedAccounts?.let { Text("$it included accounts evaluated") }
                    run.summary?.accountsWithActionableIssues?.let { Text("$it accounts with issues or insufficient evidence") }
                    Text(if (run.summary?.liveBalanceTested == true) "Live balance retrieval was tested."
                        else "Live balance collection was not performed; future collection remains unverified.")
                    run.errorCode?.let { Text("Execution error: $it") }
                    run.results?.connections.orEmpty().forEach { connection ->
                        Text("${connection.label}: ${connection.outcome.replace('_', ' ')} · ${connection.explanation}",
                            fontWeight = FontWeight.Medium)
                        Text("Connection ${connection.connectionStatus} · Inventory ${connection.inventoryStatus} · Method ${connection.method}")
                        Text("${connection.includedAccounts} included accounts · ${connection.missingAccounts} missing · ${connection.invalidCachedBalances} invalid cached balances")
                        connection.issueCode?.let { Text("Issue: ${it.replace('_', ' ')}") }
                        connection.recommendedAction?.let { Text("Next: $it") }
                    }
                    run.results?.accounts.orEmpty().forEach { account ->
                        Text("${account.displayName} · verification result", fontWeight = FontWeight.SemiBold)
                        verificationAccountDetailLines(account).forEach { detail -> Text(detail) }
                    }
                }
            }
        }
        item {
            Text("Accounts and valuations", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("Affected included accounts appear first. Excluded records are informational.")
            OutlinedTextField(value = search, onValueChange = { search = it },
                label = { Text("Search account or source") }, modifier = Modifier.fillMaxWidth())
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(listOf("all", "attention", "unknown", "healthy", "plaid", "manual", "vehicle", "valuation")) { option ->
                    FilterChip(selected = filter == option, onClick = { filter = option },
                        label = { Text(option.replaceFirstChar { it.uppercase() }) })
                }
            }
            ErrorLine(state.directoryError, { viewModel.refresh() })
            ErrorLine(state.snapshotError, { viewModel.refresh() })
        }
        if (assessment != null && accounts.isEmpty()) item {
            Text(if (assessment.accounts.isEmpty()) "No accounts have been evaluated." else "No accounts match these filters.")
        }
        items(accounts, key = { "${it.sourceType}:${it.accountId}" }) { account ->
            HealthCard {
                Column(Modifier.fillMaxWidth().clickable { onAccount(account.accountId) }) {
                    Text(account.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("${healthLabel(account.health)} · ${account.sourceType} · ${account.category ?: "Category unavailable"}")
                    Text(if (account.includedInNetWorth) "Included in net worth" else "Excluded · informational")
                    Text("Freshness: ${account.freshness.lowercase()}")
                    account.issues.firstOrNull()?.let { Text(it.description) }
                    Text("Review evidence and actions", color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
fun FinanceHealthAccountScreen(
    accountId: String, viewModel: FinanceHealthViewModel,
    onBack: () -> Unit, onManualAccount: (String) -> Unit, onDirectoryAccount: (String) -> Unit
) {
    val state by viewModel.state.collectAsState()
    val account = state.assessment?.accounts?.firstOrNull { it.accountId == accountId }
    val directory = account?.let { configuredPlaidAccountForHealth(it, state.directory) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { TextButton(onClick = onBack) { Text("Back to Account Health") } }
        if (account == null) item { Text("Account evidence is unavailable. Refresh Account Health.") }
        if (account != null) item {
            HealthCard {
                Text(account.displayName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(healthLabel(account.health))
                Text("${account.sourceType} · ${account.category ?: "Category unavailable"} · ${if (account.includedInNetWorth) "Included" else "Excluded"}")
                Text("Freshness: ${account.freshness}")
                Text("Last monthly collection: ${account.lastMonthlyBalanceCollection ?: "Unavailable"}")
                Text("Last successful evidence: ${account.lastSuccessfulUpdate ?: "Unavailable"}")
                Text(account.explanation)
                account.verification?.let { evidence ->
                    Text("Last verification: ${evidence.attemptedAt ?: "Unavailable"}")
                    Text("Connection: ${evidence.connectionStatus} · Inventory: ${evidence.inventoryStatus}")
                    Text("Item inventory: ${evidence.itemInventoryStatus} · Cached balance: ${evidence.cachedBalanceStatus}")
                    Text("Method: ${evidence.method ?: "Unavailable"} · Outcome: ${evidence.outcome}")
                    Text("Collection readiness: ${evidence.collectionReadiness}")
                    Text(if (evidence.liveBalanceTested) "Live balance tested" else "Live balance not tested")
                }
                if (account.issues.isEmpty()) Text("No reported account issues")
                account.issues.forEach { issue ->
                    Text(issue.code.replace('_', ' '), fontWeight = FontWeight.SemiBold)
                    Text(issue.description)
                    issue.action?.let { Text("Recommended: $it") }
                }
                account.recommendedAction?.let { Text("Next: $it") }
                if (account.sourceType in listOf("manual", "vehicle") && account.issues.any {
                        it.code.startsWith("MANUAL_") || it.code == "VALUATION_FALLBACK_INVALID"
                    } && account.accountId.matches(Regex("[0-9a-fA-F-]{36}"))) {
                    Button(onClick = { onManualAccount(account.accountId) }) { Text("Review manual value") }
                }
                if (directory != null) {
                    Button(onClick = { onDirectoryAccount(account.accountId) }) { Text("Review account metadata") }
                }
                if (account.issues.any { it.code == "PLAID_REAUTH_REQUIRED" }) {
                    Text("Plaid reauthorization requires the existing authorized operator process. Editing metadata does not reconnect a bank.")
                }
            }
        }
    }
}

@Composable
fun FinanceDirectoryAccountScreen(
    accountId: String, viewModel: FinanceHealthViewModel, onBack: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    val account = state.directory.firstOrNull { it.id == accountId }
    var displayName by remember(account?.id) { mutableStateOf(account?.displayName ?: "") }
    var category by remember(account?.id) { mutableStateOf(account?.assetCategory ?: "") }
    var categoryOpen by remember { mutableStateOf(false) }
    var included by remember(account?.id) { mutableStateOf(account?.includeInNetWorth ?: false) }
    var order by remember(account?.id) { mutableStateOf(account?.displayOrder?.toString() ?: "") }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { TextButton(onClick = onBack) { Text("Back to Account Health") } }
        if (account == null) item { Text("Configured account unavailable. Refresh Account Health.") }
        if (account != null) item {
            HealthCard {
                Text(account.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("${account.institutionLabel ?: "Institution unavailable"} · ${account.mask?.let { "••••$it" } ?: "No mask"}")
                Text("Account metadata only. Saving does not reconnect Plaid or recalculate the published snapshot.")
                OutlinedTextField(displayName, { displayName = it }, label = { Text("Display name") }, modifier = Modifier.fillMaxWidth())
                Column {
                    OutlinedButton(onClick = { categoryOpen = true }) { Text("Category: $category") }
                    DropdownMenu(expanded = categoryOpen, onDismissRequest = { categoryOpen = false }) {
                        listOf("cash", "brokerage", "retirement", "hsa", "education", "home", "vehicle", "other", "liability")
                            .forEach { option -> DropdownMenuItem(text = { Text(option) }, onClick = {
                                category = option; categoryOpen = false
                            }) }
                    }
                }
                OutlinedTextField(order, { order = it }, label = { Text("Display order") }, modifier = Modifier.fillMaxWidth())
                if (order.isNotBlank() && order.toIntOrNull() == null) Text("Display order must be a whole number.",
                    color = MaterialTheme.colorScheme.error)
                if (account.displayName != null && displayName.isBlank()) Text("Enter a replacement display name; the API cannot clear it.",
                    color = MaterialTheme.colorScheme.error)
                if (account.displayOrder != null && order.isBlank()) Text("Enter a replacement order; the API cannot clear it.",
                    color = MaterialTheme.colorScheme.error)
                FilterChip(selected = included, onClick = { included = !included },
                    label = { Text(if (included) "Included in future snapshots" else "Excluded from future snapshots") })
                state.accountError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (state.accountSaved) Text("Account metadata saved.")
                Button(onClick = {
                    val patch = JsonObject()
                    if (included != account.includeInNetWorth) patch.addProperty("include_in_net_worth", included)
                    if (category.isNotBlank() && category != account.assetCategory) patch.addProperty("asset_category", category)
                    if (displayName.isNotBlank() && displayName != account.displayName) patch.addProperty("display_name", displayName)
                    order.toIntOrNull()?.let { if (it != account.displayOrder) patch.addProperty("display_order", it) }
                    if (patch.size() > 0) viewModel.saveAccount(accountId, patch, onBack)
                }, enabled = !state.accountSaving && (order.isBlank() || order.toIntOrNull() != null) &&
                    !(account.displayName != null && displayName.isBlank()) &&
                    !(account.displayOrder != null && order.isBlank()) &&
                    (displayName != (account.displayName ?: "") || category != account.assetCategory ||
                    included != account.includeInNetWorth || order != (account.displayOrder?.toString() ?: ""))) {
                    Text(if (state.accountSaving) "Saving…" else "Save metadata")
                }
            }
        }
    }
}
