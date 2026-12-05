package com.alex.remihub.challenges

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.alex.remihub.auth.AuthenticatedUser
import com.alex.remihub.common.RetrofitClient
import com.alex.remihub.settings.EnrolledUser
import com.google.gson.JsonObject
import java.time.LocalDate
import java.math.BigDecimal
import java.util.Locale

private const val DISTANCE = "cumulative_distance"
private const val WEEKLY = "weekly_workouts"
private const val WEIGHT = "percentage_weight_loss"
private sealed interface PendingWeightSharing {
    data class Consent(val next: WeightConsent, val description: String) : PendingWeightSharing
    data class Photo(val weighinId: String, val photoId: String, val share: Boolean) : PendingWeightSharing
}
private fun number(value: Double?) = String.format(Locale.US, "%.2f", value ?: 0.0)
private fun validDate(value: String, min: String, max: String): Boolean =
    runCatching { val date = LocalDate.parse(value); date >= LocalDate.parse(min) && date <= LocalDate.parse(max) }.getOrDefault(false)
internal fun parsedDecimal(value: String, max: Double): Double? = runCatching {
    val decimal = BigDecimal(value.trim())
    decimal.toDouble().takeIf { decimal > BigDecimal.ZERO && decimal <= BigDecimal.valueOf(max) && decimal.scale() <= 2 }
}.getOrNull()
internal fun durationSeconds(hours: String, minutes: String, seconds: String): Int? {
    if (listOf(hours, minutes, seconds).all { it.isBlank() }) return null
    if (listOf(hours, minutes, seconds).any { it.isNotBlank() && it.toIntOrNull() == null }) return null
    val h = hours.toIntOrNull() ?: 0; val m = minutes.toIntOrNull() ?: 0; val s = seconds.toIntOrNull() ?: 0
    return (h * 3600 + m * 60 + s).takeIf { h in 0..240 && m in 0..59 && s in 0..59 && it in 1..864000 }
}
private fun durationLabel(total: Int): String = if (total >= 3600) "%d:%02d:%02d".format(total / 3600, total % 3600 / 60, total % 60) else "%d:%02d".format(total / 60, total % 60)

internal fun visibleChallengeUsers(users: List<EnrolledUser>, originalIds: Set<String>): List<EnrolledUser> =
    users.filter { it.isActive || it.id in originalIds }

@Composable private fun ChallengeAdminForm(selected: Challenge?, users: List<EnrolledUser>, busy: Boolean, resetRevision: Long, onSave: (JsonObject, List<String>, Boolean) -> Unit) {
    var editing by remember(selected?.id, resetRevision) { mutableStateOf(selected != null) }
    var type by remember(selected?.id, resetRevision) { mutableStateOf(selected?.type ?: DISTANCE) }
    var name by remember(selected?.id, resetRevision) { mutableStateOf(selected?.name ?: "") }
    var description by remember(selected?.id, resetRevision) { mutableStateOf(selected?.description ?: "") }
    var activity by remember(selected?.id, resetRevision) { mutableStateOf(selected?.activity ?: "Walking") }
    var activityDescription by remember(selected?.id, resetRevision) { mutableStateOf(selected?.activityDescription ?: "") }
    var start by remember(selected?.id, resetRevision) { mutableStateOf(selected?.startDate ?: LocalDate.now().toString()) }
    var deadline by remember(selected?.id, resetRevision) { mutableStateOf(selected?.deadline ?: LocalDate.now().toString()) }
    var target by remember(selected?.id, resetRevision) { mutableStateOf(selected?.targetMiles?.toString() ?: "50") }
    var weekly by remember(selected?.id, resetRevision) { mutableStateOf(selected?.weeklyGoal?.toString() ?: "3") }
    var checkinDay by remember(selected?.id, resetRevision) { mutableIntStateOf(selected?.checkinDay ?: 0) }
    var weightGoal by remember(selected?.id, resetRevision) { mutableStateOf(selected?.weightGoal?.toString() ?: "") }
    var participants by remember(selected?.id, resetRevision) { mutableStateOf(selected?.participants?.map { it.userId }?.toSet().orEmpty()) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (editing) "Manage challenge" else "New challenge", style = MaterialTheme.typography.titleLarge)
        if (selected != null) TextButton(onClick = { editing = !editing }) { Text(if (editing) "Create new instead" else "Edit selected instead") }
        if (!editing) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(DISTANCE to "Distance", WEEKLY to "Weekly", WEIGHT to "Weight").forEach { (key, label) ->
                FilterChip(selected = type == key, onClick = { type = key }, label = { Text(label) })
            }
        }
        OutlinedTextField(name, { name = it }, label = { Text("Name") })
        OutlinedTextField(start, { start = it }, label = { Text("Start (YYYY-MM-DD)") })
        OutlinedTextField(deadline, { deadline = it }, label = { Text("Deadline (YYYY-MM-DD)") })
        when (type) {
            DISTANCE -> { OutlinedTextField(activity, { activity = it }, label = { Text("Activity") }); OutlinedTextField(target, { target = it }, label = { Text("Target miles per participant") }) }
            WEEKLY -> { OutlinedTextField(weekly, { weekly = it }, label = { Text("Workouts per week") }); OutlinedTextField(activityDescription, { activityDescription = it }, label = { Text("Activity description (optional)") }) }
            else -> { Text("Weekly check-in day"); Row(Modifier.horizontalScroll(rememberScrollState())) { listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEachIndexed { i, label -> TextButton(onClick = { checkinDay = i }) { Text(if (i == checkinDay) "[$label]" else label) } } }; OutlinedTextField(weightGoal, { weightGoal = it }, label = { Text("Percentage goal (optional)") }) }
        }
        OutlinedTextField(description, { description = it }, label = { Text("Description (optional)") })
        Text("Participants (select at least one active user; existing inactive participants can be removed)")
        val originalIds = selected?.participants?.map { it.userId }?.toSet().orEmpty()
        visibleChallengeUsers(users, originalIds).forEach { person ->
            Row {
                Checkbox(person.id in participants,
                    onCheckedChange = { checked -> participants = if (checked) participants + person.id else participants - person.id },
                    enabled = person.isActive || person.id in participants)
                Text("${person.displayName ?: person.email}${if (person.isActive) "" else " (inactive)"}")
            }
        }
        selected?.participants?.filter { person -> users.none { it.id == person.userId } }?.forEach { person ->
            Row { Checkbox(person.userId in participants, onCheckedChange = { participants = participants - person.userId }, enabled = person.userId in participants); Text("${person.label} (inactive)") }
        }
        val valid = name.isNotBlank() && name.length <= 160 && description.length <= 4000 && activityDescription.length <= 4000 &&
            validDate(deadline, start, "9999-12-31") && participants.isNotEmpty() &&
            when (type) { DISTANCE -> activity.isNotBlank() && activity.length <= 100 && parsedDecimal(target, 100000.0) != null
                WEEKLY -> (weekly.toIntOrNull() ?: 0) in 1..1000
                else -> weightGoal.isBlank() || parsedDecimal(weightGoal, 100.0) != null }
        Button(onClick = {
            val fields = mutableListOf<Pair<String, Any?>>("name" to name.trim(), "description" to description.ifBlank { null }, "start_date" to start, "deadline" to deadline)
            when (type) {
                DISTANCE -> { fields += "activity" to activity.trim(); fields += "target_distance_miles" to parsedDecimal(target, 100000.0) }
                WEEKLY -> { fields += "activity_description" to activityDescription.ifBlank { null }; fields += "required_workouts_per_week" to weekly.toInt() }
                else -> { fields += "weekly_checkin_day" to checkinDay; fields += "target_weight_loss_percent" to weightGoal.takeIf { it.isNotBlank() }?.toDouble() }
            }
            if (!editing) { fields += "challenge_type" to type; fields += "participant_ids" to participants.toList() }
            val body = challengeBody(*fields.toTypedArray())
            onSave(body, participants.toList(), !editing)
        }, enabled = valid && !busy) { Text("Save challenge") }
    }
}

@Composable
fun ChallengeScreen(user: AuthenticatedUser, vm: ChallengeViewModel = viewModel()) {
    val state by vm.ui.collectAsState()
    var adminForm by remember { mutableStateOf(false) }
    LaunchedEffect(user.id) { vm.setUser(user.id); vm.refreshList(user.role == "admin") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Fitness Challenges", style = MaterialTheme.typography.headlineMedium)
            TextButton(onClick = { vm.refreshList(user.role == "admin") }) { Text("Refresh") }
        }
        if (user.role == "admin") Button(onClick = { adminForm = !adminForm }) { Text(if (adminForm) "Close editor" else "Create or manage challenge") }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        state.notice?.let { Text(it, color = MaterialTheme.colorScheme.tertiary) }
        if (adminForm && user.role == "admin") ChallengeAdminForm(state.detail, state.users, state.busy, state.adminResetRevision, onSave = { body, ids, creating ->
            vm.saveChallenge(body, ids, creating)
        })
        state.pendingPhotos?.let { pending ->
            Text("Saved ${if (pending.weight) "check-in" else "activity"}: photos ${pending.failedPositions} of ${pending.total} still need upload.")
            Row {
                val resolver = LocalContext.current.contentResolver
                Button(onClick = { vm.retryPhotos(resolver) }, enabled = !state.busy) { Text("Retry photos") }
                TextButton(onClick = vm::dismissPendingPhotos, enabled = !state.busy) { Text("Keep without photos") }
            }
        }
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (state.list.isEmpty() && !state.loading) Text("No challenges available yet.")
        listOf("active", "upcoming", "completed").forEach { status ->
            val rows = state.list.filter { it.status == status }
            if (rows.isNotEmpty()) {
                Text(status.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleLarge)
                rows.forEach { item ->
                    OutlinedCard(onClick = { vm.select(item.id); adminForm = false }, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(item.name, style = MaterialTheme.typography.titleMedium)
                            Text("${item.startDate} to ${item.deadline} · ${typeLabel(item)}")
                        }
                    }
                }
            }
        }
        state.detail?.let { detail ->
            HorizontalDivider()
            Text(detail.name, style = MaterialTheme.typography.headlineSmall)
            Text("${detail.startDate} to ${detail.deadline} · ${typeLabel(detail)}")
            detail.description?.let { Text(it) }
            detail.activityDescription?.let { Text(it) }
            if (detail.type == WEIGHT) WeightPanel(detail, state.history, user.id, state.busy, state.pendingPhotos != null, state.savedRecordRevision, vm)
            else ActivityPanel(detail, state.entries, user.id, state.busy, state.pendingPhotos != null, state.savedRecordRevision, vm)
        }
    }
}

private fun typeLabel(item: Challenge): String = when (item.type) {
    DISTANCE -> "${item.activity ?: "Distance"} · ${number(item.targetMiles)} mi each"
    WEEKLY -> "${item.weeklyGoal ?: 0} workouts/week"
    else -> "Private check-ins · opt-in ranking"
}

@Composable private fun ChallengePhotoView(photo: ChallengePhoto) {
    val context = LocalContext.current
    val loader = remember { ImageLoader.Builder(context).okHttpClient(RetrofitClient.okHttpClient).build() }
    var large by remember(photo.id) { mutableStateOf(false) }
    val url = if (large) photo.originalUrl else photo.thumbnailUrl
    val request = remember(url) { ImageRequest.Builder(context).data(RetrofitClient.BASE_URL.trimEnd('/') + url)
        .memoryCachePolicy(CachePolicy.DISABLED).diskCachePolicy(CachePolicy.DISABLED).build() }
    AsyncImage(model = request, imageLoader = loader, contentDescription = "Challenge photo; tap to enlarge",
        modifier = Modifier.size(if (large) 260.dp else 84.dp).clickable { large = !large }, contentScale = ContentScale.Fit)
}

@Composable private fun ParticipantProgress(challenge: Challenge) {
    if (challenge.type == WEIGHT) return
    Text("Participants", style = MaterialTheme.typography.titleMedium)
    challenge.participants.forEach { person ->
        OutlinedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
            Text(person.label, style = MaterialTheme.typography.titleSmall)
            if (challenge.type == DISTANCE) {
                Text("${number(person.totalMiles)} mi · ${number(person.percentComplete)}% complete")
                Text("${number(person.remainingMiles)} mi remaining · ${person.dailyMilesNeeded?.let { number(it) + " mi/day needed" } ?: "Deadline passed"}")
                LinearProgressIndicator(progress = ((person.percentComplete ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f), modifier = Modifier.fillMaxWidth())
            } else {
                Text("${person.totalWorkouts ?: 0} total workouts")
                person.currentWeek?.let { Text("This week: ${it.count}/${it.required} (${it.eligibleStart}–${it.eligibleEnd})") }
                Text("${person.successfulWeeks ?: 0}/${person.completedWeeks ?: 0} successful weeks · ${number(person.successPercentage)}% · streak ${person.currentStreak ?: 0} (longest ${person.longestStreak ?: 0})")
                person.weeklyResults.forEach { Text("${it.eligibleStart}–${it.eligibleEnd}: ${it.count}/${it.required} ${if (it.successful) "✓" else "Not met"}") }
            }
        } }
    }
}

@Composable private fun ActivityPanel(detail: Challenge, entries: List<ChallengeEntry>, userId: String, busy: Boolean, pendingPhotos: Boolean, saveRevision: Long, vm: ChallengeViewModel) {
    ParticipantProgress(detail)
    var editing by remember(detail.id) { mutableStateOf<ChallengeEntry?>(null) }
    LaunchedEffect(detail.id, saveRevision) { if (saveRevision > 0) editing = null }
    if (detail.participants.any { it.userId == userId } && !(detail.type == WEEKLY && detail.status == "upcoming"))
        EntryForm(detail, editing, busy, pendingPhotos, saveRevision, vm, onDone = { editing = null })
    Text("Activity history", style = MaterialTheme.typography.titleLarge)
    if (entries.isEmpty()) Text("No activities logged yet.")
    entries.forEach { entry ->
        var confirm by remember(entry.id) { mutableStateOf(false) }
        OutlinedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(entry.displayName ?: entry.email, style = MaterialTheme.typography.titleMedium)
            Text("${entry.date} · ${entry.miles?.let { number(it) + " mi" } ?: "Workout"}${entry.durationSeconds?.let { " · ${durationLabel(it)}" } ?: ""}${if (entry.miles != null && entry.miles > 0 && entry.durationSeconds != null) " · ${durationLabel((entry.durationSeconds / entry.miles).toInt())}/mi" else ""}")
            entry.workoutDetails?.let { Text(it) }; entry.notes?.let { Text(it) }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { entry.photos.forEach { ChallengePhotoView(it) } }
            if (entry.userId == userId) {
                TextButton(onClick = { editing = entry }) { Text("Edit") }
                entry.photos.forEach { photo ->
                    var removePhoto by remember(photo.id) { mutableStateOf(false) }
                    TextButton(onClick = { if (removePhoto) { vm.mutate { repo, id -> repo.deleteEntryPhoto(id, entry.id, photo.id) }; removePhoto = false } else removePhoto = true }, enabled = !busy) { Text(if (removePhoto) "Confirm remove photo" else "Remove photo") }
                }
                if (confirm) Row { TextButton(onClick = { vm.mutate { repo, id -> repo.deleteEntry(id, entry.id) }; confirm = false }, enabled = !busy) { Text("Confirm delete") }; TextButton(onClick = { confirm = false }) { Text("Cancel") } }
                else TextButton(onClick = { confirm = true }) { Text("Delete activity and photos") }
            }
        } }
    }
    if (entries.isNotEmpty() && entries.size % 50 == 0) TextButton(onClick = { vm.more() }, enabled = !busy) { Text("Load more") }
}

@Composable private fun EntryForm(detail: Challenge, editing: ChallengeEntry?, busy: Boolean, pendingPhotos: Boolean, saveRevision: Long, vm: ChallengeViewModel, onDone: () -> Unit) {
    val context = LocalContext.current
    var date by remember(detail.id, editing?.id, saveRevision) { mutableStateOf(editing?.date ?: detail.today) }
    var miles by remember(detail.id, editing?.id, saveRevision) { mutableStateOf(editing?.miles?.toString() ?: "") }
    var details by remember(detail.id, editing?.id, saveRevision) { mutableStateOf(editing?.workoutDetails ?: "") }
    var notes by remember(detail.id, editing?.id, saveRevision) { mutableStateOf(editing?.notes ?: "") }
    var hours by remember(detail.id, editing?.id, saveRevision) { mutableStateOf(editing?.durationSeconds?.let { (it / 3600).toString() } ?: "") }
    var minutes by remember(detail.id, editing?.id, saveRevision) { mutableStateOf(editing?.durationSeconds?.let { (it % 3600 / 60).toString() } ?: "") }
    var seconds by remember(detail.id, editing?.id, saveRevision) { mutableStateOf(editing?.durationSeconds?.let { (it % 60).toString() } ?: "") }
    var photos by remember(detail.id, editing?.id, saveRevision) { mutableStateOf<List<Uri>>(emptyList()) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { photos = it }
    val duration = durationSeconds(hours, minutes, seconds)
    val valid = validDate(date, detail.startDate, if (detail.type == WEEKLY) minOf(detail.today, detail.deadline) else detail.deadline) &&
        (detail.type != DISTANCE || parsedDecimal(miles, 100000.0) != null) &&
        (listOf(hours, minutes, seconds).all { it.isBlank() } || duration != null) && notes.length <= 4000 && details.length <= 4000
    OutlinedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (editing == null) "Log activity" else "Edit activity", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(date, { date = it }, label = { Text("Date (YYYY-MM-DD)") }, singleLine = true)
        if (detail.type == DISTANCE) OutlinedTextField(miles, { miles = it }, label = { Text("Distance (miles)") }, singleLine = true)
        if (detail.type == WEEKLY) OutlinedTextField(details, { details = it }, label = { Text("Workout details (optional)") })
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedTextField(hours, { hours = it }, modifier = Modifier.weight(1f), label = { Text("Hours") }, singleLine = true)
            OutlinedTextField(minutes, { minutes = it }, modifier = Modifier.weight(1f), label = { Text("Min") }, singleLine = true)
            OutlinedTextField(seconds, { seconds = it }, modifier = Modifier.weight(1f), label = { Text("Sec") }, singleLine = true)
        }
        OutlinedTextField(notes, { notes = it }, label = { Text("Notes (optional)") })
        TextButton(onClick = { picker.launch("image/*") }) { Text("Choose photos (${photos.size})") }
        Row { Button(onClick = {
            val fields = mutableListOf<Pair<String, Any?>>("activity_date" to date, "duration_seconds" to duration, "notes" to notes.ifBlank { null })
            if (detail.type == WEEKLY) fields += "workout_details" to details.ifBlank { null }
            else fields += "distance_miles" to parsedDecimal(miles, 100000.0)
            val body = challengeBody(*fields.toTypedArray())
            vm.saveEntry(body, editing?.id, photos, context.contentResolver)
        }, enabled = valid && !busy && !pendingPhotos) { Text("Save activity") }
            if (editing != null) TextButton(onClick = onDone) { Text("Cancel") }
        }
    } }
}

@Composable private fun WeightPanel(detail: Challenge, history: WeightHistory?, userId: String, busy: Boolean, pendingPhotos: Boolean, saveRevision: Long, vm: ChallengeViewModel) {
    Text("Check-ins are optional. Weights and history are private until you choose to share.")
    Text("Weekly check-in day: ${listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday").getOrElse(detail.checkinDay ?: 0) { "Monday" }}")
    detail.weightGoal?.let { Text("Optional goal: $it%") }
    if (detail.participants.any { it.userId == userId } && history != null) {
        var pendingSharing by remember(detail.id) { mutableStateOf<PendingWeightSharing?>(null) }
        Text("Your progress", style = MaterialTheme.typography.titleLarge)
        Text(when (history.checkinStatus) { "recorded" -> "Check-in recorded for this week"; "due" -> "Check-in available this week"; "no_checkin_recorded" -> "No check-in recorded for the last week"; else -> "Check-ins begin on the start date" })
        Text(history.percentageLost?.let { "$it% change from starting weight" } ?: "Record a starting weight to see percentage change.")
        if (history.weighins.size >= 2) {
            val values = history.weighins.map { it.weight.toFloat() }
            val low = values.min() - 1f; val high = values.max() + 1f
            Canvas(Modifier.fillMaxWidth().height(130.dp)) {
                val path = Path()
                values.forEachIndexed { index, value ->
                    val x = size.width * index / (values.size - 1)
                    val y = size.height * (1f - (value - low) / (high - low))
                    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, Color(0xff1d4ed8), style = Stroke(width = 4f))
            }
        }
        var editing by remember(detail.id) { mutableStateOf<Weighin?>(null) }
        LaunchedEffect(detail.id, saveRevision) { if (saveRevision > 0) editing = null }
        val context = LocalContext.current
        var date by remember(detail.id, editing?.id, saveRevision) { mutableStateOf(editing?.date ?: minOf(detail.today, detail.deadline).coerceAtLeast(detail.startDate)) }
        var weight by remember(detail.id, editing?.id, saveRevision) { mutableStateOf(editing?.weight?.toString() ?: "") }
        var photos by remember(detail.id, editing?.id, saveRevision) { mutableStateOf<List<Uri>>(emptyList()) }
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { photos = it }
        OutlinedTextField(date, { date = it }, label = { Text("Check-in date (YYYY-MM-DD)") })
        OutlinedTextField(weight, { weight = it }, label = { Text("Weight (lb)") })
        TextButton(onClick = { picker.launch("image/*") }) { Text("Choose private photos (${photos.size})") }
        Button(onClick = {
            vm.saveWeighin(challengeBody("checkin_date" to date, "weight_lb" to parsedDecimal(weight, 1000.0)), editing?.id, photos, context.contentResolver)
        }, enabled = !busy && !pendingPhotos && detail.status != "upcoming" && validDate(date, detail.startDate, minOf(detail.today, detail.deadline)) && parsedDecimal(weight, 1000.0) != null) { Text(if (editing == null) "Record check-in" else "Save correction") }
        if (editing != null) TextButton(onClick = { editing = null }) { Text("Cancel correction") }
        history.weighins.forEach { row ->
            var confirm by remember(row.id) { mutableStateOf(false) }
            OutlinedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
                Text("${row.date}: ${number(row.weight)} lb")
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { row.photos.forEach { ChallengePhotoView(it) } }
                TextButton(onClick = { editing = row }) { Text("Correct") }
                if (confirm) TextButton(onClick = { vm.mutate { repo, id -> repo.deleteWeighin(id, row.id) }; confirm = false }, enabled = !busy) { Text("Confirm delete check-in and photos") }
                else TextButton(onClick = { confirm = true }) { Text("Delete check-in") }
                row.photos.forEach { photo ->
                    Row { Checkbox(photo.sharePhoto, onCheckedChange = { pendingSharing = PendingWeightSharing.Photo(row.id, photo.id, it) }, enabled = !busy && history.consent.sharePercentage); Text("Share photo") }
                    var removePhoto by remember(photo.id) { mutableStateOf(false) }
                    TextButton(onClick = { if (removePhoto) { vm.mutate { repo, id -> repo.deleteWeighinPhoto(id, row.id, photo.id) }; removePhoto = false } else removePhoto = true }, enabled = !busy) { Text(if (removePhoto) "Confirm remove photo" else "Remove photo") }
                }
            } }
        }
        Text("Sharing choices", style = MaterialTheme.typography.titleLarge)
        Text("Only participants who choose to share appear in rankings. Turning off percentage sharing also removes shared photos.")
        val consent = history.consent
        Row { Checkbox(consent.sharePercentage, onCheckedChange = { pendingSharing = PendingWeightSharing.Consent(if (it) consent.copy(sharePercentage = true) else WeightConsent(), "percentage ranking${if (it) "" else " and any shared photos"}") }, enabled = !busy); Text("Show my percentage") }
        Row { Checkbox(consent.shareCurrentWeight, onCheckedChange = { pendingSharing = PendingWeightSharing.Consent(consent.copy(shareCurrentWeight = it), "current weight") }, enabled = !busy && consent.sharePercentage); Text("Show current weight") }
        Row { Checkbox(consent.shareAbsoluteChange, onCheckedChange = { pendingSharing = PendingWeightSharing.Consent(consent.copy(shareAbsoluteChange = it), "weight change in pounds") }, enabled = !busy && consent.sharePercentage); Text("Show weight change in pounds") }
        pendingSharing?.let { choice ->
            val description = when (choice) {
                is PendingWeightSharing.Consent -> choice.description
                is PendingWeightSharing.Photo -> "this check-in photo"
            }
            AlertDialog(
                onDismissRequest = { pendingSharing = null },
                title = { Text("Confirm sharing change") },
                text = { Text("${if (choice is PendingWeightSharing.Photo && !choice.share) "Stop sharing" else "Change sharing for"} $description? This changes what other challenge participants can see.") },
                confirmButton = { TextButton(onClick = {
                    pendingSharing = null
                    when (choice) {
                        is PendingWeightSharing.Consent -> vm.mutate { repo, id -> repo.consent(id, choice.next) }
                        is PendingWeightSharing.Photo -> vm.mutate { repo, id -> repo.sharePhoto(id, choice.weighinId, choice.photoId, choice.share) }
                    }
                }, enabled = !busy) { Text("Confirm") } },
                dismissButton = { TextButton(onClick = { pendingSharing = null }) { Text("Cancel") } }
            )
        }
    }
    Text(if (detail.status == "completed") "Completed results" else "Percentage ranking", style = MaterialTheme.typography.titleLarge)
    if (detail.rankings.isEmpty()) Text("No results shared yet.")
    detail.rankings.forEach { row -> Column {
        Text("${row.displayName} · ${row.percentageLost}%")
        row.currentWeight?.let { Text("$it lb current weight") }; row.absoluteChange?.let { Text("$it lb change") }
        Row { row.photos.forEach { ChallengePhotoView(it) } }
    } }
}
