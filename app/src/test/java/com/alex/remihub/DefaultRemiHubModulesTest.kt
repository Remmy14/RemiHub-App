package com.alex.remihub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DefaultRemiHubModulesTest {
    @Test
    fun financeAndKidsInvestingUseDistinctTileIcons() {
        val modules = defaultRemiHubModules()
        val finance = modules.firstOrNull { it.route == Screen.Finance.route }
        val kidsInvesting = modules.firstOrNull { it.route == Screen.KidsInvesting.route }
        val fitness = modules.firstOrNull { it.route == Screen.Fitness.route }
        val challenges = modules.firstOrNull { it.route == Screen.Challenges.route }
        val weightlifting = modules.firstOrNull { it.route == Screen.Weightlifting.route }
        val mead = modules.firstOrNull { it.route == Screen.Mead.route }
        val humidor = modules.firstOrNull { it.route == Screen.Humidor.route }
        val vehicles = modules.firstOrNull { it.route == Screen.Vehicles.route }
        val blueJackets = modules.firstOrNull { it.route == Screen.BlueJackets.route }
        val adventures = modules.firstOrNull { it.route == Screen.Adventures.route }

        assertNotNull(finance)
        assertNotNull(kidsInvesting)
        assertNotNull(fitness)
        assertNotNull(challenges)
        assertNull(weightlifting)
        assertNotNull(mead)
        assertNotNull(humidor)
        assertNotNull(vehicles)
        assertNotNull(blueJackets)
        assertNotNull(adventures)
        assertEquals(R.drawable.adventures_icon, adventures!!.imageRes)
        assertEquals(R.drawable.blue_jackets_icon, blueJackets!!.imageRes)
        assertEquals("Finance", finance!!.title)
        assertEquals(9, finance.defaultOrder)
        assertEquals(R.drawable.finance_icon, finance.imageRes)
        assertEquals("Kids Investing", kidsInvesting!!.title)
        assertEquals(11, kidsInvesting.defaultOrder)
        assertEquals(R.drawable.kids_finance_icon, kidsInvesting.imageRes)
        assertEquals("Fitness", fitness!!.title)
        assertEquals(13, fitness.defaultOrder)
        assertEquals(R.drawable.fitness_icon, fitness.imageRes)
        assertEquals("Fitness Challenges", challenges!!.title)
        assertEquals(R.drawable.challenges_icon, challenges.imageRes)
        assertEquals("Mead", mead!!.title)
        assertEquals(15, mead.defaultOrder)
        assertEquals(R.drawable.mead_icon, mead.imageRes)
        assertEquals("Vehicles", vehicles!!.title)
        assertEquals(14, vehicles.defaultOrder)
        assertEquals(R.drawable.vehicles_icon, vehicles.imageRes)
        assertNotEquals(finance.imageRes, kidsInvesting.imageRes)
    }

    @Test
    fun fitnessAndMeadAreAvailableToAuthenticatedNonAdminUsers() {
        val standardModules = defaultRemiHubModules(includeAgent = false)
        val adminModules = defaultRemiHubModules(includeAgent = true)

        assertNotNull(standardModules.firstOrNull { it.route == Screen.Fitness.route })
        assertNotNull(standardModules.firstOrNull { it.route == Screen.Mead.route })
        assertNotNull(standardModules.firstOrNull { it.route == Screen.Humidor.route })
        assertNotNull(standardModules.firstOrNull { it.route == Screen.Vehicles.route })
        assertNotNull(standardModules.firstOrNull { it.route == Screen.BlueJackets.route })
        assertNull(standardModules.firstOrNull { it.route == Screen.Weightlifting.route })
        assertNotNull(adminModules.firstOrNull { it.route == Screen.Fitness.route })
        assertNotNull(adminModules.firstOrNull { it.route == Screen.Mead.route })
        assertNotNull(adminModules.firstOrNull { it.route == Screen.Humidor.route })
        assertNotNull(adminModules.firstOrNull { it.route == Screen.Vehicles.route })
        assertNull(adminModules.firstOrNull { it.route == Screen.Weightlifting.route })
        assertNull(standardModules.firstOrNull { it.route == Screen.Agent.route })
    }

    @Test
    fun scheduledWeightliftingRouteCarriesFitnessWorkoutIdAndDate() {
        val route = Screen.Weightlifting.scheduledRoute(
            fitnessScheduledWorkoutId = "33333333-3333-4333-8333-333333333333",
            scheduledDate = "2026-08-26"
        )

        assertEquals(
            "weightlifting?fitness_scheduled_workout_id=33333333-3333-4333-8333-333333333333&scheduled_date=2026-08-26",
            route
        )
    }
}
