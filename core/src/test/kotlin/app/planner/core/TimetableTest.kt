package app.planner.core

import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class TimetableTest {
    private val mon = LocalDate.of(2026, 12, 21)
    private val tue = mon.plusDays(1)
    private val fri = mon.plusDays(4)
    private val sat = mon.plusDays(5)
    private val sun = mon.plusDays(6)
    private val tt = Timetable(Sample.week)

    private fun subjects(t: Timetable, d: LocalDate) = (t.plan(d) as DayPlan.Classes).slots.map { it.subjectId }

    @Test fun a_plain_weekday_follows_the_base_week() {
        assertEquals(listOf("1601", "1603", "OE1", "OE1", "1604", "1602", "1662", "MEN"), subjects(tt, mon))
    }

    @Test fun weekends_have_no_classes_unless_made_a_working_day() {
        assertEquals(OffReason.WEEKEND, (tt.plan(sat) as DayPlan.Off).reason)
        assertEquals(OffReason.WEEKEND, (tt.plan(sun) as DayPlan.Off).reason)
    }

    @Test fun a_working_saturday_runs_the_chosen_weekday_timetable() {
        val t = tt.withSpecial(SpecialDay(sat, SpecialType.WORKING, FRIDAY))
        assertEquals(Sample.week.days[FRIDAY], subjects(t, sat))
    }

    @Test fun a_working_sunday_can_follow_monday() {
        val t = tt.withSpecial(SpecialDay(sun, SpecialType.WORKING, MONDAY))
        assertEquals(Sample.week.days[MONDAY], subjects(t, sun))
    }

    @Test fun a_holiday_on_a_weekday_has_no_classes() {
        val t = tt.withSpecial(SpecialDay(fri, SpecialType.HOLIDAY, label = "Christmas"))
        assertEquals(OffReason.HOLIDAY, (t.plan(fri) as DayPlan.Off).reason)
    }

    @Test fun exam_days_pause_classes() {
        val t = tt.withSpecial(SpecialDay(tue, SpecialType.EXAM))
        assertEquals(OffReason.EXAM, (t.plan(tue) as DayPlan.Off).reason)
    }

    @Test fun days_outside_the_semester_have_no_classes() {
        val t = Timetable(Sample.week, semester = mon..mon.plusDays(3))
        assertIs<DayPlan.Classes>(t.plan(mon))
        assertEquals(OffReason.OUTSIDE_SEMESTER, (t.plan(fri) as DayPlan.Off).reason)
    }

    @Test fun removing_a_special_day_restores_the_normal_day() {
        val t = tt.withSpecial(SpecialDay(fri, SpecialType.HOLIDAY)).withoutSpecial(fri)
        assertEquals(Sample.week.days[FRIDAY], subjects(t, fri))
    }

    @Test fun a_swap_within_the_same_day_trades_both_periods() {
        val t = tt.withChange(Change.Swap(1, mon, 0, mon, 1, Scope.Once))
        val s = subjects(t, mon)
        assertEquals("1603", s[0]); assertEquals("1601", s[1])
    }

    @Test fun a_swap_across_days_changes_both_days() {
        val t = tt.withChange(Change.Swap(1, mon, 0, tue, 2, Scope.Once))
        assertEquals("1601", subjects(t, mon)[0]) // Tue P3 is Automata too
        val t2 = tt.withChange(Change.Swap(2, mon, 1, tue, 3, Scope.Once))
        assertEquals("1604", subjects(t2, mon)[1])
        assertEquals("1603", subjects(t2, tue)[3])
    }

    @Test fun a_one_off_change_does_not_touch_next_week() {
        val t = tt.withChange(Change.Replace(1, mon, 0, "1604", Scope.Once))
        assertEquals("1604", subjects(t, mon)[0])
        assertEquals("1601", subjects(t, mon.plusWeeks(1))[0])
    }

    @Test fun a_from_now_on_change_repeats_every_week_but_not_before() {
        val t = tt.withChange(Change.Replace(1, mon, 0, "1604", Scope.FromNow))
        assertEquals("1604", subjects(t, mon.plusWeeks(3))[0])
        assertEquals("1601", subjects(t, mon.minusWeeks(1))[0])
        assertEquals("OE1", subjects(t, tue)[0]) // other weekdays untouched
    }

    @Test fun a_dated_change_stops_after_its_last_day() {
        val t = tt.withChange(Change.Replace(1, mon, 0, "1604", Scope.Until(mon.plusWeeks(2))))
        assertEquals("1604", subjects(t, mon.plusWeeks(2))[0])
        assertEquals("1601", subjects(t, mon.plusWeeks(3))[0])
    }

    @Test fun a_weekly_swap_across_days_uses_the_matching_week_for_each_leg() {
        val t = tt.withChange(Change.Swap(1, mon, 1, tue, 3, Scope.FromNow))
        assertEquals("1604", subjects(t, mon.plusWeeks(2))[1])
        assertEquals("1603", subjects(t, tue.plusWeeks(2))[3])
    }

    @Test fun extending_a_class_takes_over_the_next_periods() {
        val t = tt.withChange(Change.Extend(1, mon, 4, 2, Scope.Once))
        val s = subjects(t, mon)
        assertEquals(listOf("1604", "1604", "1604"), s.subList(4, 7))
    }

    @Test fun extending_the_last_period_does_not_crash() {
        val t = tt.withChange(Change.Extend(1, mon, 7, 2, Scope.Once))
        assertEquals(8, subjects(t, mon).size)
    }

    @Test fun a_cancelled_period_is_marked_and_tagged() {
        val t = tt.withChange(Change.Cancel(1, mon, 0, Scope.Once))
        val slot = (t.plan(mon) as DayPlan.Classes).slots[0]
        assertTrue(slot.cancelled); assertEquals(ChangeTag.CANCELLED, slot.tag)
    }

    @Test fun undoing_a_change_restores_the_day() {
        val t = tt.withChange(Change.Replace(9, mon, 0, "1604", Scope.Once)).withoutChange(9)
        assertEquals(Sample.week.days[MONDAY], subjects(t, mon))
    }

    @Test fun a_lab_spanning_the_tea_break_is_one_block() {
        val blocks = tt.blocks(tt.plan(tue) as DayPlan.Classes)
        assertEquals(listOf(5, 6, 7), blocks.last().periods)
    }

    @Test fun blocks_never_merge_across_lunch() {
        val t = tt.withChange(Change.Replace(1, mon, 5, "1604", Scope.Once)) // P5 and P6 both Big Data
        val blocks = t.blocks(t.plan(mon) as DayPlan.Classes)
        assertTrue(blocks.none { 4 in it.periods && 5 in it.periods })
    }

    @Test fun a_working_day_needs_a_timetable_to_follow() {
        kotlin.test.assertFailsWith<IllegalArgumentException> { SpecialDay(sat, SpecialType.WORKING) }
    }
}
