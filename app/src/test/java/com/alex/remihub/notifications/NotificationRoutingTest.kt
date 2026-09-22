package com.alex.remihub.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationRoutingTest {
    @Test
    fun weightReminderPayloadRoutesToFitnessWeight() {
        assertEquals(
            NotificationRouting.FitnessWeightTab,
            NotificationRouting.fitnessInitialTabForPayload(
                mapOf(
                    "type" to "fitness_weight_reminder",
                    "destination" to "fitness_weight",
                    "fitness_date" to "2026-09-22"
                )
            )
        )
    }

    @Test
    fun unrelatedPayloadDoesNotRouteToFitnessWeight() {
        assertNull(
            NotificationRouting.fitnessInitialTabForPayload(
                mapOf("type" to "fitness_daily_workouts")
            )
        )
    }
}
