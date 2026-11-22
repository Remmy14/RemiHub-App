package com.alex.remihub.bluejackets

import com.google.gson.annotations.SerializedName
import java.time.Clock
import java.time.LocalDate

data class JacketsResponse<T>(val success: Boolean, val data: T)

data class JacketsGame(
    @SerializedName("nhl_game_id") val id: Long,
    val season: Int,
    @SerializedName("game_type") val gameType: Int,
    @SerializedName("game_date") val gameDate: String,
    @SerializedName("start_time_utc") val startTimeUtc: String?,
    @SerializedName("opponent_abbrev") val opponent: String,
    @SerializedName("cbj_home") val cbjHome: Boolean,
    @SerializedName("game_state") val gameState: String,
    @SerializedName("attendance_status") val attendanceStatus: String?,
    @SerializedName("detail_state") val detailState: String?,
    @SerializedName("stats_available") val statsAvailable: Boolean
)

data class JacketsAttendanceRequest(val status: String)

data class JacketsAttendance(
    @SerializedName("nhl_game_id") val gameId: Long,
    val status: String
)

data class JacketsGameStats(
    @SerializedName("nhl_game_id") val gameId: Long,
    @SerializedName("game_state") val gameState: String,
    @SerializedName("goals_for") val goalsFor: Int?,
    @SerializedName("goals_against") val goalsAgainst: Int?,
    @SerializedName("shots_for") val shotsFor: Int?,
    @SerializedName("shots_against") val shotsAgainst: Int?,
    val result: String?,
    @SerializedName("fetched_at") val fetchedAt: String?,
    @SerializedName("next_retry_at") val nextRetryAt: String?,
    @SerializedName("attempt_count") val attemptCount: Int,
    @SerializedName("last_error") val lastError: String?
)

data class JacketsAverages(
    @SerializedName("goals_for") val goalsFor: Double?,
    @SerializedName("goals_against") val goalsAgainst: Double?,
    @SerializedName("shots_for") val shotsFor: Double?,
    @SerializedName("shots_against") val shotsAgainst: Double?
)

data class JacketsAvailableGameCounts(
    @SerializedName("goals_for") val goalsFor: Int,
    @SerializedName("goals_against") val goalsAgainst: Int,
    @SerializedName("shots_for") val shotsFor: Int,
    @SerializedName("shots_against") val shotsAgainst: Int
)

data class JacketsTotals(
    @SerializedName("games_attended") val gamesAttended: Int,
    @SerializedName("pending_attended_games") val pendingAttendedGames: Int,
    val wins: Int,
    @SerializedName("regulation_losses") val regulationLosses: Int,
    @SerializedName("ot_shootout_losses") val otShootoutLosses: Int,
    @SerializedName("win_percentage") val winPercentage: Double?,
    @SerializedName("goals_for") val goalsFor: Int?,
    @SerializedName("goals_against") val goalsAgainst: Int?,
    @SerializedName("goal_differential") val goalDifferential: Int?,
    @SerializedName("shots_for") val shotsFor: Int?,
    @SerializedName("shots_against") val shotsAgainst: Int?,
    val averages: JacketsAverages,
    @SerializedName("available_game_counts") val availableGameCounts: JacketsAvailableGameCounts
) {
    val totalAttended: Int get() = gamesAttended + pendingAttendedGames
}

data class JacketsSummary(
    val season: Int?,
    @SerializedName("games_attended") val gamesAttended: Int,
    @SerializedName("pending_attended_games") val pendingAttendedGames: Int,
    val wins: Int,
    @SerializedName("regulation_losses") val regulationLosses: Int,
    @SerializedName("ot_shootout_losses") val otShootoutLosses: Int,
    @SerializedName("win_percentage") val winPercentage: Double?,
    @SerializedName("goals_for") val goalsFor: Int?,
    @SerializedName("goals_against") val goalsAgainst: Int?,
    @SerializedName("goal_differential") val goalDifferential: Int?,
    @SerializedName("shots_for") val shotsFor: Int?,
    @SerializedName("shots_against") val shotsAgainst: Int?,
    val averages: JacketsAverages,
    @SerializedName("available_game_counts") val availableGameCounts: JacketsAvailableGameCounts,
    @SerializedName("by_opponent") val byOpponent: Map<String, JacketsTotals>,
    @SerializedName("regular_season") val regularSeason: JacketsTotals,
    val playoffs: JacketsTotals,
    @SerializedName("by_opponent_regular_season") val byOpponentRegularSeason: Map<String, JacketsTotals>? = null,
    @SerializedName("by_opponent_playoffs") val byOpponentPlayoffs: Map<String, JacketsTotals>? = null
) {
    val combined: JacketsTotals get() = JacketsTotals(
        gamesAttended, pendingAttendedGames, wins, regulationLosses, otShootoutLosses,
        winPercentage, goalsFor, goalsAgainst, goalDifferential, shotsFor, shotsAgainst,
        averages, availableGameCounts
    )
}

enum class JacketsView(val label: String) {
    Combined("Combined"), Regular("Regular season"), Playoffs("Playoffs")
}

fun JacketsSummary.totalsFor(view: JacketsView): JacketsTotals = when (view) {
    JacketsView.Combined -> combined
    JacketsView.Regular -> regularSeason
    JacketsView.Playoffs -> playoffs
}

fun JacketsSummary.opponentsFor(view: JacketsView): Map<String, JacketsTotals> = when (view) {
    JacketsView.Combined -> byOpponent
    JacketsView.Regular -> byOpponentRegularSeason.orEmpty()
    JacketsView.Playoffs -> byOpponentPlayoffs.orEmpty()
}

fun attendedOpponentGames(games: Collection<JacketsGame>, opponent: String, view: JacketsView): List<JacketsGame> =
    games.asSequence()
        .filter { it.attendanceStatus == "attended" && it.opponent.equals(opponent, ignoreCase = true) }
        .filter { view == JacketsView.Combined || it.gameType == (if (view == JacketsView.Regular) 2 else 3) }
        .sortedWith(compareBy<JacketsGame> { it.gameDate }.thenBy { it.startTimeUtc }.thenBy { it.id })
        .toList()

fun attendedSeasonGames(games: Collection<JacketsGame>, season: Int, view: JacketsView): List<JacketsGame> =
    games.asSequence()
        .filter { it.season == season && it.attendanceStatus == "attended" }
        .filter { view == JacketsView.Combined || it.gameType == (if (view == JacketsView.Regular) 2 else 3) }
        .distinctBy { it.id }
        .sortedWith(compareByDescending<JacketsGame> { it.gameDate }
            .thenByDescending { it.startTimeUtc }.thenByDescending { it.id })
        .toList()

fun finalizedGameStats(stats: JacketsGameStats?): JacketsGameStats? = stats?.takeIf {
    it.fetchedAt != null && (it.result == "W" || it.result == "L" || it.result == "OTL")
}

fun gameScore(stats: JacketsGameStats?): String? = finalizedGameStats(stats)?.let {
    if (it.goalsFor != null && it.goalsAgainst != null) "${it.goalsFor}–${it.goalsAgainst}"
    else null
}

fun seasonId(year: Int): Int = year * 10000 + year + 1

fun currentSeasonStartYear(clock: Clock = Clock.systemUTC()): Int {
    val today = LocalDate.now(clock)
    return if (today.monthValue >= 7) today.year else today.year - 1
}

fun seasonLabel(season: Int): String {
    val year = season / 10000
    return "$year–${(year + 1).toString().takeLast(2)}"
}

fun attendanceLabel(game: JacketsGame): String = when (game.attendanceStatus) {
    "going" -> "Going"
    "attended" -> if (game.statsAvailable) "Attended" else "Attended · awaiting final stats"
    else -> "Not selected"
}

fun filterGames(
    games: List<JacketsGame>,
    view: JacketsView,
    opponent: String,
    fromDate: String,
    toDate: String,
    attendance: String?,
    showOnlyAttended: Boolean = false
): List<JacketsGame> = games.filter { game ->
    (view == JacketsView.Combined || game.gameType == (if (view == JacketsView.Regular) 2 else 3)) &&
        (opponent.isBlank() || game.opponent.contains(opponent.trim(), ignoreCase = true)) &&
        (fromDate.isBlank() || game.gameDate >= fromDate.trim()) &&
        (toDate.isBlank() || game.gameDate <= toDate.trim()) &&
        (attendance == null || (game.attendanceStatus ?: "none") == attendance) &&
        (!showOnlyAttended || game.attendanceStatus == "attended")
}
