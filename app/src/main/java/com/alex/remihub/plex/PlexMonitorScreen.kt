package com.alex.remihub.plex

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.alex.remihub.common.RetrofitClient
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.alex.remihub.ui.ModuleIntro
import com.alex.remihub.ui.MetricStrip
import com.alex.remihub.ui.StatePanel

private val service get() = RetrofitClient.plexServerService
private val hiddenText = Regex("(?i)\\b(?:https?|ftp)://\\S+|magnet:\\?\\S+|\\b(?:password|token|secret|apikey|api_key)\\s*[:=]\\s*\\S+")
private fun safe(value: String?): String = hiddenText.replace(value.orEmpty(), "[hidden]")
private fun date(value: String?): String = runCatching {
    value?.let { DateTimeFormatter.ofPattern("MMM d, yyyy h:mm a", Locale.getDefault()).format(Instant.parse(it).atZone(ZoneId.systemDefault())) }
}.getOrNull() ?: "Unknown"
private fun size(value: Long?): String {
    if (value == null || value < 0) return "Unknown"
    if (value < 1024) return "$value B"
    var amount = value.toDouble()
    var unit = 0
    while (amount >= 1024 && unit < 4) { amount /= 1024; unit++ }
    return String.format(Locale.getDefault(), "%.1f %s", amount, listOf("B", "KiB", "MiB", "GiB", "TiB")[unit])
}

@Composable
fun PlexMonitorScreen() {
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val preferences = remember(context.applicationContext) { PlexDisplayPreferences(context.applicationContext) }
    val completedWindowFlow = remember(preferences) { preferences.completedWindow }
    val storedWindow by completedWindowFlow.collectAsState(initial = "12")
    val scope = rememberCoroutineScope()
    var active by remember { mutableStateOf<PlexPage<PlexSubmission>?>(null) }
    var attention by remember { mutableStateOf<PlexPage<PlexSubmission>?>(null) }
    var completed by remember { mutableStateOf<PlexPage<PlexSubmission>?>(null) }
    var completedPageWindow by remember { mutableStateOf<String?>(null) }
    var activeOffset by remember { mutableIntStateOf(0) }
    var attentionOffset by remember { mutableIntStateOf(0) }
    var completedOffset by remember { mutableIntStateOf(0) }
    var selectedWindow by remember { mutableStateOf<String?>(null) }
    val completedWindow = selectedWindow ?: storedWindow
    var refresh by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var completedError by remember { mutableStateOf<String?>(null) }
    var lastUpdated by remember { mutableStateOf<String?>(null) }
    var showHistory by remember { mutableStateOf(false) }
    var livePage by remember { mutableStateOf<PlexPage<PlexSubmission>?>(null) }
    var completedRefresh by remember { mutableIntStateOf(0) }
    var previousActiveIds by remember { mutableStateOf<Pair<Int, Set<String>>?>(null) }

    LaunchedEffect(lifecycleOwner, activeOffset, attentionOffset, refresh) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                try {
                    val a = service.submissions("active", 10, activeOffset, false)
                    val b = service.submissions("attention", 25, attentionOffset, false)
                    active = a
                    attention = b
                    val ids = a.data.map { it.id }.toSet()
                    if (previousActiveIds?.first == activeOffset && previousActiveIds?.second?.any { it !in ids } == true) completedRefresh++
                    previousActiveIds = activeOffset to ids
                    lastUpdated = Instant.now().toString()
                    error = null
                } catch (e: Exception) {
                    error = plexError(e)
                }
                delay(PLEX_SUMMARY_POLL_MS)
            }
        }
    }
    LaunchedEffect(lifecycleOwner, activeOffset, refresh) {
        livePage = null
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                try { livePage = service.submissions("active", 10, activeOffset, true) }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { /* Summary polling remains available if JD2 is slow. */ }
                delay(PLEX_POLL_MS)
            }
        }
    }
    LaunchedEffect(lifecycleOwner, completedOffset, completedWindow, refresh, completedRefresh) {
        if (completedWindow != "none") lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                completed = service.submissions("completed", 25, completedOffset, false, completedWindow)
                completedPageWindow = completedWindow
                completedError = null
            }
            catch (e: Exception) { completedError = plexError(e) }
        }
    }

    val visibleActive = active?.takeIf { it.offset == activeOffset }
    val liveById = livePage?.takeIf { it.offset == activeOffset }?.data?.associateBy { it.id }.orEmpty()
    val activeItems = visibleActive?.data?.map { it.copy(live = liveById[it.id]?.live) }.orEmpty()
    val visibleAttention = attention?.takeIf { it.offset == attentionOffset }
    val visibleCompleted = completed?.takeIf { it.offset == completedOffset && completedPageWindow == completedWindow }
    val (downloads, processing, unavailable) = classifyActive(activeItems)
    val needsAttention = visibleAttention?.data.orEmpty() + unavailable

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                ModuleIntro("Media library", "Plex Monitor", "Downloads and processing", Modifier.weight(1f))
                OutlinedButton(onClick = { refresh++ }) { Text("Refresh") }
            }
            Spacer(Modifier.height(12.dp))
            MetricStrip(listOf("Downloading" to downloads.size.toString(),
                "Processing" to processing.size.toString(), "Attention" to needsAttention.size.toString()))
            Text("Updated ${date(lastUpdated)}", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (error != null) item {
            StatePanel("Monitor unavailable", "${error} Previously loaded information may be stale.",
                isError = true, action = "Retry", onAction = { refresh++ })
        }
        if (lastUpdated == null && error == null) item { StatePanel("Loading monitor", "Checking downloads and processing…") }
        item { SubmissionForm(available = lastUpdated != null && error == null, onSubmitted = { refresh++ }) }
        item { SectionTitle("Active downloads", downloads.size) }
        if (visibleActive != null && downloads.isEmpty()) item { EmptyMessage("No active downloads on this page.") }
        items(downloads, key = { "download-${it.id}" }) { SubmissionCard(it) }
        item { SectionTitle("Processing queue", processing.size) }
        if (visibleActive != null && processing.isEmpty()) item { EmptyMessage("No submissions awaiting the processor on this page.") }
        items(processing, key = { "processing-${it.id}" }) { SubmissionCard(it) }
        item { SectionTitle("Attention required", needsAttention.size) }
        if (visibleAttention != null && visibleActive != null && needsAttention.isEmpty()) item { EmptyMessage("No attention items on this page.") }
        items(needsAttention, key = { "attention-${it.id}" }) { SubmissionCard(it) }
        if (visibleActive != null) item { PageControls(visibleActive, "Active page", { activeOffset = it }) }
        if (visibleAttention != null) item { PageControls(visibleAttention, "Attention page", { attentionOffset = it }) }
        item {
            SectionTitle("Completed submissions", visibleCompleted?.data?.size ?: 0)
            Choice("Show completed", completedWindow, PLEX_HISTORY_WINDOWS) {
                selectedWindow = it
                completedOffset = 0
                completed = null
                scope.launch { preferences.setCompletedWindow(it) }
            }
        }
        if (completedWindow == "none") item { EmptyMessage("Completed submissions hidden. Permanent history is available below.") }
        else {
            completedError?.let { item { Text("Completed submissions unavailable: $it Previously displayed data may be stale.", color = MaterialTheme.colorScheme.error) } }
            if (visibleCompleted != null && visibleCompleted.data.isEmpty()) item { EmptyMessage("No completed submissions in this window.") }
            items(visibleCompleted?.data.orEmpty(), key = { "completed-${it.id}" }) { SubmissionCard(it) }
            if (visibleCompleted != null) item { PageControls(visibleCompleted, "Completed page", { completedOffset = it }) }
        }
        item {
            SectionTitle("History")
            OutlinedButton(onClick = { showHistory = !showHistory }) { Text(if (showHistory) "Hide history" else "Browse permanent history") }
        }
        if (showHistory) item { HistoryPanel() }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
private fun SubmissionForm(available: Boolean, onSubmitted: () -> Unit) {
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(true) }
    var name by remember { mutableStateOf("") }
    var urls by remember { mutableStateOf("") }
    var archivePassword by remember { mutableStateOf("") }
    var showArchivePassword by remember { mutableStateOf(false) }
    var library by remember { mutableStateOf("Movies") }
    var submitting by remember { mutableStateOf(false) }
    var uncertain by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Submit download", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Hide" else "Show") }
            }
            if (expanded) {
                OutlinedTextField(name, { if (it.length <= 250) name = it }, label = { Text("Name") }, modifier = Modifier.fillMaxWidth(), supportingText = { Text("Movie, season, or concert · ${name.length}/250") })
                Choice("Library", library, PLEX_LIBRARIES.associateWith { it }) { library = it }
                OutlinedTextField(urls, { if (it.length <= 200_000) urls = it }, label = { Text("Download links") }, modifier = Modifier.fillMaxWidth(), minLines = 3, maxLines = 6, supportingText = { Text("One link per line. All links belong to one submission. ${urls.length}/200000") })
                OutlinedTextField(
                    value = archivePassword,
                    onValueChange = { archivePassword = it },
                    label = { Text("Archive password (optional)") },
                    visualTransformation = if (showArchivePassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showArchivePassword = !showArchivePassword }) {
                            Text(if (showArchivePassword) "Hide" else "Show")
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        submitting = true
                        message = null
                        scope.launch {
                            try {
                                val result = submitPlexDownload(service, urls, name, library, archivePassword)
                                if (result != null) {
                                    message = submissionMessage(result) + (result.message?.let { " ${safe(it)}" } ?: "")
                                    uncertain = requiresRetryCheck(result.outcome)
                                    if (result.outcome == "succeeded") {
                                        name = ""; urls = ""; archivePassword = ""; showArchivePassword = false
                                    }
                                    onSubmitted()
                                }
                            } catch (e: Exception) {
                                message = "${plexError(e)} Check the monitor before retrying."
                                uncertain = requiresRetryCheck(e)
                                onSubmitted()
                            } finally { submitting = false }
                        }
                    },
                    enabled = available && !submitting && !uncertain && canSubmitPlexDownload(urls, name, library),
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (submitting) "Submitting…" else "Submit download") }
            }
            message?.let { Text(it, color = if (uncertain) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) }
            if (uncertain) OutlinedButton(onClick = { uncertain = false }) { Text("I've checked JD2 and the monitor") }
        }
    }
}

@Composable
private fun SubmissionCard(item: PlexSubmission) {
    var expanded by remember(item.id) { mutableStateOf(false) }
    val status = displayState(item)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(Modifier.fillMaxWidth().clickable { expanded = !expanded }) {
                Text(safe(item.name), style = MaterialTheme.typography.titleMedium)
                Text(plexStatusLabel(status), color = if (status in setOf("attention_required", "evidence_unavailable", "processing_error")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                Text("${item.library} · ${item.live?.progress?.total_files ?: item.known_download_files} known downloads · ${item.placed_files} media placed${item.expected_archive_media?.takeIf { item.completed_at == null }?.let { " of $it expected" } ?: ""}${if (item.contains_archives) " · Archives" else ""}", style = MaterialTheme.typography.bodySmall)
                Text(if (expanded) "Hide details" else "Show details", style = MaterialTheme.typography.labelMedium)
            }
            if (status in setOf("processing", "processing_stale")) item.processing?.current_file?.let {
                Text("${if (status == "processing_stale") "Last reported file" else "Processing"}: ${safe(it)}", style = MaterialTheme.typography.bodySmall)
            }
            if (status == "processing_error") {
                item.processing?.error?.let { Text(safe(it), color = MaterialTheme.colorScheme.error) }
                item.processing?.current_file?.let { Text("File: ${safe(it)}", color = MaterialTheme.colorScheme.error) }
            }
            item.latest_placement_at?.let { Text("Last placed ${date(it)}", style = MaterialTheme.typography.bodySmall) }
            if (item.live?.available == false) Text("JD2 inventory could not be verified.", color = MaterialTheme.colorScheme.error)
            if (item.completed_at == null) item.live?.progress?.let { ProgressView(it) }
            if (status == "extraction_active" || status == "awaiting_extraction") Text("${plexStatusLabel(status)} · Extraction progress unavailable", style = MaterialTheme.typography.bodySmall)
            Text("Submitted ${date(item.created_at)}", style = MaterialTheme.typography.bodySmall)
            if (item.completed_at != null) Text("Completed ${date(item.completed_at)} · ${if (item.jd2_removed_at != null) "JD2 records cleared" else "JD2 record cleanup pending"}", style = MaterialTheme.typography.bodySmall)
            if (item.outcome != "succeeded") Text("Submission outcome: ${safe(item.outcome)}", style = MaterialTheme.typography.bodySmall)
            if (expanded) SubmissionDetails(item.id)
        }
    }
}

@Composable
private fun SubmissionDetails(id: String) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var detail by remember(id) { mutableStateOf<PlexSubmission?>(null) }
    var placements by remember(id) { mutableStateOf<PlexPage<PlexPlacement>?>(null) }
    var offset by remember(id) { mutableIntStateOf(0) }
    var detailError by remember(id) { mutableStateOf<String?>(null) }
    var placementError by remember(id) { mutableStateOf<String?>(null) }
    LaunchedEffect(lifecycleOwner, id) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                try { detail = service.detail(id).data; detailError = null }
                catch (e: Exception) { detailError = plexError(e) }
                delay(PLEX_POLL_MS)
            }
        }
    }
    LaunchedEffect(lifecycleOwner, id, offset) {
        placements = null
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                try { placements = service.placements(offset = offset, submissionId = id); placementError = null }
                catch (e: Exception) { placementError = plexError(e) }
                delay(PLEX_SUMMARY_POLL_MS)
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        detailError?.let { Text("Current download progress unavailable: $it", color = MaterialTheme.colorScheme.error) }
        placementError?.let { Text("Placed media details unavailable: $it Previously displayed placements may be stale.", color = MaterialTheme.colorScheme.error) }
        if (detail == null && detailError == null) Text("Loading details…")
        if (detail?.live?.available == false) Text("JD2 inventory could not be verified.", color = MaterialTheme.colorScheme.error)
        detail?.live?.packages?.forEach { pkg -> PackageDetails(pkg) }
        Text("Placed media", style = MaterialTheme.typography.titleSmall)
        placements?.takeIf { it.offset == offset }?.data?.forEach { PlacementRow(it) }
        if (placements?.offset == offset && placements?.data?.isEmpty() == true) Text("No recorded placements yet.")
        placements?.takeIf { it.offset == offset }?.let { PageControls(it, "Placement page", { offset = it }) }
    }
}

@Composable
private fun PackageDetails(pkg: PlexPackage) {
    var expanded by remember(pkg.id) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text("${safe(pkg.name)} · ${pkg.files.size} files · ${pkg.progress.finished_files} finished ${if (expanded) "▾" else "▸"}", modifier = Modifier.clickable { expanded = !expanded }, style = MaterialTheme.typography.titleSmall)
        if (expanded) {
            ProgressView(pkg.progress)
            pkg.files.forEach { file ->
                Text(safe(file.name), style = MaterialTheme.typography.bodyMedium)
                Text(when {
                    file.extraction_successful -> "Extraction successful"
                    file.finished -> "Download finished"
                    !file.enabled -> "Disabled"
                    (file.speed_bytes_per_second ?: 0) > 0 -> "Downloading"
                    else -> "Waiting"
                } + (file.eta_seconds?.takeIf { !file.finished && it >= 0 }?.let { " · ${it / 60 + 1} min remaining" } ?: ""), style = MaterialTheme.typography.bodySmall)
                FileProgress(file)
            }
        }
    }
}

@Composable
private fun ProgressView(progress: PlexProgress) {
    Text("Downloaded: ${size(progress.bytes_loaded)} / ${size(progress.bytes_total)} · ${progress.percent?.let { String.format(Locale.getDefault(), "%.1f%%", it) } ?: "progress unknown"}", style = MaterialTheme.typography.bodySmall)
    progress.percent?.takeIf { it.isFinite() }?.let { LinearProgressIndicator(progress = (it / 100).toFloat().coerceIn(0f, 1f), modifier = Modifier.fillMaxWidth()) }
    Text("${progress.finished_files} / ${progress.total_files} downloads finished${if (progress.speed_bytes_per_second > 0) " · ${size(progress.speed_bytes_per_second)}/s" else ""}", style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun FileProgress(file: PlexFile) {
    val percent = if (file.bytes_loaded != null && file.bytes_total != null && file.bytes_total > 0) file.bytes_loaded.toFloat() / file.bytes_total else null
    Text("${size(file.bytes_loaded)} / ${size(file.bytes_total)}${file.speed_bytes_per_second?.takeIf { it > 0 }?.let { " · ${size(it)}/s" } ?: ""}", style = MaterialTheme.typography.bodySmall)
    if (percent != null) LinearProgressIndicator(progress = percent.coerceIn(0f, 1f), modifier = Modifier.fillMaxWidth())
}

@Composable
private fun PlacementRow(item: PlexPlacement) {
    Column {
        Text(safe(item.destination_name))
        Text("${item.library} · ${size(item.size_bytes)} · ${date(item.recorded_at)}${if (item.replaced_existing) " · Replaced previous copy" else ""}${if (item.reused_existing) " · Existing publication recovered" else ""}", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun HistoryPanel() {
    val lifecycleOwner = LocalLifecycleOwner.current
    var kind by remember { mutableStateOf("placements") }
    var offset by remember { mutableIntStateOf(0) }
    var placements by remember { mutableStateOf<PlexPage<PlexPlacement>?>(null) }
    var history by remember { mutableStateOf<PlexPage<PlexHistory>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(lifecycleOwner, kind, offset, refresh) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try {
                if (kind == "placements") placements = service.placements(offset = offset)
                else history = service.history(offset = offset)
                error = null
            } catch (e: Exception) { error = plexError(e) }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Choice("History type", kind, linkedMapOf("placements" to "Media placements", "downloads" to "JD2 download history")) {
            kind = it; offset = 0; placements = null; history = null
        }
        OutlinedButton(onClick = { refresh++ }) { Text("Refresh history") }
        error?.let { Text("History could not be loaded: $it", color = MaterialTheme.colorScheme.error) }
        if (kind == "placements") {
            placements?.data?.forEach { PlacementRow(it) }
            if (placements?.data?.isEmpty() == true) EmptyMessage("No history entries.")
            placements?.let { PageControls(it, "History page", { offset = it }) }
        } else {
            history?.data?.forEach { item ->
                Text(safe(item.name))
                Text("${if (item.historical_import) "Historical JD2 import" else "Managed download"} · ${date(item.archived_at)}${if (item.removal_confirmed_at != null) " · JD2 record cleared" else ""}", style = MaterialTheme.typography.bodySmall)
            }
            if (history?.data?.isEmpty() == true) EmptyMessage("No history entries.")
            history?.let { PageControls(it, "History page", { offset = it }) }
        }
    }
}

@Composable
private fun Choice(label: String, value: String, options: Map<String, String>, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        OutlinedButton(onClick = { open = true }) { Text(options[value] ?: value) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (key, title) -> DropdownMenuItem(text = { Text(title) }, onClick = { onSelect(key); open = false }) }
        }
    }
}

@Composable
private fun SectionTitle(title: String, count: Int? = null) {
    Text(if (count == null) title else "$title · $count on page", style = MaterialTheme.typography.titleLarge)
}

@Composable
private fun EmptyMessage(message: String) { Text(message, style = MaterialTheme.typography.bodySmall) }

@Composable
private fun <T> PageControls(page: PlexPage<T>, label: String, onChange: (Int) -> Unit) {
    if (page.offset == 0 && !page.has_more) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        OutlinedButton(onClick = { onChange((page.offset - page.limit).coerceAtLeast(0)) }, enabled = page.offset > 0) { Text("Previous") }
        Text("$label ${page.offset + 1}–${page.offset + page.data.size}")
        OutlinedButton(onClick = { onChange(page.offset + page.limit) }, enabled = page.has_more) { Text("Next") }
    }
}
