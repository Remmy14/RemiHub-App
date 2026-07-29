package com.alex.remihub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class DefaultRemiHubModulesTest {
    @Test
    fun financeAndKidsInvestingUseDistinctTileIcons() {
        val modules = defaultRemiHubModules()
        val finance = modules.firstOrNull { it.route == Screen.Finance.route }
        val kidsInvesting = modules.firstOrNull { it.route == Screen.KidsInvesting.route }

        assertNotNull(finance)
        assertNotNull(kidsInvesting)
        assertEquals("Finance", finance!!.title)
        assertEquals(9, finance.defaultOrder)
        assertEquals(R.drawable.finance_icon, finance.imageRes)
        assertEquals("Kids Investing", kidsInvesting!!.title)
        assertEquals(11, kidsInvesting.defaultOrder)
        assertEquals(R.drawable.kids_finance_icon, kidsInvesting.imageRes)
        assertNotEquals(finance.imageRes, kidsInvesting.imageRes)
    }
}
