package com.alex.remihub.vehicles

import com.google.gson.annotations.SerializedName
import java.math.BigDecimal

data class VehiclesResponse<T>(
    val success: Boolean = false,
    val data: T
)

data class VehiclesErrorResponse(
    val detail: String = ""
)

object VehicleDrivingContexts {
    const val Normal = "NORMAL"
    const val Towing = "TOWING"
    const val Mixed = "MIXED"
}

object VehicleMaintenanceStatuses {
    const val Ok = "OK"
    const val DueSoon = "DUE_SOON"
    const val Due = "DUE"
    const val Overdue = "OVERDUE"
}

object VehicleMaintenanceActions {
    const val Replaced = "REPLACED"
    const val Serviced = "SERVICED"
    const val Inspected = "INSPECTED"
    const val Rotated = "ROTATED"
    const val Repaired = "REPAIRED"
    const val Other = "OTHER"
}

data class Vehicle(
    val id: String = "",
    @SerializedName("user_id")
    val userId: String = "",
    val year: Int = 0,
    val make: String = "",
    val model: String = "",
    val trim: String? = null,
    val engine: String? = null,
    @SerializedName("fuel_type")
    val fuelType: String = "",
    @SerializedName("tank_capacity_gallons")
    val tankCapacityGallons: BigDecimal? = null,
    val vin: String? = null,
    @SerializedName("license_plate")
    val licensePlate: String? = null,
    @SerializedName("license_state")
    val licenseState: String? = null,
    @SerializedName("purchase_date")
    val purchaseDate: String? = null,
    @SerializedName("purchase_odometer_miles")
    val purchaseOdometerMiles: BigDecimal? = null,
    val active: Boolean = true,
    @SerializedName("created_at")
    val createdAt: String? = null,
    @SerializedName("updated_at")
    val updatedAt: String? = null,
    @SerializedName("current_odometer")
    val currentOdometer: OdometerObservation? = null
)

data class VehicleCreateRequest(
    val year: Int,
    val make: String,
    val model: String,
    val trim: String? = null,
    val engine: String? = null,
    @SerializedName("fuel_type")
    val fuelType: String,
    @SerializedName("tank_capacity_gallons")
    val tankCapacityGallons: BigDecimal? = null,
    val vin: String? = null,
    @SerializedName("license_plate")
    val licensePlate: String? = null,
    @SerializedName("license_state")
    val licenseState: String? = null,
    @SerializedName("purchase_date")
    val purchaseDate: String? = null,
    @SerializedName("purchase_odometer_miles")
    val purchaseOdometerMiles: BigDecimal? = null
)

data class VehicleUpdateRequest(
    val year: Int? = null,
    val make: String? = null,
    val model: String? = null,
    val trim: String? = null,
    val engine: String? = null,
    @SerializedName("fuel_type")
    val fuelType: String? = null,
    @SerializedName("tank_capacity_gallons")
    val tankCapacityGallons: BigDecimal? = null,
    val vin: String? = null,
    @SerializedName("license_plate")
    val licensePlate: String? = null,
    @SerializedName("license_state")
    val licenseState: String? = null,
    @SerializedName("purchase_date")
    val purchaseDate: String? = null,
    @SerializedName("purchase_odometer_miles")
    val purchaseOdometerMiles: BigDecimal? = null
)

data class OdometerObservation(
    val id: String = "",
    @SerializedName("vehicle_id")
    val vehicleId: String = "",
    @SerializedName("odometer_miles")
    val odometerMiles: BigDecimal = BigDecimal.ZERO,
    @SerializedName("observed_at")
    val observedAt: String = "",
    val source: String = "",
    @SerializedName("source_record_type")
    val sourceRecordType: String? = null,
    @SerializedName("source_record_id")
    val sourceRecordId: String? = null,
    @SerializedName("created_at")
    val createdAt: String? = null
)

data class ManualOdometerObservationCreateRequest(
    @SerializedName("odometer_miles")
    val odometerMiles: BigDecimal,
    @SerializedName("observed_at")
    val observedAt: String
)

data class FuelRecord(
    val id: String = "",
    @SerializedName("vehicle_id")
    val vehicleId: String = "",
    @SerializedName("filled_at")
    val filledAt: String = "",
    @SerializedName("odometer_miles")
    val odometerMiles: BigDecimal = BigDecimal.ZERO,
    val gallons: BigDecimal = BigDecimal.ZERO,
    @SerializedName("total_cost")
    val totalCost: BigDecimal = BigDecimal.ZERO,
    @SerializedName("price_per_gallon")
    val pricePerGallon: BigDecimal = BigDecimal.ZERO,
    @SerializedName("is_full_fill")
    val isFullFill: Boolean = true,
    @SerializedName("driving_context")
    val drivingContext: String = VehicleDrivingContexts.Normal,
    @SerializedName("fuel_grade")
    val fuelGrade: String? = null,
    @SerializedName("station_name")
    val stationName: String? = null,
    val notes: String? = null,
    @SerializedName("created_at")
    val createdAt: String? = null,
    @SerializedName("updated_at")
    val updatedAt: String? = null
)

data class FuelRecordRequest(
    @SerializedName("filled_at")
    val filledAt: String? = null,
    @SerializedName("odometer_miles")
    val odometerMiles: BigDecimal? = null,
    val gallons: BigDecimal? = null,
    @SerializedName("total_cost")
    val totalCost: BigDecimal? = null,
    @SerializedName("price_per_gallon")
    val pricePerGallon: BigDecimal? = null,
    @SerializedName("is_full_fill")
    val isFullFill: Boolean? = null,
    @SerializedName("driving_context")
    val drivingContext: String? = null,
    @SerializedName("fuel_grade")
    val fuelGrade: String? = null,
    @SerializedName("station_name")
    val stationName: String? = null,
    val notes: String? = null
)

data class FuelSummary(
    val intervals: List<FuelInterval> = emptyList(),
    @SerializedName("latest_calculable_mpg")
    val latestCalculableMpg: BigDecimal? = null,
    @SerializedName("rolling_mpg")
    val rollingMpg: BigDecimal? = null,
    @SerializedName("rolling_interval_count")
    val rollingIntervalCount: Int = 0,
    @SerializedName("lifetime_calculable_mpg")
    val lifetimeCalculableMpg: BigDecimal? = null,
    @SerializedName("normal_mpg")
    val normalMpg: BigDecimal? = null,
    @SerializedName("towing_mpg")
    val towingMpg: BigDecimal? = null,
    @SerializedName("mixed_mpg")
    val mixedMpg: BigDecimal? = null,
    @SerializedName("average_fuel_price")
    val averageFuelPrice: BigDecimal? = null,
    @SerializedName("average_miles_between_fills")
    val averageMilesBetweenFills: BigDecimal? = null,
    @SerializedName("fuel_cost_per_mile")
    val fuelCostPerMile: BigDecimal? = null,
    @SerializedName("total_fuel_spend")
    val totalFuelSpend: BigDecimal = BigDecimal.ZERO,
    @SerializedName("gallons_consumed")
    val gallonsConsumed: BigDecimal = BigDecimal.ZERO,
    @SerializedName("fill_count")
    val fillCount: Int = 0
)

data class FuelInterval(
    @SerializedName("start_fuel_record_id")
    val startFuelRecordId: String = "",
    @SerializedName("end_fuel_record_id")
    val endFuelRecordId: String = "",
    val mpg: BigDecimal = BigDecimal.ZERO,
    @SerializedName("driving_context")
    val drivingContext: String = VehicleDrivingContexts.Mixed
)

data class MaintenanceSchedule(
    val id: String = "",
    @SerializedName("vehicle_id")
    val vehicleId: String = "",
    val name: String = "",
    val category: String = "",
    val description: String? = null,
    @SerializedName("mileage_interval_miles")
    val mileageIntervalMiles: BigDecimal? = null,
    @SerializedName("time_interval_days")
    val timeIntervalDays: Int? = null,
    @SerializedName("last_service_odometer_miles")
    val lastServiceOdometerMiles: BigDecimal? = null,
    @SerializedName("last_service_date")
    val lastServiceDate: String? = null,
    @SerializedName("due_soon_miles")
    val dueSoonMiles: BigDecimal = BigDecimal("500"),
    @SerializedName("due_soon_days")
    val dueSoonDays: Int = 14,
    @SerializedName("overdue_miles")
    val overdueMiles: BigDecimal = BigDecimal("500"),
    @SerializedName("overdue_days")
    val overdueDays: Int = 14,
    val active: Boolean = true
)

data class MaintenanceScheduleRequest(
    val name: String? = null,
    val category: String? = null,
    val description: String? = null,
    @SerializedName("mileage_interval_miles")
    val mileageIntervalMiles: BigDecimal? = null,
    @SerializedName("time_interval_days")
    val timeIntervalDays: Int? = null,
    @SerializedName("last_service_odometer_miles")
    val lastServiceOdometerMiles: BigDecimal? = null,
    @SerializedName("last_service_date")
    val lastServiceDate: String? = null,
    @SerializedName("due_soon_miles")
    val dueSoonMiles: BigDecimal? = null,
    @SerializedName("due_soon_days")
    val dueSoonDays: Int? = null,
    @SerializedName("overdue_miles")
    val overdueMiles: BigDecimal? = null,
    @SerializedName("overdue_days")
    val overdueDays: Int? = null
)

data class MaintenanceEvent(
    val id: String = "",
    @SerializedName("vehicle_id")
    val vehicleId: String = "",
    @SerializedName("maintenance_schedule_id")
    val maintenanceScheduleId: String? = null,
    @SerializedName("performed_at")
    val performedAt: String = "",
    @SerializedName("odometer_miles")
    val odometerMiles: BigDecimal = BigDecimal.ZERO,
    val category: String = "",
    val action: String = VehicleMaintenanceActions.Other,
    val description: String = "",
    val cost: BigDecimal? = null,
    @SerializedName("service_provider")
    val serviceProvider: String? = null,
    val notes: String? = null
)

data class MaintenanceEventRequest(
    @SerializedName("maintenance_schedule_id")
    val maintenanceScheduleId: String? = null,
    @SerializedName("performed_at")
    val performedAt: String? = null,
    @SerializedName("odometer_miles")
    val odometerMiles: BigDecimal? = null,
    val category: String? = null,
    val action: String? = null,
    val description: String? = null,
    val cost: BigDecimal? = null,
    @SerializedName("service_provider")
    val serviceProvider: String? = null,
    val notes: String? = null
)

data class MaintenanceStatus(
    @SerializedName("schedule_id")
    val scheduleId: String = "",
    val name: String = "",
    val category: String = "",
    val status: String = VehicleMaintenanceStatuses.Ok,
    @SerializedName("last_serviced_date")
    val lastServicedDate: String? = null,
    @SerializedName("last_serviced_mileage")
    val lastServicedMileage: BigDecimal? = null,
    @SerializedName("next_due_date")
    val nextDueDate: String? = null,
    @SerializedName("next_due_mileage")
    val nextDueMileage: BigDecimal? = null,
    @SerializedName("miles_remaining")
    val milesRemaining: BigDecimal? = null,
    @SerializedName("days_remaining")
    val daysRemaining: Int? = null,
    @SerializedName("due_soon_miles")
    val dueSoonMiles: BigDecimal? = null,
    @SerializedName("due_soon_days")
    val dueSoonDays: Int? = null,
    @SerializedName("overdue_miles")
    val overdueMiles: BigDecimal? = null,
    @SerializedName("overdue_days")
    val overdueDays: Int? = null
)

data class VehicleRecentActivity(
    @SerializedName("maintenance_events")
    val maintenanceEvents: List<MaintenanceEvent> = emptyList(),
    @SerializedName("odometer_observations")
    val odometerObservations: List<OdometerObservation> = emptyList()
)

data class VehicleSummary(
    val vehicle: Vehicle = Vehicle(),
    @SerializedName("current_odometer")
    val currentOdometer: OdometerObservation? = null,
    @SerializedName("latest_fill_up")
    val latestFillUp: FuelRecord? = null,
    val fuel: FuelSummary = FuelSummary(),
    @SerializedName("upcoming_maintenance")
    val upcomingMaintenance: List<MaintenanceStatus> = emptyList(),
    @SerializedName("recent_activity")
    val recentActivity: VehicleRecentActivity = VehicleRecentActivity()
)
