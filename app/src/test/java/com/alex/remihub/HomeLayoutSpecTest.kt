package com.alex.remihub

import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeLayoutSpecTest {
    @Test
    fun phoneWidthsKeepExistingHomeLayoutSpec() {
        val spec = homeLayoutSpecFor(599.dp)

        assertEquals(HomeLayoutMode.Phone, spec.mode)
        assertEquals(2, spec.columns)
        assertEquals(64.dp, spec.topSpacer)
        assertEquals(96.dp, spec.logoSize)
        assertEquals(16.dp, spec.logoEndPadding)
        assertEquals(8.dp, spec.versionSpacer)
        assertEquals(32.dp, spec.gridSpacer)
        assertEquals(8.dp, spec.gridContentPadding)
        assertEquals(16.dp, spec.gridSpacing)
        assertEquals(16.dp, spec.cardCornerRadius)
        assertNull(spec.maxGridWidth)
        assertNull(spec.imageMaxSize)
        assertEquals(ContentScale.Crop, spec.imageContentScale)
    }

    @Test
    fun tabletBreakpointUsesFourColumnCenteredGridSpec() {
        val spec = homeLayoutSpecFor(600.dp)

        assertEquals(HomeLayoutMode.Tablet, spec.mode)
        assertEquals(4, spec.columns)
        assertEquals(24.dp, spec.topSpacer)
        assertEquals(64.dp, spec.logoSize)
        assertEquals(16.dp, spec.gridSpacing)
        assertEquals(848.dp, spec.maxGridWidth)
        assertEquals(128.dp, spec.imageMaxSize)
        assertEquals(ContentScale.Fit, spec.imageContentScale)
    }

    @Test
    fun widerTabletWidthsKeepSameCappedGridSpec() {
        val spec = homeLayoutSpecFor(1280.dp)

        assertEquals(HomeLayoutMode.Tablet, spec.mode)
        assertEquals(4, spec.columns)
        assertEquals(848.dp, spec.maxGridWidth)
    }
}
