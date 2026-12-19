package com.vikash.mp3player.data

import org.junit.Assert.assertEquals
import org.junit.Test

class UsageStatsTest {
    private val day = 86_400_000L
    private val install = 1_790_000_000_000L

    @Test
    fun boughtOnDayTenDuringWelcomeTrial() {
        val bought = install + 10 * day + 5_000
        val t = UsageStats.timing(install, bought, bought + 60_000, activeDays = 7)
        assertEquals(10L, t.daysSinceInstall)
        assertEquals("welcome_trial", t.trial)
        assertEquals(7L, t.activeDays)
    }

    @Test
    fun boughtAfterTrialEnded() {
        val bought = install + 20 * day
        val t = UsageStats.timing(install, bought, bought, activeDays = 12)
        assertEquals(20L, t.daysSinceInstall)
        assertEquals("after_trial", t.trial)
    }

    @Test
    fun olderPurchaseKeepsDaysButNotActiveDays() {
        val bought = install + 3 * day
        val t = UsageStats.timing(install, bought, bought + 5 * day, activeDays = 9)
        assertEquals(3L, t.daysSinceInstall)
        assertEquals(-1L, t.activeDays)
    }

    @Test
    fun reinstalledAfterPurchaseIsUnknown() {
        val bought = install - day
        val t = UsageStats.timing(install, bought, install, activeDays = 1)
        assertEquals(-1L, t.daysSinceInstall)
        assertEquals("unknown", t.trial)
    }
}
