package com.alex.remihub.vehicles

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class VehiclesModelsTest {
    private val gson = Gson()

    @Test
    fun summaryModelDecodesBackendContract() {
        val response = gson.fromJson(summaryJson, VehicleSummaryResponse::class.java)
        val summary = response.data

        assertTrue(response.success)
        assertEquals("vehicle-1", summary.vehicle.id)
        assertEquals(BigDecimal("12345.6"), summary.currentOdometer!!.odometerMiles)
        assertEquals(BigDecimal("18.75"), summary.fuel.normalMpg)
        assertNull(summary.fuel.towingMpg)
        assertEquals(VehicleMaintenanceStatuses.Overdue, summary.upcomingMaintenance.single().status)
        assertEquals("Changed oil", summary.recentActivity.maintenanceEvents.single().description)
    }

    @Test
    fun requestModelsSerializeSnakeCaseContract() {
        val fuel = FuelRecordRequest(
            filledAt = "2026-09-21T10:00:00Z",
            odometerMiles = BigDecimal("12345.6"),
            gallons = BigDecimal("20"),
            pricePerGallon = BigDecimal("4.000"),
            isFullFill = false,
            drivingContext = VehicleDrivingContexts.Mixed
        )
        val odometer = ManualOdometerObservationCreateRequest(
            odometerMiles = BigDecimal("13000"),
            observedAt = "2026-09-21T11:00:00Z"
        )

        val fuelJson = gson.toJson(fuel)
        val odometerJson = gson.toJson(odometer)

        assertTrue(fuelJson.contains("\"filled_at\""))
        assertTrue(fuelJson.contains("\"odometer_miles\""))
        assertTrue(fuelJson.contains("\"is_full_fill\":false"))
        assertTrue(fuelJson.contains("\"driving_context\""))
        assertTrue(!fuelJson.contains("\"total_cost\""))
        assertTrue(odometerJson.contains("\"observed_at\""))
    }

    private data class VehicleSummaryResponse(
        val success: Boolean,
        val data: VehicleSummary
    )

    private val summaryJson = """
        {
          "success": true,
          "data": {
            "vehicle": {
              "id": "vehicle-1",
              "user_id": "user-1",
              "year": 2024,
              "make": "Toyota",
              "model": "Tacoma",
              "trim": "TRD",
              "fuel_type": "gasoline",
              "active": true
            },
            "current_odometer": {
              "id": "odo-1",
              "vehicle_id": "vehicle-1",
              "odometer_miles": 12345.6,
              "observed_at": "2026-09-21T10:00:00Z",
              "source": "MANUAL"
            },
            "latest_fill_up": null,
            "fuel": {
              "intervals": [],
              "latest_calculable_mpg": null,
              "rolling_mpg": null,
              "rolling_interval_count": 0,
              "lifetime_calculable_mpg": null,
              "normal_mpg": 18.75,
              "towing_mpg": null,
              "mixed_mpg": null,
              "average_fuel_price": 3.499,
              "total_fuel_spend": 80.00,
              "gallons_consumed": 20.000,
              "fill_count": 1
            },
            "upcoming_maintenance": [
              {
                "schedule_id": "schedule-1",
                "name": "Oil",
                "category": "engine",
                "status": "OVERDUE",
                "next_due_date": "2026-10-01",
                "next_due_mileage": 12000,
                "miles_remaining": -345.6,
                "days_remaining": -1
              }
            ],
            "recent_activity": {
              "maintenance_events": [
                {
                  "id": "event-1",
                  "vehicle_id": "vehicle-1",
                  "performed_at": "2026-09-20T10:00:00Z",
                  "odometer_miles": 12300,
                  "category": "engine",
                  "action": "REPLACED",
                  "description": "Changed oil"
                }
              ],
              "odometer_observations": []
            }
          }
        }
    """.trimIndent()
}
