package com.alex.remihub.agent

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class CodexUsageState(
    val days: Int = 30, val quota: CodexQuota? = null, val summary: CodexSummary? = null,
    val configuration: List<CodexStageConfiguration>? = null,
    val executions: List<CodexExecution> = emptyList(), val executionTotal: Int = 0,
    val cardExecutions: List<CodexExecution> = emptyList(), val cardExecutionTotal: Int = 0,
    val cardId: String? = null, val loading: Boolean = false, val quotaLoading: Boolean = false,
    val loadingMore: Boolean = false,
    val error: String? = null, val quotaError: String? = null, val configurationError: String? = null,
    val stale: Boolean = false, val loadedDays: Int? = null,
    val periodStart: String? = null, val periodEnd: String? = null
)

class CodexUsageViewModel : ViewModel() {
    private val repository = AgentRepository()
    private val mutable = MutableStateFlow(CodexUsageState())
    val state = mutable.asStateFlow()
    private var generation = 0

    fun refresh(days: Int = mutable.value.days, cardId: String? = mutable.value.cardId) {
        require(days in setOf(7, 30, 90, 365))
        val version = ++generation
        val end = Instant.now()
        val from = end.minus(days.toLong(), ChronoUnit.DAYS).toString()
        val to = end.toString()
        mutable.value = mutable.value.copy(days = days, cardId = cardId, loading = true,
            quotaLoading = true, error = null, stale = true)
        viewModelScope.launch {
            try {
                val summary = repository.usageSummary(from, to)
                val executions = initialExecutions(from, to, null)
                val cardPage = cardId?.let { initialExecutions(from, to, it) }
                if (version == generation) mutable.value = mutable.value.copy(summary = summary,
                    executions = executions.first, executionTotal = executions.second,
                    cardExecutions = cardPage?.first.orEmpty(), cardExecutionTotal = cardPage?.second ?: 0,
                    loadedDays = days, periodStart = from, periodEnd = to, stale = false)
            } catch (error: Throwable) {
                if (version == generation) mutable.value = mutable.value.copy(error = repository.userMessage(error), stale = true)
            } finally {
                if (version == generation) mutable.value = mutable.value.copy(loading = false)
            }
        }
        viewModelScope.launch {
            try { val quota = repository.quota(); if (version == generation) mutable.value = mutable.value.copy(quota = quota, quotaError = null) }
            catch (error: Throwable) { if (version == generation) mutable.value = mutable.value.copy(quotaError = repository.userMessage(error)) }
            finally { if (version == generation) mutable.value = mutable.value.copy(quotaLoading = false) }
        }
        viewModelScope.launch {
            try { val config = repository.configuration(); if (version == generation) mutable.value = mutable.value.copy(configuration = config, configurationError = null) }
            catch (error: Throwable) { if (version == generation) mutable.value = mutable.value.copy(configurationError = repository.userMessage(error)) }
        }
    }

    private suspend fun initialExecutions(from: String, to: String, cardId: String?): Pair<List<CodexExecution>, Int> {
        val rows = mutableListOf<CodexExecution>()
        var total = 0
        do {
            val page = repository.executions(from, to, cardId, rows.size)
            total = page.total
            rows += page.items
            if (page.items.isEmpty()) break
        } while (rows.size < total && rows.size < 1_000)
        return rows to total
    }

    fun loadMore(card: Boolean = false) {
        val current = mutable.value
        val from = current.periodStart ?: return
        val to = current.periodEnd ?: return
        val offset = if (card) current.cardExecutions.size else current.executions.size
        val total = if (card) current.cardExecutionTotal else current.executionTotal
        if (current.loadingMore || offset >= total || offset >= 100_000) return
        val version = generation
        mutable.value = current.copy(loadingMore = true)
        viewModelScope.launch {
            try {
                val page = repository.executions(from, to, if (card) current.cardId else null, offset)
                if (version == generation) mutable.value = if (card) mutable.value.copy(
                    cardExecutions = mutable.value.cardExecutions + page.items, cardExecutionTotal = page.total)
                else mutable.value.copy(executions = mutable.value.executions + page.items, executionTotal = page.total)
            } catch (error: Throwable) {
                if (version == generation) mutable.value = mutable.value.copy(error = repository.userMessage(error), stale = true)
            } finally {
                if (version == generation) mutable.value = mutable.value.copy(loadingMore = false)
            }
        }
    }
}
