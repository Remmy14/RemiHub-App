package com.alex.remihub.adventures

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private val stayTime = Regex("^([01]\\d|2[0-3]):[0-5]\\d(:[0-5]\\d)?$")

@Composable
internal fun StayEditor(trip: Trip, existing: CampgroundStay?, model: AdventuresViewModel, onDismiss: () -> Unit) {
    val state by model.ui.collectAsState()
    LaunchedEffect(Unit) { model.loadCampgroundsForEditor() }
    var createdCampground by remember { mutableStateOf<Campground?>(null) }
    var creatingCampground by remember { mutableStateOf(false) }
    var campgroundId by remember(existing?.id) { mutableStateOf(existing?.campgroundId ?: "") }
    val suggestedArrival = state.stays.lastOrNull { it.departureDate != null }?.departureDate ?: trip.arrivalDate
    var arrival by remember(existing?.id) { mutableStateOf(if (existing == null) suggestedArrival.orEmpty() else existing.arrivalDate.orEmpty()) }
    var departure by remember(existing?.id) { mutableStateOf(if (existing == null) trip.departureDate.orEmpty() else existing.departureDate.orEmpty()) }
    var campsite by remember(existing?.id) { mutableStateOf(existing?.campsiteNumber.orEmpty()) }
    var confirmation by remember(existing?.id) { mutableStateOf(existing?.confirmationNumber.orEmpty()) }
    var status by remember(existing?.id) { mutableStateOf(existing?.reservationStatus.orEmpty()) }
    var checkIn by remember(existing?.id) { mutableStateOf(existing?.checkInTime.orEmpty()) }
    var checkOut by remember(existing?.id) { mutableStateOf(existing?.checkOutTime.orEmpty()) }
    var electricity by remember(existing?.id) { mutableStateOf(existing?.electricity ?: "unknown") }
    var water by remember(existing?.id) { mutableStateOf(existing?.waterHookup?.toString().orEmpty()) }
    var sewer by remember(existing?.id) { mutableStateOf(existing?.sewerHookup?.toString().orEmpty()) }
    var length by remember(existing?.id) { mutableStateOf(existing?.siteLengthFeet?.toString().orEmpty()) }
    var access by remember(existing?.id) { mutableStateOf(existing?.accessNotes.orEmpty()) }
    var website by remember(existing?.id) { mutableStateOf(existing?.bookingWebsite.orEmpty()) }
    var notes by remember(existing?.id) { mutableStateOf(existing?.reservationNotes.orEmpty()) }
    val choices = state.campgrounds.associate { it.id to "${it.name} · ${it.id.take(8)}" }.toMutableMap()
    existing?.let { if (it.campgroundId !in choices) choices[it.campgroundId] = "${it.campgroundName} · ${it.campgroundId.take(8)}" }
    createdCampground?.let { choices[it.id] = "${it.name} · ${it.id.take(8)}" }
    val valid = campgroundId.isNotBlank() && validTripDates(arrival, departure) &&
        (checkIn.isBlank() || stayTime.matches(checkIn)) && (checkOut.isBlank() || stayTime.matches(checkOut)) &&
        (length.isBlank() || (length.toDoubleOrNull()?.let { it > 0 && it <= 10000 } == true))
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (existing == null) "Add campground stay" else "Edit campground stay") },
        text = { Column(Modifier.fillMaxWidth().heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Choice("Campground *", choices[campgroundId].orEmpty(), choices.values.toList()) { selected ->
                campgroundId = choices.entries.firstOrNull { it.value == selected }?.key ?: campgroundId
            }
            Row {
                TextButton(onClick = { creatingCampground = true }) { Text("Create campground") }
                if (state.campgrounds.size < state.campgroundsTotal) TextButton(onClick = model::moreCampgrounds) { Text("Load more") }
            }
            DateInput("Arrival", arrival) { arrival = it }
            DateInput("Departure", departure) { departure = it }
            if (!validTripDates(arrival, departure)) Text("Set both dates, with departure on or after arrival.", color = MaterialTheme.colorScheme.error)
            tripDuration(arrival, departure)?.let { Text("${it.first} nights") }
            Input("Campsite / lot", campsite, { campsite = it })
            Input("Confirmation number", confirmation, { confirmation = it })
            Input("Reservation status", status, { status = it })
            TimeInput("Check-in", checkIn) { checkIn = it }
            TimeInput("Check-out", checkOut) { checkOut = it }
            Choice("Electrical service", electricity, listOf("50A", "30A", "20A", "none", "unknown")) { electricity = it }
            Choice("Water hookup", water, listOf("", "true", "false")) { water = it }
            Choice("Sewer hookup", sewer, listOf("", "true", "false")) { sewer = it }
            Input("Site length (feet)", length, { length = it })
            Input("Access / maneuverability", access, { access = it }, 2)
            Input("Booking website", website, { website = it })
            Input("Reservation notes", notes, { notes = it }, 2)
        } }, confirmButton = { TextButton(onClick = {
            val body = patch("campground_id" to campgroundId,
                "arrival_date" to arrival.ifBlank { null }, "departure_date" to departure.ifBlank { null },
                "campsite_number" to campsite.ifBlank { null }, "confirmation_number" to confirmation.ifBlank { null },
                "reservation_status" to status.ifBlank { null }, "check_in_time" to checkIn.ifBlank { null },
                "check_out_time" to checkOut.ifBlank { null }, "electricity" to electricity,
                "water_hookup" to water.toBooleanStrictOrNull(), "sewer_hookup" to sewer.toBooleanStrictOrNull(),
                "site_length_feet" to length.toDoubleOrNull(), "access_notes" to access.ifBlank { null },
                "booking_website" to website.ifBlank { null }, "reservation_notes" to notes.ifBlank { null })
            model.mutate(onSuccess = onDismiss) {
                if (existing == null) createStay(trip.id, body) else editStay(trip.id, existing.id, body)
            }
        }, enabled = valid && !state.busy) { Text("Save stay") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
    if (creatingCampground) CampgroundEditor(null, model, onDismiss = { creatingCampground = false },
        onCreated = { createdCampground = it; campgroundId = it.id; model.loadCampgroundsForEditor() })
}
