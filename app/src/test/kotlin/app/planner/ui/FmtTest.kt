package app.planner.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.LocalDate

class FmtTest {
    private val today = LocalDate.of(2026, 12, 21)

    @Test
    fun a_day_heading_never_says_the_same_date_twice() {
        assertEquals("Today, Mon 21 Dec", Fmt.heading(today, today))
        assertEquals("Yesterday, Sun 20 Dec", Fmt.heading(today.minusDays(1), today))
        assertEquals("Fri 18 Dec", Fmt.heading(today.minusDays(3), today))
    }
}
