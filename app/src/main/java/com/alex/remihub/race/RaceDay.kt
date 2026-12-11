@file:Suppress("DEPRECATION")

package com.alex.remihub.race

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Settings
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.input.TextFieldValue
import com.google.accompanist.swiperefresh.SwipeRefresh
import com.google.accompanist.swiperefresh.rememberSwipeRefreshState
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import coil.compose.AsyncImage
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.input.pointer.pointerInput
import com.alex.remihub.common.RetrofitClient
import kotlinx.coroutines.launch

enum class RaceDayTab {
    Race, Setup, DraftSetup, Draft, Companion, History
}

@Composable
fun PoolList(pool: PoolResponse) {
    Column(modifier = Modifier.padding(16.dp)) {
        for ((name, drivers) in pool) {
            Text("$name:", style = MaterialTheme.typography.titleMedium)
            for (driver in drivers) {
                Text("- #${driver.number}: ${driver.name}")
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
fun RaceDayApp() {
    Log.d("RemiHubDraft", "App is running")

    // Initialize system variables
    var currentTab by remember { mutableStateOf(RaceDayTab.Race) }
    var leaderboard by remember { mutableStateOf<List<LeaderboardEntry>>(emptyList()) }
    var lastUpdated by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var poolData by remember { mutableStateOf<PoolResponse?>(null) }
    var poolLoaded by remember { mutableStateOf(false) }

    // Layout screen structure
    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = currentTab == RaceDayTab.Race,
                    onClick = { currentTab = RaceDayTab.Race },
                    icon = { Icon(Icons.Default.DirectionsCar, contentDescription = "Race") },
                    label = { BottomNavLabel("Race") }
                )
                NavigationBarItem(
                    selected = currentTab == RaceDayTab.Setup,
                    onClick = { currentTab = RaceDayTab.Setup },
                    icon = { Icon(Icons.Default.Settings, contentDescription = "Setup") },
                    label = { BottomNavLabel("Setup") }
                )
                NavigationBarItem(
                    selected = currentTab == RaceDayTab.DraftSetup,
                    onClick = { currentTab = RaceDayTab.DraftSetup },
                    icon = { Icon(Icons.Default.Settings, contentDescription = "Draft Setup") },
                    label = { BottomNavLabel("Draft\nSetup") }
                )
                NavigationBarItem(
                    selected = currentTab == RaceDayTab.Draft,
                    onClick = { currentTab = RaceDayTab.Draft },
                    icon = { Icon(Icons.Default.Settings, contentDescription = "Draft") },
                    label = { BottomNavLabel("Draft") }
                )
                NavigationBarItem(
                    selected = currentTab == RaceDayTab.Companion,
                    onClick = { currentTab = RaceDayTab.Companion },
                    icon = { Icon(Icons.Default.DirectionsCar, contentDescription = "Companion") },
                    label = { BottomNavLabel("Guide") }
                )
                NavigationBarItem(
                    selected = currentTab == RaceDayTab.History,
                    onClick = { currentTab = RaceDayTab.History },
                    icon = { Icon(Icons.Default.DirectionsCar, contentDescription = "History") },
                    label = { BottomNavLabel("History") }
                )
            }
        }
    ) { padding ->
        var refreshInterval by remember { mutableStateOf(30) } // Default: 30s

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            when (currentTab) {
                RaceDayTab.Setup -> SetupScreen(
                    selectedInterval = refreshInterval,
                    onIntervalChange = { refreshInterval = it },
                    poolData = poolData,
                )

                RaceDayTab.Race -> RaceScreen(
                    refreshInterval = refreshInterval,
                    leaderboard = leaderboard,
                    errorMessage = errorMessage,
                    lastUpdated = lastUpdated,
                    poolLoaded = poolLoaded,
                    onUpdateLeaderboard = { newBoard, updatedAt ->
                        leaderboard = newBoard
                        lastUpdated = updatedAt
                        errorMessage = null
                    },
                    onError = { msg ->
                        errorMessage = msg
                    }
                )

                RaceDayTab.DraftSetup -> DraftSetupScreen()
                RaceDayTab.Draft -> DraftScreen()
                RaceDayTab.Companion -> DraftCompanionScreen { currentTab = RaceDayTab.Race }
                RaceDayTab.History -> HistoryScreen()
            }
        }
    }
}

@Composable
fun BottomNavLabel(text: String) {
    Text(
        text = text,
        textAlign = TextAlign.Center,
        maxLines = 2,
        minLines = 2,
        style = MaterialTheme.typography.labelSmall,
        modifier = Modifier
            .fillMaxWidth()
            .height(32.dp)
    )
}

@Composable
fun SetupScreen(
    selectedInterval: Int,
    onIntervalChange: (Int) -> Unit,
    poolData: PoolResponse?,
) {
    val refreshOptions = (5..60 step 5).toList()
    var expanded by remember { mutableStateOf(false) }
    var isStartingRace by remember { mutableStateOf(false) }
    var isEndingRace by remember { mutableStateOf(false) }
    var raceStatusMessage by remember { mutableStateOf<String?>(null) }
    var resetMessage by remember { mutableStateOf<String?>(null) }
    var currentPoolId by remember { mutableStateOf<Int?>(null) }
    var currentPoolName by remember { mutableStateOf("") }
    var participantCount by remember { mutableStateOf(10) } // Same as default draftSize

    val buttonWidth = 200.dp

    Column(modifier = Modifier
        .fillMaxSize()
        .padding(16.dp)
        .verticalScroll(rememberScrollState())
    ) {
        Text("Pool Setup", style = MaterialTheme.typography.titleLarge)
        Spacer(modifier = Modifier.height(24.dp))

        // Start Race Button
        Button(
            onClick = {
                isStartingRace = true
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        RetrofitClient.draftService.startRace()
                        withContext(Dispatchers.Main) {
                            raceStatusMessage = "✅ Race tracking started!"
                        }
                    } catch (e: Exception) {
                        withContext(Dispatchers.Main) {
                            raceStatusMessage = "❌ ${raceAdminErrorMessage("start race tracking", e)}"
                        }
                    } finally {
                        withContext(Dispatchers.Main) {
                            isStartingRace = false
                        }
                    }
                }
            },
            modifier = Modifier.width(buttonWidth),
            enabled = !isStartingRace
        ) {
            Text(if (isStartingRace) "Starting..." else "Start Race Tracking")
        }

        Spacer(modifier = Modifier.height(12.dp))

        // End Race Button
        Button(
            onClick = {
                isEndingRace = true
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        RetrofitClient.draftService.endRace()
                        withContext(Dispatchers.Main) {
                            raceStatusMessage = "\uD83C\uDFC1 Race tracking Completed!"
                        }
                    } catch (e: Exception) {
                        withContext(Dispatchers.Main) {
                            raceStatusMessage = "❌ ${raceAdminErrorMessage("complete race tracking", e)}"
                        }
                    } finally {
                        withContext(Dispatchers.Main) {
                            isEndingRace = false
                        }
                    }
                }
            },
            modifier = Modifier.width(buttonWidth),
            enabled = !isStartingRace
        ) {
            Text(if (isStartingRace) "Ending race..." else "End Race Tracking")
        }

        Spacer(modifier = Modifier.height(12.dp))

        raceStatusMessage?.let {
            Text(it, color = if (it.startsWith("✅")) Color(0xFF2E7D32) else Color.Red)
        }

        Spacer(modifier = Modifier.height(24.dp))

        // DRAFT SIZE SETTING
        Text("Draft Settings", style = MaterialTheme.typography.titleLarge)
        Spacer(modifier = Modifier.height(16.dp))

        CreatePoolSection(
            selectedPoolId = currentPoolId,
            onPoolSelected = { id, name, count ->
                currentPoolId = id
                currentPoolName = name
                participantCount = count
                // poolLoaded = false
                // Trigger any downstream effects like fetching draft status, etc.
            }
        )

        Spacer(modifier = Modifier.height(32.dp))

        // Refresh Interval Section
        Text("Refresh Interval", style = MaterialTheme.typography.bodyLarge)
        Spacer(modifier = Modifier.height(8.dp))

        Box(modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("$selectedInterval seconds")
            }

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                refreshOptions.forEach { option ->
                    DropdownMenuItem(
                        text = { Text("$option seconds") },
                        onClick = {
                            onIntervalChange(option)
                            expanded = false
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(32.dp))

        // Button - Reset Draft to Square One
        Text("⚠️ Dangerous Actions", fontWeight = FontWeight.Bold, color = Color.Red)

        HoldToResetButton(
            onResetConfirmed = {
                RetrofitClient.draftService.resetStatus()
            }
        )

        resetMessage?.let {
            Text(
                text = it,
                color = if (it.startsWith("✅")) Color(0xFF2E7D32) else Color.Red,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        Spacer(modifier = Modifier.height(32.dp))

        // Show Pool Data if available
        if (poolData != null) {
            poolData.forEach { (name, drivers) ->
                OutlinedCard(  // ✅ outlined to look different
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        drivers.forEach { driver ->
                            Text(
                                text = "• #${driver.number} ${driver.name}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CreatePoolSection(
    selectedPoolId: Int?,
    onPoolSelected: (Int, String, Int) -> Unit
) {
    var poolName by remember { mutableStateOf("") }
    var participantCount by remember { mutableStateOf(10) }
    var isCreating by remember { mutableStateOf(false) }
    var availablePools by remember { mutableStateOf(listOf<PoolSummary>()) }
    var createPoolMessage by remember { mutableStateOf<String?>(null) }

    val coroutineScope = rememberCoroutineScope()

    // Load pools on first render
    LaunchedEffect(Unit) {
        try {
            availablePools = RetrofitClient.poolService.getPools()
        } catch (e: Exception) {
            Log.e("CreatePool", "Error fetching pools", e)
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text("Create a New Pool", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = poolName,
            onValueChange = { poolName = it },
            label = { Text("Pool Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text("Number of Participants: $participantCount")
        Slider(
            value = participantCount.toFloat(),
            onValueChange = { participantCount = it.toInt().coerceIn(1, 33) },
            valueRange = 1f..33f,
            steps = 31,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = {
                isCreating = true
                createPoolMessage = null
                coroutineScope.launch {
                    try {
                        val response = RetrofitClient.poolService.createPool(
                            CreatePoolRequest(poolName, participantCount)
                        )
                        if (response.success) {
                            poolName = ""
                            participantCount = 10

                            // Refresh pool list
                            availablePools = RetrofitClient.poolService.getPools()

                            // Auto-select new pool
                            onPoolSelected(response.id, response.name, participantCount)
                            createPoolMessage = "Pool created successfully."
                        }
                    } catch (e: Exception) {
                        Log.e("CreatePool", "Failed to create pool", e)
                        createPoolMessage = raceAdminErrorMessage("create a pool", e)
                    } finally {
                        isCreating = false
                    }
                }
            },
            enabled = !isCreating && poolName.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (isCreating) "Creating..." else "Create Pool")
        }

        createPoolMessage?.let {
            Text(
                text = it,
                color = if (it.startsWith("Pool created")) Color(0xFF2E7D32) else Color.Red,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
        Divider()
        Spacer(modifier = Modifier.height(16.dp))

        Text("Available Pools", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))

        availablePools.forEach { pool ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clickable {
                        onPoolSelected(pool.id, pool.name, participantCount)
                    },
                elevation = CardDefaults.cardElevation(4.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (pool.id == selectedPoolId)
                        MaterialTheme.colorScheme.primaryContainer
                    else
                        MaterialTheme.colorScheme.surface
                )
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(pool.name, style = MaterialTheme.typography.titleMedium)
                    Text("Pool ID: ${pool.id}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}


@Composable
fun HoldToResetButton(
    onResetConfirmed: suspend () -> Unit,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    var heldDuration by remember { mutableStateOf(0L) }
    var isHolding by remember { mutableStateOf(false) }
    var resetMessage by remember { mutableStateOf<String?>(null) }

    val holdTarget = 5000L

    Box(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        isHolding = true
                        heldDuration = 0L
                        val start = System.currentTimeMillis()

                        // Countdown updater
                        while (isHolding && heldDuration < holdTarget) {
                            heldDuration = System.currentTimeMillis() - start
                            delay(100)
                        }

                        tryAwaitRelease()
                        isHolding = false

                        if (heldDuration >= holdTarget) {
                            coroutineScope.launch {
                                try {
                                    onResetConfirmed()
                                    resetMessage = "✅ Draft reset successfully"
                                } catch (e: Exception) {
                                    resetMessage = "❌ ${raceAdminErrorMessage("reset the draft", e)}"
                                }
                            }
                        } else {
                            resetMessage = "ℹ️ Hold for 5 seconds to reset"
                        }
                    },
                    onTap = { /* ignore taps */ }
                )
            }
    ) {
        val secondsLeft = ((holdTarget - heldDuration) / 1000).coerceAtLeast(0)

        Surface(
            color = if (isHolding) Color(0xFFB71C1C) else Color.Red,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isHolding) "Hold to Reset... $secondsLeft" else "Hold to Reset Draft",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
    }

    resetMessage?.let {
        Text(
            text = it,
            color = when {
                it.startsWith("✅") -> Color(0xFF2E7D32)
                it.startsWith("❌") -> Color.Red
                else -> Color.Gray
            },
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}


fun formatTimestamp(timestamp: String): String {
    return try {
        val zonedDateTime = ZonedDateTime.parse(timestamp)
        val formatter = DateTimeFormatter.ofPattern("h:mm:ss a")
        "Last Updated: ${zonedDateTime.format(formatter)}"
    } catch (e: Exception) {
        "Last Updated: (Invalid time)"
    }
}


@Composable
fun RaceScreen(
    refreshInterval: Int,
    leaderboard: List<LeaderboardEntry>,
    lastUpdated: String?,
    errorMessage: String?,
    poolLoaded: Boolean,
    onUpdateLeaderboard: (List<LeaderboardEntry>, String?) -> Unit,
    onError: (String) -> Unit
) {
    var raceStatus by remember { mutableStateOf<String?>(null) }

    fun fetchAndUpdate(
        onSuccess: (List<LeaderboardEntry>, String?) -> Unit,
        onError: (String) -> Unit,
        poolId: Int
    ) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val result = RetrofitClient.leaderboardService.getLeaderboard(poolId)
                val standings = result.standings ?: emptyList()

                withContext(Dispatchers.Main) {
                    raceStatus = result.race_status
                    if (standings.isEmpty()) {
                        if (poolLoaded) {
                            onError("Pool loaded! Waiting for race start...")
                        } else {
                            onError("Driver Pool not yet loaded")
                        }
                    } else {
                        onError("")  // Clear any previous error
                        onSuccess(standings, result.updatedAt)
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onError("Error fetching leaderboard")
                }
            }
        }
    }

    // UI Level variables
    var isRefreshing by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    var poolList by remember { mutableStateOf<List<PoolSummary>>(emptyList()) }
    var selectedPool by remember { mutableStateOf<PoolSummary?>(null) }
    var dropdownExpanded by remember { mutableStateOf(false) }
    val myName = "Alex"
    val myDriverIsLeading = leaderboard.any { entry ->
        entry.name == myName && entry.drivers.any { driver -> driver.position == 1 }
    }

    // Load pools on initialization
    LaunchedEffect(Unit) {
        try {
            val pools = RetrofitClient.poolService.getPools()
            poolList = pools
            selectedPool = pools.firstOrNull()
        } catch (e: Exception) {
            onError("Failed to load pools")
        }
    }

    // If there's no leaderboard yet, fetch immediately
    LaunchedEffect(Unit) {
        if (leaderboard.isEmpty()) {
            // Initialize our loading state
            isRefreshing = true
            try {
                selectedPool?.let { pool ->
                    val result = RetrofitClient.leaderboardService.getLeaderboard(pool.id)
                    raceStatus = result.race_status
                    onUpdateLeaderboard(result.standings ?: emptyList(), result.updatedAt)
                }
            } catch (e: Exception) {
                Log.e("API", "Error fetching leaderboard", e)
                onError("Error fetching leaderboard")
            } finally {
                isRefreshing = false // ✅ Stop loading
            }
        }
    }

    // ✅ Periodic auto-refresh
    LaunchedEffect(refreshInterval, selectedPool) {
        val pool = selectedPool ?: return@LaunchedEffect

        while (true) {
            delay(refreshInterval * 1000L)
            fetchAndUpdate(
                onSuccess = onUpdateLeaderboard,
                onError = onError,
                poolId = pool.id
            )
        }
    }

    LaunchedEffect(errorMessage) {
        if (!errorMessage.isNullOrEmpty()) {
            snackbarHostState.showSnackbar(errorMessage)
        }
    }

    // Update the standings when I change the current pool
    LaunchedEffect(selectedPool) {
        selectedPool?.let {
            isRefreshing = true
            fetchAndUpdate(
                onSuccess = { newBoard, updatedAt ->
                    onUpdateLeaderboard(newBoard, updatedAt)
                    isRefreshing = false
                },
                onError = { err ->
                    onError(err)
                    isRefreshing = false
                },
                poolId = it.id
            )
        }
    }

    // Silly symbol when my driver is winning
    if (myDriverIsLeading and false) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            tonalElevation = 4.dp,
            shape = RoundedCornerShape(8.dp)
        ) {
            Text(
                text = "Your driver is leading! 🥛🌿",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }

    // ✅ UI Part
    // 3) wrap the entire column in SwipeRefresh
    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { padding ->
        SwipeRefresh(
            state = rememberSwipeRefreshState(isRefreshing),
            onRefresh = {
                if (!isRefreshing) {
                    // when user pulls
                    isRefreshing = true
                    selectedPool?.let {
                        fetchAndUpdate({ newList, ts ->
                            onUpdateLeaderboard(newList, ts)
                            isRefreshing = false
                        }, { err ->
                            onError(err)
                            isRefreshing = false
                        },
                            it.id
                        )
                    }
                }
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    //.padding(16.dp)
                    .padding(padding)  // ✅ apply Scaffold padding
                    .verticalScroll(rememberScrollState())
            ) {

                // Pool Selector button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(onClick = { dropdownExpanded = true }) {
                        Text(selectedPool?.name ?: "Select Pool")
                    }
                    DropdownMenu(
                        expanded = dropdownExpanded,
                        onDismissRequest = { dropdownExpanded = false }
                    ) {
                        poolList.forEach { pool ->
                            DropdownMenuItem(
                                text = { Text(pool.name) },
                                onClick = {
                                    selectedPool = pool
                                    raceStatus = null
                                    onUpdateLeaderboard(emptyList(), null)
                                    dropdownExpanded = false
                                }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))

                Text("Indy 500 Pool Standings", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(16.dp))

                // Display the Update Time
                lastUpdated?.let {
                    Text(
                        text = "Last updated: ${formatTimestamp(it)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.Gray
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                // Individual leaderboard cards
                if (raceStatus == "RACE_COMPLETED" && leaderboard.any {
                    averageComparison(raceStatus, it.original_average_position, it.average_position) != null
                }) Text("Average position · Lower is better", style = MaterialTheme.typography.bodySmall)
                leaderboard.forEachIndexed { index, entry ->
                    val ownsRaceLeader = entry.drivers.any { it.position == 1 }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                            elevation = CardDefaults.cardElevation(4.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (ownsRaceLeader) Color(0xFFFFF9C4) else MaterialTheme.colorScheme.surface
                            ),
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            // Top Row: Name + Avg Position Pill
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                // Show the entrant name
                                Text(
                                    text = "${index + 1} - ${entry.name}",
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.weight(1f)
                                )

                                // Do we have the race leader?!
                                if (ownsRaceLeader) {
                                    Text(
                                        text = "🌿", // or 🥛 or 🏆
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }

                                val comparison = averageComparison(raceStatus, entry.original_average_position, entry.average_position)
                                if (comparison == null) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        tonalElevation = 2.dp
                                    ) {
                                        Text("Avg ${entry.average_position}", modifier = Modifier.padding(8.dp))
                                    }
                                }
                            }

                            averageComparison(raceStatus, entry.original_average_position, entry.average_position)?.let { comparison ->
                                Text("Draft avg ${comparison.draft} → Final avg ${comparison.final}")
                                Text(if (comparison.direction == "equal") "No change" else
                                    "${if (comparison.direction == "better") "↑" else "↓"} ${comparison.change} ${comparison.direction}")
                            }

                            entry.drivers.forEach { driver ->
                                val isRaceLeader = driver.position == 1
                                Text(
                                    text = "${if (isRaceLeader) "🥛" else "•"} ${driver.position} - #${driver.number} ${driver.name}" +
                                        (positionMovement(driver.starting_position, driver.position)?.let { " ($it)" } ?: ""),
                                    style = if (isRaceLeader) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
                                    color = if (isRaceLeader) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(start = if (isRaceLeader) 0.dp else 8.dp)
                                )                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DraftSetupScreen() {
    var poolList by remember { mutableStateOf<List<PoolSummary>>(emptyList()) }
    var selectedPool by remember { mutableStateOf<PoolSummary?>(null) }
    var draftOrder by remember { mutableStateOf(MutableList(10) { "" }) }
    var hasLoadedInitialData by remember { mutableStateOf(false) }
    var nameInput by remember { mutableStateOf(TextFieldValue("")) }
    var positionInput by remember { mutableStateOf(TextFieldValue("1")) }
    var isSubmitting by remember { mutableStateOf(false) }
    var submitMessage by remember { mutableStateOf<String?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Load pool list on first render
    LaunchedEffect(Unit) {
        try {
            poolList = RetrofitClient.poolService.getPools()
            selectedPool = poolList.firstOrNull()
        } catch (e: Exception) {
            Log.e("RemiHubDraft", "Error loading pool list", e)
        }
    }

    // Load draft order when pool changes
    LaunchedEffect(selectedPool) {
        selectedPool?.let { pool ->
            try {
                Log.d("RemiHubDraft", "Draft Order Fetching")
                val response = RetrofitClient.draftService.getDraftOrder(pool.id)
                Log.d("RemiHubDraft", "Received: $response")
                val count = pool.participantCount
                Log.d("RemiHubDraft", "Got Participant Count: $count")
                val initialOrder = MutableList(count) { "" }
                Log.d("RemiHubDraft", "Initialized Order")


                response.forEach { slot ->
                    val pos = slot.position
                    if (pos in 1..count) {
                        initialOrder[pos - 1] = slot.name
                    }
                }

                draftOrder = initialOrder
            } catch (e: Exception) {
                Log.d("RemiHubDraft", "Error in getting Draft Order: $e")
                val count = selectedPool?.participantCount ?: 10
                draftOrder = MutableList(count) { "" }
            }
        }
    }

    // Error snackbar
    LaunchedEffect(errorMessage) {
        errorMessage?.let {
            snackbarHostState.showSnackbar(it)
            errorMessage = null
        }
    }

    val assignPick: () -> Unit = {
        val name = nameInput.text.trim()
        val pos = positionInput.text.trim().toIntOrNull()

        when {
            name.isEmpty() -> errorMessage = "Name is required."
            pos == null || pos !in 1..draftOrder.size -> errorMessage = "Pick must be 1–${draftOrder.size}."
            draftOrder.contains(name) -> errorMessage = "Already assigned."
            else -> {
                draftOrder = draftOrder.toMutableList().apply {
                    this[pos - 1] = name
                }

                nameInput = TextFieldValue("")
                positionInput = TextFieldValue("1")
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { padding ->

        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text("Draft Setup", style = MaterialTheme.typography.headlineMedium)
            }

            item {
                Text("Select Pool", style = MaterialTheme.typography.titleMedium)
                var dropdownExpanded by remember { mutableStateOf(false) }

                OutlinedButton(onClick = { dropdownExpanded = true }) {
                    Text(selectedPool?.name ?: "Select a pool")
                }

                DropdownMenu(
                    expanded = dropdownExpanded,
                    onDismissRequest = { dropdownExpanded = false }
                ) {
                    poolList.forEach { pool ->
                        DropdownMenuItem(
                            text = { Text(pool.name) },
                            onClick = {
                                selectedPool = pool
                                dropdownExpanded = false
                            }
                        )
                    }
                }
            }

            // Input fields
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    var positionDropdownExpanded by remember { mutableStateOf(false) }
                    val positionOptions = (1..draftOrder.size).toList()
                    val selectedPos = positionInput.text.toIntOrNull() ?: 1

                    Box(
                        modifier = Modifier
                            .width(110.dp)
                            .wrapContentHeight()
                    ) {
                        OutlinedTextField(
                            value = TextFieldValue(selectedPos.toString()),
                            onValueChange = {},
                            label = { Text("Position") },
                            readOnly = true,
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.ArrowDropDown,
                                    contentDescription = "Dropdown icon"
                                )
                            },
                            modifier = Modifier
                                .height(56.dp)
                                .fillMaxWidth()
                        )

                        Spacer(
                            modifier = Modifier
                                .matchParentSize()
                                .clickable { positionDropdownExpanded = true }
                        )

                        DropdownMenu(
                            expanded = positionDropdownExpanded,
                            onDismissRequest = { positionDropdownExpanded = false }
                        ) {
                            positionOptions.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.toString()) },
                                    onClick = {
                                        positionInput = TextFieldValue(option.toString())
                                        positionDropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Participant Name") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp),
                        keyboardOptions = KeyboardOptions.Default.copy(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { assignPick() })
                    )
                }
            }

            item {
                Button(onClick = assignPick) {
                    Text("Assign Pick")
                }
            }

            item {
                Text("Draft Order:", style = MaterialTheme.typography.titleMedium)
            }

            itemsIndexed(draftOrder) { index, name ->
                Text("${index + 1}. ${if (name.isNotBlank()) name else ""}")
            }

            // Submit button
            item {
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        isSubmitting = true
                        submitMessage = null
                        CoroutineScope(Dispatchers.IO).launch {
                            try {
                                val payload = draftOrder.mapIndexedNotNull { index, name ->
                                    if (name.isNotBlank()) DraftSlot(name = name, position = index + 1)
                                    else null
                                }
                                selectedPool?.let {
                                    RetrofitClient.draftService.submitDraftOrder(it.id, payload)
                                }
                                withContext(Dispatchers.Main) {
                                    snackbarHostState.showSnackbar("Draft order submitted successfully.")
                                }
                            } catch (e: Exception) {
                                withContext(Dispatchers.Main) {
                                    snackbarHostState.showSnackbar(
                                        raceAdminErrorMessage("submit the draft order", e)
                                    )
                                }
                            } finally {
                                isSubmitting = false
                            }
                        }
                    },
                    enabled = draftOrder.any { it.isNotBlank() } && !isSubmitting,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Submit Draft Order")
                }
            }

            item {
                submitMessage?.let {
                    Text(it, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun DraftScreen() {
    var drivers by remember { mutableStateOf<List<Driver>>(emptyList()) }
    var draftStatus by remember { mutableStateOf<DraftStatus?>(null) }
    var selectedDriver by remember { mutableStateOf<Driver?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    val snackbarHostState = remember { SnackbarHostState() }
    var timeRemaining by remember { mutableStateOf(60) }
    var flashRed by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var isStartingDraft by remember { mutableStateOf(false) }
    var displayedPicker by remember { mutableStateOf(draftStatus?.current_picker) }
    var animateOut by remember { mutableStateOf(false) }
    var poolList by remember { mutableStateOf<List<PoolSummary>>(emptyList()) }
    var selectedPool by remember { mutableStateOf<PoolSummary?>(null) }
    var dropdownExpanded by remember { mutableStateOf(false) }


    // Fetch drivers and draft status when screen is launched
    LaunchedEffect(selectedPool) {
        selectedPool?.let { pool ->
            isLoading = true
            try {
                drivers = RetrofitClient.draftService.getStartingGridStatus(pool.id)
                draftStatus = RetrofitClient.draftService.getDraftStatus(pool.id)
            } catch (e: Exception) {
                println("Error loading draft data: ${e.localizedMessage}")
            } finally {
                isLoading = false
            }
        }
    }

    // Pre populate the pools so that we have something to show
    LaunchedEffect(Unit) {
        try {
            val pools = RetrofitClient.poolService.getPools()
            poolList = pools
            selectedPool = pools.firstOrNull()
        } catch (e: Exception) {
            println("Failed to load pools: ${e.localizedMessage}")
        }
    }

    // Only show the draft completed snackbar if the draft is actually completed....
    LaunchedEffect(draftStatus?.current_picker) {
        val status = draftStatus?.status
        if (status in listOf("PRE_RACE", "RACE_ACTIVE", "RACE_COMPLETED")) {
            snackbarHostState.showSnackbar("Draft completed!")
        }
    }

    // Handle the clock winding down
    LaunchedEffect(draftStatus) {
        if (draftStatus?.current_picker.isNullOrBlank()) {
            timeRemaining = 0
            flashRed = false
            return@LaunchedEffect
        }

        timeRemaining = 60
        flashRed = false

        while (timeRemaining > 0) {
            delay(1000L)
            timeRemaining -= 1
        }

        while (true) {
            flashRed = !flashRed
            delay(500L)
        }
    }

    // On the Clock Transition effect
    LaunchedEffect(draftStatus?.current_picker) {
        if (draftStatus?.current_picker != displayedPicker) {
            animateOut = true
            delay(300) // 👈 how long to wait after slide-out
            displayedPicker = draftStatus?.current_picker
            animateOut = false
        }
    }

    // Beginning of screen layout
    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { paddingValues ->
        Column(
            modifier = Modifier.padding(paddingValues)
        ) {
            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (draftStatus == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Failed to load draft status")
                }
            } else {


                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                ) {

                    // Left column
                    Column(
                        modifier = Modifier
                            .padding(bottom = 16.dp)
                            .fillMaxWidth(.2f)
                    ) {
                        Row {
                            // Selected Pool button
                            OutlinedButton(onClick = { dropdownExpanded = true }) {
                                Text(selectedPool?.name ?: "Select a pool")
                            }

                            DropdownMenu(
                                expanded = dropdownExpanded,
                                onDismissRequest = { dropdownExpanded = false }
                            ) {
                                poolList.forEach { pool ->
                                    DropdownMenuItem(
                                        text = { Text(pool.name) },
                                        onClick = {
                                            selectedPool = pool
                                            dropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        // Countdown Timer
                        Box(
                            modifier = Modifier
                                .padding(top = 8.dp)
                                .border(2.dp, Color.Gray, shape = RoundedCornerShape(8.dp))
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                .align(Alignment.Start)
                        ) {
                            Text(
                                text = String.format(":%02d", timeRemaining),
                                style = MaterialTheme.typography.headlineSmall,
                                color = when {
                                    timeRemaining > 10 -> Color.Black
                                    timeRemaining > 0 -> Color.Red
                                    else -> if (flashRed) Color.Red else Color.Black
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(24.dp))

                        // "On the Clock"
                        Text(
                            text = "On The Clock",
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))

                        val pickNum = draftStatus?.total_picks?.plus(1) ?: 1
                        // On The Clock Card (Now in a function)
                        AnimatedCurrentPickerCard(draftStatus?.current_picker, pickNum)

                        Spacer(modifier = Modifier.height(14.dp))

                        // On Deck list
                        AnimatedOnDeckList(onDeck = draftStatus?.on_deck ?: emptyList(), pickNum)

                        // START DRAFT BUTTON
                        if (draftStatus != null) {
                            val currentStatus = draftStatus?.status
                            when (currentStatus) {
                                "NOT_INITIALIZED" -> {
                                    Button(
                                        onClick = { /* no-op */ },
                                        enabled = false,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color.LightGray,
                                            contentColor = Color.DarkGray
                                        )
                                    ) {
                                        Text("Start Draft (Not Ready)")
                                    }
                                }

                                "DRAFT_READY" -> {
                                    if (!isStartingDraft) {
                                        Button(
                                            onClick = {
                                                isStartingDraft = true
                                                CoroutineScope(Dispatchers.IO).launch {
                                                    try {
                                                        selectedPool?.let { pool ->
                                                            RetrofitClient.draftService.startDraftNow(
                                                                pool.id
                                                            )
                                                            val updatedStatus =
                                                                RetrofitClient.draftService.getDraftStatus(
                                                                    pool.id
                                                                )

                                                            withContext(Dispatchers.Main) {
                                                                draftStatus = updatedStatus
                                                                snackbarHostState.showSnackbar("Draft started!")
                                                            }
                                                        }
                                                    } catch (e: Exception) {
                                                        withContext(Dispatchers.Main) {
                                                            snackbarHostState.showSnackbar(
                                                                raceAdminErrorMessage("start the draft", e)
                                                            )
                                                            isStartingDraft = false
                                                        }
                                                    }
                                                }
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 12.dp)
                                        ) {
                                            Text("Start Draft")
                                        }
                                    } else {
                                        Button(
                                            onClick = { /* no-op */ },
                                            enabled = false,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 12.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color.LightGray,
                                                contentColor = Color.DarkGray
                                            )
                                        ) {
                                            Text("Starting draft...")
                                        }
                                    }
                                }
                            }
                        }


                    }

                    Spacer(modifier = Modifier.width(16.dp))

                    // Right column: Grid of driver cards
                    Column(modifier = Modifier.weight(3f)) {
                        val rows = drivers.chunked(3)

                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            // Top header: Inside / Middle / Outside
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Spacer(modifier = Modifier.width(40.dp)) // For row label space
                                    Text(
                                        "Inside",
                                        modifier = Modifier.weight(1f),
                                        textAlign = TextAlign.Center,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                    Text(
                                        "Middle",
                                        modifier = Modifier.weight(1f),
                                        textAlign = TextAlign.Center,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                    Text(
                                        "Outside",
                                        modifier = Modifier.weight(1f),
                                        textAlign = TextAlign.Center,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                            }

                            // Begin the individual rows
                            items(rows.size) { index ->
                                val row = rows[index]
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    // Row number label
                                    Box(
                                        modifier = Modifier
                                            .width(70.dp)
                                            .height(110.dp)
                                            .padding(end = 8.dp),
                                        contentAlignment = Alignment.CenterEnd
                                    ) {
                                        Text(
                                            text = "Row ${index + 1}",
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.End
                                        )
                                    }

                                    // Driver Card Rows
                                    row.forEach { driver ->
                                        val isTaken = driver.takenBy != null
                                        val isSelected = driver == selectedDriver


                                        // Driver Cards
                                        Card(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(horizontal = 4.dp)
                                                .height(130.dp) // 👈 Adjust as needed
                                                .clickable(enabled = !isTaken) {
                                                    selectedDriver = driver
                                                },
                                            colors = CardDefaults.cardColors(
                                                containerColor = if (isSelected)
                                                    MaterialTheme.colorScheme.secondaryContainer
                                                else
                                                    MaterialTheme.colorScheme.surface
                                            )
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .padding(8.dp)
                                                    .fillMaxWidth(),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                val colorMatrix = ColorMatrix().apply {
                                                    setToSaturation(0f)
                                                }
                                                val greyscaleFilter =
                                                    ColorFilter.colorMatrix(colorMatrix)

                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(120.dp) // match image height
                                                ) {
                                                    AsyncImage(
                                                        model = RetrofitClient.BASE_URL + driver.car_image_url, // example: /static/car_images/06.png
                                                        contentDescription = "Car for ${driver.name}",
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(120.dp)
                                                            .alpha(if (isTaken) 0.4f else 1f),
                                                        colorFilter = if (isTaken) ColorFilter.colorMatrix(
                                                            ColorMatrix().apply { setToSaturation(0f) }) else null
                                                    )

                                                    if (isTaken) {
                                                        Text(
                                                            text = "${driver.takenBy}",
                                                            color = Color.Red,
                                                            fontSize = 20.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            modifier = Modifier
                                                                .align(Alignment.Center)
                                                                .background(
                                                                    Color.White.copy(alpha = 0.7f),
                                                                    RoundedCornerShape(4.dp)
                                                                )
                                                                .padding(
                                                                    horizontal = 6.dp,
                                                                    vertical = 2.dp
                                                                )
                                                        )
                                                    }
                                                }
                                                // Spacer(modifier = Modifier.height(12.dp))
                                            }
                                        }
                                    }

                                    // Fill empty slots if row has < 3 drivers
                                    repeat(3 - row.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }

                        // Submit pick button at bottom
                        if (!draftStatus?.current_picker.isNullOrBlank() && selectedDriver != null) {
                            Button(
                                onClick = {
                                    selectedDriver?.let { driver ->
                                        isSubmitting = true
                                        CoroutineScope(Dispatchers.IO).launch {
                                            try {
                                                // Submit the pick
                                                selectedPool?.let {
                                                    RetrofitClient.draftService.submitPick(
                                                        poolId = it.id,
                                                        pick = driver.number,
                                                    )
                                                }

                                                // Reload updated driver grid and draft status
                                                selectedPool?.let { pool ->
                                                    val updatedGrid =
                                                        RetrofitClient.draftService.getStartingGridStatus(
                                                            pool.id
                                                        )
                                                    val updatedStatus =
                                                        RetrofitClient.draftService.getDraftStatus(
                                                            pool.id
                                                        )

                                                    withContext(Dispatchers.Main) {
                                                        drivers = updatedGrid
                                                        draftStatus = updatedStatus
                                                        selectedDriver = null
                                                        isSubmitting = false
                                                    }
                                                }
                                            } catch (e: Exception) {
                                                withContext(Dispatchers.Main) {
                                                    snackbarHostState.showSnackbar(
                                                        raceAdminErrorMessage("submit the pick", e)
                                                    )
                                                    isSubmitting = false
                                                }
                                            }
                                        }
                                    }
                                },
                                enabled = !isSubmitting,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isSubmitting) Color.LightGray else MaterialTheme.colorScheme.primary,
                                    contentColor = if (isSubmitting) Color.DarkGray else MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp)
                            ) {
                                Text(
                                    if (isSubmitting) "Submitting selection..."
                                    else "Submit Pick for #${selectedDriver?.number} ${selectedDriver?.name}"
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// Animated "On the Clock" movement
@OptIn(ExperimentalAnimationApi::class)
@Composable
fun AnimatedCurrentPickerCard(currentPicker: String?, pickNum: Int) {
    AnimatedContent(
        targetState = currentPicker,
        transitionSpec = {
            (slideInVertically(
                initialOffsetY = { it }, // 👈 slide in from bottom
                animationSpec = tween(600)
            ) with slideOutHorizontally(
                targetOffsetX = { -it }, // 👈 slide out to left
                animationSpec = tween(600)
            )).using(
                SizeTransform(clip = false) // prevent clipping on size change
            )
        },
        label = "CurrentPickerAnimation"
    ) { picker ->
        picker?.let {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 12.dp, bottom = 6.dp)
            ) {
                Text(
                    text = "${pickNum}: ",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Card(
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        //text = "${pickNum}: ${it}",
                        text = it,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}


// Animated "On Deck" movement
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AnimatedOnDeckList(onDeck: List<String>, pickNum: Int) {
    Text(
        text = "On Deck",
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp
    )
    onDeck.forEachIndexed { index, name ->
        val nextPickNumber = pickNum + index + 1
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 12.dp, bottom = 6.dp)
        ) {
            Text(
                text = "$nextPickNumber: ",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))

            Card(
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = name,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    fontSize = 16.sp
                )
            }
        }
    }
}


@Composable
fun HistoryScreen() {
    var archives by remember { mutableStateOf<List<RaceArchiveSummary>>(emptyList()) }
    var selectedYear by remember { mutableStateOf<Int?>(null) }
    var selectedArchive by remember { mutableStateOf<RaceArchiveSummary?>(null) }
    var entries by remember { mutableStateOf<List<RaceArchiveEntry>>(emptyList()) }

    var yearDropdownExpanded by remember { mutableStateOf(false) }
    var poolDropdownExpanded by remember { mutableStateOf(false) }

    var isLoadingArchives by remember { mutableStateOf(false) }
    var isLoadingEntries by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val years = archives
        .map { it.year }
        .distinct()
        .sortedDescending()

    val poolsForSelectedYear = selectedYear?.let { year ->
        archives
            .filter { it.year == year }
            .sortedBy { it.pool_name }
    } ?: emptyList()

    LaunchedEffect(Unit) {
        isLoadingArchives = true
        errorMessage = null

        try {
            Log.d("RaceHistory", "Calling getArchives")
            val response = RetrofitClient.raceArchiveService.getArchives()

            if (response.success) {
                archives = response.archives
                Log.d("RaceHistory", "Loaded ${response.archives.size} archives")
            } else {
                errorMessage = "Failed to load race history."
            }
        } catch (e: Exception) {
            Log.e("RaceHistory", "Error loading race archives", e)
            errorMessage = "Error loading race history: ${e.localizedMessage}"
        } finally {
            isLoadingArchives = false
        }
    }

    LaunchedEffect(selectedArchive?.id) {
        val archive = selectedArchive ?: return@LaunchedEffect

        isLoadingEntries = true
        errorMessage = null
        entries = emptyList()

        try {
            Log.d("RaceHistory", "Calling getArchiveEntries for archive ${archive.id}")
            val response = RetrofitClient.raceArchiveService.getArchiveEntries(archive.id)

            if (response.success) {
                entries = response.entries ?: emptyList()
                Log.d("RaceHistory", "Loaded ${entries.size} archive entries")
            } else {
                errorMessage = response.message ?: "Failed to load archive entries."
            }
        } catch (e: Exception) {
            Log.e("RaceHistory", "Error loading archive entries", e)
            errorMessage = "Error loading archive entries: ${e.localizedMessage}"
        } finally {
            isLoadingEntries = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 16.dp)
    ) {
        Text("Previous Races", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(16.dp))

        if (isLoadingArchives) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(16.dp))
        }

        errorMessage?.let {
            Text(
                text = it,
                color = Color.Red,
                modifier = Modifier.padding(bottom = 12.dp)
            )
        }

        Text("Year", style = MaterialTheme.typography.titleSmall)
        Spacer(modifier = Modifier.height(6.dp))

        Box(modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { yearDropdownExpanded = true },
                enabled = years.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(selectedYear?.toString() ?: "Select Year")
            }

            DropdownMenu(
                expanded = yearDropdownExpanded,
                onDismissRequest = { yearDropdownExpanded = false }
            ) {
                years.forEach { year ->
                    DropdownMenuItem(
                        text = { Text(year.toString()) },
                        onClick = {
                            selectedYear = year
                            selectedArchive = null
                            entries = emptyList()
                            yearDropdownExpanded = false
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text("Pool", style = MaterialTheme.typography.titleSmall)
        Spacer(modifier = Modifier.height(6.dp))

        Box(modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { poolDropdownExpanded = true },
                enabled = selectedYear != null && poolsForSelectedYear.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(selectedArchive?.pool_name ?: "Select Pool")
            }

            DropdownMenu(
                expanded = poolDropdownExpanded,
                onDismissRequest = { poolDropdownExpanded = false }
            ) {
                poolsForSelectedYear.forEach { archive ->
                    DropdownMenuItem(
                        text = { Text(archive.pool_name) },
                        onClick = {
                            selectedArchive = archive
                            poolDropdownExpanded = false
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        when {
            selectedYear == null -> {
                Text(
                    text = "Select a year to see available pools.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.Gray
                )
            }

            poolsForSelectedYear.isEmpty() -> {
                Text(
                    text = "No archived pools found for $selectedYear.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.Gray
                )
            }

            selectedArchive == null -> {
                Text(
                    text = "Select a pool to view archived results.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.Gray
                )
            }

            else -> {
                val archive = selectedArchive!!

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "${archive.year} ${archive.race_name} - ${archive.pool_name}",
                    style = MaterialTheme.typography.titleLarge
                )

                archive.notes?.let {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.Gray
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                if (isLoadingEntries) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(16.dp))
                }

                if (entries.isEmpty() && !isLoadingEntries) {
                    Text(
                        text = "No results found for this archive.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.Gray
                    )
                } else {
                    HistoryResultsList(entries)
                }
            }
        }
    }
}


@Composable
fun HistoryResultsList(entries: List<RaceArchiveEntry>) {
    val participantResults = entries
        .groupBy { it.participant_name }
        .map { (participantName, participantEntries) ->
            val finishedPositions = participantEntries.mapNotNull { it.finishing_position }
            val averageFinish = if (finishedPositions.isNotEmpty()) {
                finishedPositions.average()
            } else {
                null
            }

            Triple(
                participantName,
                averageFinish,
                participantEntries.sortedWith(
                    compareBy<RaceArchiveEntry> { it.finishing_position ?: Int.MAX_VALUE }
                        .thenBy { it.pick_number ?: Int.MAX_VALUE }
                )
            )
        }
        .sortedWith(
            compareBy<Triple<String, Double?, List<RaceArchiveEntry>>> { it.second ?: Double.MAX_VALUE }
                .thenBy { it.first }
        )

    participantResults.forEachIndexed { index, result ->
        val participantName = result.first
        val averageFinish = result.second
        val drivers = result.third
        val ownsRaceWinner = drivers.any { it.finishing_position == 1 }
        val archiveComparison = if (drivers.isNotEmpty() && drivers.all {
            (it.starting_position ?: 0) > 0 && (it.finishing_position ?: 0) > 0
        }) averageComparison(
            "RACE_COMPLETED",
            drivers.mapNotNull { it.starting_position }.average(),
            drivers.mapNotNull { it.finishing_position }.average()
        ) else null

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            elevation = CardDefaults.cardElevation(4.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (ownsRaceWinner) Color(0xFFFFF9C4) else MaterialTheme.colorScheme.surface
            )
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "${index + 1} - $participantName",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )

                    if (ownsRaceWinner) {
                        Text(
                            text = "🏆",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        tonalElevation = 2.dp
                    ) {
                        Text(
                            text = averageFinish?.let { "Avg %.2f".format(it) } ?: "Avg --",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                archiveComparison?.let { comparison ->
                    Text("Draft avg ${comparison.draft} → Final avg ${comparison.final}")
                    Text(if (comparison.direction == "equal") "No change" else
                        "${if (comparison.direction == "better") "↑" else "↓"} ${comparison.change} ${comparison.direction}")
                }

                Spacer(modifier = Modifier.height(8.dp))

                drivers.forEach { driver ->
                    val finishText = driver.finishing_position?.toString() ?: "--"
                    val startText = driver.starting_position?.toString() ?: "--"
                    val pickText = driver.pick_number?.let { "Pick $it" } ?: "Pick --"
                    val statusText = driver.final_status?.takeIf { it.isNotBlank() } ?: "Unknown"

                    Text(
                        text = "$finishText - #${driver.car_number} ${driver.driver_name}",
                        style = if (driver.finishing_position == 1) {
                            MaterialTheme.typography.bodyMedium
                        } else {
                            MaterialTheme.typography.bodySmall
                        },
                        color = if (driver.finishing_position == 1) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.padding(start = 8.dp)
                    )

                    Text(
                        text = "Start $startText" +
                            (positionMovement(driver.starting_position, driver.finishing_position)?.let { " • Movement $it" } ?: "") +
                            " • $pickText • $statusText",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.Gray,
                        modifier = Modifier.padding(start = 20.dp, bottom = 4.dp)
                    )
                }
            }
        }
    }
}
