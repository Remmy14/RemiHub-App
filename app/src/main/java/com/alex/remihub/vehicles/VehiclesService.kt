package com.alex.remihub.vehicles

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface VehiclesService {
    @GET("vehicles")
    suspend fun listVehicles(
        @Query("include_archived") includeArchived: Boolean = false
    ): VehiclesResponse<List<Vehicle>>

    @POST("vehicles")
    suspend fun createVehicle(
        @Body request: VehicleCreateRequest
    ): VehiclesResponse<Vehicle>

    @GET("vehicles/{vehicle_id}")
    suspend fun getVehicle(
        @Path("vehicle_id") vehicleId: String
    ): VehiclesResponse<Vehicle>

    @PATCH("vehicles/{vehicle_id}")
    suspend fun updateVehicle(
        @Path("vehicle_id") vehicleId: String,
        @Body request: VehicleUpdateRequest
    ): VehiclesResponse<Vehicle>

    @POST("vehicles/{vehicle_id}/archive")
    suspend fun archiveVehicle(
        @Path("vehicle_id") vehicleId: String
    ): VehiclesResponse<Vehicle>

    @POST("vehicles/{vehicle_id}/restore")
    suspend fun restoreVehicle(
        @Path("vehicle_id") vehicleId: String
    ): VehiclesResponse<Vehicle>

    @POST("vehicles/{vehicle_id}/odometer-observations")
    suspend fun createManualOdometerObservation(
        @Path("vehicle_id") vehicleId: String,
        @Body request: ManualOdometerObservationCreateRequest
    ): VehiclesResponse<OdometerObservation>

    @GET("vehicles/{vehicle_id}/fuel-records")
    suspend fun listFuelRecords(
        @Path("vehicle_id") vehicleId: String
    ): VehiclesResponse<List<FuelRecord>>

    @POST("vehicles/{vehicle_id}/fuel-records")
    suspend fun createFuelRecord(
        @Path("vehicle_id") vehicleId: String,
        @Body request: FuelRecordRequest
    ): VehiclesResponse<FuelRecord>

    @PATCH("vehicles/{vehicle_id}/fuel-records/{fuel_record_id}")
    suspend fun updateFuelRecord(
        @Path("vehicle_id") vehicleId: String,
        @Path("fuel_record_id") fuelRecordId: String,
        @Body request: FuelRecordRequest
    ): VehiclesResponse<FuelRecord>

    @GET("vehicles/{vehicle_id}/fuel-summary")
    suspend fun getFuelSummary(
        @Path("vehicle_id") vehicleId: String
    ): VehiclesResponse<FuelSummary>

    @GET("vehicles/{vehicle_id}/maintenance-schedules")
    suspend fun listMaintenanceSchedules(
        @Path("vehicle_id") vehicleId: String,
        @Query("include_archived") includeArchived: Boolean = false
    ): VehiclesResponse<List<MaintenanceSchedule>>

    @POST("vehicles/{vehicle_id}/maintenance-schedules")
    suspend fun createMaintenanceSchedule(
        @Path("vehicle_id") vehicleId: String,
        @Body request: MaintenanceScheduleRequest
    ): VehiclesResponse<MaintenanceSchedule>

    @PATCH("vehicles/{vehicle_id}/maintenance-schedules/{schedule_id}")
    suspend fun updateMaintenanceSchedule(
        @Path("vehicle_id") vehicleId: String,
        @Path("schedule_id") scheduleId: String,
        @Body request: MaintenanceScheduleRequest
    ): VehiclesResponse<MaintenanceSchedule>

    @POST("vehicles/{vehicle_id}/maintenance-schedules/{schedule_id}/archive")
    suspend fun archiveMaintenanceSchedule(
        @Path("vehicle_id") vehicleId: String,
        @Path("schedule_id") scheduleId: String
    ): VehiclesResponse<MaintenanceSchedule>

    @POST("vehicles/{vehicle_id}/maintenance-schedules/{schedule_id}/restore")
    suspend fun restoreMaintenanceSchedule(
        @Path("vehicle_id") vehicleId: String,
        @Path("schedule_id") scheduleId: String
    ): VehiclesResponse<MaintenanceSchedule>

    @GET("vehicles/{vehicle_id}/maintenance-events")
    suspend fun listMaintenanceEvents(
        @Path("vehicle_id") vehicleId: String
    ): VehiclesResponse<List<MaintenanceEvent>>

    @POST("vehicles/{vehicle_id}/maintenance-events")
    suspend fun createMaintenanceEvent(
        @Path("vehicle_id") vehicleId: String,
        @Body request: MaintenanceEventRequest
    ): VehiclesResponse<MaintenanceEvent>

    @PATCH("vehicles/{vehicle_id}/maintenance-events/{event_id}")
    suspend fun updateMaintenanceEvent(
        @Path("vehicle_id") vehicleId: String,
        @Path("event_id") eventId: String,
        @Body request: MaintenanceEventRequest
    ): VehiclesResponse<MaintenanceEvent>

    @GET("vehicles/{vehicle_id}/maintenance-status")
    suspend fun getMaintenanceStatus(
        @Path("vehicle_id") vehicleId: String
    ): VehiclesResponse<List<MaintenanceStatus>>

    @GET("vehicles/{vehicle_id}/summary")
    suspend fun getVehicleSummary(
        @Path("vehicle_id") vehicleId: String
    ): VehiclesResponse<VehicleSummary>
}
