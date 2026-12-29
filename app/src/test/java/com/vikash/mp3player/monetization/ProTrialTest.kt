package com.vikash.mp3player.monetization

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProTrialTest {
    private val day = 24L * 60 * 60 * 1000
    private val install = 1_790_000_000_000L // before the no-trial date

    @Test fun freshInstallGetsFourteenDays() {
        val s = ProTrial.compute(now = install + day, installed = install, seen = 0, rewardedEnd = 0, welcomeOver = false)
        assertEquals(install + 14 * day, s.welcomeUntil)
        assertFalse(s.welcomeOver)
    }

    @Test fun welcomeEndsAfterFourteenDaysAndStaysOver() {
        val s = ProTrial.compute(now = install + 15 * day, installed = install, seen = 0, rewardedEnd = 0, welcomeOver = false)
        assertEquals(0L, s.welcomeUntil)
        assertTrue(s.welcomeOver)
        // Clock set back to day 2 afterwards: still no free Pro.
        val back = ProTrial.compute(now = install + 2 * day, installed = install, seen = s.seen, rewardedEnd = 0, welcomeOver = s.welcomeOver)
        assertEquals(0L, back.welcomeUntil)
    }

    @Test fun clockSetBackBeforeEndIsTakenOffNotAdded() {
        // Seen on day 10 (4 days left), then the clock goes back to day 3.
        val s = ProTrial.compute(now = install + 3 * day, installed = install, seen = install + 10 * day, rewardedEnd = 0, welcomeOver = false)
        assertEquals(install + 7 * day, s.welcomeUntil) // 4 days from "now", not 11
        assertEquals(install + 10 * day, s.seen)
    }

    @Test fun clockSetBackPastEndWithoutOpeningStillEnds() {
        // Last seen on day 13; day 20 the clock is set to day 2 before the app opens again.
        val s = ProTrial.compute(now = install + 2 * day, installed = install, seen = install + 13 * day, rewardedEnd = 0, welcomeOver = false)
        assertEquals(install + 3 * day, s.welcomeUntil) // only the 1 day that was really left
    }

    @Test fun clockBeforeInstallGivesNothing() {
        val s = ProTrial.compute(now = install - day, installed = install, seen = 0, rewardedEnd = 0, welcomeOver = false)
        assertEquals(0L, s.welcomeUntil)
    }

    @Test fun rewardedTrialRunsTwentyFourHours() {
        val now = install + 20 * day
        val s = ProTrial.compute(now = now, installed = install, seen = now, rewardedEnd = now + ProTrial.LENGTH_MS, welcomeOver = true)
        assertEquals(now + ProTrial.LENGTH_MS, s.rewardedUntil)
    }

    @Test fun rewardedTrialCannotBeStretchedByClockBack() {
        val granted = install + 20 * day
        // Clock moved back 5 days right after the ad: still only the 24 real hours, not 5 days more.
        val s = ProTrial.compute(now = granted - 5 * day, installed = install, seen = granted, rewardedEnd = granted + ProTrial.LENGTH_MS, welcomeOver = true)
        assertEquals(granted - 5 * day + ProTrial.LENGTH_MS, s.rewardedUntil)
        // An ad-trial end stored more than 24 h ahead of anything seen is tampering: it ends.
        val forged = ProTrial.compute(now = granted, installed = install, seen = granted, rewardedEnd = granted + 30 * day, welcomeOver = true)
        assertEquals(0L, forged.rewardedUntil)
        // Moved back 2 hours: only the real time left counts.
        val t = ProTrial.compute(now = granted + 6 * 3600_000L - 2 * 3600_000L, installed = install, seen = granted + 6 * 3600_000L, rewardedEnd = granted + ProTrial.LENGTH_MS, welcomeOver = true)
        assertEquals(18 * 3600_000L, t.rewardedUntil - (granted + 4 * 3600_000L))
    }

    @Test fun expiredRewardedGivesNothing() {
        val now = install + 30 * day
        val s = ProTrial.compute(now = now, installed = install, seen = now, rewardedEnd = now - 1, welcomeOver = true)
        assertEquals(0L, s.rewardedUntil)
    }

    @Test fun installAfterOnePlanChangeGetsNoWelcomeTrial() {
        val late = ProTrial.NO_WELCOME_FROM + day
        val s = ProTrial.compute(now = late + day, installed = late, seen = 0, rewardedEnd = 0, welcomeOver = false)
        assertEquals(0L, s.welcomeUntil)
    }
}
