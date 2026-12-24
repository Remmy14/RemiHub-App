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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.roundToInt

private enum class HumidorDestination(val label: String, val symbol: String) {
    Home("Home", "H"), Collection("Collection", "◇"), Inventory("Inventory", "▤"),
    Journal("Journal", "✦"), Lookup("Lookup", "⌕"), History("History", "◷"),
    Locations("Humidors", "▣")
}
private val mainDestinations = listOf(HumidorDestination.Home, HumidorDestination.Collection,
    HumidorDestination.Inventory, HumidorDestination.Journal)
internal fun humidorCardColumns(width: Dp): Int = if (width >= 600.dp) 2 else 1
internal fun shouldPromptStockAfterSave(editingId: String?): Boolean = editingId == null

internal enum class HumidorEmptyAction { FindCigar, ClearFilters }
internal data class HumidorEmptyPrompt(val message: String, val label: String,
    val action: HumidorEmptyAction)

internal fun collectionEmptyPrompt(state: HumidorState): HumidorEmptyPrompt? =
    if (state.catalog.isEmpty() && !state.loading && state.error == null)
        HumidorEmptyPrompt("No saved blends yet.", "Find a cigar", HumidorEmptyAction.FindCigar)
    else null

internal fun inventoryEmptyPrompt(state: HumidorState): HumidorEmptyPrompt? {
    if (state.inventory.isNotEmpty() || state.loading || state.stockSyncing || state.error != null)
        return null
    return if (state.inventoryFilters != InventoryFilters())
        HumidorEmptyPrompt("No stock matches these filters.", "Clear filters",
            HumidorEmptyAction.ClearFilters)
    else HumidorEmptyPrompt("No stock yet. Find a blend to add.", "Find a cigar",
        HumidorEmptyAction.FindCigar)
}
internal fun visibleCatalogMatches(result: CatalogResult?): List<CatalogMatch> =
    result?.matches.orEmpty().filter { it.provider != "elite" || it.simulated }

internal fun lookupHasNoMatches(state: HumidorState): Boolean =
    state.search != null && state.savedHits.isEmpty() && visibleCatalogMatches(state.search).isEmpty()

private val ivory = Color(0xFFF7F4ED)
private val forest = Color(0xFF193B32)
private val green = Color(0xFF225B45)
private val brass = Color(0xFF987341)
private val brassInk = Color(0xFF795B33)
private val warmCard = Color(0xFFFFFDFA)
private val muted = Color(0xFF53675F)
private val line = Color(0xFFD8D8C9)

@Composable private fun HumidorSkin(content: @Composable () -> Unit) {
    val parent = MaterialTheme.typography
    val dark = isSystemInDarkTheme()
    val colors = if (dark) darkColorScheme(
        primary = Color(0xFFB7D6C3), onPrimary = Color(0xFF17372C),
        background = Color(0xFF151E19), onBackground = Color(0xFFE8E8DC),
        surface = Color(0xFF202B24), onSurface = Color(0xFFE8E8DC),
        surfaceVariant = Color(0xFF2D3C32), onSurfaceVariant = Color(0xFFC0CDBF),
        outline = Color(0xFFA99571), secondary = Color(0xFFD5BC8F))
    else lightColorScheme(primary = green, onPrimary = Color.White,
        background = ivory, onBackground = forest, surface = warmCard, onSurface = forest,
        surfaceVariant = Color(0xFFEEE9DC), onSurfaceVariant = muted,
        outline = brass, secondary = brassInk)
    MaterialTheme(colorScheme = colors, typography = parent.copy(
        headlineMedium = parent.headlineMedium.copy(fontFamily = FontFamily.Serif),
        titleLarge = parent.titleLarge.copy(fontFamily = FontFamily.Serif),
        titleMedium = parent.titleMedium.copy(fontFamily = FontFamily.Serif)), content = content)
}

@Composable private fun BandMark() {
    Box(Modifier.size(width = 28.dp, height = 32.dp).border(1.dp,
        MaterialTheme.colorScheme.secondary, RoundedCornerShape(10.dp))
        .semantics { contentDescription = "Humidor monogram" }, contentAlignment = Alignment.Center) {
        Text("H", style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.secondary)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun HumidorChrome(destination: HumidorDestination, inDetail: Boolean,
    accessRevoked: Boolean, backToPrevious: Boolean, onBack: () -> Unit,
    onRefresh: () -> Unit, onDestination: (HumidorDestination) -> Unit,
    snackbarHostState: SnackbarHostState, editor: Boolean = false,
    content: @Composable (Boolean) -> Unit) {
    BoxWithConstraints {
        val tablet = humidorCardColumns(maxWidth) == 2
        Scaffold(containerColor = MaterialTheme.colorScheme.background,
            topBar = { TopAppBar(
                title = { Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BandMark(); Text(if (editor) "Log a smoke" else if (inDetail) "Details" else if (destination == HumidorDestination.Home)
                        "Humidor" else destination.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                } },
                navigationIcon = { TextButton(onClick = onBack, modifier = Modifier.semantics {
                    contentDescription = if (backToPrevious) "Back to previous Humidor view" else "Back to RemiHub"
                }) { Text("‹ Back") } },
                actions = { if (!inDetail && !accessRevoked)
                    TextButton(onClick = onRefresh) { Text("Refresh") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)) },
            bottomBar = { if (!tablet && !inDetail && !accessRevoked)
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    mainDestinations.forEach { item -> NavigationBarItem(
                        selected = destination == item, onClick = { onDestination(item) },
                        icon = { Text(item.symbol) }, label = { Text(item.label, maxLines = 1) },
                        modifier = Modifier.semantics { contentDescription = "${item.label} destination" }) }
                } },
            snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
            Row(Modifier.fillMaxSize().padding(padding).imePadding()) {
                if (tablet && !inDetail && !accessRevoked)
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        mainDestinations.forEach { item -> NavigationRailItem(
                            selected = destination == item, onClick = { onDestination(item) },
                            icon = { Text(item.symbol) }, label = { Text(item.label) },
                            modifier = Modifier.semantics { contentDescription = "${item.label} destination" }) }
                    }
                content(tablet)
            }
        }
    }
}

@Composable private fun HumidorSurface(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.fillMaxWidth().widthIn(max = 1080.dp)) { content() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HumidorScreen(userId: String, onBack: () -> Unit, model: HumidorViewModel = viewModel()) {
    HumidorSkin {
        val state by model.state.collectAsState()
        LaunchedEffect(userId) { model.bind(userId) }
        DisposableEffect(userId) { onDispose { model.unbind(userId) } }
        val route = remember(userId) { mutableStateListOf(HumidorDestination.Home) }
        val destination = route.last()
        fun navigate(target: HumidorDestination) {
            if (route.last() == HumidorDestination.Lookup && target != HumidorDestination.Lookup)
                model.clearProvider()
            val existing = route.indexOfLast { it == target }
            if (existing >= 0) while (route.size > existing + 1) route.removeAt(route.lastIndex)
            else route.add(target)
        }
        val viewStates = rememberSaveableStateHolder()
        var detailRequest by remember(userId) { mutableStateOf<String?>(null) }
        fun openCigar(id: String) { detailRequest = id; model.inspectCigar(id) }
        var editingCigar by remember(userId) { mutableStateOf<Cigar?>(null) }
        var newCigar by remember(userId) { mutableStateOf<CigarInput?>(null) }
        var adding by remember(userId) { mutableStateOf<Cigar?>(null) }
        var smoking by remember(userId) { mutableStateOf<Placement?>(null) }
        var moving by remember(userId) { mutableStateOf<Pair<String, Placement>?>(null) }
        var locationEditor by remember(userId) { mutableStateOf<Location?>(null) }
        var createLocation by remember(userId) { mutableStateOf(false) }
        var showFilters by remember(userId) { mutableStateOf(false) }
        var abandonConfirm by remember(userId) { mutableStateOf(false) }
        var discardSmokeConfirm by remember(userId) { mutableStateOf(false) }
        var photoPickScope by remember(userId) { mutableStateOf<Pair<String, String>?>(null) }
        val snackbarHostState = remember(userId) { SnackbarHostState() }
        val context = LocalContext.current
        val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            val scope = photoPickScope
            photoPickScope = null
            if (uri != null && scope != null && scope.first == userId && state.accountId == userId &&
                scope.second == state.selectedSmoke?.id && !state.accessRevoked)
                model.uploadPhoto(context.contentResolver, uri)
        }
        val dialogOpen = editingCigar != null || newCigar != null || adding != null ||
            moving != null || locationEditor != null || createLocation || showFilters || abandonConfirm ||
            discardSmokeConfirm || state.providerVariants.size > 1
        fun closeTop() {
            when {
                smoking != null -> discardSmokeConfirm = true
                state.selectedSmoke != null -> model.closeSmoke()
                detailRequest != null -> { detailRequest = null; model.closeCigar() }
                route.size > 1 -> route.removeAt(route.lastIndex)
                else -> onBack()
            }
        }
        BackHandler(state.accountId == userId && !dialogOpen &&
            (smoking != null || state.selectedSmoke != null || detailRequest != null || route.size > 1)) { closeTop() }
        LaunchedEffect(state.confirmedSmoke?.id) {
            if (state.accountId == userId) state.confirmedSmoke?.let {
                smoking = null
                detailRequest = null; model.closeCigar(); navigate(HumidorDestination.Journal)
                model.inspectSmoke(it); model.clearConfirmedSmoke()
            }
        }
        LaunchedEffect(state.providerVariants, userId) {
            val variant = providerVariantForReview(state.providerVariants,
                model.state.value.providerVariants,
                newCigar != null || editingCigar != null || destination != HumidorDestination.Lookup)
            if (state.accountId == userId && model.state.value.accountId == userId && variant != null) {
                newCigar = variant.input(); model.clearProvider()
            }
        }
        LaunchedEffect(state.accessRevoked) {
            if (state.accessRevoked) {
                editingCigar = null; newCigar = null; adding = null; smoking = null
                moving = null; locationEditor = null; createLocation = false; detailRequest = null
                showFilters = false; abandonConfirm = false; photoPickScope = null
            }
        }
        LaunchedEffect(state.notice) {
            state.notice?.let { snackbarHostState.showSnackbar(it); model.clearNotice() }
        }
        val inDetail = smoking != null || state.selectedSmoke != null || detailRequest != null
        HumidorChrome(destination, inDetail, state.accessRevoked, inDetail || route.size > 1,
            ::closeTop, model::refresh, { navigate(it) }, snackbarHostState, editor = smoking != null) { tablet ->
                Column(Modifier.fillMaxSize()) {
                        if (state.accountId != userId) return@Column
                        if (state.accessRevoked) {
                            EmptyMessage("Humidor access is unavailable for this account.", "Back", onBack)
                            return@Column
                        }
                        if (state.loading || state.stockSyncing) LinearProgressIndicator(Modifier.fillMaxWidth())
                        state.error?.let { ErrorLine(it, model::refresh) }
                        if (state.pendingRestore) Text("Checking for a pending smoke…", Modifier.padding(12.dp))
                        if (state.pendingReadFailed) PendingCard("A saved smoke could not be read.",
                            "Retry restore", model::restorePending) { abandonConfirm = true }
                        if (state.pendingJson != null) PendingCard(
                            "Unconfirmed smoke · retrying keeps the same request and stock decrement.",
                            "Retry smoke", model::retrySmoke) { abandonConfirm = true }
                        HumidorSurface {
                                when {
                                    smoking != null -> key(userId, smoking!!.id) {
                                        val place = smoking!!
                                        SmokeEditor(place, !canStartSmoke(state),
                                            onSave = { smokedAt, ratings, tasting, flavors, other ->
                                                model.submitSmoke(place.id, smokedAt, ratings,
                                                    tasting, flavors, other)
                                            })
                                    }
                                    !inDetail && state.stockSyncing -> Box(Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center) { Text("Updating collection totals…") }
                                    !inDetail && state.stockUnavailable -> EmptyMessage(
                                        "Current stock totals are unavailable. Refresh to see the latest collection.",
                                        "Refresh", model::refresh)
                                    state.selectedSmoke != null -> SmokeDetail(state, model, onClose = ::closeTop,
                                        onPick = {
                                            photoPickScope = userId to state.selectedSmoke!!.id
                                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        })
                                    detailRequest != null -> {
                                        if (state.selectedCigar == null) {
                                            if (state.error != null) EmptyMessage("Blend details could not be loaded.",
                                                "Retry details") { model.inspectCigar(detailRequest!!) }
                                            else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                CircularProgressIndicator()
                                            }
                                        } else CigarDetail(state, model, onClose = ::closeTop,
                                            onEdit = { editingCigar = it }, onAdd = { adding = it },
                                            onExperiences = { id -> detailRequest = null; model.closeCigar()
                                                model.filterSmokes(id); navigate(HumidorDestination.Journal) })
                                    }
                                    else -> viewStates.SaveableStateProvider("$userId-${destination.name}") {
                                        when (destination) {
                                        HumidorDestination.Home -> DashboardView(state,
                                            onRetry = model::refresh,
                                            onLookup = { navigate(HumidorDestination.Lookup) },
                                            onInventory = { filter -> model.filterInventory(filter); navigate(HumidorDestination.Inventory) },
                                            onJournal = { navigate(HumidorDestination.Journal) },
                                            onHistory = { navigate(HumidorDestination.History) },
                                            onLocations = { navigate(HumidorDestination.Locations) },
                                            onCigar = ::openCigar)
                                        HumidorDestination.Lookup -> LookupView(state, model, userId,
                                            onManual = { model.clearProvider(); newCigar = CigarInput("", "") },
                                            onSaved = { model.clearProvider(); openCigar(it.id) },
                                            onAdd = { model.clearProvider(); adding = it })
                                        HumidorDestination.Collection -> CollectionView(state,
                                            onMore = model::moreCatalog,
                                            onLookup = { navigate(HumidorDestination.Lookup) }, onSelect = ::openCigar,
                                            tablet = tablet)
                                        HumidorDestination.Inventory -> InventoryView(state, tablet,
                                            onMore = model::moreInventory,
                                            onFilter = { showFilters = true },
                                            onClear = { model.filterInventory(InventoryFilters()) },
                                            onLookup = { navigate(HumidorDestination.Lookup) },
                                            onLocations = { navigate(HumidorDestination.Locations) },
                                            onSelect = ::openCigar, onSmoke = { smoking = it },
                                            onMove = { kind, place -> moving = kind to place })
                                        HumidorDestination.Journal -> JournalView(state,
                                            onAll = { model.filterSmokes(null) }, onInspect = model::inspectSmoke,
                                            onMore = model::moreSmokes,
                                            onInventory = { navigate(HumidorDestination.Inventory) },
                                            onHistory = { navigate(HumidorDestination.History) })
                                        HumidorDestination.History -> HistoryView(state, model::moreHistory)
                                        HumidorDestination.Locations -> LocationsView(state, model,
                                            onCreate = { createLocation = true }, onEdit = { locationEditor = it })
                                        }
                                    }
                                }
                        }
                    }
        }
        if (!state.accessRevoked && state.accountId == userId) {
            if (abandonConfirm) ConfirmDialog("Start a new smoke?",
                "The previous request may already have succeeded. Check Journal before starting another smoke.",
                onDismiss = { abandonConfirm = false }) { model.abandonSmoke(); abandonConfirm = false }
            if (discardSmokeConfirm) ConfirmDialog("Leave Log a smoke?",
                if (state.pendingJson != null || state.smokeBusy)
                    "Your request is still pending. Retry will use the same request and remove only one cigar."
                else "Your ratings and notes have not been saved.",
                onDismiss = { discardSmokeConfirm = false }) {
                smoking = null; discardSmokeConfirm = false
            }
            if (newCigar != null || editingCigar != null) CigarEditor(
                initial = editingCigar?.input() ?: newCigar ?: CigarInput("", ""),
                title = if (editingCigar != null) "Correct details" else "Save variant",
                error = state.error, onDismiss = { newCigar = null; editingCigar = null },
                onSave = { input -> model.saveCigar(input, editingCigar?.id) { saved ->
                    val wasNew = shouldPromptStockAfterSave(editingCigar?.id)
                    newCigar = null; editingCigar = null; openCigar(saved.id)
                    if (wasNew) adding = saved
                } })
            if (state.providerVariants.size > 1) ProviderVariantChooser(state.providerVariants,
                onDismiss = model::clearProvider) { variant ->
                newCigar = variant.input(); model.clearProvider()
            }
            adding?.let { cigar -> AddDialog(cigar, state.locations, state.busy || state.stockSyncing,
                state.error, onDismiss = { adding = null }, onManageLocations = {
                    adding = null; detailRequest = null; model.closeCigar(); navigate(HumidorDestination.Locations)
                }, onSave = { input -> model.add(input) {
                    adding = null; detailRequest = null; model.closeCigar(); navigate(HumidorDestination.Inventory)
                } }) }
            moving?.let { (kind, place) -> MovementDialog(kind, place, state.locations,
                state.busy || state.stockSyncing, state.error,
                onDismiss = { moving = null }, onSave = { quantity, occurredAt, destinationId, notes ->
                    when (kind) {
                        "remove" -> model.remove(MovementInput(place.id, quantity, occurredAt, notes)) { moving = null }
                        "transfer" -> model.transfer(TransferInput(place.id, quantity, occurredAt, notes, destinationId!!)) { moving = null }
                        else -> model.adjust(AdjustInput(place.id, quantity - place.quantity, occurredAt, notes.orEmpty())) { moving = null }
                    }
                }) }
            if (createLocation || locationEditor != null) LocationDialog(locationEditor, state.error,
                onDismiss = { createLocation = false; locationEditor = null },
                onSave = { input -> model.saveLocation(input, locationEditor?.id) {
                    createLocation = false; locationEditor = null
                } })
            if (showFilters) key(state.inventoryFilters) {
                FilterDialog(state.inventoryFilters, state.locations,
                    onDismiss = { showFilters = false }) {
                    model.filterInventory(it)
                    showFilters = false
                }
            }
        }
    }
}

@Composable private fun ErrorLine(message: String, retry: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(message, Modifier.weight(1f), color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = retry) { Text("Retry") }
    }
}

@Composable private fun EmptyMessage(message: String, action: String, onAction: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(message, style = MaterialTheme.typography.titleMedium)
        Button(onClick = onAction) { Text(action) }
    }
}

@Composable private fun EmptyLine(message: String) {
    Text(message, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable private fun PendingCard(message: String, action: String,
    onAction: () -> Unit, onNew: () -> Unit) {
    ElevatedCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Column(Modifier.padding(12.dp)) {
            Text(message, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onAction) { Text(action) }
                TextButton(onClick = onNew) { Text("Start new smoke") }
            }
        }
    }
}

@Composable private fun SectionTitle(title: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween) {
        Text(title, style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f, fill = false))
        if (action != null) TextButton(onClick = onAction) { Text(action) }
    }
}

@Composable private fun CardSurface(modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit) {
    OutlinedCard(modifier, shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp,
            if (isSystemInDarkTheme()) MaterialTheme.colorScheme.outline else line), content = content)
}

@Composable private fun Identity(brand: String?, title: String, shape: String?, count: Int? = null,
    titleMaxLines: Int = 2) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top) {
        BandMark()
        Column(Modifier.weight(1f)) {
            if (!brand.isNullOrBlank()) Text(brand.uppercase(), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary)
            Text(title, style = MaterialTheme.typography.titleLarge, maxLines = titleMaxLines,
                overflow = TextOverflow.Ellipsis)
            if (!shape.isNullOrBlank()) Text(shape, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (count != null) Surface(shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant) {
            Text("$count in stock", Modifier.padding(horizontal = 9.dp, vertical = 7.dp)
                .semantics { contentDescription = "$count cigars in stock" },
                style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable private fun MetricCard(label: String, value: String, hint: String, onClick: () -> Unit,
    modifier: Modifier = Modifier) {
    CardSurface(modifier.clickable(onClick = onClick).semantics { contentDescription = "$label: $value. $hint" }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.headlineMedium)
            Text(hint, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable private fun DashboardView(state: HumidorState, onRetry: () -> Unit, onLookup: () -> Unit,
    onInventory: (InventoryFilters) -> Unit, onJournal: () -> Unit, onHistory: () -> Unit,
    onLocations: () -> Unit, onCigar: (String) -> Unit) {
    val data = state.dashboard
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Your collection", style = MaterialTheme.typography.headlineMedium)
                Text("A quiet place for stock and tasting notes.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onLookup) { Text("Find or add") }
                    OutlinedButton(onClick = { onInventory(InventoryFilters()) }) { Text("Log a smoke") }
                }
            }
        }
        if (data == null && state.loading) item {
            Text("Loading your overview…", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        else if (data == null) item { EmptyMessage("Your overview is unavailable.", "Retry", onRetry) }
        else {
            item {
                BoxWithConstraints { if (maxWidth >= 640.dp) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard("In stock", data.total.toString(), "Open Inventory", { onInventory(InventoryFilters()) }, Modifier.weight(1f))
                    MetricCard("Resting 180+ days", data.resting_180_days.toString(), "View aged stock",
                        { onInventory(InventoryFilters(minRestDays = 180)) }, Modifier.weight(1f))
                    MetricCard("Tastings", data.smoke_count.toString(), "Open Journal", onJournal, Modifier.weight(1f))
                } else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard("In stock", data.total.toString(), "Open Inventory", { onInventory(InventoryFilters()) }, Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricCard("Resting 180+ days", data.resting_180_days.toString(), "View aged stock",
                            { onInventory(InventoryFilters(minRestDays = 180)) }, Modifier.weight(1f))
                        MetricCard("Tastings", data.smoke_count.toString(), "Open Journal", onJournal, Modifier.weight(1f))
                    }
                } }
            }
            item { SectionTitle("Humidors", "Manage", onLocations) }
            if (data.locations.isEmpty()) item { EmptyMessage("No humidor yet. Add one to store cigars.", "Manage humidors", onLocations) }
            items(data.locations, key = Location::id) { location ->
                CardSurface(Modifier.fillMaxWidth().clickable {
                    onInventory(InventoryFilters(locationId = location.id))
                }) { Row(Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(location.name + if (location.travel) " · travel" else "",
                        modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Text("${location.total}", style = MaterialTheme.typography.titleMedium)
                } }
            }
            item { SectionTitle("Recent activity", "History", onHistory) }
            if (data.recent.isEmpty()) item { Text("Acquisitions and smokes will appear here.",
                color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(data.recent) { event -> CardSurface(Modifier.fillMaxWidth().clickable(onClick = onHistory)) {
                Column(Modifier.padding(14.dp)) {
                    Text("${event.kind.replaceFirstChar(Char::uppercase)} · ${event.display_label}",
                        style = MaterialTheme.typography.bodyMedium)
                    Text(friendlyTimestamp(event.occurred_at), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } }
            item { SectionTitle("Highest rated", "Journal", onJournal) }
            item { Text("Personal average ${data.personal_rating?.let { "${scoreText(it)}/100" } ?: "—"}",
                color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (data.highest_rated.isEmpty()) item { Text("Your ratings will appear after a tasting.",
                color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(data.highest_rated, key = RatedCigar::id) { cigar -> CardSurface(
                Modifier.fillMaxWidth().clickable { onCigar(cigar.id) }) {
                Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(cigar.display_label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Text("${scoreText(cigar.score)}/100", color = MaterialTheme.colorScheme.secondary)
                }
            } }
        }
    }
}

@Composable private fun LookupView(state: HumidorState, model: HumidorViewModel, userId: String,
    onManual: () -> Unit, onSaved: (Cigar) -> Unit, onAdd: (Cigar) -> Unit) {
    var query by rememberSaveable(userId) { mutableStateOf("") }
    val context = LocalContext.current
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { SectionTitle("Find a cigar") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(query, { query = it.take(100) }, label = { Text("Brand, line or name") },
                    supportingText = { Text("Choose vitola and size from results.") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { model.search(query) }, enabled = query.trim().length in 2..100 && !state.searchBusy) { Text("Search") }
                    TextButton(onClick = onManual) { Text("Manual entry") }
                }
            }
        }
        if (state.searchBusy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if (state.search?.errors?.isNotEmpty() == true) item {
            Text("Some catalog sources are unavailable. Saved cigars remain available.",
                color = MaterialTheme.colorScheme.error)
        }
        val visibleMatches = visibleCatalogMatches(state.search)
        if (lookupHasNoMatches(state)) item {
            EmptyMessage("No matches for “${state.searchQuery}”.", "Clear search") {
                query = ""; model.search("")
            }
        }
        if (state.savedHits.isNotEmpty()) item { SectionTitle("Saved variants") }
        items(state.savedHits, key = { "saved-${it.id}" }) { cigar ->
            CardSurface(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp)) {
                Identity(cigar.brand, listOfNotNull(cigar.line, cigar.name).joinToString(" "),
                    cigarShape(cigar), if (state.stockSyncing) null else cigar.total)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onSaved(cigar) }) { Text("View details") }
                    TextButton(onClick = { onAdd(cigar) }) { Text("Add stock") }
                }
            } }
        }
        if (canLoadMore(state.savedHits.size, state.savedTotal)) item {
            TextButton(onClick = model::moreSavedHits) { Text("Load more saved variants") }
        }
        if (visibleMatches.isNotEmpty()) item { SectionTitle("Catalog matches") }
        items(visibleMatches, key = { "${it.provider}-${it.source_id}" }) { match ->
            CardSurface(Modifier.fillMaxWidth().clickable { model.provider(match) }) {
                Column(Modifier.padding(14.dp)) {
                    Text(match.label, style = MaterialTheme.typography.titleMedium)
                    Text(if (match.provider == "cigar_shelf") "The Cigar Shelf · CC BY 4.0${if (match.simulated) " · QA simulation" else ""}"
                        else "Elite Cigar Library · QA simulation", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { model.provider(match) }) { Text("Review variant") }
                }
            }
        }
        if (state.search?.more?.values?.any { it.more } == true) item {
            Text("More provider matches exist. Narrow your search to find the exact variant.",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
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
        text = { LazyColumn(Modifier.heightIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(variants) { variant -> CardSurface(Modifier.fillMaxWidth().clickable { onVariant(variant) }) {
                Column(Modifier.padding(12.dp)) {
                    Text(variant.display_label ?: "${variant.brand} ${variant.line.orEmpty()} ${variant.name}",
                        style = MaterialTheme.typography.titleMedium)
                    Text(variantDescription(variant))
                    if (variant.provider == "cigar_shelf") Text("The Cigar Shelf · CC BY 4.0")
                    TextButton(onClick = { onVariant(variant) }) { Text("Review this variant") }
                }
            } }
        } }, confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

internal fun cigarShape(cigar: Cigar): String = listOfNotNull(cigar.vitola?.takeIf(String::isNotBlank),
    cigar.length?.takeIf(String::isNotBlank), cigar.ring?.let { "$it ring" }).joinToString(" · ")

internal data class InventoryIdentity(val brand: String?, val title: String,
    val secondary: String, val titleMaxLines: Int)

internal fun inventoryIdentity(placements: List<Placement>, cigar: Cigar?): InventoryIdentity {
    val locations = placements.map(Placement::location_name).distinct().joinToString(" · ")
    return if (cigar == null) InventoryIdentity(null, placements.first().display_label,
        locations, Int.MAX_VALUE)
    else InventoryIdentity(cigar.brand, listOfNotNull(cigar.line, cigar.name).joinToString(" "),
        listOf(cigarShape(cigar), locations).filter(String::isNotBlank).joinToString(" · "), 2)
}

@Composable private fun CollectionView(state: HumidorState, onMore: () -> Unit,
    onLookup: () -> Unit, onSelect: (String) -> Unit, tablet: Boolean) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { SectionTitle("Saved blends", "Find or add", onLookup) }
        collectionEmptyPrompt(state)?.let { prompt -> item {
            EmptyMessage(prompt.message, prompt.label, onLookup)
        } }
        val rows = if (tablet) state.catalog.chunked(2) else state.catalog.map(::listOf)
        items(rows) { row -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            row.forEach { cigar -> CardSurface(Modifier.weight(1f).clickable { onSelect(cigar.id) }) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Identity(cigar.brand, listOfNotNull(cigar.line, cigar.name).joinToString(" "),
                        cigarShape(cigar), if (state.stockSyncing) null else cigar.total)
                    Text("View details", color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelMedium)
                }
            } }
            if (row.size == 1 && tablet) Spacer(Modifier.weight(1f))
        } }
        if (canLoadMore(state.catalog.size, state.catalogTotal)) item {
            TextButton(onClick = onMore) { Text("Load more blends") }
        }
    }
}

@Composable private fun InventoryGroupCard(placements: List<Placement>, cigar: Cigar?,
    onSelect: (String) -> Unit, onSmoke: (Placement) -> Unit,
    onMove: (String, Placement) -> Unit, syncing: Boolean, actionsDisabled: Boolean,
    modifier: Modifier = Modifier) {
    val first = placements.first()
    val identity = inventoryIdentity(placements, cigar)
    var expanded by remember(first.cigar_id) { mutableStateOf(false) }
    CardSurface(modifier) { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Identity(identity.brand, identity.title, identity.secondary,
            if (syncing) null else first.variant_total, identity.titleMaxLines)
        if (placements.size == 1) {
            Text("${first.quantity} from batch of ${first.original_count} · ${first.age_days} days old · ${first.rest_days} days resting",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onSmoke(first) }, enabled = !actionsDisabled) { Text("Log smoke") }
                TextButton(onClick = { expanded = !expanded }, enabled = !actionsDisabled) { Text("Stock actions") }
            }
        } else {
            Text("${placements.size} stock placements · choose a source batch to log or move stock",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = { expanded = !expanded }, enabled = !actionsDisabled) {
                Text(if (expanded) "Hide placements" else "Choose stock")
            }
        }
        if (expanded) placements.forEach { place ->
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("${place.quantity} in ${place.location_name} · batch ${place.original_count} original",
                    style = MaterialTheme.typography.bodyMedium)
                Text("Acquired ${friendlyDate(place.acquired_on)} · placed ${friendlyTimestamp(place.placed_at)}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${place.age_days} days old · ${place.rest_days} days resting",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (placements.size > 1) TextButton(onClick = { onSmoke(place) }, enabled = !actionsDisabled) { Text("Log smoke") }
                    var menu by remember(place.id) { mutableStateOf(false) }
                    Box {
                        TextButton(onClick = { menu = true }, enabled = !actionsDisabled) { Text("Manage stock") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            listOf("transfer" to "Transfer", "remove" to "Remove", "adjust" to "Adjust count").forEach { (kind, label) ->
                                DropdownMenuItem(text = { Text(label) }, onClick = { menu = false; onMove(kind, place) })
                            }
                        }
                    }
                }
            }
        }
        TextButton(onClick = { onSelect(first.cigar_id) }) { Text("Full blend details and batches") }
    } }
}

@Composable private fun InventoryView(state: HumidorState, tablet: Boolean, onMore: () -> Unit,
    onFilter: () -> Unit, onClear: () -> Unit, onLookup: () -> Unit, onLocations: () -> Unit,
    onSelect: (String) -> Unit, onSmoke: (Placement) -> Unit,
    onMove: (String, Placement) -> Unit) {
    val groups = groupedInventory(state.inventory).values.toList()
    val filtered = state.inventoryFilters != InventoryFilters()
    val actionsDisabled = state.stockSyncing || state.busy || state.pendingRestore ||
        state.pendingReadFailed || state.pendingJson != null || state.smokeBusy
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { SectionTitle("In stock", "Manage humidors", onLocations) }
        item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onLookup) { Text("Add stock") }
            OutlinedButton(onClick = onFilter) { Text("Filters") }
            if (filtered) TextButton(onClick = onClear) { Text("Clear") }
        } }
        if (filtered) item { Text("Filtered stock · ${state.inventoryFilters.q.ifBlank { "selected criteria" }}",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        inventoryEmptyPrompt(state)?.let { prompt -> item {
            EmptyMessage(prompt.message, prompt.label,
                if (prompt.action == HumidorEmptyAction.ClearFilters) onClear else onLookup)
        } }
        val rows = if (tablet) groups.chunked(2) else groups.map(::listOf)
        items(rows) { row -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top) {
            row.forEach { places -> InventoryGroupCard(places,
                state.catalog.firstOrNull { it.id == places.first().cigar_id }, onSelect, onSmoke, onMove,
                state.stockSyncing, actionsDisabled, Modifier.weight(1f)) }
            if (row.size == 1 && tablet) Spacer(Modifier.weight(1f))
        } }
        if (canLoadMore(state.inventory.size, state.inventoryTotal)) item {
            TextButton(onClick = onMore) { Text("Load more stock") }
        }
    }
}

@Composable private fun HistoryView(state: HumidorState, onMore: () -> Unit) {
    val groups = state.history.groupBy { friendlyTimestamp(it.occurred_at).substringBefore(" · ") }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { SectionTitle("Stock history") }
        if (state.history.isEmpty() && !state.loading && state.error == null) item {
            Text("Acquisitions and stock changes will appear here.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        groups.forEach { (day, events) ->
            item { Text(day, style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.secondary) }
            items(events, key = StockEvent::id) { event -> CardSurface(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("${event.kind.replaceFirstChar(Char::uppercase)} · ${event.quantity} · ${event.display_label}",
                        style = MaterialTheme.typography.bodyMedium)
                    Text(listOfNotNull(event.from_location, event.to_location?.let { "→ $it" })
                        .joinToString(" ").ifBlank { "Stock event" } + " · " +
                        friendlyTimestamp(event.occurred_at).substringAfter(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    event.notes?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            } }
        }
        if (canLoadMore(state.history.size, state.historyTotal)) item {
            TextButton(onClick = onMore) { Text("Older history") }
        }
    }
}

@Composable private fun JournalView(state: HumidorState, onAll: () -> Unit,
    onInspect: (Smoke) -> Unit, onMore: () -> Unit,
    onInventory: () -> Unit, onHistory: () -> Unit) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { SectionTitle("Tasting journal", "Stock history", onHistory) }
        item { TextButton(onClick = onAll) { Text("All tastings") } }
        if (state.smokes.isEmpty() && !state.loading && state.error == null) item {
            EmptyMessage("No tastings yet. Choose stock to log your first smoke.", "Log a smoke", onInventory)
        }
        items(state.smokes, key = Smoke::id) { smoke -> CardSurface(
            Modifier.fillMaxWidth().clickable { onInspect(smoke) }) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(smoke.tasting_notes?.takeIf(String::isNotBlank) ?: "Tasting notes not added",
                    style = MaterialTheme.typography.titleMedium, maxLines = 3,
                    overflow = TextOverflow.Ellipsis)
                Text("${scoreText(smoke.score)}/100 · ${smoke.display_label}", style = MaterialTheme.typography.bodyMedium)
                Text("${friendlyTimestamp(smoke.smoked_at)} · ${smoke.age_days_at_smoking} days old",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } }
        if (canLoadMore(state.smokes.size, state.smokesTotal)) item {
            TextButton(onClick = onMore) { Text("Older tastings") }
        }
    }
}

@Composable private fun LocationsView(state: HumidorState, model: HumidorViewModel,
    onCreate: () -> Unit, onEdit: (Location) -> Unit) {
    var archive by remember { mutableStateOf<Location?>(null) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { SectionTitle("Manage humidors", "New humidor", onCreate) }
        if (state.locations.isEmpty() && !state.loading && state.error == null) item {
            EmptyMessage("Add a home or travel humidor before storing cigars.", "New humidor", onCreate)
        }
        items(state.locations, key = Location::id) { location -> CardSurface(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Identity(null, location.name, if (location.travel) "Travel humidor" else "Home humidor", location.total)
                location.notes?.let { Text(it, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant) }
                Row { TextButton(onClick = { onEdit(location) }) { Text("Edit") }
                    if (location.total == 0) TextButton(onClick = { archive = location }) { Text("Archive") } }
            }
        } }
    }
    archive?.let { target -> ConfirmDialog("Archive ${target.name}?", "History will remain available.",
        onDismiss = { archive = null }) { model.archiveLocation(target.id); archive = null } }
}

@Composable private fun CigarDetail(state: HumidorState, model: HumidorViewModel,
    onClose: () -> Unit, onEdit: (Cigar) -> Unit, onAdd: (Cigar) -> Unit,
    onExperiences: (String) -> Unit) {
    val cigar = state.selectedCigar ?: return
    val context = LocalContext.current
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { TextButton(onClick = onClose) { Text("‹ Previous view") } }
        item { Identity(cigar.brand, listOfNotNull(cigar.line, cigar.name).joinToString(" "),
            cigarShape(cigar), if (state.stockSyncing || state.stockUnavailable) null else cigar.total) }
        item { CardSurface(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Blend details", style = MaterialTheme.typography.titleMedium)
            listOfNotNull(cigar.strength?.let { "Strength · $it" },
                cigar.wrapper?.let { "Wrapper · $it" }, cigar.binder?.let { "Binder · $it" },
                cigar.filler?.let { "Filler · $it" }, cigar.origin?.let { "Origin · $it" },
                cigar.flavors.takeIf { it.isNotEmpty() }?.let { "Flavors · ${it.joinToString()}" })
                .forEach { Text(it, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (cigar.source_edited) Text("Source details edited", style = MaterialTheme.typography.bodySmall)
        } } }
        if (cigar.provider == "cigar_shelf") item { Row {
            TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW,
                Uri.parse(cigar.source_url ?: "https://www.thecigarshelf.com/"))) }) { Text("The Cigar Shelf") }
            TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW,
                Uri.parse("https://creativecommons.org/licenses/by/4.0/"))) }) { Text("CC BY 4.0") }
        } }
        item { Column {
            Row { Button(onClick = { onAdd(cigar) }) { Text("Add stock") }
                TextButton(onClick = { onExperiences(cigar.id) }) { Text("Tastings") } }
            TextButton(onClick = { onEdit(cigar) }) { Text("Correct saved details") }
        } }
        item { SectionTitle("Source batches") }
        if (state.batches.isEmpty()) item { EmptyLine("No acquisitions yet. Past experiences remain available.") }
        items(state.batches, key = Batch::id) { batch ->
            CardSurface(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp)) {
                Text("${batch.remaining_count} remaining of ${batch.original_count}", style = MaterialTheme.typography.titleMedium)
                Text("Acquired ${friendlyDate(batch.acquired_on)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { TextButton(onClick = onClose) { Text("‹ Journal") } }
        item { Text(smoke.tasting_notes?.takeIf(String::isNotBlank) ?: "Tasting notes not added",
            style = MaterialTheme.typography.titleLarge) }
        item { Text("${scoreText(smoke.score)}/100 · ${smoke.display_label}", style = MaterialTheme.typography.titleMedium) }
        if (hasBreakdown(smoke)) item {
            CardSurface(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Weighted ratings", style = MaterialTheme.typography.titleMedium)
                    ratingCategories.forEach { category ->
                        val rating = smokeRating(smoke, category.key)!!
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${category.label} · ${scoreText(rating)}/10", Modifier.weight(1f))
                            Text("${scoreText(rating * category.weight / 10)}/${category.weight}")
                        }
                    }
                }
            }
        } else item { Text("Category ratings were not recorded for this historical score.",
            color = MaterialTheme.colorScheme.onSurfaceVariant) }
        item { Text("${smoke.age_days_at_smoking} days old when smoked · ${friendlyTimestamp(smoke.smoked_at)}",
            color = MaterialTheme.colorScheme.onSurfaceVariant) }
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

@Composable private fun Input(label: String, value: String, multiline: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    update: (String) -> Unit) {
    OutlinedTextField(value, update, label = { Text(label) }, modifier = Modifier.fillMaxWidth(),
        singleLine = !multiline, minLines = if (multiline) 3 else 1,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType))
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
    var showMore by remember(initial) { mutableStateOf(false) }
    fun opt(value: String) = value.trim().ifBlank { null }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) },
        text = { Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Text("Identity", style = MaterialTheme.typography.titleMedium)
            Input("Brand *", brand) { brand = it }; Input("Name *", name) { name = it }
            Input("Line", line) { line = it }; Input("Vitola", vitola) { vitola = it }
            Input("Length", length) { length = it }
            Input("Ring", ring, keyboardType = KeyboardType.Number) { ring = it }
            TextButton(onClick = { showMore = !showMore }) {
                Text(if (showMore) "Hide blend details" else "Blend details (optional)")
            }
            if (showMore) {
                Input("Wrapper", wrapper) { wrapper = it }; Input("Binder", binder) { binder = it }
                Input("Filler", filler) { filler = it }; Input("Origin", origin) { origin = it }
                Input("Strength", strength) { strength = it }
                Input("Flavors, comma separated", flavors) { flavors = it }
            }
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
    onDismiss: () -> Unit, onManageLocations: () -> Unit, onSave: (AddInput) -> Unit) {
    var location by remember { mutableStateOf(locations.firstOrNull()?.id) }
    var quantity by remember { mutableStateOf("1") }
    var acquired by remember { mutableStateOf(LocalDate.now()) }
    var placedDate by remember { mutableStateOf(LocalDate.now()) }
    var placedTime by remember { mutableStateOf(LocalTime.now().withSecond(0).withNano(0)) }
    var notes by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Add stock") },
        text = { Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(7.dp)) {
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Text(cigar.display_label, style = MaterialTheme.typography.titleMedium)
            Text("This creates a new source batch.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Input("Quantity", quantity, keyboardType = KeyboardType.Number) { quantity = it }
            Text("Store in", style = MaterialTheme.typography.labelLarge)
            locations.forEach { place -> Row(Modifier.fillMaxWidth().clickable { location = place.id },
                verticalAlignment = Alignment.CenterVertically) {
                RadioButton(location == place.id, onClick = { location = place.id })
                Text(place.name + if (place.travel) " · travel" else "")
            } }
            if (locations.isEmpty()) {
                Text("Create a humidor first.")
                TextButton(onClick = onManageLocations) { Text("Manage humidors") }
            }
            DateChoice("Acquired", acquired) { acquired = it }
            DateTimeChoice("Placed", placedDate, placedTime,
                onDate = { placedDate = it }, onTime = { placedTime = it })
            Input("Batch notes (optional)", notes) { notes = it }
        } }, confirmButton = { Button(onClick = { onSave(AddInput(cigar.id, location!!,
            quantity.toInt(), acquired.toString(), localOffsetTimestamp(placedDate, placedTime),
            notes.ifBlank { null })) }, enabled = !busy && location != null &&
            (quantity.toIntOrNull()?.let { it in 1..100000 } == true)) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable private fun SmokeEditor(place: Placement, pending: Boolean,
    initialRatings: List<Int> = List(6) { -1 },
    onSave: (String, List<Int>, String?, List<String>, String?) -> Unit) {
    var ratings by rememberSaveable(place.id) { mutableStateOf(ArrayList(initialRatings)) }
    var smokedDateText by rememberSaveable(place.id) { mutableStateOf(LocalDate.now().toString()) }
    var smokedTimeText by rememberSaveable(place.id) {
        mutableStateOf(LocalTime.now().withSecond(0).withNano(0).toString())
    }
    val smokedDate = LocalDate.parse(smokedDateText)
    val smokedTime = LocalTime.parse(smokedTimeText)
    var tasting by rememberSaveable(place.id) { mutableStateOf("") }
    var flavors by rememberSaveable(place.id) { mutableStateOf("") }
    var other by rememberSaveable(place.id) { mutableStateOf("") }
    val selected = ratings.map { it.takeIf { step -> step >= 0 } }
    val complete = validRatings(selected)
    val subtotal = scoreCents(selected)
    fun setRating(index: Int, halfSteps: Int) {
        ratings = ArrayList(ratings).apply { set(index, halfSteps.coerceIn(0, 20)) }
    }
    Column(Modifier.widthIn(max = 720.dp).fillMaxWidth().fillMaxHeight()) {
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text(if (complete) "Ready to save" else "${selected.count { it != null }} of 6 rated",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(if (complete) "Weighted total" else "Current subtotal",
                        style = MaterialTheme.typography.bodySmall)
                }
                Text("${centsText(subtotal)}/100", style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary)
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Rate this smoke", style = MaterialTheme.typography.headlineMedium)
            CardSurface(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(place.display_label, style = MaterialTheme.typography.titleMedium)
                    Text("From ${place.location_name} · ${place.quantity} in this batch · ${place.age_days} days old",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text("Choose each rating deliberately. Zero counts; an unset category does not.",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            ratingCategories.forEachIndexed { index, category ->
                RatingCard(category, ratings[index], onChange = { setRating(index, it) })
            }
            CardSurface(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("The tasting", style = MaterialTheme.typography.titleMedium)
                    DateTimeChoice("Smoked", smokedDate, smokedTime,
                        onDate = { smokedDateText = it.toString() },
                        onTime = { smokedTimeText = it.toString() })
                    Input("Tasting notes", tasting, multiline = true) { tasting = it }
                    Input("Flavors, comma separated", flavors) { flavors = it }
                    Input("Other notes", other, multiline = true) { other = it }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 6.dp) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (pending) Text("Resolve the previous pending smoke before saving.",
                    color = MaterialTheme.colorScheme.error)
                if (!complete) Text("Rate all six categories to save.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = { onSave(localOffsetTimestamp(smokedDate, smokedTime), ratings.toList(),
                    tasting.ifBlank { null }, flavors.split(',').map(String::trim)
                        .filter(String::isNotBlank), other.ifBlank { null }) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    enabled = complete && !pending) { Text("Save smoke · ${centsText(subtotal)}/100") }
            }
        }
    }
}

@Composable private fun RatingCard(category: RatingCategory, halfSteps: Int, onChange: (Int) -> Unit) {
    val set = halfSteps >= 0
    val value = if (set) centsText(halfSteps * 50) else "Not rated"
    val contribution = if (set) centsText(contributionCents(halfSteps, category.weight)) else "—"
    CardSurface(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(category.label, style = MaterialTheme.typography.titleMedium)
                    Text(category.guidance, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("$contribution/${category.weight}", style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary)
            }
            Text("$value${if (set) "/10" else ""}", style = MaterialTheme.typography.titleMedium)
            Slider(value = (if (set) halfSteps else 0) / 2f,
                onValueChange = { onChange((it * 2).roundToInt()) },
                valueRange = 0f..10f, steps = 19,
                modifier = Modifier.fillMaxWidth().semantics {
                    contentDescription = "${category.label} rating, $value out of 10"
                })
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { onChange(0) }, enabled = !set,
                    modifier = Modifier.heightIn(min = 48.dp).semantics {
                        contentDescription = "Set ${category.label} to zero"
                    }) { Text("Set 0") }
                OutlinedButton(onClick = { onChange((if (set) halfSteps else 1) - 1) },
                    enabled = !set || halfSteps > 0,
                    modifier = Modifier.heightIn(min = 48.dp).semantics {
                        contentDescription = "Decrease ${category.label} by 0.5"
                    }) { Text("−0.5") }
                OutlinedButton(onClick = { onChange((if (set) halfSteps else 0) + 1) },
                    enabled = !set || halfSteps < 20,
                    modifier = Modifier.heightIn(min = 48.dp).semantics {
                        contentDescription = "Increase ${category.label} by 0.5"
                    }) { Text("+0.5") }
            }
        }
    }
}

@Composable private fun MovementDialog(kind: String, place: Placement, locations: List<Location>,
    busy: Boolean, error: String?,
    onDismiss: () -> Unit, onSave: (Int, String, String?, String?) -> Unit) {
    var quantity by remember { mutableStateOf(if (kind == "adjust") place.quantity.toString() else "1") }
    var occurredDate by remember { mutableStateOf(LocalDate.now()) }
    var occurredTime by remember { mutableStateOf(LocalTime.now().withSecond(0).withNano(0)) }
    var destination by remember { mutableStateOf<String?>(null) }
    var notes by remember { mutableStateOf("") }
    val amount = quantity.toIntOrNull()
    AlertDialog(onDismissRequest = onDismiss, title = { Text(kind.replaceFirstChar(Char::uppercase)) },
        text = { Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Text("${place.display_label} · ${place.quantity} in ${place.location_name}")
            Input(if (kind == "adjust") "New quantity" else "Quantity", quantity,
                keyboardType = KeyboardType.Number) { quantity = it }
            DateTimeChoice("Occurred", occurredDate, occurredTime,
                onDate = { occurredDate = it }, onTime = { occurredTime = it })
            if (kind == "transfer") locations.filter { it.id != place.location_id }.forEach { loc ->
                Row { RadioButton(destination == loc.id, onClick = { destination = loc.id }); Text(loc.name) }
            }
            Input(if (kind == "adjust") "Reason *" else "Notes", notes) { notes = it }
        } }, confirmButton = { Button(onClick = { onSave(amount!!,
            localOffsetTimestamp(occurredDate, occurredTime), destination, notes.ifBlank { null }) },
            enabled = !busy && amount != null && (if (kind == "adjust") amount >= 0 && amount != place.quantity && notes.isNotBlank()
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
            Input("Minimum age, days", age, keyboardType = KeyboardType.Number) { age = it }
            Input("Minimum rest, days", rest, keyboardType = KeyboardType.Number) { rest = it }
        } }, confirmButton = { Button(onClick = { onApply(InventoryFilters(q, location, wrapper, strength,
            age.toInt(), rest.toInt())) }, enabled = age.toIntOrNull()?.let { it >= 0 } == true &&
            rest.toIntOrNull()?.let { it >= 0 } == true) { Text("Apply") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

// Offline preview data is local to the Android source and never calls a provider or QA service.
private fun previewPlacement(id: String, cigarId: String, label: String, quantity: Int,
    total: Int, locationId: String, location: String) = Placement(id, "batch-$id", cigarId, locationId,
    location, quantity, "2026-09-14", "2026-09-14T12:00:00Z", 100, 100,
    quantity, total, label, "Maduro", "Medium")

private fun previewCigar(id: String, vitola: String, length: String, ring: Int, total: Int) =
    Cigar(id, "Monte Claro", "Maduro", "Reserva de la Casa Edición Especial", vitola,
        length, ring, "Maduro", null, null, null, "Medium", emptyList(), null, null,
        null, false, "Monte Claro Reserva de la Casa Edición Especial Maduro · $vitola · $length · $ring ring", total)

private fun previewCatalog() = listOf(previewCigar("variant-a", "Robusto", "5 in", 50, 12),
    previewCigar("variant-b", "Torpedo", "6 in", 52, 4))

private fun previewDashboard() = Dashboard(16,
    listOf(Location("home", "Main humidor", false, null, 12),
        Location("travel", "Travel case", true, null, 4)), 7,
    listOf(RecentActivity("add", "2026-12-20T17:00:00Z", previewCatalog()[0].display_label),
        RecentActivity("smoke", "2026-12-18T20:00:00Z", previewCatalog()[1].display_label)),
    86.0, 9, listOf(RatedCigar("variant-a", previewCatalog()[0].display_label, 92.0)))

internal fun previewInventory() = HumidorState(catalog = previewCatalog(), catalogTotal = 2,
    inventory = listOf(
        previewPlacement("one", "variant-a", previewCatalog()[0].display_label, 8, 12, "home", "Main humidor"),
        previewPlacement("two", "variant-a", previewCatalog()[0].display_label, 4, 12, "travel", "Travel case"),
        previewPlacement("three", "variant-b", previewCatalog()[1].display_label, 4, 4, "home", "Main humidor")),
    inventoryTotal = 3, locations = previewDashboard().locations, pendingRestore = false)

internal fun previewFallbackInventory() = previewInventory().copy(catalog = emptyList(),
    catalogTotal = 2)

@Composable private fun PreviewInventoryTask(initial: HumidorState,
    initialFilters: InventoryFilters = InventoryFilters()) {
    var destination by remember { mutableStateOf(HumidorDestination.Inventory) }
    var filters by remember { mutableStateOf(initialFilters) }
    var showFilters by remember { mutableStateOf(false) }
    val matching = initial.inventory.filter { place ->
        (filters.q.isBlank() || place.display_label.contains(filters.q, ignoreCase = true)) &&
            (filters.locationId == null || place.location_id == filters.locationId)
    }
    val state = initial.copy(inventory = matching, inventoryTotal = matching.size,
        inventoryFilters = filters)
    HumidorChrome(destination, false, false, destination != HumidorDestination.Inventory,
        onBack = { destination = HumidorDestination.Inventory }, onRefresh = {},
        onDestination = { destination = it }, snackbarHostState = remember { SnackbarHostState() }) { tablet ->
        HumidorSurface {
            when (destination) {
                HumidorDestination.Home -> DashboardView(state.copy(dashboard = previewDashboard()),
                    onRetry = {}, onLookup = { destination = HumidorDestination.Collection },
                    onInventory = { filters = it; destination = HumidorDestination.Inventory },
                    onJournal = { destination = HumidorDestination.Journal }, onHistory = {},
                    onLocations = {}, onCigar = {})
                HumidorDestination.Collection -> CollectionView(state, onMore = {},
                    onLookup = {}, onSelect = {}, tablet = tablet)
                HumidorDestination.Journal -> JournalView(state, onAll = {}, onInspect = {},
                    onMore = {}, onInventory = { destination = HumidorDestination.Inventory },
                    onHistory = {})
                else -> InventoryView(state, tablet, onMore = {},
                    onFilter = { showFilters = true }, onClear = { filters = InventoryFilters() },
                    onLookup = { destination = HumidorDestination.Collection }, onLocations = {},
                    onSelect = {}, onSmoke = {}, onMove = { _, _ -> })
            }
        }
    }
    if (showFilters) key(filters) { FilterDialog(filters, state.locations,
        onDismiss = { showFilters = false }, onApply = {
            filters = it; showFilters = false; destination = HumidorDestination.Inventory
        }) }
}

@androidx.compose.ui.tooling.preview.Preview(name = "Humidor home · Galaxy S20 Ultra",
    widthDp = 412, heightDp = 915, showBackground = true)
@Composable private fun PreviewHumidorHomePhone() = HumidorSkin {
    DashboardView(HumidorState(dashboard = previewDashboard()), onRetry = {}, onLookup = {},
        onInventory = { _ -> }, onJournal = {}, onHistory = {}, onLocations = {}, onCigar = { _ -> })
}

@androidx.compose.ui.tooling.preview.Preview(name = "Humidor home · Galaxy Tab",
    widthDp = 800, heightDp = 1100, showBackground = true)
@Composable private fun PreviewHumidorHomeTablet() = HumidorSkin {
    DashboardView(HumidorState(dashboard = previewDashboard()), onRetry = {}, onLookup = {},
        onInventory = { _ -> }, onJournal = {}, onHistory = {}, onLocations = {}, onCigar = { _ -> })
}

@androidx.compose.ui.tooling.preview.Preview(name = "Inventory · restored stock · phone",
    widthDp = 412, heightDp = 915, showBackground = true)
@androidx.compose.ui.tooling.preview.Preview(name = "Inventory · larger text · dark theme",
    widthDp = 412, heightDp = 915, fontScale = 1.3f,
    uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable private fun PreviewInventoryRestoredPhone() = HumidorSkin {
    PreviewInventoryTask(previewInventory())
}

@androidx.compose.ui.tooling.preview.Preview(name = "Inventory · split batches · tablet",
    widthDp = 800, heightDp = 1100, showBackground = true)
@Composable private fun PreviewInventoryTablet() = HumidorSkin {
    PreviewInventoryTask(previewInventory())
}

@androidx.compose.ui.tooling.preview.Preview(name = "Inventory · missing catalog · tablet",
    widthDp = 800, heightDp = 1100, showBackground = true)
@Composable private fun PreviewInventoryFallbackTablet() = HumidorSkin {
    PreviewInventoryTask(previewFallbackInventory())
}

@androidx.compose.ui.tooling.preview.Preview(name = "Inventory · tablet · larger text · dark theme",
    widthDp = 800, heightDp = 1100, fontScale = 1.3f,
    uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable private fun PreviewInventoryTabletLargeTextDark() = HumidorSkin {
    PreviewInventoryTask(previewFallbackInventory())
}

@androidx.compose.ui.tooling.preview.Preview(name = "Inventory · filtered empty · phone",
    widthDp = 412, heightDp = 915, showBackground = true)
@Composable private fun PreviewInventoryFilteredEmpty() = HumidorSkin {
    PreviewInventoryTask(previewInventory(), InventoryFilters(q = "No match"))
}

@androidx.compose.ui.tooling.preview.Preview(name = "Collection · first use · phone",
    widthDp = 412, heightDp = 915, showBackground = true)
@Composable private fun PreviewCollectionFirstUsePhone() = HumidorSkin {
    CollectionView(HumidorState(), onMore = {}, onLookup = {},
        onSelect = { _ -> }, tablet = false)
}

@androidx.compose.ui.tooling.preview.Preview(name = "Inventory · first use · phone",
    widthDp = 412, heightDp = 915, showBackground = true)
@Composable private fun PreviewInventoryFirstUsePhone() = HumidorSkin {
    InventoryView(HumidorState(), false, onMore = {}, onFilter = {}, onClear = {},
        onLookup = {}, onLocations = {}, onSelect = { _ -> }, onSmoke = { _ -> },
        onMove = { _, _ -> })
}

@androidx.compose.ui.tooling.preview.Preview(name = "Journal · phone",
    widthDp = 412, heightDp = 915, showBackground = true)
@Composable private fun PreviewJournalPhone() = HumidorSkin {
    JournalView(HumidorState(smokes = listOf(Smoke("smoke-one", "variant-a", "batch-one",
        "one", "Padrón 1964 Anniversary Maduro Robusto", "2026-12-20T19:00:00Z",
        100, 85.25, 8.5, 8.0, 9.0, 7.5, 9.0, 8.5,
        "Cocoa and cedar with a gentle, creamy finish.", listOf("cocoa", "cedar"),
        null, 6))), onAll = {}, onInspect = { _ -> }, onMore = {},
        onInventory = {}, onHistory = {})
}

@androidx.compose.ui.tooling.preview.Preview(name = "Journal · first use · phone",
    widthDp = 412, heightDp = 915, showBackground = true)
@Composable private fun PreviewJournalFirstUsePhone() = HumidorSkin {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        JournalView(HumidorState(), onAll = {}, onInspect = {}, onMore = {},
            onInventory = {}, onHistory = {})
    }
}

@androidx.compose.ui.tooling.preview.Preview(name = "Log smoke · blank · phone",
    widthDp = 390, heightDp = 844, showBackground = true)
@Composable private fun PreviewSmokeEditorBlankPhone() = HumidorSkin {
    SmokeEditor(previewInventory().inventory.first(), pending = false, onSave = { _, _, _, _, _ -> })
}

@androidx.compose.ui.tooling.preview.Preview(name = "Log smoke · partial · phone",
    widthDp = 390, heightDp = 844, showBackground = true)
@Composable private fun PreviewSmokeEditorPartialPhone() = HumidorSkin {
    SmokeEditor(previewInventory().inventory.first(), pending = false,
        initialRatings = listOf(0, 15, -1, 7, -1, -1),
        onSave = { _, _, _, _, _ -> })
}

@androidx.compose.ui.tooling.preview.Preview(name = "Log smoke · rated · tablet",
    widthDp = 800, heightDp = 1100, showBackground = true)
@androidx.compose.ui.tooling.preview.Preview(name = "Log smoke · rated · tablet · larger dark text",
    widthDp = 800, heightDp = 1100, fontScale = 1.3f,
    uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES, showBackground = true)
@Composable private fun PreviewSmokeEditorTablet() = HumidorSkin {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            SmokeEditor(previewInventory().inventory.first(), pending = false,
                initialRatings = listOf(17, 16, 18, 15, 18, 17),
                onSave = { _, _, _, _, _ -> })
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(name = "History · tablet",
    widthDp = 800, heightDp = 1100, showBackground = true)
@Composable private fun PreviewHistoryTablet() = HumidorSkin {
    HistoryView(HumidorState(history = listOf(
        StockEvent("event-one", "add", 12, "2026-12-20T17:00:00Z",
            "Padrón 1964 Anniversary Maduro Robusto", null, "Main humidor", null),
        StockEvent("event-two", "smoke", 1, "2026-12-20T20:00:00Z",
            "Padrón 1964 Anniversary Maduro Torpedo", "Main humidor", null, null))), {})
}
