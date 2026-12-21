package app.planner.core

import java.time.DayOfWeek

/**
 * The class has two labs, IoT and Big Data, and two batches that take them on opposite days.
 * Batch 1 has IoT Lab on Tuesday and Big Data Lab on Thursday; batch 2 the other way round.
 */
object LabBatch {
    const val IOT_LAB = "1611"
    const val BIG_DATA_LAB = "1612"
    val batches = listOf(1, 2)

    /** True when this timetable has the two labs, so asking for a batch means something. */
    fun applies(s: AppState) = s.subjects.any { it.id == IOT_LAB } && s.subjects.any { it.id == BIG_DATA_LAB }

    fun tuesdayLab(batch: Int) = if (batch == 1) IOT_LAB else BIG_DATA_LAB
    fun thursdayLab(batch: Int) = if (batch == 1) BIG_DATA_LAB else IOT_LAB

    /** The batch the base week is laid out for now, read from the Tuesday labs. */
    fun current(s: AppState): Int? {
        val tue = s.week.days[DayOfWeek.TUESDAY].orEmpty()
        return when {
            IOT_LAB in tue -> 1
            BIG_DATA_LAB in tue -> 2
            else -> s.week.days[DayOfWeek.THURSDAY].orEmpty().let { if (IOT_LAB in it) 2 else if (BIG_DATA_LAB in it) 1 else null }
        }
    }

    /** Words for a batch, such as "IoT Lab on Tuesday, Big Data Lab on Thursday". */
    fun describe(s: AppState, batch: Int): String {
        fun short(id: String) = s.subjectMap[id]?.short ?: id
        return "${short(tuesdayLab(batch))} on Tuesday, ${short(thursdayLab(batch))} on Thursday"
    }

    /**
     * Sets the batch. When the week is laid out for the other batch, the two labs trade places
     * wherever they appear in it. Run reconcile afterwards: marks stay on the day they were made
     * and take the name of the lab held that day.
     */
    fun set(s: AppState, batch: Int): AppState {
        require(batch in batches)
        val prefs = s.prefs.copy(labBatch = batch)
        val now = current(s)
        if (!applies(s) || now == null || now == batch) return s.copy(prefs = prefs)
        fun swap(id: String?) = when (id) { IOT_LAB -> BIG_DATA_LAB; BIG_DATA_LAB -> IOT_LAB; else -> id }
        return s.copy(prefs = prefs, week = s.week.copy(days = s.week.days.mapValues { (_, row) -> row.map(::swap) }))
    }
}
