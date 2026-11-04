package com.alex.remihub.bluejackets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class JacketsUiState(
    val season: Int = seasonId(currentSeasonStartYear()),
    val view: JacketsView = JacketsView.Combined,
    val games: List<JacketsGame> = emptyList(),
    val summary: JacketsSummary? = null,
    val seasons: Map<Int, JacketsSummary> = emptyMap(),
    val selectedGame: JacketsGame? = null,
    val selectedStats: JacketsGameStats? = null,
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val loadingDetail: Boolean = false,
    val mutatingGameId: Long? = null,
    val summaryError: String? = null,
    val scheduleError: String? = null,
    val detailError: String? = null,
    val message: String? = null
)

class BlueJacketsViewModel(
    private val repository: BlueJacketsDataSource = BlueJacketsRepository(),
    private val scopeOverride: CoroutineScope? = null,
    private val lastSeasonYear: Int = currentSeasonStartYear()
) : ViewModel() {
    private val scope: CoroutineScope get() = scopeOverride ?: viewModelScope
    private val _uiState = MutableStateFlow(JacketsUiState(season = seasonId(lastSeasonYear)))
    val uiState: StateFlow<JacketsUiState> = _uiState.asStateFlow()
    val seasonIds: List<Int> = (2021..lastSeasonYear).map(::seasonId).reversed()

    init { refresh() }

    fun selectView(view: JacketsView) {
        _uiState.value = _uiState.value.copy(view = view)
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
        scope.launch {
            val initial = _uiState.value.summary == null && _uiState.value.games.isEmpty()
            _uiState.value = _uiState.value.copy(
                loading = initial, refreshing = true, summaryError = null,
                scheduleError = null, detailError = null
            )
            reload()
            _uiState.value = _uiState.value.copy(loading = false, refreshing = false)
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
                _uiState.value = _uiState.value.copy(
                    games = games,
                    selectedGame = _uiState.value.selectedGame?.let { selected ->
                        games.firstOrNull { it.id == selected.id }
                    },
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
        _uiState.value.selectedGame?.let { selected ->
            loadDetail(selected.id)
        }
    }

    fun openGame(game: JacketsGame) {
        _uiState.value = _uiState.value.copy(
            selectedGame = game, selectedStats = null, detailError = null
        )
        if (game.attendanceStatus == "attended") {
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
        if (game.attendanceStatus == "attended") scope.launch { loadDetail(game.id) }
    }

    private suspend fun loadDetail(gameId: Long) {
        _uiState.value = _uiState.value.copy(loadingDetail = true, detailError = null)
        try {
            val stats = repository.gameStats(gameId)
            if (_uiState.value.selectedGame?.id == gameId) {
                _uiState.value = _uiState.value.copy(selectedStats = stats, detailError = null)
            }
        } catch (error: Exception) {
            if (_uiState.value.selectedGame?.id == gameId) {
                _uiState.value = _uiState.value.copy(detailError = repository.userMessage(error))
            }
        } finally {
            _uiState.value = _uiState.value.copy(loadingDetail = false)
        }
    }

    fun setAttendance(game: JacketsGame, status: String) {
        if (status != "going" && status != "attended") return
        mutate(game) {
            repository.setAttendance(game.id, status)
            updateLocalAttendance(game.id, status)
        }
    }

    fun removeAttendance(game: JacketsGame) {
        mutate(game) {
            repository.removeAttendance(game.id)
            updateLocalAttendance(game.id, null)
        }
    }

    private fun mutate(game: JacketsGame, action: suspend () -> Unit) {
        if (_uiState.value.mutatingGameId != null || _uiState.value.refreshing) return
        scope.launch {
            _uiState.value = _uiState.value.copy(mutatingGameId = game.id, message = null)
            try {
                action()
                reload()
                _uiState.value = _uiState.value.copy(message = "Attendance saved.")
            } catch (error: Exception) {
                _uiState.value = _uiState.value.copy(message = repository.userMessage(error))
            } finally {
                _uiState.value = _uiState.value.copy(mutatingGameId = null)
            }
        }
    }

    private fun updateLocalAttendance(gameId: Long, status: String?) {
        val updated = _uiState.value.games.map { game ->
            if (game.id == gameId) game.copy(
                attendanceStatus = status,
                statsAvailable = if (status == "attended") game.statsAvailable else false,
                detailState = if (status == "attended") game.detailState else null
            ) else game
        }
        _uiState.value = _uiState.value.copy(
            games = updated,
            selectedGame = updated.firstOrNull { it.id == _uiState.value.selectedGame?.id },
            selectedStats = if (status == "attended") _uiState.value.selectedStats else null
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
                    _uiState.value = _uiState.value.copy(selectedStats = stats)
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
