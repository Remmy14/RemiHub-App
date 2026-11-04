package com.alex.remihub.bluejackets

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.util.Locale

@Composable
fun BlueJacketsScreen(viewModel: BlueJacketsViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var tab by remember { mutableStateOf("Dashboard") }
    var opponent by remember { mutableStateOf("") }
    var fromDate by remember { mutableStateOf("") }
    var toDate by remember { mutableStateOf("") }
    var attendanceFilter by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(state.message) {
        state.message?.let { snackbar.showSnackbar(it) }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
                .padding(padding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Blue Jackets", style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold)
                        Text("Your attendance history", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = viewModel::refresh, enabled = !state.refreshing && state.mutatingGameId == null) {
                        Text("Refresh")
                    }
                }
            }
            if (state.refreshing && !state.loading) {
                item { Text("Refreshing…", modifier = Modifier.padding(horizontal = 16.dp)) }
            }
            item {
                ScrollChips(
                    options = listOf("Dashboard", "Schedule"), selected = tab,
                    onSelect = { tab = it }
                )
            }
            if (state.loading && state.summary == null && state.games.isEmpty()) {
                item {
                    Row(modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalArrangement = Arrangement.Center) {
                        CircularProgressIndicator()
                    }
                }
            }
            if (tab == "Dashboard") {
                item { ViewChips(state.view, viewModel::selectView) }
                state.summaryError?.let { error ->
                    item { ErrorCard(error, viewModel::refresh) }
                }
                val summary = state.summary
                if (summary == null && !state.loading && state.summaryError == null) {
                    item { InfoCard("No attendance statistics yet. Mark a game Attended to begin.") }
                }
                summary?.let {
                    item { TotalsCard(it.totalsFor(state.view), state.view.label) }
                    item {
                        Text("Record by opponent · Combined", modifier = Modifier.padding(horizontal = 16.dp),
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    if (it.byOpponent.isEmpty()) {
                        item { InfoCard("No completed opponent records yet.") }
                    } else {
                        items(it.byOpponent.toSortedMap().toList(), key = { pair -> pair.first }) { (team, totals) ->
                            Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                                Text("$team  ${record(totals)} · ${totals.totalAttended} attended",
                                    modifier = Modifier.padding(14.dp))
                            }
                        }
                    }
                    item {
                        Text("Season by season · ${state.view.label}",
                            modifier = Modifier.padding(horizontal = 16.dp),
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    items(viewModel.seasonIds, key = { season -> season }) { season ->
                        val seasonSummary = state.seasons[season]
                        Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                            Text(
                                if (seasonSummary == null) "${seasonLabel(season)} · Unavailable"
                                else {
                                    val totals = seasonSummary.totalsFor(state.view)
                                    "${seasonLabel(season)} · ${totals.totalAttended} attended · ${record(totals)}"
                                },
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }
            } else {
                item { ViewChips(state.view, viewModel::selectView) }
                item {
                    SeasonPicker(
                        selected = state.season,
                        seasons = viewModel.seasonIds,
                        onSelect = viewModel::selectSeason
                    )
                }
                item {
                    ScheduleFilters(
                        opponent, { opponent = it }, fromDate, { fromDate = it },
                        toDate, { toDate = it }, attendanceFilter, { attendanceFilter = it }
                    )
                }
                state.scheduleError?.let { error -> item { ErrorCard(error, viewModel::refresh) } }
                val visible = filterGames(state.games, state.view, opponent, fromDate, toDate, attendanceFilter)
                if (visible.isEmpty() && !state.loading && state.scheduleError == null) {
                    item { InfoCard("No games match these filters.") }
                }
                items(visible, key = { game -> game.id }) { game ->
                    GameCard(
                        game = game,
                        busy = state.mutatingGameId != null,
                        onOpen = { viewModel.openGame(game) },
                        onGoing = { viewModel.setAttendance(game, "going") },
                        onAttended = { viewModel.setAttendance(game, "attended") },
                        onRemove = { viewModel.removeAttendance(game) }
                    )
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }

    state.selectedGame?.let { game ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = viewModel::closeGame,
            title = { Text("Blue Jackets vs ${game.opponent}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${game.gameDate} · ${if (game.cbjHome) "Home" else "Away"} · ${if (game.gameType == 3) "Playoff" else "Regular season"}")
                    Text(attendanceLabel(game), fontWeight = FontWeight.Bold)
                    if (state.loadingDetail) CircularProgressIndicator()
                    state.detailError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    state.selectedStats?.let { stats ->
                        Text("Retrieval: ${stats.gameState}${if (stats.fetchedAt == null) " · awaiting final stats" else " · final stats saved"}")
                        Text("Final score: ${metric(stats.goalsFor)}–${metric(stats.goalsAgainst)}")
                        Text("Result: ${stats.result ?: "Pending"}${if (stats.result == "OTL") " (overtime/shootout loss)" else ""}")
                        Text("Shots: ${metric(stats.shotsFor)}–${metric(stats.shotsAgainst)}")
                        stats.lastError?.let { Text("Last retrieval error: $it") }
                        stats.nextRetryAt?.let { Text("Next automatic retry: $it") }
                    }
                }
            },
            confirmButton = {
                if (game.attendanceStatus == "attended") {
                    TextButton(
                        onClick = viewModel::refreshSelectedStats,
                        enabled = state.mutatingGameId == null && !state.loadingDetail
                    ) { Text("Refresh statistics") }
                }
            },
            dismissButton = {
                Row {
                    if (state.detailError != null) {
                        TextButton(onClick = viewModel::retryDetail) { Text("Retry") }
                    }
                    TextButton(onClick = viewModel::closeGame) { Text("Close") }
                }
            }
        )
    }
}

@Composable
private fun ScrollChips(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { option ->
            FilterChip(selected = option == selected, onClick = { onSelect(option) }, label = { Text(option) })
        }
    }
}

@Composable
private fun ViewChips(selected: JacketsView, onSelect: (JacketsView) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        JacketsView.values().forEach { view ->
            FilterChip(selected = view == selected, onClick = { onSelect(view) }, label = { Text(view.label) })
        }
    }
}

@Composable
private fun TotalsCard(totals: JacketsTotals, title: String) {
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text("Lifetime · $title", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("${totals.totalAttended} games attended", style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold)
            Text("${totals.gamesAttended} completed · ${totals.pendingAttendedGames} awaiting final stats")
            Text("Record: ${record(totals)} · Win %: ${percent(totals.winPercentage)}")
            Text("Goals: ${metric(totals.goalsFor)} for / ${metric(totals.goalsAgainst)} against · Differential: ${metric(totals.goalDifferential)}")
            Text("Avg goals: ${decimal(totals.averages.goalsFor)} for / ${decimal(totals.averages.goalsAgainst)} against")
            Text("Shots: ${metric(totals.shotsFor)} for / ${metric(totals.shotsAgainst)} against")
            Text("Avg shots: ${decimal(totals.averages.shotsFor)} for / ${decimal(totals.averages.shotsAgainst)} against")
            if (totals.gamesAttended > 0 && (
                totals.availableGameCounts.goalsFor < totals.gamesAttended ||
                    totals.availableGameCounts.shotsFor < totals.gamesAttended ||
                    totals.availableGameCounts.shotsAgainst < totals.gamesAttended
                )) {
                Text("Some completed games lack official statistics; unavailable totals are shown as —.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SeasonPicker(selected: Int, seasons: List<Int>, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        Text("Season", style = MaterialTheme.typography.titleMedium)
        OutlinedButton(onClick = { expanded = true }) { Text(seasonLabel(selected)) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            seasons.forEach { season ->
                DropdownMenuItem(text = { Text(seasonLabel(season)) }, onClick = {
                    expanded = false
                    onSelect(season)
                })
            }
        }
    }
}

@Composable
private fun ScheduleFilters(
    opponent: String, onOpponent: (String) -> Unit,
    fromDate: String, onFromDate: (String) -> Unit,
    toDate: String, onToDate: (String) -> Unit,
    attendance: String?, onAttendance: (String?) -> Unit
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = opponent, onValueChange = { onOpponent(it.take(3).uppercase(Locale.US)) },
            label = { Text("Opponent abbreviation") }, singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = fromDate, onValueChange = { onFromDate(it.take(10)) },
                label = { Text("From YYYY-MM-DD") }, singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = toDate, onValueChange = { onToDate(it.take(10)) },
                label = { Text("To YYYY-MM-DD") }, singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(null, "none", "going", "attended").forEach { status ->
                val label = when (status) {
                    null -> "All"
                    "none" -> "Not selected"
                    "going" -> "Going"
                    else -> "Attended"
                }
                FilterChip(selected = attendance == status, onClick = { onAttendance(status) },
                    label = { Text(label) })
            }
        }
    }
}

@Composable
private fun GameCard(
    game: JacketsGame, busy: Boolean,
    onOpen: () -> Unit, onGoing: () -> Unit, onAttended: () -> Unit, onRemove: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text("${game.gameDate} · ${if (game.cbjHome) "vs" else "at"} ${game.opponent}",
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("${if (game.gameType == 3) "Playoff" else "Regular season"} · ${attendanceLabel(game)}",
                color = when (game.attendanceStatus) {
                    "going" -> MaterialTheme.colorScheme.primary
                    "attended" -> if (game.statsAvailable) MaterialTheme.colorScheme.tertiary
                        else MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                })
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (game.attendanceStatus != "going") {
                    OutlinedButton(onClick = onGoing, enabled = !busy) { Text("Going") }
                }
                if (game.attendanceStatus != "attended") {
                    Button(onClick = onAttended, enabled = !busy) { Text("Attended") }
                }
                if (game.attendanceStatus != null) {
                    OutlinedButton(onClick = onRemove, enabled = !busy) { Text("Remove") }
                }
                if (game.attendanceStatus == "attended") {
                    TextButton(onClick = onOpen, enabled = !busy) { Text("Details") }
                }
            }
        }
    }
}

@Composable
private fun InfoCard(message: String) {
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Text(message, modifier = Modifier.padding(16.dp))
    }
}

@Composable
private fun ErrorCard(message: String, onRetry: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(message, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = onRetry) { Text("Retry") }
        }
    }
}

private fun metric(value: Int?): String = value?.toString() ?: "—"
private fun decimal(value: Double?): String = value?.let { String.format(Locale.US, "%.2f", it) } ?: "—"
private fun percent(value: Double?): String = value?.let { "${decimal(it)}%" } ?: "—"
private fun record(value: JacketsTotals): String =
    "${value.wins}–${value.regulationLosses}–${value.otShootoutLosses}"
