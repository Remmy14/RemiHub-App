package com.alex.remihub.adventures

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import coil.compose.AsyncImage
import coil.ImageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.alex.remihub.common.RetrofitClient
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.delay
import com.alex.remihub.ui.ModuleIntro
import com.alex.remihub.ui.MetricStrip

private val sectionNames = listOf("Dashboard", "Calendar", "My Trips", "Campgrounds")
private val tripKinds = listOf("upcoming", "active", "historical", "undated", "cancelled", "all")
private val tripKindLabels = listOf("Upcoming", "In progress", "History", "Unscheduled", "Cancelled", "All")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdventuresScreen(userId: String, onBack: () -> Unit, model: AdventuresViewModel = viewModel()) {
    val state by model.ui.collectAsState()
    LaunchedEffect(userId) { model.bindUser(userId) }
    var showTripEditor by remember { mutableStateOf(false) }
    var showCampgroundEditor by remember { mutableStateOf(false) }
    var showTemplate by remember { mutableStateOf(false) }
    var editingTrip by remember { mutableStateOf<Trip?>(null) }
    var newTripDate by remember { mutableStateOf<LocalDate?>(null) }
    var editingCampground by remember { mutableStateOf<Campground?>(null) }
    var selectedCampgroundId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(state.accessRevoked) {
        if (state.accessRevoked) {
            showTripEditor = false
            showCampgroundEditor = false
            showTemplate = false
            selectedCampgroundId = null
        }
    }
    DisposableEffect(userId) { onDispose { model.bindUser("") } }
    val lifecycleOwner = LocalLifecycleOwner.current
    val editorOpen = showTripEditor || showCampgroundEditor
    LaunchedEffect(lifecycleOwner, userId, editorOpen, selectedCampgroundId, showTemplate) {
        if (!editorOpen) lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            when {
                showTemplate -> model.loadTemplate()
                model.ui.value.detailId != null -> model.refreshTrip()
                selectedCampgroundId != null -> model.showCampground(selectedCampgroundId!!)
                else -> model.refresh()
            }
            while (true) {
                delay(60_000L)
                when {
                    showTemplate -> model.loadTemplate()
                    model.ui.value.detailId != null -> model.refreshTrip()
                    selectedCampgroundId != null -> model.showCampground(selectedCampgroundId!!)
                    else -> model.refresh()
                }
            }
        }
    }
    val title = when {
        showTemplate -> "Master checklist"
        state.detailId != null -> state.trip?.title ?: "Trip"
        selectedCampgroundId != null -> state.campground?.name ?: "Campground"
        else -> "Adventures"
    }
    val navigateBack = {
        when {
            showTemplate -> showTemplate = false
            state.detailId != null -> model.closeTrip()
            selectedCampgroundId != null -> { selectedCampgroundId = null; model.closeCampground() }
            else -> onBack()
        }
    }
    BackHandler(enabled = !showTripEditor && !showCampgroundEditor &&
        (showTemplate || state.detailId != null || selectedCampgroundId != null)) { navigateBack() }
    Scaffold(
        topBar = {
            TopAppBar(title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { TextButton(onClick = navigateBack) { Text("‹ Back") } },
                actions = { if (!state.accessRevoked && state.detailId == null && !showTemplate && selectedCampgroundId == null) {
                    TextButton(onClick = { editingTrip = null; newTripDate = null; showTripEditor = true }) { Text("+ Trip") }
                } })
        },
        bottomBar = {
            if (!state.accessRevoked && state.detailId == null && !showTemplate && selectedCampgroundId == null) {
                NavigationBar { sectionNames.forEachIndexed { index, name ->
                    NavigationBarItem(selected = state.section == index, onClick = { model.showSection(index) },
                        icon = { Text(listOf("⌂", "▦", "♧", "△")[index]) }, label = { Text(name) })
                } }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            state.error?.let { ErrorNotice(it) {
                model.clearMessage()
                when {
                    state.detailId != null -> model.refreshTrip()
                    selectedCampgroundId != null -> model.showCampground(selectedCampgroundId!!)
                    showTemplate -> model.loadTemplate()
                    else -> model.refresh()
                }
            } }
            state.notice?.let { Text(it, Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.secondaryContainer).padding(10.dp)) }
            if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            when {
                state.accessRevoked -> Text("Adventure information is unavailable. Refresh to check access again.", Modifier.padding(16.dp))
                showTemplate -> TemplateScreen(state, model)
                state.detailId != null -> TripDetail(state, model,
                    onEdit = { editingTrip = state.trip; newTripDate = null; showTripEditor = true },
                    onTemplate = { model.loadTemplate(); showTemplate = true })
                selectedCampgroundId != null -> CampgroundDetail(state, model,
                    onTrip = { selectedCampgroundId = null; model.showTrip(it) },
                    onEdit = { editingCampground = state.campground; showCampgroundEditor = true },
                    onClose = { selectedCampgroundId = null; model.closeCampground() })
                else -> when (state.section) {
                    0 -> DashboardScreen(state, model, onAdd = { editingTrip = null; newTripDate = null; showTripEditor = true })
                    1 -> CalendarScreen(state, model, onAdd = { date -> editingTrip = null; newTripDate = date; showTripEditor = true })
                    2 -> TripsScreen(state, model, onAdd = { editingTrip = null; newTripDate = null; showTripEditor = true },
                        onTemplate = { model.loadTemplate(); showTemplate = true })
                    else -> CampgroundsScreen(state, model, onAdd = { editingCampground = null; showCampgroundEditor = true },
                        onOpen = { selectedCampgroundId = it; model.showCampground(it) })
                }
            }
        }
    }
    if (showTripEditor) TripEditor(editingTrip, state.campgrounds, model, initialDate = newTripDate,
        onDismiss = { showTripEditor = false })
    if (showCampgroundEditor) CampgroundEditor(editingCampground, model, onDismiss = { showCampgroundEditor = false })
}

@Composable
internal fun ErrorNotice(message: String, retry: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(message, Modifier.weight(1f), color = MaterialTheme.colorScheme.onErrorContainer)
        TextButton(onClick = retry) { Text("Retry") }
    }
}

@Composable
internal fun PrivatePhoto(
    url: String?, description: String, modifier: Modifier = Modifier,
    retryKey: Int = 0, onFailure: () -> Unit = {}
) {
    if (url == null) {
        Box(modifier.background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) { Text("△", style = MaterialTheme.typography.headlineLarge) }
        return
    }
    var failed by remember(url, retryKey) { mutableStateOf(false) }
    var retries by remember(url, retryKey) { mutableIntStateOf(0) }
    val context = LocalContext.current
    val loader = remember { ImageLoader.Builder(context).okHttpClient(RetrofitClient.okHttpClient).build() }
    val request = remember(url, retryKey, retries) {
        ImageRequest.Builder(context).data(RetrofitClient.BASE_URL.trimEnd('/') + url + "?retry=$retryKey-$retries")
            .diskCachePolicy(CachePolicy.DISABLED).memoryCachePolicy(CachePolicy.DISABLED).build()
    }
    if (failed) {
        Box(modifier.background(MaterialTheme.colorScheme.errorContainer)
            .clickable { failed = false; retries += 1 }, contentAlignment = Alignment.Center) {
            Text("Photo unavailable\nTap to retry", style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onErrorContainer)
        }
    } else {
        AsyncImage(model = request, imageLoader = loader, contentDescription = description,
            contentScale = ContentScale.Crop, modifier = modifier,
            onError = { failed = true; onFailure() })
    }
}

internal fun campgroundSummary(trip: Trip, stays: List<CampgroundStay>?): String? = when {
    stays == null -> trip.campgroundName?.let { "First campground: $it" }
    stays.isEmpty() -> null
    stays.size == 1 -> stays.single().campgroundName
    else -> "${stays.size} stays: ${stays.joinToString(" → ") { it.campgroundName }}"
}

@Composable
internal fun TripCard(trip: Trip, model: AdventuresViewModel? = null,
    stays: List<CampgroundStay>? = null, onClick: () -> Unit) {
    LaunchedEffect(model, trip.id, stays) { if (model != null && stays == null) model.loadSummaryStays(trip.id) }
    val relationship = if (trip.isOwnedBy(model?.ui?.value?.currentUserId.orEmpty())) "Owned" else "Attending"
    ElevatedCard(onClick = onClick, modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PrivatePhoto(trip.coverPhotoId?.let { "/adventures/trips/${trip.id}/photos/$it/thumbnail" },
                trip.title, Modifier.size(92.dp), onFailure = { model?.verifyTripAccess(trip.id) })
            Column(Modifier.weight(1f).padding(12.dp)) {
                Text(trip.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(relationship, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                trip.destination?.let { Text(it, maxLines = 1) }
                val campgroundText = campgroundSummary(trip, stays)
                if (campgroundText != null) Text(campgroundText)
                else if (trip.destination == null) Text("Destination open")
                Text(tripDateLabel(trip.arrivalDate, trip.departureDate), style = MaterialTheme.typography.bodySmall)
                Text(listOfNotNull(trip.state, trip.nights?.let { "$it nights" }).joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

internal fun tripDateLabel(arrival: String?, departure: String?): String {
    if (arrival == null || departure == null) return "Dates undecided"
    return "$arrival – $departure"
}

@Composable
private fun DashboardScreen(state: AdventuresUiState, model: AdventuresViewModel, onAdd: () -> Unit) {
    val data = state.dashboard
    val year = dashboardYear(state.selectedDashboardYear)
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ModuleIntro("Outdoors", "Your adventures", "Trips, nights and places") }
        item { Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { model.setDashboardYear(year - 1) }, enabled = year > 1) { Text("‹") }
            Text("$year camping", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = { model.setDashboardYear(null) }, enabled = state.selectedDashboardYear != null) { Text("Current") }
            TextButton(onClick = { model.setDashboardYear(year + 1) }, enabled = year < 9998) { Text("›") }
        } }
        if (data == null) {
            if (state.error == null) item { EmptyState("Your next adventure starts here", "Plan a camping trip to see your countdown and calendar.", onAdd) }
        } else {
            val focus = data.active.firstOrNull() ?: data.nextTrip
            item {
                if (focus == null) EmptyState("Where to next?", "Add a trip to begin planning.", onAdd)
                else {
                    val focusStays = state.summaryStays[focus.id]
                    LaunchedEffect(focus.id, focusStays) { if (focusStays == null) model.loadSummaryStays(focus.id) }
                    ElevatedCard(onClick = { model.showTrip(focus.id) }, modifier = Modifier.fillMaxWidth()) {
                        Column {
                            PrivatePhoto(focus.coverPhotoId?.let { "/adventures/trips/${focus.id}/photos/$it/thumbnail" },
                                focus.title, Modifier.fillMaxWidth().height(180.dp), onFailure = { model.verifyTripAccess(focus.id) })
                            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(if (focus.classification == "active") "YOUR ADVENTURE IS UNDERWAY" else "YOUR NEXT ADVENTURE",
                                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                Text(focus.title, style = MaterialTheme.typography.headlineMedium)
                                Text(if (focus.isOwnedBy(state.currentUserId)) "Owned" else "Attending",
                                    style = MaterialTheme.typography.labelMedium)
                                Text(if (focus.classification == "active") "Trip day ${focus.tripDay ?: 1}"
                                    else "${focus.daysUntilArrival ?: 0} DAYS TO GO", style = MaterialTheme.typography.displaySmall,
                                    fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                focus.destination?.let { Text(it) }
                                campgroundSummary(focus, focusStays)?.let { Text(it) }
                                Text(listOfNotNull(tripDateLabel(focus.arrivalDate, focus.departureDate),
                                    focus.nights?.let { "$it nights" }).joinToString(" · "))
                                Text("View trip →", color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
            item {
                val s = data.summary
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricStrip(listOf("Upcoming" to s.upcoming.toString(),
                        "Planned nights" to s.plannedNights.toString(),
                        "Places visited" to s.distinctVisitedCampgrounds.toString()))
                    Text("${s.totalPlanned} planned · ${s.completed} completed · ${s.completedNights} nights enjoyed",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (data.active.isNotEmpty()) { item { Text("In progress", style = MaterialTheme.typography.titleLarge) }; items(data.active, key = { "active${it.id}" }) { trip -> TripCard(trip, model, state.summaryStays[trip.id]) { model.showTrip(trip.id) } } }
            item { Text("Coming up", style = MaterialTheme.typography.titleLarge) }
            items(data.upcoming, key = { it.id }) { trip -> TripCard(trip, model, state.summaryStays[trip.id]) { model.showTrip(trip.id) } }
            item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { model.showSection(1) }) { Text("Calendar") }
                OutlinedButton(onClick = { model.setTripKind("historical"); model.showSection(2) }) { Text("History") }
                Button(onClick = onAdd) { Text("Add trip") }
            } }
        }
    }
}

@Composable
private fun CalendarScreen(state: AdventuresUiState, model: AdventuresViewModel, onAdd: (LocalDate?) -> Unit) {
    var selected by remember(state.month) { mutableStateOf<LocalDate?>(null) }
    LaunchedEffect(selected, state.calendar, state.month) { selected?.let(model::loadCalendarStays) }
    val days = monthGrid(state.month)
    val entries = state.calendar
    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { model.changeMonth(-1) }) { Text("‹") }
            Text(state.month.format(DateTimeFormatter.ofPattern("MMMM yyyy")), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = { model.today() }) { Text("Today") }
            TextButton(onClick = { model.changeMonth(1) }) { Text("›") }
        } }
        item {
            Column {
                Row { listOf("M", "T", "W", "T", "F", "S", "S").forEach { Text(it, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium) } }
                days.chunked(7).forEach { week ->
                    Row(Modifier.fillMaxWidth()) { (week + List(7 - week.size) { null }).forEach { date ->
                        val covering = if (date == null) emptyList() else entries.filter {
                            !date.isBefore(LocalDate.parse(it.arrivalDate)) && !date.isAfter(LocalDate.parse(it.departureDate))
                        }
                        Column(Modifier.weight(1f).height(64.dp).padding(1.dp)
                            .background(if (selected == date && date != null) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                RoundedCornerShape(6.dp))
                            .clickable(enabled = date != null) { selected = date }.padding(4.dp)) {
                            Text(date?.dayOfMonth?.toString() ?: "", style = MaterialTheme.typography.labelMedium)
                            covering.take(3).forEach { entry ->
                                Box(Modifier.fillMaxWidth().padding(vertical = 1.dp).height(5.dp)
                                    .background(calendarColor(entry.state), RoundedCornerShape(3.dp)))
                            }
                            if (covering.size > 3) Text("+${covering.size - 3}", style = MaterialTheme.typography.labelSmall)
                        }
                    } }
                }
            }
        }
        item { Text(selected?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)) ?: "Trips this month", style = MaterialTheme.typography.titleMedium) }
        val listed = if (selected == null) entries else entries.filter { !selected!!.isBefore(LocalDate.parse(it.arrivalDate)) && !selected!!.isAfter(LocalDate.parse(it.departureDate)) }
        if (listed.isEmpty()) item { EmptyState("No trips on this date", "Choose another date or plan an adventure.") { onAdd(selected) } }
        items(listed, key = { it.id }) { entry ->
            LaunchedEffect(entry.id, state.month, state.calendarTrips[entry.id]) { model.loadCalendarTrip(entry.id) }
            ElevatedCard(onClick = { model.showTrip(entry.id) }) { Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Text(entry.title, style = MaterialTheme.typography.titleMedium)
                state.calendarTrips[entry.id]?.let { trip ->
                    Text(if (trip.isOwnedBy(state.currentUserId)) "Owned" else "Attending",
                        style = MaterialTheme.typography.labelSmall)
                }
                Text("${entry.arrivalDate} – ${entry.departureDate} · ${entry.state}")
                val stays = state.calendarStays[entry.id]
                if (selected != null && stays != null) {
                    val day = selected.toString()
                    stays.windowed(2).mapNotNull { stayMoveLabel(it[0], it[1]) }
                        .filter { it.contains(day) }.forEach { Text(it, color = MaterialTheme.colorScheme.primary) }
                    val camping = stays.filter { stay -> stay.arrivalDate != null && stay.departureDate != null &&
                        day >= stay.arrivalDate && day <= stay.departureDate }
                    if (camping.isNotEmpty()) Text(camping.joinToString(" → ") { it.campgroundName })
                }
            } }
        }
        if (selected != null) item { TextButton(onClick = { onAdd(selected) }) { Text("Plan a trip for ${selected}") } }
    }
}

private fun calendarColor(state: String): Color = when (state) {
    "Completed" -> Color(0xFF5A795C); "Cancelled" -> Color.Gray; "In Progress" -> Color(0xFFE09C36)
    "Booked" -> Color(0xFF318088); else -> Color(0xFF7D72A6)
}

@Composable
private fun TripsScreen(state: AdventuresUiState, model: AdventuresViewModel, onAdd: () -> Unit, onTemplate: () -> Unit) {
    Column {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            tripKinds.forEachIndexed { index, kind -> FilterChip(selected = state.tripKind == kind,
                onClick = { model.setTripKind(kind) }, label = { Text(tripKindLabels[index]) }) }
        }
        LazyColumn(contentPadding = PaddingValues(16.dp)) {
            item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onAdd) { Text("Add trip") }
                OutlinedButton(onClick = onTemplate) { Text("Master checklist") }
            } }
            if (state.trips.isEmpty()) item { EmptyState("No ${state.tripKind} trips", "Your adventures will appear here.", onAdd) }
            items(state.trips, key = { it.id }) { trip -> TripCard(trip, model, state.summaryStays[trip.id]) { model.showTrip(trip.id) } }
            if (state.trips.size < state.tripsTotal) item { TextButton(onClick = model::moreTrips, enabled = !state.loadingMore) { Text("Load more") } }
        }
    }
}

@Composable
private fun CampgroundsScreen(state: AdventuresUiState, model: AdventuresViewModel, onAdd: () -> Unit, onOpen: (String) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(16.dp)) {
        item { Button(onClick = onAdd) { Text("Add campground") } }
        if (state.campgrounds.isEmpty()) item { EmptyState("Your favorite places", "Save campgrounds to reuse across trips.", onAdd) }
        items(state.campgrounds, key = { it.id }) { campground ->
            ElevatedCard(onClick = { onOpen(campground.id) }, Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text(campground.name, style = MaterialTheme.typography.titleMedium)
                    Text(listOfNotNull(campground.city, campground.stateProvince).joinToString(", "))
                }
            }
        }
        if (state.campgrounds.size < state.campgroundsTotal) item { TextButton(onClick = model::moreCampgrounds) { Text("Load more") } }
    }
}

@Composable
internal fun EmptyState(title: String, subtitle: String, onAction: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(26.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("△", style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium)
        Button(onClick = onAction) { Text("Get started") }
    }
}

@Composable
internal fun WebsiteLink(url: String?) {
    if (url.isNullOrBlank()) return
    val context = LocalContext.current
    TextButton(onClick = {
        val parsed = runCatching { Uri.parse(url) }.getOrNull()
        if (parsed?.scheme in listOf("http", "https") && parsed?.host != null) {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, parsed)) }
        }
    }) { Text("Open website ↗") }
}
