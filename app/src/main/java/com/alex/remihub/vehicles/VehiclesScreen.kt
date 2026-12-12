package com.alex.remihub.vehicles

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.math.BigDecimal
import com.alex.remihub.ui.ModuleIntro
import com.alex.remihub.ui.MetricStrip

@Composable
fun VehiclesScreen(
    viewModel: VehiclesViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.errorMessage) {
        state.errorMessage?.let { snackbarHostState.showSnackbar(it) }
    }
    LaunchedEffect(state.successMessage) {
        state.successMessage?.let { snackbarHostState.showSnackbar(it) }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
        VehiclesContent(
            state = state,
            modifier = Modifier.padding(padding),
            onRefresh = { viewModel.refresh() },
            onAddVehicle = { viewModel.editVehicle(Vehicle()) },
            onEditVehicle = { viewModel.editVehicle(state.selectedVehicle ?: state.summary?.vehicle) },
            onArchiveVehicle = viewModel::archiveSelectedVehicle,
            onManageVehicles = viewModel::loadArchivedVehicles,
            onSelectVehicle = viewModel::selectVehicle,
            onTabSelected = viewModel::selectTab,
            onAddFuel = { viewModel.editFuel(null) },
            onEditFuel = viewModel::editFuel,
            onAddSchedule = { viewModel.editSchedule(null) },
            onEditSchedule = viewModel::editSchedule,
            onArchiveSchedule = viewModel::archiveSchedule,
            onManageSchedules = viewModel::loadArchivedSchedules,
            onAddMaintenanceEvent = { viewModel.editMaintenanceEvent(null) },
            onEditMaintenanceEvent = viewModel::editMaintenanceEvent,
            onAddOdometer = viewModel::editOdometer
        )
    }

    state.editingVehicle?.let { vehicle ->
        VehicleEditorDialog(
            vehicle = vehicle.takeIf { it.id.isNotBlank() },
            inProgress = state.mutationInProgress != null,
            errorMessage = state.dialogErrorMessage,
            onDismiss = viewModel::closeDialog,
            onSave = viewModel::saveVehicle
        )
    }
    state.editingFuelRecord?.let { record ->
        FuelEditorDialog(
            record = record.takeIf { it.id.isNotBlank() },
            inProgress = state.mutationInProgress != null,
            errorMessage = state.dialogErrorMessage,
            onDismiss = viewModel::closeDialog,
            onSave = viewModel::saveFuel
        )
    }
    state.editingSchedule?.let { schedule ->
        ScheduleEditorDialog(
            schedule = schedule.takeIf { it.id.isNotBlank() },
            inProgress = state.mutationInProgress != null,
            errorMessage = state.dialogErrorMessage,
            onDismiss = viewModel::closeDialog,
            onSave = viewModel::saveSchedule
        )
    }
    state.editingMaintenanceEvent?.let { event ->
        MaintenanceEventEditorDialog(
            event = event.takeIf { it.id.isNotBlank() },
            schedules = state.maintenanceSchedules,
            inProgress = state.mutationInProgress != null,
            errorMessage = state.dialogErrorMessage,
            onDismiss = viewModel::closeDialog,
            onSave = viewModel::saveMaintenanceEvent
        )
    }
    if (state.editingOdometer) {
        OdometerDialog(
            currentOdometer = state.summary?.currentOdometer,
            inProgress = state.mutationInProgress != null,
            errorMessage = state.dialogErrorMessage,
            onDismiss = viewModel::closeDialog,
            onSave = viewModel::saveOdometer
        )
    }
    if (state.isArchivedVehiclesOpen) {
        ArchivedVehiclesDialog(
            vehicles = state.archivedVehicles,
            loading = state.isArchivedVehiclesLoading,
            inProgress = state.mutationInProgress != null,
            onDismiss = viewModel::closeArchivedVehicles,
            onRestore = viewModel::restoreVehicle
        )
    }
    if (state.isArchivedSchedulesOpen) {
        ArchivedSchedulesDialog(
            schedules = state.archivedMaintenanceSchedules,
            loading = state.isArchivedSchedulesLoading,
            inProgress = state.mutationInProgress != null,
            onDismiss = viewModel::closeArchivedSchedules,
            onRestore = viewModel::restoreSchedule
        )
    }
}

@Composable
private fun VehiclesContent(
    state: VehiclesUiState,
    modifier: Modifier,
    onRefresh: () -> Unit,
    onAddVehicle: () -> Unit,
    onEditVehicle: () -> Unit,
    onArchiveVehicle: () -> Unit,
    onManageVehicles: () -> Unit,
    onSelectVehicle: (String) -> Unit,
    onTabSelected: (VehiclesTab) -> Unit,
    onAddFuel: () -> Unit,
    onEditFuel: (FuelRecord?) -> Unit,
    onAddSchedule: () -> Unit,
    onEditSchedule: (MaintenanceSchedule?) -> Unit,
    onArchiveSchedule: (String) -> Unit,
    onManageSchedules: () -> Unit,
    onAddMaintenanceEvent: () -> Unit,
    onEditMaintenanceEvent: (MaintenanceEvent?) -> Unit,
    onAddOdometer: () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ModuleIntro("Garage", "Vehicles", "Fuel, mileage and maintenance", Modifier.weight(1f))
            IconButton(onClick = onRefresh, enabled = !state.isRefreshing) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh Vehicles")
            }
        }

        when {
            state.isInitialLoading -> LoadingPanel("Loading Vehicles")
            !state.hasVehicles -> ZeroVehiclesState(
                onAddVehicle = onAddVehicle,
                onManageVehicles = onManageVehicles
            )
            else -> VehiclesTabsContent(
                state = state,
                onAddVehicle = onAddVehicle,
                onEditVehicle = onEditVehicle,
                onArchiveVehicle = onArchiveVehicle,
                onManageVehicles = onManageVehicles,
                onSelectVehicle = onSelectVehicle,
                onTabSelected = onTabSelected,
                onAddFuel = onAddFuel,
                onEditFuel = onEditFuel,
                onAddSchedule = onAddSchedule,
                onEditSchedule = onEditSchedule,
                onArchiveSchedule = onArchiveSchedule,
                onManageSchedules = onManageSchedules,
                onAddMaintenanceEvent = onAddMaintenanceEvent,
                onEditMaintenanceEvent = onEditMaintenanceEvent,
                onAddOdometer = onAddOdometer
            )
        }
    }
}

@Composable
private fun ZeroVehiclesState(
    onAddVehicle: () -> Unit,
    onManageVehicles: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(Icons.Default.DirectionsCar, contentDescription = null, modifier = Modifier.size(64.dp))
        Text("No active vehicles", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Add a vehicle to start tracking fuel, odometer observations, and maintenance.",
            style = MaterialTheme.typography.bodyMedium
        )
        Button(onClick = onAddVehicle) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Add Vehicle")
        }
        OutlinedButton(onClick = onManageVehicles) {
            Icon(Icons.Default.Restore, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Manage Archived Vehicles")
        }
    }
}

@Composable
private fun VehiclesTabsContent(
    state: VehiclesUiState,
    onAddVehicle: () -> Unit,
    onEditVehicle: () -> Unit,
    onArchiveVehicle: () -> Unit,
    onManageVehicles: () -> Unit,
    onSelectVehicle: (String) -> Unit,
    onTabSelected: (VehiclesTab) -> Unit,
    onAddFuel: () -> Unit,
    onEditFuel: (FuelRecord?) -> Unit,
    onAddSchedule: () -> Unit,
    onEditSchedule: (MaintenanceSchedule?) -> Unit,
    onArchiveSchedule: (String) -> Unit,
    onManageSchedules: () -> Unit,
    onAddMaintenanceEvent: () -> Unit,
    onEditMaintenanceEvent: (MaintenanceEvent?) -> Unit,
    onAddOdometer: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 40.dp)
    ) {
        item {
            VehicleHeader(
                state = state,
                onAddVehicle = onAddVehicle,
                onManageVehicles = onManageVehicles,
                onSelectVehicle = onSelectVehicle
            )
        }
        item {
            VehiclesTabs(selected = state.selectedTab, onTabSelected = onTabSelected)
        }
        when (state.selectedTab) {
            VehiclesTab.Dashboard -> item {
                DashboardTab(summary = state.summary)
            }
            VehiclesTab.Fuel -> {
                item {
                    SectionHeader("Fuel", "Add Fuel", onAddFuel)
                }
                if (state.fuelRecords.isEmpty()) {
                    item { EmptyPanel("No fuel records yet. Add a fill-up to start the history.") }
                }
                items(state.fuelRecords, key = { it.id }) { record ->
                    FuelCard(record = record, onEdit = { onEditFuel(record) })
                }
            }
            VehiclesTab.Maintenance -> {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionHeader(
                            title = "Maintenance",
                            buttonLabel = "Add Schedule",
                            onClick = onAddSchedule,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(onClick = onManageSchedules) {
                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Archived")
                        }
                    }
                }
                item {
                    SectionHeader("Events", "Record Event", onAddMaintenanceEvent)
                }
                item {
                    MaintenanceStatuses(
                        statuses = state.summary?.upcomingMaintenance.orEmpty(),
                        schedules = state.maintenanceSchedules,
                        onEditSchedule = onEditSchedule,
                        onArchiveSchedule = onArchiveSchedule
                    )
                }
                if (state.maintenanceEvents.isEmpty()) {
                    item { EmptyPanel("No maintenance events yet.") }
                }
                items(state.maintenanceEvents, key = { it.id }) { event ->
                    MaintenanceEventCard(event = event, onEdit = { onEditMaintenanceEvent(event) })
                }
            }
            VehiclesTab.Vehicle -> item {
                VehicleProfileTab(
                    summary = state.summary,
                    mutationInProgress = state.mutationInProgress != null,
                    onEditVehicle = onEditVehicle,
                    onArchiveVehicle = onArchiveVehicle,
                    onManageVehicles = onManageVehicles,
                    onAddOdometer = onAddOdometer
                )
            }
        }
    }
}

@Composable
private fun VehicleHeader(
    state: VehiclesUiState,
    onAddVehicle: () -> Unit,
    onManageVehicles: () -> Unit,
    onSelectVehicle: (String) -> Unit
) {
    val selected = state.summary?.vehicle ?: state.selectedVehicle
    var selectorOpen by remember { mutableStateOf(false) }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(VehiclesPresentation.vehicleName(selected), style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Current odometer: ${VehiclesPresentation.formatMiles(state.summary?.currentOdometer?.odometerMiles)}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                if (state.vehicles.size > 1) {
                    Box {
                        IconButton(onClick = { selectorOpen = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Switch vehicle")
                        }
                        DropdownMenu(expanded = selectorOpen, onDismissRequest = { selectorOpen = false }) {
                            state.vehicles.forEach { vehicle ->
                                DropdownMenuItem(
                                    text = { Text(VehiclesPresentation.vehicleName(vehicle)) },
                                    onClick = {
                                        selectorOpen = false
                                        onSelectVehicle(vehicle.id)
                                    }
                                )
                            }
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onAddVehicle) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Vehicle")
                }
                OutlinedButton(onClick = onManageVehicles) {
                    Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Archived")
                }
            }
        }
    }
}

@Composable
private fun VehiclesTabs(
    selected: VehiclesTab,
    onTabSelected: (VehiclesTab) -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            VehiclesTab.Dashboard to "Dashboard",
            VehiclesTab.Fuel to "Fuel",
            VehiclesTab.Maintenance to "Maintenance",
            VehiclesTab.Vehicle to "Vehicle"
        ).forEach { (tab, label) ->
            FilterChip(selected = selected == tab, onClick = { onTabSelected(tab) }, label = { Text(label) })
        }
    }
}

@Composable
private fun DashboardTab(summary: VehicleSummary?) {
    if (summary == null) {
        LoadingPanel("Loading vehicle")
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MetricStrip(listOf(
            "Odometer" to VehiclesPresentation.formatMiles(summary.currentOdometer?.odometerMiles),
            "Fuel economy" to (summary.fuel.lifetimeCalculableMpg?.let(VehiclesPresentation::formatMpg) ?: "—"),
            "Fuel spent" to VehiclesPresentation.formatMoney(summary.fuel.totalFuelSpend)
        ))
        SummaryCard(title = "Vehicle", icon = { Icon(Icons.Default.DirectionsCar, contentDescription = null) }) {
            Text(VehiclesPresentation.vehicleSummary(summary.vehicle), style = MaterialTheme.typography.titleMedium)
            Text("Fuel type: ${summary.vehicle.fuelType.ifBlank { "-" }}")
            Text("Tank: ${VehiclesPresentation.formatGallons(summary.vehicle.tankCapacityGallons)}")
        }
        SummaryCard(title = "Fuel Economy", icon = { Icon(Icons.Default.LocalGasStation, contentDescription = null) }) {
            if (summary.fuel.lifetimeCalculableMpg == null) {
                Text(VehiclesPresentation.fuelMpgUnavailableMessage(summary.fuel))
            } else {
                MetricRow("Latest", VehiclesPresentation.formatMpg(summary.fuel.latestCalculableMpg))
                MetricRow("Rolling", VehiclesPresentation.formatMpg(summary.fuel.rollingMpg))
                MetricRow("Lifetime", VehiclesPresentation.formatMpg(summary.fuel.lifetimeCalculableMpg))
            }
            MetricRow("Normal", VehiclesPresentation.formatMpg(summary.fuel.normalMpg))
            MetricRow("Towing", VehiclesPresentation.formatMpg(summary.fuel.towingMpg))
            MetricRow("Mixed", VehiclesPresentation.formatMpg(summary.fuel.mixedMpg))
            MetricRow("Spend", VehiclesPresentation.formatMoney(summary.fuel.totalFuelSpend))
        }
        SummaryCard(title = "Upcoming Maintenance", icon = { Icon(Icons.Default.Build, contentDescription = null) }) {
            if (summary.upcomingMaintenance.isEmpty()) {
                Text("No maintenance schedules yet.")
            } else {
                summary.upcomingMaintenance.forEach { status ->
                    StatusRow(status)
                }
            }
        }
        SummaryCard(title = "Recent Activity", icon = { Icon(Icons.Default.Speed, contentDescription = null) }) {
            val maintenance = summary.recentActivity.maintenanceEvents.take(3)
            val odometer = summary.recentActivity.odometerObservations.take(3)
            if (maintenance.isEmpty() && odometer.isEmpty()) {
                Text("No recent activity.")
            }
            maintenance.forEach {
                Text("${VehiclesPresentation.formatDateTime(it.performedAt)}: ${it.description}")
            }
            odometer.forEach {
                Text("${VehiclesPresentation.formatDateTime(it.observedAt)}: ${VehiclesPresentation.formatMiles(it.odometerMiles)}")
            }
        }
    }
}

@Composable
private fun SummaryCard(
    title: String,
    icon: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                icon()
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            content()
        }
    }
}

@Composable
private fun MetricRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label)
        Text(value, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun StatusRow(status: MaintenanceStatus) {
    Surface(
        color = statusColor(status.status),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text("${status.name} - ${VehiclesPresentation.statusLabel(status.status)}", fontWeight = FontWeight.SemiBold)
            Text(VehiclesPresentation.statusDueLine(status), style = MaterialTheme.typography.bodySmall)
            VehiclesPresentation.remainingLine(status).takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun MaintenanceStatuses(
    statuses: List<MaintenanceStatus>,
    schedules: List<MaintenanceSchedule>,
    onEditSchedule: (MaintenanceSchedule?) -> Unit,
    onArchiveSchedule: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (statuses.isEmpty()) {
            EmptyPanel("No active maintenance schedules.")
        }
        statuses.forEach { status ->
            val schedule = schedules.firstOrNull { it.id == status.scheduleId }
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusRow(status)
                    schedule?.let {
                        Text(VehiclesPresentation.scheduleCadence(it), style = MaterialTheme.typography.bodySmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onEditSchedule(schedule) }) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Edit")
                        }
                        OutlinedButton(onClick = { onArchiveSchedule(status.scheduleId) }) {
                            Icon(Icons.Default.Archive, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Archive")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FuelCard(record: FuelRecord, onEdit: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(VehiclesPresentation.formatDateTime(record.filledAt), fontWeight = FontWeight.SemiBold)
                    Text("${VehiclesPresentation.formatMiles(record.odometerMiles)} | ${VehiclesPresentation.formatGallons(record.gallons)}")
                    Text(
                        "${VehiclesPresentation.contextLabel(record.drivingContext)} | ${if (record.isFullFill) "Full fill" else "Partial fill"}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit fuel record")
                }
            }
            MetricRow("Total", VehiclesPresentation.formatMoney(record.totalCost))
            MetricRow("Price", VehiclesPresentation.formatFuelPrice(record.pricePerGallon))
        }
    }
}

@Composable
private fun MaintenanceEventCard(event: MaintenanceEvent, onEdit: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(event.description, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${VehiclesPresentation.actionLabel(event.action)} | ${event.category}")
                Text("${VehiclesPresentation.formatDateTime(event.performedAt)} | ${VehiclesPresentation.formatMiles(event.odometerMiles)}")
                event.cost?.let { Text("Cost: ${VehiclesPresentation.formatMoney(it)}") }
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Default.Edit, contentDescription = "Edit maintenance event")
            }
        }
    }
}

@Composable
private fun VehicleProfileTab(
    summary: VehicleSummary?,
    mutationInProgress: Boolean,
    onEditVehicle: () -> Unit,
    onArchiveVehicle: () -> Unit,
    onManageVehicles: () -> Unit,
    onAddOdometer: () -> Unit
) {
    val vehicle = summary?.vehicle ?: return LoadingPanel("Loading vehicle profile")
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SummaryCard(title = "Profile", icon = { Icon(Icons.Default.DirectionsCar, contentDescription = null) }) {
            MetricRow("Year", vehicle.year.toString())
            MetricRow("Make", vehicle.make)
            MetricRow("Model", vehicle.model)
            MetricRow("Trim", vehicle.trim ?: "-")
            MetricRow("VIN", vehicle.vin ?: "-")
            MetricRow("Plate", listOfNotNull(vehicle.licensePlate, vehicle.licenseState).joinToString(" ").ifBlank { "-" })
            MetricRow("Purchase", VehiclesPresentation.formatDate(vehicle.purchaseDate))
        }
        SummaryCard(title = "Odometer", icon = { Icon(Icons.Default.Speed, contentDescription = null) }) {
            MetricRow("Current", VehiclesPresentation.formatMiles(summary.currentOdometer?.odometerMiles))
            Text("Mileage is recorded through odometer observations, fuel records, and maintenance events.")
            Button(onClick = onAddOdometer, enabled = !mutationInProgress) {
                Text("Record Odometer")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onEditVehicle, enabled = !mutationInProgress) {
                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Edit")
            }
            OutlinedButton(onClick = onArchiveVehicle, enabled = !mutationInProgress) {
                Icon(Icons.Default.Archive, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Archive")
            }
        }
        OutlinedButton(onClick = onManageVehicles) {
            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Manage Archived Vehicles")
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    buttonLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        Button(onClick = onClick) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(buttonLabel)
        }
    }
}

@Composable
private fun LoadingPanel(message: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CircularProgressIndicator()
        Text(message)
    }
}

@Composable
private fun EmptyPanel(message: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(message, modifier = Modifier.padding(14.dp))
    }
}

@Composable
private fun statusColor(status: String): Color {
    return when (status) {
        VehicleMaintenanceStatuses.Overdue -> MaterialTheme.colorScheme.errorContainer
        VehicleMaintenanceStatuses.Due -> MaterialTheme.colorScheme.tertiaryContainer
        VehicleMaintenanceStatuses.DueSoon -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
}

@Composable
private fun VehicleEditorDialog(
    vehicle: Vehicle?,
    inProgress: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSave: (
        Vehicle?,
        Int?,
        String,
        String,
        String?,
        String?,
        String,
        BigDecimal?,
        String?,
        String?,
        String?,
        String?,
        BigDecimal?
    ) -> Unit
) {
    var year by remember(vehicle) { mutableStateOf(vehicle?.year?.takeIf { it > 0 }?.toString() ?: "") }
    var make by remember(vehicle) { mutableStateOf(vehicle?.make ?: "") }
    var model by remember(vehicle) { mutableStateOf(vehicle?.model ?: "") }
    var trim by remember(vehicle) { mutableStateOf(vehicle?.trim ?: "") }
    var engine by remember(vehicle) { mutableStateOf(vehicle?.engine ?: "") }
    var fuelType by remember(vehicle) { mutableStateOf(vehicle?.fuelType ?: "gasoline") }
    var tank by remember(vehicle) { mutableStateOf(vehicle?.tankCapacityGallons?.toPlainString() ?: "") }
    var vin by remember(vehicle) { mutableStateOf(vehicle?.vin ?: "") }
    var plate by remember(vehicle) { mutableStateOf(vehicle?.licensePlate ?: "") }
    var state by remember(vehicle) { mutableStateOf(vehicle?.licenseState ?: "") }
    var purchaseDate by remember(vehicle) { mutableStateOf(vehicle?.purchaseDate ?: "") }
    var purchaseMiles by remember(vehicle) { mutableStateOf(vehicle?.purchaseOdometerMiles?.toPlainString() ?: "") }

    FormDialog(
        title = if (vehicle == null) "Add Vehicle" else "Edit Vehicle",
        inProgress = inProgress,
        errorMessage = errorMessage,
        onDismiss = onDismiss,
        onSave = {
            onSave(
                vehicle,
                year.toIntOrNull(),
                make,
                model,
                VehiclesPresentation.compactText(trim),
                VehiclesPresentation.compactText(engine),
                fuelType,
                VehiclesPresentation.parseDecimal(tank),
                VehiclesPresentation.compactText(vin),
                VehiclesPresentation.compactText(plate),
                VehiclesPresentation.compactText(state),
                VehiclesPresentation.compactText(purchaseDate),
                VehiclesPresentation.parseDecimal(purchaseMiles)
            )
        }
    ) {
        TextFieldRow("Year", year, { year = it }, KeyboardType.Number)
        TextFieldRow("Make", make, { make = it })
        TextFieldRow("Model", model, { model = it })
        TextFieldRow("Trim", trim, { trim = it })
        TextFieldRow("Engine", engine, { engine = it })
        TextFieldRow("Fuel type", fuelType, { fuelType = it })
        TextFieldRow("Tank capacity gallons", tank, { tank = it }, KeyboardType.Decimal)
        TextFieldRow("VIN", vin, { vin = it })
        TextFieldRow("License plate", plate, { plate = it })
        TextFieldRow("State", state, { state = it })
        TextFieldRow("Purchase date YYYY-MM-DD", purchaseDate, { purchaseDate = it })
        TextFieldRow("Purchase mileage", purchaseMiles, { purchaseMiles = it }, KeyboardType.Decimal)
    }
}

@Composable
private fun FuelEditorDialog(
    record: FuelRecord?,
    inProgress: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSave: (FuelRecord?, FuelRecordRequest) -> Unit
) {
    var filledAt by remember(record) { mutableStateOf(record?.filledAt ?: VehiclesPresentation.nowIsoString()) }
    var odometer by remember(record) { mutableStateOf(record?.odometerMiles?.toPlainString() ?: "") }
    var gallons by remember(record) { mutableStateOf(record?.gallons?.toPlainString() ?: "") }
    var price by remember(record) { mutableStateOf(record?.pricePerGallon?.toPlainString() ?: "") }
    var total by remember(record) { mutableStateOf(record?.totalCost?.toPlainString() ?: "") }
    var isFull by remember(record) { mutableStateOf(record?.isFullFill ?: true) }
    var context by remember(record) { mutableStateOf(record?.drivingContext ?: VehicleDrivingContexts.Normal) }
    var grade by remember(record) { mutableStateOf(record?.fuelGrade ?: "") }
    var station by remember(record) { mutableStateOf(record?.stationName ?: "") }
    var notes by remember(record) { mutableStateOf(record?.notes ?: "") }

    FormDialog(
        title = if (record == null) "Add Fuel" else "Edit Fuel",
        inProgress = inProgress,
        errorMessage = errorMessage,
        onDismiss = onDismiss,
        onSave = {
            onSave(
                record,
                VehiclesPresentation.buildFuelRequest(
                    filledAt = filledAt,
                    odometerMiles = VehiclesPresentation.parseDecimal(odometer) ?: BigDecimal.ZERO,
                    gallons = VehiclesPresentation.parseDecimal(gallons),
                    pricePerGallon = VehiclesPresentation.parseDecimal(price),
                    totalCost = VehiclesPresentation.parseDecimal(total),
                    isFullFill = isFull,
                    drivingContext = context,
                    fuelGrade = VehiclesPresentation.compactText(grade),
                    stationName = VehiclesPresentation.compactText(station),
                    notes = VehiclesPresentation.compactText(notes)
                )
            )
        }
    ) {
        Text("Enter any valid two of gallons, price per gallon, and total cost. RemiHub derives the third.")
        TextFieldRow("Filled at ISO date/time", filledAt, { filledAt = it })
        TextFieldRow("Odometer", odometer, { odometer = it }, KeyboardType.Decimal)
        TextFieldRow("Gallons", gallons, { gallons = it }, KeyboardType.Decimal)
        TextFieldRow("Price per gallon", price, { price = it }, KeyboardType.Decimal)
        TextFieldRow("Total cost", total, { total = it }, KeyboardType.Decimal)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Full fill", modifier = Modifier.weight(1f))
            Switch(checked = isFull, onCheckedChange = { isFull = it })
        }
        ContextChips(selected = context, onSelected = { context = it })
        TextFieldRow("Fuel grade", grade, { grade = it })
        TextFieldRow("Station", station, { station = it })
        TextFieldRow("Notes", notes, { notes = it })
    }
}

@Composable
private fun ContextChips(selected: String, onSelected: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(VehicleDrivingContexts.Normal, VehicleDrivingContexts.Towing, VehicleDrivingContexts.Mixed).forEach {
            FilterChip(
                selected = selected == it,
                onClick = { onSelected(it) },
                label = { Text(VehiclesPresentation.contextLabel(it)) }
            )
        }
    }
}

@Composable
private fun ScheduleEditorDialog(
    schedule: MaintenanceSchedule?,
    inProgress: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSave: (MaintenanceSchedule?, MaintenanceScheduleRequest) -> Unit
) {
    var name by remember(schedule) { mutableStateOf(schedule?.name ?: "") }
    var category by remember(schedule) { mutableStateOf(schedule?.category ?: "") }
    var description by remember(schedule) { mutableStateOf(schedule?.description ?: "") }
    var mileageInterval by remember(schedule) { mutableStateOf(schedule?.mileageIntervalMiles?.toPlainString() ?: "") }
    var timeInterval by remember(schedule) { mutableStateOf(schedule?.timeIntervalDays?.toString() ?: "") }
    var lastMileage by remember(schedule) { mutableStateOf(schedule?.lastServiceOdometerMiles?.toPlainString() ?: "") }
    var lastDate by remember(schedule) { mutableStateOf(schedule?.lastServiceDate ?: "") }
    var dueMiles by remember(schedule) { mutableStateOf(schedule?.dueSoonMiles?.toPlainString() ?: "500") }
    var dueDays by remember(schedule) { mutableStateOf(schedule?.dueSoonDays?.toString() ?: "14") }
    var overdueMiles by remember(schedule) { mutableStateOf(schedule?.overdueMiles?.toPlainString() ?: "500") }
    var overdueDays by remember(schedule) { mutableStateOf(schedule?.overdueDays?.toString() ?: "14") }

    FormDialog(
        title = if (schedule == null) "Add Schedule" else "Edit Schedule",
        inProgress = inProgress,
        errorMessage = errorMessage,
        onDismiss = onDismiss,
        onSave = {
            onSave(
                schedule,
                MaintenanceScheduleRequest(
                    name = name.trim(),
                    category = category.trim(),
                    description = VehiclesPresentation.compactText(description),
                    mileageIntervalMiles = VehiclesPresentation.parseDecimal(mileageInterval),
                    timeIntervalDays = VehiclesPresentation.parseInt(timeInterval),
                    lastServiceOdometerMiles = VehiclesPresentation.parseDecimal(lastMileage),
                    lastServiceDate = VehiclesPresentation.compactText(lastDate),
                    dueSoonMiles = VehiclesPresentation.parseDecimal(dueMiles),
                    dueSoonDays = VehiclesPresentation.parseInt(dueDays),
                    overdueMiles = VehiclesPresentation.parseDecimal(overdueMiles),
                    overdueDays = VehiclesPresentation.parseInt(overdueDays)
                )
            )
        }
    ) {
        Text("Mileage and time intervals are evaluated by the backend using whichever comes first.")
        TextFieldRow("Name", name, { name = it })
        TextFieldRow("Category", category, { category = it })
        TextFieldRow("Description", description, { description = it })
        TextFieldRow("Mileage interval", mileageInterval, { mileageInterval = it }, KeyboardType.Decimal)
        TextFieldRow("Time interval days", timeInterval, { timeInterval = it }, KeyboardType.Number)
        TextFieldRow("Last service mileage", lastMileage, { lastMileage = it }, KeyboardType.Decimal)
        TextFieldRow("Last service date YYYY-MM-DD", lastDate, { lastDate = it })
        TextFieldRow("Due soon miles", dueMiles, { dueMiles = it }, KeyboardType.Decimal)
        TextFieldRow("Due soon days", dueDays, { dueDays = it }, KeyboardType.Number)
        TextFieldRow("Overdue miles", overdueMiles, { overdueMiles = it }, KeyboardType.Decimal)
        TextFieldRow("Overdue days", overdueDays, { overdueDays = it }, KeyboardType.Number)
    }
}

@Composable
private fun MaintenanceEventEditorDialog(
    event: MaintenanceEvent?,
    schedules: List<MaintenanceSchedule>,
    inProgress: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSave: (MaintenanceEvent?, MaintenanceEventRequest) -> Unit
) {
    var scheduleId by remember(event) { mutableStateOf(event?.maintenanceScheduleId ?: "") }
    var performedAt by remember(event) { mutableStateOf(event?.performedAt ?: VehiclesPresentation.nowIsoString()) }
    var odometer by remember(event) { mutableStateOf(event?.odometerMiles?.toPlainString() ?: "") }
    var category by remember(event) { mutableStateOf(event?.category ?: "") }
    var action by remember(event) { mutableStateOf(event?.action ?: VehicleMaintenanceActions.Serviced) }
    var description by remember(event) { mutableStateOf(event?.description ?: "") }
    var cost by remember(event) { mutableStateOf(event?.cost?.toPlainString() ?: "") }
    var provider by remember(event) { mutableStateOf(event?.serviceProvider ?: "") }
    var notes by remember(event) { mutableStateOf(event?.notes ?: "") }

    FormDialog(
        title = if (event == null) "Record Maintenance" else "Edit Maintenance",
        inProgress = inProgress,
        errorMessage = errorMessage,
        onDismiss = onDismiss,
        onSave = {
            onSave(
                event,
                MaintenanceEventRequest(
                    maintenanceScheduleId = VehiclesPresentation.compactText(scheduleId),
                    performedAt = performedAt,
                    odometerMiles = VehiclesPresentation.parseDecimal(odometer),
                    category = category.trim(),
                    action = action,
                    description = description.trim(),
                    cost = VehiclesPresentation.parseDecimal(cost),
                    serviceProvider = VehiclesPresentation.compactText(provider),
                    notes = VehiclesPresentation.compactText(notes)
                )
            )
        }
    ) {
        ScheduleSelector(scheduleId, schedules, onSelected = { scheduleId = it })
        TextFieldRow("Performed at ISO date/time", performedAt, { performedAt = it })
        TextFieldRow("Odometer", odometer, { odometer = it }, KeyboardType.Decimal)
        TextFieldRow("Category", category, { category = it })
        ActionChips(selected = action, onSelected = { action = it })
        TextFieldRow("Description", description, { description = it })
        TextFieldRow("Cost", cost, { cost = it }, KeyboardType.Decimal)
        TextFieldRow("Provider", provider, { provider = it })
        TextFieldRow("Notes", notes, { notes = it })
    }
}

@Composable
private fun ScheduleSelector(
    selectedId: String,
    schedules: List<MaintenanceSchedule>,
    onSelected: (String) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    val label = schedules.firstOrNull { it.id == selectedId }?.name ?: "No linked schedule"
    Box {
        OutlinedButton(onClick = { open = true }) {
            Text(label)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("No linked schedule") }, onClick = {
                open = false
                onSelected("")
            })
            schedules.forEach { schedule ->
                DropdownMenuItem(text = { Text(schedule.name) }, onClick = {
                    open = false
                    onSelected(schedule.id)
                })
            }
        }
    }
}

@Composable
private fun ActionChips(selected: String, onSelected: (String) -> Unit) {
    val actions = listOf(
        VehicleMaintenanceActions.Replaced,
        VehicleMaintenanceActions.Serviced,
        VehicleMaintenanceActions.Inspected,
        VehicleMaintenanceActions.Rotated,
        VehicleMaintenanceActions.Repaired,
        VehicleMaintenanceActions.Other
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        actions.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { action ->
                    FilterChip(
                        selected = selected == action,
                        onClick = { onSelected(action) },
                        label = { Text(VehiclesPresentation.actionLabel(action)) }
                    )
                }
            }
        }
    }
}

@Composable
private fun OdometerDialog(
    currentOdometer: OdometerObservation?,
    inProgress: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSave: (BigDecimal?, String) -> Unit
) {
    var odometer by remember(currentOdometer) { mutableStateOf(currentOdometer?.odometerMiles?.toPlainString() ?: "") }
    var observedAt by remember { mutableStateOf(VehiclesPresentation.nowIsoString()) }
    FormDialog(
        title = "Record Odometer",
        inProgress = inProgress,
        errorMessage = errorMessage,
        onDismiss = onDismiss,
        onSave = { onSave(VehiclesPresentation.parseDecimal(odometer), observedAt) }
    ) {
        Text("This records a manual odometer observation instead of editing vehicle mileage directly.")
        TextFieldRow("Odometer", odometer, { odometer = it }, KeyboardType.Decimal)
        TextFieldRow("Observed at ISO date/time", observedAt, { observedAt = it })
    }
}

@Composable
private fun ArchivedVehiclesDialog(
    vehicles: List<Vehicle>,
    loading: Boolean,
    inProgress: Boolean,
    onDismiss: () -> Unit,
    onRestore: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Archived Vehicles") },
        text = {
            ArchivedList(loading, vehicles, emptyMessage = "No archived vehicles.") { vehicle ->
                ArchivedRow(
                    title = VehiclesPresentation.vehicleName(vehicle),
                    subtitle = "Hidden from the active vehicle selector",
                    inProgress = inProgress,
                    onRestore = { onRestore(vehicle.id) }
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun ArchivedSchedulesDialog(
    schedules: List<MaintenanceSchedule>,
    loading: Boolean,
    inProgress: Boolean,
    onDismiss: () -> Unit,
    onRestore: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Archived Schedules") },
        text = {
            ArchivedList(loading, schedules, emptyMessage = "No archived maintenance schedules.") { schedule ->
                ArchivedRow(
                    title = schedule.name,
                    subtitle = VehiclesPresentation.scheduleCadence(schedule),
                    inProgress = inProgress,
                    onRestore = { onRestore(schedule.id) }
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun <T> ArchivedList(
    loading: Boolean,
    items: List<T>,
    emptyMessage: String,
    row: @Composable (T) -> Unit
) {
    Column(
        modifier = Modifier
            .height(320.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when {
            loading -> LoadingPanel("Loading archived items")
            items.isEmpty() -> Text(emptyMessage)
            else -> items.forEach { row(it) }
        }
    }
}

@Composable
private fun ArchivedRow(
    title: String,
    subtitle: String,
    inProgress: Boolean,
    onRestore: () -> Unit
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall)
            }
            Button(onClick = onRestore, enabled = !inProgress) {
                Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Restore")
            }
        }
    }
}

@Composable
private fun FormDialog(
    title: String,
    inProgress: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    content: @Composable () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!inProgress) onDismiss() },
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier
                    .height(460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                errorMessage?.let {
                    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(8.dp)) {
                        Text(it, modifier = Modifier.padding(10.dp))
                    }
                }
                content()
            }
        },
        confirmButton = {
            Button(onClick = onSave, enabled = !inProgress) {
                Text(if (inProgress) "Saving" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !inProgress) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun TextFieldRow(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    keyboardType: KeyboardType = KeyboardType.Text
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = Modifier.fillMaxWidth()
    )
}
