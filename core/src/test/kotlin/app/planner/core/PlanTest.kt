package app.planner.core

import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ItemTest {
    private val mon = LocalDate.of(2026, 12, 21)

    @Test fun an_undated_task_shows_every_day_and_a_thought_never_does() {
        val task = Item(1, ItemKind.TASK, "Return library book")
        assertTrue(task.on(mon) && task.on(mon.plusDays(3)))
        assertFalse(Item(2, ItemKind.THOUGHT, "Idea").on(mon))
    }

    @Test fun a_repeating_task_is_done_only_on_the_day_it_was_ticked() {
        val gym = Item(1, ItemKind.EVENT, "Gym", repeat = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), time = LocalTime.of(18, 0))
        val ticked = gym.toggled(mon)
        assertTrue(ticked.doneFor(mon))
        assertFalse(ticked.doneFor(mon.plusDays(7)))
        assertFalse(ticked.toggled(mon).doneFor(mon))
        assertFalse(gym.on(mon.plusDays(1)))
    }

    @Test fun a_repeating_item_does_not_appear_before_its_start_date() {
        val gym = Item(1, ItemKind.EVENT, "Gym", repeat = setOf(DayOfWeek.MONDAY), date = mon)
        assertFalse(gym.on(mon.minusDays(7)))
        assertTrue(gym.on(mon.plusDays(7)))
    }
}

class AgendaTest {
    private val mon = LocalDate.of(2026, 12, 21)
    private val sun = LocalDate.of(2026, 12, 27)
    private val s = Seed.state()

    @Test fun a_day_lists_classes_and_meals_in_time_order() {
        val day = Agenda.day(s, mon)
        assertEquals(day.map { it.start }, day.map { it.start }.sortedWith(nullsLast()))
        assertEquals(Entry.Kind.MEAL, day.first().kind) // breakfast 6:50 comes before the 8:00 class
        assertTrue(day.any { it.kind == Entry.Kind.CLASS && it.title == "Automata and Formal Languages" })
    }

    @Test fun the_mess_serves_sunday_timings_on_sundays_and_declared_holidays() {
        val sunBreakfast = Agenda.day(s, sun).first { it.ref == "BREAKFAST" }
        assertEquals(LocalTime.of(7, 30), sunBreakfast.start)
        val hol = s.copy(specials = listOf(SpecialDay(mon, SpecialType.HOLIDAY, label = "Pongal")))
        assertEquals(LocalTime.of(7, 30), Agenda.day(hol, mon).first { it.ref == "BREAKFAST" }.start)
        assertEquals(LocalTime.of(6, 50), Agenda.day(s, mon).first { it.ref == "BREAKFAST" }.start)
    }

    @Test fun in_the_evening_the_next_class_is_tomorrows_first_and_friday_night_skips_the_weekend() {
        val (d, e) = Agenda.upcoming(s, LocalDateTime.of(mon, LocalTime.of(18, 0)))!!
        assertEquals(mon.plusDays(1), d)
        assertEquals("OE1", e.ref)
        val (d2, e2) = Agenda.upcoming(s, LocalDateTime.of(mon.plusDays(4), LocalTime.of(18, 0)))!!
        assertEquals(mon.plusDays(7), d2)
        assertEquals("1601", e2.ref)
    }

    @Test fun once_today_is_over_the_today_views_show_tomorrow() {
        val (d1, rows1) = Agenda.ahead(s, LocalDateTime.of(mon, LocalTime.of(12, 0)))
        assertEquals(mon, d1)
        assertTrue(rows1.all { it.end == null || it.end!! > LocalTime.NOON })
        val (d2, rows2) = Agenda.ahead(s, LocalDateTime.of(mon, LocalTime.of(21, 0)))
        assertEquals(mon.plusDays(1), d2)
        assertEquals("OE1", rows2.first { it.kind == Entry.Kind.CLASS }.ref)
    }

    @Test fun now_and_next_find_the_running_and_following_class() {
        val (now, next) = Agenda.nowAndNext(s, LocalDateTime.of(mon, LocalTime.of(8, 50)))
        assertEquals("1603", now?.ref)
        assertEquals("OE1", next?.ref)
    }
}

class RemindersTest {
    private val mon = LocalDate.of(2026, 12, 21)
    private val s = Seed.state()

    /** Bug 2026-12-21: after a gap of over an hour, the reminder that woke the phone was skipped. */
    @Test fun the_reminder_that_wakes_the_phone_is_shown_even_after_hours_of_quiet() {
        val armed = LocalDateTime.of(mon, LocalTime.of(7, 50))
        val woke = armed.plusSeconds(1)
        val due = Reminders.dueOnWake(s, woke, armed, shown = emptySet())
        assertEquals(listOf(armed), due.map { it.at })
    }

    @Test fun a_reminder_already_shown_is_not_shown_again_and_old_ones_do_not_flood_in() {
        val armed = LocalDateTime.of(mon, LocalTime.of(7, 50))
        val first = Reminders.dueOnWake(s, armed.plusSeconds(1), armed, emptySet())
        assertTrue(Reminders.dueOnWake(s, armed.plusSeconds(5), armed, first.map { it.key }.toSet()).isEmpty())
        // Woken late in the afternoon with nothing armed: nothing from the morning is replayed.
        assertTrue(Reminders.dueOnWake(s, LocalDateTime.of(mon, LocalTime.of(17, 0)), null, emptySet()).isEmpty())
    }

    @Test fun a_class_is_reminded_ten_minutes_before_it_starts() {
        val r = Reminders.next(s, LocalDateTime.of(mon, LocalTime.of(7, 0)))
        assertNotNull(r)
        assertEquals(LocalDateTime.of(mon, LocalTime.of(7, 50)), r.at)
        assertEquals(Reminder.Kind.CLASS, r.kind)
    }

    @Test fun the_check_in_comes_every_class_day_and_not_on_sunday() {
        val week = Reminders.between(s, LocalDateTime.of(mon, LocalTime.MIN), LocalDateTime.of(mon.plusDays(6), LocalTime.MAX))
        val checkIns = week.filter { it.kind == Reminder.Kind.CHECK_IN }
        assertEquals((0L..4L).map { LocalDateTime.of(mon.plusDays(it), LocalTime.of(20, 30)) }, checkIns.map { it.at })
    }

    @Test fun the_all_present_action_dismisses_the_check_in_it_came_from() {
        val ci = Reminders.between(s, mon.atStartOfDay(), mon.atTime(23, 0)).first { it.kind == Reminder.Kind.CHECK_IN }
        assertEquals(Reminder.checkInKey(mon), ci.key)
    }

    @Test fun nothing_rings_in_quiet_hours() {
        val late = s.copy(prefs = s.prefs.copy(checkIn = LocalTime.of(23, 30)))
        val day = Reminders.between(late, LocalDateTime.of(mon, LocalTime.MIN), LocalDateTime.of(mon, LocalTime.MAX))
        assertTrue(day.none { it.kind == Reminder.Kind.CHECK_IN })
    }

    @Test fun zero_minutes_turns_class_reminders_off_and_a_cancelled_class_is_never_reminded() {
        val off = s.copy(prefs = s.prefs.copy(remindBefore = 0))
        assertTrue(Reminders.between(off, mon.atStartOfDay(), mon.atTime(23, 0)).none { it.kind == Reminder.Kind.CLASS })
        val cancelled = s.copy(changes = listOf(Change.Cancel(1, mon, 0, Scope.Once)))
        assertTrue(Reminders.between(cancelled, mon.atStartOfDay(), mon.atTime(12, 0)).none { it.ref == "1601@0" })
    }

    @Test fun a_ticked_task_is_not_reminded() {
        val t = Item(5, ItemKind.TASK, "Pay fees", date = mon, time = LocalTime.of(17, 0))
        val withTask = s.copy(items = listOf(t))
        assertTrue(Reminders.between(withTask, mon.atStartOfDay(), mon.atTime(18, 0)).any { it.ref == "5" })
        val done = s.copy(items = listOf(t.toggled(mon)))
        assertTrue(Reminders.between(done, mon.atStartOfDay(), mon.atTime(18, 0)).none { it.ref == "5" })
    }
}

class StoreTest {
    private val mon = LocalDate.of(2026, 12, 21)

    @Test fun the_saved_file_round_trips_every_kind_of_change_and_layout() {
        val s = Seed.state().copy(
            changes = listOf(
                Change.Swap(1, mon, 0, mon.plusDays(1), 2, Scope.Once),
                Change.Replace(2, mon, 1, "1604", Scope.FromNow),
                Change.Extend(3, mon, 4, 1, Scope.Until(mon.plusDays(14))),
                Change.Cancel(4, mon, 7, Scope.Once),
            ),
            specials = listOf(SpecialDay(mon.plusDays(5), SpecialType.WORKING, DayOfWeek.MONDAY)),
            sessions = listOf(Session(SessionKey(mon, 0), "1601", Mark.PRESENT), Session(SessionKey(mon, 1), "1603", null)),
            baselines = mapOf("1601" to Baseline(20, 24)),
            items = listOf(Item(9, ItemKind.EVENT, "Gym", category = Category.GYM, repeat = setOf(DayOfWeek.MONDAY), time = LocalTime.of(18, 0))),
            feed = Presets.everything.copy(mode = LayoutMode.FREE),
        )
        assertEquals(s, Codec.decode(Codec.encode(s)))
    }

    @Test fun saved_change_names_are_short_and_stable_so_renaming_code_never_breaks_old_files() {
        val text = Codec.encode(Seed.state().copy(changes = listOf(Change.Swap(1, mon, 0, mon, 1, Scope.Until(mon)), Change.Cancel(2, mon, 3, Scope.FromNow))))
        assertTrue(""""t":"swap"""" in text && """"t":"until"""" in text && """"t":"cancel"""" in text && """"t":"from_now"""" in text, text)
        assertFalse("app.planner" in text)
    }

    @Test fun a_broken_file_reads_as_null_instead_of_crashing() {
        assertNull(Codec.decode("{not json"))
        assertNull(Codec.decode("""{"subjects":[]}"""))
    }

    @Test fun every_preset_is_a_valid_page_with_known_cards() {
        for ((name, p) in Presets.all) {
            assertTrue(p.grid.cards.all { CardId.of(it.id) != null }, name)
            p.grid.toFree() // throws if anything overlaps
        }
    }

    @Test fun reconcile_adds_held_classes_unmarked_and_keeps_marks() {
        val s = Seed.state().copy(prefs = Prefs(trackFrom = mon, setupDone = true))
        val r = s.reconciled(LocalDateTime.of(mon, LocalTime.of(10, 0)))
        assertEquals(listOf(0, 1), r.sessions.map { it.key.period }) // 8:00 and 8:45 classes have ended
        val marked = r.mark(SessionKey(mon, 0), Mark.PRESENT).reconciled(LocalDateTime.of(mon, LocalTime.of(16, 0)))
        assertEquals(Mark.PRESENT, marked.sessions.first { it.key.period == 0 }.mark)
        assertEquals(7, marked.sessions.size) // 8 periods, mentor hour not counted; each OE period is its own class
    }

    @Test fun marking_a_two_period_class_marks_both_periods() {
        val s = Seed.state().copy(prefs = Prefs(trackFrom = mon, setupDone = true)).reconciled(LocalDateTime.of(mon, LocalTime.of(16, 0)))
        val oe = Agenda.day(s, mon).first { it.ref == "OE1" }
        assertEquals(2, oe.sessions.size)
        val marked = s.markBlock(mon, oe.block!!, Mark.PRESENT)
        assertEquals(Count(2, 2), marked.book.count("OE1"))
        assertEquals(Mark.PRESENT, Agenda.day(marked, mon).first { it.ref == "OE1" }.mark)
    }

    @Test fun a_new_id_is_never_reused() {
        val (a, s1) = Seed.state().newId()
        val (b, _) = s1.newId()
        assertTrue(a != b)
    }
}
