package app.planner.core

import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class SubjectCalendarTest {
    private val mon = LocalDate.of(2026, 12, 14)
    private val today = LocalDate.of(2026, 12, 21)
    private val s = Seed.state().let { it.copy(prefs = it.prefs.copy(trackFrom = mon)) }
        .reconciled(LocalDateTime.of(today, LocalTime.of(20, 0)))

    private fun busiest(): Pair<String, LocalDate> = s.sessions.groupBy { it.subjectId to it.key.date }
        .maxBy { it.value.size }.key

    @Test fun a_future_day_can_never_be_marked() {
        val sub = s.sessions.first().subjectId
        assertEquals(DayTap.FUTURE, SubjectCalendar.tap(s, sub, today.plusDays(1), today))
        assertSame(s, SubjectCalendar.markDay(s, sub, today.plusDays(1), Mark.PRESENT, today))
    }

    @Test fun marking_a_day_marks_every_class_of_that_subject_that_day_and_nothing_else() {
        val (sub, day) = busiest()
        val after = SubjectCalendar.markDay(s, sub, day, Mark.ABSENT, today)
        assertTrue(SubjectCalendar.classes(after, sub, day).all { it.mark == Mark.ABSENT })
        val others = after.sessions.filterNot { it.subjectId == sub && it.key.date == day }
        assertTrue(others.all { it.mark == null })
        assertEquals(DayLook.ABSENT, SubjectCalendar.month(after, sub, YearMonth.from(day))[day])
    }

    @Test fun clearing_a_day_brings_it_back_to_not_marked() {
        val (sub, day) = busiest()
        val marked = SubjectCalendar.markDay(s, sub, day, Mark.PRESENT, today)
        val cleared = SubjectCalendar.markDay(marked, sub, day, null, today)
        assertEquals(DayLook.UNMARKED, SubjectCalendar.month(cleared, sub, YearMonth.from(day))[day])
    }

    @Test fun a_day_with_one_present_and_one_absent_shows_as_mixed() {
        val (sub, day) = busiest()
        val list = SubjectCalendar.classes(s, sub, day)
        if (list.size < 2) return
        val mixed = s.mark(list[0].key, Mark.PRESENT).mark(list[1].key, Mark.ABSENT)
        assertEquals(DayLook.MIXED, SubjectCalendar.look(SubjectCalendar.classes(mixed, sub, day)))
    }

    @Test fun starting_earlier_adds_the_missed_classes_unmarked_and_keeps_every_mark() {
        val (sub, day) = busiest()
        val marked = SubjectCalendar.markDay(s, sub, day, Mark.PRESENT, today)
        val now = LocalDateTime.of(today, LocalTime.of(20, 0))
        val earlier = SubjectCalendar.startFrom(marked, mon.minusDays(7), now)
        assertEquals(mon.minusDays(7), earlier.prefs.trackFrom)
        assertTrue(earlier.sessions.any { it.key.date.isBefore(mon) && it.mark == null })
        assertTrue(SubjectCalendar.classes(earlier, sub, day).all { it.mark == Mark.PRESENT })
        assertEquals(DayTap.MARK, SubjectCalendar.tap(earlier, sub, earlier.sessions.first { it.key.date.isBefore(mon) && it.subjectId == sub }.key.date, today))
        // Never later, never into the future.
        assertSame(marked, SubjectCalendar.startFrom(marked, mon.plusDays(2), now))
        assertSame(marked, SubjectCalendar.startFrom(marked, today.plusDays(1), now))
    }

    @Test fun days_before_tracking_offer_to_start_counting_and_empty_days_say_no_class() {
        val sub = s.sessions.first().subjectId
        assertEquals(DayTap.BEFORE_TRACKING, SubjectCalendar.tap(s, sub, mon.minusDays(3), today))
        val noClass = (0L..6L).map { mon.plusDays(it) }.first { SubjectCalendar.classes(s, sub, it).isEmpty() }
        assertEquals(DayTap.NO_CLASS, SubjectCalendar.tap(s, sub, noClass, today))
        assertNull(SubjectCalendar.month(s, sub, YearMonth.from(mon))[noClass])
    }
}
