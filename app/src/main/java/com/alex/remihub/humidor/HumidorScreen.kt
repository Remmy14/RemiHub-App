package com.alex.remihub.humidor

import android.content.Intent
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.LocalDate
import java.time.LocalTime

private val tabs = listOf("Dashboard", "Lookup", "Collection", "Inventory", "History", "Experiences", "Humidors")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HumidorScreen(userId: String, onBack: () -> Unit, model: HumidorViewModel = viewModel()) {
    val state by model.state.collectAsState()
    LaunchedEffect(userId) { model.bind(userId) }
    DisposableEffect(userId) { onDispose { model.unbind(userId) } }
    var tab by remember(userId) { mutableIntStateOf(0) }
    var editingCigar by remember(userId) { mutableStateOf<Cigar?>(null) }
    var newCigar by remember(userId) { mutableStateOf<CigarInput?>(null) }
    var adding by remember(userId) { mutableStateOf<Cigar?>(null) }
    var smoking by remember(userId) { mutableStateOf<Placement?>(null) }
    var moving by remember(userId) { mutableStateOf<Pair<String, Placement>?>(null) }
    var locationEditor by remember(userId) { mutableStateOf<Location?>(null) }
    var createLocation by remember(userId) { mutableStateOf(false) }
    var showFilters by remember(userId) { mutableStateOf(false) }
    var abandonConfirm by remember(userId) { mutableStateOf(false) }
    var photoPickScope by remember(userId) { mutableStateOf<Pair<String, String>?>(null) }
    val snackbarHostState = remember(userId) { SnackbarHostState() }
    val context = LocalContext.current
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val scope = photoPickScope
        photoPickScope = null
        if (uri != null && scope != null && scope.first == userId && state.accountId == userId &&
            scope.second == state.selectedSmoke?.id &&
            !state.accessRevoked) model.uploadPhoto(context.contentResolver, uri)
    }
    BackHandler(state.accountId == userId && (state.selectedSmoke != null || state.selectedCigar != null)) {
        when { state.selectedSmoke != null -> model.closeSmoke(); else -> model.closeCigar() }
    }
    LaunchedEffect(state.confirmedSmoke?.id) {
        if (state.accountId == userId) state.confirmedSmoke?.let {
            model.inspectSmoke(it); model.clearConfirmedSmoke(); tab = 5
        }
    }
    LaunchedEffect(state.providerVariants, userId) {
        val variant = providerVariantForReview(state.providerVariants,
            model.state.value.providerVariants,
            newCigar != null || editingCigar != null || tab != 1)
        if (state.accountId == userId && model.state.value.accountId == userId && variant != null) {
            newCigar = variant.input()
            model.clearProvider()
        }
    }
    LaunchedEffect(state.accessRevoked) {
        if (state.accessRevoked) {
            editingCigar = null; newCigar = null; adding = null; smoking = null
            moving = null; locationEditor = null; createLocation = false
            showFilters = false; abandonConfirm = false; photoPickScope = null
        }
    }
    LaunchedEffect(state.notice) {
        state.notice?.let { snackbarHostState.showSnackbar(it); model.clearNotice() }
    }
    Scaffold(topBar = { TopAppBar(title = { Text("Humidor") },
        navigationIcon = { TextButton(onClick = onBack) { Text("‹ Back") } },
        actions = { TextButton(onClick = model::refresh) { Text("Refresh") } }) },
        snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state.accountId != userId) return@Column
            if (state.accessRevoked) {
                Text("Humidor access is unavailable for this account.", Modifier.padding(16.dp))
                TextButton(onClick = onBack) { Text("Back") }
                return@Column
            }
            if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.error?.let { ErrorLine(it, model::refresh) }
            if (state.pendingRestore) Text("Checking for a pending smoke…", Modifier.padding(8.dp))
            if (state.pendingReadFailed) ElevatedCard(Modifier.fillMaxWidth().padding(8.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text("A saved smoke could not be read. Resolve it before another submission.")
                    Row { TextButton(onClick = model::restorePending) { Text("Retry restore") }
                        TextButton(onClick = { abandonConfirm = true }) { Text("Start new smoke") } }
                }
            }
            if (state.pendingJson != null) {
                ElevatedCard(Modifier.fillMaxWidth().padding(8.dp)) {
                    Column(Modifier.padding(12.dp)) {
                        Text("Unconfirmed smoke", style = MaterialTheme.typography.titleMedium)
                        Text("Retry the same saved request. It will not decrement stock twice.")
                        Row {
                            Button(onClick = model::retrySmoke, enabled = !state.smokeBusy && !state.pendingReadFailed && !state.pendingRestore) { Text("Retry smoke") }
                            TextButton(onClick = { abandonConfirm = true }, enabled = !state.smokeBusy) { Text("Start new smoke") }
                        }
                    }
                }
            }
            if (state.selectedSmoke != null) {
                SmokeDetail(state, model, onClose = model::closeSmoke,
                    onPick = {
                        photoPickScope = userId to state.selectedSmoke!!.id
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    })
            } else if (state.selectedCigar != null && tab != 1) {
                CigarDetail(state, model, onClose = model::closeCigar,
                    onEdit = { editingCigar = it }, onAdd = { adding = it },
                    onExperiences = { id -> model.closeCigar(); model.filterSmokes(id); tab = 5 })
            } else {
                ScrollableTabRow(selectedTabIndex = tab, edgePadding = 0.dp) {
                    tabs.forEachIndexed { index, label -> Tab(selected = tab == index, onClick = { tab = index }, text = { Text(label) }) }
                }
                when (tab) {
                    0 -> DashboardTab(state, onLookup = { tab = 1 }, onInventory = { tab = 3 })
                    1 -> LookupTab(state, model, userId, onManual = {
                        model.clearProvider(); newCigar = CigarInput("", "")
                    }, onSaved = {
                        model.clearProvider(); model.inspectCigar(it.id); tab = 2
                    }, onAdd = {
                        model.clearProvider(); adding = it
                    })
                    2 -> CollectionTab(state, model, onSelect = model::inspectCigar)
                    3 -> InventoryTab(state, model, onFilter = { showFilters = true },
                        onAdd = { tab = 1 }, onSelect = model::inspectCigar,
                        onSmoke = { smoking = it }, onMove = { kind, placement -> moving = kind to placement })
                    4 -> HistoryTab(state, model)
                    5 -> ExperiencesTab(state, model)
                    6 -> LocationsTab(state, model, onCreate = { createLocation = true },
                        onEdit = { locationEditor = it })
                }
            }
        }
    }
    if (!state.accessRevoked && state.accountId == userId) {
    if (abandonConfirm) ConfirmDialog("Start a new smoke?",
        "The previous request may already have succeeded. Check Experiences before starting another smoke.",
        onDismiss = { abandonConfirm = false }) { model.abandonSmoke(); abandonConfirm = false }
    if (newCigar != null || editingCigar != null) CigarEditor(
        initial = editingCigar?.input() ?: newCigar ?: CigarInput("", ""),
        title = if (editingCigar != null) "Correct variant" else "Save variant",
        error = state.error,
        onDismiss = { newCigar = null; editingCigar = null },
        onSave = { input ->
            model.saveCigar(input, editingCigar?.id) { saved ->
                val wasNew = editingCigar == null
                newCigar = null; editingCigar = null; model.inspectCigar(saved.id); tab = 2
                if (wasNew) adding = saved
            }
        })
    if (state.providerVariants.size > 1) ProviderVariantChooser(state.providerVariants,
        onDismiss = model::clearProvider) { variant ->
        newCigar = variant.input(); model.clearProvider()
    }
    adding?.let { cigar -> AddDialog(cigar, state.locations, state.busy, state.error,
        onDismiss = { adding = null }, onSave = { input -> model.add(input) { adding = null; tab = 3 } }) }
    smoking?.let { placement -> SmokeDialog(placement, !canStartSmoke(state),
        onDismiss = { smoking = null }, onSave = { smokedAt, rating, tasting, flavors, other ->
            model.submitSmoke(placement.id, smokedAt, rating, tasting, flavors, other); smoking = null
        }) }
    moving?.let { (kind, placement) -> MovementDialog(kind, placement, state.locations,
        onDismiss = { moving = null }, onSave = { quantity, occurredAt, destination, notes ->
            when (kind) {
                "remove" -> model.remove(MovementInput(placement.id, quantity, occurredAt, notes))
                "transfer" -> model.transfer(TransferInput(placement.id, quantity, occurredAt, notes, destination!!))
                else -> model.adjust(AdjustInput(placement.id, quantity - placement.quantity, occurredAt, notes.orEmpty()))
            }
            moving = null
        }) }
    if (createLocation || locationEditor != null) LocationDialog(locationEditor, state.error,
        onDismiss = { createLocation = false; locationEditor = null },
        onSave = { input -> model.saveLocation(input, locationEditor?.id) {
            createLocation = false; locationEditor = null
        } })
    if (showFilters) key(state.inventoryFilters) {
        FilterDialog(state.inventoryFilters, state.locations, onDismiss = { showFilters = false }) {
            model.filterInventory(it); showFilters = false
        }
    }
    }
}

@Composable private fun ErrorLine(message: String, retry: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(8.dp)) {
        Text(message, Modifier.weight(1f), color = MaterialTheme.colorScheme.error)
        TextButton(onClick = retry) { Text("Retry") }
    }
}

@Composable private fun EmptyLine(message: String) { Text(message, Modifier.padding(20.dp)) }

@Composable private fun DashboardTab(state: HumidorState, onLookup: () -> Unit, onInventory: () -> Unit) {
    val data = state.dashboard
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onLookup) { Text("Find or add") }
                OutlinedButton(onClick = onInventory) { Text("Log a smoke") }
            }
        }
        if (data == null) item { EmptyLine("Dashboard unavailable. Retry to load it.") }
        else {
            item { Text("${data.total} cigars · ${data.resting_180_days} resting 180+ days", style = MaterialTheme.typography.titleLarge) }
            item { Text("${data.smoke_count} smokes · Average ${data.personal_rating?.toString() ?: "—"}/10") }
            item { Text("Humidors", style = MaterialTheme.typography.titleMedium) }
            items(data.locations) { Text("${it.name}${if (it.travel) " · travel" else ""}: ${it.total}") }
            item { Text("Recent activity", style = MaterialTheme.typography.titleMedium) }
            if (data.recent.isEmpty()) item { EmptyLine("No acquisitions or smokes yet.") }
            items(data.recent) { Text("${it.kind}: ${it.display_label} · ${friendlyTimestamp(it.occurred_at)}") }
            item { Text("Highest rated", style = MaterialTheme.typography.titleMedium) }
            items(data.highest_rated) { Text("${it.display_label} · ${it.rating}/10") }
        }
    }
}

@Composable private fun LookupTab(state: HumidorState, model: HumidorViewModel, userId: String,
    onManual: () -> Unit,
    onSaved: (Cigar) -> Unit, onAdd: (Cigar) -> Unit) {
    var query by remember(userId) { mutableStateOf("") }
    val context = LocalContext.current
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            OutlinedTextField(query, { query = it.take(100) }, label = { Text("Cigar name, brand, or vitola") },
                modifier = Modifier.fillMaxWidth(), singleLine = true)
            Row { Button(onClick = { model.search(query) }, enabled = query.trim().length in 2..100 && !state.searchBusy) { Text("Search") }
                TextButton(onClick = onManual) { Text("Manual entry") } }
        }
        if (state.searchBusy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if (state.search?.errors?.isNotEmpty() == true) item {
            Text("Some catalog sources could not respond. Available results and saved cigars are shown.",
                color = MaterialTheme.colorScheme.error)
        }
        if (state.search != null && state.savedHits.isEmpty() && state.search.matches.isEmpty())
            item { EmptyLine("No matches. You can add a cigar manually.") }
        if (state.savedHits.isNotEmpty()) item { Text("Saved variants", style = MaterialTheme.typography.titleMedium) }
        items(state.savedHits, key = { "saved-${it.id}" }) { cigar ->
            ElevatedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
                Text(cigar.display_label, style = MaterialTheme.typography.titleSmall)
                Text("${cigar.total} in collection")
                Row { TextButton(onClick = { onSaved(cigar) }) { Text("Details") }
                    TextButton(onClick = { onAdd(cigar) }) { Text("Add stock") } }
            } }
        }
        if (state.search != null && state.savedHits.size < state.savedTotal)
            item { TextButton(onClick = model::moreSavedHits) { Text("Load more saved variants") } }
        if (state.search?.matches?.isNotEmpty() == true) item { Text("Catalog matches", style = MaterialTheme.typography.titleMedium) }
        items(state.search?.matches.orEmpty()) { match ->
            ElevatedCard(Modifier.fillMaxWidth().clickable { model.provider(match) }) {
                Column(Modifier.padding(12.dp)) {
                    Text(match.label)
                    Text(if (match.provider == "cigar_shelf") "The Cigar Shelf · CC BY 4.0" else "Elite simulation")
                    TextButton(onClick = { model.provider(match) }) { Text("Choose variant") }
                }
            }
        }
        if (state.search?.more?.values?.any { it.more } == true) item { Text("The provider has more matches. Narrow the search to find a variant.") }
        item { Row {
            TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW,
                Uri.parse("https://www.thecigarshelf.com/"))) }) { Text("The Cigar Shelf") }
            TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW,
                Uri.parse("https://creativecommons.org/licenses/by/4.0/"))) }) { Text("CC BY 4.0") }
        } }
    }
}

@Composable private fun ProviderVariantChooser(variants: List<ProviderVariant>,
    onDismiss: () -> Unit, onVariant: (ProviderVariant) -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Choose exact variant") },
        text = { LazyColumn(Modifier.heightIn(max = 460.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(variants) { variant ->
                ElevatedCard(Modifier.fillMaxWidth().clickable { onVariant(variant) }) {
                    Column(Modifier.padding(12.dp)) {
                        Text(variant.display_label ?: "${variant.brand} ${variant.line.orEmpty()} ${variant.name}")
                        Text(variantDescription(variant))
                        if (variant.provider == "cigar_shelf") Text("The Cigar Shelf · CC BY 4.0")
                        TextButton(onClick = { onVariant(variant) }) { Text("Review this variant") }
                    }
                }
            }
        } }, confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable private fun CollectionTab(state: HumidorState, model: HumidorViewModel, onSelect: (String) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.catalog.isEmpty()) item { EmptyLine("No saved cigars. Use Lookup to save a variant.") }
        items(state.catalog, key = Cigar::id) { cigar ->
            ElevatedCard(Modifier.fillMaxWidth().clickable { onSelect(cigar.id) }) {
                Column(Modifier.padding(12.dp)) { Text(cigar.display_label); Text("${cigar.total} in stock") }
            }
        }
        if (canLoadMore(state.catalog.size, state.catalogTotal)) item { TextButton(onClick = model::moreCatalog) { Text("Load more") } }
    }
}

@Composable private fun InventoryTab(state: HumidorState, model: HumidorViewModel,
    onFilter: () -> Unit, onAdd: () -> Unit, onSelect: (String) -> Unit,
    onSmoke: (Placement) -> Unit, onMove: (String, Placement) -> Unit) {
    val groups = groupedInventory(state.inventory)
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Row { Button(onClick = onAdd) { Text("Add stock") }; TextButton(onClick = onFilter) { Text("Filters") } } }
        if (groups.isEmpty()) item { EmptyLine("No placements match these filters.") }
        groups.forEach { (cigarId, placements) ->
            item { TextButton(onClick = { onSelect(cigarId) }) { Text("${placements.first().display_label} · ${placements.first().variant_total}") } }
            items(placements, key = Placement::id) { place ->
                ElevatedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
                    Text("${place.quantity} in ${place.location_name} · batch ${place.original_count} original")
                    Text("Acquired ${friendlyDate(place.acquired_on)} · placed ${friendlyTimestamp(place.placed_at)}")
                    Text("${place.age_days} days old · ${place.rest_days} days resting")
                    Row { TextButton(onClick = { onSmoke(place) }) { Text("Smoke") }
                        TextButton(onClick = { onMove("transfer", place) }) { Text("Transfer") } }
                    Row { TextButton(onClick = { onMove("remove", place) }) { Text("Remove") }
                        TextButton(onClick = { onMove("adjust", place) }) { Text("Adjust") } }
                } }
            }
        }
        if (canLoadMore(state.inventory.size, state.inventoryTotal)) item { TextButton(onClick = model::moreInventory) { Text("Load more placements") } }
    }
}

@Composable private fun HistoryTab(state: HumidorState, model: HumidorViewModel) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.history.isEmpty()) item { EmptyLine("No stock history yet.") }
        items(state.history, key = StockEvent::id) { event ->
            ElevatedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
                Text("${event.kind} · ${event.quantity} · ${event.display_label}")
                Text("${friendlyTimestamp(event.occurred_at)} ${event.from_location.orEmpty()} ${event.to_location?.let { "→ $it" }.orEmpty()}")
                event.notes?.let { Text(it) }
            } }
        }
        if (canLoadMore(state.history.size, state.historyTotal)) item { TextButton(onClick = model::moreHistory) { Text("Older history") } }
    }
}

@Composable private fun ExperiencesTab(state: HumidorState, model: HumidorViewModel) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { TextButton(onClick = { model.filterSmokes(null) }) { Text("All experiences") } }
        if (state.smokes.isEmpty()) item { EmptyLine("No smokes recorded yet.") }
        items(state.smokes, key = Smoke::id) { smoke ->
            ElevatedCard(Modifier.fillMaxWidth().clickable { model.inspectSmoke(smoke) }) {
                Column(Modifier.padding(12.dp)) {
                    Text(smoke.display_label)
                    Text("${smoke.rating}/10 · ${smoke.age_days_at_smoking} days old when smoked · ${friendlyTimestamp(smoke.smoked_at)}")
                    smoke.tasting_notes?.let { Text(it, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                }
            }
        }
        if (canLoadMore(state.smokes.size, state.smokesTotal)) item { TextButton(onClick = model::moreSmokes) { Text("Older experiences") } }
    }
}

@Composable private fun LocationsTab(state: HumidorState, model: HumidorViewModel,
    onCreate: () -> Unit, onEdit: (Location) -> Unit) {
    var archive by remember { mutableStateOf<Location?>(null) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Button(onClick = onCreate) { Text("New humidor") } }
        if (state.locations.isEmpty()) item { EmptyLine("Add a humidor to store cigars.") }
        items(state.locations, key = Location::id) { location ->
            ElevatedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
                Text("${location.name}${if (location.travel) " · travel" else ""}")
                Text("${location.total} cigars")
                location.notes?.let { Text(it) }
                Row { TextButton(onClick = { onEdit(location) }) { Text("Edit") }
                    if (location.total == 0) TextButton(onClick = { archive = location }) { Text("Archive") } }
            } }
        }
    }
    archive?.let { target -> ConfirmDialog("Archive ${target.name}?", "History will remain available.",
        onDismiss = { archive = null }) { model.archiveLocation(target.id); archive = null } }
}

@Composable private fun CigarDetail(state: HumidorState, model: HumidorViewModel,
    onClose: () -> Unit, onEdit: (Cigar) -> Unit, onAdd: (Cigar) -> Unit,
    onExperiences: (String) -> Unit) {
    val cigar = state.selectedCigar ?: return
    val context = LocalContext.current
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { TextButton(onClick = onClose) { Text("‹ Collection") } }
        item { Text(cigar.display_label, style = MaterialTheme.typography.titleLarge) }
        item { Text("${cigar.total} in stock · ${cigar.strength.orEmpty()} · ${cigar.flavors.joinToString()}") }
        if (cigar.provider == "cigar_shelf") item { Row {
            TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW,
                Uri.parse(cigar.source_url ?: "https://www.thecigarshelf.com/"))) }) { Text("The Cigar Shelf") }
            TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW,
                Uri.parse("https://creativecommons.org/licenses/by/4.0/"))) }) { Text("CC BY 4.0") }
        } }
        item { Column {
            Row { Button(onClick = { onAdd(cigar) }) { Text("Add stock") }
                TextButton(onClick = { onEdit(cigar) }) { Text("Correct details") } }
            TextButton(onClick = { onExperiences(cigar.id) }) { Text("Experiences") }
        } }
        item { Text("Batches", style = MaterialTheme.typography.titleMedium) }
        if (state.batches.isEmpty()) item { EmptyLine("No acquisitions yet. Past experiences remain available.") }
        items(state.batches, key = Batch::id) { batch ->
            ElevatedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
                Text("${friendlyDate(batch.acquired_on)} · ${batch.remaining_count} remaining of ${batch.original_count}")
                batch.notes?.let { Text(it) }
                TextButton(onClick = { model.inspectBatch(batch.id) }) { Text("Placement history") }
                state.batchPlacements[batch.id]?.forEach { placement ->
                    Text("${placement.location_name} · ${placement.quantity} · ${friendlyTimestamp(placement.placed_at)}${if (placement.closed_at != null) " · depleted" else ""}")
                }
            } }
        }
    }
}

@Composable private fun SmokeDetail(state: HumidorState, model: HumidorViewModel,
    onClose: () -> Unit, onPick: () -> Unit) {
    val smoke = state.selectedSmoke ?: return
    var selected by remember(smoke.id) { mutableStateOf<String?>(null) }
    var deleting by remember(smoke.id) { mutableStateOf<String?>(null) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { TextButton(onClick = onClose) { Text("‹ Experiences") } }
        item { Text(smoke.display_label, style = MaterialTheme.typography.titleLarge) }
        item { Text("${smoke.rating}/10 · ${smoke.age_days_at_smoking} days old when smoked · ${friendlyTimestamp(smoke.smoked_at)}") }
        smoke.tasting_notes?.let { item { Text("Tasting: $it") } }
        if (smoke.flavors.isNotEmpty()) item { Text("Flavors: ${smoke.flavors.joinToString()}") }
        smoke.other_notes?.let { item { Text("Notes: $it") } }
        item { Row { Button(onClick = onPick, enabled = state.photos.size < 5) { Text("Add photo") }
            state.failedPhotoUri?.let { TextButton(onClick = model::retryUploadPhoto) { Text("Retry upload") } }
            TextButton(onClick = model::refreshPhotos) { Text("Refresh photos") } } }
        state.photoError?.let { message -> item {
            ErrorLine(message, if (state.failedPhotoDownloads.isNotEmpty()) model::retryPhotoDownload else model::refreshPhotos)
        } }
        if (state.photos.isEmpty()) item { EmptyLine("No photos yet.") }
        items(state.photos, key = Photo::id) { photo ->
            Column(Modifier.fillMaxWidth()) {
                val bytes = state.photoBytes["${photo.id}:false"]
                if (bytes == null) LaunchedEffect(photo.id) { model.loadPhoto(photo.id) }
                if (bytes != null) {
                    val bitmap = remember(bytes) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }
                    bitmap?.let { Image(it.asImageBitmap(), "Smoke photo", Modifier.fillMaxWidth().heightIn(max = 180.dp)) }
                } else if (state.failedPhotoDownloads.containsKey(photoRequestKey(photo.id, false))) {
                    TextButton(onClick = { model.loadPhoto(photo.id) }) { Text("Retry thumbnail") }
                } else Text("Loading photo…")
                Row { TextButton(onClick = { selected = photo.id; model.loadPhoto(photo.id, true) }) { Text("View original") }
                    TextButton(onClick = { deleting = photo.id }) { Text("Delete") } }
            }
        }
    }
    selected?.let { id -> AlertDialog(onDismissRequest = { selected = null }, title = { Text("Photo") },
        text = { val bytes = state.photoBytes["$id:true"]
            if (bytes == null) Column {
                Text(state.photoError ?: "Loading…")
                if (state.failedPhotoDownloads.containsKey(photoRequestKey(id, true)))
                    TextButton(onClick = { model.loadPhoto(id, true) }) { Text("Retry original") }
            } else {
                val bitmap = remember(bytes) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }
                bitmap?.let { Image(it.asImageBitmap(), "Original smoke photo", Modifier.fillMaxWidth()) }
            } }, confirmButton = { TextButton(onClick = { selected = null }) { Text("Close") } }) }
    deleting?.let { id -> ConfirmDialog("Delete photo?", "This removes the photo from this experience.",
        onDismiss = { deleting = null }) { model.deletePhoto(id); deleting = null } }
}

@Composable private fun ConfirmDialog(title: String, message: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(message) },
        confirmButton = { Button(onClick = onConfirm) { Text("Confirm") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable private fun Input(label: String, value: String, update: (String) -> Unit) {
    OutlinedTextField(value, update, label = { Text(label) }, modifier = Modifier.fillMaxWidth())
}

@Composable private fun DateChoice(label: String, date: LocalDate, onChange: (LocalDate) -> Unit) {
    val context = LocalContext.current
    TextButton(onClick = {
        DatePickerDialog(context, { _, year, month, day ->
            onChange(LocalDate.of(year, month + 1, day))
        }, date.year, date.monthValue - 1, date.dayOfMonth).show()
    }) { Text("$label: ${date.format(java.time.format.DateTimeFormatter.ofPattern("MMM d, yyyy"))}") }
}

@Composable private fun DateTimeChoice(label: String, date: LocalDate, time: LocalTime,
    onDate: (LocalDate) -> Unit, onTime: (LocalTime) -> Unit) {
    val context = LocalContext.current
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge)
        DateChoice("Date", date, onDate)
        TextButton(onClick = {
            TimePickerDialog(context, { _, hour, minute -> onTime(LocalTime.of(hour, minute)) },
                time.hour, time.minute, false).show()
        }) { Text("Time: ${time.format(java.time.format.DateTimeFormatter.ofPattern("h:mm a"))}") }
    }
}

@Composable private fun CigarEditor(initial: CigarInput, title: String, error: String?, onDismiss: () -> Unit,
    onSave: (CigarInput) -> Unit) {
    var brand by remember(initial) { mutableStateOf(initial.brand) }
    var name by remember(initial) { mutableStateOf(initial.name) }
    var line by remember(initial) { mutableStateOf(initial.line.orEmpty()) }
    var vitola by remember(initial) { mutableStateOf(initial.vitola.orEmpty()) }
    var length by remember(initial) { mutableStateOf(initial.length.orEmpty()) }
    var ring by remember(initial) { mutableStateOf(initial.ring?.toString().orEmpty()) }
    var wrapper by remember(initial) { mutableStateOf(initial.wrapper.orEmpty()) }
    var binder by remember(initial) { mutableStateOf(initial.binder.orEmpty()) }
    var filler by remember(initial) { mutableStateOf(initial.filler.orEmpty()) }
    var origin by remember(initial) { mutableStateOf(initial.origin.orEmpty()) }
    var strength by remember(initial) { mutableStateOf(initial.strength.orEmpty()) }
    var flavors by remember(initial) { mutableStateOf(initial.flavors.joinToString(", ")) }
    var sourceEdited by remember(initial) { mutableStateOf(initial.source_edited) }
    fun opt(value: String) = value.trim().ifBlank { null }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) },
        text = { Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Input("Brand *", brand) { brand = it }; Input("Name *", name) { name = it }
            Input("Line", line) { line = it }; Input("Vitola", vitola) { vitola = it }
            Input("Length", length) { length = it }; Input("Ring", ring) { ring = it }
            Input("Wrapper", wrapper) { wrapper = it }; Input("Binder", binder) { binder = it }
            Input("Filler", filler) { filler = it }; Input("Origin", origin) { origin = it }
            Input("Strength", strength) { strength = it }; Input("Flavors, comma separated", flavors) { flavors = it }
            if (initial.provider != null) Row { Checkbox(sourceEdited, { sourceEdited = it }); Text("I corrected source details") }
            if (initial.provider == "cigar_shelf") Text("Source: The Cigar Shelf · CC BY 4.0")
        } },
        confirmButton = { Button(onClick = { onSave(correctedSourceInput(initial, CigarInput(brand.trim(), name.trim(), opt(line), opt(vitola),
            opt(length), ring.toIntOrNull(), opt(wrapper), opt(binder), opt(filler), opt(origin), opt(strength),
            flavors.split(',').map(String::trim).filter(String::isNotBlank), initial.provider,
            initial.source_id, initial.source_url, sourceEdited))) },
            enabled = brand.isNotBlank() && name.isNotBlank() && (ring.isBlank() || ring.toIntOrNull()?.let { it in 1..100 } == true)) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable private fun AddDialog(cigar: Cigar, locations: List<Location>, busy: Boolean, error: String?,
    onDismiss: () -> Unit, onSave: (AddInput) -> Unit) {
    var location by remember { mutableStateOf(locations.firstOrNull()?.id) }
    var quantity by remember { mutableStateOf("1") }
    var acquired by remember { mutableStateOf(LocalDate.now()) }
    var placedDate by remember { mutableStateOf(LocalDate.now()) }
    var placedTime by remember { mutableStateOf(LocalTime.now().withSecond(0).withNano(0)) }
    var notes by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Add ${cigar.display_label}") },
        text = { Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Text("Humidor")
            locations.forEach { place -> Row { RadioButton(location == place.id, onClick = { location = place.id }); Text(place.name + if (place.travel) " · travel" else "") } }
            if (locations.isEmpty()) Text("Create a humidor first.")
            Input("Quantity", quantity) { quantity = it }
            DateChoice("Acquired", acquired) { acquired = it }
            DateTimeChoice("Placed", placedDate, placedTime,
                onDate = { placedDate = it }, onTime = { placedTime = it })
            Input("Notes", notes) { notes = it }
        } }, confirmButton = { Button(onClick = { onSave(AddInput(cigar.id, location!!,
            quantity.toInt(), acquired.toString(), localOffsetTimestamp(placedDate, placedTime),
            notes.ifBlank { null })) }, enabled = !busy && location != null &&
            (quantity.toIntOrNull()?.let { it in 1..100000 } == true)) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable private fun SmokeDialog(place: Placement, pending: Boolean, onDismiss: () -> Unit,
    onSave: (String, Double, String?, List<String>, String?) -> Unit) {
    var rating by remember { mutableStateOf("8.0") }
    var smokedDate by remember { mutableStateOf(LocalDate.now()) }
    var smokedTime by remember { mutableStateOf(LocalTime.now().withSecond(0).withNano(0)) }
    var tasting by remember { mutableStateOf("") }
    var flavors by remember { mutableStateOf("") }
    var other by remember { mutableStateOf("") }
    val value = rating.toDoubleOrNull()
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Log a smoke") }, text = {
        Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
            Text("${place.display_label} · ${place.age_days} days old")
            if (pending) Text("Resolve the previous pending smoke first.", color = MaterialTheme.colorScheme.error)
            DateTimeChoice("Smoked", smokedDate, smokedTime,
                onDate = { smokedDate = it }, onTime = { smokedTime = it })
            Input("Rating 0–10 (one decimal)", rating) { rating = it }
            Input("Tasting notes", tasting) { tasting = it }
            Input("Flavors, comma separated", flavors) { flavors = it }
            Input("Other notes", other) { other = it }
        }
    }, confirmButton = { Button(onClick = { onSave(localOffsetTimestamp(smokedDate, smokedTime),
        value!!, tasting.ifBlank { null },
        flavors.split(',').map(String::trim).filter(String::isNotBlank), other.ifBlank { null }) },
        enabled = !pending && value != null && value in 0.0..10.0 && value * 10 % 1 == 0.0) { Text("Save smoke") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable private fun MovementDialog(kind: String, place: Placement, locations: List<Location>,
    onDismiss: () -> Unit, onSave: (Int, String, String?, String?) -> Unit) {
    var quantity by remember { mutableStateOf(if (kind == "adjust") place.quantity.toString() else "1") }
    var occurredDate by remember { mutableStateOf(LocalDate.now()) }
    var occurredTime by remember { mutableStateOf(LocalTime.now().withSecond(0).withNano(0)) }
    var destination by remember { mutableStateOf<String?>(null) }
    var notes by remember { mutableStateOf("") }
    val amount = quantity.toIntOrNull()
    AlertDialog(onDismissRequest = onDismiss, title = { Text(kind.replaceFirstChar(Char::uppercase)) },
        text = { Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
            Text("${place.display_label} · ${place.quantity} in ${place.location_name}")
            Input(if (kind == "adjust") "New quantity" else "Quantity", quantity) { quantity = it }
            DateTimeChoice("Occurred", occurredDate, occurredTime,
                onDate = { occurredDate = it }, onTime = { occurredTime = it })
            if (kind == "transfer") locations.filter { it.id != place.location_id }.forEach { loc ->
                Row { RadioButton(destination == loc.id, onClick = { destination = loc.id }); Text(loc.name) }
            }
            Input(if (kind == "adjust") "Reason *" else "Notes", notes) { notes = it }
        } }, confirmButton = { Button(onClick = { onSave(amount!!,
            localOffsetTimestamp(occurredDate, occurredTime), destination, notes.ifBlank { null }) },
            enabled = amount != null && (if (kind == "adjust") amount >= 0 && amount != place.quantity && notes.isNotBlank()
                else amount in 1..place.quantity) && (kind != "transfer" || destination != null)) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable private fun LocationDialog(location: Location?, error: String?, onDismiss: () -> Unit, onSave: (LocationInput) -> Unit) {
    var name by remember(location) { mutableStateOf(location?.name.orEmpty()) }
    var travel by remember(location) { mutableStateOf(location?.travel ?: false) }
    var notes by remember(location) { mutableStateOf(location?.notes.orEmpty()) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (location == null) "New humidor" else "Edit humidor") },
        text = { Column { error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Input("Name", name) { name = it }; Row { Checkbox(travel, { travel = it }); Text("Travel humidor") }
            Input("Notes", notes) { notes = it } } },
        confirmButton = { Button(onClick = { onSave(LocationInput(name.trim(), travel, notes.ifBlank { null })) }, enabled = name.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable private fun FilterDialog(initial: InventoryFilters, locations: List<Location>,
    onDismiss: () -> Unit, onApply: (InventoryFilters) -> Unit) {
    var q by remember { mutableStateOf(initial.q) }
    var location by remember { mutableStateOf(initial.locationId) }
    var wrapper by remember { mutableStateOf(initial.wrapper) }
    var strength by remember { mutableStateOf(initial.strength) }
    var age by remember { mutableStateOf(initial.minAgeDays.toString()) }
    var rest by remember { mutableStateOf(initial.minRestDays.toString()) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Inventory filters") },
        text = { Column(Modifier.heightIn(max = 450.dp).verticalScroll(rememberScrollState())) {
            Input("Search", q) { q = it.take(100) }
            Text("Location")
            Row { RadioButton(location == null, onClick = { location = null }); Text("All") }
            locations.forEach { loc -> Row { RadioButton(location == loc.id, onClick = { location = loc.id }); Text(loc.name) } }
            Input("Wrapper", wrapper) { wrapper = it.take(100) }
            Input("Strength", strength) { strength = it.take(100) }
            Input("Minimum age, days", age) { age = it }
            Input("Minimum rest, days", rest) { rest = it }
        } }, confirmButton = { Button(onClick = { onApply(InventoryFilters(q, location, wrapper, strength,
            age.toInt(), rest.toInt())) }, enabled = age.toIntOrNull()?.let { it >= 0 } == true &&
            rest.toIntOrNull()?.let { it >= 0 } == true) { Text("Apply") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
