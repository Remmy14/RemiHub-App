package com.alex.remihub.agent

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException

data class HomeQuotaState(
    val quota: CodexQuota? = null,
    val error: String? = null,
    val loading: Boolean = false,
    val sampleNow: Instant? = null
)

class CodexHomeQuotaViewModel : ViewModel() {
    private val repository = AgentRepository()
    private val mutable = MutableStateFlow(HomeQuotaState())
    val state = mutable.asStateFlow()
    fun refresh() {
        if (mutable.value.loading) return
        mutable.value = mutable.value.copy(loading = true, error = null)
        viewModelScope.launch {
            try { mutable.value = mutable.value.copy(quota = repository.quota(), error = null) }
            catch (error: Exception) {
                if (error is CancellationException) throw error
                mutable.value = mutable.value.copy(error = repository.userMessage(error))
            }
            finally { mutable.value = mutable.value.copy(loading = false) }
        }
    }
}

@Composable
fun CodexHomeQuotaCard(userId: String, qaState: HomeQuotaState?, onOpen: () -> Unit,
    qaOnRetry: () -> Unit = {}) {
    if (qaState != null) {
        WeeklyQuotaCard(qaState.quota, qaState.error, qaState.loading,
            LocalPacePreference.current, onOpen, qaOnRetry, qaState.sampleNow)
    } else {
        val model: CodexHomeQuotaViewModel = viewModel(key = "codex-home-$userId")
        val state by model.state.collectAsState()
        LaunchedEffect(model) {
            if (state.quota == null && state.error == null && !state.loading) model.refresh()
        }
        WeeklyQuotaCard(state.quota, state.error, state.loading,
            LocalPacePreference.current, onOpen, model::refresh)
    }
}
