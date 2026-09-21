package com.alex.remihub.vehicles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class VehiclesPresentationTest {
    @Test
    fun fuelRequestKeepsBackendTwoOfThreeContract() {
        val request = VehiclesPresentation.buildFuelRequest(
            filledAt = "2026-09-21T10:00:00Z",
            odometerMiles = BigDecimal("12345.6"),
            gallons = BigDecimal("20.000"),
            pricePerGallon = BigDecimal("3.499"),
            totalCost = null,
            isFullFill = true,
            drivingContext = VehicleDrivingContexts.Towing,
            fuelGrade = null,
            stationName = "Station",
            notes = null
        )

        assertEquals(2, VehiclesPresentation.amountFieldCount(request.gallons, request.pricePerGallon, request.totalCost))
        assertEquals(BigDecimal("20.000"), request.gallons)
        assertEquals(BigDecimal("3.499"), request.pricePerGallon)
        assertNull(request.totalCost)
        assertEquals(VehicleDrivingContexts.Towing, request.drivingContext)
        assertTrue(request.isFullFill == true)
    }

    @Test
    fun mpgUnavailableMessageDoesNotFabricateZero() {
        val noIntervals = FuelSummary(fillCount = 1, lifetimeCalculableMpg = null)

        assertEquals("Not enough full-fill history", VehiclesPresentation.formatMpg(noIntervals.lifetimeCalculableMpg))
        assertEquals("MPG becomes available after another full fill.", VehiclesPresentation.fuelMpgUnavailableMessage(noIntervals))
    }

    @Test
    fun combinedScheduleStatusShowsMileageAndDate() {
        val status = MaintenanceStatus(
            name = "Oil",
            status = VehicleMaintenanceStatuses.DueSoon,
            nextDueMileage = BigDecimal("15000"),
            nextDueDate = "2026-10-01",
            milesRemaining = BigDecimal("250"),
            daysRemaining = 7
        )

        assertEquals("Due at 15000 mi | Due Oct 1, 2026", VehiclesPresentation.statusDueLine(status))
        assertEquals("250 mi remaining | 7 days remaining", VehiclesPresentation.remainingLine(status))
        assertEquals("Due soon", VehiclesPresentation.statusLabel(status.status))
    }

    @Test
    fun vehicleNameUsesIdentificationSummary() {
        val vehicle = Vehicle(
            year = 2024,
            make = "Toyota",
            model = "Tacoma",
            trim = "TRD"
        )

        assertEquals("2024 Toyota Tacoma TRD", VehiclesPresentation.vehicleName(vehicle))
    }
}
