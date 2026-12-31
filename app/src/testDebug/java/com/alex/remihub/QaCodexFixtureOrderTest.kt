package com.alex.remihub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QaCodexFixtureOrderTest {
    @Test fun syntheticDefaultStartsWithUsageWithoutChangingProductionOrder() {
        val synthetic = qaCodexDefaultModules()
        assertEquals(Screen.CodexUsage.route, synthetic.first().route)
        assertEquals(Screen.Settings.route, synthetic.last().route)
        assertTrue(synthetic.first().defaultOrder < synthetic.last().defaultOrder)
        val production = defaultRemiHubModules(includeAgent = true)
        assertTrue(production.first { it.route == Screen.Settings.route }.defaultOrder <
            production.first { it.route == Screen.CodexUsage.route }.defaultOrder)
    }
}
