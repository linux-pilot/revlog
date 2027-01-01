package com.revlog.app.text

import com.revlog.app.data.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FormatTest {
    @Test fun `money is exact and uses Indian grouping`() {
        assertEquals(125050L, parseDecimal("1250.50", 2))
        assertEquals("₹1,25,000", money(12500000))
        assertEquals("₹1,250.50", money(125050))
        assertEquals(listOf("0", "999", "1,000", "99,999", "1,00,000", "1,23,45,678"),
            listOf(0L, 999L, 1000L, 99999L, 100000L, 12345678L).map(::grouped))
        assertEquals("1250.5", decimalText(125050, 2))
        assertEquals("100", decimalText(10000, 2))
        assertEquals(listOf("", "100", "1250.50"), listOf(0L, 10000L, 125050L).map(::costText))
    }

    @Test fun `bad amounts are refused`() = listOf("", ".", "abc", "-5", "99999999999").forEach { assertNull(it, parseDecimal(it, 2)) }

    @Test fun ordinals() = assertEquals(
        listOf("1st", "2nd", "3rd", "4th", "11th", "12th", "13th", "21st", "22nd"),
        listOf(1, 2, 3, 4, 11, 12, 13, 21, 22).map(::ordinal),
    )

    @Test fun `schedules read like the manual`() {
        assertEquals("500–750 km or 2 months from purchase", PlannedService(1, 1, 1, true, 500, 750, 2).schedule())
        assertEquals(
            "Every 5,000 km or 120 days",
            MaintenanceItem(1, 1, "General service", Action.SERVICE, 5000, 120, TimeUnit.DAYS).schedule(),
        )
    }
}
