package com.alex.remihub.challenges
import com.alex.remihub.ui.ModuleIntro

import android.app.DatePickerDialog
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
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
import java.time.temporal.ChronoUnit
import java.math.BigDecimal
import java.util.Locale

private const val DISTANCE = "cumulative_distance"
private const val WEEKLY = "weekly_workouts"
private const val WEIGHT = "percentage_weight_loss"
private const val STEPS = "cumulative_steps"
private val supportedTypes = setOf(DISTANCE, WEEKLY, WEIGHT, STEPS)
private sealed interface PendingWeightSharing {
    data class Consent(val next: WeightConsent, val description: String) : PendingWeightSharing
    data class Photo(val weighinId: String, val photoId: String, val share: Boolean) : PendingWeightSharing
}
private fun number(value: Double?) = String.format(Locale.US, "%.2f", value ?: 0.0)
internal fun wholeSteps(value: String, allowZero: Boolean = true): Int? =
    value.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }?.toIntOrNull()?.takeIf { allowZero || it > 0 }
internal fun stepsLabel(value: Long?): String = String.format(Locale.US, "%,d", value ?: 0L)
internal fun challengePresentation(type: String): String = if (type in supportedTypes) type else "unsupported"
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
internal fun countdown(start: String, today: String): Long? = runCatching {
    ChronoUnit.DAYS.between(LocalDate.parse(today), LocalDate.parse(start)).takeIf { it > 0 }
}.getOrNull()
internal fun combinedMiles(people: List<ChallengeParticipant>): Double = people.sumOf { it.totalMiles ?: 0.0 }
internal fun groupEntriesByDate(entries: List<ChallengeEntry>): Map<String, List<ChallengeEntry>> = entries.groupBy { it.date }
internal fun progressFraction(percent: Double?): Float = ((percent ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f)
internal fun paceLabel(miles: Double?, duration: Int?): String? =
    if (miles != null && miles > 0 && duration != null && duration > 0) durationLabel((duration / miles).toInt()) + "/mi" else null
private fun entryLabel(entry: ChallengeEntry) = entry.displayName?.takeIf { it.isNotBlank() } ?: entry.email

internal fun mergeSelectedPhotoUris(previous: List<String>, selected: List<String>): ArrayList<String> =
    if (selected.isEmpty()) ArrayList(previous) else ArrayList((previous + selected).distinct())

@Composable private fun ChallengeDatePicker(value: String, onChange: (String) -> Unit, label: String) {
    val context = LocalContext.current
    OutlinedButton(onClick = {
        val initial = runCatching { LocalDate.parse(value) }.getOrElse { LocalDate.now() }
        DatePickerDialog(context, { _, year, month, day ->
            onChange(LocalDate.of(year, month + 1, day).toString())
        }, initial.year, initial.monthValue - 1, initial.dayOfMonth).show()
    }) { Icon(Icons.Default.DateRange, null); Spacer(Modifier.width(8.dp)); Text("$label: $value") }
}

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
    var competitionMode by remember(selected?.id, resetRevision) { mutableStateOf(selected?.competitionMode ?: "most_steps") }
    var stepGoal by remember(selected?.id, resetRevision) { mutableStateOf(selected?.targetSteps?.toString() ?: "") }
    var participants by remember(selected?.id, resetRevision) { mutableStateOf(selected?.participants?.map { it.userId }?.toSet().orEmpty()) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (editing) "Manage challenge" else "New challenge", style = MaterialTheme.typography.titleLarge)
        if (selected != null) TextButton(onClick = { editing = !editing }) { Text(if (editing) "Create new instead" else "Edit selected instead") }
        if (!editing) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(DISTANCE to "Distance", WEEKLY to "Weekly", WEIGHT to "Weight", STEPS to "Steps").forEach { (key, label) ->
                FilterChip(selected = type == key, onClick = { type = key }, label = { Text(label) })
            }
        }
        OutlinedTextField(name, { name = it }, label = { Text("Name") })
        OutlinedTextField(start, { start = it }, label = { Text("Start (YYYY-MM-DD)") })
        OutlinedTextField(deadline, { deadline = it }, label = { Text("Deadline (YYYY-MM-DD)") })
        when (type) {
            DISTANCE -> { OutlinedTextField(activity, { activity = it }, label = { Text("Activity") }); OutlinedTextField(target, { target = it }, label = { Text("Target miles per participant") }) }
            WEEKLY -> { OutlinedTextField(weekly, { weekly = it }, label = { Text("Workouts per week") }); OutlinedTextField(activityDescription, { activityDescription = it }, label = { Text("Activity description (optional)") }) }
            STEPS -> {
                Text("Competition mode")
                Row { listOf("most_steps" to "Most steps", "first_to_goal" to "First to goal").forEach { (mode, label) ->
                    FilterChip(selected = competitionMode == mode, onClick = { competitionMode = mode }, label = { Text(label) })
                    Spacer(Modifier.width(8.dp))
                } }
                OutlinedTextField(stepGoal, { stepGoal = it.filter(Char::isDigit) },
                    label = { Text(if (competitionMode == "first_to_goal") "Step goal (required)" else "Step goal (optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
            }
            WEIGHT -> { Text("Weekly check-in day"); Row(Modifier.horizontalScroll(rememberScrollState())) { listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEachIndexed { i, label -> TextButton(onClick = { checkinDay = i }) { Text(if (i == checkinDay) "[$label]" else label) } } }; OutlinedTextField(weightGoal, { weightGoal = it }, label = { Text("Percentage goal (optional)") }) }
            else -> Text("This challenge type is not supported by this version of the app.")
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
                STEPS -> competitionMode in setOf("most_steps", "first_to_goal") && (stepGoal.isBlank() && competitionMode == "most_steps" || wholeSteps(stepGoal, false) != null)
                WEIGHT -> weightGoal.isBlank() || parsedDecimal(weightGoal, 100.0) != null
                else -> false }
        Button(onClick = {
            val fields = mutableListOf<Pair<String, Any?>>("name" to name.trim(), "description" to description.ifBlank { null }, "start_date" to start, "deadline" to deadline)
            when (type) {
                DISTANCE -> { fields += "activity" to activity.trim(); fields += "target_distance_miles" to parsedDecimal(target, 100000.0) }
                WEEKLY -> { fields += "activity_description" to activityDescription.ifBlank { null }; fields += "required_workouts_per_week" to weekly.toInt() }
                STEPS -> { fields += "competition_mode" to competitionMode; fields += "target_steps" to stepGoal.takeIf { it.isNotBlank() }?.toInt() }
                WEIGHT -> { fields += "weekly_checkin_day" to checkinDay; fields += "target_weight_loss_percent" to weightGoal.takeIf { it.isNotBlank() }?.toDouble() }
            }
            if (!editing) { fields += "challenge_type" to type; fields += "participant_ids" to participants.toList() }
            val body = challengeBody(*fields.toTypedArray())
            onSave(body, participants.toList(), !editing)
        }, enabled = valid && !busy) { Text("Save challenge") }
    }
}

@Composable
fun ChallengeScreen(user: AuthenticatedUser, vm: ChallengeViewModel = viewModel(), qaInitialWeight: String? = null) {
    val state by vm.ui.collectAsState()
    var adminForm by remember { mutableStateOf(false) }
    LaunchedEffect(user.id) { vm.setUser(user.id); vm.refreshList(user.role == "admin") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            ModuleIntro("Together", "Fitness Challenges", "Move together. Make progress.", Modifier.weight(1f))
            IconButton(onClick = { vm.refreshList(user.role == "admin") }) { Icon(Icons.Default.Refresh, "Refresh challenges") }
        }
        if (user.role == "admin") TextButton(onClick = { adminForm = !adminForm }) { Text(if (adminForm) "Close editor" else "Create or manage challenge") }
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
        state.detail?.let { detail ->
            ChallengeHero(detail, user.id)
            detail.description?.takeIf { it.isNotBlank() }?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            detail.activityDescription?.takeIf { it.isNotBlank() }?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        listOf("active", "upcoming", "completed").forEach { status ->
            val rows = state.list.filter { it.status == status }
            if (rows.isNotEmpty()) {
                Text(status.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { rows.forEach { item ->
                    val selected = item.id == state.selectedId
                    Surface(onClick = { vm.select(item.id); adminForm = false }, modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp), color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .55f),
                        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(challengeIcon(item), null, tint = MaterialTheme.colorScheme.primary)
                            Column(Modifier.weight(1f)) {
                                Text(item.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(if (selected) typeLabel(item) else "${item.startDate} – ${item.deadline}", style = MaterialTheme.typography.bodySmall)
                                if (status == "upcoming") countdown(item.startDate, item.today)?.let { Text("Starts in $it ${if (it == 1L) "day" else "days"}", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium) }
                            }
                            if (selected) Icon(Icons.Default.CheckCircle, "Selected", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                } }
            }
        }
        state.detail?.let { detail ->
            when (challengePresentation(detail.type)) {
                WEIGHT -> WeightPanel(detail, state.history, user.id, state.busy, state.pendingPhotos != null, state.savedRecordRevision, vm, qaInitialWeight)
                DISTANCE, WEEKLY, STEPS -> ActivityPanel(detail, state.entries, user.id, state.busy, state.pendingPhotos != null, state.savedRecordRevision, vm)
                else -> Text("This challenge type is not supported by this version of the app.")
            }
        }
    }
}

private fun typeLabel(item: Challenge): String = when (item.type) {
    DISTANCE -> "${item.activity ?: "Distance"} · ${number(item.targetMiles)} mi each"
    WEEKLY -> "${item.weeklyGoal ?: 0} workouts/week"
    STEPS -> if (item.competitionMode == "first_to_goal") "First to ${stepsLabel(item.targetSteps?.toLong())} steps" else "Most steps at deadline"
    WEIGHT -> "Private check-ins · opt-in ranking"
    else -> "Unsupported challenge type"
}

private fun challengeIcon(item: Challenge) = when (item.type) {
    DISTANCE -> Icons.Default.DirectionsRun
    WEEKLY -> Icons.Default.FitnessCenter
    STEPS -> Icons.Default.DirectionsWalk
    WEIGHT -> Icons.Default.Favorite
    else -> Icons.Default.HelpOutline
}

@Composable private fun ChallengeHero(challenge: Challenge, userId: String) {
    val accent = when (challenge.type) {
        DISTANCE -> MaterialTheme.colorScheme.primary
        WEEKLY -> MaterialTheme.colorScheme.tertiary
        STEPS -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.secondary
    }
    val mine = challenge.participants.firstOrNull { it.userId == userId }
    Card(colors = CardDefaults.cardColors(containerColor = accent.copy(alpha = .12f)),
        shape = RoundedCornerShape(26.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(shape = CircleShape, color = accent.copy(alpha = .18f)) {
                    Icon(challengeIcon(challenge), null, modifier = Modifier.padding(12.dp).size(28.dp), tint = accent)
                }
                Column {
                    Text(challenge.status.replaceFirstChar { it.uppercase() } + " challenge",
                        style = MaterialTheme.typography.labelLarge, color = accent)
                    Text(challenge.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                }
            }
            Text("${challenge.startDate} – ${challenge.deadline}" +
                if (challenge.type == DISTANCE) " · ${challenge.activity ?: "Distance"}" else "",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (challenge.status == "upcoming") countdown(challenge.startDate, challenge.today)?.let {
                Text("Starts in $it ${if (it == 1L) "day" else "days"}", style = MaterialTheme.typography.titleMedium, color = accent)
            }
            if (challenge.type == DISTANCE && mine != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    val target = progressFraction(mine.percentComplete)
                    val animated by animateFloatAsState(targetValue = target, animationSpec = tween(600), label = "Challenge progress")
                    Box(Modifier.size(128.dp), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.fillMaxSize()) {
                            drawArc(accent.copy(alpha = .17f), 0f, 360f, false, style = Stroke(14.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
                            drawArc(accent, -90f, 360f * animated, false, style = Stroke(14.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${number(mine.percentComplete)}%", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text("complete", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${number(mine.totalMiles)} mi", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text("of ${number(challenge.targetMiles)} mi target")
                        Text("${number(mine.remainingMiles)} mi remaining", color = accent)
                        Text(mine.dailyMilesNeeded?.let { "${number(it)} mi/day needed" } ?: "Deadline passed",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            } else if (challenge.type == WEEKLY && mine != null) {
                mine.currentWeek?.let { week ->
                    Text("This week: ${week.count} of ${week.required} workouts", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    RoundedProgress(progressFraction(week.percent), accent)
                }
            } else if (challenge.type == WEIGHT) {
                Text("Private check-ins · opt-in ranking", color = accent)
            } else if (challenge.type == STEPS) {
                Text(typeLabel(challenge), color = accent)
                mine?.let { Text("${stepsLabel(it.totalSteps)} steps", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable private fun RoundedProgress(progress: Float, color: Color) {
    val animated by animateFloatAsState(targetValue = progress, animationSpec = tween(500), label = "Participant progress")
    Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(color.copy(alpha = .15f))) {
        Box(Modifier.fillMaxWidth(animated).fillMaxHeight().clip(CircleShape).background(color))
    }
}

@Composable private fun InitialAvatar(label: String, index: Int) {
    val palette = listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.secondary)
    val color = palette[index % palette.size]
    Box(Modifier.size(42.dp).clip(CircleShape).background(color.copy(alpha = .19f)), contentAlignment = Alignment.Center) {
        Text(label.trim().firstOrNull()?.uppercase() ?: "?", color = color, fontWeight = FontWeight.Bold)
    }
}

@Composable private fun ChallengePhotoView(photo: ChallengePhoto) {
    val context = LocalContext.current
    val loader = remember { ImageLoader.Builder(context).okHttpClient(RetrofitClient.okHttpClient).build() }
    var large by remember(photo.id) { mutableStateOf(false) }
    val url = if (large) photo.originalUrl else photo.thumbnailUrl
    val request = remember(url) { ImageRequest.Builder(context).data(RetrofitClient.BASE_URL.trimEnd('/') + url)
        .memoryCachePolicy(CachePolicy.DISABLED).diskCachePolicy(CachePolicy.DISABLED).build() }
    AsyncImage(model = request, imageLoader = loader, contentDescription = "Challenge photo; tap to enlarge",
        modifier = Modifier.size(if (large) 260.dp else 112.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable { large = !large }, contentScale = if (large) ContentScale.Fit else ContentScale.Crop)
}

@Composable private fun ParticipantProgress(challenge: Challenge, userId: String) {
    if (challenge.type == WEIGHT) return
    if (challenge.type == STEPS) {
        val result = challenge.competitionResult
        result?.let {
            val leaders = if (it.status == "decided") challenge.participants.filter { person -> person.userId in it.winnerIds }
                else challenge.participants.filter { person -> person.totalSteps == it.leadingSteps }
            val names = leaders.joinToString(", ") { person -> person.label }
            Text(when (it.status) {
                "decided" -> "Winner${if (it.winnerIds.size == 1) "" else "s (tie)"}: $names${it.winningDate?.let { day -> " · Goal reached $day" } ?: ""}"
                "no_winner" -> "Completed · No participant reached the goal by the deadline."
                else -> "Current leader${if (leaders.size == 1) "" else "s"}: $names · ${stepsLabel(it.leadingSteps)} steps"
            }, style = MaterialTheme.typography.titleMedium)
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("Participants", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (challenge.type == DISTANCE) Text("${number(combinedMiles(challenge.participants))} mi together",
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
    challenge.participants.forEachIndexed { index, person ->
        val mine = person.userId == userId
        val accent = if (mine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = if (mine) MaterialTheme.colorScheme.primaryContainer.copy(alpha = .55f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .55f)),
            shape = RoundedCornerShape(18.dp)) { Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                InitialAvatar(person.label, index)
                Column(Modifier.weight(1f)) {
                    Text(person.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    if (mine) Text("You", style = MaterialTheme.typography.labelMedium, color = accent)
                }
                when (challenge.type) {
                    DISTANCE -> Text("${number(person.totalMiles)} mi", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    STEPS -> Text("#${person.rank ?: "–"} · ${stepsLabel(person.totalSteps)} steps", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    WEEKLY -> Text("${person.totalWorkouts ?: 0}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
            if (challenge.type == DISTANCE) {
                RoundedProgress(progressFraction(person.percentComplete), accent)
                Text("${number(person.percentComplete)}% complete · ${number(person.remainingMiles)} mi remaining",
                    style = MaterialTheme.typography.bodySmall)
                Text(person.dailyMilesNeeded?.let { "${number(it)} mi/day needed" } ?: "Deadline passed",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (challenge.type == STEPS) {
                Text("${stepsLabel(person.dailyAverageSteps)} steps/day · ${stepsLabel(person.stepsBehindLeader)} behind leader")
                Text("${person.recordedDays ?: 0} recorded days (${person.zeroStepDays ?: 0} with zero steps) · ${person.unreportedElapsedDays ?: 0} unreported elapsed days",
                    style = MaterialTheme.typography.bodySmall)
                if (challenge.targetSteps != null) {
                    RoundedProgress(progressFraction(person.goalPercentComplete), accent)
                    Text("${person.goalPercentComplete ?: 0.0}% of ${stepsLabel(challenge.targetSteps.toLong())} steps · ${stepsLabel(person.stepsToGoal)} remaining" +
                        (person.goalReachedOn?.let { " · Reached $it" } ?: ""), style = MaterialTheme.typography.bodySmall)
                }
            } else if (challenge.type == WEEKLY) {
                Text("${person.totalWorkouts ?: 0} total workouts")
                person.currentWeek?.let {
                    Text("This week: ${it.count}/${it.required} (${it.eligibleStart}–${it.eligibleEnd})")
                    RoundedProgress(progressFraction(it.percent), accent)
                }
                Text("${person.successfulWeeks ?: 0}/${person.completedWeeks ?: 0} successful weeks · ${number(person.successPercentage)}% · streak ${person.currentStreak ?: 0} (longest ${person.longestStreak ?: 0})", style = MaterialTheme.typography.bodySmall)
                person.weeklyResults.forEach { Text("${it.eligibleStart}–${it.eligibleEnd}: ${it.count}/${it.required} ${if (it.successful) "✓" else "Not met"}") }
            }
        } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun ActivityPanel(detail: Challenge, entries: List<ChallengeEntry>, userId: String, busy: Boolean, pendingPhotos: Boolean, saveRevision: Long, vm: ChallengeViewModel) {
    ParticipantProgress(detail, userId)
    var editingId by rememberSaveable(detail.id) { mutableStateOf<String?>(null) }
    var sheetOpen by rememberSaveable(detail.id) { mutableStateOf(false) }
    var observedSaveRevision by rememberSaveable(detail.id) { mutableStateOf(saveRevision) }
    val editing = entries.firstOrNull { it.id == editingId }
    LaunchedEffect(saveRevision) {
        if (saveRevision != observedSaveRevision) {
            observedSaveRevision = saveRevision
            editingId = null
            sheetOpen = false
        }
    }
    if (detail.participants.any { it.userId == userId } && !(detail.type == WEEKLY && detail.status == "upcoming")) {
        Button(onClick = { editingId = null; sheetOpen = true }, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp),
            enabled = !busy && !pendingPhotos) {
            Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text(if (detail.type == STEPS) "Log daily steps" else "Log activity")
        }
    }
    if (sheetOpen && (editingId == null || editing != null)) {
        ModalBottomSheet(onDismissRequest = { if (!busy) { sheetOpen = false; editingId = null } }) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
                EntryForm(detail, editing, busy, pendingPhotos, saveRevision, vm, onDone = { sheetOpen = false; editingId = null })
                Spacer(Modifier.height(24.dp))
            }
        }
    }
    Text(if (detail.type == STEPS) "Daily steps history" else "Activity history", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    if (entries.isEmpty()) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .55f)), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.DirectionsRun, null, tint = MaterialTheme.colorScheme.primary)
                Text(if (detail.type == STEPS) "No daily steps recorded yet." else "No activities logged yet.", style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
    groupEntriesByDate(entries).forEach { (date, group) ->
        Text(date, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        group.forEach { entry ->
            ActivityFeedItem(entry, detail.type, userId, busy, onEdit = { editingId = entry.id; sheetOpen = true }, vm = vm)
        }
    }
    if (entries.isNotEmpty() && entries.size % 50 == 0) TextButton(onClick = { vm.more() }, enabled = !busy) { Text("Load more") }
}

@Composable private fun ActivityFeedItem(entry: ChallengeEntry, type: String, userId: String, busy: Boolean, onEdit: () -> Unit, vm: ChallengeViewModel) {
    var menuOpen by remember(entry.id) { mutableStateOf(false) }
    var confirmDelete by remember(entry.id) { mutableStateOf(false) }
    var confirmPhoto by remember(entry.id) { mutableStateOf<ChallengePhoto?>(null) }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .55f)),
        shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                InitialAvatar(entryLabel(entry), entryLabel(entry).hashCode().and(Int.MAX_VALUE))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(entryLabel(entry), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    if (entry.userId == userId) Text("You", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
                if (entry.userId == userId) {
                    Box {
                        IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, if (type == STEPS) "Daily steps actions" else "Activity actions") }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(text = { Text(if (type == STEPS) "Edit daily steps" else "Edit activity") }, onClick = { menuOpen = false; onEdit() })
                            entry.photos.forEachIndexed { index, photo ->
                                DropdownMenuItem(text = { Text("Remove photo ${index + 1}") }, onClick = { menuOpen = false; confirmPhoto = photo }, enabled = !busy)
                            }
                            DropdownMenuItem(text = { Text(if (type == STEPS) "Delete daily steps and photos" else "Delete activity and photos") }, onClick = { menuOpen = false; confirmDelete = true }, enabled = !busy)
                        }
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(if (type == STEPS) "${stepsLabel(entry.stepCount?.toLong())} steps" else entry.miles?.let { "${number(it)} mi" } ?: "Workout", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                if (type != STEPS) Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    entry.durationSeconds?.let { Text("Duration ${durationLabel(it)}", style = MaterialTheme.typography.bodyMedium) }
                    paceLabel(entry.miles, entry.durationSeconds)?.let { Text("Pace $it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary) }
                }
            }
            if (type != STEPS) entry.workoutDetails?.let { Text(it) }
            entry.notes?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (entry.photos.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                entry.photos.forEach { ChallengePhotoView(it) }
            }
        }
    }
    if (confirmDelete) AlertDialog(onDismissRequest = { confirmDelete = false }, title = { Text(if (type == STEPS) "Delete daily steps?" else "Delete activity?") },
        text = { Text("This also deletes its photos.") },
        confirmButton = { TextButton(onClick = { vm.mutate { repo, id -> repo.deleteEntry(id, entry.id) }; confirmDelete = false }, enabled = !busy) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } })
    confirmPhoto?.let { photo -> AlertDialog(onDismissRequest = { confirmPhoto = null }, title = { Text("Remove photo?") },
        confirmButton = { TextButton(onClick = { vm.mutate { repo, id -> repo.deleteEntryPhoto(id, entry.id, photo.id) }; confirmPhoto = null }, enabled = !busy) { Text("Remove") } },
        dismissButton = { TextButton(onClick = { confirmPhoto = null }) { Text("Cancel") } })
    }
}

@Composable private fun EntryForm(detail: Challenge, editing: ChallengeEntry?, busy: Boolean, pendingPhotos: Boolean, saveRevision: Long, vm: ChallengeViewModel, onDone: () -> Unit) {
    val context = LocalContext.current
    var date by rememberSaveable(detail.id, editing?.id, saveRevision) { mutableStateOf(editing?.date ?: minOf(detail.today, detail.deadline)) }
    var miles by rememberSaveable(detail.id, editing?.id, saveRevision) { mutableStateOf(editing?.miles?.toString() ?: "") }
    var stepCount by rememberSaveable(detail.id, editing?.id, saveRevision) { mutableStateOf(editing?.stepCount?.toString() ?: "") }
    var details by rememberSaveable(detail.id, editing?.id, saveRevision) { mutableStateOf(editing?.workoutDetails ?: "") }
    var notes by rememberSaveable(detail.id, editing?.id, saveRevision) { mutableStateOf(editing?.notes ?: "") }
    var hours by rememberSaveable(detail.id, editing?.id, saveRevision) { mutableStateOf(editing?.durationSeconds?.let { (it / 3600).toString() } ?: "") }
    var minutes by rememberSaveable(detail.id, editing?.id, saveRevision) { mutableStateOf(editing?.durationSeconds?.let { (it % 3600 / 60).toString() } ?: "") }
    var seconds by rememberSaveable(detail.id, editing?.id, saveRevision) { mutableStateOf(editing?.durationSeconds?.let { (it % 60).toString() } ?: "") }
    var photoUris by rememberSaveable(detail.id, editing?.id, saveRevision) { mutableStateOf(arrayListOf<String>()) }
    val photos = photoUris.map(Uri::parse)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { selected ->
        photoUris = mergeSelectedPhotoUris(photoUris, selected.map(Uri::toString))
    }
    val duration = durationSeconds(hours, minutes, seconds)
    val valid = validDate(date, detail.startDate, if (detail.type == WEEKLY || detail.type == STEPS) minOf(detail.today, detail.deadline) else detail.deadline) &&
        (detail.type != DISTANCE || parsedDecimal(miles, 100000.0) != null) &&
        (detail.type != STEPS || wholeSteps(stepCount) != null) &&
        (detail.type == STEPS || listOf(hours, minutes, seconds).all { it.isBlank() } || duration != null) && notes.length <= 4000 && details.length <= 4000
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(if (detail.type == STEPS) { if (editing == null) "Log daily steps" else "Edit daily steps" } else { if (editing == null) "Log activity" else "Edit activity" }, style = MaterialTheme.typography.titleLarge)
        ChallengeDatePicker(date, { date = it }, "Activity date")
        if (detail.type == DISTANCE) OutlinedTextField(miles, { miles = it }, label = { Text("Distance (miles)") }, singleLine = true)
        if (detail.type == STEPS) OutlinedTextField(stepCount, { stepCount = it.filter(Char::isDigit) }, label = { Text("Steps for this day") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
        if (detail.type == STEPS) Text("One total per day. To correct a recorded day, edit its entry below.", style = MaterialTheme.typography.bodySmall)
        if (detail.type == WEEKLY) OutlinedTextField(details, { details = it }, label = { Text("Workout details (optional)") })
        if (detail.type != STEPS) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedTextField(hours, { hours = it }, modifier = Modifier.weight(1f), label = { Text("Hours") }, singleLine = true)
            OutlinedTextField(minutes, { minutes = it }, modifier = Modifier.weight(1f), label = { Text("Min") }, singleLine = true)
            OutlinedTextField(seconds, { seconds = it }, modifier = Modifier.weight(1f), label = { Text("Sec") }, singleLine = true)
        }
        OutlinedTextField(notes, { notes = it }, label = { Text("Notes (optional)") })
        TextButton(onClick = { picker.launch("image/*") }) { Text("Choose photos (${photos.size})") }
        Row { Button(onClick = {
            val fields = mutableListOf<Pair<String, Any?>>("activity_date" to date, "notes" to notes.ifBlank { null })
            if (detail.type != STEPS) fields += "duration_seconds" to duration
            if (detail.type == WEEKLY) fields += "workout_details" to details.ifBlank { null }
            else if (detail.type == STEPS) fields += "step_count" to wholeSteps(stepCount)
            else fields += "distance_miles" to parsedDecimal(miles, 100000.0)
            val body = challengeBody(*fields.toTypedArray())
            vm.saveEntry(body, editing?.id, photos, context.contentResolver)
        }, enabled = valid && !busy && !pendingPhotos) { Text(if (detail.type == STEPS) "Save steps" else "Save activity") }
            TextButton(onClick = onDone, enabled = !busy) { Text("Cancel") }
        }
    }
}

@Composable private fun WeightPanel(detail: Challenge, history: WeightHistory?, userId: String, busy: Boolean, pendingPhotos: Boolean, saveRevision: Long, vm: ChallengeViewModel, qaInitialWeight: String?) {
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
        var weight by remember(detail.id, editing?.id, saveRevision) { mutableStateOf(editing?.weight?.toString() ?: qaInitialWeight.orEmpty()) }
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
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { row.photos.orEmpty().forEach { ChallengePhotoView(it) } }
                TextButton(onClick = { editing = row }) { Text("Correct") }
                if (confirm) TextButton(onClick = { vm.mutate { repo, id -> repo.deleteWeighin(id, row.id) }; confirm = false }, enabled = !busy) { Text("Confirm delete check-in and photos") }
                else TextButton(onClick = { confirm = true }) { Text("Delete check-in") }
                row.photos.orEmpty().forEach { photo ->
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
        Row { row.photos.orEmpty().forEach { ChallengePhotoView(it) } }
    } }
}
