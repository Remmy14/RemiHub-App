package com.alex.remihub.bluejackets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex

data class JacketsUiState(
    val season: Int = seasonId(currentSeasonStartYear()),
    val view: JacketsView = JacketsView.Combined,
    val games: List<JacketsGame> = emptyList(),
    val summary: JacketsSummary? = null,
    val seasons: Map<Int, JacketsSummary> = emptyMap(),
    val selectedGame: JacketsGame? = null,
    val selectedStats: JacketsGameStats? = null,
    val selectedOpponent: String? = null,
    val attendedBySeason: Map<Int, List<JacketsGame>> = emptyMap(),
    val loadedAttendedSeasons: Set<Int> = emptySet(),
    val loadingAttendedSeasons: Set<Int> = emptySet(),
    val seasonGameErrors: Map<Int, String> = emptyMap(),
    val statsByGame: Map<Long, JacketsGameStats> = emptyMap(),
    val opponentLoading: Boolean = false,
    val opponentError: String? = null,
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val loadingDetail: Boolean = false,
    val mutatingGameId: Long? = null,
    val summaryError: String? = null,
    val scheduleError: String? = null,
    val detailError: String? = null,
    val message: String? = null
) {
    fun opponentGames(): List<JacketsGame> = selectedOpponent?.let { opponent ->
        attendedOpponentGames(
            attendedBySeason.filterKeys { it in loadedAttendedSeasons }.values.flatten(),
            opponent, view
        )
    } ?: emptyList()
}

class BlueJacketsViewModel(
    private val repository: BlueJacketsDataSource = BlueJacketsRepository(),
    private val scopeOverride: CoroutineScope? = null,
    private val lastSeasonYear: Int = currentSeasonStartYear()
) : ViewModel() {
    private val scope: CoroutineScope get() = scopeOverride ?: viewModelScope
    private val _uiState = MutableStateFlow(JacketsUiState(season = seasonId(lastSeasonYear)))
    val uiState: StateFlow<JacketsUiState> = _uiState.asStateFlow()
    val seasonIds: List<Int> = (2021..lastSeasonYear).map(::seasonId).reversed()
    private var opponentLoadGeneration = 0L
    private val seasonLoadLocks = mutableMapOf<Int, Mutex>()
    private val loadingStats = mutableMapOf<Long, CompletableDeferred<JacketsGameStats?>>()
    private val failedStats = mutableSetOf<Long>()

    init { refresh() }

    fun selectView(view: JacketsView) {
        _uiState.value = _uiState.value.copy(view = view)
    }

    fun openOpponent(opponent: String) {
        _uiState.value = _uiState.value.copy(selectedOpponent = opponent, opponentError = null)
        loadOpponentSeasons()
    }

    fun closeOpponent() {
        _uiState.value = _uiState.value.copy(selectedOpponent = null, opponentError = null)
    }

    fun retryOpponent() = loadOpponentSeasons()

    fun loadSeasonGames(season: Int) {
        if (season !in seasonIds || season in _uiState.value.loadedAttendedSeasons ||
            season in _uiState.value.loadingAttendedSeasons) return
        val generation = opponentLoadGeneration
        scope.launch { fetchAttendedSeason(season, generation) }
    }

    private suspend fun fetchAttendedSeason(season: Int, generation: Long): Boolean {
        val lock = seasonLoadLocks.getOrPut(season) { Mutex() }
        lock.lock()
        try {
            if (generation != opponentLoadGeneration) return false
            if (season in _uiState.value.loadedAttendedSeasons) return true
            _uiState.value = _uiState.value.copy(
                loadingAttendedSeasons = _uiState.value.loadingAttendedSeasons + season,
                seasonGameErrors = _uiState.value.seasonGameErrors - season
            )
            return try {
                val games = repository.attendedGames(season)
                    .filter { it.season == season && (it.gameType == 2 || it.gameType == 3) }
                    .distinctBy { it.id }
                if (generation != opponentLoadGeneration) return false
                val previous = _uiState.value
                val attendedIds = games.map { it.id }.toSet()
                val evictedIds = previous.attendedBySeason[season].orEmpty().map { it.id }
                    .toSet() - attendedIds
                val selectedWasRemoved = previous.selectedGame?.let {
                    it.season == season && it.id !in attendedIds
                } == true
                _uiState.value = previous.copy(
                    attendedBySeason = previous.attendedBySeason + (season to games),
                    loadedAttendedSeasons = previous.loadedAttendedSeasons + season,
                    statsByGame = previous.statsByGame - evictedIds,
                    selectedGame = if (selectedWasRemoved) previous.selectedGame?.copy(
                        attendanceStatus = null, statsAvailable = false, detailState = null)
                        else previous.selectedGame,
                    selectedStats = if (selectedWasRemoved) null else previous.selectedStats
                )
                true
            } catch (error: Exception) {
                if (generation == opponentLoadGeneration) {
                    _uiState.value = _uiState.value.copy(seasonGameErrors =
                        _uiState.value.seasonGameErrors + (season to repository.userMessage(error)))
                }
                false
            } finally {
                if (generation == opponentLoadGeneration) {
                    _uiState.value = _uiState.value.copy(
                        loadingAttendedSeasons = _uiState.value.loadingAttendedSeasons - season)
                }
            }
        } finally {
            lock.unlock()
        }
    }

    fun loadSeasonStats(season: Int) {
        val games = _uiState.value.attendedBySeason[season].orEmpty()
        games.filter { it.statsAvailable && it.id !in _uiState.value.statsByGame &&
            it.id !in failedStats &&
            loadingStats.putIfAbsent(it.id, CompletableDeferred()) == null }.forEach { game ->
            val pending = loadingStats.getValue(game.id)
            scope.launch {
                try {
                    val stats = repository.gameStats(game.id)
                    pending.complete(stats)
                    if (_uiState.value.attendedBySeason[season]?.any {
                            it.id == game.id && it.attendanceStatus == "attended" } == true) {
                        _uiState.value = _uiState.value.copy(
                            statsByGame = _uiState.value.statsByGame + (game.id to stats))
                    }
                } catch (_: Exception) {
                    // The game remains openable; its detail screen offers a retry.
                    failedStats.add(game.id)
                } finally {
                    if (!pending.isCompleted) pending.complete(null)
                    loadingStats.remove(game.id)
                }
            }
        }
    }

    private fun loadOpponentSeasons() {
        if (_uiState.value.opponentLoading || _uiState.value.selectedOpponent == null) return
        val missing = seasonIds.filterNot { it in _uiState.value.loadedAttendedSeasons }
        if (missing.isEmpty()) return
        val generation = opponentLoadGeneration
        scope.launch {
            _uiState.value = _uiState.value.copy(opponentLoading = true, opponentError = null)
            var failed = false
            for (season in missing) {
                if (generation != opponentLoadGeneration) return@launch
                if (!fetchAttendedSeason(season, generation)) failed = true
            }
            if (generation != opponentLoadGeneration) return@launch
            _uiState.value = _uiState.value.copy(
                opponentLoading = false,
                opponentError = if (failed) "Some seasons could not be loaded. Retry to complete the game list." else null
            )
        }
    }

    fun selectSeason(season: Int) {
        if (season !in seasonIds || season == _uiState.value.season || _uiState.value.refreshing) return
        _uiState.value = _uiState.value.copy(
            season = season, games = emptyList(), scheduleError = null,
            selectedGame = null, selectedStats = null
        )
        refresh()
    }

    fun refresh() {
        if (_uiState.value.refreshing || _uiState.value.mutatingGameId != null) return
        opponentLoadGeneration++
        failedStats.clear()
        scope.launch {
            val initial = _uiState.value.summary == null && _uiState.value.games.isEmpty()
            _uiState.value = _uiState.value.copy(
                loading = initial, refreshing = true, summaryError = null,
                scheduleError = null, detailError = null, opponentLoading = false,
                loadedAttendedSeasons = emptySet(), loadingAttendedSeasons = emptySet(),
                seasonGameErrors = emptyMap()
            )
            reload()
            _uiState.value = _uiState.value.copy(loading = false, refreshing = false)
            if (_uiState.value.selectedOpponent != null) loadOpponentSeasons()
        }
    }

    private suspend fun reload() {
        val season = _uiState.value.season
        try {
            val summary = repository.summary()
            _uiState.value = _uiState.value.copy(summary = summary, summaryError = null)
        } catch (error: Exception) {
            _uiState.value = _uiState.value.copy(summaryError = repository.userMessage(error))
        }
        try {
            val games = repository.games(season).filter { it.gameType == 2 || it.gameType == 3 }
            if (_uiState.value.season == season) {
                val previous = _uiState.value
                val attendedIds = games.asSequence().filter { it.attendanceStatus == "attended" }
                    .map { it.id }.toSet()
                val knownSeasonIds = (previous.games.asSequence() +
                    previous.attendedBySeason[season].orEmpty().asSequence() +
                    games.asSequence()).map { it.id }.toSet() +
                    listOfNotNull(previous.selectedGame?.takeIf { it.season == season }?.id)
                val evictedIds = knownSeasonIds - attendedIds
                val selectedGame = previous.selectedGame?.let { selected ->
                    if (selected.season == season) games.firstOrNull { it.id == selected.id }
                    else selected
                }
                _uiState.value = _uiState.value.copy(
                    games = games,
                    attendedBySeason = _uiState.value.attendedBySeason +
                        (season to games.filter { it.attendanceStatus == "attended" }),
                    loadedAttendedSeasons = _uiState.value.loadedAttendedSeasons + season,
                    selectedGame = selectedGame,
                    selectedStats = if (selectedGame?.attendanceStatus == "attended")
                        previous.selectedStats else null,
                    statsByGame = previous.statsByGame - evictedIds,
                    scheduleError = null
                )
            }
        } catch (error: Exception) {
            _uiState.value = _uiState.value.copy(scheduleError = repository.userMessage(error))
        }
        val seasonSummaries = _uiState.value.seasons.toMutableMap()
        var seasonFailures = 0
        for (id in seasonIds) {
            try {
                seasonSummaries[id] = repository.summary(id)
            } catch (_: Exception) {
                seasonFailures++
            }
        }
        _uiState.value = _uiState.value.copy(
            seasons = seasonSummaries,
            summaryError = if (seasonFailures > 0) {
                "Some season summaries are unavailable. Refresh to retry."
            } else _uiState.value.summaryError
        )
        _uiState.value.selectedGame?.takeIf { it.attendanceStatus == "attended" &&
            !_uiState.value.loadingDetail &&
            finalizedGameStats(_uiState.value.statsByGame[it.id]) == null }?.let { loadDetail(it.id) }
    }

    fun openGame(game: JacketsGame) {
        val cached = if (game.attendanceStatus == "attended") _uiState.value.statsByGame[game.id]
            else null
        _uiState.value = _uiState.value.copy(
            selectedGame = game, selectedStats = cached, detailError = null,
            loadingDetail = false
        )
        if (game.attendanceStatus == "attended" && finalizedGameStats(cached) == null) {
            scope.launch { loadDetail(game.id) }
        }
    }

    fun closeGame() {
        _uiState.value = _uiState.value.copy(
            selectedGame = null, selectedStats = null, detailError = null, loadingDetail = false
        )
    }

    fun retryDetail() {
        val game = _uiState.value.selectedGame ?: return
        if (game.attendanceStatus == "attended" && !_uiState.value.loadingDetail) {
            scope.launch { loadDetail(game.id) }
        }
    }

    private suspend fun loadDetail(gameId: Long) {
        _uiState.value = _uiState.value.copy(loadingDetail = true, detailError = null)
        try {
            val stats = loadingStats[gameId]?.await() ?: repository.gameStats(gameId)
            if (_uiState.value.selectedGame?.id == gameId &&
                _uiState.value.selectedGame?.attendanceStatus == "attended") {
                _uiState.value = _uiState.value.copy(
                    selectedStats = stats, detailError = null,
                    statsByGame = _uiState.value.statsByGame + (gameId to stats)
                )
            }
        } catch (error: Exception) {
            if (_uiState.value.selectedGame?.id == gameId &&
                _uiState.value.selectedGame?.attendanceStatus == "attended") {
                _uiState.value = _uiState.value.copy(detailError = repository.userMessage(error))
            }
        } finally {
            if (_uiState.value.selectedGame?.id == gameId) {
                _uiState.value = _uiState.value.copy(loadingDetail = false)
            }
        }
    }

    fun setAttendance(game: JacketsGame, status: String) {
        if (status != "going" && status != "attended") return
        mutate(game, if (status == "going") "Saved as Going." else "Saved as Attended.") {
            repository.setAttendance(game.id, status)
            updateLocalAttendance(game.id, status)
        }
    }

    fun removeAttendance(game: JacketsGame) {
        mutate(game, "Attendance removed.") {
            repository.removeAttendance(game.id)
            updateLocalAttendance(game.id, null)
        }
    }

    private fun mutate(game: JacketsGame, successMessage: String, action: suspend () -> Unit) {
        if (_uiState.value.mutatingGameId != null || _uiState.value.refreshing) return
        scope.launch {
            _uiState.value = _uiState.value.copy(mutatingGameId = game.id, message = null)
            try {
                action()
                reload()
                if (_uiState.value.selectedOpponent != null) loadOpponentSeasons()
                _uiState.value = _uiState.value.copy(message = successMessage)
            } catch (error: Exception) {
                _uiState.value = _uiState.value.copy(message = repository.userMessage(error))
            } finally {
                _uiState.value = _uiState.value.copy(mutatingGameId = null)
            }
        }
    }

    private fun updateLocalAttendance(gameId: Long, status: String?) {
        val season = (_uiState.value.games + _uiState.value.attendedBySeason.values.flatten())
            .firstOrNull { it.id == gameId }?.season
            ?: _uiState.value.selectedGame?.takeIf { it.id == gameId }?.season
        val updated = _uiState.value.games.map { game ->
            if (game.id == gameId) game.copy(
                attendanceStatus = status,
                statsAvailable = if (status == "attended") game.statsAvailable else false,
                detailState = if (status == "attended") game.detailState else null
            ) else game
        }
        _uiState.value = _uiState.value.copy(
            games = updated,
            selectedGame = _uiState.value.selectedGame?.let { selected ->
                updated.firstOrNull { it.id == selected.id }
                    ?: if (selected.id == gameId) selected.copy(attendanceStatus = status) else selected
            },
            selectedStats = if (status == "attended") _uiState.value.selectedStats else null,
            statsByGame = if (status == "attended") _uiState.value.statsByGame
                else _uiState.value.statsByGame - gameId,
            attendedBySeason = if (season == null) _uiState.value.attendedBySeason
                else _uiState.value.attendedBySeason - season,
            loadedAttendedSeasons = if (season == null) _uiState.value.loadedAttendedSeasons
                else _uiState.value.loadedAttendedSeasons - season
        )
    }

    fun refreshSelectedStats() {
        val game = _uiState.value.selectedGame ?: return
        if (game.attendanceStatus != "attended" || _uiState.value.mutatingGameId != null) return
        scope.launch {
            _uiState.value = _uiState.value.copy(mutatingGameId = game.id, detailError = null)
            try {
                val stats = repository.refreshGameStats(game.id)
                if (_uiState.value.selectedGame?.id == game.id) {
                    _uiState.value = _uiState.value.copy(
                        selectedStats = stats,
                        statsByGame = _uiState.value.statsByGame + (game.id to stats)
                    )
                }
                reload()
            } catch (error: Exception) {
                val message = repository.userMessage(error)
                _uiState.value = _uiState.value.copy(
                    message = "Attendance remains saved. Statistics can be retried."
                )
                // A refresh can fail after the server records retrieval status.
                loadDetail(game.id)
                _uiState.value = _uiState.value.copy(detailError = message)
            } finally {
                _uiState.value = _uiState.value.copy(mutatingGameId = null)
            }
        }
    }
}
