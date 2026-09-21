package com.alex.remihub.vehicles

import com.alex.remihub.common.RetrofitClient
import com.google.gson.Gson
import retrofit2.HttpException
import java.io.IOException

interface VehiclesDataSource {
    suspend fun listVehicles(includeArchived: Boolean = false): List<Vehicle>
    suspend fun createVehicle(request: VehicleCreateRequest): Vehicle
    suspend fun updateVehicle(vehicleId: String, request: VehicleUpdateRequest): Vehicle
    suspend fun archiveVehicle(vehicleId: String): Vehicle
    suspend fun restoreVehicle(vehicleId: String): Vehicle
    suspend fun createManualOdometerObservation(
        vehicleId: String,
        request: ManualOdometerObservationCreateRequest
    ): OdometerObservation
    suspend fun listFuelRecords(vehicleId: String): List<FuelRecord>
    suspend fun createFuelRecord(vehicleId: String, request: FuelRecordRequest): FuelRecord
    suspend fun updateFuelRecord(vehicleId: String, fuelRecordId: String, request: FuelRecordRequest): FuelRecord
    suspend fun listMaintenanceSchedules(vehicleId: String, includeArchived: Boolean = false): List<MaintenanceSchedule>
    suspend fun createMaintenanceSchedule(vehicleId: String, request: MaintenanceScheduleRequest): MaintenanceSchedule
    suspend fun updateMaintenanceSchedule(
        vehicleId: String,
        scheduleId: String,
        request: MaintenanceScheduleRequest
    ): MaintenanceSchedule
    suspend fun archiveMaintenanceSchedule(vehicleId: String, scheduleId: String): MaintenanceSchedule
    suspend fun restoreMaintenanceSchedule(vehicleId: String, scheduleId: String): MaintenanceSchedule
    suspend fun listMaintenanceEvents(vehicleId: String): List<MaintenanceEvent>
    suspend fun createMaintenanceEvent(vehicleId: String, request: MaintenanceEventRequest): MaintenanceEvent
    suspend fun updateMaintenanceEvent(vehicleId: String, eventId: String, request: MaintenanceEventRequest): MaintenanceEvent
    suspend fun getVehicleSummary(vehicleId: String): VehicleSummary
    fun userMessage(throwable: Throwable): String
}

class VehiclesRepository(
    private val service: VehiclesService = RetrofitClient.vehiclesService,
    private val gson: Gson = Gson()
) : VehiclesDataSource {
    override suspend fun listVehicles(includeArchived: Boolean): List<Vehicle> {
        return service.listVehicles(includeArchived).data
    }

    override suspend fun createVehicle(request: VehicleCreateRequest): Vehicle {
        return service.createVehicle(request).data
    }

    override suspend fun updateVehicle(vehicleId: String, request: VehicleUpdateRequest): Vehicle {
        return service.updateVehicle(vehicleId, request).data
    }

    override suspend fun archiveVehicle(vehicleId: String): Vehicle {
        return service.archiveVehicle(vehicleId).data
    }

    override suspend fun restoreVehicle(vehicleId: String): Vehicle {
        return service.restoreVehicle(vehicleId).data
    }

    override suspend fun createManualOdometerObservation(
        vehicleId: String,
        request: ManualOdometerObservationCreateRequest
    ): OdometerObservation {
        return service.createManualOdometerObservation(vehicleId, request).data
    }

    override suspend fun listFuelRecords(vehicleId: String): List<FuelRecord> {
        return service.listFuelRecords(vehicleId).data
    }

    override suspend fun createFuelRecord(vehicleId: String, request: FuelRecordRequest): FuelRecord {
        return service.createFuelRecord(vehicleId, request).data
    }

    override suspend fun updateFuelRecord(
        vehicleId: String,
        fuelRecordId: String,
        request: FuelRecordRequest
    ): FuelRecord {
        return service.updateFuelRecord(vehicleId, fuelRecordId, request).data
    }

    override suspend fun listMaintenanceSchedules(
        vehicleId: String,
        includeArchived: Boolean
    ): List<MaintenanceSchedule> {
        return service.listMaintenanceSchedules(vehicleId, includeArchived).data
    }

    override suspend fun createMaintenanceSchedule(
        vehicleId: String,
        request: MaintenanceScheduleRequest
    ): MaintenanceSchedule {
        return service.createMaintenanceSchedule(vehicleId, request).data
    }

    override suspend fun updateMaintenanceSchedule(
        vehicleId: String,
        scheduleId: String,
        request: MaintenanceScheduleRequest
    ): MaintenanceSchedule {
        return service.updateMaintenanceSchedule(vehicleId, scheduleId, request).data
    }

    override suspend fun archiveMaintenanceSchedule(vehicleId: String, scheduleId: String): MaintenanceSchedule {
        return service.archiveMaintenanceSchedule(vehicleId, scheduleId).data
    }

    override suspend fun restoreMaintenanceSchedule(vehicleId: String, scheduleId: String): MaintenanceSchedule {
        return service.restoreMaintenanceSchedule(vehicleId, scheduleId).data
    }

    override suspend fun listMaintenanceEvents(vehicleId: String): List<MaintenanceEvent> {
        return service.listMaintenanceEvents(vehicleId).data
    }

    override suspend fun createMaintenanceEvent(vehicleId: String, request: MaintenanceEventRequest): MaintenanceEvent {
        return service.createMaintenanceEvent(vehicleId, request).data
    }

    override suspend fun updateMaintenanceEvent(
        vehicleId: String,
        eventId: String,
        request: MaintenanceEventRequest
    ): MaintenanceEvent {
        return service.updateMaintenanceEvent(vehicleId, eventId, request).data
    }

    override suspend fun getVehicleSummary(vehicleId: String): VehicleSummary {
        return service.getVehicleSummary(vehicleId).data
    }

    override fun userMessage(throwable: Throwable): String {
        return when (throwable) {
            is HttpException -> {
                val detail = runCatching {
                    throwable.response()
                        ?.errorBody()
                        ?.string()
                        ?.takeIf { it.isNotBlank() }
                        ?.let { gson.fromJson(it, VehiclesErrorResponse::class.java).detail }
                }.getOrNull()

                detail?.takeIf { it.isNotBlank() }
                    ?: when (throwable.code()) {
                        401 -> "Sign in again to use Vehicles."
                        403 -> "You do not have access to Vehicles."
                        else -> "Vehicles request failed (${throwable.code()})"
                    }
            }
            is IOException -> throwable.message ?: "Unable to reach RemiHub"
            else -> throwable.message ?: "Unexpected Vehicles error"
        }
    }
}
