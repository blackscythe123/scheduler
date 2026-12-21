package app.planner.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AttendanceMathTest {
    private fun st(a: Int, t: Int, target: Int = 75) = AttendanceMath.status(Count(a, t), target)

    @Test fun no_classes_held_means_no_percent_and_no_advice() {
        val s = st(0, 0)
        assertNull(s.percent); assertEquals(Tone.NO_CLASSES, s.tone)
    }

    @Test fun can_miss_is_the_largest_number_that_keeps_you_at_target() {
        // 30 of 36: missing 4 gives 30/40 = 75 % exactly; missing 5 gives 73.2 %
        assertEquals(4, st(30, 36).canMiss)
    }

    @Test fun exactly_on_target_is_on_the_line_not_below() {
        val s = st(3, 4)
        assertEquals(0, s.canMiss); assertEquals(0, s.mustAttend); assertEquals(Tone.ON_THE_LINE, s.tone)
    }

    @Test fun must_attend_is_the_fewest_classes_in_a_row_to_get_back() {
        // 18 of 26 (69.2 %): after 6 in a row, 24/32 = 75 %; after 5, 23/31 = 74.2 %
        assertEquals(6, st(18, 26).mustAttend)
    }

    @Test fun integer_maths_never_rounds_75_down_to_74_99() {
        for (t in 4..400 step 4) assertEquals(0, st(t * 3 / 4, t).mustAttend, "at $t held")
    }

    @Test fun the_target_can_be_changed() {
        assertEquals(1, st(17, 20, target = 80).canMiss) // 17/21 = 80.95 %, 17/22 = 77.3 %
    }

    @Test fun target_and_lab_units_are_kept_in_range() {
        assertFailsWith<IllegalArgumentException> { AttendanceSettings(target = 40) }
        assertFailsWith<IllegalArgumentException> { AttendanceSettings(labUnits = 4) }
        AttendanceSettings(labUnits = 2) // 2 is allowed
    }
}

class AttendanceBookTest {
    private val subjects = Sample.subjects
    private val d = LocalDate.of(2026, 12, 14)
    private fun s(id: String, mark: Mark?, p: Int, day: Long = 0) = Session(SessionKey(d.plusDays(day), p), id, mark)

    @Test fun present_and_absent_count_cancelled_and_unmarked_do_not() {
        val b = AttendanceBook(subjects, listOf(
            s("1601", Mark.PRESENT, 0), s("1601", Mark.ABSENT, 1), s("1601", Mark.CANCELLED, 2), s("1601", null, 3),
        ))
        assertEquals(Count(1, 2), b.count("1601"))
    }

    @Test fun clearing_a_mark_makes_the_class_unmarked_again() {
        val cleared = s("1601", Mark.PRESENT, 0).copy(mark = null)
        val b = AttendanceBook(subjects, listOf(cleared))
        assertEquals(Count(0, 0), b.count("1601"))
        assertEquals(listOf(cleared), b.unmarked())
    }

    @Test fun setup_counts_are_added_to_tracked_classes() {
        val b = AttendanceBook(subjects, listOf(s("1603", Mark.ABSENT, 0)), mapOf("1603" to Baseline(18, 24)))
        assertEquals(Count(18, 25), b.count("1603"))
    }

    @Test fun a_lab_block_counts_as_the_chosen_number_of_classes() {
        val sessions = listOf(s("1611", Mark.PRESENT, 5), s("1611", Mark.ABSENT, 5, day = 7))
        for (u in 1..3) {
            val b = AttendanceBook(subjects, sessions, settings = AttendanceSettings(labUnits = u))
            assertEquals(Count(u, 2 * u), b.count("1611"), "lab units $u")
        }
    }

    @Test fun uncounted_periods_never_enter_the_total() {
        val b = AttendanceBook(subjects, listOf(s("TUT", Mark.ABSENT, 0), s("1601", Mark.PRESENT, 1)))
        assertEquals(Count(1, 1), b.total())
    }

    @Test fun rule_both_takes_the_stricter_of_subject_and_total() {
        // Automata 3/4 (on the line), IoT 20/20: total 23/24 can miss many, subject can miss 0
        val sessions = (0 until 4).map { s("1601", if (it < 3) Mark.PRESENT else Mark.ABSENT, it) } +
            (0 until 20).map { s("1602", Mark.PRESENT, it % 8, day = 1L + it / 8) }
        val both = AttendanceBook(subjects, sessions, settings = AttendanceSettings(rule = AttendanceRule.BOTH))
        assertEquals(0, both.status("1601").canMiss)
        val total = AttendanceBook(subjects, sessions, settings = AttendanceSettings(rule = AttendanceRule.TOTAL))
        assertTrue(total.status("1601").canMiss > 0)
        assertTrue(total.status("1601").fromTotal)
    }

    @Test fun rule_both_asks_for_the_larger_catch_up() {
        val sessions = listOf(s("1601", Mark.ABSENT, 0), s("1601", Mark.ABSENT, 1), s("1602", Mark.PRESENT, 2))
        val b = AttendanceBook(subjects, sessions, settings = AttendanceSettings(rule = AttendanceRule.BOTH))
        val own = AttendanceMath.status(b.count("1601"), 75).mustAttend
        val tot = b.totalStatus().mustAttend
        assertEquals(maxOf(own, tot), b.status("1601").mustAttend)
    }
}

class SessionsTest {
    private val mon = LocalDate.of(2026, 12, 21)
    private val tt = Timetable(Sample.week)
    private val subjects = Sample.subjects
    private fun at(h: Int, m: Int = 0) = LocalDateTime.of(mon, LocalTime.of(h, m))

    @Test fun only_classes_that_have_ended_are_held() {
        val held = Sessions.held(tt, subjects, mon, at(9, 30)).map { it.second }
        assertEquals(listOf("1601", "1603"), held)
    }

    @Test fun each_theory_period_is_its_own_class() {
        val held = Sessions.held(tt, subjects, mon, at(18)).map { it.first.period }
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 6), held) // mentor hour (P8) not counted
    }

    @Test fun a_lab_block_is_one_class_held_when_the_block_ends() {
        val tue = mon.plusDays(1)
        assertTrue(Sessions.held(tt, subjects, tue, LocalDateTime.of(tue, LocalTime.of(15, 0))).none { it.second == "1611" })
        val held = Sessions.held(tt, subjects, tue, LocalDateTime.of(tue, LocalTime.of(16, 0))).filter { it.second == "1611" }
        assertEquals(listOf(5), held.map { it.first.period })
    }

    @Test fun a_cancelled_class_is_not_held() {
        val t = tt.withChange(Change.Cancel(1, mon, 0, Scope.Once))
        assertTrue(Sessions.held(t, subjects, mon, at(18)).none { it.first.period == 0 })
    }

    /** Regression (found in mockup v2): replacing a class that already happened left its mark on the old subject. */
    @Test fun changing_a_class_that_already_happened_moves_its_mark_to_the_subject_taught() {
        val before = listOf(Session(SessionKey(mon, 0), "1601", Mark.PRESENT))
        val t = tt.withChange(Change.Replace(1, mon, 0, "1604", Scope.Once))
        val after = Sessions.reconcile(t, subjects, before, listOf(mon), at(18)).sessions
        val s = after.first { it.key.period == 0 }
        assertEquals("1604", s.subjectId); assertEquals(Mark.PRESENT, s.mark)
    }

    @Test fun cancelling_a_marked_class_stops_it_counting_but_parks_the_mark() {
        val before = listOf(Session(SessionKey(mon, 0), "1601", Mark.ABSENT))
        val t = tt.withChange(Change.Cancel(1, mon, 0, Scope.Once))
        val r = Sessions.reconcile(t, subjects, before, listOf(mon), at(18))
        assertTrue(r.sessions.none { it.key.period == 0 })
        assertEquals(listOf(Session(SessionKey(mon, 0), "1601", Mark.ABSENT)), r.parked)
    }

    @Test fun making_a_marked_day_a_holiday_never_loses_marks_silently() {
        val before = listOf(Session(SessionKey(mon, 0), "1601", Mark.PRESENT), Session(SessionKey(mon, 1), "1603", null))
        val t = tt.withSpecial(SpecialDay(mon, SpecialType.HOLIDAY))
        val r = Sessions.reconcile(t, subjects, before, listOf(mon), at(18))
        assertTrue(r.sessions.isEmpty())
        assertEquals(listOf(Session(SessionKey(mon, 0), "1601", Mark.PRESENT)), r.parked)
    }

    /** Bug 2026-12-21 (emulator): emptying the timetable turned 7 PRESENT marks into CANCELLED for good. */
    @Test fun a_class_that_comes_back_gets_its_old_mark_back() {
        val before = Sessions.held(tt, subjects, mon, at(18)).map { (k, id) -> Session(k, id, Mark.PRESENT) }
        val holiday = tt.withSpecial(SpecialDay(mon, SpecialType.HOLIDAY))
        val gone = Sessions.reconcile(holiday, subjects, before, listOf(mon), at(18))
        assertTrue(gone.sessions.isEmpty())
        val back = Sessions.reconcile(tt, subjects, gone.sessions, listOf(mon), at(18), gone.parked)
        assertEquals(before, back.sessions)
        assertTrue(back.parked.isEmpty())
    }

    @Test fun removing_a_cancel_brings_the_absent_mark_back() {
        val before = listOf(Session(SessionKey(mon, 0), "1601", Mark.ABSENT))
        val cancelled = Sessions.reconcile(tt.withChange(Change.Cancel(1, mon, 0, Scope.Once)), subjects, before, listOf(mon), at(18))
        val back = Sessions.reconcile(tt, subjects, cancelled.sessions, listOf(mon), at(18), cancelled.parked)
        assertEquals(Mark.ABSENT, back.sessions.first { it.key.period == 0 }.mark)
    }

    @Test fun reconcile_adds_newly_held_classes_as_unmarked_and_keeps_existing_marks() {
        val before = listOf(Session(SessionKey(mon, 0), "1601", Mark.ABSENT))
        val after = Sessions.reconcile(tt, subjects, before, listOf(mon), at(9, 30)).sessions
        assertEquals(listOf(Mark.ABSENT, null), after.map { it.mark })
    }

    @Test fun reconcile_never_changes_the_number_of_marked_records() {
        val marks = Sessions.held(tt, subjects, mon, at(18)).map { (k, id) -> Session(k, id, Mark.PRESENT) }
        val changes = listOf(
            Change.Swap(1, mon, 0, mon, 1, Scope.Once), Change.Replace(2, mon, 2, "1661", Scope.Once),
            Change.Extend(3, mon, 4, 1, Scope.Once), Change.Cancel(4, mon, 6, Scope.Once),
        )
        var t = tt
        var r = Sessions.Reconciled(marks, emptyList())
        for (c in changes) {
            t = t.withChange(c); r = Sessions.reconcile(t, subjects, r.sessions, listOf(mon), at(18), r.parked)
            assertEquals(marks.size, r.sessions.count { it.mark != null } + r.parked.size, "after $c")
        }
    }
}
