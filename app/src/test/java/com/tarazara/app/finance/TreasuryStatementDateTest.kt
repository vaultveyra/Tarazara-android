package com.tarazara.app.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.TimeZone

class TreasuryStatementDateTest {
    private val utc = TimeZone.getTimeZone("UTC")

    @Test
    fun parsesStrictIsoDateAtLocalMidnight() {
        val start = parseTreasuryStatementDateStartMillis("2026-12-27", utc)
        assertEquals(1_798_329_600_000L, start)
    }

    @Test
    fun rejectsInvalidAndNonIsoDates() {
        assertNull(parseTreasuryStatementDateStartMillis("2025-02-29", utc))
        assertNull(parseTreasuryStatementDateStartMillis("2026-13-01", utc))
        assertNull(parseTreasuryStatementDateStartMillis("27-12-2026", utc))
        assertNull(parseTreasuryStatementDateStartMillis("2026-12-27x", utc))
    }

    @Test
    fun nextDayBoundaryUsesCalendarDay() {
        val start = requireNotNull(parseTreasuryStatementDateStartMillis("2026-12-27", utc))
        val next = nextTreasuryStatementDayStartMillis(start, utc)
        assertEquals(86_400_000L, next - start)
    }

    @Test
    fun nextDayBoundaryRespectsDaylightSavingTransitions() {
        val berlin = TimeZone.getTimeZone("Europe/Berlin")
        val start = requireNotNull(parseTreasuryStatementDateStartMillis("2026-03-29", berlin))
        val next = nextTreasuryStatementDayStartMillis(start, berlin)
        assertEquals(23L * 60L * 60L * 1000L, next - start)
    }
}
