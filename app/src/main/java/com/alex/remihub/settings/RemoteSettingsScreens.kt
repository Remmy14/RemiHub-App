package com.alex.remihub.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun PortalSettingsScreen(model: PortalSettingsViewModel = viewModel()) {
    val state by model.state.collectAsState()
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Portal", style = MaterialTheme.typography.headlineLarge)
        Text("Choose which public race links appear on the landing page. This does not change access to the screens.")
        if (state.loading) CircularProgressIndicator()
        state.draft?.let { draft ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Landing Page Settings", style = MaterialTheme.typography.titleMedium)
                    SettingCheckbox("Show Race Center on landing page", draft.showRaceCenter,
                        !state.saving && !state.loading) {
                        model.setDraft(draft.copy(showRaceCenter = it))
                    }
                    SettingCheckbox("Show Race Draft on landing page", draft.showRaceDraft,
                        !state.saving && !state.loading) {
                        model.setDraft(draft.copy(showRaceDraft = it))
                    }
                    Button(onClick = model::save,
                        enabled = !state.saving && !state.loading && draft != state.saved) {
                        Text(if (state.saving) "Saving…" else "Save settings")
                    }
                }
            }
        }
        state.error?.let { ErrorText(it) }
        state.message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        if (state.error != null) OutlinedButton(onClick = model::refresh) { Text("Retry") }
    }
}

@Composable
fun UserManagementScreen(model: UserManagementViewModel = viewModel()) {
    val state by model.state.collectAsState()
    var firebaseUid: String by rememberSaveable { mutableStateOf("") }
    var email: String by rememberSaveable { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text("User Management", style = MaterialTheme.typography.headlineLarge)
            Text("Manage enrolled members and private module access. Administrators cannot be changed here.")
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enroll an existing Firebase identity", style = MaterialTheme.typography.titleMedium)
                    Text("Enrollment creates an active member with no module grants. It does not create a Firebase account.")
                    OutlinedTextField(value = firebaseUid, onValueChange = { value: String ->
                        if (value.length <= 256) firebaseUid = value
                    },
                        label = { Text("Firebase UID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = email, onValueChange = { value: String ->
                        if (value.length <= 320) email = value
                    },
                        label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Button(onClick = { model.enroll(firebaseUid, email) { firebaseUid = ""; email = "" } },
                        enabled = !state.enrolling && firebaseUid.isNotBlank() && email.isNotBlank()) {
                        Text(if (state.enrolling) "Enrolling…" else "Enroll member")
                    }
                    state.enrollError?.let { ErrorText(it) }
                    state.enrollmentMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("Enrolled users", style = MaterialTheme.typography.titleLarge)
                OutlinedButton(onClick = model::refresh, enabled = !state.loading && state.savingUserId == null) {
                    Text("Refresh")
                }
            }
            if (state.loading) CircularProgressIndicator()
            state.loadError?.let { ErrorText(it) }
            if (!state.loading && state.loadError == null && state.users.isEmpty()) Text("No enrolled users.")
        }
        items(state.users, key = { it.id }) { user ->
            UserCard(user, state.savingUserId == user.id, state.userErrors[user.id],
                state.savedUserId == user.id, model::saveAccess)
        }
        item {
            Text("Email and display name are read-only here. They synchronize from the verified Firebase identity on the user's next authenticated request.",
                style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun UserCard(
    user: EnrolledUser,
    saving: Boolean,
    error: String?,
    saved: Boolean,
    onSave: (EnrolledUser, Boolean, List<String>) -> Unit
) {
    var expanded by rememberSaveable(user.id) { mutableStateOf(false) }
    var active by remember(user) { mutableStateOf(user.isActive) }
    var grants by remember(user) { mutableStateOf(user.modules) }
    val changed = canEditAccess(user) &&
        (active != user.isActive || replacementGrants(grants) != replacementGrants(user.modules))
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.fillMaxWidth().clickable { expanded = !expanded }) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(user.displayName?.takeIf { it.isNotBlank() } ?: user.email,
                        style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(if (expanded) "Collapse ▲" else "Expand ▼")
                }
                if (!user.displayName.isNullOrBlank()) Text(user.email, style = MaterialTheme.typography.bodySmall)
                Text("${if (canEditAccess(user)) "Member" else "Administrator"} • ${if (user.isActive) "Active" else "Inactive"}")
                Text("Last login: ${lastLoginLabel(user.lastLoginAt)}", style = MaterialTheme.typography.bodySmall)
                if (changed) Text("Unsaved changes", color = MaterialTheme.colorScheme.primary)
            }
            if (expanded) {
                Text("Firebase UID: ${user.firebaseUid}", style = MaterialTheme.typography.bodySmall)
                if (!canEditAccess(user)) {
                    Text("Implicit access to every private module. Administrator access is managed outside this screen.")
                } else {
                    SettingCheckbox("Active account", active, !saving) { active = it }
                    Text("Private module grants", fontWeight = FontWeight.SemiBold)
                    Text("Saving replaces this member's complete grant set. Clear every box to revoke all grants.",
                        style = MaterialTheme.typography.bodySmall)
                    grantOptions(user.modules).forEach { option ->
                        SettingCheckbox(option.label, option.key in grants, !saving) { checked ->
                            grants = if (checked) replacementGrants(grants + option.key)
                                else grants.filterNot { it == option.key }
                        }
                    }
                    error?.let { ErrorText(it) }
                    if (saved && !changed) Text("Access saved.", color = MaterialTheme.colorScheme.primary)
                    Button(onClick = { onSave(user, active, grants) }, enabled = changed && !saving) {
                        Text(if (saving) "Saving…" else "Save access")
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingCheckbox(label: String, checked: Boolean, enabled: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
        Text(label, modifier = Modifier.clickable(enabled = enabled) { onCheckedChange(!checked) })
    }
}

@Composable
private fun ErrorText(message: String) {
    Text(message, color = MaterialTheme.colorScheme.error)
}

private fun lastLoginLabel(value: String?): String {
    if (value == null) return "Never"
    return runCatching {
        DateTimeFormatter.ofPattern("MMM d, yyyy h:mm a")
            .withZone(ZoneId.systemDefault()).format(Instant.parse(value))
    }.getOrDefault("Unknown")
}
