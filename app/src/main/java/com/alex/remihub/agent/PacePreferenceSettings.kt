package com.alex.remihub.agent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** An edit stays local until a confirmed write. Reads may update the saved value alongside it. */
internal data class PaceToleranceDraft(
    val text: String,
    val dirty: Boolean = false,
    val revision: Long = 0
) {
    fun edited(value: String) = copy(text = value, dirty = true, revision = revision + 1)

    fun confirmedRead(points: Int): PaceToleranceDraft =
        if (dirty) this else copy(text = points.toString())

    fun confirmedWrite(winner: Int, latest: PacePreferenceState, startedAtRevision: Long): PaceToleranceDraft {
        if (revision != startedAtRevision) return this
        val points = if (latest.confirmed && latest.error == null) latest.points else winner
        return copy(text = points.toString(), dirty = false)
    }
}

@Composable
fun PacePreferenceSettings(source: PacePreferenceSource) {
    val state by source.state.collectAsState()
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var draft by remember(source) { mutableStateOf(PaceToleranceDraft(state.points.toString())) }
    val parsed = QuotaPaceMath.parseRange(draft.text)
    LaunchedEffect(source) { source.refresh() }
    LaunchedEffect(state.points, state.confirmed) {
        if (state.confirmed) draft = draft.confirmedRead(state.points)
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Codex weekly pace", style = MaterialTheme.typography.titleMedium)
            Text("Choose how many percentage points from the weekly target count as On pace. Less remaining than target means faster use; more remaining means slower use.",
                style = MaterialTheme.typography.bodyMedium)
            if (state.loading) Text("Loading saved preference…", style = MaterialTheme.typography.bodySmall)
            if (state.confirmed) Text("Saved tolerance: ±${state.points} points", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(value = draft.text, onValueChange = { draft = draft.edited(it) },
                label = { Text("On pace tolerance") }, suffix = { Text("points") },
                modifier = Modifier.width(220.dp), singleLine = true, isError = draft.dirty && parsed == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }))
            if (draft.dirty && parsed == null) Text("Enter a whole number from 0 to 100.",
                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { if (parsed != null) scope.launch {
                    focus.clearFocus()
                    val startedAtRevision = draft.revision
                    val winner = source.save(parsed)
                    if (winner != null) draft = draft.confirmedWrite(winner, source.state.value, startedAtRevision)
                } },
                    enabled = state.confirmed && state.error == null && parsed != null &&
                        (!state.isSet || draft.dirty && parsed != state.points) && !state.saving && !state.loading) {
                    Text(if (state.saving) "Saving…" else "Save tolerance")
                }
                if (state.error != null) OutlinedButton(onClick = { scope.launch { source.refresh() } },
                    enabled = !state.loading && !state.saving) { Text("Reload preference") }
            }
            if (state.confirmed && !state.isSet) state.legacyCandidate?.let { candidate ->
                Text("This device has an older, unassigned ±$candidate point setting. Import it to this signed-in account only if it is yours.",
                    style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = { scope.launch {
                    val startedAtRevision = draft.revision
                    val winner = source.save(candidate, importIfUnset = true)
                    if (winner != null) draft = draft.confirmedWrite(winner, source.state.value, startedAtRevision)
                } }, enabled = state.error == null && !state.saving && !state.loading) { Text("Import for this account") }
            }
        }
    }
}
