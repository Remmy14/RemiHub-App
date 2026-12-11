package com.alex.remihub.rhstorage

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.alex.remihub.common.RetrofitClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.OffsetDateTime
import java.time.Duration

private fun newerConfig(current: WorkerConfiguration?, incoming: WorkerConfiguration): WorkerConfiguration =
    if (current == null || runCatching { OffsetDateTime.parse(incoming.serverNow) >= OffsetDateTime.parse(current.serverNow) }.getOrDefault(true)) incoming else current

@Composable
fun WorkerManagement(isAdmin: Boolean) {
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val service = RetrofitClient.rhStorageService
    var monitoring by remember { mutableStateOf<WorkerMonitoring?>(null) }
    var config by remember { mutableStateOf<WorkerConfiguration?>(null) }
    var monitorError by remember { mutableStateOf<String?>(null) }
    var configError by remember { mutableStateOf<String?>(null) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf(false) }
    var defaultDraft by remember { mutableStateOf("") }
    var boostDraft by remember { mutableStateOf("") }
    var duration by remember { mutableIntStateOf(120) }
    var durationMenu by remember { mutableStateOf(false) }

    suspend fun loadMonitoring() {
        if (loading) return
        loading = true
        try {
            val result = service.workers()
            require(result.success)
            monitoring = result.data
            config = newerConfig(config, result.data.configuration)
            monitorError = null
            configError = null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            monitorError = "Worker monitoring could not be refreshed. Last observations are shown."
        } finally {
            loading = false
        }
    }

    suspend fun mutate(request: suspend () -> WorkerEnvelope<WorkerConfiguration>, message: String) {
        if (!isAdmin || pending || config == null) return
        pending = true
        feedback = null
        actionError = null
        try {
            val result = request()
            require(result.success)
            config = result.data
            feedback = "$message Worker observations may take time to update."
            loadMonitoring()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            actionError = "Worker configuration could not be changed."
        } finally {
            pending = false
        }
    }

    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            try {
                val result = service.workerConfig()
                require(result.success)
                config = newerConfig(config, result.data)
                configError = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                configError = "Worker configuration could not be refreshed."
            }
            loadMonitoring()
            while (true) {
                delay(12_000)
                loadMonitoring()
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Worker Management", style = MaterialTheme.typography.titleLarge)
        Text("Requested concurrency and observed heartbeats are shown separately.")
        OutlinedButton(onClick = { scope.launch { loadMonitoring() } }, enabled = !loading) { Text("Refresh workers") }
        configError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        monitorError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        config?.let { value ->
            Text("Default target: ${value.defaultWorkers} · Effective target: ${value.effectiveWorkers}")
            val remaining = value.boostUntil?.let { until ->
                runCatching { Duration.between(OffsetDateTime.parse(value.serverNow), OffsetDateTime.parse(until)).seconds.coerceAtLeast(0) }.getOrNull()
            }
            Text(if (value.boostActive && remaining != null && remaining > 0)
                "Boost: ${value.boostWorkers} workers until ${value.boostUntil} (${remaining / 60} min remaining at snapshot)"
                else "Boost: inactive")
        }
        monitoring?.let { value ->
            Text(when (value.monitoringStatus) {
                "ambiguous" -> "Monitoring ambiguous: multiple daemon heartbeats; observed counts unavailable."
                "no_recent_heartbeats" -> "No recent worker heartbeats (within 45 seconds)."
                else -> "Observed daemon: ${value.observedHostname ?: "Unknown"} / PID ${value.observedDaemonPid ?: "—"}"
            })
            value.counts?.let { counts ->
                Text("Active ${counts.active} · Busy ${counts.busy} · Idle ${counts.idle} · Retiring ${counts.retiring}")
                Text("Healthy ${counts.healthy} · Unhealthy ${counts.unhealthy} · Target shortfall ${counts.observedGap}")
            }
        }
        if (isAdmin) {
            Divider()
            Text("Scaling controls", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(defaultDraft, { defaultDraft = it }, label = { Text("Default workers (1–16)") }, singleLine = true)
            Button(enabled = !pending && config != null, onClick = {
                val count = validWorkerCount(defaultDraft)
                if (count == null) actionError = "Enter a whole worker count from 1 to 16."
                else scope.launch { mutate({ service.setWorkers(DefaultWorkersUpdate(count)) }, "Default target updated.") }
            }) { Text("Save default") }
            OutlinedTextField(boostDraft, { boostDraft = it }, label = { Text("Boost workers (1–16)") }, singleLine = true)
            Box {
                OutlinedButton(onClick = { durationMenu = true }) { Text("Duration: $duration minutes") }
                DropdownMenu(expanded = durationMenu, onDismissRequest = { durationMenu = false }) {
                    listOf(15, 60, 120, 240).forEach { option ->
                        DropdownMenuItem(text = { Text("$option minutes") }, onClick = { duration = option; durationMenu = false })
                    }
                }
            }
            Button(enabled = !pending && config != null, onClick = {
                val count = validWorkerCount(boostDraft)
                if (count == null) actionError = "Enter a whole worker count from 1 to 16."
                else scope.launch { mutate({ service.boostWorkers(WorkerBoostRequest(count, duration)) }, "Temporary boost configured.") }
            }) { Text("Start boost") }
            OutlinedButton(enabled = !pending && config != null, onClick = {
                scope.launch { mutate({ service.boostWorkers(WorkerBoostRequest(5, 120)) }, "Quick boost configured.") }
            }) { Text("Boost to 5 for 2 hours") }
            OutlinedButton(enabled = !pending && config?.boostActive == true, onClick = {
                scope.launch { mutate({ service.clearBoost() }, "Boost cleared.") }
            }) { Text("Clear boost") }
            if (pending) CircularProgressIndicator()
            feedback?.let { Text(it) }
            actionError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        Divider()
        Text("Individual workers", style = MaterialTheme.typography.titleMedium)
        monitoring?.workers.orEmpty().forEach { worker -> WorkerCard(worker) }
        if (monitoring != null && monitoring?.workers.isNullOrEmpty()) Text("No current worker details available.")
    }
}

@Composable
private fun WorkerCard(worker: StorageWorker) {
    var expanded by remember(worker.workerId) { mutableStateOf(false) }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("${worker.workerId} · ${worker.state}${if (worker.retiring) " · Retiring" else ""}", style = MaterialTheme.typography.titleSmall)
            Text(worker.relPath?.substringAfterLast('/') ?: "No current job")
            Text("Heartbeat: ${worker.heartbeatAgeSeconds?.let { "${it}s ago" } ?: "Unavailable"}")
            if (worker.jobId != null) {
                Text("Transfer: ${worker.progressPercent?.let { "$it%" } ?: "Unavailable"} · ${worker.bytesCopied ?: "?"} / ${worker.totalBytes ?: "?"} bytes")
                worker.progressPercent?.let { LinearProgressIndicator(progress = (it / 100).toFloat().coerceIn(0f, 1f), modifier = Modifier.fillMaxWidth()) }
            }
            worker.lastError?.let { Text("Reported error (may be historical): $it", color = MaterialTheme.colorScheme.error) }
            TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Hide details" else "Details") }
            if (expanded) {
                listOf("Host" to worker.hostname, "PID" to worker.pid?.toString(), "Last heartbeat" to worker.lastSeenAt,
                    "Job ID" to worker.jobId, "Job type" to worker.jobType, "Pool" to (worker.poolName ?: worker.poolId),
                    "Mountpoint" to worker.poolMountpoint, "Relative file path" to worker.relPath,
                    "Source branch ID" to worker.sourceBranchId, "Source path" to worker.sourceBranchPath,
                    "Registered source" to worker.sourceBranchRegisteredPath,
                    "Target branch ID" to worker.targetBranchId, "Target path" to worker.targetBranchPath,
                    "Registered target" to worker.targetBranchRegisteredPath,
                    "Job started" to worker.jobStartedAt, "Job elapsed seconds" to worker.jobElapsedSeconds?.toString(),
                    "Last progress" to worker.lastProgressAt, "Progress age seconds" to worker.lastProgressAgeSeconds?.toString()
                ).forEach { (label, value) -> if (value != null) Text("$label: $value", style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}
