package com.alex.remihub.adventures

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.LocalDate

private val detailNames = listOf("Overview", "Plans", "Checklist", "Photos", "Memories", "Meals")

internal fun stayMoveLabel(previous: CampgroundStay, next: CampgroundStay): String? {
    if (previous.campgroundId == next.campgroundId) return null
    val checkout = previous.departureDate ?: return null
    val checkIn = next.arrivalDate ?: return null
    return if (checkout == checkIn) "Move day $checkIn: check out of ${previous.campgroundName} and check in at ${next.campgroundName}"
    else if (LocalDate.parse(checkIn).isAfter(LocalDate.parse(checkout)))
        "Travel between campgrounds: check out $checkout; check in $checkIn"
    else null
}

@Composable
internal fun TripDetail(state: AdventuresUiState, model: AdventuresViewModel, onEdit: () -> Unit, onTemplate: () -> Unit) {
    val trip = state.trip ?: return
    val canEdit = state.canEditTrip()
    LaunchedEffect(trip.id) { model.loadAttendeeChoices() }
    val context = LocalContext.current
    var pickingCoverForTrip by remember { mutableStateOf<String?>(null) }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val targetTripId = pickingCoverForTrip
        pickingCoverForTrip = null
        if (uri != null && targetTripId == model.ui.value.detailId && model.ui.value.canEditTrip()) {
            model.uploadPhotos(context.contentResolver, listOf(uri), setAsCover = true)
        }
    }
    var editingStay by remember(trip.id) { mutableStateOf<CampgroundStay?>(null) }
    var addingStay by remember(trip.id) { mutableStateOf(false) }
    var deletingStay by remember(trip.id) { mutableStateOf<CampgroundStay?>(null) }
    var confirmingTripDelete by remember { mutableStateOf(false) }
    Column {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            detailNames.forEachIndexed { index, label -> FilterChip(selected = state.detailTab == index,
                onClick = { model.setTripTab(index) }, label = { Text(label) }) }
        }
        when (state.detailTab) {
            0 -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    if (trip.coverPhotoId != null) PrivatePhoto(
                        "/adventures/trips/${trip.id}/photos/${trip.coverPhotoId}/thumbnail", trip.title,
                        Modifier.fillMaxWidth().height(210.dp), onFailure = { model.verifyTripAccess(trip.id) })
                    else Box(Modifier.fillMaxWidth().height(210.dp)
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .clickable(enabled = canEdit && !state.busy) {
                            pickingCoverForTrip = trip.id
                            coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }, contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(40.dp))
                            Text(if (canEdit) "Add cover photo" else "No cover photo", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
                state.uploadProgress?.let { progress -> item {
                    Text(progress)
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                } }
                state.photoError?.let { error -> item {
                    Text(error, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { model.setTripTab(3) }) { Text("View photos") }
                } }
                item { Text(trip.title, style = MaterialTheme.typography.headlineMedium) }
                item { Text(if (canEdit) "Owned adventure" else "Attending adventure") }
                item { Column {
                    Text("Who's Attending?", style = MaterialTheme.typography.titleMedium)
                    trip.attendeeUserIds.distinct().forEach { id ->
                        Text(attendeeLabel(id, state.attendeeChoices) + if (id == trip.ownerUserId) " (owner)" else "")
                    }
                } }
                item { Text("${trip.state} · ${tripDateLabel(trip.arrivalDate, trip.departureDate)}") }
                item { Text(listOfNotNull(trip.nights?.let { "$it nights" }, trip.calendarDays?.let { "$it calendar days" },
                    trip.daysUntilArrival?.takeIf { it >= 0 }?.let { "$it days to go" }, trip.tripDay?.let { "Day $it" }).joinToString(" · ")) }
                trip.destination?.let { item { Text(it, style = MaterialTheme.typography.titleMedium) } }
                item { Text("Plan: ${trip.intent}") }
                trip.description?.let { item { Text(it) } }
                item { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Campground Stays", style = MaterialTheme.typography.titleLarge)
                    if (canEdit) TextButton(onClick = { addingStay = true }, enabled = state.staysLoaded && !state.busy) { Text("+ Add stay") }
                } }
                if (!state.staysLoaded) item {
                    if (state.stayError == null) Text("Loading campground stays…")
                    else { Text(state.stayError, color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = model::refreshTrip) { Text("Retry campground stays") } }
                }
                if (state.staysLoaded && state.stays.isEmpty()) item { Text("No campground stays yet. Add a stay when you know where you'll camp.") }
                state.stays.forEachIndexed { index, stay ->
                    if (index > 0) stayMoveLabel(state.stays[index - 1], stay)?.let { label ->
                        item(key = "move-${stay.id}") { Text(label, color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.titleSmall) }
                    }
                    item(key = stay.id) {
                        ElevatedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(stay.campgroundName, style = MaterialTheme.typography.titleMedium)
                            Text(tripDateLabel(stay.arrivalDate, stay.departureDate))
                            val address = campgroundAddress(state.stayCampgrounds[stay.campgroundId])
                            if (address != null) {
                                TextButton(onClick = { openCampgroundMap(context, address, navigation = false) }) { Text(address) }
                                TextButton(onClick = { openCampgroundMap(context, address, navigation = true) }) { Text("Navigate") }
                            }
                            DetailLine("Status", stay.reservationStatus); DetailLine("Campsite", stay.campsiteNumber)
                            DetailLine("Confirmation", stay.confirmationNumber); DetailLine("Check-in", stay.checkInTime)
                            DetailLine("Check-out", stay.checkOutTime); DetailLine("Electric", stay.electricity)
                            DetailLine("Water", stay.waterHookup?.let { if (it) "Yes" else "No" })
                            DetailLine("Sewer", stay.sewerHookup?.let { if (it) "Yes" else "No" })
                            DetailLine("Site length", stay.siteLengthFeet?.let { "$it feet" })
                            DetailLine("Access", stay.accessNotes); DetailLine("Notes", stay.reservationNotes)
                            WebsiteLink(stay.bookingWebsite)
                            if (canEdit) Row { TextButton(onClick = { editingStay = stay }) { Text("Edit stay") }
                                TextButton(onClick = { deletingStay = stay }) { Text("Remove") } }
                        } }
                    }
                }
                if (hasLegacyReservationDetails(trip)) item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Historical reservation details", style = MaterialTheme.typography.titleMedium)
                        DetailLine("Status", trip.reservationStatus); DetailLine("Campsite", trip.campsiteNumber)
                        DetailLine("Confirmation", trip.confirmationNumber); DetailLine("Check-in", trip.checkInTime)
                        DetailLine("Check-out", trip.checkOutTime); DetailLine("Electric", trip.electricity)
                        DetailLine("Water", trip.waterHookup?.let { if (it) "Yes" else "No" })
                        DetailLine("Sewer", trip.sewerHookup?.let { if (it) "Yes" else "No" })
                        DetailLine("Site length", trip.siteLengthFeet?.let { "$it feet" })
                        DetailLine("Access", trip.accessNotes); DetailLine("Notes", trip.reservationNotes)
                        WebsiteLink(trip.bookingWebsite)
                    }
                }
                trip.notes?.let { item { Text("Trip notes", style = MaterialTheme.typography.titleLarge); Text(it) } }
                item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (canEdit) Button(onClick = onEdit) { Text("Edit trip") }
                    OutlinedButton(onClick = { model.setTripTab(3) }) { Text("Photos") }
                } }
                if (canEdit) item { TextButton(onClick = { confirmingTripDelete = true }) { Text("Delete trip", color = MaterialTheme.colorScheme.error) } }
            }
            1 -> PlansSection(state, model)
            2 -> ChecklistSection(state, model, onTemplate)
            3 -> key(trip.id) { PhotosSection(state, model) }
            4 -> MemoriesSection(state, model)
            5 -> MealsSection(state, model)
        }
    }
    if (canEdit && (addingStay || editingStay != null)) StayEditor(trip, editingStay, model) {
        addingStay = false; editingStay = null
    }
    deletingStay?.takeIf { canEdit }?.let { stay -> ConfirmDialog("Remove campground stay?", stay.campgroundName,
        onDismiss = { deletingStay = null }, confirmLabel = "Remove") {
        model.mutate(message = "Stay removed", onSuccess = { deletingStay = null }) { deleteStay(trip.id, stay.id) }
    } }
    if (canEdit && confirmingTripDelete) ConfirmDialog("Delete trip?", "This also removes its photos, checklist, itinerary, journal, and memories.",
        onDismiss = { confirmingTripDelete = false }) {
        model.mutate(message = "Trip deleted", deferToSection = true,
            onSuccess = { confirmingTripDelete = false; model.closeTrip() }) { deleteTrip(trip.id) }
    }
}

@Composable
private fun DetailLine(label: String, value: String?) { if (!value.isNullOrBlank()) Text("$label: $value") }

@Composable
internal fun CampgroundDetail(state: AdventuresUiState, model: AdventuresViewModel, onTrip: (String) -> Unit,
    onEdit: () -> Unit, onClose: () -> Unit) {
    val campground = state.campground ?: return
    var delete by remember { mutableStateOf(false) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text(campground.name, style = MaterialTheme.typography.headlineMedium) }
        item { Text(listOfNotNull(campground.address, campground.city, campground.stateProvince, campground.postalCode, campground.country).joinToString(", ")) }
        campground.notes?.let { item { Text(it) } }
        item { WebsiteLink(campground.website) }
        item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onEdit) { Text("Edit campground") }
            OutlinedButton(onClick = { delete = true }) { Text("Delete") }
        } }
        item { Text("Previous visits", style = MaterialTheme.typography.titleLarge) }
        state.visits?.let { visits ->
            item { visits.overallAverage?.let { Text("Average overall: ${"%.1f".format(it)} / 5 from ${visits.overallRecordedCount} ratings") } }
            if (visits.visits.items.isEmpty()) item { Text("No completed visits yet.") }
            items(visits.visits.items, key = { it.stay.id }) { visit ->
                Column {
                    TripCard(visit.trip, model, state.summaryStays[visit.trip.id]) { onTrip(visit.trip.id) }
                    Text("${visit.stay.campgroundName} · ${tripDateLabel(visit.stay.arrivalDate, visit.stay.departureDate)}")
                    visit.rating?.let { rating ->
                        Text(listOfNotNull(rating.overall?.let { "Overall $it/5" },
                            rating.campsiteQuality?.let { "Campsite $it/5" },
                            rating.facilities?.let { "Facilities $it/5" },
                            rating.activities?.let { "Activities $it/5" },
                            rating.familyFriendliness?.let { "Family $it/5" }).joinToString(" · "))
                        rating.review?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
            if (visits.visits.items.size < visits.visits.total) item { TextButton(onClick = model::moreVisits) { Text("Load more visits") } }
        }
    }
    if (delete) ConfirmDialog("Delete campground?", state.error ?: "Campgrounds used by trips cannot be deleted. Remove the trip association first.",
        onDismiss = { delete = false }) {
        model.mutate(message = "Campground deleted", deferToSection = true,
            onSuccess = { delete = false; onClose() }) { deleteCampground(campground.id) }
    }
}

@Composable
private fun PlansSection(state: AdventuresUiState, model: AdventuresViewModel) {
    val trip = state.trip ?: return
    val canEdit = state.canEditTrip()
    var editing by remember { mutableStateOf<Activity?>(null) }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Activity?>(null) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (canEdit) item { Button(onClick = { adding = true; editing = null }) { Text("Add activity") } }
        if (state.activities.isEmpty()) item { Text("Plan activities or save ideas for later.") }
        val groups = state.activities.groupBy { it.activityDate ?: "Ideas for later" }
        groups.forEach { (date, activities) ->
            item { Text(date, style = MaterialTheme.typography.titleMedium) }
            items(activities, key = { it.id }) { activity ->
                ElevatedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = activity.completed, onCheckedChange = { checked ->
                            model.mutate { editActivity(trip.id, activity.id, patch("completed" to checked)) }
                        }, enabled = canEdit && !state.busy)
                        Column(Modifier.weight(1f)) {
                            Text(activity.title, style = MaterialTheme.typography.titleMedium)
                            Text(listOfNotNull(activity.activityTime, activity.location).joinToString(" · "))
                            activity.description?.let { Text(it) }
                            activity.notes?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                    if (canEdit) Row { TextButton(onClick = { editing = activity; adding = true }) { Text("Edit") }
                        TextButton(onClick = { deleting = activity }) { Text("Delete") } }
                } }
            }
        }
        if (state.activities.size < state.activitiesTotal) item { TextButton(onClick = model::moreActivities) { Text("Load more") } }
    }
    if (canEdit && adding) ActivityEditor(trip, editing, state, model) { adding = false }
    deleting?.takeIf { canEdit }?.let { target -> ConfirmDialog("Delete activity?", target.title, onDismiss = { deleting = null }) {
        model.mutate(onSuccess = { deleting = null }) { deleteActivity(trip.id, target.id) }
    } }
}

@Composable
private fun ActivityEditor(trip: Trip, existing: Activity?, state: AdventuresUiState, model: AdventuresViewModel, onDismiss: () -> Unit) {
    var title by remember(existing?.id) { mutableStateOf(existing?.title ?: "") }
    var description by remember(existing?.id) { mutableStateOf(existing?.description ?: "") }
    var date by remember(existing?.id) { mutableStateOf(existing?.activityDate ?: "") }
    var time by remember(existing?.id) { mutableStateOf(existing?.activityTime ?: "") }
    var location by remember(existing?.id) { mutableStateOf(existing?.location ?: "") }
    var notes by remember(existing?.id) { mutableStateOf(existing?.notes ?: "") }
    var order by remember(existing?.id) { mutableStateOf(existing?.displayOrder?.toString() ?: "0") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (existing == null) "Add activity" else "Edit activity") },
        text = { Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Input("Title *", title, { title = it }); Input("Description", description, { description = it }, 2)
            DateInput("Trip date", date) { date = it }; TimeInput("Time", time) { time = it }
            Input("Location", location, { location = it }); Input("Notes", notes, { notes = it }, 2)
            Input("Order", order, { order = it })
        } }, confirmButton = { TextButton(onClick = {
            val body = patch("title" to title.trim(), "description" to description.ifBlank { null },
                "activity_date" to date.ifBlank { null }, "activity_time" to time.ifBlank { null },
                "location" to location.ifBlank { null }, "notes" to notes.ifBlank { null },
                "display_order" to (order.toIntOrNull() ?: 0))
            model.mutate(onSuccess = onDismiss) { if (existing == null) createActivity(trip.id, body) else editActivity(trip.id, existing.id, body) }
        }, enabled = title.isNotBlank() && order.toIntOrNull()?.let { it >= 0 } == true && !state.busy) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
private fun ChecklistSection(state: AdventuresUiState, model: AdventuresViewModel, onTemplate: () -> Unit) {
    val trip = state.trip ?: return
    val canEdit = state.canEditTrip()
    val checklist = state.checklist
    var editing by remember { mutableStateOf<ChecklistItem?>(null) }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<ChecklistItem?>(null) }
    var resetting by remember { mutableStateOf(false) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text("Packing & preparation", style = MaterialTheme.typography.titleLarge) }
        if (checklist == null) item { Text("Loading checklist…") }
        else {
            item { Text("${checklist.completedCount} of ${checklist.totalCount} done · ${checklist.percent}%") }
            item { LinearProgressIndicator(progress = checklist.percent / 100f, modifier = Modifier.fillMaxWidth()) }
            if (!checklist.instantiated && canEdit) item {
                Column { Text("Start with a copy of your reusable master checklist.")
                    Button(onClick = { model.mutate { instantiate(trip.id) } }, enabled = !state.busy) { Text("Copy master checklist") }
                }
            } else {
                if (canEdit) item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { adding = true; editing = null }) { Text("Add item") }
                    TextButton(onClick = { resetting = true }) { Text("Reset checks") }
                } }
                checklist.items.groupBy { it.category }.forEach { (category, items) ->
                    item { Text(category, style = MaterialTheme.typography.titleMedium) }
                    items(items, key = { it.id }) { item ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = item.completed, onCheckedChange = { checked ->
                                model.mutate { editChecklistItem(trip.id, item.id, patch("completed" to checked)) }
                            }, enabled = canEdit && !state.busy)
                            Column(Modifier.weight(1f)) { Text(item.text); item.notes?.let { Text(it, style = MaterialTheme.typography.bodySmall) } }
                            if (canEdit) TextButton(onClick = { editing = item; adding = true }) { Text("Edit") }
                            if (canEdit) TextButton(onClick = { deleting = item }) { Text("×") }
                        }
                    }
                }
            }
            if (canEdit) item { TextButton(onClick = onTemplate) { Text("Edit master checklist") } }
        }
    }
    if (canEdit && adding) ChecklistItemEditor(editing, state, model, trip.id) { adding = false }
    deleting?.takeIf { canEdit }?.let { target -> ConfirmDialog("Delete checklist item?", target.text, onDismiss = { deleting = null }) {
        model.mutate(onSuccess = { deleting = null }) { deleteChecklistItem(trip.id, target.id) }
    } }
    if (canEdit && resetting) ConfirmDialog("Reset checklist?", "This unchecks every item on this trip.", onDismiss = { resetting = false }, confirmLabel = "Reset") {
        model.mutate(onSuccess = { resetting = false }) { resetChecklist(trip.id) }
    }
}

@Composable
internal fun TemplateScreen(state: AdventuresUiState, model: AdventuresViewModel) {
    var editing by remember { mutableStateOf<ChecklistItem?>(null) }
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<ChecklistItem?>(null) }
    val template = state.template
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text("Your reusable camping list. Changes affect future trip copies only.") }
        item { Button(onClick = { adding = true; editing = null }) { Text("Add master item") } }
        if (template == null) item { Text("Loading…") }
        else {
            if (template.items.items.isEmpty()) item { Text("Your master checklist is empty. Add your first item.") }
            template.items.items.groupBy { it.category }.forEach { (category, entries) ->
                item { Text(category, style = MaterialTheme.typography.titleMedium) }
                items(entries, key = { it.id }) { entry -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(entry.text); entry.notes?.let { Text(it) } }
                    TextButton(onClick = { editing = entry; adding = true }) { Text("Edit") }
                    TextButton(onClick = { deleting = entry }) { Text("×") }
                } }
            }
            if (template.items.items.size < template.items.total) item { TextButton(onClick = model::moreTemplateItems) { Text("Load more items") } }
        }
    }
    if (adding) ChecklistItemEditor(editing, state, model, null) { adding = false }
    deleting?.let { target -> ConfirmDialog("Delete master item?", target.text, onDismiss = { deleting = null }) {
        model.mutate(onSuccess = { deleting = null }) { deleteTemplateItem(target.id) }
    } }
}

@Composable
private fun ChecklistItemEditor(existing: ChecklistItem?, state: AdventuresUiState, model: AdventuresViewModel, tripId: String?, onDismiss: () -> Unit) {
    var text by remember(existing?.id) { mutableStateOf(existing?.text ?: "") }
    var category by remember(existing?.id) { mutableStateOf(existing?.category ?: "Before Departure") }
    var notes by remember(existing?.id) { mutableStateOf(existing?.notes ?: "") }
    var order by remember(existing?.id) { mutableStateOf(existing?.displayOrder?.toString() ?: "0") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (existing == null) "Add item" else "Edit item") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Input("Item *", text, { text = it })
            Choice("Category", category, listOf("Before Departure", "At Campground", "Before Heading Home", "Custom")) { category = it }
            if (category == "Custom") Input("Category name", category, { category = it })
            Input("Notes", notes, { notes = it }, 2); Input("Order", order, { order = it })
        } }, confirmButton = { TextButton(onClick = {
            val body = patch("text" to text.trim(), "category" to category.trim(), "notes" to notes.ifBlank { null }, "display_order" to (order.toIntOrNull() ?: 0))
            model.mutate(onSuccess = onDismiss) {
                if (tripId == null) { if (existing == null) createTemplateItem(body) else editTemplateItem(existing.id, body) }
                else { if (existing == null) createChecklistItem(tripId, body) else editChecklistItem(tripId, existing.id, body) }
            }
        }, enabled = text.isNotBlank() && category.isNotBlank() && order.toIntOrNull()?.let { it >= 0 } == true && !state.busy) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
