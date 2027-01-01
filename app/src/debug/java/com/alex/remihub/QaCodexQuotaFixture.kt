package com.alex.remihub

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.alex.remihub.agent.CodexQuota
import com.alex.remihub.agent.CodexQuotaBucket
import com.alex.remihub.agent.CodexQuotaWindow
import com.alex.remihub.agent.CodexUsageContent
import com.alex.remihub.agent.CodexUsageState
import com.alex.remihub.agent.CodexSummary
import com.alex.remihub.agent.CodexTokenAccounting
import com.alex.remihub.agent.CodexTokenAggregate
import com.alex.remihub.agent.CodexExecution
import com.alex.remihub.agent.CodexStageConfiguration
import com.alex.remihub.agent.AgentSectionTabs
import com.alex.remihub.agent.LocalPacePreference
import com.alex.remihub.agent.PacePreferenceSource
import com.alex.remihub.agent.PacePreferenceState
import com.alex.remihub.auth.AuthenticatedUser
import com.alex.remihub.challenges.ChallengeRepository
import com.alex.remihub.challenges.ChallengeScreen
import com.alex.remihub.challenges.ChallengeViewModel
import com.alex.remihub.settings.ModuleConfig
import com.alex.remihub.settings.ModuleSettings
import com.alex.remihub.settings.ModuleSettingsStore
import com.alex.remihub.settings.SettingsScreen
import com.alex.remihub.settings.TileOrderScreen
import com.google.gson.JsonObject
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map

private val scenarios = listOf("Populated", "Over", "On", "Stale", "Unavailable", "Failed", "Empty", "Expired", "Loading", "Recovery")
private const val QA_HOME = "qa_home"
private const val QA_DETAIL = "qa_detail"
private const val QA_SERVICE = "qa_service"
private const val QA_SETTINGS = "qa_settings"
private const val QA_TILES = "qa_tiles"
private const val QA_CHALLENGE = "qa_fitness_challenges"

internal fun qaCodexDefaultModules() = listOf(
    ModuleConfig(Screen.Agent.route, "Agent", R.drawable.agent_icon, 0),
    ModuleConfig(Screen.ServiceHealth.route, "Service Health", R.drawable.service_health_icon, 1),
    ModuleConfig(Screen.Challenges.route, "Fitness Challenges", R.drawable.challenges_icon, 2),
    ModuleConfig(Screen.Settings.route, "Settings", R.drawable.settings_icon, 3)
)

@Composable
internal fun QaCodexHomeEntry(onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text("Synthetic QA · Fitness Challenges and Codex") }
}

private class QaPaceSource : PacePreferenceSource {
    private val mutable = MutableStateFlow(PacePreferenceState(confirmed = true, legacyCandidate = 4))
    override val state: StateFlow<PacePreferenceState> = mutable
    override suspend fun refresh() { /* Synthetic confirmed state persists across navigation. */ }
    override suspend fun save(points: Int, importIfUnset: Boolean): Int? {
        require(points in 0..100)
        if (importIfUnset && mutable.value.isSet) return null
        mutable.value = mutable.value.copy(points = points, confirmed = true, isSet = true,
            legacyCandidate = null, error = null)
        return mutable.value.points
    }
}

private class QaTileStore : ModuleSettingsStore {
    private val mutable = MutableStateFlow<List<ModuleSettings>>(emptyList())
    override fun getModuleSettings(defaultModules: List<ModuleConfig>) = mutable.map { saved ->
        val byRoute = saved.associateBy { it.route }
        defaultModules.map { byRoute[it.route] ?: ModuleSettings(it.route, it.visible, it.defaultOrder) }
    }
    override suspend fun saveModuleSettings(settings: List<ModuleSettings>) { mutable.value = settings }
}

/** All data and navigation below this exact-build route are synthetic. */
@Composable
internal fun QaCodexQuotaFixtureScreen(onBack: () -> Unit, onSignOut: () -> Unit) {
    val nav = rememberNavController()
    val pace = remember { QaPaceSource() }
    val tiles = remember { QaTileStore() }
    val paceState by pace.state.collectAsState()
    var scenario by remember { mutableStateOf("Populated") }
    var sampleTime by remember { mutableStateOf(Instant.now()) }
    var days by remember { mutableStateOf(30) }
    val modules = remember { qaCodexDefaultModules() }
    val qaUser = remember { AuthenticatedUser("synthetic-qa-member", "", null, "member", emptyList()) }
    CompositionLocalProvider(LocalPacePreference provides paceState) {
        NavHost(navController = nav, startDestination = QA_HOME) {
            composable(QA_HOME) {
                MainScreen(navController = nav, defaultModules = modules, userId = qaUser.id,
                    qaStore = tiles, qaCompactHeader = true,
                    qaControls = {
                        QaStateControls(scenario, onLeave = onBack) { selected ->
                            scenario = selected; sampleTime = Instant.now()
                        }
                    },
                    onNavigate = { route -> nav.navigate(when (route) {
                        Screen.Settings.route -> QA_SETTINGS
                        Screen.ServiceHealth.route -> QA_SERVICE
                        Screen.Challenges.route -> QA_CHALLENGE
                        else -> QA_DETAIL
                    }) })
            }
            composable(QA_CHALLENGE) {
                val context = androidx.compose.ui.platform.LocalContext.current
                val fixture = remember { QaChallengeFixture(context, startStoredWhenFresh = true) }
                var revision by remember { mutableStateOf(0) }
                androidx.compose.runtime.key(revision) {
                    val vm = remember { ChallengeViewModel(ChallengeRepository(fixture.service())) }
                    val challengeState by vm.ui.collectAsState()
                    Column {
                        QaChallengeControls(
                            state = challengeState,
                            onBack = { nav.popBackStack() },
                            onEmpty = { fixture.resetToEmpty(); revision++ },
                            onStored = { fixture.resetToStored(); revision++ },
                            onRestart = { revision++ }
                        )
                        Box(Modifier.weight(1f)) {
                            ChallengeScreen(qaUser, vm, qaInitialWeight = "200.00")
                        }
                    }
                }
            }
            composable(QA_DETAIL) {
                var section by remember { mutableStateOf("cards") }
                Column {
                    TextButton(onClick = { nav.popBackStack() }) { Text("‹ Synthetic home") }
                    AgentSectionTabs(section) { section = it }
                    if (section == "usage") {
                        QaStateControls(scenario) { selected -> scenario = selected; sampleTime = Instant.now() }
                        Box(modifier = Modifier.weight(1f)) {
                            CodexUsageContent(syntheticDetailState(scenario, sampleTime, days),
                                onRefresh = { scenario = "Recovery"; sampleTime = Instant.now() },
                                onDaysChange = { days = it }, sampleNow = sampleTime)
                        }
                    } else {
                        Text("Synthetic Agent ${section.replaceFirstChar { it.uppercase() }} · select Codex Usage",
                            modifier = Modifier.padding(16.dp))
                    }
                }
            }
            composable(QA_SERVICE) {
                Column {
                    TextButton(onClick = { nav.popBackStack() }) { Text("‹ Synthetic home") }
                    Text("Service Health · synthetic launcher check", modifier = Modifier.padding(16.dp))
                }
            }
            composable(QA_SETTINGS) {
                SettingsScreen(authenticatedUser = qaUser, onSignOut = onSignOut,
                    onTileOrderClick = { nav.navigate(QA_TILES) }, onPoolMonitorClick = {},
                    canUsePool = false, onAboutClick = {}, onPortalClick = {}, onUserManagementClick = {},
                    pacePreferences = pace, qaDisplayLabel = "QA review account")
            }
            composable(QA_TILES) { TileOrderScreen(modules, modules, qaStore = tiles) }
        }
    }
}

private fun syntheticDetailState(scenario: String, now: Instant, days: Int = 30): CodexUsageState {
    val quota = syntheticQuota(scenario, now)
    val empty = scenario == "Empty" || scenario == "Loading"
    val rows = if (empty) emptyList() else (1..3).map { index ->
        CodexExecution(runId = "synthetic-run-$index", attemptCount = 1,
            turnId = "synthetic-turn-$index", cardId = "synthetic-card-$index", cardRevision = index,
            stage = listOf("planning", "implementation", "review")[index - 1], reviewAttempt = null,
            configuredModel = "qa-model", actualModel = "qa-model", reasoningEffort = "medium",
            inputTokens = 1_200, outputTokens = 400, cachedInputTokens = 300,
            reasoningTokens = 100, totalTokens = 1_600, usageStatus = "available",
            usageSource = "synthetic-local-qa", startedAt = null, finishedAt = null,
            recordedAt = now.minusSeconds(index.toLong() * 86_400L).toString())
    }
    val total = CodexTokenAggregate(rows.size, rows.size, 0,
        rows.size.toLong() * 1_200L, rows.size.toLong() * 400L,
        rows.size.toLong() * 300L, rows.size.toLong() * 100L,
        rows.size.toLong() * 1_600L, null, null, null, null)
    val byStage = rows.map { row -> total.copy(executionCount = 1, availableCount = 1,
        inputTokens = 1_200, outputTokens = 400, cachedInputTokens = 300,
        reasoningTokens = 100, totalTokens = 1_600, stage = row.stage) }
    val summary = if (empty) null else CodexSummary(now.minusSeconds(days.toLong() * 86_400L).toString(),
        now.toString(), CodexTokenAccounting(total, byStage, emptyList(),
            listOf(total.copy(actualModel = "qa-model"))))
    val configuration = if (empty) emptyList() else listOf(
        CodexStageConfiguration("planning", "available", "qa-model", "medium", null, null,
            "qa-model", "medium", now.toString(), now.toString()),
        CodexStageConfiguration("implementation", "available", "qa-model", "medium", null, null,
            "qa-model", "medium", now.toString(), now.toString()))
    return CodexUsageState(days = days, quota = quota,
        quotaError = if (scenario == "Failed") "Synthetic collector failure" else null,
        quotaLoading = scenario == "Loading", loading = scenario == "Loading", summary = summary,
        executions = rows, executionTotal = rows.size, configuration = configuration,
        loadedDays = if (empty) null else days,
        periodStart = summary?.periodStart, periodEnd = summary?.periodEnd)
}

@Composable
private fun QaStateControls(scenario: String, onLeave: (() -> Unit)? = null,
    onSelect: (String) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("Synthetic QA · $scenario", style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f))
            if (onLeave != null) TextButton(onClick = onLeave) { Text("Leave QA") }
        }
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            scenarios.forEach { name ->
                FilterChip(selected = scenario == name, onClick = { onSelect(name) }, label = { Text(name) })
            }
        }
    }
}

internal fun syntheticQuota(scenario: String, now: Instant): CodexQuota? {
    if (scenario == "Loading") return null
    val stale = scenario == "Stale"
    val failed = scenario == "Failed"
    val expired = scenario == "Expired"
    val unavailable = scenario == "Unavailable"
    val used = when (scenario) { "Over" -> 30; "On" -> 25; else -> 13 }
    val credits = JsonObject().apply { addProperty("balance", "3") }
    val buckets = if (scenario == "Empty") emptyList() else listOf(
        CodexQuotaBucket("synthetic-codex", "QA allowance",
            null, "QA example", listOf(
                CodexQuotaWindow("weekly", used, 100 - used, 10_080,
                    now.plusSeconds(if (expired) -60L else 6L * 24 * 3600).toString(),
                    if (unavailable) "unavailable" else "available"),
                CodexQuotaWindow("five_hour", 18, 82, 300,
                    now.plusSeconds(if (expired) -60L else 255L * 60).toString(), "available"),
                CodexQuotaWindow("unavailable", null, null, null, null, "unavailable")
            ), credits),
        CodexQuotaBucket("synthetic-second", "Synthetic second allowance with a deliberately long repeated title",
            null, "QA example", listOf(
                CodexQuotaWindow("weekly", 28, 72, 10_080,
                    now.plusSeconds(if (expired) -60L else 6L * 24 * 3600).toString(), "available")
            ), null)
    )
    return CodexQuota(
        status = if (failed) "collection_failed" else if (stale) "stale" else if (unavailable) "unavailable" else "available",
        source = "synthetic-local-qa", collectedAt = (if (stale || failed) now.minusSeconds(961) else now).toString(),
        lastAttemptAt = if (failed) now.toString() else null,
        errorCode = if (failed) "synthetic_failure" else null,
        accountId = null, freshnessSeconds = if (stale || failed) 961 else 0,
        buckets = buckets, ordinaryUsageAllowed = true, availableResetCredits = 1
    )
}

@Preview(name = "Synthetic quota · tablet", widthDp = 800, heightDp = 1000)
@Composable
fun QaCodexQuotaTabletPreview() {
    val nav = rememberNavController()
    val tiles = remember { QaTileStore() }
    val modules = remember { qaCodexDefaultModules() }
    MaterialTheme {
        CompositionLocalProvider(LocalPacePreference provides PacePreferenceState(confirmed = true)) {
            MainScreen(navController = nav, defaultModules = modules, userId = "synthetic-preview",
                qaStore = tiles, qaCompactHeader = true,
                qaControls = { Text("Synthetic QA · Populated", modifier = Modifier.padding(16.dp)) },
                onNavigate = {})
        }
    }
}

@Preview(name = "Synthetic launcher · phone", widthDp = 393, heightDp = 852)
@Composable
fun QaCodexQuotaPhonePreview() {
    val nav = rememberNavController()
    val tiles = remember { QaTileStore() }
    MaterialTheme {
        MainScreen(navController = nav, defaultModules = qaCodexDefaultModules(),
            userId = "synthetic-preview", qaStore = tiles, qaCompactHeader = true,
            qaControls = { Text("Synthetic QA · Populated", modifier = Modifier.padding(16.dp)) },
            onNavigate = {})
    }
}

@Preview(name = "Synthetic stale quota · tablet", widthDp = 800, heightDp = 1000)
@Composable
fun QaCodexStaleTabletPreview() {
    val now = remember { Instant.parse("2026-12-30T12:00:00Z") }
    MaterialTheme {
        CompositionLocalProvider(LocalPacePreference provides PacePreferenceState(confirmed = true)) {
            CodexUsageContent(syntheticDetailState("Stale", now), sampleNow = now)
        }
    }
}

@Preview(name = "Synthetic detail · tablet", widthDp = 800, heightDp = 1000)
@Composable
fun QaCodexDetailTabletPreview() {
    val now = remember { Instant.parse("2026-12-30T12:00:00Z") }
    MaterialTheme {
        CompositionLocalProvider(LocalPacePreference provides PacePreferenceState(confirmed = true)) {
            CodexUsageContent(syntheticDetailState("Populated", now), sampleNow = now)
        }
    }
}

@Preview(name = "Synthetic detail · phone", widthDp = 393, heightDp = 852)
@Composable
fun QaCodexDetailPhonePreview() {
    val now = remember { Instant.parse("2026-12-30T12:00:00Z") }
    MaterialTheme {
        CompositionLocalProvider(LocalPacePreference provides PacePreferenceState(confirmed = true)) {
            CodexUsageContent(syntheticDetailState("Populated", now), sampleNow = now)
        }
    }
}

@Preview(name = "Synthetic Settings · tablet", widthDp = 800, heightDp = 1000)
@Composable
fun QaCodexSettingsTabletPreview() {
    val source = remember { QaPaceSource() }
    MaterialTheme {
        SettingsScreen(AuthenticatedUser("synthetic-preview", "", null, "member", emptyList()),
            onSignOut = {}, onTileOrderClick = {}, onPoolMonitorClick = {}, canUsePool = false,
            onAboutClick = {}, onPortalClick = {}, onUserManagementClick = {},
            pacePreferences = source, qaDisplayLabel = "QA review account")
    }
}
