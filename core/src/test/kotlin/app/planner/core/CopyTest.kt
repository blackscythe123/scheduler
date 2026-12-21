package app.planner.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CopyTest {
    private val samples = listOf(
        Status(null, 0, 0), Status(80.0, 3, 0), Status(75.0, 0, 0), Status(69.2, 0, 6),
        Status(90.0, 1, 0, fromTotal = true), Status(90.0, 5, 0, fromTotal = true),
    )
    private val all = samples.flatMap { listOf(Copy.status(it, 75), Copy.short(it)) } + (1..3).map(Copy::labUnits)

    @Test fun status_copy_uses_the_agreed_plain_wording() {
        assertEquals("Safe to miss 3 more", Copy.status(Status(80.0, 3, 0), 75))
        assertEquals("Attend the next 6 in a row to get back to 75%", Copy.status(Status(69.2, 0, 6), 75))
        assertEquals("On the line. Don't miss the next one", Copy.status(Status(75.0, 0, 0), 75))
    }

    @Test fun copy_has_no_dashes_or_emoji() {
        val bad = Regex("[\u2012-\u2015\u2212]|[\\x{1F000}-\\x{1FAFF}]|[\u2600-\u27BF]")
        all.forEach { assertTrue(!bad.containsMatchIn(it), "\"$it\"") }
    }

    @Test fun singular_and_plural_are_right() {
        assertEquals("A 3-period lab counts as 1 class", Copy.labUnits(1))
        assertEquals("A 3-period lab counts as 2 classes", Copy.labUnits(2))
        assertTrue(Copy.status(Status(90.0, 1, 0, fromTotal = true), 75).contains("1 miss left"))
    }
}
