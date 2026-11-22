package com.alex.remihub.bluejackets

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.alex.remihub.R
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val pagePadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 28.dp)
private val panelShape = RoundedCornerShape(20.dp)
private val teamNames = mapOf(
    "ANA" to "Anaheim Ducks", "ARI" to "Arizona Coyotes", "BOS" to "Boston Bruins", "BUF" to "Buffalo Sabres",
    "CAR" to "Carolina Hurricanes", "CGY" to "Calgary Flames", "CHI" to "Chicago Blackhawks",
    "COL" to "Colorado Avalanche", "DAL" to "Dallas Stars", "DET" to "Detroit Red Wings",
    "EDM" to "Edmonton Oilers", "FLA" to "Florida Panthers", "LAK" to "Los Angeles Kings",
    "MIN" to "Minnesota Wild", "MTL" to "Montréal Canadiens", "NJD" to "New Jersey Devils",
    "NSH" to "Nashville Predators", "NYI" to "New York Islanders", "NYR" to "New York Rangers",
    "OTT" to "Ottawa Senators", "PHI" to "Philadelphia Flyers", "PIT" to "Pittsburgh Penguins",
    "SEA" to "Seattle Kraken", "SJS" to "San Jose Sharks", "STL" to "St. Louis Blues",
    "TBL" to "Tampa Bay Lightning", "TOR" to "Toronto Maple Leafs", "UTA" to "Utah",
    "VAN" to "Vancouver Canucks", "VGK" to "Vegas Golden Knights", "WPG" to "Winnipeg Jets",
    "WSH" to "Washington Capitals"
)

private fun teamName(code: String): String = teamNames[code] ?: code
private fun dateLabel(iso: String): String = runCatching {
    LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US))
}.getOrDefault(iso)
private fun metric(value: Int?): String = value?.toString() ?: "—"
private fun percent(value: Double?): String = value?.let { String.format(Locale.US, "%.1f%%", it) } ?: "—"
private fun record(totals: JacketsTotals): String =
    "${totals.wins}–${totals.regulationLosses}–${totals.otShootoutLosses}"
private fun gameResult(stats: JacketsGameStats?): String? = when (stats?.result) {
    "W" -> if (stats?.fetchedAt != null) "Win" else null
    "L" -> if (stats?.fetchedAt != null) "Regulation loss" else null
    "OTL" -> if (stats?.fetchedAt != null) "OT / shootout loss" else null
    else -> null
}
private fun gameState(game: JacketsGame): String = when (game.gameState.uppercase(Locale.US)) {
    "FUT", "PRE" -> "Upcoming"
    "OFF", "FINAL" -> "Final"
    "LIVE", "CRIT" -> "In progress"
    "POSTPONED", "PPD" -> "Postponed"
    else -> game.gameState.ifBlank { "Status unavailable" }
}

@Composable
fun BlueJacketsScreen(viewModel: BlueJacketsViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableStateOf("Dashboard") }
    var opponentFilter by rememberSaveable { mutableStateOf("") }
    var fromDate by rememberSaveable { mutableStateOf("") }
    var toDate by rememberSaveable { mutableStateOf("") }
    var attendanceFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var showOnlyAttended by rememberSaveable { mutableStateOf(true) }
    var filtersExpanded by rememberSaveable { mutableStateOf(false) }
    var expandedSeasons by rememberSaveable { mutableStateOf(arrayListOf<Int>()) }
    val dashboardListState = rememberLazyListState()

    LaunchedEffect(expandedSeasons, state.loadedAttendedSeasons, state.attendedBySeason, state.refreshing,
        tab, state.selectedGame == null, state.selectedOpponent == null) {
        if (!state.refreshing && tab == "Dashboard" &&
            state.selectedGame == null && state.selectedOpponent == null) expandedSeasons.forEach { season ->
            if (season !in state.loadedAttendedSeasons &&
                season !in state.loadingAttendedSeasons &&
                season !in state.seasonGameErrors) viewModel.loadSeasonGames(season)
            else if (season in state.loadedAttendedSeasons) viewModel.loadSeasonStats(season)
        }
    }

    LaunchedEffect(state.message) { state.message?.let { snackbar.showSnackbar(it) } }
    BackHandler(enabled = state.selectedGame != null || state.selectedOpponent != null) {
        if (state.selectedGame != null) viewModel.closeGame() else viewModel.closeOpponent()
    }

    JacketsTheme {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                if (state.selectedGame == null && state.selectedOpponent == null) {
                    NavigationBar {
                        listOf("Dashboard", "Schedule").forEach { destination ->
                            NavigationBarItem(
                                selected = tab == destination,
                                onClick = { tab = destination },
                                icon = { Text(if (destination == "Dashboard") "★" else "▦") },
                                label = { Text(destination) }
                            )
                        }
                    }
                }
            }
        ) { inset ->
            Box(Modifier.fillMaxSize().padding(inset), contentAlignment = Alignment.TopCenter) {
                when {
                    state.selectedGame != null -> GameDetailPage(state, viewModel)
                    state.selectedOpponent != null -> OpponentPage(state, viewModel)
                    tab == "Dashboard" -> DashboardPage(state, viewModel, dashboardListState,
                        expandedSeasons) { season ->
                        expandedSeasons = ArrayList(expandedSeasons).apply {
                            if (!remove(season)) add(season)
                        }
                    }
                    else -> SchedulePage(
                        state, viewModel, opponentFilter, { opponentFilter = it },
                        fromDate, { fromDate = it }, toDate, { toDate = it },
                        attendanceFilter, { attendanceFilter = it }, showOnlyAttended,
                        { showOnlyAttended = it }, filtersExpanded,
                        { filtersExpanded = !filtersExpanded }
                    )
                }
            }
        }
    }
}

@Composable
private fun PageTitle(title: String, subtitle: String, onBack: (() -> Unit)? = null,
                      onRefresh: (() -> Unit)? = null, refreshEnabled: Boolean = true) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") }
            Spacer(Modifier.width(4.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineMedium)
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium)
        }
        if (onRefresh != null) {
            IconButton(onClick = onRefresh, enabled = refreshEnabled) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh")
            }
        }
    }
}

@Composable
private fun DashboardPage(state: JacketsUiState, viewModel: BlueJacketsViewModel,
                          listState: LazyListState, expandedSeasons: List<Int>,
                          onToggleSeason: (Int) -> Unit) {
    LazyColumn(
        modifier = Modifier.widthIn(max = 920.dp).fillMaxSize(),
        state = listState,
        contentPadding = pagePadding,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            PageTitle("Blue Jackets", "Your attendance story", onRefresh = viewModel::refresh,
                refreshEnabled = !state.refreshing && state.mutatingGameId == null)
        }
        if (state.refreshing) item { StatusLine(if (state.loading) "Loading your history…" else "Updating your history…") }
        state.summaryError?.let { item { FeedbackPanel(it, viewModel::refresh, "Retry") } }
        val summary = state.summary
        if (summary == null) {
            if (!state.loading && state.summaryError == null) item {
                FeedbackPanel("No attendance statistics are available yet.")
            }
        } else {
            item { LifetimeHero(summary.combined) }
            item { CompetitionSwitch(state.view, viewModel::selectView) }
            item { StatOverview(summary.totalsFor(state.view), state.view.label) }
            item { SectionHeading("Season by season", "Attendance since 2021–22") }
            items(viewModel.seasonIds, key = { "season-$it" }) { season ->
                val totals = state.seasons[season]?.totalsFor(state.view)
                val expanded = season in expandedSeasons
                Panel {
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .clickable { onToggleSeason(season) },
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(seasonLabel(season), style = MaterialTheme.typography.titleMedium)
                            Text(if (totals == null) "Unavailable" else
                                "${totals.totalAttended} attended  ·  ${record(totals)}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = "${if (expanded) "Collapse" else "Expand"} ${seasonLabel(season)}")
                    }
                    if (expanded) {
                        Spacer(Modifier.height(12.dp))
                        when {
                            season in state.loadingAttendedSeasons -> StatusLine("Loading attended games…")
                            season in state.seasonGameErrors -> {
                                Text(state.seasonGameErrors[season].orEmpty(),
                                    color = MaterialTheme.colorScheme.error)
                                TextButton(onClick = { viewModel.loadSeasonGames(season) }) { Text("Retry games") }
                            }
                            season !in state.loadedAttendedSeasons -> StatusLine("Loading attended games…")
                            else -> {
                                val games = attendedSeasonGames(
                                    state.attendedBySeason[season].orEmpty(), season, state.view)
                                if (games.isEmpty()) Text("No attended games in this competition.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                games.forEach { game ->
                                    Spacer(Modifier.height(8.dp))
                                    GameRow(game, state.statsByGame[game.id]) { viewModel.openGame(game) }
                                }
                            }
                        }
                    }
                }
            }
            item { SectionHeading("Record by opponent", "Tap a team to see your games") }
            val opponents = summary.opponentsFor(state.view).toSortedMap()
            if (opponents.isEmpty()) item {
                FeedbackPanel("No Attended games against opponents in this competition yet.")
            }
            items(opponents.toList(), key = { "opponent-${it.first}" }) { (code, totals) ->
                OpponentCard(code, totals) { viewModel.openOpponent(code) }
            }
        }
    }
}

@Composable
private fun LifetimeHero(totals: JacketsTotals) {
    Card(shape = RoundedCornerShape(26.dp), modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().background(
                Brush.linearGradient(listOf(UnionBlue, Color(0xFF123D70), Color(0xFF082044)))
            ).padding(22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.blue_jackets_icon), contentDescription = "Blue Jackets emblem",
                    modifier = Modifier.size(58.dp).clip(RoundedCornerShape(14.dp)))
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("LIFETIME ATTENDANCE", color = Color(0xFFDCE8F7),
                        style = MaterialTheme.typography.labelLarge)
                    Text("Columbus Blue Jackets", color = Color.White,
                        style = MaterialTheme.typography.titleMedium)
                }
            }
            Spacer(Modifier.width(54.dp).height(4.dp).background(JacketsRed, CircleShape))
            Row(verticalAlignment = Alignment.Bottom) {
                Text("${totals.totalAttended}", color = Color.White,
                    style = MaterialTheme.typography.displaySmall)
                Spacer(Modifier.width(10.dp))
                Text("games attended", color = Color.White,
                    modifier = Modifier.padding(bottom = 5.dp), style = MaterialTheme.typography.titleMedium)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HeroFigure("W–L–OTL", record(totals), Modifier.weight(1f))
                HeroFigure("WIN PCT", percent(totals.winPercentage), Modifier.weight(1f))
            }
            Text("${totals.gamesAttended} completed  ·  ${totals.pendingAttendedGames} awaiting final statistics",
                color = Color(0xFFDCE8F7), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun HeroFigure(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.background(Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp)).padding(12.dp)) {
        Text(label, color = Color(0xFFDCE8F7), style = MaterialTheme.typography.labelSmall)
        Text(value, color = Color.White, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun CompetitionSwitch(selected: JacketsView, onSelect: (JacketsView) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        JacketsView.values().forEach { view ->
            FilterChip(selected = selected == view, onClick = { onSelect(view) },
                label = { Text(if (view == JacketsView.Combined) "Overall" else view.label) })
        }
    }
}

@Composable
private fun StatOverview(totals: JacketsTotals, title: String) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeading("$title numbers", "Official totals from completed Attended games")
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val wide = maxWidth >= 600.dp
            if (wide) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricTile("Goals for / against", "${metric(totals.goalsFor)} / ${metric(totals.goalsAgainst)}",
                        "Differential ${metric(totals.goalDifferential)}", Modifier.weight(1f))
                    MetricTile("Shots for / against", "${metric(totals.shotsFor)} / ${metric(totals.shotsAgainst)}",
                        "Official shot totals", Modifier.weight(1f))
                    MetricTile("Completed / pending", "${totals.gamesAttended} / ${totals.pendingAttendedGames}",
                        "${totals.totalAttended} attended", Modifier.weight(1f))
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricTile("Goals · F / A", "${metric(totals.goalsFor)} / ${metric(totals.goalsAgainst)}",
                            "Diff ${metric(totals.goalDifferential)}", Modifier.weight(1f))
                        MetricTile("Shots · F / A", "${metric(totals.shotsFor)} / ${metric(totals.shotsAgainst)}",
                            "Official totals", Modifier.weight(1f))
                    }
                    MetricTile("Completed / awaiting final stats",
                        "${totals.gamesAttended} / ${totals.pendingAttendedGames}",
                        "${totals.totalAttended} games attended", Modifier.fillMaxWidth())
                }
            }
        }
        if (totals.gamesAttended > 0 && listOf(
                totals.availableGameCounts.goalsFor, totals.availableGameCounts.goalsAgainst,
                totals.availableGameCounts.shotsFor, totals.availableGameCounts.shotsAgainst
            ).any { it < totals.gamesAttended }) {
            Text("— means official data is unavailable for at least one completed game.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun MetricTile(label: String, value: String, note: String, modifier: Modifier = Modifier) {
    Card(modifier, shape = panelShape, colors = CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label.uppercase(Locale.US), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleLarge)
            Text(note, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun OpponentCard(code: String, totals: JacketsTotals, onClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick), shape = panelShape) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            TeamBadge(code)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(teamName(code), style = MaterialTheme.typography.titleMedium)
                Text("${totals.totalAttended} attended  ·  ${record(totals)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = "Open ${teamName(code)} games")
        }
    }
}

@Composable
private fun OpponentPage(state: JacketsUiState, viewModel: BlueJacketsViewModel) {
    val code = state.selectedOpponent ?: return
    val totals = state.summary?.opponentsFor(state.view)?.get(code)
    LazyColumn(
        modifier = Modifier.widthIn(max = 920.dp).fillMaxSize(),
        contentPadding = pagePadding,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item { PageTitle(teamName(code), "Your record against $code", onBack = viewModel::closeOpponent) }
        item { CompetitionSwitch(state.view, viewModel::selectView) }
        if (totals == null) {
            item { FeedbackPanel("No Attended games against $code in ${state.view.label.lowercase(Locale.US)}.") }
        } else {
            item { OpponentHero(code, totals) }
            item { StatOverview(totals, "Against $code") }
        }
        item { SectionHeading("Your games", "Attended games · oldest first") }
        if (state.opponentLoading) item { StatusLine("Loading Attended games across seasons…") }
        state.opponentError?.let { item { FeedbackPanel(it, viewModel::retryOpponent, "Retry seasons") } }
        val games = state.opponentGames()
        if (games.isEmpty() && !state.opponentLoading && state.opponentError == null) item {
            FeedbackPanel("No Attended games in this competition.")
        }
        items(games, key = { "opponent-game-${it.id}" }) { game ->
            GameRow(game, state.statsByGame[game.id]?.takeIf { game.attendanceStatus == "attended" },
                { viewModel.openGame(game) })
        }
    }
}

@Composable
private fun OpponentHero(code: String, totals: JacketsTotals) {
    Card(shape = panelShape) {
        Row(Modifier.fillMaxWidth().background(UnionBlue).padding(20.dp),
            verticalAlignment = Alignment.CenterVertically) {
            TeamBadge(code, light = true)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(record(totals), color = Color.White, style = MaterialTheme.typography.headlineMedium)
                Text("W–L–OTL  ·  ${totals.totalAttended} attended", color = Color(0xFFDCE8F7))
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(percent(totals.winPercentage), color = Color.White,
                    style = MaterialTheme.typography.titleLarge)
                Text("WIN PCT", color = Color(0xFFDCE8F7),
                    style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun SchedulePage(
    state: JacketsUiState, viewModel: BlueJacketsViewModel,
    opponent: String, onOpponent: (String) -> Unit,
    fromDate: String, onFromDate: (String) -> Unit,
    toDate: String, onToDate: (String) -> Unit,
    attendance: String?, onAttendance: (String?) -> Unit,
    showOnlyAttended: Boolean, onShowOnlyAttended: (Boolean) -> Unit,
    filtersExpanded: Boolean, onToggleFilters: () -> Unit
) {
    val seasonTotals = state.seasons[state.season]?.totalsFor(state.view)
    val visible = filterGames(state.games, state.view, opponent, fromDate, toDate,
        attendance, showOnlyAttended)
    LazyColumn(
        modifier = Modifier.widthIn(max = 920.dp).fillMaxSize(),
        contentPadding = pagePadding,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            PageTitle("Game schedule", "Regular season & playoffs", onRefresh = viewModel::refresh,
                refreshEnabled = !state.refreshing && state.mutatingGameId == null)
        }
        if (state.refreshing) item { StatusLine("Loading schedule…") }
        item { SeasonPicker(state.season, viewModel.seasonIds, viewModel::selectSeason) }
        item { CompetitionSwitch(state.view, viewModel::selectView) }
        item {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .toggleable(value = showOnlyAttended, onValueChange = onShowOnlyAttended),
                verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = showOnlyAttended, onCheckedChange = null)
                Spacer(Modifier.width(8.dp))
                Text("Show only attended", style = MaterialTheme.typography.bodyLarge)
            }
        }
        if (seasonTotals != null) item {
            Panel {
                Text("${seasonTotals.totalAttended} ATTENDED", style = MaterialTheme.typography.titleLarge)
                Text("${record(seasonTotals)}  ·  ${seasonTotals.gamesAttended} completed  ·  ${seasonTotals.pendingAttendedGames} pending",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (seasonTotals.totalAttended == 0) Text("No Attended games in this season yet.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item { TextButton(onClick = onToggleFilters) { Text(if (filtersExpanded) "Hide filters" else "Filter games") } }
        if (filtersExpanded) item {
            ScheduleFilters(opponent, onOpponent, fromDate, onFromDate, toDate, onToDate,
                attendance, onAttendance)
        }
        state.scheduleError?.let { item { FeedbackPanel(it, viewModel::refresh, "Retry schedule") } }
        if (visible.isEmpty() && !state.loading && !state.refreshing && state.scheduleError == null) item {
            FeedbackPanel(if (state.games.isEmpty()) "No eligible games are available for this season yet."
                else if (showOnlyAttended && attendance != null && attendance != "attended")
                    "No games match these attendance filters. Change the status filter or turn off 'Show only attended'."
                else if (showOnlyAttended)
                    "No attended games found for this season and filter. Turn off 'Show only attended' to see the full schedule."
                else "No games match these filters. Try another season or filter.")
        }
        items(visible, key = { it.id }) { game ->
            GameRow(game, state.statsByGame[game.id]?.takeIf { game.attendanceStatus == "attended" },
                { viewModel.openGame(game) })
        }
    }
}

@Composable
private fun SeasonPicker(selected: Int, seasons: List<Int>, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Card(shape = panelShape, modifier = Modifier.fillMaxWidth()) {
        Box {
            Row(Modifier.fillMaxWidth().clickable { expanded = true }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("SEASON", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(seasonLabel(selected), style = MaterialTheme.typography.titleLarge)
                }
                Text("Change season", color = MaterialTheme.colorScheme.primary)
            }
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
}

@Composable
private fun ScheduleFilters(
    opponent: String, onOpponent: (String) -> Unit,
    fromDate: String, onFromDate: (String) -> Unit,
    toDate: String, onToDate: (String) -> Unit,
    attendance: String?, onAttendance: (String?) -> Unit
) {
    Panel {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(opponent, { onOpponent(it.take(3).uppercase(Locale.US)) },
                label = { Text("Opponent abbreviation") }, singleLine = true,
                modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(fromDate, { onFromDate(it.take(10)) },
                    label = { Text("From YYYY-MM-DD") }, singleLine = true,
                    modifier = Modifier.weight(1f))
                OutlinedTextField(toDate, { onToDate(it.take(10)) },
                    label = { Text("To YYYY-MM-DD") }, singleLine = true,
                    modifier = Modifier.weight(1f))
            }
            Row(Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(null, "none", "going", "attended").forEach { status ->
                    FilterChip(selected = attendance == status, onClick = { onAttendance(status) },
                        label = { Text(when (status) {
                            null -> "All"
                            "none" -> "Not selected"
                            "going" -> "Going"
                            else -> "Attended"
                        }) })
                }
            }
        }
    }
}

@Composable
private fun GameRow(game: JacketsGame, stats: JacketsGameStats?, onClick: () -> Unit) {
    val result = gameResult(stats)
    val score = gameScore(stats)
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick), shape = panelShape) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TeamBadge(game.opponent)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("${if (game.cbjHome) "vs" else "at"} ${teamName(game.opponent)}",
                        style = MaterialTheme.typography.titleMedium, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    Text("${dateLabel(game.gameDate)}  ·  ${if (game.cbjHome) "Home" else "Away"}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(Icons.Default.ChevronRight, contentDescription = "Open game details")
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${if (game.gameType == 3) "Playoffs" else "Regular season"}  ·  ${gameState(game)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(when (game.attendanceStatus) {
                    "attended" -> "✓ Attended"
                    "going" -> "Going"
                    else -> "Not selected"
                }, style = MaterialTheme.typography.labelMedium,
                    color = if (game.attendanceStatus == "attended") MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(if (score != null) "CBJ $score${result?.let { "  ·  $it" } ?: ""}"
                else if (result != null) "Final score unavailable  ·  $result"
                else "Score & result unavailable · Open for details",
                style = MaterialTheme.typography.bodyMedium,
                color = if (result == "Win") MaterialTheme.colorScheme.primary
                    else if (result != null) MaterialTheme.colorScheme.secondary
                    else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun GameDetailPage(state: JacketsUiState, viewModel: BlueJacketsViewModel) {
    val game = state.selectedGame ?: return
    val stats = state.selectedStats?.takeIf { game.attendanceStatus == "attended" }
    val finalStats = finalizedGameStats(stats)
    val busy = state.mutatingGameId != null || state.refreshing
    LazyColumn(
        modifier = Modifier.widthIn(max = 920.dp).fillMaxSize(),
        contentPadding = pagePadding,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item { PageTitle("Game recap", "${dateLabel(game.gameDate)} · ${seasonLabel(game.season)}",
            onBack = viewModel::closeGame) }
        item { MatchupHero(game, stats) }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${if (game.cbjHome) "Home" else "Away"}  ·  ${if (game.gameType == 3) "Playoffs" else "Regular season"}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(gameState(game), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Panel {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeading("Attendance", when (game.attendanceStatus) {
                        "attended" -> "Saved as Attended"
                        "going" -> "Saved as Going"
                        else -> "Not selected"
                    })
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (game.attendanceStatus != "going") {
                            OutlinedButton(onClick = { viewModel.setAttendance(game, "going") },
                                enabled = !busy) { Text("Going") }
                        }
                        if (game.attendanceStatus != "attended") {
                            Button(onClick = { viewModel.setAttendance(game, "attended") },
                                enabled = !busy) { Text("Mark Attended") }
                        }
                        if (game.attendanceStatus != null) {
                            OutlinedButton(onClick = { viewModel.removeAttendance(game) },
                                enabled = !busy) { Text("Remove") }
                        }
                    }
                }
            }
        }
        if (state.loadingDetail) item { StatusLine("Retrieving official game statistics…") }
        state.detailError?.let { item { FeedbackPanel(it, viewModel::retryDetail, "Retry details") } }
        if (game.attendanceStatus == "attended") {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeading("Game statistics", "Blue Jackets perspective")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricTile("Goals · F / A", "${metric(finalStats?.goalsFor)} / ${metric(finalStats?.goalsAgainst)}",
                            "Final score when available", Modifier.weight(1f))
                        MetricTile("Shots · F / A", "${metric(finalStats?.shotsFor)} / ${metric(finalStats?.shotsAgainst)}",
                            "Official shots", Modifier.weight(1f))
                    }
                }
            }
            item {
                Panel {
                    Text(when {
                        stats == null -> "Statistics have not been loaded."
                        stats.fetchedAt == null -> "Attendance saved. Final statistics are pending."
                        else -> "Official statistics saved."
                    }, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    stats?.lastError?.let { Text("Last retrieval issue: $it",
                        color = MaterialTheme.colorScheme.error) }
                    stats?.nextRetryAt?.let { Text("Next automatic retry: $it",
                        color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    if (stats != null) TextButton(onClick = viewModel::refreshSelectedStats,
                        enabled = !busy && !state.loadingDetail) { Text("Refresh statistics") }
                }
            }
        } else item {
            FeedbackPanel("Mark this game Attended to view its official recap when available.")
        }
    }
}

@Composable
private fun MatchupHero(game: JacketsGame, stats: JacketsGameStats?) {
    Card(shape = RoundedCornerShape(26.dp)) {
        Column(Modifier.fillMaxWidth().background(
            Brush.linearGradient(listOf(UnionBlue, Color(0xFF143D70)))
        ).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("COLUMBUS BLUE JACKETS  ${if (game.cbjHome) "VS" else "AT"}  ${game.opponent}",
                color = Color(0xFFDCE8F7), style = MaterialTheme.typography.labelLarge)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.blue_jackets_icon), contentDescription = "Blue Jackets emblem",
                    modifier = Modifier.size(72.dp).clip(RoundedCornerShape(14.dp)))
                Text(gameScore(stats) ?: "—  :  —", color = Color.White,
                    style = MaterialTheme.typography.displaySmall)
                TeamBadge(game.opponent, light = true)
            }
            Text(teamName(game.opponent), color = Color.White,
                style = MaterialTheme.typography.titleMedium)
            Text(gameResult(stats) ?: "Final score and result unavailable",
                color = if (stats?.result == "W") Color(0xFFAEE3FF) else Color(0xFFDCE8F7),
                style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun TeamBadge(code: String, light: Boolean = false) {
    Box(Modifier.size(48.dp).clip(CircleShape)
        .background(if (light) Color.White else MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center) {
        Text(code, color = if (light) UnionBlue else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Black)
    }
}

@Composable
private fun SectionHeading(title: String, subtitle: String) {
    Column {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun Panel(content: @Composable () -> Unit) {
    Card(shape = panelShape, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) { content() }
    }
}

@Composable
private fun FeedbackPanel(message: String, onAction: (() -> Unit)? = null, action: String = "Retry") {
    Panel {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (onAction != null) TextButton(onClick = onAction) { Text(action) }
        }
    }
}

@Composable
private fun StatusLine(message: String) {
    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
