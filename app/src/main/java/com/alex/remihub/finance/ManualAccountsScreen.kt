package com.alex.remihub.finance

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

private fun categoryTitle(value: String): String = when (value) {
    "hsa" -> "HSA"
    else -> value.replaceFirstChar { it.uppercaseChar() }
}

private fun accountBalance(value: String): String = runCatching {
    NumberFormat.getCurrencyInstance(Locale.US).format(BigDecimal(value))
}.getOrDefault(value)

@Composable
private fun ManualPage(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()) { content() }
    }
}

@Composable
fun ManualAccountsListScreen(
    viewModel: ManualAccountsViewModel,
    onBack: () -> Unit,
    onCreate: () -> Unit,
    onAccount: (String) -> Unit
) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(Unit) { viewModel.loadAccounts() }
    ManualPage {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onBack) { Text("Back") }
                    Text("Manual Accounts", style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                }
                Text("Balances maintained by you. Monthly net-worth snapshots update on their normal schedule.",
                    style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        viewModel.startCreate()
                        onCreate()
                    }) { Text("Add account") }
                    OutlinedButton(onClick = viewModel::loadAccounts, enabled = !state.loading) {
                        Text("Refresh")
                    }
                }
            }
            if (state.loading) item { CircularProgressIndicator() }
            state.error?.let { error -> item { Text(error, color = MaterialTheme.colorScheme.error) } }
            state.success?.let { success -> item { Text(success, color = MaterialTheme.colorScheme.primary) } }
            if (!state.loading && state.accounts.isEmpty() && state.error == null) {
                item { Text("No manual accounts yet.") }
            }
            items(state.accounts, key = { it.id }) { account ->
                Card(modifier = Modifier.fillMaxWidth().clickable { onAccount(account.id) },
                    shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(account.name, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f))
                            Text(accountBalance(account.currentBalance), fontWeight = FontWeight.Bold)
                        }
                        Text("${categoryTitle(account.assetCategory)} • ${categoryTitle(account.classification)} • Manual",
                            style = MaterialTheme.typography.bodySmall)
                        if (!account.active) Text("Archived", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
fun ManualAccountDetailScreen(
    accountId: String,
    viewModel: ManualAccountsViewModel,
    onBack: () -> Unit,
    onEdit: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(accountId) { viewModel.loadDetail(accountId) }
    ManualPage {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(onClick = onBack) { Text("Back to Manual Accounts") }
            if (state.loading) CircularProgressIndicator()
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            state.success?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            val account = state.selected?.takeIf { it.id == accountId }
            if (account != null) {
                Text(account.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(accountBalance(account.currentBalance), style = MaterialTheme.typography.headlineMedium)
                Text("${categoryTitle(account.assetCategory)} • ${categoryTitle(account.classification)} • Manual account")
                Text("Balance as of ${account.asOfDate}")
                Text(if (account.includeInNetWorth) "Included in future net-worth snapshots"
                    else "Excluded from future net-worth snapshots")
                Text(if (account.active) "Active" else "Archived")
                account.notes?.takeIf { it.isNotBlank() }?.let { Text("Notes: $it") }
                Button(onClick = onEdit) { Text("Edit account") }
            }
        }
    }
}

@Composable
fun ManualAccountEditorScreen(
    accountId: String?,
    viewModel: ManualAccountsViewModel,
    onBack: () -> Unit,
    onSaved: (ManualAccount) -> Unit
) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(accountId) {
        if (accountId != null) viewModel.startEdit(accountId)
    }
    val draft = state.draft
    val errors = state.fieldErrors
    ManualPage {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TextButton(onClick = onBack, enabled = !state.saving) { Text("Back") }
            Text(if (accountId == null) "Add Manual Account" else "Edit Manual Account",
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            if (state.loading && accountId != null) CircularProgressIndicator()
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (accountId == null || state.selected?.id == accountId) {
                OutlinedTextField(value = draft.name,
                    onValueChange = { viewModel.editDraft { old -> old.copy(name = it) } },
                    label = { Text("Account name") }, modifier = Modifier.fillMaxWidth(),
                    isError = errors.containsKey("name"), supportingText = { errors["name"]?.let { Text(it) } })

                Text("Classification", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("asset", "liability").forEach { value ->
                        FilterChip(selected = draft.classification == value,
                            onClick = {
                                viewModel.editDraft { old -> old.copy(
                                    classification = value,
                                    assetCategory = if (value == "liability") "liability" else "retirement"
                                ) }
                            }, label = { Text(categoryTitle(value)) })
                    }
                }
                if (draft.classification == "asset") {
                    var categoriesOpen by remember { mutableStateOf(false) }
                    Box {
                        OutlinedButton(onClick = { categoriesOpen = true }) {
                            Text("Category: ${categoryTitle(draft.assetCategory)}")
                        }
                        DropdownMenu(expanded = categoriesOpen, onDismissRequest = { categoriesOpen = false }) {
                            manualAssetCategories.forEach { category ->
                                DropdownMenuItem(text = { Text(categoryTitle(category)) }, onClick = {
                                    viewModel.editDraft { it.copy(assetCategory = category) }
                                    categoriesOpen = false
                                })
                            }
                        }
                    }
                } else Text("Category: Liability")
                errors["assetCategory"]?.let { Text(it, color = MaterialTheme.colorScheme.error) }

                OutlinedTextField(value = draft.currentBalance,
                    onValueChange = { viewModel.editDraft { old -> old.copy(currentBalance = it) } },
                    label = { Text("Current balance") }, prefix = { Text("$") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(), isError = errors.containsKey("currentBalance"),
                    supportingText = { errors["currentBalance"]?.let { Text(it) } })
                OutlinedTextField(value = draft.asOfDate,
                    onValueChange = { viewModel.editDraft { old -> old.copy(asOfDate = it) } },
                    label = { Text("Balance date (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth(),
                    isError = errors.containsKey("asOfDate"),
                    supportingText = { errors["asOfDate"]?.let { Text(it) } })
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Include in future net worth snapshots", modifier = Modifier.weight(1f))
                    Switch(checked = draft.includeInNetWorth,
                        onCheckedChange = { viewModel.editDraft { old -> old.copy(includeInNetWorth = it) } })
                }
                OutlinedTextField(value = draft.notes,
                    onValueChange = { viewModel.editDraft { old -> old.copy(notes = it) } },
                    label = { Text("Notes (optional)") }, modifier = Modifier.fillMaxWidth(),
                    minLines = 3, isError = errors.containsKey("notes"),
                    supportingText = { errors["notes"]?.let { Text(it) } })
                if (accountId != null) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Active account", modifier = Modifier.weight(1f))
                        Switch(checked = draft.active,
                            onCheckedChange = { viewModel.editDraft { old -> old.copy(active = it) } })
                    }
                }
                Button(onClick = { viewModel.save(accountId, onSaved) }, enabled = !state.saving) {
                    Text(if (state.saving) "Saving…" else "Save account")
                }
            }
        }
    }
}
