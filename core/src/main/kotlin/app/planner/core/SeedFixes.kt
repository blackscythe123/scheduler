package app.planner.core

import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Corrections to the starting timetable, applied to saves made before the fix.
 * Each fix only touches data that is still exactly as the app first made it.
 */
object SeedFixes {
    private const val OLD_LAB = "LAB"
    private const val OLD_LAB_NAME = "IoT and Big Data Labs"
    private const val IOT_LAB = LabBatch.IOT_LAB
    private const val BIG_DATA_LAB = LabBatch.BIG_DATA_LAB
    /** Only saves made before the fix have the combined lab, and that was the batch 2 student who reported it. */
    private const val OLD_SAVE_BATCH = 2

    fun apply(s: AppState): AppState = splitLabs(s)

    /**
     * The first timetable had one "IoT and Big Data Labs" subject. It becomes the two labs, laid out
     * for batch 2, and every lab mark moves to the lab held in that slot. Batch 1 can switch in
     * Timetables, and the marks follow (see [LabBatch.set]).
     */
    private fun splitLabs(s: AppState): AppState {
        val old = s.subjects.firstOrNull { it.id == OLD_LAB } ?: return s
        if (old.name != OLD_LAB_NAME || s.subjects.any { it.id == IOT_LAB || it.id == BIG_DATA_LAB }) return s
        val labs = listOf(IOT_LAB, BIG_DATA_LAB).map { Sample.subjects.getValue(it) }
        fun byDay(d: DayOfWeek) = if (d == DayOfWeek.THURSDAY) LabBatch.thursdayLab(OLD_SAVE_BATCH) else LabBatch.tuesdayLab(OLD_SAVE_BATCH)
        fun byDate(d: LocalDate) = byDay(d.dayOfWeek)

        val week = s.week.copy(days = s.week.days.mapValues { (day, row) -> row.map { if (it == OLD_LAB) byDay(day) else it } })
        val changes = s.changes.map { c -> if (c is Change.Replace && c.subjectId == OLD_LAB) c.copy(subjectId = byDate(c.date)) else c }
        val i = s.subjects.indexOf(old)
        val subjects = s.subjects.take(i) + labs + s.subjects.drop(i + 1)
        val shaped = s.copy(subjects = subjects, week = week, changes = changes, prefs = s.prefs.copy(labBatch = OLD_SAVE_BATCH))
        val timetable = shaped.timetable

        // The lab held in that slot once the week is split, which also covers a Saturday that
        // follows Tuesday or a swapped lab. Days with no plan fall back to the weekday.
        fun labAt(k: SessionKey): String =
            ((timetable.plan(k.date) as? DayPlan.Classes)?.slots?.getOrNull(k.period)?.subjectId)
                ?.takeIf { it == IOT_LAB || it == BIG_DATA_LAB } ?: byDate(k.date)
        fun move(list: List<Session>) = list.map { if (it.subjectId == OLD_LAB) it.copy(subjectId = labAt(it.key)) else it }

        // Earlier counts can't be told apart, so they stay with the first lab of the week.
        val baselines = s.baselines[OLD_LAB]?.let { b -> s.baselines - OLD_LAB + (BIG_DATA_LAB to b) } ?: s.baselines
        return shaped.copy(sessions = move(s.sessions), parked = move(s.parked), baselines = baselines)
    }
}
