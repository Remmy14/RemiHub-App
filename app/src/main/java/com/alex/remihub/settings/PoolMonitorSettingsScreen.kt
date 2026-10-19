package com.alex.remihub.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alex.remihub.poolmonitor.PoolModeRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun PoolMonitorSettingsScreen() {
    val repository = remember { PoolModeRepository() }
    val scope = rememberCoroutineScope()
    var summerMode by remember { mutableStateOf<Boolean?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    suspend fun loadMode() {
        isLoading = true
        errorMessage = null
        try {
            summerMode = repository.getMode()
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            summerMode = null
            errorMessage = "Could not load pool mode. Try again."
        } finally {
            isLoading = false
        }
    }

    LaunchedEffect(repository) { loadMode() }

    Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
        Text("Pool Monitor", style = MaterialTheme.typography.headlineLarge)
        Spacer(modifier = Modifier.height(24.dp))
        Card(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        when (summerMode) {
                            true -> "Summer mode"
                            false -> "Winter mode"
                            null -> "Mode unavailable"
                        },
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        when (summerMode) {
                            true -> "Pool scraping is enabled."
                            false -> "Pool scraping is paused for winter."
                            null -> "Load the current mode to change it."
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Switch(
                    checked = summerMode == true,
                    enabled = summerMode != null && !isLoading && !isSaving,
                    onCheckedChange = { requestedMode ->
                        scope.launch {
                            isSaving = true
                            errorMessage = null
                            try {
                                summerMode = repository.setMode(requestedMode)
                            } catch (error: Exception) {
                                if (error is CancellationException) throw error
                                summerMode = null
                                errorMessage = "Could not save pool mode. Try again."
                            } finally {
                                isSaving = false
                            }
                        }
                    }
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text("Switch on for Summer; switch off for Winter.")
        if (isLoading || isSaving) {
            Spacer(modifier = Modifier.height(16.dp))
            CircularProgressIndicator()
        }
        errorMessage?.let { message ->
            Spacer(modifier = Modifier.height(16.dp))
            Text(message, color = MaterialTheme.colorScheme.error)
        }
        if (summerMode == null && !isLoading) {
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(onClick = { scope.launch { loadMode() } }) {
                Text("Retry")
            }
        }
    }
}
