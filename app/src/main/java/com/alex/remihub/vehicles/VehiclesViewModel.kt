package com.alex.remihub.vehicles

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal

enum class VehiclesTab {
    Dashboard,
    Fuel,
    Maintenance,
    Vehicle
}

data class VehiclesUiState(
    val vehicles: List<Vehicle> = emptyList(),
    val selectedVehicleId: String? = null,
    val summary: VehicleSummary? = null,
    val fuelRecords: List<FuelRecord> = emptyList(),
    val maintenanceSchedules: List<MaintenanceSchedule> = emptyList(),
    val maintenanceEvents: List<MaintenanceEvent> = emptyList(),
    val archivedVehicles: List<Vehicle> = emptyList(),
    val archivedMaintenanceSchedules: List<MaintenanceSchedule> = emptyList(),
    val selectedTab: VehiclesTab = VehiclesTab.Dashboard,
    val isInitialLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isArchivedVehiclesOpen: Boolean = false,
    val isArchivedVehiclesLoading: Boolean = false,
    val isArchivedSchedulesOpen: Boolean = false,
    val isArchivedSchedulesLoading: Boolean = false,
    val editingVehicle: Vehicle? = null,
    val editingFuelRecord: FuelRecord? = null,
    val editingSchedule: MaintenanceSchedule? = null,
    val editingMaintenanceEvent: MaintenanceEvent? = null,
    val editingOdometer: Boolean = false,
    val mutationInProgress: String? = null,
    val dialogErrorMessage: String? = null,
    val errorMessage: String? = null,
    val successMessage: String? = null
) {
    val selectedVehicle: Vehicle?
        get() = vehicles.firstOrNull { it.id == selectedVehicleId }

    val hasVehicles: Boolean
        get() = vehicles.isNotEmpty()
}

class VehiclesViewModel(
    private val repository: VehiclesDataSource = VehiclesRepository(),
    private val coroutineScope: CoroutineScope? = null
) : ViewModel() {
    private val _uiState = MutableStateFlow(VehiclesUiState())
    val uiState: StateFlow<VehiclesUiState> = _uiState.asStateFlow()
    private val mutationGate = VehiclesMutationGate()

    init {
        refresh(initial = true)
    }

    fun refresh(initial: Boolean = false) {
        launch {
            _uiState.value = _uiState.value.copy(
                isInitialLoading = initial,
                isRefreshing = !initial,
                errorMessage = null
            )
            try {
                reloadActiveState(preferredVehicleId = _uiState.value.selectedVehicleId)
                _uiState.value = _uiState.value.copy(
                    isInitialLoading = false,
                    isRefreshing = false
                )
            } catch (throwable: Throwable) {
                _uiState.value = _uiState.value.copy(
                    isInitialLoading = false,
                    isRefreshing = false,
                    errorMessage = repository.userMessage(throwable)
                )
            }
        }
    }

    fun selectTab(tab: VehiclesTab) {
        _uiState.value = _uiState.value.copy(
            selectedTab = tab,
            errorMessage = null,
            successMessage = null
        )
    }

    fun selectVehicle(vehicleId: String) {
        if (_uiState.value.vehicles.none { it.id == vehicleId }) return
        _uiState.value = _uiState.value.copy(selectedVehicleId = vehicleId)
        refreshSelectedVehicle()
    }

    fun editVehicle(vehicle: Vehicle?) {
        _uiState.value = _uiState.value.copy(editingVehicle = vehicle, dialogErrorMessage = null)
    }

    fun editFuel(record: FuelRecord?) {
        _uiState.value = _uiState.value.copy(editingFuelRecord = record ?: FuelRecord(), dialogErrorMessage = null)
    }

    fun editSchedule(schedule: MaintenanceSchedule?) {
        _uiState.value = _uiState.value.copy(editingSchedule = schedule ?: MaintenanceSchedule(), dialogErrorMessage = null)
    }

    fun editMaintenanceEvent(event: MaintenanceEvent?) {
        _uiState.value = _uiState.value.copy(
            editingMaintenanceEvent = event ?: MaintenanceEvent(),
            dialogErrorMessage = null
        )
    }

    fun editOdometer() {
        _uiState.value = _uiState.value.copy(editingOdometer = true, dialogErrorMessage = null)
    }

    fun closeDialog() {
        _uiState.value = _uiState.value.copy(
            editingVehicle = null,
            editingFuelRecord = null,
            editingSchedule = null,
            editingMaintenanceEvent = null,
            editingOdometer = false,
            dialogErrorMessage = null
        )
    }

    fun loadArchivedVehicles() {
        launch {
            _uiState.value = _uiState.value.copy(
                isArchivedVehiclesOpen = true,
                isArchivedVehiclesLoading = true,
                errorMessage = null
            )
            try {
                val archived = repository.listVehicles(includeArchived = true)
                    .filterNot { it.active }
                _uiState.value = _uiState.value.copy(
                    archivedVehicles = archived,
                    isArchivedVehiclesLoading = false
                )
            } catch (throwable: Throwable) {
                _uiState.value = _uiState.value.copy(
                    isArchivedVehiclesLoading = false,
                    errorMessage = repository.userMessage(throwable)
                )
            }
        }
    }

    fun closeArchivedVehicles() {
        _uiState.value = _uiState.value.copy(isArchivedVehiclesOpen = false)
    }

    fun loadArchivedSchedules() {
        val vehicleId = _uiState.value.selectedVehicleId ?: return
        launch {
            _uiState.value = _uiState.value.copy(
                isArchivedSchedulesOpen = true,
                isArchivedSchedulesLoading = true,
                errorMessage = null
            )
            try {
                val archived = repository.listMaintenanceSchedules(vehicleId, includeArchived = true)
                    .filterNot { it.active }
                _uiState.value = _uiState.value.copy(
                    archivedMaintenanceSchedules = archived,
                    isArchivedSchedulesLoading = false
                )
            } catch (throwable: Throwable) {
                _uiState.value = _uiState.value.copy(
                    isArchivedSchedulesLoading = false,
                    errorMessage = repository.userMessage(throwable)
                )
            }
        }
    }

    fun closeArchivedSchedules() {
        _uiState.value = _uiState.value.copy(isArchivedSchedulesOpen = false)
    }

    fun saveVehicle(
        existing: Vehicle?,
        year: Int?,
        make: String,
        model: String,
        trim: String?,
        engine: String?,
        fuelType: String,
        tankCapacityGallons: BigDecimal?,
        vin: String?,
        licensePlate: String?,
        licenseState: String?,
        purchaseDate: String?,
        purchaseOdometerMiles: BigDecimal?
    ) {
        if (year == null || year !in 1886..3000 || make.isBlank() || model.isBlank() || fuelType.isBlank()) {
            _uiState.value = _uiState.value.copy(dialogErrorMessage = "Year, make, model, and fuel type are required.")
            return
        }
        val key = if (existing?.id.isNullOrBlank()) VehiclesMutationKeys.VehicleCreate else VehiclesMutationKeys.VehicleUpdate
        mutate(key) {
            val vehicle = if (existing?.id.isNullOrBlank()) {
                repository.createVehicle(
                    VehicleCreateRequest(
                        year = year,
                        make = make.trim(),
                        model = model.trim(),
                        trim = trim,
                        engine = engine,
                        fuelType = fuelType.trim(),
                        tankCapacityGallons = tankCapacityGallons,
                        vin = vin,
                        licensePlate = licensePlate,
                        licenseState = licenseState,
                        purchaseDate = purchaseDate,
                        purchaseOdometerMiles = purchaseOdometerMiles
                    )
                )
            } else {
                val vehicleId = requireNotNull(existing).id
                repository.updateVehicle(
                    vehicleId,
                    VehicleUpdateRequest(
                        year = year,
                        make = make.trim(),
                        model = model.trim(),
                        trim = trim,
                        engine = engine,
                        fuelType = fuelType.trim(),
                        tankCapacityGallons = tankCapacityGallons,
                        vin = vin,
                        licensePlate = licensePlate,
                        licenseState = licenseState,
                        purchaseDate = purchaseDate,
                        purchaseOdometerMiles = purchaseOdometerMiles
                    )
                )
            }
            _uiState.value = _uiState.value.copy(
                editingVehicle = null,
                selectedVehicleId = vehicle.id,
                selectedTab = VehiclesTab.Dashboard,
                successMessage = if (existing?.id.isNullOrBlank()) "Vehicle added." else "Vehicle updated."
            )
            reloadActiveState(preferredVehicleId = vehicle.id)
        }
    }

    fun archiveSelectedVehicle() {
        val vehicleId = _uiState.value.selectedVehicleId ?: return
        mutate(VehiclesMutationKeys.VehicleArchive) {
            repository.archiveVehicle(vehicleId)
            reloadActiveState(preferredVehicleId = null)
            if (_uiState.value.isArchivedVehiclesOpen) {
                refreshArchivedVehicles()
            }
            _uiState.value = _uiState.value.copy(successMessage = "Vehicle archived.")
        }
    }

    fun restoreVehicle(vehicleId: String) {
        mutate(VehiclesMutationKeys.VehicleRestore) {
            repository.restoreVehicle(vehicleId)
            reloadActiveState(preferredVehicleId = vehicleId)
            refreshArchivedVehicles()
            _uiState.value = _uiState.value.copy(successMessage = "Vehicle restored.")
        }
    }

    fun saveFuel(record: FuelRecord?, request: FuelRecordRequest) {
        val vehicleId = _uiState.value.selectedVehicleId ?: return
        if (request.odometerMiles == null || request.filledAt.isNullOrBlank()) {
            _uiState.value = _uiState.value.copy(dialogErrorMessage = "Date/time and odometer are required.")
            return
        }
        if (VehiclesPresentation.amountFieldCount(request.gallons, request.pricePerGallon, request.totalCost) < 2) {
            _uiState.value = _uiState.value.copy(
                dialogErrorMessage = "Enter any two of gallons, price per gallon, and total cost."
            )
            return
        }
        mutate(VehiclesMutationKeys.Fuel) {
            if (record?.id.isNullOrBlank()) {
                repository.createFuelRecord(vehicleId, request)
            } else {
                val fuelRecordId = requireNotNull(record).id
                repository.updateFuelRecord(vehicleId, fuelRecordId, request)
            }
            _uiState.value = _uiState.value.copy(editingFuelRecord = null, successMessage = "Fuel record saved.")
            reloadSelectedVehicle(vehicleId)
        }
    }

    fun saveSchedule(schedule: MaintenanceSchedule?, request: MaintenanceScheduleRequest) {
        val vehicleId = _uiState.value.selectedVehicleId ?: return
        if (request.name.isNullOrBlank() || request.category.isNullOrBlank()) {
            _uiState.value = _uiState.value.copy(dialogErrorMessage = "Schedule name and category are required.")
            return
        }
        if (request.mileageIntervalMiles == null && request.timeIntervalDays == null) {
            _uiState.value = _uiState.value.copy(dialogErrorMessage = "Add a mileage interval, time interval, or both.")
            return
        }
        mutate(VehiclesMutationKeys.Schedule) {
            if (schedule?.id.isNullOrBlank()) {
                repository.createMaintenanceSchedule(vehicleId, request)
            } else {
                val scheduleId = requireNotNull(schedule).id
                repository.updateMaintenanceSchedule(vehicleId, scheduleId, request)
            }
            _uiState.value = _uiState.value.copy(editingSchedule = null, successMessage = "Maintenance schedule saved.")
            reloadSelectedVehicle(vehicleId)
        }
    }

    fun archiveSchedule(scheduleId: String) {
        val vehicleId = _uiState.value.selectedVehicleId ?: return
        mutate(VehiclesMutationKeys.ScheduleArchive) {
            repository.archiveMaintenanceSchedule(vehicleId, scheduleId)
            reloadSelectedVehicle(vehicleId)
            if (_uiState.value.isArchivedSchedulesOpen) {
                refreshArchivedSchedules(vehicleId)
            }
            _uiState.value = _uiState.value.copy(successMessage = "Maintenance schedule archived.")
        }
    }

    fun restoreSchedule(scheduleId: String) {
        val vehicleId = _uiState.value.selectedVehicleId ?: return
        mutate(VehiclesMutationKeys.ScheduleRestore) {
            repository.restoreMaintenanceSchedule(vehicleId, scheduleId)
            reloadSelectedVehicle(vehicleId)
            refreshArchivedSchedules(vehicleId)
            _uiState.value = _uiState.value.copy(successMessage = "Maintenance schedule restored.")
        }
    }

    fun saveMaintenanceEvent(event: MaintenanceEvent?, request: MaintenanceEventRequest) {
        val vehicleId = _uiState.value.selectedVehicleId ?: return
        if (request.performedAt.isNullOrBlank() || request.odometerMiles == null ||
            request.category.isNullOrBlank() || request.action.isNullOrBlank() || request.description.isNullOrBlank()
        ) {
            _uiState.value = _uiState.value.copy(
                dialogErrorMessage = "Date/time, odometer, category, action, and description are required."
            )
            return
        }
        mutate(VehiclesMutationKeys.MaintenanceEvent) {
            if (event?.id.isNullOrBlank()) {
                repository.createMaintenanceEvent(vehicleId, request)
            } else {
                val eventId = requireNotNull(event).id
                repository.updateMaintenanceEvent(vehicleId, eventId, request)
            }
            _uiState.value = _uiState.value.copy(
                editingMaintenanceEvent = null,
                successMessage = "Maintenance event saved."
            )
            reloadSelectedVehicle(vehicleId)
        }
    }

    fun saveOdometer(odometerMiles: BigDecimal?, observedAt: String) {
        val vehicleId = _uiState.value.selectedVehicleId ?: return
        if (odometerMiles == null || observedAt.isBlank()) {
            _uiState.value = _uiState.value.copy(dialogErrorMessage = "Odometer and date/time are required.")
            return
        }
        mutate(VehiclesMutationKeys.Odometer) {
            repository.createManualOdometerObservation(
                vehicleId,
                ManualOdometerObservationCreateRequest(odometerMiles, observedAt)
            )
            _uiState.value = _uiState.value.copy(editingOdometer = false, successMessage = "Odometer recorded.")
            reloadSelectedVehicle(vehicleId)
        }
    }

    private suspend fun reloadActiveState(preferredVehicleId: String?) {
        val activeVehicles = repository.listVehicles(includeArchived = false)
        val selectedId = preferredVehicleId
            ?.takeIf { id -> activeVehicles.any { it.id == id } }
            ?: activeVehicles.firstOrNull()?.id
        _uiState.update {
            it.copy(
                vehicles = activeVehicles,
                selectedVehicleId = selectedId,
                summary = null,
                fuelRecords = emptyList(),
                maintenanceSchedules = emptyList(),
                maintenanceEvents = emptyList()
            )
        }
        if (selectedId != null) {
            reloadSelectedVehicle(selectedId)
        }
    }

    private fun refreshSelectedVehicle() {
        val vehicleId = _uiState.value.selectedVehicleId ?: return
        launch {
            _uiState.value = _uiState.value.copy(isRefreshing = true, errorMessage = null)
            try {
                reloadSelectedVehicle(vehicleId)
                _uiState.value = _uiState.value.copy(isRefreshing = false)
            } catch (throwable: Throwable) {
                _uiState.value = _uiState.value.copy(
                    isRefreshing = false,
                    errorMessage = repository.userMessage(throwable)
                )
            }
        }
    }

    private suspend fun reloadSelectedVehicle(vehicleId: String) {
        val summary = repository.getVehicleSummary(vehicleId)
        val fuelRecords = repository.listFuelRecords(vehicleId)
        val schedules = repository.listMaintenanceSchedules(vehicleId, includeArchived = false)
        val events = repository.listMaintenanceEvents(vehicleId)
        _uiState.update { state ->
            state.copy(
                summary = summary,
                fuelRecords = fuelRecords,
                maintenanceSchedules = schedules,
                maintenanceEvents = events
            )
        }
    }

    private suspend fun refreshArchivedVehicles() {
        val archived = repository.listVehicles(includeArchived = true).filterNot { it.active }
        _uiState.value = _uiState.value.copy(archivedVehicles = archived)
    }

    private suspend fun refreshArchivedSchedules(vehicleId: String) {
        val archived = repository.listMaintenanceSchedules(vehicleId, includeArchived = true).filterNot { it.active }
        _uiState.value = _uiState.value.copy(archivedMaintenanceSchedules = archived)
    }

    private fun mutate(key: String, operation: suspend () -> Unit) {
        if (_uiState.value.mutationInProgress != null || !mutationGate.tryStart(key)) {
            _uiState.value = _uiState.value.copy(errorMessage = "A Vehicles update is still finishing.")
            return
        }
        _uiState.value = _uiState.value.copy(
            mutationInProgress = key,
            dialogErrorMessage = null,
            errorMessage = null,
            successMessage = null
        )
        launch {
            try {
                operation()
            } catch (throwable: Throwable) {
                _uiState.value = _uiState.value.copy(
                    dialogErrorMessage = repository.userMessage(throwable),
                    errorMessage = repository.userMessage(throwable)
                )
            } finally {
                mutationGate.finish(key)
                _uiState.value = _uiState.value.copy(mutationInProgress = null)
            }
        }
    }

    private fun launch(block: suspend () -> Unit) {
        val scope = coroutineScope ?: viewModelScope
        scope.launch { block() }
    }
}
