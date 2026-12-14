package com.gantt.personal

import com.gantt.personal.domain.StatusRules
import com.gantt.personal.domain.TimeStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class StatusRulesTest {
    private fun d(s: String) = LocalDate.parse(s).toEpochDay()

    @Test fun upcoming() = assertEquals(TimeStatus.UPCOMING, StatusRules.timeStatus(d("2027-01-10"), d("2027-02-10"), 0, d("2027-01-01")))
    @Test fun inProgress() = assertEquals(TimeStatus.IN_PROGRESS, StatusRules.timeStatus(d("2026-12-07"), d("2027-03-01"), 40, d("2026-12-14")))
    @Test fun lateWhenEndPassedAndNotDone() = assertEquals(TimeStatus.LATE, StatusRules.timeStatus(d("2026-11-01"), d("2026-12-01"), 80, d("2026-12-14")))
    @Test fun doneWins() = assertEquals(TimeStatus.DONE, StatusRules.timeStatus(d("2026-11-01"), d("2026-12-01"), 100, d("2026-12-14")))
    @Test fun lastDayIsStillInProgress() = assertEquals(TimeStatus.IN_PROGRESS, StatusRules.timeStatus(d("2026-12-01"), d("2026-12-14"), 10, d("2026-12-14")))

    @Test fun notStartedFlagKeepsTimeStatus() {
        val s = StatusRules.state(d("2026-12-01"), d("2026-12-31"), 0, blocked = true, today = d("2026-12-14"))
        assertEquals(TimeStatus.IN_PROGRESS, s.time)
        assertTrue(s.notStarted)
        assertTrue(s.blocked)
    }

    @Test fun blockedDoesNotHideLateness() {
        val s = StatusRules.state(d("2026-10-01"), d("2026-11-30"), 30, blocked = true, today = d("2026-12-14"))
        assertEquals(TimeStatus.LATE, s.time)
        assertTrue(s.blocked)
        assertFalse(s.notStarted)
    }

    @Test fun durationIsInclusive() {
        assertEquals(1, StatusRules.durationDays(d("2027-01-01"), d("2027-01-01")))
        assertEquals(85, StatusRules.durationDays(d("2026-12-07"), d("2027-03-01")))
    }
}
