package com.alex.remihub.race

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.alex.remihub.common.RetrofitClient
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException

private enum class CompanionTab { Draft, Field, Available, Saved, Teams }

private suspend fun <T> optionalCompanionRequest(request: suspend () -> T): T? = try {
    request()
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    null
}

@Composable
fun DraftCompanionScreen(onViewStandings: () -> Unit) {
    val context = LocalContext.current
    val repository = remember(context) { SavedDriversRepository(context) }
    val scope = rememberCoroutineScope()
    var pools by remember { mutableStateOf<List<PoolSummary>>(emptyList()) }
    var selectedPool by remember { mutableStateOf<PoolSummary?>(null) }
    var poolMenu by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf(CompanionTab.Draft) }
    var status by remember { mutableStateOf<DraftStatus?>(null) }
    var draftOrder by remember { mutableStateOf<List<DraftSlot>>(emptyList()) }
    var drivers by remember { mutableStateOf<List<Driver>>(emptyList()) }
    var assignments by remember { mutableStateOf<PoolAssignments>(emptyMap()) }
    var picks by remember { mutableStateOf<List<RecentPick>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        try {
            pools = RetrofitClient.poolService.getPools()
            selectedPool = pools.firstOrNull()
        } catch (_: Exception) {
            error = "Failed to load pools."
        }
    }

    LaunchedEffect(selectedPool?.id) {
        val poolId = selectedPool?.id ?: return@LaunchedEffect
        status = null
        draftOrder = emptyList()
        drivers = emptyList()
        assignments = emptyMap()
        picks = emptyList()
        loaded = false
        while (isActive) {
            val nextDrivers = optionalCompanionRequest {
                RetrofitClient.draftService.getStartingGridStatus(poolId)
            }
            if (nextDrivers != null) {
                drivers = nextDrivers
                loaded = true
                error = null
            } else {
                error = "Failed to refresh the driver field."
            }
            val nextStatus = optionalCompanionRequest { RetrofitClient.draftService.getDraftStatus(poolId) }
            val nextDraftOrder = optionalCompanionRequest { RetrofitClient.draftService.getDraftOrder(poolId) }
            val nextAssignments = optionalCompanionRequest { RetrofitClient.draftService.getPoolAssignments(poolId) }
            val complete = nextStatus?.status in setOf("PRE_RACE", "RACE_ACTIVE", "RACE_COMPLETED")
            val nextPicks = optionalCompanionRequest {
                RetrofitClient.draftService.getRecentPicks(poolId, if (complete) 33 else 5)
            }
            status = nextStatus
            draftOrder = nextDraftOrder.orEmpty()
            assignments = nextAssignments.orEmpty()
            picks = orderedRecentPicks(nextStatus, nextPicks.orEmpty())
            delay(3000)
        }
    }

    val pool = selectedPool
    val saved = key(pool?.id) {
        if (pool == null) emptySet() else repository.savedNumbers(pool.id).collectAsState(initial = emptySet()).value
    }
    val available = drivers.filter { it.takenBy.isNullOrBlank() }
    val savedAvailable = savedAvailableDrivers(drivers, saved)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Draft Companion", style = MaterialTheme.typography.headlineSmall)
        Box {
            OutlinedButton(onClick = { poolMenu = true }) { Text(pool?.name ?: "Select pool") }
            DropdownMenu(expanded = poolMenu, onDismissRequest = { poolMenu = false }) {
                pools.forEach { item ->
                    DropdownMenuItem(text = { Text(item.name) }, onClick = {
                        selectedPool = item
                        poolMenu = false
                    })
                }
            }
        }
        if (pools.isEmpty() && error == null) Text("No pools available.")
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (pool != null && !loaded) LinearProgressIndicator(Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            CompanionTab.values().forEach { item ->
                FilterChip(
                    selected = tab == item,
                    onClick = { tab = item },
                    label = { Text(item.name) },
                    modifier = Modifier.padding(end = 8.dp)
                )
            }
        }
        if (pool != null && loaded) when (tab) {
            CompanionTab.Draft -> {
                val complete = status?.status in setOf("PRE_RACE", "RACE_ACTIVE", "RACE_COMPLETED")
                CompanionSection(draftOverviewLabel(status)) {
                    if (complete) {
                        Button(onClick = onViewStandings) { Text("View standings") }
                    } else if (status == null || status?.status == "NOT_INITIALIZED") {
                        Text("Submit the draft order to begin.")
                    } else if (status?.status == "DRAFT_READY") {
                        Text("Waiting for the draft to start.")
                    } else {
                        Text(status?.current_picker?.ifBlank { "Waiting" } ?: "Waiting")
                        Text("Pick #${(status?.total_picks ?: 0) + 1}")
                    }
                }
                if (!complete && status?.status !in listOf(null, "NOT_INITIALIZED", "DRAFT_READY")) CompanionSection("On deck") {
                    status?.on_deck.orEmpty().take(5).forEachIndexed { index, name ->
                        Text("${(status?.total_picks ?: 0) + index + 2} - $name")
                    }
                    if (status?.on_deck.isNullOrEmpty()) Text("No one on deck.")
                }
                CompanionSection(if (complete) "Draft order" else "Last 5 picks") {
                    if (picks.isEmpty()) Text("No picks yet.")
                    picks.forEach { pick ->
                        val start = drivers.firstOrNull { it.number == pick.car_number }?.starting_position
                        Text("Pick ${pick.pick_number}: #${pick.car_number} ${pick.driver_name}", style = MaterialTheme.typography.titleSmall)
                        Text(if (complete) "${pick.participant} · ${start?.let { "Starting P$it" } ?: "Starting position unavailable"}" else pick.participant)
                        Divider()
                    }
                }
            }
            CompanionTab.Field -> {
                if (drivers.isEmpty()) Text("No drivers in the field.")
                drivers.forEach { driver -> CompanionDriverRow(driver, driver.number in saved) {
                    scope.launch { repository.toggle(pool.id, driver.number) }
                } }
            }
            CompanionTab.Available -> {
                if (available.isEmpty()) Text("No available drivers.")
                available.forEach { driver -> CompanionDriverRow(driver, driver.number in saved) {
                    scope.launch { repository.toggle(pool.id, driver.number) }
                } }
            }
            CompanionTab.Saved -> {
                Text("Showing ${savedAvailable.size} available saved drivers.")
                if (savedAvailable.isEmpty()) Text("No saved drivers are currently available.")
                savedAvailable.forEach { driver -> CompanionDriverRow(driver, true) {
                    scope.launch { repository.toggle(pool.id, driver.number) }
                } }
                if (saved.isNotEmpty()) OutlinedButton(onClick = {
                    scope.launch { repository.clear(pool.id) }
                }) { Text("Clear saved") }
            }
            CompanionTab.Teams -> {
                val participants = companionParticipants(status, assignments, draftOrder)
                if (participants.isEmpty()) Text("No teams yet.")
                participants.forEach { participant ->
                    val team = assignments[participant].orEmpty()
                    CompanionSection("$participant (${team.size})") {
                        if (team.isEmpty()) Text("No drivers yet.")
                        team.forEach { driver -> Text("#${driver.number} ${driver.name}") }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompanionSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun CompanionDriverRow(driver: Driver, saved: Boolean, onToggle: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text("P${driver.starting_position} · #${driver.number} ${driver.name}")
                driver.takenBy?.takeIf { it.isNotBlank() }?.let { Text("Picked by $it") }
            }
            TextButton(onClick = onToggle) { Text(if (saved) "Remove" else "Save") }
        }
    }
}
