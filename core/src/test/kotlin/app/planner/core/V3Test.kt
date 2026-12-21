package app.planner.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class V3Test {
    private val mon = LocalDate.of(2026, 12, 14)
    private val wed = mon.plusDays(2)
    private val friEvening = LocalDateTime.of(mon.plusDays(4), LocalTime.of(20, 0))

    /** Tracking from Monday 14 Dec; every class up to Friday evening held, all marked present. */
    private fun marked(): AppState {
        val s = Seed.state().let { it.copy(prefs = it.prefs.copy(trackFrom = mon, setupDone = true)) }.reconciled(friEvening)
        return s.copy(sessions = s.sessions.map { it.copy(mark = Mark.PRESENT) })
    }

    private fun subjectAt(s: AppState, d: LocalDate, p: Int) = (s.timetable.plan(d) as DayPlan.Classes).slots[p].subjectId

    /** First two periods of Monday that hold different counted, non-lab subjects. */
    private fun twoPeriods(s: AppState): Pair<Int, Int> {
        val row = (s.timetable.plan(mon) as DayPlan.Classes).slots
        val ok = row.filter { it.subjectId != null && s.subjectMap[it.subjectId]!!.let { x -> x.counted && !x.isLab } }
        val a = ok.first()
        val b = ok.first { it.subjectId != a.subjectId && it.period != a.period }
        return a.period to b.period
    }

    @Test
    fun a_swap_entered_two_days_late_moves_the_mark_to_the_subject_actually_taught() {
        val s = marked()
        val (p, q) = twoPeriods(s)
        val before = subjectAt(s, mon, p)!!
        val other = subjectAt(s, mon, q)!!
        val after = s.withActually(mon, p, Actually.Swapped(mon, q), Scope.Once, friEvening)
        val ses = after.sessions.single { it.key == SessionKey(mon, p) }
        assertEquals(other, ses.subjectId)
        assertEquals(Mark.PRESENT, ses.mark, "the period you attended keeps its mark")
        assertEquals(s.sessions.count { it.mark == Mark.PRESENT }, after.sessions.count { it.mark == Mark.PRESENT })
        assertNotEquals(before, other)
    }

    @Test
    fun a_late_no_class_sets_the_mark_aside_and_removing_it_brings_the_mark_back() {
        val s = marked().let { st -> st.mark(SessionKey(mon, twoPeriods(st).first), Mark.ABSENT) }
        val p = twoPeriods(s).first
        val sid = subjectAt(s, mon, p)!!
        val held = s.book.count(sid).held
        val cancelled = s.withActually(mon, p, Actually.NoClass, Scope.Once, friEvening)
        assertNull(cancelled.sessions.firstOrNull { it.key == SessionKey(mon, p) })
        assertEquals(Mark.ABSENT, cancelled.parked.single { it.key == SessionKey(mon, p) }.mark)
        assertEquals(held - 1, cancelled.book.count(sid).held)
        val change = cancelled.changes.last()
        val restored = cancelled.copy(changes = cancelled.changes - change).reconciled(friEvening)
        assertEquals(Mark.ABSENT, restored.sessions.single { it.key == SessionKey(mon, p) }.mark)
    }

    @Test
    fun the_mark_buttons_show_what_each_mark_would_do() {
        val s = marked()
        val p = twoPeriods(s).first
        val sid = subjectAt(s, mon, p)!!
        val key = SessionKey(mon, p)
        val absent = Effects.after(s, sid, listOf(key), Mark.ABSENT)
        val present = Effects.after(s, sid, listOf(key), Mark.PRESENT)
        assertTrue(absent.percent!! < present.percent!!)
        assertEquals(100.0, present.percent)
    }

    @Test
    fun starting_a_new_semester_files_the_old_one_and_starts_counting_fresh() {
        val s = marked().copy(semesterName = "Semester 6", baselines = mapOf("x" to Baseline(1, 2)))
        val total = s.book.total()
        val jan = LocalDate.of(2027, 1, 4)
        val next = Semesters.startNew(s, Semesters.nextName(s.semesterName), jan, LocalDateTime.of(jan, LocalTime.of(7, 0)))
        val rec = next.semesters.single()
        assertEquals("Semester 6", rec.name)
        assertEquals(total.attended, rec.attended)
        assertEquals(total.held, rec.held)
        assertEquals(mon, rec.from)
        assertEquals("Semester 7", next.semesterName)
        assertEquals(jan, next.prefs.trackFrom)
        assertTrue(next.sessions.isEmpty() && next.baselines.isEmpty() && next.changes.isEmpty())
        assertEquals(s.week, next.week, "the class timetable is kept for editing")
        assertEquals("Odd sem (next)", Semesters.nextName("Odd sem"))
    }

    @Test
    fun a_hidden_timetable_leaves_today_and_deleting_it_removes_its_rows() {
        val (gym, s1) = Routines.add(Seed.state(), "Gym")
        val (rowId, s2) = s1.newId()
        val s = s2.copy(items = s2.items + Item(rowId, ItemKind.EVENT, "Gym", time = LocalTime.of(18, 0), repeat = setOf(mon.dayOfWeek), routineId = gym))
        assertTrue(Agenda.day(s, mon).single { it.title == "Gym" }.routine)
        assertFalse(Agenda.day(Routines.show(s, gym, false), mon).any { it.title == "Gym" })
        val gone = Routines.remove(s, gym)
        assertTrue(gone.routines.isEmpty() && gone.items.none { it.routineId == gym })
    }

    @Test
    fun an_event_during_a_class_is_a_clash_but_meals_and_cancelled_classes_are_not() {
        val s = Seed.state()
        val firstClass = Agenda.day(s, mon, mess = false).first { it.kind == Entry.Kind.CLASS }
        assertEquals(listOf(firstClass.title), Clashes.with(s, mon, firstClass.start!!.plusMinutes(10), null).map { it.title })
        assertTrue(Clashes.with(s, mon, LocalTime.of(22, 0), LocalTime.of(23, 0)).isEmpty())
        val (id, s1) = s.newId()
        val withEvent = s1.copy(items = s1.items + Item(id, ItemKind.EVENT, "Club meet", date = mon, time = firstClass.start!!.plusMinutes(5), end = firstClass.end))
        val tagged = Clashes.tagged(Agenda.day(withEvent, mon))
        assertEquals(setOf(firstClass.title, "Club meet"), tagged.map { it.title }.toSet())
        assertTrue(tagged.none { it.kind == Entry.Kind.MEAL })
        val (cid, s2) = withEvent.newId()
        val cancelled = s2.copy(changes = s2.changes + Change.Cancel(cid, mon, firstClass.block!!.first, Scope.Once))
        assertTrue(Clashes.with(cancelled, mon, firstClass.start!!.plusMinutes(10), null).none { it.title == firstClass.title })
    }

    @Test
    fun catch_up_lists_unmarked_days_newest_first_and_today_line_counts_only_earlier_days() {
        val s = Seed.state().let { it.copy(prefs = it.prefs.copy(trackFrom = mon)) }.reconciled(friEvening)
        val days = CatchUp.days(s)
        assertEquals(days.map { it.date }.sortedDescending(), days.map { it.date })
        assertEquals(mon.plusDays(4), days.first().date)
        val (d, n) = CatchUp.earlier(s, mon.plusDays(4))
        assertEquals(4, d)
        assertEquals(s.sessions.count { it.key.date.isBefore(mon.plusDays(4)) }, n)
        val allMarked = s.copy(sessions = s.sessions.map { it.copy(mark = Mark.PRESENT) })
        assertTrue(CatchUp.days(allMarked).isEmpty())
    }

    @Test
    fun the_start_date_choices_show_their_real_dates_and_are_never_in_the_future() {
        val opts = StartPicks.options(wed)
        assertEquals(listOf("Today (16 Dec)", "This Monday (14 Dec)", "1st of this month (1 Dec)"), opts.map { it.first })
        assertTrue(opts.none { it.second.isAfter(wed) })
        assertEquals(1, StartPicks.options(LocalDate.of(2026, 6, 1)).size, "a Monday the 1st has one choice")
    }

    @Test
    fun the_class_sheet_says_how_long_ago_a_day_was() {
        assertEquals("2 days ago", daysAgo(wed, wed.plusDays(2)))
        assertEquals("Yesterday", daysAgo(wed, wed.plusDays(1)))
        assertEquals("Today", daysAgo(wed, wed))
    }

    @Test
    fun an_old_save_file_opens_with_the_new_fields_empty() {
        val v1 = javaClass.getResource("/state-v1.json")!!.readText()
        val s = (Codec.load(v1) as Loaded.Ok).state
        assertEquals("This semester", s.semesterName)
        assertTrue(s.semesters.isEmpty() && s.routines.isEmpty() && s.items.all { it.routineId == null })
    }

    @Test
    fun the_daily_copy_is_made_once_a_day_before_the_first_save() {
        assertTrue(DailyCopy.due(null, wed))
        assertTrue(DailyCopy.due(wed.minusDays(1), wed))
        assertFalse(DailyCopy.due(wed, wed))
    }

    @Test
    fun a_semester_started_mid_week_keeps_the_marks_from_its_first_day_and_the_old_record_stops_the_day_before() {
        val s = marked().copy(semesterName = "Semester 6")
        val before = s.sessions.filter { it.key.date.isBefore(wed) }
        val fromWed = s.sessions.filter { !it.key.date.isBefore(wed) }
        val next = Semesters.startNew(s, "Semester 7", wed, friEvening)
        val rec = next.semesters.single()
        assertEquals(s.copy(sessions = before).book.total().held, rec.held, "the old record counts only classes before the new start")
        assertEquals(wed.minusDays(1), rec.to)
        assertEquals(fromWed.map { it.key to it.mark }.toSet(), next.sessions.filter { it.mark != null }.map { it.key to it.mark }.toSet(), "marks from the first day stay")
    }

    @Test
    fun today_lists_classes_meals_timetables_and_timed_tasks_together_in_time_order_on_every_day() {
        val (gym, s1) = Routines.add(Seed.state(), "Gym")
        val (a, s2) = s1.newId()
        val (b, s3) = s2.newId()
        val (c, s4) = s3.newId()
        val s = s4.copy(items = s4.items + listOf(
            Item(a, ItemKind.EVENT, "Workout", time = LocalTime.of(18, 0), repeat = DayOfWeekAll, routineId = gym),
            Item(b, ItemKind.TASK, "Library return", time = LocalTime.of(9, 0), repeat = DayOfWeekAll),
            Item(c, ItemKind.TASK, "Buy soap", repeat = DayOfWeekAll),
        ))
        for (d in 0L until 7L) {
            val day = mon.plusDays(d)
            val list = Agenda.today(s, day)
            val titles = list.timed.map { it.title }
            assertTrue("Workout" in titles && "Library return" in titles, "$day: $titles")
            assertTrue(list.timed.any { it.kind == Entry.Kind.MEAL }, "$day: the mess shows every day")
            assertEquals(list.timed.map { it.start }, list.timed.map { it.start }.sortedWith(compareBy { it }), "$day is in time order")
            assertEquals(listOf("Buy soap"), list.anyTime.map { it.title })
        }
        val hidden = Agenda.today(Routines.show(s, gym, false), mon)
        assertFalse(hidden.timed.any { it.title == "Workout" }, "a timetable switched off stays off")
    }

    @Test
    fun moving_the_start_date_a_week_earlier_keeps_every_mark_and_adds_that_week_unmarked() {
        val nextMon = mon.plusWeeks(1)
        val now = LocalDateTime.of(nextMon.plusDays(1), LocalTime.of(20, 0))
        val late = Seed.state().let { it.copy(prefs = it.prefs.copy(trackFrom = nextMon, setupDone = true)) }.reconciled(now)
        val marked = late.copy(sessions = late.sessions.map { it.copy(mark = Mark.PRESENT) })
        val moved = marked.copy(prefs = marked.prefs.copy(trackFrom = mon)).reconciled(now)
        assertTrue(marked.sessions.all { m -> moved.sessions.any { it.key == m.key && it.mark == Mark.PRESENT } }, "marks stay")
        val added = moved.sessions.filter { it.key.date.isBefore(nextMon) }
        assertTrue(added.isNotEmpty() && added.all { it.mark == null }, "the earlier week comes in unmarked")
    }

    private val DayOfWeekAll = java.time.DayOfWeek.entries.toSet()
}
