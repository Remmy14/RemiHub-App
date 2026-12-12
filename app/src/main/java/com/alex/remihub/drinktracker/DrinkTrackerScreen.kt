package com.alex.remihub.drinktracker

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.alex.remihub.common.RetrofitClient
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.alex.remihub.ui.ModuleIntro
import com.alex.remihub.ui.StatePanel

private enum class TrackerTab { Journal, Drinks, Statistics }
private fun splitList(value: String) = value.split(',').map { it.trim() }.filter { it.isNotEmpty() }
private fun displayTime(value: String): String = try {
    OffsetDateTime.parse(value).atZoneSameInstant(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("MMM d, h:mm a"))
} catch (_: Exception) { value }

@Composable
private fun DateButton(label: String, date: LocalDate, onChange: (LocalDate) -> Unit) {
    val context = LocalContext.current
    OutlinedButton(onClick = {
        DatePickerDialog(context, { _, year, month, day -> onChange(LocalDate.of(year, month + 1, day)) },
            date.year, date.monthValue - 1, date.dayOfMonth).show()
    }) { Text("$label: $date") }
}

@Composable
private fun TimeButton(label: String, value: String, onChange: (String) -> Unit) {
    val context = LocalContext.current
    val date = remember(value) { runCatching { LocalDateTime.parse(value) }.getOrDefault(LocalDateTime.now()) }
    OutlinedButton(onClick = {
        DatePickerDialog(context, { _, year, month, day ->
            TimePickerDialog(context, { _, hour, minute ->
                onChange(LocalDateTime.of(year, month + 1, day, hour, minute).format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")))
            }, date.hour, date.minute, false).show()
        }, date.year, date.monthValue - 1, date.dayOfMonth).show()
    }) { Text("$label: ${date.format(DateTimeFormatter.ofPattern("MMM d, h:mm a"))}") }
}

@Composable
private fun ErrorLine(error: String?) {
    if (error != null) StatePanel("Tracker unavailable", error, Modifier.padding(8.dp), isError = true)
}

@Composable
fun DrinkTrackerScreen(onBack: () -> Unit, vm: DrinkTrackerViewModel = viewModel()) {
    val state = vm.state
    var tab by remember { mutableStateOf(TrackerTab.Journal) }
    var editingDrink by remember { mutableStateOf<Drink?>(null) }
    var editingConsumption by remember { mutableStateOf<Consumption?>(null) }
    var editingReaction by remember { mutableStateOf<Reaction?>(null) }
    var editor by remember { mutableStateOf<String?>(null) }
    var initialDrink by remember { mutableStateOf<String?>(null) }
    var reactionDay by remember { mutableStateOf<LocalDate?>(null) }
    var filtering by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    fun close() { editor = null; editingDrink = null; editingConsumption = null; editingReaction = null; initialDrink = null; reactionDay = null; vm.clearError() }
    if (confirming != null) AlertDialog(onDismissRequest = { confirming = null },
        title = { Text("Confirm action") }, text = { Text(confirming!!.first) },
        confirmButton = { TextButton(onClick = { val action = confirming!!.second; confirming = null; action() }) { Text("Confirm") } },
        dismissButton = { TextButton(onClick = { confirming = null }) { Text("Cancel") } })

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { if (editor != null) close() else onBack() }) { Text("Back") }
            ModuleIntro("Wellbeing", "Drink Tracker", "Journal and reactions", Modifier.weight(1f))
        }
        if (editor == null) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TrackerTab.entries.forEach { item ->
                    FilterChip(selected = tab == item, onClick = { tab = item; vm.clearError() },
                        label = { Text(item.name) })
                }
            }
        }
        ErrorLine(state.error)
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        when (editor) {
            "drink" -> DrinkEditor(editingDrink, state.saving, vm, onDone = { close() }, onCancel = ::close)
            "consumption" -> ConsumptionEditor(editingConsumption, initialDrink, state.drinks, state.saving, vm,
                onDone = ::close, onCancel = ::close)
            "reaction" -> ReactionEditor(editingReaction, reactionDay, state, vm, onDone = ::close, onCancel = ::close)
            else -> when (tab) {
                TrackerTab.Journal -> Journal(state, vm,
                    onLogDrink = { close(); editor = "consumption" },
                    onLogReaction = { day -> close(); reactionDay = day; editor = "reaction" },
                    onEditConsumption = { close(); editingConsumption = it; editor = "consumption" },
                    onEditReaction = { close(); editingReaction = it; editor = "reaction" },
                    onConfirm = { message, action -> confirming = message to action },
                    filtering = filtering, toggleFilter = { filtering = !filtering })
                TrackerTab.Drinks -> DrinksTab(state, vm,
                    onNew = { close(); editor = "drink" },
                    onEdit = { close(); editingDrink = it; editor = "drink" },
                    onLog = { close(); initialDrink = it.id; tab = TrackerTab.Journal; editor = "consumption" },
                    onConfirm = { message, action -> confirming = message to action })
                TrackerTab.Statistics -> StatisticsTab(state, vm)
            }
        }
    }
}

@Composable
private fun PeriodFilter(state: TrackerState, vm: DrinkTrackerViewModel) {
    var start by remember(state.start) { mutableStateOf(state.start) }
    var end by remember(state.end) { mutableStateOf(state.end) }
    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DateButton("From", start) { start = it }
            DateButton("To", end) { end = it }
        }
        Row {
            TextButton(onClick = { vm.setRange(start, end) }) { Text("Apply") }
            TextButton(onClick = { vm.setRange(state.start.minusDays(30), state.end) }) { Text("Older 30 days") }
        }
    }
}

@Composable
private fun Journal(state: TrackerState, vm: DrinkTrackerViewModel, onLogDrink: () -> Unit,
    onLogReaction: (LocalDate?) -> Unit, onEditConsumption: (Consumption) -> Unit,
    onEditReaction: (Reaction) -> Unit, onConfirm: (String, () -> Unit) -> Unit,
    filtering: Boolean, toggleFilter: () -> Unit) {
    val entries = remember(state.consumptions, state.reactions) { journalEntries(state.consumptions, state.reactions) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onLogDrink) { Text("Log drink") }
                Button(onClick = { onLogReaction(null) }) { Text("Log reaction") }
            }
            TextButton(onClick = toggleFilter) { Text("History filter: ${state.start} to ${state.end}") }
            if (filtering) PeriodFilter(state, vm)
        }
        if (entries.isEmpty() && !state.loading) item { Text("No entries in this period. Log a drink or reaction to begin.") }
        items(entries, key = { "${it.javaClass.simpleName}-${it.id}" }) { entry ->
            val day = try { OffsetDateTime.parse(entry.time).atZoneSameInstant(ZoneId.systemDefault()).toLocalDate() } catch (_: Exception) { LocalDate.now() }
            Column(Modifier.fillMaxWidth()) {
                val firstForDay = entries.indexOf(entry) == 0 || runCatching {
                    OffsetDateTime.parse(entries[entries.indexOf(entry) - 1].time).atZoneSameInstant(ZoneId.systemDefault()).toLocalDate() != day
                }.getOrDefault(true)
                if (firstForDay) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(day.format(DateTimeFormatter.ofPattern("EEEE, MMM d")), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    TextButton(onClick = { onLogReaction(day) }) { Text("+ Reaction") }
                }
                when (entry) {
                    is JournalEntry.DrinkEntry -> ConsumptionRow(entry.value, vm, onEditConsumption, onConfirm)
                    is JournalEntry.ReactionEntry -> ReactionRow(entry.value, state.symptoms, vm, onEditReaction, onConfirm)
                }
                Divider()
            }
        }
    }
}

@Composable
private fun ConsumptionRow(value: Consumption, vm: DrinkTrackerViewModel, onEdit: (Consumption) -> Unit,
    onConfirm: (String, () -> Unit) -> Unit) {
    Column {
        Text(value.drink_snapshot.name, fontWeight = FontWeight.SemiBold)
        Text("${displayTime(value.consumed_at)} · ${value.quantity} ${value.quantity_unit}")
        Text(when (value.reaction_state) { "reaction" -> "Reaction recorded (${value.reaction_count})"; "no_reaction" -> "Explicit no reaction"; else -> "Reaction not recorded" }, style = MaterialTheme.typography.bodySmall)
        if (!value.notes.isNullOrBlank()) Text(value.notes)
        Row {
            TextButton(onClick = { onEdit(value) }) { Text("Edit") }
            if (value.reaction_state != "reaction") TextButton(onClick = {
                vm.run(action = { assess(value.id, value.reaction_state != "no_reaction") })
            }) { Text(if (value.reaction_state == "no_reaction") "Clear assessment" else "Mark no reaction") }
            TextButton(onClick = { onConfirm("Delete this consumption? Linked reactions must be unlinked first.") { vm.run(action = { deleteConsumption(value.id) }) } }) { Text("Delete") }
        }
    }
}

@Composable
private fun ReactionRow(value: Reaction, symptoms: List<Symptom>, vm: DrinkTrackerViewModel,
    onEdit: (Reaction) -> Unit, onConfirm: (String, () -> Unit) -> Unit) {
    Column {
        Text("Reaction · ${value.severity}/10", fontWeight = FontWeight.SemiBold)
        Text(displayTime(value.occurred_at))
        val names = value.symptom_ids.mapNotNull { id -> symptoms.find { it.id == id }?.name }
        if (names.isNotEmpty()) Text(names.joinToString(", "))
        if (!value.notes.isNullOrBlank()) Text(value.notes)
        ReactionPhotos(value.id, vm, onConfirm)
        Row {
            TextButton(onClick = { onEdit(value) }) { Text("Edit") }
            TextButton(onClick = { onConfirm("Delete this reaction and its photos?") { vm.run(action = { deleteReaction(value.id) }) } }) { Text("Delete") }
        }
    }
}

@Composable
private fun ReactionPhotos(id: String, vm: DrinkTrackerViewModel, onConfirm: (String, () -> Unit) -> Unit) {
    var photos by remember(id) { mutableStateOf<List<ReactionPhoto>>(emptyList()) }
    LaunchedEffect(id) { vm.photos(id) { photos = it } }
    if (photos.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        photos.forEach { photo -> Column {
            var full by remember(photo.id) { mutableStateOf(false) }
            PrivateTrackerImage(if (full) photo.original_url else photo.thumbnail_url,
                Modifier.size(if (full) 220.dp else 88.dp).clickable { full = !full })
            TextButton(onClick = { onConfirm("Delete this photo?") {
                vm.run({ deletePhoto(id, photo.id) }, onSuccess = { photos = photos.filterNot { it.id == photo.id } })
            } }) { Text("Remove") }
        } }
    }
}

@Composable
private fun PrivateTrackerImage(url: String, modifier: Modifier) {
    val context = LocalContext.current
    val loader = remember { ImageLoader.Builder(context).okHttpClient(RetrofitClient.okHttpClient).build() }
    val request = remember(url) { ImageRequest.Builder(context).data(RetrofitClient.BASE_URL.trimEnd('/') + url)
        .memoryCachePolicy(CachePolicy.DISABLED).diskCachePolicy(CachePolicy.DISABLED).build() }
    AsyncImage(model = request, imageLoader = loader, contentDescription = "Reaction photo", modifier = modifier)
}

@Composable
private fun DrinkEditor(current: Drink?, saving: Boolean, vm: DrinkTrackerViewModel,
    onDone: (Drink) -> Unit, onCancel: () -> Unit) {
    var name by remember(current?.id) { mutableStateOf(current?.name ?: "") }
    var brand by remember(current?.id) { mutableStateOf(current?.brand ?: "") }
    var type by remember(current?.id) { mutableStateOf(current?.drink_type ?: "") }
    var abv by remember(current?.id) { mutableStateOf(current?.abv ?: "") }
    var ingredients by remember(current?.id) { mutableStateOf(current?.ingredients?.joinToString(", ") ?: "") }
    var mixers by remember(current?.id) { mutableStateOf(current?.mixers?.joinToString(", ") ?: "") }
    var notes by remember(current?.id) { mutableStateOf(current?.notes ?: "") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(if (current == null) "New drink" else "Edit drink", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(name, { name = it }, label = { Text("Name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(brand, { brand = it }, label = { Text("Brand") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(type, { type = it }, label = { Text("Type") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(abv, { abv = it }, label = { Text("ABV %") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(ingredients, { ingredients = it }, label = { Text("Ingredients, comma separated") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(mixers, { mixers = it }, label = { Text("Mixers, comma separated") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
        Row {
            Button(enabled = !saving && name.isNotBlank() && (abv.isBlank() || (abv.toDoubleOrNull()?.let { it in 0.0..100.0 } == true)), onClick = {
                vm.saveDrink(current?.id, trackerBody("name" to name.trim(), "brand" to brand.takeIf { it.isNotBlank() },
                    "drink_type" to type.takeIf { it.isNotBlank() }, "abv" to abv.takeIf { it.isNotBlank() },
                    "ingredients" to splitList(ingredients), "mixers" to splitList(mixers), "notes" to notes.takeIf { it.isNotBlank() })) { onDone(it) }
            }) { Text("Save drink") }
            TextButton(onClick = onCancel) { Text("Cancel") }
        }
    }
}

@Composable
private fun ConsumptionEditor(current: Consumption?, initialDrink: String?, drinks: List<Drink>, saving: Boolean,
    vm: DrinkTrackerViewModel, onDone: () -> Unit, onCancel: () -> Unit) {
    var selected by remember(current?.id, initialDrink) { mutableStateOf(current?.drink_id ?: initialDrink ?: "") }
    var whenLocal by remember(current?.id) { mutableStateOf(current?.consumed_at?.let { localTimestamp(it) } ?: LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"))) }
    var quantity by remember(current?.id) { mutableStateOf(current?.quantity ?: "1") }
    var unit by remember(current?.id) { mutableStateOf(current?.quantity_unit ?: "serving") }
    var notes by remember(current?.id) { mutableStateOf(current?.notes ?: "") }
    var createDrink by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    if (createDrink) {
        DrinkEditor(null, saving, vm, onDone = { drink -> selected = drink.id; createDrink = false }, onCancel = { createDrink = false })
        return
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(if (current == null) "Log drink" else "Edit consumption", style = MaterialTheme.typography.titleLarge)
        if (current == null) {
            OutlinedTextField(search, { search = it }, label = { Text("Find saved drink") }, modifier = Modifier.fillMaxWidth())
            drinks.filter { it.name.contains(search, true) || it.brand?.contains(search, true) == true }.take(15).forEach { drink ->
                Row(Modifier.fillMaxWidth().clickable { selected = drink.id }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected == drink.id, onClick = { selected = drink.id })
                    Text(drink.name + (drink.brand?.let { " · $it" } ?: ""))
                }
            }
            TextButton(onClick = { createDrink = true }) { Text("+ New drink") }
        } else Text(current.drink_snapshot.name, fontWeight = FontWeight.SemiBold)
        TimeButton("When", whenLocal) { whenLocal = it }
        OutlinedTextField(quantity, { quantity = it }, label = { Text("Quantity") }, modifier = Modifier.fillMaxWidth())
        Row {
            listOf("serving", "ml", "oz").forEach { option -> FilterChip(selected = unit == option, onClick = { unit = option }, label = { Text(option) }, modifier = Modifier.padding(end = 6.dp)) }
        }
        OutlinedTextField(notes, { notes = it }, label = { Text("Notes (optional)") }, modifier = Modifier.fillMaxWidth())
        Row {
            Button(enabled = !saving && selected.isNotBlank() && (quantity.toDoubleOrNull()?.let { it > 0 && it <= 10000 } == true), onClick = {
                val body = if (current == null) trackerBody("drink_id" to selected, "consumed_at" to offsetTimestamp(whenLocal),
                    "quantity" to quantity, "quantity_unit" to unit, "notes" to notes.takeIf { it.isNotBlank() })
                else trackerBody("consumed_at" to offsetTimestamp(whenLocal), "quantity" to quantity,
                    "quantity_unit" to unit, "notes" to notes.takeIf { it.isNotBlank() })
                vm.saveConsumption(current?.id, body, onDone)
            }) { Text("Save") }
            TextButton(onClick = onCancel) { Text("Cancel") }
        }
    }
}

@Composable
private fun DrinksTab(state: TrackerState, vm: DrinkTrackerViewModel, onNew: () -> Unit,
    onEdit: (Drink) -> Unit, onLog: (Drink) -> Unit, onConfirm: (String, () -> Unit) -> Unit) {
    var search by remember { mutableStateOf("") }
    var symptomName by remember { mutableStateOf("") }
    var manageSymptoms by remember { mutableStateOf(false) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(search, { search = it }, label = { Text("Search drinks") }, modifier = Modifier.weight(1f))
                TextButton(onClick = onNew) { Text("New") }
            }
            TextButton(onClick = { manageSymptoms = !manageSymptoms }) { Text(if (manageSymptoms) "Hide symptoms" else "Manage symptoms") }
            if (manageSymptoms) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(symptomName, { symptomName = it }, label = { Text("New symptom") }, modifier = Modifier.weight(1f))
                    TextButton(enabled = symptomName.isNotBlank(), onClick = { vm.addSymptom(symptomName) { symptomName = "" } }) { Text("Add") }
                }
                state.symptoms.forEach { symptom -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(symptom.name, Modifier.weight(1f))
                    TextButton(onClick = { onConfirm("Delete ${symptom.name}? Symptoms used by reactions cannot be deleted.") { vm.run(action = { deleteSymptom(symptom.id) }) } }) { Text("Delete") }
                } }
            }
        }
        items(state.drinks.filter { it.name.contains(search, true) || it.brand?.contains(search, true) == true || it.drink_type?.contains(search, true) == true }, key = { it.id }) { drink ->
            Column {
                Text(drink.name + (drink.brand?.let { " · $it" } ?: ""), fontWeight = FontWeight.SemiBold)
                Text(listOfNotNull(drink.drink_type, drink.abv?.let { "$it% ABV" }).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                Row {
                    TextButton(onClick = { onLog(drink) }) { Text("Log") }
                    TextButton(onClick = { onEdit(drink) }) { Text("Edit") }
                    TextButton(onClick = { onConfirm("Archive ${drink.name}? Past entries remain in the journal.") { vm.run(action = { archiveDrink(drink.id) }) } }) { Text("Archive") }
                }
                Divider()
            }
        }
    }
}

@Composable
private fun StatisticsTab(state: TrackerState, vm: DrinkTrackerViewModel) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Statistics", style = MaterialTheme.typography.titleLarge)
        PeriodFilter(state, vm)
        state.summary?.let { summary ->
            listOf(
                "Drinks" to summary.drink_count.toString(), "Drinking days" to summary.drinking_days.toString(),
                "Reactions" to summary.reaction_count.toString(), "Drinks with reactions" to summary.drinks_with_reaction.toString(),
                "Explicit no reaction" to summary.explicit_no_reaction_count.toString(), "Not recorded" to summary.not_recorded_count.toString(),
                "Average severity" to (summary.average_recorded_severity?.let { String.format(Locale.getDefault(), "%.1f", it) } ?: "—"),
                "Maximum severity" to (summary.maximum_recorded_severity?.toString() ?: "—")
            ).forEach { (label, value) -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(label); Text(value, fontWeight = FontWeight.Bold)
            } }
        }
    }
}

@Composable
private fun ReactionEditor(current: Reaction?, initialDay: LocalDate?, state: TrackerState,
    vm: DrinkTrackerViewModel, onDone: () -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    val startTime = remember(current?.id, initialDay) {
        current?.occurred_at?.let { localTimestamp(it) }
            ?: (initialDay?.atTime(LocalDateTime.now().toLocalTime()) ?: LocalDateTime.now())
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"))
    }
    var whenLocal by remember(startTime) { mutableStateOf(startTime) }
    var severity by remember(current?.id) { mutableIntStateOf(current?.severity ?: 0) }
    var selectedSymptoms by remember(current?.id) { mutableStateOf(current?.symptom_ids?.toSet() ?: emptySet()) }
    var selectedConsumptions by remember(current?.id) { mutableStateOf(current?.consumption_ids?.toSet() ?: emptySet()) }
    var onset by remember(current?.id) { mutableStateOf(current?.onset_at?.let { localTimestamp(it) } ?: "") }
    var duration by remember(current?.id) { mutableStateOf(current?.duration_minutes?.toString() ?: "") }
    var areas by remember(current?.id) { mutableStateOf(current?.body_areas?.joinToString(", ") ?: "") }
    var treatment by remember(current?.id) { mutableStateOf(current?.treatment ?: "") }
    var notes by remember(current?.id) { mutableStateOf(current?.notes ?: "") }
    var newSymptom by remember { mutableStateOf("") }
    var more by remember { mutableStateOf(false) }
    var olderOpen by remember { mutableStateOf(false) }
    var olderDate by remember { mutableStateOf(initialDay ?: LocalDate.now()) }
    var older by remember { mutableStateOf<List<Consumption>>(emptyList()) }
    var olderTotal by remember { mutableIntStateOf(0) }
    var linked by remember(current?.id) { mutableStateOf<List<Consumption>>(emptyList()) }
    val pending = remember { mutableStateListOf<Uri>() }
    var savedId by remember(current?.id) { mutableStateOf(current?.id) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
        uris.forEach { if (it !in pending) pending.add(it) }
    }
    LaunchedEffect(current?.id) {
        if (current?.consumption_ids?.isNotEmpty() == true) vm.linkedConsumptions(current.consumption_ids) { linked = it }
    }
    val sameDay = state.consumptions.filter {
        runCatching { OffsetDateTime.parse(it.consumed_at).atZoneSameInstant(ZoneId.systemDefault()).toLocalDate() == LocalDateTime.parse(whenLocal).toLocalDate() }.getOrDefault(false)
    }
    val options = (sameDay + linked + older).distinctBy { it.id }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(if (current == null) "Log reaction" else "Edit reaction", style = MaterialTheme.typography.titleLarge)
        TimeButton("Reaction time", whenLocal) { whenLocal = it }
        Text("Severity: $severity/10")
        Slider(value = severity.toFloat(), onValueChange = { severity = it.toInt() }, valueRange = 0f..10f, steps = 9)
        Text("Symptoms", fontWeight = FontWeight.SemiBold)
        if (state.symptoms.isEmpty()) Text("Add a symptom below or save without one.")
        state.symptoms.forEach { symptom -> Row(Modifier.fillMaxWidth().clickable {
            selectedSymptoms = if (symptom.id in selectedSymptoms) selectedSymptoms - symptom.id else selectedSymptoms + symptom.id
        }, verticalAlignment = Alignment.CenterVertically) {
            Checkbox(symptom.id in selectedSymptoms, onCheckedChange = {
                selectedSymptoms = if (it) selectedSymptoms + symptom.id else selectedSymptoms - symptom.id
            })
            Text(symptom.name)
        } }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(newSymptom, { newSymptom = it }, label = { Text("New symptom") }, modifier = Modifier.weight(1f))
            TextButton(enabled = newSymptom.isNotBlank(), onClick = { vm.addSymptom(newSymptom) { symptom ->
                selectedSymptoms = selectedSymptoms + symptom.id; newSymptom = ""
            } }) { Text("Add") }
        }
        Text("Related drinks (optional)", fontWeight = FontWeight.SemiBold)
        options.forEach { drink -> Row(Modifier.fillMaxWidth().clickable {
            selectedConsumptions = if (drink.id in selectedConsumptions) selectedConsumptions - drink.id else selectedConsumptions + drink.id
        }, verticalAlignment = Alignment.CenterVertically) {
            Checkbox(drink.id in selectedConsumptions, onCheckedChange = {
                selectedConsumptions = if (it) selectedConsumptions + drink.id else selectedConsumptions - drink.id
            })
            Text("${drink.drink_snapshot.name} · ${displayTime(drink.consumed_at)}")
        } }
        TextButton(onClick = { olderOpen = !olderOpen }) { Text(if (olderOpen) "Hide earlier drinks" else "Find earlier drinks") }
        if (olderOpen) {
            DateButton("Date", olderDate) { olderDate = it; older = emptyList(); olderTotal = 0 }
            TextButton(onClick = { vm.findConsumptions(olderDate, 0) { page -> older = page.items; olderTotal = page.total } }) { Text("Search date") }
            if (older.isEmpty()) Text("No earlier drinks loaded for this date.")
            if (older.size < olderTotal) TextButton(onClick = { vm.findConsumptions(olderDate, older.size) { page ->
                older = (older + page.items).distinctBy { it.id }; olderTotal = page.total
            } }) { Text("Load more") }
        }
        TextButton(onClick = { more = !more }) { Text(if (more) "Fewer details" else "More details") }
        if (more) {
            if (onset.isNotEmpty()) TimeButton("Onset", onset) { onset = it }
            else TextButton(onClick = { onset = whenLocal }) { Text("Set onset time") }
            if (onset.isNotEmpty()) TextButton(onClick = { onset = "" }) { Text("Clear onset") }
            OutlinedTextField(duration, { duration = it }, label = { Text("Duration (minutes)") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(areas, { areas = it }, label = { Text("Affected body areas, comma separated") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(treatment, { treatment = it }, label = { Text("Treatment") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
            TextButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Add photos") }
            pending.forEach { uri -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(uri.lastPathSegment ?: "Selected photo", Modifier.weight(1f), maxLines = 1)
                TextButton(onClick = { pending.remove(uri) }) { Text("Remove") }
            } }
            if (current != null) ReactionPhotos(current.id, vm) { _, action -> action() }
        }
        Row {
            Button(enabled = !state.saving && (duration.isBlank() || duration.toIntOrNull()?.let { it in 0..525600 } == true), onClick = {
                val body = trackerBody("occurred_at" to offsetTimestamp(whenLocal), "severity" to severity,
                    "onset_at" to onset.takeIf { it.isNotBlank() }?.let { offsetTimestamp(it) },
                    "duration_minutes" to duration.takeIf { it.isNotBlank() }?.toIntOrNull(),
                    "body_areas" to splitList(areas), "treatment" to treatment.takeIf { it.isNotBlank() },
                    "notes" to notes.takeIf { it.isNotBlank() }, "symptom_ids" to selectedSymptoms.toList(),
                    "consumption_ids" to selectedConsumptions.toList())
                vm.saveReaction(savedId, body) { saved ->
                    savedId = saved.id
                    if (pending.isEmpty()) onDone()
                    else vm.run({
                        pending.toList().forEach { uri -> uploadPhoto(saved.id, context.contentResolver, uri); pending.remove(uri) }
                    }, onSuccess = onDone)
                }
            }) { Text(if (savedId != null && pending.isNotEmpty()) "Save and upload" else "Save reaction") }
            TextButton(onClick = onCancel) { Text("Cancel") }
        }
    }
}
