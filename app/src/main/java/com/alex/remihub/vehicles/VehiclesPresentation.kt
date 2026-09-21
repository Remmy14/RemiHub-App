package com.alex.remihub.vehicles

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object VehiclesPresentation {
    private val dateFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)
    private val dateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy h:mm a", Locale.US)
    private val currencyFormatter = NumberFormat.getCurrencyInstance(Locale.US)

    fun vehicleName(vehicle: Vehicle?): String {
        if (vehicle == null) return "No vehicle selected"
        return listOf(
            vehicle.year.takeIf { it > 0 }?.toString(),
            vehicle.make,
            vehicle.model,
            vehicle.trim
        )
            .mapNotNull { it?.takeIf(String::isNotBlank) }
            .joinToString(" ")
            .ifBlank { "Vehicle" }
    }

    fun vehicleSummary(vehicle: Vehicle): String {
        return listOf(vehicle.year.takeIf { it > 0 }?.toString(), vehicle.make, vehicle.model, vehicle.trim)
            .mapNotNull { it?.takeIf(String::isNotBlank) }
            .joinToString(" ")
    }

    fun formatMiles(value: BigDecimal?): String {
        return value?.let { "${formatDecimal(it, 1)} mi" } ?: "-"
    }

    fun formatGallons(value: BigDecimal?): String {
        return value?.let { "${formatDecimal(it, 3)} gal" } ?: "-"
    }

    fun formatMpg(value: BigDecimal?): String {
        return value?.let { "${formatDecimal(it, 2)} MPG" } ?: "Not enough full-fill history"
    }

    fun formatMoney(value: BigDecimal?): String {
        return value?.let { currencyFormatter.format(it) } ?: "-"
    }

    fun formatFuelPrice(value: BigDecimal?): String {
        return value?.let { "${currencyFormatter.format(it)}/gal" } ?: "-"
    }

    fun formatDate(value: String?): String {
        val date = value?.takeIf { it.isNotBlank() } ?: return "-"
        return runCatching { LocalDate.parse(date).format(dateFormatter) }
            .getOrElse { date }
    }

    fun formatDateTime(value: String?): String {
        val dateTime = value?.takeIf { it.isNotBlank() } ?: return "-"
        return runCatching {
            OffsetDateTime.parse(dateTime.replace("Z", "+00:00"))
                .atZoneSameInstant(ZoneId.systemDefault())
                .format(dateTimeFormatter)
        }.getOrElse { dateTime }
    }

    fun contextLabel(value: String?): String {
        return when (value) {
            VehicleDrivingContexts.Towing -> "Towing"
            VehicleDrivingContexts.Mixed -> "Mixed"
            else -> "Normal"
        }
    }

    fun actionLabel(value: String?): String {
        return when (value) {
            VehicleMaintenanceActions.Replaced -> "Replaced"
            VehicleMaintenanceActions.Serviced -> "Serviced"
            VehicleMaintenanceActions.Inspected -> "Inspected"
            VehicleMaintenanceActions.Rotated -> "Rotated"
            VehicleMaintenanceActions.Repaired -> "Repaired"
            else -> "Other"
        }
    }

    fun statusLabel(value: String): String {
        return when (value) {
            VehicleMaintenanceStatuses.DueSoon -> "Due soon"
            VehicleMaintenanceStatuses.Due -> "Due"
            VehicleMaintenanceStatuses.Overdue -> "Overdue"
            else -> "OK"
        }
    }

    fun fuelMpgUnavailableMessage(summary: FuelSummary): String {
        return if (summary.fillCount == 0) {
            "Add a full fuel fill to start tracking MPG."
        } else {
            "MPG becomes available after another full fill."
        }
    }

    fun scheduleCadence(schedule: MaintenanceSchedule): String {
        val mileage = schedule.mileageIntervalMiles?.let { "every ${formatMiles(it)}" }
        val days = schedule.timeIntervalDays?.let { "every $it days" }
        return listOfNotNull(mileage, days).joinToString(", ").ifBlank { "No interval" }
    }

    fun statusDueLine(status: MaintenanceStatus): String {
        val mileage = status.nextDueMileage?.let { "Due at ${formatMiles(it)}" }
        val date = status.nextDueDate?.let { "Due ${formatDate(it)}" }
        return listOfNotNull(mileage, date).joinToString(" | ").ifBlank { "Due point unavailable" }
    }

    fun remainingLine(status: MaintenanceStatus): String {
        val miles = status.milesRemaining?.let { "${formatMiles(it)} remaining" }
        val days = status.daysRemaining?.let { "$it days remaining" }
        return listOfNotNull(miles, days).joinToString(" | ")
    }

    fun parseDecimal(text: String): BigDecimal? {
        return text.trim().takeIf { it.isNotBlank() }?.let {
            runCatching { BigDecimal(it) }.getOrNull()
        }
    }

    fun parseInt(text: String): Int? {
        return text.trim().takeIf { it.isNotBlank() }?.toIntOrNull()
    }

    fun compactText(text: String): String? {
        return text.trim().takeIf { it.isNotBlank() }
    }

    fun amountFieldCount(gallons: BigDecimal?, pricePerGallon: BigDecimal?, totalCost: BigDecimal?): Int {
        return listOf(gallons, pricePerGallon, totalCost).count { it != null }
    }

    fun buildFuelRequest(
        filledAt: String,
        odometerMiles: BigDecimal,
        gallons: BigDecimal?,
        pricePerGallon: BigDecimal?,
        totalCost: BigDecimal?,
        isFullFill: Boolean,
        drivingContext: String,
        fuelGrade: String?,
        stationName: String?,
        notes: String?
    ): FuelRecordRequest {
        return FuelRecordRequest(
            filledAt = filledAt,
            odometerMiles = odometerMiles,
            gallons = gallons,
            pricePerGallon = pricePerGallon,
            totalCost = totalCost,
            isFullFill = isFullFill,
            drivingContext = drivingContext,
            fuelGrade = fuelGrade,
            stationName = stationName,
            notes = notes
        )
    }

    fun nowIsoString(): String = OffsetDateTime.now().toString()

    fun todayString(): String = LocalDate.now().toString()

    private fun formatDecimal(value: BigDecimal, scale: Int): String {
        return value.setScale(scale, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
    }
}

class VehiclesMutationGate {
    private val inFlight = mutableSetOf<String>()

    fun tryStart(key: String): Boolean = inFlight.add(key)

    fun finish(key: String) {
        inFlight.remove(key)
    }
}

object VehiclesMutationKeys {
    const val VehicleCreate = "vehicle:create"
    const val VehicleUpdate = "vehicle:update"
    const val VehicleArchive = "vehicle:archive"
    const val VehicleRestore = "vehicle:restore"
    const val Fuel = "fuel"
    const val Schedule = "schedule"
    const val ScheduleArchive = "schedule:archive"
    const val ScheduleRestore = "schedule:restore"
    const val MaintenanceEvent = "maintenance:event"
    const val Odometer = "odometer"
}
