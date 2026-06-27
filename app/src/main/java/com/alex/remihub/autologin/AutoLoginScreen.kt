package com.alex.remihub.autologin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch

import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.flow.StateFlow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoLoginScreen(viewModel: AutoLoginViewModel = viewModel()) {
    val isSubmitting by viewModel.isSubmitting.collectAsStateCompat()
    val lastResponse by viewModel.lastResponse.collectAsStateCompat()
    val error by viewModel.error.collectAsStateCompat()

    val snackbarHostState = remember { SnackbarHostState() }

    val networks = listOf("FanDuel")
    var selectedNetwork by rememberSaveable { mutableStateOf(networks.first()) }
    var code by rememberSaveable { mutableStateOf("") }
    var networkExpanded by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("TV Auto Login") },
                scrollBehavior = null
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Authenticate streaming apps from your phone.",
                style = MaterialTheme.typography.bodyLarge
            )

            Text(
                text = "Enter the TV code exactly as shown on screen, then submit the request.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(8.dp))

            ExposedDropdownMenuBox(
                expanded = networkExpanded,
                onExpandedChange = { networkExpanded = !networkExpanded }
            ) {
                OutlinedTextField(
                    value = selectedNetwork,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Network") },
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = networkExpanded)
                    },
                    modifier = Modifier
                        .menuAnchor()
                        .fillMaxWidth()
                )

                ExposedDropdownMenu(
                    expanded = networkExpanded,
                    onDismissRequest = { networkExpanded = false }
                ) {
                    networks.forEach { network ->
                        DropdownMenuItem(
                            text = { Text(network) },
                            onClick = {
                                selectedNetwork = network
                                networkExpanded = false
                            }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = code,
                onValueChange = { input ->
                    code = input
                        .uppercase()
                        .filter { it.isLetterOrDigit() }
                        .take(12)
                },
                label = { Text("TV Code") },
                supportingText = { Text("Example: DYYDCRHJ") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            message = "Sending request...",
                            duration = SnackbarDuration.Short
                        )
                    }

                    viewModel.submit(
                        network = selectedNetwork.lowercase(),
                        code = code
                    ) { success, message ->
                        scope.launch {
                            val snackbarText = if (success) {
                                "Request sent. $message"
                            } else {
                                "Request failed: $message"
                            }

                            snackbarHostState.showSnackbar(
                                message = snackbarText,
                                duration = if (success) SnackbarDuration.Short else SnackbarDuration.Long
                            )
                        }
                    }
                },
                enabled = code.isNotBlank() && !isSubmitting,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isSubmitting) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(
                            modifier = Modifier.height(18.dp),
                            strokeWidth = 2.dp
                        )
                        Text("Sending Request...")
                    }
                } else {
                    Text("Authenticate")
                }
            }

            if (error != null) {
                StatusCard(
                    title = "Latest Error",
                    body = error!!,
                    success = false
                )
            }

            if (lastResponse != null) {
                val response = lastResponse!!

                StatusCard(
                    title = if (response.success) "Last Request Succeeded" else "Last Request Failed",
                    body = response.message,
                    success = response.success,
                    elapsedSec = response.elapsed_sec
                )

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Request Log",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        for (index in response.logs.indices) {
                            val line = response.logs[index]

                            Text(
                                text = "• $line",
                                style = MaterialTheme.typography.bodyMedium
                            )

                            if (index != response.logs.lastIndex) {
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Divider()
                        Spacer(modifier = Modifier.height(8.dp))

                        TextButton(
                            onClick = { viewModel.clearResult() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Clear Result")
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(error) {
        error ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(
            message = "Request failed: $error",
            duration = SnackbarDuration.Long
        )
    }
}

@Composable
private fun StatusCard(
    title: String,
    body: String,
    success: Boolean,
    elapsedSec: Double? = null
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (success) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.errorContainer
            }
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    imageVector = if (success) Icons.Default.CheckCircle else Icons.Default.Warning,
                    contentDescription = null
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium)

            elapsedSec?.let {
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null
                    )
                    Text(
                        text = "Elapsed: ${"%.2f".format(it)}s",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

/**
 * Small helper so you don’t have to import lifecycle-compose repeatedly in every snippet.
 * If you already have lifecycle-runtime-compose, this works fine.
 */

@Composable
private fun <T> StateFlow<T>.collectAsStateCompat(): State<T> {
    return this.collectAsState()
}