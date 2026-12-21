@file:UseSerializers(LocalDateSer::class, LocalTimeSer::class)

package app.planner.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/** What a plan item is. A task can be ticked off; an event happens at a time; a thought is a note. */
@Serializable
enum class ItemKind { TASK, EVENT, THOUGHT }

/** Gym, sleep and meetings are events with a category, so they get the right icon and wording. */
@Serializable
enum class Category { GENERAL, GYM, SLEEP, MEETING, STUDY }

/**
 * A task, an event or a thought.
 * One-off items have a [date] (or none, for an undated task or a thought). Repeating items have [repeat] days instead.
 * [doneOn] holds the dates a task was ticked; a one-off task is done when it holds anything.
 */
@Serializable
data class Item(
    val id: Long,
    val kind: ItemKind,
    val title: String,
    val note: String = "",
    val category: Category = Category.GENERAL,
    val date: LocalDate? = null,
    val time: LocalTime? = null,
    val end: LocalTime? = null,
    val repeat: Set<DayOfWeek> = emptySet(),
    val remind: Boolean = true,
    val doneOn: Set<LocalDate> = emptySet(),
    val pinned: Boolean = false,
    /** The named timetable (gym, sports) this row belongs to, or null for a plain to-do or event. */
    val routineId: Long? = null,
) {
    init { require(title.isNotBlank()) { "An item needs a title" } }

    val repeats get() = repeat.isNotEmpty()

    /** Does this item belong on [day]'s agenda? Undated tasks show every day until done. */
    fun on(day: LocalDate): Boolean = when {
        kind == ItemKind.THOUGHT -> false
        repeats -> day.dayOfWeek in repeat && (date == null || !day.isBefore(date))
        date != null -> date == day
        else -> kind == ItemKind.TASK
    }

    fun doneFor(day: LocalDate): Boolean = if (repeats) day in doneOn else doneOn.isNotEmpty()

    fun toggled(day: LocalDate): Item = when {
        repeats -> copy(doneOn = if (day in doneOn) doneOn - day else doneOn + day)
        doneOn.isNotEmpty() -> copy(doneOn = emptySet())
        else -> copy(doneOn = setOf(day))
    }
}

@Serializable
enum class Meal { BREAKFAST, LUNCH, SNACKS, DINNER }

/** One meal's serving window. Sunday and declared holidays have their own times. */
@Serializable
data class MealTime(val meal: Meal, val start: LocalTime, val end: LocalTime, val holidayStart: LocalTime, val holidayEnd: LocalTime)

/** The hostel mess menu: what is served at each meal on each weekday. */
@Serializable
data class MessMenu(val times: List<MealTime>, val menu: Map<DayOfWeek, Map<Meal, String>>, val shown: Boolean = true) {
    fun dish(day: DayOfWeek, meal: Meal): String = menu[day]?.get(meal).orEmpty()
}

@Serializable
enum class ThemeChoice { SYSTEM, LIGHT, DARK }

@Serializable
data class Prefs(
    val theme: ThemeChoice = ThemeChoice.SYSTEM,
    val attendance: AttendanceSettings = AttendanceSettings(),
    /** Minutes before a class to remind; 0 turns class reminders off. */
    val remindBefore: Int = 10,
    /** Daily check-in to mark attendance; null turns it off. */
    val checkIn: LocalTime? = LocalTime.of(20, 30),
    /** No reminders between these times (sleep). */
    val quietFrom: LocalTime = LocalTime.of(23, 0),
    val quietTo: LocalTime = LocalTime.of(6, 30),
    val mealReminders: Boolean = false,
    val setupDone: Boolean = false,
    /** Attendance is tracked from this day; earlier classes are in the baselines. */
    val trackFrom: LocalDate? = null,
    val semesterEnd: LocalDate? = null,
    /** Which lab batch the user is in (1 or 2), or null when not asked yet. Decides which lab is on which day. */
    val labBatch: Int? = null,
) {
    init { require(remindBefore in 0..60) { "Remind 0 to 60 minutes before" } }

    fun quiet(t: LocalTime): Boolean =
        if (quietFrom <= quietTo) t >= quietFrom && t < quietTo else t >= quietFrom || t < quietTo
}

/** Everything the app saves, in one file. */
@Serializable
data class AppState(
    val version: Int = VERSION,
    val subjects: List<Subject>,
    val week: WeekTemplate,
    val specials: List<SpecialDay> = emptyList(),
    val changes: List<Change> = emptyList(),
    val sessions: List<Session> = emptyList(),
    /** Marks of classes that are no longer held (cancelled, holiday, timetable edited), kept so they come back. */
    val parked: List<Session> = emptyList(),
    val baselines: Map<String, Baseline> = emptyMap(),
    val prefs: Prefs = Prefs(),
    val items: List<Item> = emptyList(),
    val mess: MessMenu? = null,
    val feed: FeedPage = Presets.studentDay,
    val nextId: Long = 1,
    /** The semester being tracked now, as the user names it. */
    val semesterName: String = "This semester",
    /** Finished semesters, read-only. */
    val semesters: List<SemesterRecord> = emptyList(),
    /** Named timetables besides classes and mess (gym, sports). */
    val routines: List<Routine> = emptyList(),
) {
    val subjectMap: Map<String, Subject> get() = subjects.associateBy { it.id }

    val timetable: Timetable
        get() = Timetable(week, specials, changes, prefs.trackFrom?.let { from -> from..(prefs.semesterEnd ?: LocalDate.MAX) })

    val book: AttendanceBook get() = AttendanceBook(subjectMap, sessions, baselines, prefs.attendance)

    /** A new id, and the state that has used it. */
    fun newId(): Pair<Long, AppState> = nextId to copy(nextId = nextId + 1)

    /**
     * Brings the stored sessions in line with the timetable for every day tracked so far.
     * Run after any timetable change and when the app opens, so new classes appear unmarked
     * and marks follow the subject actually taught.
     */
    fun reconciled(now: java.time.LocalDateTime): AppState {
        val from = prefs.trackFrom ?: return this
        val today = now.toLocalDate()
        if (today.isBefore(from)) return this
        val first = listOfNotNull(from, sessions.minOfOrNull { it.key.date }).min()
        val dates = generateSequence(first) { it.plusDays(1) }.takeWhile { !it.isAfter(today) }.toList()
        val r = Sessions.reconcile(timetable, subjectMap, sessions, dates, now, parked)
        return copy(sessions = r.sessions, parked = r.parked)
    }

    fun mark(key: SessionKey, mark: Mark?): AppState =
        copy(sessions = sessions.map { if (it.key == key) it.copy(mark = mark) else it })

    /** Marks every class in a block (a 2-period elective is two classes); a lab block is one record anyway. */
    fun markBlock(date: java.time.LocalDate, block: Block, mark: Mark?): AppState =
        copy(sessions = sessions.map { if (it.key.date == date && it.key.period in block.periods) it.copy(mark = mark) else it })

    companion object { const val VERSION = 2 }
}
