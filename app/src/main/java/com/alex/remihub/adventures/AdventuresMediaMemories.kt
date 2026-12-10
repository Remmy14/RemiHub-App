package com.alex.remihub.adventures

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
internal fun PhotosSection(state: AdventuresUiState, model: AdventuresViewModel) {
    val trip = state.trip ?: return
    val canEdit = state.canEditTrip()
    val context = LocalContext.current
    var selected by remember { mutableStateOf<Photo?>(null) }
    var deleting by remember { mutableStateOf<Photo?>(null) }
    var captionEdit by remember { mutableStateOf<Photo?>(null) }
    var caption by remember { mutableStateOf("") }
    var orderEdit by remember { mutableStateOf<Photo?>(null) }
    var order by remember { mutableStateOf("") }
    var byteError by remember(trip.id) { mutableStateOf(false) }
    var imageRetry by remember(trip.id) { mutableIntStateOf(0) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
        model.uploadPhotos(context.contentResolver, uris)
    }
    var downloadTarget by remember { mutableStateOf<Photo?>(null) }
    val downloader = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/*")) { uri ->
        val target = downloadTarget
        if (uri != null && target != null) model.downloadPhoto(target, context.contentResolver, uri)
        downloadTarget = null
    }
    Column {
        state.photoError?.let { ErrorNotice(it) { model.clearMessage(); model.refreshTripTab() } }
        if (byteError) ErrorNotice("Photographs are temporarily unavailable. Retry the protected image request.") {
            byteError = false
            imageRetry += 1
        }
        state.uploadProgress?.let { Text(it, Modifier.padding(12.dp)); LinearProgressIndicator(Modifier.fillMaxWidth()) }
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (canEdit) Button(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                enabled = !state.busy) { Text("Add photos") }
            Text("${state.photosTotal} photos", Modifier.padding(8.dp))
        }
        if (state.photos.isEmpty() && state.photoError == null) {
            if (canEdit) EmptyState("Add your camping photographs", "Build a gallery of the moments you want to remember.") {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            } else Text("No photos yet", Modifier.padding(16.dp))
        } else {
            LazyVerticalGrid(columns = GridCells.Adaptive(110.dp), modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(8.dp)) {
                gridItems(state.photos, key = { it.id }) { photo ->
                    Column(Modifier.padding(3.dp).clickable { selected = photo }) {
                        PrivatePhoto(photo.thumbnailUrl, photo.caption ?: "Camping photograph", Modifier.fillMaxWidth().height(110.dp),
                            retryKey = imageRetry, onFailure = { byteError = true; model.verifyTripAccess(trip.id) })
                        Text((if (photo.isCover) "Cover · " else "") + (if (photo.favorite) "★ " else "") + (photo.caption ?: ""),
                            maxLines = 2, style = MaterialTheme.typography.labelSmall)
                    }
                }
                if (state.photos.size < state.photosTotal) item {
                    TextButton(onClick = model::morePhotos) { Text("Load more") }
                }
            }
        }
    }
    selected?.let { photo ->
        AlertDialog(onDismissRequest = { selected = null }, title = { Text(photo.caption ?: "Photograph") },
            text = { Column(Modifier.heightIn(max = 500.dp).verticalScroll(rememberScrollState())) {
                PrivatePhoto(photo.originalUrl, photo.caption ?: "Camping photograph", Modifier.fillMaxWidth().height(300.dp),
                    retryKey = imageRetry, onFailure = { byteError = true; model.verifyTripAccess(trip.id) })
                Text("${photo.originalFilename} · ${photo.byteSize / 1024} KiB")
                if (canEdit) Row { TextButton(onClick = { caption = photo.caption ?: ""; captionEdit = photo; selected = null }) { Text("Caption") }
                    TextButton(onClick = { model.mutate(photo = true) { editPhoto(trip.id, photo.id, patch("favorite" to !photo.favorite)) }; selected = null }) { Text(if (photo.favorite) "Unfavorite" else "Favorite") } }
                if (canEdit) TextButton(onClick = { order = photo.displayOrder.toString(); orderEdit = photo; selected = null }) { Text("Change order") }
                if (canEdit) Row { TextButton(onClick = { model.mutate(photo = true) { setCover(trip.id, photo.id) }; selected = null }) { Text("Set cover") }
                    if (photo.isCover) TextButton(onClick = { model.mutate(photo = true) { clearCover(trip.id) }; selected = null }) { Text("Clear cover") }
                }
                Row { TextButton(onClick = { downloadTarget = photo; downloader.launch(photo.originalFilename) }) { Text("Download") }
                    if (canEdit) TextButton(onClick = { deleting = photo; selected = null }) { Text("Delete") } }
            } }, confirmButton = { TextButton(onClick = { selected = null }) { Text("Close") } })
    }
    captionEdit?.takeIf { canEdit }?.let { photo ->
        AlertDialog(onDismissRequest = { captionEdit = null }, title = { Text("Photo caption") },
            text = { Input("Caption", caption, { caption = it }, 2) },
            confirmButton = { TextButton(onClick = {
                model.mutate(photo = true, onSuccess = { captionEdit = null }) { editPhoto(trip.id, photo.id, patch("caption" to caption.ifBlank { null })) }
            }, enabled = caption.length <= 4000 && !state.busy) { Text("Save") } },
            dismissButton = { TextButton(onClick = { captionEdit = null }) { Text("Cancel") } })
    }
    orderEdit?.takeIf { canEdit }?.let { photo ->
        AlertDialog(onDismissRequest = { orderEdit = null }, title = { Text("Photo order") },
            text = { Input("Order (0 or higher)", order, { order = it }) },
            confirmButton = { TextButton(onClick = {
                model.mutate(photo = true, onSuccess = { orderEdit = null }) { editPhoto(trip.id, photo.id, patch("display_order" to order.toInt())) }
            }, enabled = (order.toIntOrNull()?.let { it >= 0 } == true) && !state.busy) { Text("Save") } },
            dismissButton = { TextButton(onClick = { orderEdit = null }) { Text("Cancel") } })
    }
    deleting?.takeIf { canEdit }?.let { photo -> ConfirmDialog("Delete photo?", "This also removes its links from memories and clears the cover if selected.",
        onDismiss = { deleting = null }) { model.mutate(photo = true, onSuccess = { deleting = null }) { deletePhoto(trip.id, photo.id) } } }
}

@Composable
internal fun MemoriesSection(state: AdventuresUiState, model: AdventuresViewModel) {
    val trip = state.trip ?: return
    val canEdit = state.canEditTrip()
    var editingMemory by remember { mutableStateOf<Memory?>(null) }
    var showMemoryEditor by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Memory?>(null) }
    var showJournal by remember { mutableStateOf(false) }
    var ratingTarget by remember(trip.id) { mutableStateOf<String?>(null) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("A place for the stories behind the trip", style = MaterialTheme.typography.titleLarge) }
        item { ElevatedCard(onClick = { if (canEdit) showJournal = true }) { Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text("Trip journal", style = MaterialTheme.typography.titleMedium)
            Text(state.journal?.overallSummary ?: "Write about the adventure, the good parts, and what to remember next time.", maxLines = 3)
            if (canEdit) Text("Write or edit →", color = MaterialTheme.colorScheme.primary)
            else state.journal?.let { journal ->
                listOf("Favorite part" to journal.favoritePart, "Family enjoyed" to journal.familyEnjoyed,
                    "Went well" to journal.wentWell, "Could improve" to journal.couldImprove,
                    "Do differently" to journal.doDifferently, "Problems" to journal.problems,
                    "Notes" to journal.notes, "Would visit again" to journal.wouldVisitAgain?.toString())
                    .forEach { (label, value) -> if (!value.isNullOrBlank()) Text("$label: $value") }
            }
        } } }
        item { ElevatedCard(onClick = { if (canEdit) ratingTarget = "trip" }) { Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text("Adventure rating", style = MaterialTheme.typography.titleMedium)
            Text(state.rating?.overall?.let { "$it / 5 overall" } ?: "Add optional ratings and a review")
            if (!canEdit) RatingReadOnly(state.rating)
        } } }
        items(state.stays, key = { "rating-${it.id}" }) { stay ->
            ElevatedCard(onClick = { if (canEdit && state.stayRatings.containsKey(stay.id)) ratingTarget = stay.id }) { Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text("Rate ${stay.campgroundName}", style = MaterialTheme.typography.titleMedium)
                Text(tripDateLabel(stay.arrivalDate, stay.departureDate))
                Text(if (!state.stayRatings.containsKey(stay.id)) {
                    if (state.stayRatingError == null) "Loading rating…" else "Rating unavailable"
                } else
                    state.stayRatings[stay.id]?.overall?.let { "$it / 5 overall" } ?: "Add optional ratings and a review")
                if (!canEdit) RatingReadOnly(state.stayRatings[stay.id])
            } }
        }
        if (state.stayRatingError != null && state.stays.any { !state.stayRatings.containsKey(it.id) }) item {
            Text(state.stayRatingError, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = model::refreshStayRatings) { Text("Retry ratings") }
        }
        item { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Favorite memories", style = MaterialTheme.typography.titleLarge)
            if (canEdit) TextButton(onClick = { editingMemory = null; showMemoryEditor = true }) { Text("+ Add") }
        } }
        if (state.memories.isEmpty()) item { Text("No memories yet. Record a favorite moment whenever you like.") }
        items(state.memories, key = { it.id }) { memory -> ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Text(memory.title, style = MaterialTheme.typography.titleMedium)
                memory.memoryDate?.let { Text(it, style = MaterialTheme.typography.labelMedium) }
                memory.description?.let { Text(it) }
                memory.longText?.let { Text(it) }
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    memory.photoIds.mapNotNull { id -> state.photos.firstOrNull { it.id == id } }.forEach { photo ->
                        PrivatePhoto(photo.thumbnailUrl, memory.title, Modifier.size(70.dp).padding(2.dp),
                            onFailure = { model.verifyTripAccess(trip.id) })
                    }
                }
                if (canEdit) Row { TextButton(onClick = { editingMemory = memory; showMemoryEditor = true }) { Text("Edit") }
                    TextButton(onClick = { deleting = memory }) { Text("Delete") } }
            }
        } }
        if (state.memories.size < state.memoriesTotal) item { TextButton(onClick = model::moreMemories) { Text("Load more memories") } }
    }
    if (canEdit && showJournal) JournalEditor(trip.id, state, model) { showJournal = false }
    ratingTarget?.takeIf { canEdit }?.let { target -> RatingEditor(trip.id, target.takeUnless { it == "trip" },
        if (target == "trip") state.rating else state.stayRatings[target], state, model) { ratingTarget = null } }
    if (canEdit && showMemoryEditor) MemoryEditor(trip.id, editingMemory, state, model) { showMemoryEditor = false }
    deleting?.takeIf { canEdit }?.let { memory -> ConfirmDialog("Delete memory?", memory.title, onDismiss = { deleting = null }) {
        model.mutate(onSuccess = { deleting = null }) { deleteMemory(trip.id, memory.id) }
    } }
}

@Composable
private fun RatingReadOnly(rating: Rating?) {
    if (rating == null) return
    listOf("Campsite" to rating.campsiteQuality, "Facilities" to rating.facilities,
        "Activities" to rating.activities, "Family friendliness" to rating.familyFriendliness)
        .forEach { (label, value) -> if (value != null) Text("$label: $value / 5") }
    rating.wouldReturn?.let { Text("Would return: $it") }
    rating.review?.let { Text(it) }
}

@Composable
private fun JournalEditor(trip: String, state: AdventuresUiState, model: AdventuresViewModel, onDismiss: () -> Unit) {
    val original = state.journal
    var summary by remember { mutableStateOf(original?.overallSummary ?: "") }
    var favorite by remember { mutableStateOf(original?.favoritePart ?: "") }
    var family by remember { mutableStateOf(original?.familyEnjoyed ?: "") }
    var well by remember { mutableStateOf(original?.wentWell ?: "") }
    var improve by remember { mutableStateOf(original?.couldImprove ?: "") }
    var differently by remember { mutableStateOf(original?.doDifferently ?: "") }
    var problems by remember { mutableStateOf(original?.problems ?: "") }
    var notes by remember { mutableStateOf(original?.notes ?: "") }
    var again by remember { mutableStateOf(original?.wouldVisitAgain?.toString() ?: "") }
    var confirmDiscard by remember { mutableStateOf(false) }
    val dirty = summary != (original?.overallSummary ?: "") || favorite != (original?.favoritePart ?: "") ||
        family != (original?.familyEnjoyed ?: "") || well != (original?.wentWell ?: "") ||
        improve != (original?.couldImprove ?: "") || differently != (original?.doDifferently ?: "") ||
        problems != (original?.problems ?: "") || notes != (original?.notes ?: "") || again != (original?.wouldVisitAgain?.toString() ?: "")
    val close = { if (dirty) confirmDiscard = true else onDismiss() }
    AlertDialog(onDismissRequest = close, title = { Text("Trip journal") },
        text = { Column(Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Input("Our adventure", summary, { summary = it }, 3)
            Input("Favorite part", favorite, { favorite = it }, 2)
            Input("What the family enjoyed", family, { family = it }, 2)
            Input("What went well", well, { well = it }, 2)
            Input("What could improve", improve, { improve = it }, 2)
            Input("What we'd do differently", differently, { differently = it }, 2)
            Input("Problems or issues", problems, { problems = it }, 2)
            Input("Other notes", notes, { notes = it }, 2)
            Choice("Visit again?", again, listOf("", "true", "false")) { again = it }
        } }, confirmButton = { TextButton(onClick = {
            val body = patch("overall_summary" to summary.ifBlank { null }, "favorite_part" to favorite.ifBlank { null },
                "family_enjoyed" to family.ifBlank { null }, "went_well" to well.ifBlank { null },
                "could_improve" to improve.ifBlank { null }, "do_differently" to differently.ifBlank { null },
                "problems" to problems.ifBlank { null }, "notes" to notes.ifBlank { null },
                "would_visit_again" to again.toBooleanStrictOrNull())
            model.mutate(onSuccess = onDismiss) { saveJournal(trip, body) }
        }, enabled = !state.busy) { Text("Save journal") } },
        dismissButton = { TextButton(onClick = close) { Text("Cancel") } })
    if (confirmDiscard) ConfirmDialog("Discard unsaved journal?", "Your edits have not been saved.",
        onDismiss = { confirmDiscard = false }, confirmLabel = "Discard") { confirmDiscard = false; onDismiss() }
}

@Composable
private fun MemoryEditor(trip: String, existing: Memory?, state: AdventuresUiState, model: AdventuresViewModel, onDismiss: () -> Unit) {
    var title by remember(existing?.id) { mutableStateOf(existing?.title ?: "") }
    var description by remember(existing?.id) { mutableStateOf(existing?.description ?: "") }
    var longText by remember(existing?.id) { mutableStateOf(existing?.longText ?: "") }
    var date by remember(existing?.id) { mutableStateOf(existing?.memoryDate ?: "") }
    val chosen = remember(existing?.id) { mutableStateListOf<String>().also { it.addAll(existing?.photoIds ?: emptyList()) } }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (existing == null) "New memory" else "Edit memory") },
        text = { Column(Modifier.heightIn(max = 530.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Input("Title *", title, { title = it }); Input("Short description", description, { description = it }, 2)
            Input("Story", longText, { longText = it }, 3); DateInput("Date", date) { date = it }
            Text("Attach photos from this trip (${chosen.size}/50)")
            state.photos.forEach { photo -> Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Checkbox(checked = photo.id in chosen, onCheckedChange = { checked ->
                    if (checked && chosen.size < 50) chosen.add(photo.id) else if (!checked) chosen.remove(photo.id)
                })
                PrivatePhoto(photo.thumbnailUrl, photo.caption ?: "Photo", Modifier.size(45.dp))
                Text(photo.caption ?: photo.originalFilename, Modifier.weight(1f), maxLines = 1)
            } }
            if (state.photos.size < state.photosTotal) TextButton(onClick = model::morePhotos) { Text("Load more photos") }
        } }, confirmButton = { TextButton(onClick = {
            val body = patch("title" to title.trim(), "description" to description.ifBlank { null },
                "long_text" to longText.ifBlank { null }, "memory_date" to date.ifBlank { null }, "photo_ids" to chosen.toList())
            model.mutate(onSuccess = onDismiss) { if (existing == null) createMemory(trip, body) else editMemory(trip, existing.id, body) }
        }, enabled = title.isNotBlank() && !state.busy) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
private fun RatingEditor(trip: String, stay: String?, original: Rating?, state: AdventuresUiState,
    model: AdventuresViewModel, onDismiss: () -> Unit) {
    var overall by remember(stay) { mutableStateOf(original?.overall) }
    var campsite by remember(stay) { mutableStateOf(original?.campsiteQuality) }
    var facilities by remember(stay) { mutableStateOf(original?.facilities) }
    var activities by remember(stay) { mutableStateOf(original?.activities) }
    var family by remember(stay) { mutableStateOf(original?.familyFriendliness) }
    var choice by remember(stay) { mutableStateOf(original?.wouldReturn ?: "") }
    var review by remember(stay) { mutableStateOf(original?.review ?: "") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (stay == null) "Rate this adventure" else "Rate campground stay") },
        text = { Column(Modifier.heightIn(max = 530.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Stars("Overall", overall) { overall = it }; Stars("Campsite", campsite) { campsite = it }
            Stars("Facilities", facilities) { facilities = it }; Stars("Activities", activities) { activities = it }
            Stars("Family friendliness", family) { family = it }
            Choice("Would return?", choice, listOf("", "yes", "no", "undecided")) { choice = it }
            Input("Written review", review, { review = it }, 3)
        } }, confirmButton = { TextButton(onClick = {
            val body = patch("overall" to overall,
                "campsite_quality" to campsite, "facilities" to facilities, "activities" to activities,
                "family_friendliness" to family, "would_return" to choice.ifBlank { null },
                "review" to review.ifBlank { null })
            model.mutate(onSuccess = onDismiss) {
                if (stay == null) saveRating(trip, body) else saveStayRating(trip, stay, body)
            }
        }, enabled = !state.busy) { Text("Save rating") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
private fun Stars(label: String, value: Int?, onChange: (Int?) -> Unit) {
    Column { Text(label, style = MaterialTheme.typography.labelLarge)
        Row { (1..5).forEach { number -> TextButton(onClick = { onChange(number) }, contentPadding = PaddingValues(0.dp)) {
            Text(if (value != null && number <= value) "★" else "☆", style = MaterialTheme.typography.headlineSmall)
        } }; TextButton(onClick = { onChange(null) }) { Text("Clear") } }
    }
}
