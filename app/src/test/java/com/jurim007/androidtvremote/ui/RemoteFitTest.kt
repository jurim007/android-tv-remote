package com.jurim007.androidtvremote.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteFitTest {
    private val width = 372f

    @Test
    fun fillsTheScreenExactlyWithoutScrolling() {
        for (height in listOf(640f, 700f, 760f, 820f, 900f)) {
            for (banner in listOf(0f, SupportBannerHeight + SupportBannerGap)) {
                val fit = fitRemote(height, width, shortcutRows = 2, showSelector = true, reservedBottom = banner)
                assertEquals("height $height banner $banner", height - banner, fit.totalHeight(2), 0.5f)
            }
        }
    }

    @Test
    fun theBannerShrinksGapsAndPadHeightButNeverTheWidthBasedSizes() {
        val without = fitRemote(780f, width, shortcutRows = 2, showSelector = true)
        val with = fitRemote(780f, width, shortcutRows = 2, showSelector = true, reservedBottom = 74f)
        assertTrue(with.padHeight <= without.padHeight)
        assertTrue(with.padGap <= without.padGap)
        assertTrue(with.headerHeight >= 54f)
    }

    @Test
    fun smallScreensKeepControlsAtAComfortableMinimum() {
        val fit = fitRemote(560f, width, shortcutRows = 2, showSelector = true, reservedBottom = 74f)
        assertTrue(fit.padHeight >= 150f - 0.01f)
        assertTrue(fit.bottomButtonSize >= 54f - 0.01f)
        assertTrue(fit.utilityHeight >= 54f - 0.01f)
        assertTrue(fit.shortcutTileHeight >= 44f - 0.01f)
    }

    @Test
    fun tallScreensGrowThePadOnlyUpToItsLimit() {
        val fit = fitRemote(1100f, width, shortcutRows = 1, showSelector = false)
        assertTrue(fit.padHeight <= width * 0.92f + 0.01f)
        assertEquals(1100f, fit.totalHeight(1), 0.5f)
    }
}
