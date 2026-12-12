package com.alex.remihub.fieldwatch

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import com.alex.remihub.ui.ModuleIntro
import com.alex.remihub.ui.StatePanel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FieldWatchScreen(viewModel: FieldWatchViewModel = viewModel()) {
    val watches by viewModel.watches.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val error by viewModel.error.collectAsState()

    var showAddDialog by remember { mutableStateOf(false) }
    var watchToDelete by remember { mutableStateOf<FieldWatchEntry?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingSnackbarMessage by remember { mutableStateOf<String?>(null) }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddDialog = true }) {
                Text("+")
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(modifier = Modifier
            .padding(padding)
            .fillMaxSize()
            .padding(16.dp)) {

            ModuleIntro("Field conditions", "Field Watcher", "Game day watches")
            Spacer(modifier = Modifier.height(12.dp))
            if (isLoading) StatePanel("Loading watches", "Checking field conditions…")
            error?.let { StatePanel("Watches unavailable", it, isError = true) }
            if (!isLoading && error == null && watches.isEmpty()) {
                StatePanel("No active watches", "Add a field and date to start watching.",
                    action = "Add watch", onAction = { showAddDialog = true })
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Active Watches",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(vertical = 12.dp)
            )

            LazyColumn {
                items(watches) { watch ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(16.dp)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(text = watch.field_name, style = MaterialTheme.typography.titleMedium)
                                val parsedDate = runCatching { LocalDate.parse(watch.target_date) }.getOrNull()
                                Text(text = "Game day: ${parsedDate?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)) ?: watch.target_date}")
                                if (parsedDate == LocalDate.now() && watch.last_known_status != null) {
                                    Text("Status: ${watch.last_known_status}", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                            IconButton(onClick = { watchToDelete = watch }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete")
                            }
                        }
                    }
                }
            }
        }
    }

    // Delete confirmation dialog
    watchToDelete?.let { watch ->
        AlertDialog(
            onDismissRequest = { watchToDelete = null },
            confirmButton = {
                TextButton(onClick = {
                    watchToDelete = null
                    viewModel.deleteWatch(watch.id)
                    pendingSnackbarMessage = "Field Watch deleted..."
                }) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { watchToDelete = null }) {
                    Text("Cancel")
                }
            },
            title = { Text("Delete Field Watch") },
            text = { Text("Are you sure you want to delete ${watch.field_name}?") }
        )
    }

    pendingSnackbarMessage?.let { message ->
        LaunchedEffect(message) {
            snackbarHostState.showSnackbar(message)
            pendingSnackbarMessage = null
        }
    }

    if (showAddDialog) {
        AddFieldWatchDialog(
            onDismiss = { showAddDialog = false },
            onAdd = { fieldName, date ->
                viewModel.addWatch(fieldName, date)
                showAddDialog = false
            }
        )
    }
}
