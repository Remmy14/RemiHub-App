package com.alex.remihub.adventures

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.LocalDate

@Composable
internal fun Input(label: String, value: String, onChange: (String) -> Unit, lines: Int = 1) {
    OutlinedTextField(value = value, onValueChange = onChange, label = { Text(label) },
        modifier = Modifier.fillMaxWidth(), minLines = lines, maxLines = if (lines > 1) 6 else 1)
}

@Composable
internal fun Choice(label: String, value: String, options: List<String>, onChange: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Box {
            OutlinedButton(onClick = { expanded = true }, Modifier.fillMaxWidth()) { Text(value.ifBlank { "None" }) }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { option -> DropdownMenuItem(text = { Text(option.ifBlank { "None" }) },
                    onClick = { expanded = false; onChange(option) }) }
            }
        }
    }
}

@Composable
internal fun DateInput(label: String, value: String, onChange: (String) -> Unit) {
    val context = LocalContext.current
    val initial = runCatching { LocalDate.parse(value) }.getOrDefault(LocalDate.now())
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = {
            DatePickerDialog(context, { _, year, month, day -> onChange(LocalDate.of(year, month + 1, day).toString()) },
                initial.year, initial.monthValue - 1, initial.dayOfMonth).show()
        }, modifier = Modifier.weight(1f)) { Text("$label: ${value.ifBlank { "Choose date" }}") }
        if (value.isNotEmpty()) TextButton(onClick = { onChange("") }) { Text("Clear") }
    }
}

@Composable
internal fun TimeInput(label: String, value: String, onChange: (String) -> Unit) {
    val context = LocalContext.current
    val parts = value.split(":")
    val hour = parts.getOrNull(0)?.toIntOrNull() ?: 12
    val minute = parts.getOrNull(1)?.toIntOrNull() ?: 0
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = {
            TimePickerDialog(context, { _, selectedHour, selectedMinute ->
                onChange("%02d:%02d".format(selectedHour, selectedMinute))
            }, hour, minute, false).show()
        }, modifier = Modifier.weight(1f)) { Text("$label: ${value.ifBlank { "Choose time" }}") }
        if (value.isNotEmpty()) TextButton(onClick = { onChange("") }) { Text("Clear") }
    }
}

@Composable
internal fun ConfirmDialog(title: String, message: String, onDismiss: () -> Unit, confirmLabel: String = "Delete", onConfirm: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(message) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

internal fun campgroundChoices(campgrounds: List<Campground>, existing: Trip?): Map<String, String> {
    val labels = campgrounds.associate { campground ->
        campground.id to listOfNotNull(campground.name, campground.city, campground.stateProvince)
            .joinToString(" · ") + " · ${campground.id.take(8)}"
    }.toMutableMap()
    val savedId = existing?.campgroundId
    if (savedId != null && savedId !in labels) {
        labels[savedId] = "${existing?.campgroundName ?: "Saved campground"} · ${savedId.take(8)}"
    }
    return labels
}

internal fun initialTripDates(existing: Trip?, selectedDate: LocalDate?): Pair<String, String> {
    val chosen = selectedDate?.toString().orEmpty()
    return (existing?.arrivalDate ?: chosen) to (existing?.departureDate ?: chosen)
}

internal fun tripEditBody(title: String, description: String, destination: String, arrival: String,
    departure: String, intent: String, notes: String) = patch(
    "title" to title.trim(), "description" to description.ifBlank { null },
    "destination" to destination.ifBlank { null }, "arrival_date" to arrival.ifBlank { null },
    "departure_date" to departure.ifBlank { null }, "intent" to intent,
    "notes" to notes.ifBlank { null })

internal fun withAttendees(body: com.google.gson.JsonObject, ids: List<String>): com.google.gson.JsonObject = body.apply {
    add("attendee_user_ids", com.google.gson.Gson().toJsonTree(ids.distinct()))
}

internal fun hasLegacyReservationDetails(trip: Trip?): Boolean =
    trip != null && trip.campgroundId == null &&
        (trip.campsiteNumber != null || trip.confirmationNumber != null || trip.reservationStatus != null ||
            trip.checkInTime != null || trip.checkOutTime != null || trip.electricity != "unknown" ||
            trip.waterHookup != null || trip.sewerHookup != null || trip.siteLengthFeet != null ||
            trip.accessNotes != null || trip.bookingWebsite != null || trip.reservationNotes != null)

internal fun canEditLegacyReservation(trip: Trip?, staysLoaded: Boolean, stays: List<CampgroundStay>): Boolean =
    staysLoaded && stays.isEmpty() && hasLegacyReservationDetails(trip)

@Composable
internal fun TripEditor(existing: Trip?, campgrounds: List<Campground>, model: AdventuresViewModel,
    initialDate: LocalDate? = null, onDismiss: () -> Unit) {
    val state by model.ui.collectAsState()
    LaunchedEffect(Unit) { model.loadCampgroundsForEditor() }
    LaunchedEffect(existing?.id) { model.loadAttendeeChoices() }
    val initialAttendeeIds = remember(existing?.id) {
        existing?.attendeeUserIds.orEmpty().filter { it != existing?.ownerUserId }.distinct()
    }
    val attendeeIds = remember(existing?.id) { mutableStateListOf<String>().also { it.addAll(initialAttendeeIds) } }
    var title by remember(existing?.id) { mutableStateOf(existing?.title ?: "") }
    var description by remember(existing?.id) { mutableStateOf(existing?.description ?: "") }
    var destination by remember(existing?.id) { mutableStateOf(existing?.destination ?: "") }
    var campgroundId by remember(existing?.id) { mutableStateOf(existing?.campgroundId ?: "") }
    var createdCampground by remember(existing?.id) { mutableStateOf<Campground?>(null) }
    var creatingCampground by remember(existing?.id) { mutableStateOf(false) }
    val initialDates = remember(existing?.id, initialDate) { initialTripDates(existing, initialDate) }
    var arrival by remember(existing?.id, initialDate) { mutableStateOf(initialDates.first) }
    var departure by remember(existing?.id, initialDate) { mutableStateOf(initialDates.second) }
    var intent by remember(existing?.id) { mutableStateOf(existing?.intent ?: "Considering") }
    var notes by remember(existing?.id) { mutableStateOf(existing?.notes ?: "") }
    var campsite by remember(existing?.id) { mutableStateOf(existing?.campsiteNumber ?: "") }
    var confirmation by remember(existing?.id) { mutableStateOf(existing?.confirmationNumber ?: "") }
    var reservationStatus by remember(existing?.id) { mutableStateOf(existing?.reservationStatus ?: "") }
    var checkIn by remember(existing?.id) { mutableStateOf(existing?.checkInTime ?: "") }
    var checkOut by remember(existing?.id) { mutableStateOf(existing?.checkOutTime ?: "") }
    var electricity by remember(existing?.id) { mutableStateOf(existing?.electricity ?: "unknown") }
    var water by remember(existing?.id) { mutableStateOf(existing?.waterHookup?.toString() ?: "") }
    var sewer by remember(existing?.id) { mutableStateOf(existing?.sewerHookup?.toString() ?: "") }
    var length by remember(existing?.id) { mutableStateOf(existing?.siteLengthFeet?.toString() ?: "") }
    var access by remember(existing?.id) { mutableStateOf(existing?.accessNotes ?: "") }
    var website by remember(existing?.id) { mutableStateOf(existing?.bookingWebsite ?: "") }
    var reservationNotes by remember(existing?.id) { mutableStateOf(existing?.reservationNotes ?: "") }
    var reservationExpanded by remember(existing?.id) { mutableStateOf(false) }
    val editLegacyReservation = canEditLegacyReservation(existing, state.staysLoaded && state.detailId == existing?.id, state.stays)
    val validateReservation = existing == null || editLegacyReservation
    val attendeeChanged = attendeeIds.toSet() != initialAttendeeIds.toSet()
    val ineligibleSelected = attendeeIds.any { id -> state.attendeeChoices.none { it.id == id } }
    val attendeeSaveAllowed = if (existing == null) state.attendeeChoicesLoaded else
        !attendeeChanged || (state.attendeeChoicesLoaded && !ineligibleSelected)
    val valid = title.isNotBlank() && validTripDates(arrival, departure) &&
        attendeeSaveAllowed &&
        (!validateReservation || length.isBlank() || (length.toDoubleOrNull()?.let { it > 0 && it <= 10000 } == true)) &&
        (!validateReservation || checkIn.isBlank() || Regex("^([01]\\d|2[0-3]):[0-5]\\d(:[0-5]\\d)?$").matches(checkIn)) &&
        (!validateReservation || checkOut.isBlank() || Regex("^([01]\\d|2[0-3]):[0-5]\\d(:[0-5]\\d)?$").matches(checkOut))
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (existing == null) "Plan a trip" else "Edit trip") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Input("Trip title *", title, { title = it })
                Input("Description", description, { description = it }, 2)
                Input("Destination", destination, { destination = it })
                if (existing == null) {
                    val labels = campgroundChoices(campgrounds, null).toMutableMap()
                    createdCampground?.let { labels[it.id] = "${it.name} · ${it.id.take(8)}" }
                    Choice("First campground", labels[campgroundId] ?: "None",
                        listOf("None") + labels.values) { selected ->
                        campgroundId = if (selected == "None") "" else labels.entries.firstOrNull { it.value == selected }?.key ?: campgroundId
                    }
                    if (campgrounds.size < state.campgroundsTotal) TextButton(onClick = model::moreCampgrounds) { Text("Load more campgrounds") }
                    TextButton(onClick = { creatingCampground = true }) { Text("Create campground") }
                }
                DateInput("Arrival", arrival) { arrival = it }
                DateInput("Departure", departure) { departure = it }
                tripDuration(arrival, departure)?.let { Text("${it.first} nights · ${it.second} calendar days") }
                if (!validTripDates(arrival, departure)) Text("Set both dates, with departure on or after arrival.", color = MaterialTheme.colorScheme.error)
                Choice("Trip plan", intent, listOf("Considering", "Planned", "Booked", "Cancelled")) { intent = it }
                Text("Who's Attending?", style = MaterialTheme.typography.titleMedium)
                Text("The trip owner is always included.")
                if (!state.attendeeChoicesLoaded) TextButton(onClick = model::loadAttendeeChoices) { Text("Load eligible people") }
                if (attendeeChanged && state.attendeeChoicesLoaded && ineligibleSelected)
                    Text("Remove unavailable attendees before changing attendance.", color = MaterialTheme.colorScheme.error)
                Text("${attendeeLabel(existing?.ownerUserId ?: state.currentUserId, state.attendeeChoices)} (owner)")
                val choices = state.attendeeChoices.filter { it.id != (existing?.ownerUserId ?: state.currentUserId) }
                val shownIds = (choices.map { it.id } + attendeeIds).distinct()
                shownIds.forEach { id ->
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Checkbox(checked = id in attendeeIds, onCheckedChange = { checked ->
                            if (checked && id !in attendeeIds) attendeeIds.add(id)
                            else if (!checked) attendeeIds.remove(id)
                        })
                        Text(attendeeLabel(id, state.attendeeChoices))
                    }
                }
                Input("Trip notes", notes, { notes = it }, 2)
                if ((existing == null && campgroundId.isNotBlank()) || editLegacyReservation) TextButton(onClick = { reservationExpanded = !reservationExpanded }) {
                    Text(if (reservationExpanded) "Hide reservation details" else
                        if (editLegacyReservation) "Historical reservation details ▾" else "First stay details ▾")
                }
                if (((existing == null && campgroundId.isNotBlank()) || editLegacyReservation) && reservationExpanded) {
                    Input("Campsite / lot", campsite, { campsite = it })
                    Input("Confirmation number", confirmation, { confirmation = it })
                    Input("Reservation status", reservationStatus, { reservationStatus = it })
                    TimeInput("Check-in", checkIn) { checkIn = it }
                    TimeInput("Check-out", checkOut) { checkOut = it }
                    Choice("Electrical service", electricity, listOf("50A", "30A", "20A", "none", "unknown")) { electricity = it }
                    Choice("Water hookup", water, listOf("", "true", "false")) { water = it }
                    Choice("Sewer hookup", sewer, listOf("", "true", "false")) { sewer = it }
                    Input("Site length (feet)", length, { length = it })
                    Input("Access / maneuverability", access, { access = it }, 2)
                    Input("Booking website", website, { website = it })
                    Input("Reservation notes", reservationNotes, { reservationNotes = it }, 2)
                }
            }
        }, confirmButton = {
            TextButton(onClick = {
                val body = tripEditBody(title, description, destination, arrival, departure, intent, notes)
                if (existing == null || attendeeChanged) withAttendees(body, attendeeIds.toList())
                if ((existing == null && campgroundId.isNotBlank()) || editLegacyReservation) {
                    val reservation = patch(
                    "campsite_number" to campsite.ifBlank { null }, "confirmation_number" to confirmation.ifBlank { null },
                    "reservation_status" to reservationStatus.ifBlank { null },
                    "check_in_time" to checkIn.ifBlank { null }, "check_out_time" to checkOut.ifBlank { null },
                    "electricity" to electricity, "water_hookup" to water.toBooleanStrictOrNull(),
                    "sewer_hookup" to sewer.toBooleanStrictOrNull(), "site_length_feet" to length.toDoubleOrNull(),
                    "access_notes" to access.ifBlank { null }, "booking_website" to website.ifBlank { null },
                    "reservation_notes" to reservationNotes.ifBlank { null })
                    if (existing == null) reservation.addProperty("campground_id", campgroundId)
                    reservation.entrySet().forEach { (name, value) -> body.add(name, value) }
                }
                model.mutate(onSuccess = onDismiss) { if (existing == null) createTrip(body) else editTrip(existing.id, body) }
            }, enabled = valid && !state.busy) { Text("Save") }
        }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
    if (creatingCampground) CampgroundEditor(null, model, onDismiss = { creatingCampground = false },
        onCreated = { createdCampground = it; campgroundId = it.id; model.loadCampgroundsForEditor() })
}

@Composable
internal fun CampgroundEditor(existing: Campground?, model: AdventuresViewModel, onDismiss: () -> Unit,
    onCreated: (Campground) -> Unit = {}) {
    val state by model.ui.collectAsState()
    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var address by remember(existing?.id) { mutableStateOf(existing?.address ?: "") }
    var city by remember(existing?.id) { mutableStateOf(existing?.city ?: "") }
    var province by remember(existing?.id) { mutableStateOf(existing?.stateProvince ?: "") }
    var postal by remember(existing?.id) { mutableStateOf(existing?.postalCode ?: "") }
    var country by remember(existing?.id) { mutableStateOf(existing?.country ?: "") }
    var website by remember(existing?.id) { mutableStateOf(existing?.website ?: "") }
    var latitude by remember(existing?.id) { mutableStateOf(existing?.latitude?.toString() ?: "") }
    var longitude by remember(existing?.id) { mutableStateOf(existing?.longitude?.toString() ?: "") }
    var notes by remember(existing?.id) { mutableStateOf(existing?.notes ?: "") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (existing == null) "Add campground" else "Edit campground") },
        text = { Column(Modifier.heightIn(max = 550.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Input("Name *", name, { name = it }); Input("Address", address, { address = it })
            Input("City", city, { city = it }); Input("State / province", province, { province = it })
            Input("Postal code", postal, { postal = it }); Input("Country", country, { country = it })
            Input("Website", website, { website = it }); Input("Latitude", latitude, { latitude = it })
            Input("Longitude", longitude, { longitude = it }); Input("Notes", notes, { notes = it }, 2)
        } }, confirmButton = { TextButton(onClick = {
            val body = patch("name" to name.trim(), "address" to address.ifBlank { null }, "city" to city.ifBlank { null },
                "state_province" to province.ifBlank { null }, "postal_code" to postal.ifBlank { null },
                "country" to country.ifBlank { null }, "website" to website.ifBlank { null },
                "latitude" to latitude.toDoubleOrNull(), "longitude" to longitude.toDoubleOrNull(),
                "notes" to notes.ifBlank { null })
            var saved: Campground? = null
            model.mutate(onSuccess = { onDismiss(); saved?.let(onCreated); if (existing != null) model.showCampground(existing.id) }) {
                saved = if (existing == null) createCampground(body) else editCampground(existing.id, body)
            }
        }, enabled = name.isNotBlank() && !state.busy && (latitude.isBlank() || (latitude.toDoubleOrNull()?.let { it in -90.0..90.0 } == true)) &&
            (longitude.isBlank() || (longitude.toDoubleOrNull()?.let { it in -180.0..180.0 } == true))) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
