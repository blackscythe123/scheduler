package app.planner.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** One row on a day: a class block, a meal, an event or a task. */
data class Entry(
    val kind: Kind,
    val start: LocalTime?,
    val end: LocalTime?,
    val title: String,
    val detail: String,
    /** For classes: the subject; for items: the item id as text; for meals: the meal name. */
    val ref: String,
    val block: Block? = null,
    /** Classes only: the attendance records this row marks (one per period, one for a lab), once held. */
    val sessions: List<Session> = emptyList(),
    val done: Boolean = false,
    /** A meal or a row of a named timetable (gym): Today folds these into one line. */
    val routine: Boolean = false,
) {
    enum class Kind { CLASS, MEAL, EVENT, TASK }

    /** The block's mark when all its classes agree, else null (shown as not marked). */
    val mark: Mark? get() = sessions.map { it.mark }.distinct().singleOrNull()
}

object Agenda {
    /** Everything on [date], in time order; untimed tasks last. */
    fun day(s: AppState, date: LocalDate, mess: Boolean = true): List<Entry> {
        val out = mutableListOf<Entry>()
        val tt = s.timetable
        val subjects = s.subjectMap
        val plan = tt.plan(date)
        // The mess serves Sunday timings on Sundays and declared holidays.
        val holiday = date.dayOfWeek == java.time.DayOfWeek.SUNDAY || plan is DayPlan.Off && plan.reason == OffReason.HOLIDAY
        if (plan is DayPlan.Classes) {
            val byKey = s.sessions.associateBy { it.key }
            for (b in tt.blocks(plan)) {
                val sid = b.subjectId ?: continue
                val sub = subjects[sid]
                val p0 = tt.template.periods[b.first]
                val p1 = tt.template.periods[b.last]
                val detail = buildList {
                    sub?.room?.takeIf { it.isNotBlank() }?.let(::add)
                    if (b.periods.size > 1) add("${b.periods.size} periods")
                    if (sub?.counted == false) add("not counted")
                    when (b.tag) {
                        ChangeTag.SWAPPED -> add("swapped")
                        ChangeTag.REPLACED -> add("changed")
                        ChangeTag.EXTENDED -> add("extended")
                        ChangeTag.CANCELLED -> add("cancelled")
                        null -> {}
                    }
                }.joinToString(" · ")
                out += Entry(
                    Entry.Kind.CLASS, p0.start, p1.end, sub?.name ?: sid, detail, sid, b,
                    sessions = b.periods.mapNotNull { byKey[SessionKey(date, it)] },
                )
            }
        }
        val menu = s.mess
        if (mess && menu != null && menu.shown) for (t in menu.times) {
            val dish = menu.dish(date.dayOfWeek, t.meal)
            if (dish.isBlank()) continue
            out += Entry(
                Entry.Kind.MEAL, if (holiday) t.holidayStart else t.start, if (holiday) t.holidayEnd else t.end,
                Words.meal(t.meal), dish, t.meal.name, routine = true,
            )
        }
        val hidden = s.routines.filter { !it.shown }.map { it.id }.toSet()
        for (i in s.items) if (i.on(date) && i.routineId !in hidden) {
            out += Entry(
                if (i.kind == ItemKind.EVENT) Entry.Kind.EVENT else Entry.Kind.TASK,
                i.time, i.end, i.title, i.note, i.id.toString(), done = i.doneFor(date), routine = i.routineId != null,
            )
        }
        return out.sortedWith(compareBy(nullsLast()) { it.start })
    }

    /** Today's screen: everything with a time in one list, in time order; things without a time underneath. */
    data class TodayList(val timed: List<Entry>, val anyTime: List<Entry>)

    /**
     * Classes, mess meals, every timetable that is switched on, and tasks with a time all go in one list.
     * Nothing is folded away (decision of 2026-12-21: "any day, every day ... should be there with the time").
     */
    fun today(s: AppState, date: LocalDate): TodayList {
        val all = day(s, date)
        return TodayList(all.filter { it.start != null }, all.filter { it.start == null })
    }

    /** The class on now, or else the next one today. */
    fun nowAndNext(s: AppState, at: LocalDateTime): Pair<Entry?, Entry?> {
        val classes = day(s, at.toLocalDate(), mess = false).filter { it.kind == Entry.Kind.CLASS && it.block?.cancelled != true }
        val t = at.toLocalTime()
        val now = classes.firstOrNull { it.start!! <= t && t < it.end!! }
        val next = classes.firstOrNull { it.start!! > t }
        return now to next
    }
}

/** The next class from [at], looking up to a week ahead (so in the evening it shows tomorrow's first class). */
fun Agenda.upcoming(s: AppState, at: LocalDateTime): Pair<java.time.LocalDate, Entry>? {
    for (i in 0L..7L) {
        val d = at.toLocalDate().plusDays(i)
        val e = day(s, d, mess = false).firstOrNull {
            it.kind == Entry.Kind.CLASS && it.block?.cancelled != true && (i > 0 || it.start!! > at.toLocalTime())
        }
        if (e != null) return d to e
    }
    return null
}

/**
 * What is still ahead: the rest of today, or tomorrow once today is over (so the evening view stays useful).
 * Tasks and cancelled classes are left out.
 */
fun Agenda.ahead(s: AppState, at: LocalDateTime): Pair<java.time.LocalDate, List<Entry>> {
    fun on(d: java.time.LocalDate) = day(s, d, mess = s.mess?.shown == true).filter { it.kind != Entry.Kind.TASK && it.block?.cancelled != true }
    val today = at.toLocalDate()
    val left = on(today).filter { it.end == null || it.end!! > at.toLocalTime() }
    return if (left.isNotEmpty()) today to left else today.plusDays(1) to on(today.plusDays(1))
}

object Words {
    fun meal(m: Meal) = when (m) {
        Meal.BREAKFAST -> "Breakfast"
        Meal.LUNCH -> "Lunch"
        Meal.SNACKS -> "Snacks"
        Meal.DINNER -> "Dinner"
    }

    fun category(c: Category) = when (c) {
        Category.GENERAL -> "General"
        Category.GYM -> "Gym"
        Category.SLEEP -> "Sleep"
        Category.MEETING -> "Meeting"
        Category.STUDY -> "Study"
    }

    fun mark(m: Mark?) = when (m) {
        Mark.PRESENT -> "Present"
        Mark.ABSENT -> "Absent"
        Mark.CANCELLED -> "Cancelled"
        null -> "Not marked"
    }

    fun rule(r: AttendanceRule) = when (r) {
        AttendanceRule.EACH_SUBJECT -> "Each subject"
        AttendanceRule.TOTAL -> "Total only"
        AttendanceRule.BOTH -> "Both"
    }

    fun theme(t: ThemeChoice) = when (t) {
        ThemeChoice.SYSTEM -> "System"
        ThemeChoice.LIGHT -> "Light"
        ThemeChoice.DARK -> "Dark"
    }

    fun scope(s: Scope) = when (s) {
        Scope.Once -> "Just this once"
        Scope.FromNow -> "Every week from now"
        is Scope.Until -> "Every week until ${s.last}"
    }
}
