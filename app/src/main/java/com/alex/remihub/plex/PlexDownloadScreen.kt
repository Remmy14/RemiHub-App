package com.alex.remihub.plex

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import android.widget.Toast
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenuItem
import com.alex.remihub.common.RetrofitClient



@Composable
fun PlexDownloaderScreen() {
    var url by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Movies") }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var recentDownloads by remember { mutableStateOf<List<DownloadEntry>>(emptyList()) }

    // Load the recent requests on screen load
    LaunchedEffect(Unit) {
        try {
            recentDownloads = loadRecentDownloads()
        } catch (e: Exception) {
            Log.e("RemiHub", "Failed to load recent downloads", e)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(modifier = Modifier.height(24.dp))
        Text("Plex Downloader", style = MaterialTheme.typography.headlineMedium)

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Name") },
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            label = { Text("Download links") },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Paste one link per line") },
            supportingText = { Text("Enter one or more links. Use a new line for each link.") },
            singleLine = false,
            minLines = 2,
            maxLines = 6
        )

        var expanded by remember { mutableStateOf(false) }
        val categories = listOf("Movies", "TV")

        Box {
            OutlinedTextField(
                value = selectedCategory,
                onValueChange = {},
                label = { Text("Category") },
                modifier = Modifier.fillMaxWidth(),
                readOnly = true,
                trailingIcon = {
                    Icon(
                        imageVector = Icons.Default.ArrowDropDown,
                        contentDescription = null,
                        Modifier.clickable { expanded = true }
                    )
                }
            )

            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                categories.forEach {
                    DropdownMenuItem(
                        text = { Text(it) },
                        onClick = {
                            selectedCategory = it
                            expanded = false
                        }
                    )
                }
            }
        }

        // Submit Download Request Button
        Button(
            onClick = {
                scope.launch {
                    val success = try {
                        submitPlexDownload(
                            service = RetrofitClient.plexServerService,
                            url = url,
                            name = name,
                            category = selectedCategory
                        )
                    } catch (e: Exception) {
                        Log.e("RemiHub", "Error adding download", e)
                        false
                    }
                    val msg = if (success) "Download added!" else "Failed to add download"
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()

                    if (success) {
                        url = ""
                        // Refresh the recent list after successful submission
                        try {
                            recentDownloads = loadRecentDownloads()
                        } catch (e: Exception) {
                            Log.e("RemiHub", "Failed to reload recent downloads", e)
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = canSubmitPlexDownload(url, name)
        ) {
            Text("Add Download")
        }

        // Recent Download Requests List
        Spacer(modifier = Modifier.height(24.dp))
        Text("Recent Downloads", style = MaterialTheme.typography.titleMedium)

        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(recentDownloads) { item ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Name: ${item.name}", style = MaterialTheme.typography.titleSmall)
                        Text("URL: ${item.url}", style = MaterialTheme.typography.bodySmall)
                        Text("Category: ${item.category}", style = MaterialTheme.typography.bodySmall)
                        Text("Requested: ${item.requested_at}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

    }
}

internal fun canSubmitPlexDownload(url: String, name: String): Boolean {
    return url.isNotBlank() && name.isNotBlank()
}

internal suspend fun submitPlexDownload(
    service: PlexServerService,
    url: String,
    name: String,
    category: String
): Boolean {
    if (!canSubmitPlexDownload(url, name)) {
        return false
    }

    val response = service.sendDownloadToBackend(
        PlexDownloadRequest(
            url = url,
            name = name,
            category = category
        )
    )
    return response.success
}

suspend fun loadRecentDownloads(): List<DownloadEntry> {
    return try {
        val response = RetrofitClient.plexServerService.getRecentPlexRequests()
        if (response.success) response.data else emptyList()
    } catch (e: Exception) {
        Log.e("RemiHub", "Error on load", e)
        emptyList()
    }
}
