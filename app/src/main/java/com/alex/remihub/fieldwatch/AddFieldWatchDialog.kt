package com.alex.remihub.fieldwatch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddFieldWatchDialog(
    onDismiss: () -> Unit,
    onAdd: (String, LocalDate) -> Unit
) {
    val presetFields = listOf(
        "Walter J Long W",
        "Walter J Long X",
        "Walter J Long Y",
        "Walter J Long Z",
        "Liberty I",
        "Liberty J",
        "Liberty L",
        "Liberty M",
        "Liberty N",
        "Liberty O",
        "Liberty Q",
        "Liberty R",
        "Liberty S",
        "Liberty T",
        "Plains Lower",
        "Plains Upper",
        "Union U",
        "Wyandot H",
        "Ridge Junior School",
        "Custom..."  // <- special last option
    )

    var selectedField by remember { mutableStateOf(presetFields[0]) }
    var customFieldName by remember { mutableStateOf("") }

    var dateText by remember { mutableStateOf(LocalDate.now().toString()) }
    var parsedDate by remember { mutableStateOf(LocalDate.now()) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.medium, tonalElevation = 8.dp) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Add Field Watch", style = MaterialTheme.typography.titleLarge)

                // Dropdown menu
                var expanded by remember { mutableStateOf(false) }

                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { expanded = !expanded }
                ) {
                    OutlinedTextField(
                        readOnly = true,
                        value = selectedField,
                        onValueChange = {},
                        label = { Text("Select Field") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    )
                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        presetFields.forEach { field ->
                            DropdownMenuItem(
                                text = { Text(field) },
                                onClick = {
                                    selectedField = field
                                    expanded = false
                                }
                            )
                        }
                    }
                }

                // Freeform entry if "Custom…" selected
                if (selectedField == "Custom...") {
                    OutlinedTextField(
                        value = customFieldName,
                        onValueChange = { customFieldName = it },
                        label = { Text("Custom Field Name") },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    )
                }

                // Date field
                OutlinedTextField(
                    value = dateText,
                    onValueChange = { new ->
                        dateText = new
                        runCatching { LocalDate.parse(new) }
                            .onSuccess { parsedDate = it }
                    },
                    label = { Text("Target Date (YYYY-MM-DD)") },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                )

                // Buttons
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                    TextButton(onClick = {
                        val finalName = if (selectedField == "Custom...") customFieldName else selectedField
                        if (finalName.isNotBlank()) {
                            onAdd(finalName, parsedDate)
                        }
                    }) {
                        Text("Add")
                    }
                }
            }
        }
    }
}


