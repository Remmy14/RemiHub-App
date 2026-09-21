package com.alex.remihub.vehicles

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class VehiclesViewModelTest {
    @Test
    fun zeroVehicleStateCanCreateFirstVehicleAndShowDashboard() {
        val repository = RecordingVehiclesDataSource(activeVehicles = mutableListOf())
        val viewModel = vehiclesViewModel(repository)

        assertFalse(viewModel.uiState.value.hasVehicles)

        viewModel.saveVehicle(
            existing = null,
            year = 2024,
            make = "Toyota",
            model = "Tacoma",
            trim = null,
            engine = null,
            fuelType = "gasoline",
            tankCapacityGallons = null,
            vin = null,
            licensePlate = null,
            licenseState = null,
            purchaseDate = null,
            purchaseOdometerMiles = BigDecimal("100")
        )

        val state = viewModel.uiState.value
        assertTrue(state.hasVehicles)
        assertEquals("created-1", state.selectedVehicleId)
        assertEquals(VehiclesTab.Dashboard, state.selectedTab)
    }

    @Test
    fun activeSelectorExcludesArchivedUntilManagementLoad() {
        val repository = RecordingVehiclesDataSource(
            activeVehicles = mutableListOf(vehicle("active-1", active = true)),
            archivedVehicles = mutableListOf(vehicle("archived-1", active = false))
        )
        val viewModel = vehiclesViewModel(repository)

        assertEquals(listOf("active-1"), viewModel.uiState.value.vehicles.map { it.id })
        assertTrue(viewModel.uiState.value.archivedVehicles.isEmpty())

        viewModel.loadArchivedVehicles()

        assertEquals(listOf(false, true), repository.vehicleListIncludeArchivedCalls)
        assertEquals(listOf("archived-1"), viewModel.uiState.value.archivedVehicles.map { it.id })
    }

    @Test
    fun archivingSelectedVehicleRefreshesActiveListAndKeepsArchivedReachable() {
        val repository = RecordingVehiclesDataSource(
            activeVehicles = mutableListOf(
                vehicle("active-1", active = true),
                vehicle("active-2", active = true)
            )
        )
        val viewModel = vehiclesViewModel(repository)

        viewModel.loadArchivedVehicles()
        viewModel.archiveSelectedVehicle()

        val state = viewModel.uiState.value
        assertEquals(listOf("active-2"), state.vehicles.map { it.id })
        assertEquals("active-2", state.selectedVehicleId)
        assertEquals(listOf("active-1"), state.archivedVehicles.map { it.id })
    }

    @Test
    fun archivedSchedulesAreLoadedOnlyThroughManagementAndRestored() {
        val repository = RecordingVehiclesDataSource(
            activeVehicles = mutableListOf(vehicle("active-1", active = true)),
            activeSchedules = mutableListOf(schedule("schedule-active", active = true)),
            archivedSchedules = mutableListOf(schedule("schedule-archived", active = false))
        )
        val viewModel = vehiclesViewModel(repository)

        assertEquals(listOf("schedule-active"), viewModel.uiState.value.maintenanceSchedules.map { it.id })
        assertTrue(viewModel.uiState.value.archivedMaintenanceSchedules.isEmpty())

        viewModel.loadArchivedSchedules()
        assertEquals(listOf("schedule-archived"), viewModel.uiState.value.archivedMaintenanceSchedules.map { it.id })

        viewModel.restoreSchedule("schedule-archived")

        assertTrue(repository.scheduleListIncludeArchivedCalls.contains(true))
        assertEquals(listOf("schedule-active", "schedule-archived"), viewModel.uiState.value.maintenanceSchedules.map { it.id })
        assertTrue(viewModel.uiState.value.archivedMaintenanceSchedules.isEmpty())
    }

    @Test
    fun manualOdometerUsesObservationMutationAndRefreshesSummary() {
        val repository = RecordingVehiclesDataSource(
            activeVehicles = mutableListOf(vehicle("active-1", active = true))
        )
        val viewModel = vehiclesViewModel(repository)

        viewModel.saveOdometer(BigDecimal("13000.5"), "2026-09-21T10:00:00Z")

        assertEquals(
            ManualOdometerObservationCreateRequest(BigDecimal("13000.5"), "2026-09-21T10:00:00Z"),
            repository.odometerRequests.single()
        )
        assertEquals(BigDecimal("13000.5"), viewModel.uiState.value.summary!!.currentOdometer!!.odometerMiles)
    }

    private fun vehiclesViewModel(repository: RecordingVehiclesDataSource): VehiclesViewModel {
        return VehiclesViewModel(
            repository = repository,
            coroutineScope = CoroutineScope(Dispatchers.Unconfined)
        )
    }

    private class RecordingVehiclesDataSource(
        private val activeVehicles: MutableList<Vehicle> = mutableListOf(vehicle("active-1", active = true)),
        private val archivedVehicles: MutableList<Vehicle> = mutableListOf(),
        private val activeSchedules: MutableList<MaintenanceSchedule> = mutableListOf(),
        private val archivedSchedules: MutableList<MaintenanceSchedule> = mutableListOf()
    ) : VehiclesDataSource {
        val vehicleListIncludeArchivedCalls = mutableListOf<Boolean>()
        val scheduleListIncludeArchivedCalls = mutableListOf<Boolean>()
        val odometerRequests = mutableListOf<ManualOdometerObservationCreateRequest>()
        private var currentOdometer = BigDecimal("10000")

        override suspend fun listVehicles(includeArchived: Boolean): List<Vehicle> {
            vehicleListIncludeArchivedCalls += includeArchived
            return if (includeArchived) activeVehicles + archivedVehicles else activeVehicles
        }

        override suspend fun createVehicle(request: VehicleCreateRequest): Vehicle {
            val vehicle = vehicle(
                id = "created-1",
                active = true,
                year = request.year,
                make = request.make,
                model = request.model
            )
            activeVehicles += vehicle
            currentOdometer = request.purchaseOdometerMiles ?: currentOdometer
            return vehicle
        }

        override suspend fun updateVehicle(vehicleId: String, request: VehicleUpdateRequest): Vehicle {
            return activeVehicles.first { it.id == vehicleId }
        }

        override suspend fun archiveVehicle(vehicleId: String): Vehicle {
            val vehicle = activeVehicles.first { it.id == vehicleId }
            activeVehicles.remove(vehicle)
            val archived = vehicle.copy(active = false)
            archivedVehicles += archived
            return archived
        }

        override suspend fun restoreVehicle(vehicleId: String): Vehicle {
            val vehicle = archivedVehicles.first { it.id == vehicleId }
            archivedVehicles.remove(vehicle)
            val restored = vehicle.copy(active = true)
            activeVehicles += restored
            return restored
        }

        override suspend fun createManualOdometerObservation(
            vehicleId: String,
            request: ManualOdometerObservationCreateRequest
        ): OdometerObservation {
            odometerRequests += request
            currentOdometer = request.odometerMiles
            return odometer(vehicleId, currentOdometer)
        }

        override suspend fun listFuelRecords(vehicleId: String): List<FuelRecord> = emptyList()

        override suspend fun createFuelRecord(vehicleId: String, request: FuelRecordRequest): FuelRecord = FuelRecord()

        override suspend fun updateFuelRecord(
            vehicleId: String,
            fuelRecordId: String,
            request: FuelRecordRequest
        ): FuelRecord = FuelRecord(id = fuelRecordId)

        override suspend fun listMaintenanceSchedules(
            vehicleId: String,
            includeArchived: Boolean
        ): List<MaintenanceSchedule> {
            scheduleListIncludeArchivedCalls += includeArchived
            return if (includeArchived) activeSchedules + archivedSchedules else activeSchedules
        }

        override suspend fun createMaintenanceSchedule(
            vehicleId: String,
            request: MaintenanceScheduleRequest
        ): MaintenanceSchedule = schedule("created-schedule", active = true)

        override suspend fun updateMaintenanceSchedule(
            vehicleId: String,
            scheduleId: String,
            request: MaintenanceScheduleRequest
        ): MaintenanceSchedule = activeSchedules.first { it.id == scheduleId }

        override suspend fun archiveMaintenanceSchedule(vehicleId: String, scheduleId: String): MaintenanceSchedule {
            val schedule = activeSchedules.first { it.id == scheduleId }
            activeSchedules.remove(schedule)
            val archived = schedule.copy(active = false)
            archivedSchedules += archived
            return archived
        }

        override suspend fun restoreMaintenanceSchedule(vehicleId: String, scheduleId: String): MaintenanceSchedule {
            val schedule = archivedSchedules.first { it.id == scheduleId }
            archivedSchedules.remove(schedule)
            val restored = schedule.copy(active = true)
            activeSchedules += restored
            return restored
        }

        override suspend fun listMaintenanceEvents(vehicleId: String): List<MaintenanceEvent> = emptyList()

        override suspend fun createMaintenanceEvent(
            vehicleId: String,
            request: MaintenanceEventRequest
        ): MaintenanceEvent = MaintenanceEvent()

        override suspend fun updateMaintenanceEvent(
            vehicleId: String,
            eventId: String,
            request: MaintenanceEventRequest
        ): MaintenanceEvent = MaintenanceEvent(id = eventId)

        override suspend fun getVehicleSummary(vehicleId: String): VehicleSummary {
            val vehicle = activeVehicles.firstOrNull { it.id == vehicleId }
                ?: archivedVehicles.firstOrNull { it.id == vehicleId }
                ?: Vehicle(id = vehicleId)
            return VehicleSummary(
                vehicle = vehicle,
                currentOdometer = odometer(vehicleId, currentOdometer),
                upcomingMaintenance = activeSchedules.map {
                    MaintenanceStatus(
                        scheduleId = it.id,
                        name = it.name,
                        category = it.category,
                        status = VehicleMaintenanceStatuses.Ok
                    )
                }
            )
        }

        override fun userMessage(throwable: Throwable): String {
            return throwable.message ?: "Unexpected Vehicles error"
        }
    }

    companion object {
        private fun vehicle(
            id: String,
            active: Boolean,
            year: Int = 2024,
            make: String = "Toyota",
            model: String = "Tacoma"
        ): Vehicle {
            return Vehicle(
                id = id,
                userId = "user-1",
                year = year,
                make = make,
                model = model,
                fuelType = "gasoline",
                active = active
            )
        }

        private fun schedule(id: String, active: Boolean): MaintenanceSchedule {
            return MaintenanceSchedule(
                id = id,
                vehicleId = "active-1",
                name = "Oil",
                category = "engine",
                mileageIntervalMiles = BigDecimal("5000"),
                active = active
            )
        }

        private fun odometer(vehicleId: String, miles: BigDecimal): OdometerObservation {
            return OdometerObservation(
                id = "odometer",
                vehicleId = vehicleId,
                odometerMiles = miles,
                observedAt = "2026-09-21T10:00:00Z",
                source = "MANUAL"
            )
        }
    }
}
