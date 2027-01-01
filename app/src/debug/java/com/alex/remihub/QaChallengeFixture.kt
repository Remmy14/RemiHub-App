package com.alex.remihub

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.alex.remihub.auth.AuthenticatedUser
import com.alex.remihub.challenges.Challenge
import com.alex.remihub.challenges.ChallengeEntry
import com.alex.remihub.challenges.ChallengeEnvelope
import com.alex.remihub.challenges.ChallengePhoto
import com.alex.remihub.challenges.ChallengeRepository
import com.alex.remihub.challenges.ChallengeScreen
import com.alex.remihub.challenges.ChallengeService
import com.alex.remihub.challenges.ChallengeUiState
import com.alex.remihub.challenges.ChallengeViewModel
import com.alex.remihub.challenges.Weighin
import com.alex.remihub.challenges.WeightConsent
import com.alex.remihub.challenges.WeightHistory
import com.google.gson.Gson
import com.google.gson.JsonObject
import okhttp3.MultipartBody

private const val QA_CHALLENGE_ID = "synthetic-biggest-loser"
private const val QA_MEMBER_ID = "synthetic-qa-member"
private const val QA_CHECKIN_DATE = "2026-12-30"
internal const val QA_PHONE_PREFERENCES = "qa_biggest_loser_phone_preview"

/** Each fixture has its own synthetic values; a new service reads them after process restart. */
internal class QaChallengeFixture(
    context: Context,
    preferenceName: String = "qa_biggest_loser_fixture",
    startStoredWhenFresh: Boolean = false
) {
    private val preferences = context.getSharedPreferences(preferenceName, Context.MODE_PRIVATE)

    init {
        if (startStoredWhenFresh && !preferences.contains("initialized")) {
            val edit = preferences.edit().putBoolean("initialized", true)
            if (preferences.all.isEmpty()) {
                edit.putString("date", QA_CHECKIN_DATE).putString("weight", "200.00")
            }
            check(edit.commit()) { "Synthetic starting state was not saved" }
        }
    }

    private fun stored(): Weighin? = preferences.getString("weight", null)?.toDoubleOrNull()?.let { weight ->
        Weighin("synthetic-checkin-1", preferences.getString("date", QA_CHECKIN_DATE) ?: QA_CHECKIN_DATE, weight)
    }

    private fun storedConsent() = WeightConsent(
        sharePercentage = preferences.getBoolean("share_percentage", true),
        shareCurrentWeight = preferences.getBoolean("share_current_weight", false),
        shareAbsoluteChange = preferences.getBoolean("share_absolute_change", false)
    )

    fun service(): QaChallengeService = QaChallengeService(
        saved = stored(), initialConsent = storedConsent(),
        persist = { row ->
            check(preferences.edit().putBoolean("initialized", true).putString("date", row.date)
                .putString("weight", row.weight.toString()).commit()) { "Synthetic check-in was not saved" }
        },
        persistConsent = { consent ->
            preferences.edit().putBoolean("initialized", true)
                .putBoolean("share_percentage", consent.sharePercentage)
                .putBoolean("share_current_weight", consent.shareCurrentWeight)
                .putBoolean("share_absolute_change", consent.shareAbsoluteChange).commit()
        }
    )

    fun resetToEmpty() {
        check(preferences.edit().clear().putBoolean("initialized", true).commit()) {
            "Synthetic empty state was not saved"
        }
    }
    fun resetToStored() {
        check(preferences.edit().clear().putBoolean("initialized", true)
            .putString("date", QA_CHECKIN_DATE).putString("weight", "200.00").commit()) {
            "Synthetic stored state was not saved"
        }
    }
}

internal fun qaChallengeStateLabels(state: ChallengeUiState): Pair<String, String> {
    val history = state.history
    if (state.loading || state.detail == null || history == null) {
        val suffix = if (state.error == null) "Loading check-ins" else "Check-ins unavailable"
        return "Biggest Loser · $suffix" to "Sharing: unavailable"
    }
    val count = history.weighins.size
    val checkins = when (count) { 0 -> "No check-ins"; 1 -> "1 check-in"; else -> "$count check-ins" }
    val consent = history.consent
    val mode = when {
        !consent.sharePercentage -> "Private"
        consent.shareCurrentWeight && consent.shareAbsoluteChange -> "Weight + change shared"
        consent.shareCurrentWeight -> "Weight shared"
        consent.shareAbsoluteChange -> "Change shared"
        else -> "Percentage only"
    }
    val status = if (count == 0 && mode == "Percentage only") checkins else "$checkins · $mode"
    val change = if (consent.shareAbsoluteChange) " · change on" else ""
    return "${state.detail.name} · $status" to
        "Sharing: percentage ${if (consent.sharePercentage) "on" else "off"} · weight ${if (consent.shareCurrentWeight) "on" else "off"}$change"
}

@Composable
internal fun QaChallengeControls(state: ChallengeUiState, onBack: () -> Unit, onEmpty: () -> Unit, onStored: () -> Unit,
    onRestart: () -> Unit) {
    val (checkins, sharing) = qaChallengeStateLabels(state)
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Synthetic QA · masked member", modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall)
            TextButton(onClick = onBack) { Text("Back to launcher") }
        }
        Text(checkins, style = MaterialTheme.typography.titleMedium)
        Text(sharing, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Local data · Scroll to Your progress to record a check-in.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onEmpty) { Text("Start empty") }
            TextButton(onClick = onStored) { Text("Existing check-in") }
        }
        TextButton(onClick = onRestart) { Text("Restart screen") }
    }
}

/** The only route to this service is the existing exact-build QA gate. It never constructs an HTTP client. */
internal class QaChallengeService(
    private var saved: Weighin? = null,
    private val persist: (Weighin) -> Unit = {},
    initialConsent: WeightConsent = WeightConsent(sharePercentage = true),
    private val persistConsent: (WeightConsent) -> Boolean = { true }
) : ChallengeService {
    private val gson = Gson()
    private var sharing = if (initialConsent.sharePercentage) initialConsent else WeightConsent()

    internal fun snapshotDetail(): Challenge {
        val mine = if (saved == null || !sharing.sharePercentage) "" else {
            val current = if (sharing.shareCurrentWeight) """, "current_weight_lb":${saved!!.weight}""" else ""
            val change = if (sharing.shareAbsoluteChange) """, "absolute_change_lb":0.0""" else ""
            """,{"user_id":"$QA_MEMBER_ID","display_name":"Masked member","percentage_lost":0.0$current$change}"""
        }
        // Omitting photos from both ranking rows reproduces the backend's unshared-photo payload.
        val json = """{"id":"$QA_CHALLENGE_ID","name":"Biggest Loser","description":"A private weekly check-in challenge.","challenge_type":"percentage_weight_loss","start_date":"2026-12-01","deadline":"2027-12-31","weekly_checkin_day":2,"target_weight_loss_percent":5.0,"status":"active","today":"$QA_CHECKIN_DATE","participants":[{"user_id":"$QA_MEMBER_ID","display_name":"Masked member","email":"masked@example.test"},{"user_id":"synthetic-other","display_name":"Another participant with a deliberately long display name","email":"other@example.test"}],"rankings":[{"user_id":"synthetic-other","display_name":"Another participant with a deliberately long display name","percentage_lost":0.0}$mine]}"""
        return gson.fromJson(json, Challenge::class.java)
    }

    override suspend fun list() = ChallengeEnvelope(true, listOf(snapshotDetail()))
    override suspend fun detail(id: String): ChallengeEnvelope<Challenge> {
        require(id == QA_CHALLENGE_ID)
        return ChallengeEnvelope(true, snapshotDetail())
    }
    internal fun snapshotHistory(): WeightHistory {
        val row = saved?.let { """{"id":"${it.id}","checkin_date":"${it.date}","weight_lb":${it.weight}}""" }
        val json = """{"weighins":[${row.orEmpty()}],"consent":${gson.toJson(sharing)},"percentage_lost":${if (row == null) "null" else "0.0"},"checkin_status":"${if (row == null) "due" else "recorded"}"}"""
        return gson.fromJson(json, WeightHistory::class.java)
    }
    override suspend fun weighins(id: String): ChallengeEnvelope<WeightHistory> {
        require(id == QA_CHALLENGE_ID)
        return ChallengeEnvelope(true, snapshotHistory())
    }
    override suspend fun createWeighin(id: String, body: JsonObject): ChallengeEnvelope<Weighin> {
        require(id == QA_CHALLENGE_ID && saved == null)
        val date = body.get("checkin_date").asString
        val weight = body.get("weight_lb").asDouble
        require(date == QA_CHECKIN_DATE && weight > 0.0 && weight <= 1000.0)
        val row = Weighin("synthetic-checkin-1", date, weight)
        persist(row)
        saved = row
        return ChallengeEnvelope(true, row)
    }
    override suspend fun updateWeighin(id: String, weighin: String, body: JsonObject): ChallengeEnvelope<Weighin> {
        require(id == QA_CHALLENGE_ID && saved?.id == weighin)
        val row = Weighin(weighin, body.get("checkin_date").asString, body.get("weight_lb").asDouble)
        persist(row)
        saved = row
        return ChallengeEnvelope(true, row)
    }

    private fun unavailable(): Nothing = error("Synthetic QA action is unavailable")
    override suspend fun create(body: JsonObject): ChallengeEnvelope<Challenge> = unavailable()
    override suspend fun update(id: String, body: JsonObject): ChallengeEnvelope<Challenge> = unavailable()
    override suspend fun participants(id: String, body: JsonObject): ChallengeEnvelope<Challenge> = unavailable()
    override suspend fun entries(id: String, limit: Int, offset: Int): ChallengeEnvelope<List<ChallengeEntry>> = unavailable()
    override suspend fun createEntry(id: String, body: JsonObject): ChallengeEnvelope<ChallengeEntry> = unavailable()
    override suspend fun updateEntry(id: String, entry: String, body: JsonObject): ChallengeEnvelope<ChallengeEntry> = unavailable()
    override suspend fun deleteEntry(id: String, entry: String) = unavailable()
    override suspend fun uploadEntryPhoto(id: String, entry: String, file: MultipartBody.Part): ChallengeEnvelope<ChallengePhoto> = unavailable()
    override suspend fun deleteEntryPhoto(id: String, entry: String, photo: String) = unavailable()
    override suspend fun deleteWeighin(id: String, weighin: String) = unavailable()
    override suspend fun consent(id: String, body: WeightConsent): ChallengeEnvelope<WeightConsent> {
        require(id == QA_CHALLENGE_ID)
        val next = if (body.sharePercentage) body else WeightConsent()
        check(persistConsent(next)) { "Synthetic sharing change was not saved" }
        sharing = next
        return ChallengeEnvelope(true, next)
    }
    override suspend fun uploadWeighinPhoto(id: String, weighin: String, file: MultipartBody.Part): ChallengeEnvelope<ChallengePhoto> = unavailable()
    override suspend fun shareWeighinPhoto(id: String, weighin: String, photo: String, body: JsonObject): ChallengeEnvelope<JsonObject> = unavailable()
    override suspend fun deleteWeighinPhoto(id: String, weighin: String, photo: String) = unavailable()
}

@Preview(name = "Biggest Loser · stored single · tablet", widthDp = 800, heightDp = 1000)
@Composable
fun QaBiggestLoserTabletPreview() {
    val service = remember { QaChallengeService(Weighin("synthetic-checkin-1", QA_CHECKIN_DATE, 200.0)) }
    val vm = remember {
        val detail = service.snapshotDetail()
        ChallengeViewModel(ChallengeRepository(service), ChallengeUiState(
            list = listOf(detail), selectedId = detail.id, detail = detail, history = service.snapshotHistory()
        ))
    }
    MaterialTheme {
        ChallengeScreen(AuthenticatedUser(QA_MEMBER_ID, "", null, "member", emptyList()), vm,
            qaInitialWeight = "200.00")
    }
}

@Preview(name = "Biggest Loser · persistent phone", widthDp = 393, heightDp = 852)
@Composable
fun QaBiggestLoserPhonePreview() {
    val context = LocalContext.current
    val fixture = remember(context) { QaChallengeFixture(context, QA_PHONE_PREFERENCES) }
    val service = remember(fixture) { fixture.service() }
    val vm = remember(service) { ChallengeViewModel(ChallengeRepository(service)) }
    val launchHasSavedRow = remember(service) { service.snapshotHistory().weighins.isNotEmpty() }
    val launchPid = remember(service) { android.os.Process.myPid() }
    MaterialTheme {
        Column(Modifier.fillMaxSize()) {
            Text("PID $launchPid · At launch: ${if (launchHasSavedRow) "saved row" else "no saved row"}",
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Box(Modifier.weight(1f)) {
                ChallengeScreen(AuthenticatedUser(QA_MEMBER_ID, "", null, "member", emptyList()), vm,
                    qaInitialWeight = "200.00")
            }
        }
    }
}
