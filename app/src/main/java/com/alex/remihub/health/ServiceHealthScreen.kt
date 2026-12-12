package com.alex.remihub.health

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.alex.remihub.common.RetrofitClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.alex.remihub.ui.ModuleIntro
import com.alex.remihub.ui.MetricStrip
import com.alex.remihub.ui.StatePanel
import com.alex.remihub.ui.displayTimestamp

internal fun healthLabel(status: String): String = when (status) {
    "healthy" -> "Healthy"
    "idle" -> "Idle"
    "degraded" -> "Degraded"
    "unhealthy" -> "Unhealthy"
    else -> "Unknown"
}

@Composable
fun ServiceHealthScreen() {
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var snapshot by remember { mutableStateOf<HealthSnapshot?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    suspend fun refresh() {
        if (busy) return
        busy = true
        try {
            val response = RetrofitClient.serviceHealthService.snapshot()
            require(response.success) { "Service health is unavailable" }
            snapshot = response
            error = null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            error = "Service health could not be refreshed."
        } finally {
            busy = false
        }
    }

    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            refresh()
            while (true) {
                delay(30_000)
                refresh()
            }
        }
    }

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                ModuleIntro("Infrastructure", "Service Health", "Live system status", Modifier.weight(1f))
                OutlinedButton(onClick = { scope.launch { refresh() } }, enabled = !busy) { Text("Refresh") }
            }
            if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            snapshot?.let { current ->
                Spacer(Modifier.height(12.dp))
                MetricStrip(listOf(
                    "Overall" to healthLabel(current.overall),
                    "Services" to current.components.size.toString(),
                    "Attention" to current.components.count { it.status == "unhealthy" || it.status == "degraded" }.toString()
                ))
                Text("Checked ${displayTimestamp(current.checkedAt)}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (snapshot == null && busy) StatePanel("Loading status", "Checking service health…")
            error?.let { StatePanel("Status unavailable", if (snapshot == null) it else "$it Showing the last successful snapshot.",
                isError = true, action = "Retry", onAction = { scope.launch { refresh() } }) }
        }
        snapshot?.components.orEmpty().groupBy { it.group }.forEach { (group, components) ->
            item { Text(group.replace('_', ' ').uppercase(), style = MaterialTheme.typography.titleMedium) }
            items(components, key = { it.id }) { component -> HealthComponentCard(component) }
        }
    }
}

@Composable
private fun HealthComponentCard(component: HealthComponent) {
    var expanded by remember(component.id) { mutableStateOf(false) }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(component.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(healthLabel(component.status), color = if (component.status == "unhealthy")
                    MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLarge)
            }
            Text(component.message)
            Text("${component.kind.replace('_', ' ')} · ${if (component.required) "Required" else "Optional"}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Checked ${displayTimestamp(component.checkedAt)}", style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Hide details" else "Details") }
            if (expanded) {
                HealthDetail("Unit", component.unit)
                HealthDetail("Expected mode", component.expectedMode)
                component.systemd?.let { systemd ->
                    HealthDetail("Systemd available", systemd.available.toString())
                    listOf("Load" to systemd.loadState, "Active" to systemd.activeState,
                        "Substate" to systemd.subState, "Unit file" to systemd.unitFileState,
                        "Type" to systemd.type, "Result" to systemd.result,
                        "Exit code" to systemd.execMainCode, "Exit status" to systemd.execMainStatus,
                        "PID" to systemd.mainPid?.toString(), "Restarts" to systemd.restarts?.toString(),
                        "Active since" to systemd.activeEnterTimestamp,
                        "Inactive since" to systemd.inactiveEnterTimestamp,
                        "State changed" to systemd.stateChangeTimestamp).forEach { (label, value) -> HealthDetail(label, value) }
                }
                component.dependencies.forEach { dependency ->
                    Divider()
                    Text("${dependency.name} · ${healthLabel(dependency.status)}", style = MaterialTheme.typography.titleSmall)
                    Text(dependency.message)
                    HealthDetail("Kind", dependency.kind)
                    HealthDetail("Expected", dependency.expected)
                    HealthDetail("Observed", dependency.observed)
                    HealthDetail("Path", dependency.path)
                }
            }
        }
    }
}

@Composable
private fun HealthDetail(label: String, value: String?) {
    if (!value.isNullOrBlank()) Text("$label: $value", style = MaterialTheme.typography.bodySmall)
}
