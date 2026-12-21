package app.planner.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Two labs, two batches on opposite days: batch 1 IoT Tuesday, batch 2 Big Data Tuesday (told 2026-12-22). */
class LabsTest {
    private val mon = LocalDate.of(2026, 12, 14)
    private val tue = mon.plusDays(1)
    private val thu = mon.plusDays(3)

    private fun subjectAt(s: AppState, d: LocalDate, p: Int) = (s.timetable.plan(d) as DayPlan.Classes).slots[p].subjectId

    private fun labs(s: AppState) =
        (5..7).map { subjectAt(s, tue, it) }.distinct() to (2..4).map { subjectAt(s, thu, it) }.distinct()

    @Test fun the_starting_timetable_has_two_separate_labs_and_has_not_picked_a_batch() {
        val s = Seed.state()
        assertEquals(listOf("1611") to listOf("1612"), labs(s))
        assertEquals("Big Data Lab", s.subjectMap.getValue("1612").short)
        assertEquals("IoT Lab", s.subjectMap.getValue("1611").short)
        assertTrue(s.subjectMap.getValue("1611").isLab && s.subjectMap.getValue("1612").isLab)
        assertFalse(s.subjects.any { it.id == "LAB" })
        assertEquals(null, s.prefs.labBatch)
        assertTrue(LabBatch.applies(s))
    }

    @Test fun each_batch_gets_its_labs_on_its_own_days() {
        val one = LabBatch.set(Seed.state(), 1)
        val two = LabBatch.set(Seed.state(), 2)
        assertEquals(listOf("1611") to listOf("1612"), labs(one))
        assertEquals(listOf("1612") to listOf("1611"), labs(two))
        assertEquals(1, one.prefs.labBatch); assertEquals(2, two.prefs.labBatch)
        assertEquals("Big Data Lab on Tuesday, IoT Lab on Thursday", LabBatch.describe(two, 2))
        assertEquals(labs(two), labs(LabBatch.set(two, 2)), "picking the same batch again changes nothing")
        assertEquals(labs(one), labs(LabBatch.set(two, 1)), "switching back restores batch 1")
    }

    @Test fun switching_batch_keeps_every_mark_on_its_day_under_the_lab_held_that_day() {
        val start = Seed.state().copy(prefs = Seed.state().prefs.copy(trackFrom = mon, setupDone = true))
        val now = LocalDateTime.of(mon.plusDays(4), LocalTime.of(20, 0))
        val one = LabBatch.set(start, 1).reconciled(now)
        val marked = one.copy(sessions = one.sessions.map { if (it.key.date == tue && it.key.period in 5..7) it.copy(mark = Mark.ABSENT) else it })
        val two = LabBatch.set(marked, 2).reconciled(now)
        val tueLab = two.sessions.filter { it.key.date == tue && it.key.period in 5..7 }
        assertTrue(tueLab.isNotEmpty() && tueLab.all { it.subjectId == "1612" && it.mark == Mark.ABSENT })
        assertEquals(marked.sessions.size, two.sessions.size)
    }

    @Test fun a_timetable_without_the_two_labs_is_not_asked_for_a_batch() {
        val s = Seed.state().let { it.copy(subjects = it.subjects.filter { x -> x.id != "1611" }) }
        assertFalse(LabBatch.applies(s))
        assertEquals(s.week, LabBatch.set(s, 2).week)
    }

    /** A save made before the fix: one combined "IoT and Big Data Labs" subject on both days. */
    private fun oldSave(): AppState {
        val seed = Seed.state()
        val lab = Subject("LAB", "ICS1611/12", "IoT and Big Data Labs", "Labs", isLab = true)
        val week = seed.week.copy(days = seed.week.days.mapValues { (_, row) -> row.map { if (it == "1611" || it == "1612") "LAB" else it } })
        // Prefs written before labBatch existed decode with it as null.
        val s = seed.copy(
            subjects = seed.subjects.filter { it.id != "1611" && it.id != "1612" } + lab, week = week,
            prefs = seed.prefs.copy(trackFrom = mon, setupDone = true),
            baselines = mapOf("LAB" to Baseline(4, 5)),
        ).reconciled(LocalDateTime.of(mon.plusDays(4), LocalTime.of(20, 0)))
        return s.copy(sessions = s.sessions.map { if (it.subjectId == "LAB") it.copy(mark = if (it.key.date == tue) Mark.ABSENT else Mark.PRESENT) else it })
    }

    @Test fun an_old_save_splits_the_combined_lab_and_every_lab_mark_follows_its_day() {
        val old = oldSave()
        val fixed = SeedFixes.apply(old)
        assertFalse(fixed.subjects.any { it.id == "LAB" })
        assertFalse(fixed.sessions.any { it.subjectId == "LAB" })
        val tueLab = fixed.sessions.filter { it.key.date == tue && it.key.period in 5..7 }
        val thuLab = fixed.sessions.filter { it.key.date == thu && it.key.period in 2..4 }
        assertTrue(tueLab.isNotEmpty() && tueLab.all { it.subjectId == "1612" && it.mark == Mark.ABSENT })
        assertTrue(thuLab.isNotEmpty() && thuLab.all { it.subjectId == "1611" && it.mark == Mark.PRESENT })
        assertEquals(old.sessions.size, fixed.sessions.size, "no mark is lost")
        assertEquals(Baseline(4, 5), fixed.baselines["1612"], "earlier lab counts go to the Tuesday lab")
        assertEquals("1612", subjectAt(fixed, tue, 5))
        assertEquals("1611", subjectAt(fixed, thu, 2))
        assertEquals(2, fixed.prefs.labBatch, "the old save belonged to the batch 2 student")
        val asBatchOne = LabBatch.set(fixed, 1)
        assertEquals("1611", subjectAt(asBatchOne, tue, 5), "and batch 1 can still switch")
    }

    @Test fun a_save_without_the_combined_lab_is_left_alone() {
        val s = Seed.state()
        assertSame(s, SeedFixes.apply(s))
        val renamed = oldSave().let { o -> o.copy(subjects = o.subjects.map { if (it.id == "LAB") it.copy(name = "My lab") else it }) }
        assertSame(renamed, SeedFixes.apply(renamed), "a lab the user set up themselves is not touched")
    }

    @Test fun opening_an_old_save_file_applies_the_fix() {
        val text = Codec.encode(oldSave())
        val loaded = Codec.load(text) as Loaded.Ok
        assertFalse(loaded.state.subjects.any { it.id == "LAB" })
        assertTrue(DayOfWeek.TUESDAY in loaded.state.week.days)
    }
}
