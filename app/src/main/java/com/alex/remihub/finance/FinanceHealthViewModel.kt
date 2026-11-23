package com.alex.remihub.finance

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant

private val Context.financeHealthDataStore by preferencesDataStore("finance_health_run")
private val runIdKey = stringPreferencesKey("execution_id")
private val userIdKey = stringPreferencesKey("user_id")
private val nonPollableRetryAtKey = longPreferencesKey("non_pollable_retry_at_millis")
private const val NON_POLLABLE_RETRY_DELAY_MILLIS = 5 * 60 * 1000L

/** Called inside DataStore.edit so ownership is checked in the same transaction as removal. */
internal fun MutablePreferences.clearFinanceRunForUser(userId: String): Boolean {
    if (this[userIdKey] != userId) return false
    remove(runIdKey)
    remove(userIdKey)
    remove(nonPollableRetryAtKey)
    return true
}

data class FinanceHealthUiState(
    val assessment: FinanceHealthAssessment? = null,
    val manualPreflightAt: String? = null,
    val monitoring: FinanceMonitoring? = null,
    val directory: List<FinanceDirectoryAccount> = emptyList(),
    val snapshot: FinanceSummary? = null,
    val loading: Boolean = false,
    val refreshing: Boolean = false,
    val preflightError: String? = null,
    val monitoringError: String? = null,
    val directoryError: String? = null,
    val snapshotError: String? = null,
    val verification: FinanceVerificationExecution? = null,
    val verificationBusy: Boolean = false,
    val nonPollableRunActive: Boolean = false,
    val nonPollableRetryAtMillis: Long? = null,
    val verificationError: String? = null,
    val dashboardOutdated: Boolean = false,
    val savedRunId: String? = null,
    val runRestorePending: Boolean = true,
    val runRestoreError: String? = null,
    val accountSaving: Boolean = false,
    val accountError: String? = null,
    val accountSaved: Boolean = false
)

internal enum class VerificationSubmission { RESTORING, BUSY, NON_POLLABLE_ACTIVE, RESUME, START }

internal fun verificationSubmission(
    state: FinanceHealthUiState, nowMillis: Long = System.currentTimeMillis()
): VerificationSubmission = when {
    state.runRestorePending -> VerificationSubmission.RESTORING
    state.verificationBusy -> VerificationSubmission.BUSY
    state.nonPollableRetryAtMillis?.let { nowMillis < it } == true -> VerificationSubmission.NON_POLLABLE_ACTIVE
    state.savedRunId != null -> VerificationSubmission.RESUME
    else -> VerificationSubmission.START
}

internal fun nonPollableRetryAt(execution: FinanceVerificationExecution, nowMillis: Long): Long =
    maxOf(nowMillis + NON_POLLABLE_RETRY_DELAY_MILLIS,
        execution.retryAt?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() } ?: 0L)

internal fun FinanceHealthUiState.withNonPollableRun(
    execution: FinanceVerificationExecution, retryAtMillis: Long
) = copy(
    verification = execution,
    verificationBusy = false,
    nonPollableRunActive = true,
    nonPollableRetryAtMillis = retryAtMillis,
    verificationError = null,
    dashboardOutdated = true
)

internal fun FinanceHealthUiState.afterNonPollableRefresh(nowMillis: Long): FinanceHealthUiState {
    if (nonPollableRetryAtMillis == null || nowMillis < nonPollableRetryAtMillis) return this
    return copy(nonPollableRunActive = false,
        verification = verification?.takeUnless { it.executionId == null && !it.isTerminal() })
}

internal fun FinanceHealthUiState.withRestoredRun(
    id: String?, retryAtMillis: Long?, nowMillis: Long
) = copy(runRestorePending = false, runRestoreError = null,
    nonPollableRetryAtMillis = retryAtMillis,
    nonPollableRunActive = retryAtMillis?.let { nowMillis < it } == true,
    savedRunId = id)

class FinanceHealthViewModel internal constructor(
    application: Application,
    private val source: FinanceHealthDataSource
) : AndroidViewModel(application) {
    constructor(application: Application) : this(application, FinanceHealthRepository())
    val state = MutableStateFlow(FinanceHealthUiState())
    private var loaded = false
    private var generation = 0
    private var verificationJob: Job? = null
    private var restoreJob: Job? = null
    private var signOutCleanupJob: Job? = null
    private var restoreGeneration = 0
    private var ownerId: String? = null

    fun open(userId: String) {
        if (ownerId == userId && loaded) { refresh(); return }
        if (ownerId != userId) {
            verificationJob?.cancel()
            restoreJob?.cancel()
            restoreGeneration++
            ownerId = userId
            state.value = FinanceHealthUiState()
            loaded = false
        }
        loaded = true
        refresh()
        restoreRun(userId)
    }

    fun retryRunRestoration() {
        ownerId?.let { restoreRun(it) }
    }

    fun reconcileRetryWindow() {
        state.update { it.afterNonPollableRefresh(System.currentTimeMillis()) }
    }

    private fun restoreRun(userId: String) {
        val request = ++restoreGeneration
        restoreJob?.cancel()
        state.update { it.copy(runRestorePending = true, runRestoreError = null) }
        restoreJob = viewModelScope.launch {
            try {
                signOutCleanupJob?.join()
                val saved = getApplication<Application>().financeHealthDataStore.data.first()
                if (ownerId != userId || request != restoreGeneration) return@launch
                val id = saved[runIdKey]?.takeIf { saved[userIdKey] == userId }
                val retryAt = saved[nonPollableRetryAtKey]?.takeIf { saved[userIdKey] == userId && id == null }
                state.update { it.withRestoredRun(id, retryAt, System.currentTimeMillis()) }
                // No suspension occurs between opening the gate and resuming a saved run.
                id?.let { resume(it) }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                if (ownerId == userId && request == restoreGeneration) state.update {
                    it.copy(runRestorePending = true,
                        runRestoreError = "Unable to restore saved verification status. Retry before starting a new run.")
                }
            }
        }
    }

    fun refresh(manual: Boolean = false) {
        val request = ++generation
        state.update { current -> current.afterNonPollableRefresh(System.currentTimeMillis()).copy(
            loading = current.assessment == null, refreshing = true,
            preflightError = null, monitoringError = null, directoryError = null, snapshotError = null) }
        viewModelScope.launch {
            var failed = false
            try {
                val assessment = source.preflight()
                if (request == generation) state.update { it.copy(assessment = assessment,
                    manualPreflightAt = if (manual) assessment.assessedAt else it.manualPreflightAt) }
            } catch (error: Exception) {
                failed = true
                if (request == generation) state.update { it.copy(preflightError = financeHealthError(error)) }
            }
            try {
                val monitor = source.monitoring()
                if (request == generation) state.update { it.copy(monitoring = monitor) }
            } catch (error: Exception) {
                failed = true
                if (request == generation) state.update { it.copy(monitoringError = financeHealthError(error)) }
            }
            try {
                val directory = source.directory()
                if (request == generation) state.update { it.copy(directory = directory) }
            } catch (error: Exception) {
                failed = true
                if (request == generation) state.update { it.copy(directoryError = financeHealthError(error)) }
            }
            try {
                val snapshot = source.snapshot()
                if (request == generation) state.update { it.copy(snapshot = snapshot) }
            } catch (error: Exception) {
                failed = true
                if (request == generation) state.update { it.copy(snapshotError = financeHealthError(error)) }
            }
            if (request == generation) state.update {
                it.copy(loading = false, refreshing = false,
                    dashboardOutdated = it.verificationBusy || it.nonPollableRunActive || failed)
            }
        }
    }

    fun startVerification() {
        when (verificationSubmission(state.value)) {
            VerificationSubmission.RESTORING, VerificationSubmission.BUSY,
            VerificationSubmission.NON_POLLABLE_ACTIVE -> return
            VerificationSubmission.RESUME -> { resume(requireNotNull(state.value.savedRunId)); return }
            VerificationSubmission.START -> Unit
        }
        val user = ownerId ?: return
        state.update { it.copy(verificationBusy = true, verificationError = null,
            verification = null, nonPollableRunActive = false, dashboardOutdated = true) }
        verificationJob?.cancel()
        verificationJob = viewModelScope.launch {
            try {
                handleExecution(source.startVerification(), user)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                if (ownerId == user) state.update {
                    it.copy(verificationBusy = false, verificationError = financeHealthError(error))
                }
            }
        }
    }

    private fun resume(id: String) {
        if (state.value.verificationBusy || !id.matches(Regex("[0-9a-fA-F-]{36}"))) return
        val user = ownerId ?: return
        state.update { it.copy(savedRunId = id, verificationBusy = true,
            verificationError = null, dashboardOutdated = true) }
        verificationJob?.cancel()
        verificationJob = viewModelScope.launch { poll(id, user) }
    }

    private suspend fun handleExecution(execution: FinanceVerificationExecution, user: String) {
        if (ownerId != user) return
        state.update { it.copy(verification = execution, verificationError = null) }
        if (execution.isTerminal()) {
            clearRun(user)
            if (ownerId != user) return
            state.update { it.copy(verificationBusy = false) }
            refresh()
            return
        }
        val id = execution.executionId
        if (id == null) {
            // The backend has accepted an existing scheduled run but supplied no ID to poll.
            // Persist a bounded local guard before enabling any further submission. After it
            // expires, the backend lease/cooldown still decides whether another run may start.
            val retryAt = nonPollableRetryAt(execution, System.currentTimeMillis())
            state.update { it.withNonPollableRun(execution, retryAt) }
            getApplication<Application>().financeHealthDataStore.edit {
                if (ownerId == user) {
                    it[userIdKey] = user
                    it.remove(runIdKey)
                    it[nonPollableRetryAtKey] = retryAt
                }
            }
            return
        }
        saveRun(id, user)
        poll(id, user)
    }

    private suspend fun poll(id: String, user: String) {
        while (true) {
            delay(3000)
            try {
                val execution = source.verificationRun(id)
                if (ownerId != user) return
                state.update { it.copy(verification = execution, verificationError = null) }
                if (execution.isTerminal()) {
                    clearRun(user)
                    if (ownerId != user) return
                    state.update { it.copy(verificationBusy = false) }
                    refresh()
                    return
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                if (error is retrofit2.HttpException && error.code() == 404) clearRun(user)
                if (ownerId != user) return
                state.update { it.copy(verificationBusy = false, verificationError = financeHealthError(error)) }
                return
            }
        }
    }

    private suspend fun saveRun(id: String, user: String) {
        getApplication<Application>().financeHealthDataStore.edit {
            if (ownerId == user) {
                it[userIdKey] = user
                it[runIdKey] = id
                it.remove(nonPollableRetryAtKey)
            }
        }
        if (ownerId == user) state.update { it.copy(savedRunId = id, nonPollableRunActive = false,
            nonPollableRetryAtMillis = null) }
    }

    private suspend fun clearRun(user: String) {
        getApplication<Application>().financeHealthDataStore.edit {
            it.clearFinanceRunForUser(user)
        }
        if (ownerId == user) state.update { it.copy(savedRunId = null, nonPollableRunActive = false,
            nonPollableRetryAtMillis = null) }
    }

    fun clearForSignOut(departingUser: String, onCleared: () -> Unit) {
        if (signOutCleanupJob?.isActive == true) return
        verificationJob?.cancel()
        restoreJob?.cancel()
        restoreGeneration++
        ownerId = null
        loaded = false
        state.value = FinanceHealthUiState()
        signOutCleanupJob = viewModelScope.launch {
            try {
                clearRun(departingUser)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                // Sign-out must still complete if local persistence is unavailable.
            } finally {
                // Authentication changes only after the old user's DataStore edit completes.
                onCleared()
            }
        }
    }

    fun saveAccount(id: String, patch: com.google.gson.JsonObject, onSaved: () -> Unit) {
        if (state.value.accountSaving) return
        state.update { it.copy(accountSaving = true, accountError = null, accountSaved = false) }
        viewModelScope.launch {
            try {
                val saved = source.updateAccount(id, patch)
                state.update { current -> current.copy(accountSaving = false, accountSaved = true,
                    dashboardOutdated = true,
                    directory = current.directory.map { if (it.id == saved.id) saved else it }) }
                refresh()
                onSaved()
            } catch (error: Exception) {
                state.update { it.copy(accountSaving = false, accountError = financeHealthError(error)) }
            }
        }
    }
}
