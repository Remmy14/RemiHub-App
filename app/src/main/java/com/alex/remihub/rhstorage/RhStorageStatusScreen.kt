package com.alex.remihub.rhstorage

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alex.remihub.common.RetrofitClient
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class RhStorageTotals(
    val pools: Int,
    val drift: Int,
    val queued: Int,
    val running: Int,
    val failed: Int
)

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun RhStorageStatusScreen(isAdmin: Boolean = false) {
    var status by remember { mutableStateOf<RhStorageStatusResponse?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var selectedPoolId by remember { mutableStateOf("all") }
    var isRefreshing by remember { mutableStateOf(false) }

    val coroutineScope = rememberCoroutineScope()

    suspend fun fetchStatus(showRefreshSpinner: Boolean = false) {
        if (showRefreshSpinner) {
            isRefreshing = true
        }

        try {
            val response = RetrofitClient.rhStorageService.getStatus()

            if (!response.success) {
                errorMessage = "RH-Storage status is unavailable."
                return
            }

            status = response
            errorMessage = null

            if (
                selectedPoolId != "all" &&
                response.pools.none { it.poolId == selectedPoolId }
            ) {
                selectedPoolId = "all"
            }
        } catch (e: Exception) {
            Log.e("RemiHub", "Failed to fetch RH-Storage status", e)
            errorMessage = "Failed to fetch RH-Storage status: ${e.localizedMessage ?: "unknown error"}"
        } finally {
            if (showRefreshSpinner) {
                isRefreshing = false
            }
        }
    }

    LaunchedEffect(Unit) {
        fetchStatus(showRefreshSpinner = true)

        while (true) {
            delay(5_000)
            fetchStatus()
        }
    }

    val visiblePools by remember(status, selectedPoolId) {
        derivedStateOf {
            val pools = status?.pools.orEmpty()

            if (selectedPoolId == "all") {
                pools
            } else {
                pools.filter { it.poolId == selectedPoolId }
            }
        }
    }

    val totals by remember(status) {
        derivedStateOf {
            val pools = status?.pools.orEmpty()
            RhStorageTotals(
                pools = pools.size,
                drift = pools.sumOf { it.drift.total },
                queued = pools.sumOf { it.jobs.queued },
                running = pools.sumOf { it.jobs.running },
                failed = pools.sumOf { it.jobs.failed }
            )
        }
    }

    val pullRefreshState = rememberPullRefreshState(
        refreshing = isRefreshing,
        onRefresh = {
            coroutineScope.launch {
                fetchStatus(showRefreshSpinner = true)
            }
        }
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pullRefresh(pullRefreshState)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            RhStorageHeader(
                status = status,
                selectedPoolId = selectedPoolId,
                onSelectedPoolChanged = { selectedPoolId = it },
                onRefreshClicked = {
                    coroutineScope.launch {
                        fetchStatus(showRefreshSpinner = true)
                    }
                }
            )

            errorMessage?.let {
                ErrorCard(message = it)
            }

            SummaryCards(
                service = status?.service,
                totals = totals
            )

            WorkerManagement(isAdmin = isAdmin)

            if (status == null && errorMessage == null) {
                Text(
                    text = "Loading RH-Storage status...",
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            visiblePools.forEach { pool ->
                key(pool.poolId) {
                    PoolStatusCard(pool = pool)
                }
            }

            val recentJobs = status?.recentJobs.orEmpty()
            if (recentJobs.isNotEmpty()) {
                RecentJobsCard(jobs = recentJobs)
            }

            Spacer(modifier = Modifier.height(12.dp))
        }

        PullRefreshIndicator(
            refreshing = isRefreshing,
            state = pullRefreshState,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
}

@Composable
private fun RhStorageHeader(
    status: RhStorageStatusResponse?,
    selectedPoolId: String,
    onSelectedPoolChanged: (String) -> Unit,
    onRefreshClicked: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "RemiHub Storage",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold
        )

        Text(
            text = "RH-Storage Status",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Black
        )

        Text(
            text = "Pool health, replication drift, queued repair jobs, and branch usage.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.72f)
        )

        Text(
            text = "Last updated: ${formatDateTime(status?.updatedAt)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.62f)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PoolSelector(
                pools = status?.pools.orEmpty(),
                selectedPoolId = selectedPoolId,
                onSelectedPoolChanged = onSelectedPoolChanged,
                modifier = Modifier.weight(1f)
            )

            Button(onClick = onRefreshClicked) {
                Text("Refresh")
            }
        }
    }
}

@Composable
private fun PoolSelector(
    pools: List<PoolStatus>,
    selectedPoolId: String,
    onSelectedPoolChanged: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedPool = pools.firstOrNull { it.poolId == selectedPoolId }
    val label = selectedPool?.name ?: "All pools"

    Box(modifier = modifier) {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text("▼")
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            DropdownMenuItem(
                text = { Text("All pools") },
                onClick = {
                    onSelectedPoolChanged("all")
                    expanded = false
                }
            )

            pools.forEach { pool ->
                DropdownMenuItem(
                    text = { Text(pool.name) },
                    onClick = {
                        onSelectedPoolChanged(pool.poolId)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun SummaryCards(
    service: ServiceStatus?,
    totals: RhStorageTotals
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ServiceStatusCard(
                service = service,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 108.dp)
            )
            StatCard(
                label = "Pools",
                value = totals.pools.toString(),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 108.dp)
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard(
                label = "Total drift",
                value = totals.drift.toString(),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 108.dp)
            )
            StatCard(
                label = "Queued jobs",
                value = totals.queued.toString(),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 108.dp)
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard(
                label = "Running jobs",
                value = totals.running.toString(),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 108.dp)
            )
            StatCard(
                label = "Failed jobs",
                value = totals.failed.toString(),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 108.dp)
            )
        }
    }
}

@Composable
private fun ServiceStatusCard(
    service: ServiceStatus?,
    modifier: Modifier = Modifier
) {
    val isRunning = service?.active == true

    StatShell(modifier = modifier) {
        Text(
            text = "Daemon",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
        )

        Spacer(modifier = Modifier.height(6.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusDot(color = if (isRunning) healthyColor() else attentionColor())

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = if (isRunning) "Running" else "Stopped",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "${service?.subState ?: "unknown"} · PID: ${service?.pid ?: "—"}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
        )

        service?.error?.takeIf { it.isNotBlank() }?.let {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = it,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StatCard(
    label: String,
    value: String,
    subtext: String? = null,
    modifier: Modifier = Modifier
) {
    StatShell(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )

        if (!subtext.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtext,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
            )
        }
    }
}

@Composable
private fun StatShell(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        elevation = CardDefaults.cardElevation(3.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            content = content
        )
    }
}

@Composable
private fun PoolStatusCard(pool: PoolStatus) {
    var showBranches by remember(pool.poolId) { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(24.dp),
        elevation = CardDefaults.cardElevation(4.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusDot(color = poolStatusColor(pool))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = pool.name,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    AssistChip(
                        onClick = {},
                        label = { Text(pool.poolId) }
                    )

                    Text(
                        text = pool.mountpoint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = poolStatusLabel(pool),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }

            PoolMetricGrid(pool = pool)

            PoolUsageCard(pool = pool)

            BranchToggle(
                pool = pool,
                showBranches = showBranches,
                onToggle = { showBranches = !showBranches }
            )

            if (showBranches) {
                BranchList(branches = pool.branches)
            }
        }
    }
}

@Composable
private fun PoolMetricGrid(pool: PoolStatus) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(
                label = "Replication",
                value = "x${pool.replication}",
                subtext = "Min free: ${formatGb(pool.minFreeGb)}",
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 96.dp)
            )
            StatCard(
                label = "Branches",
                value = "${pool.onlineBranchCount}/${pool.branchCount}",
                subtext = "online",
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 96.dp)
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(
                label = "Drift",
                value = pool.drift.total.toString(),
                subtext = "${pool.drift.needsRepair} needs, ${pool.drift.repairing} repairing",
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 96.dp)
            )
            StatCard(
                label = "Jobs",
                value = (pool.jobs.queued + pool.jobs.running).toString(),
                subtext = "${pool.jobs.queued} queued, ${pool.jobs.running} running",
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 96.dp)
            )
        }
    }
}

@Composable
private fun PoolUsageCard(pool: PoolStatus) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Pool usage",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = pool.usedPercent?.let { "${formatPercent(it)} used" } ?: "—",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                )
            }

            val progress = ((pool.usedPercent ?: 0.0) / 100.0)
                .coerceIn(0.0, 1.0)
                .toFloat()

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.primary)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Used: ${formatGb(pool.usedGb)}", style = MaterialTheme.typography.bodySmall)
                Text("Free: ${formatGb(pool.freeGb)}", style = MaterialTheme.typography.bodySmall)
                Text("Total: ${formatGb(pool.totalGb)}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun BranchToggle(
    pool: PoolStatus,
    showBranches: Boolean,
    onToggle: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Branches",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${pool.onlineBranchCount}/${pool.branchCount} online",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                )
            }

            Text(
                text = if (showBranches) "Hide details ▲" else "Show details ▼",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun BranchList(branches: List<BranchSummary>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        branches.forEach { branch ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusDot(color = if (branch.online) healthyColor() else attentionColor())
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = branch.path,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Text(
                        text = "Updated: ${formatDateTime(branch.updatedAt)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text("Size: ${formatGb(branch.totalGb)}", style = MaterialTheme.typography.bodySmall)
                            Text("Used: ${formatGb(branch.usedGb)}", style = MaterialTheme.typography.bodySmall)
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text("Free: ${formatGb(branch.freeGb)}", style = MaterialTheme.typography.bodySmall)
                            Text(
                                text = branch.usedPercent?.let { formatPercent(it) } ?: "—",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentJobsCard(jobs: List<RecentJob>) {
    Card(
        shape = RoundedCornerShape(24.dp),
        elevation = CardDefaults.cardElevation(4.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Recent Jobs",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)
                )
            }

            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                jobs.forEach { job ->
                    RecentJobRow(job = job)
                }
            }
        }
    }
}

@Composable
private fun RecentJobRow(job: RecentJob) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = job.poolId,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = job.status,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
            }

            Text(
                text = "Attempts: ${job.attempts} · Updated: ${formatDateTime(job.updatedAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
            )

            Text(
                text = job.relPath ?: "—",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.76f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            job.error?.takeIf { it.isNotBlank() }?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ErrorCard(message: String) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(14.dp)
        )
    }
}

@Composable
private fun StatusDot(color: Color) {
    Box(
        modifier = Modifier
            .size(11.dp)
            .clip(CircleShape)
            .background(color)
    )
}

private fun poolStatusColor(pool: PoolStatus): Color {
    return when {
        pool.jobs.failed > 0 || pool.drift.blocked > 0 -> attentionColor()
        pool.drift.needsRepair > 0 ||
            pool.drift.repairing > 0 ||
            pool.jobs.queued > 0 ||
            pool.jobs.running > 0 -> warningColor()
        else -> healthyColor()
    }
}

private fun poolStatusLabel(pool: PoolStatus): String {
    return when {
        pool.jobs.failed > 0 || pool.drift.blocked > 0 -> "Needs attention"
        pool.drift.needsRepair > 0 ||
            pool.drift.repairing > 0 ||
            pool.jobs.queued > 0 ||
            pool.jobs.running > 0 -> "Repairing"
        else -> "Healthy"
    }
}

private fun healthyColor() = Color(0xFF43A047)
private fun warningColor() = Color(0xFFFBC02D)
private fun attentionColor() = Color(0xFFE53935)

private fun formatGb(value: Double?): String {
    if (value == null) {
        return "—"
    }

    return if (value >= 1024.0) {
        "${String.format(Locale.US, "%.2f", value / 1024.0)} TB"
    } else {
        "${String.format(Locale.US, "%.1f", value)} GB"
    }
}

private fun formatPercent(value: Double): String {
    val roundedToOne = String.format(Locale.US, "%.1f", value)
    return if (roundedToOne.endsWith(".0")) {
        "${value.toInt()}%"
    } else {
        "$roundedToOne%"
    }
}

private fun formatDateTime(value: String?): String {
    val rawValue = value?.trim().orEmpty()
    if (rawValue.isBlank()) {
        return "—"
    }

    val zone = ZoneId.systemDefault()
    val outputFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy h:mm a", Locale.US)

    parseDateTime(rawValue)?.let {
        return it.withZoneSameInstant(zone).format(outputFormatter)
    }

    return rawValue
}

private fun parseDateTime(value: String): ZonedDateTime? {
    runCatching {
        return ZonedDateTime.parse(value)
    }

    runCatching {
        return OffsetDateTime.parse(value).toZonedDateTime()
    }

    val isoish = value
        .replace(" ", "T")
        .replace(Regex("([+-]\\d{2})$"), "$1:00")

    runCatching {
        return OffsetDateTime.parse(isoish).toZonedDateTime()
    }

    runCatching {
        val localDateTime = LocalDateTime.parse(
            value.substringBeforeLast("-").substringBeforeLast("+"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSSSSS", Locale.US)
        )
        return localDateTime.atZone(ZoneId.systemDefault())
    }

    return null
}
