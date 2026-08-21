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
        val weightlifting = modules.firstOrNull { it.route == Screen.Weightlifting.route }
        val mead = modules.firstOrNull { it.route == Screen.Mead.route }

        assertNotNull(finance)
        assertNotNull(kidsInvesting)
        assertNotNull(weightlifting)
        assertNotNull(mead)
        assertEquals("Finance", finance!!.title)
        assertEquals(9, finance.defaultOrder)
        assertEquals(R.drawable.finance_icon, finance.imageRes)
        assertEquals("Kids Investing", kidsInvesting!!.title)
        assertEquals(11, kidsInvesting.defaultOrder)
        assertEquals(R.drawable.kids_finance_icon, kidsInvesting.imageRes)
        assertEquals("Weightlifting", weightlifting!!.title)
        assertEquals(13, weightlifting.defaultOrder)
        assertEquals(R.drawable.weightlifting_icon, weightlifting.imageRes)
        assertEquals("Mead", mead!!.title)
        assertEquals(14, mead.defaultOrder)
        assertEquals(R.drawable.mead_icon, mead.imageRes)
        assertNotEquals(finance.imageRes, kidsInvesting.imageRes)
    }

    @Test
    fun weightliftingAndMeadAreAvailableToAuthenticatedNonAdminUsers() {
        val standardModules = defaultRemiHubModules(includeAgent = false)
        val adminModules = defaultRemiHubModules(includeAgent = true)

        assertNotNull(standardModules.firstOrNull { it.route == Screen.Weightlifting.route })
        assertNotNull(standardModules.firstOrNull { it.route == Screen.Mead.route })
        assertNotNull(adminModules.firstOrNull { it.route == Screen.Weightlifting.route })
        assertNotNull(adminModules.firstOrNull { it.route == Screen.Mead.route })
        assertNull(standardModules.firstOrNull { it.route == Screen.Agent.route })
    }
}
