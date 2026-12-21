@file:UseSerializers(LocalDateSer::class, LocalTimeSer::class)

package app.planner.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** One subject's final numbers in a finished semester. */
@Serializable
data class SubjectResult(val id: String, val name: String, val attended: Int, val held: Int) {
    val percent: Double? get() = if (held == 0) null else attended * 100.0 / held
}

/** A finished semester, kept read-only so past attendance can always be looked up. */
@Serializable
data class SemesterRecord(
    val name: String,
    val from: LocalDate?,
    val to: LocalDate,
    val target: Int,
    val subjects: List<SubjectResult>,
    val attended: Int,
    val held: Int,
) {
    val percent: Double? get() = if (held == 0) null else attended * 100.0 / held
}

/** A named timetable that is not the class one: gym, sports, study hours. Its rows are repeating items. */
@Serializable
data class Routine(val id: Long, val name: String, val shown: Boolean = true) {
    init { require(name.isNotBlank()) { "A timetable needs a name" } }
}

object Semesters {
    /** The current semester's numbers, frozen. */
    fun snapshot(s: AppState, to: LocalDate): SemesterRecord {
        val book = s.book
        val subs = s.subjects.filter { it.counted }.map { val c = book.count(it.id); SubjectResult(it.id, it.name, c.attended, c.held) }
        val t = book.total()
        return SemesterRecord(s.semesterName, s.prefs.trackFrom, to, s.prefs.attendance.target, subs, t.attended, t.held)
    }

    /** Stops counting after [last]. Marks stay; classes after that day are no longer added. */
    fun end(s: AppState, last: LocalDate): AppState = s.copy(prefs = s.prefs.copy(semesterEnd = last))

    /**
     * Files the current semester under past semesters and starts [name] from [from].
     * The class timetable stays as it is so the user can edit or replace it; everything that
     * belonged to the old semester (marks, changes, special days, starting numbers) moves to the record.
     */
    fun startNew(s: AppState, name: String, from: LocalDate, now: LocalDateTime): AppState {
        require(name.isNotBlank()) { "A semester needs a name" }
        val last = minOf(s.prefs.semesterEnd ?: from.minusDays(1), from.minusDays(1))
        // The old record holds classes up to the day before; marks from the first day on belong to the new semester.
        val old = s.copy(sessions = s.sessions.filter { !it.key.date.isAfter(last) })
        val rec = snapshot(old, last)
        return s.copy(
            semesters = s.semesters + rec,
            semesterName = name.trim(),
            sessions = s.sessions.filter { !it.key.date.isBefore(from) },
            parked = emptyList(), changes = s.changes.filter { !it.date.isBefore(from) },
            specials = s.specials.filter { !it.date.isBefore(from) }, baselines = emptyMap(),
            prefs = s.prefs.copy(trackFrom = from, semesterEnd = null),
        ).reconciled(now)
    }

    /** "Semester 6" becomes "Semester 7"; anything else gets " (next)". */
    fun nextName(name: String): String {
        val m = Regex("""^(.*?)(\d+)\s*$""").find(name) ?: return "$name (next)"
        return m.groupValues[1] + (m.groupValues[2].toInt() + 1)
    }
}

object Routines {
    fun add(s: AppState, name: String): Pair<Long, AppState> {
        val (id, s1) = s.newId()
        return id to s1.copy(routines = s1.routines + Routine(id, name.trim()))
    }

    fun rename(s: AppState, id: Long, name: String) = s.copy(routines = s.routines.map { if (it.id == id) it.copy(name = name.trim()) else it })

    fun show(s: AppState, id: Long, on: Boolean) = s.copy(routines = s.routines.map { if (it.id == id) it.copy(shown = on) else it })

    /** Removes the timetable and its rows. Undo brings both back. */
    fun remove(s: AppState, id: Long) = s.copy(routines = s.routines.filterNot { it.id == id }, items = s.items.filterNot { it.routineId == id })

    fun items(s: AppState, id: Long) = s.items.filter { it.routineId == id }.sortedWith(compareBy(nullsLast()) { it.time })
}

/** What a class really was, recorded from the class sheet on the day or any day after. */
sealed interface Actually {
    data class Swapped(val otherDate: LocalDate, val otherPeriod: Int) : Actually
    data class OtherSubject(val subjectId: String) : Actually
    data class Longer(val extra: Int) : Actually
    data object NoClass : Actually
}

/** A class that has finished, from Today, Catch up or a subject calendar. */
data class ClassRef(val date: LocalDate, val block: Block, val subjectId: String)

/** Records what a class really was. Marks follow the period, so nothing marked is lost (see LateChangeTest). */
fun AppState.withActually(date: LocalDate, period: Int, a: Actually, scope: Scope, now: LocalDateTime): AppState {
    val (id, s1) = newId()
    val c = when (a) {
        is Actually.Swapped -> Change.Swap(id, date, period, a.otherDate, a.otherPeriod, scope)
        is Actually.OtherSubject -> Change.Replace(id, date, period, a.subjectId, scope)
        is Actually.Longer -> Change.Extend(id, date, period, a.extra, scope)
        Actually.NoClass -> Change.Cancel(id, date, period, scope)
    }
    return s1.copy(changes = s1.changes + c).reconciled(now)
}

object Effects {
    /** The subject's status if the given classes were marked [mark]. Shown on the mark buttons ("Absent, 72%"). */
    fun after(s: AppState, subjectId: String, keys: Collection<SessionKey>, mark: Mark?): Status {
        val ks = keys.toSet()
        val sessions = s.sessions.map { if (it.key in ks) it.copy(mark = mark) else it }
        return s.copy(sessions = sessions).book.status(subjectId)
    }
}

object Clashes {
    private fun overlaps(aStart: LocalTime, aEnd: LocalTime?, bStart: LocalTime, bEnd: LocalTime?): Boolean {
        val ae = aEnd ?: aStart.plusMinutes(1)
        val be = bEnd ?: bStart.plusMinutes(1)
        return aStart < be && bStart < ae
    }

    /** Classes on [date] that a plan at [start] to [end] would overlap. Cancelled classes never clash. */
    fun with(s: AppState, date: LocalDate, start: LocalTime, end: LocalTime?): List<Entry> =
        Agenda.day(s, date, mess = false).filter {
            it.kind == Entry.Kind.CLASS && it.block?.cancelled != true && it.start != null && overlaps(start, end, it.start, it.end)
        }

    /** Which rows of a day overlap a class (events and timed to-dos) or an event (classes). Meals never count. */
    fun tagged(entries: List<Entry>): Set<Entry> {
        val classes = entries.filter { it.kind == Entry.Kind.CLASS && it.block?.cancelled != true && it.start != null }
        val plans = entries.filter { (it.kind == Entry.Kind.EVENT || it.kind == Entry.Kind.TASK) && it.start != null && !it.routine }
        val out = mutableSetOf<Entry>()
        for (c in classes) for (p in plans) if (overlaps(c.start!!, c.end, p.start!!, p.end)) { out += c; out += p }
        return out
    }
}

/** One day on the Catch up page: its finished classes that still need a mark. */
data class CatchDay(val date: LocalDate, val classes: List<Entry>)

object CatchUp {
    /** Every day with unmarked classes, newest first. */
    fun days(s: AppState): List<CatchDay> {
        val dates = s.sessions.filter { it.mark == null }.map { it.key.date }.distinct().sortedDescending()
        return dates.map { d -> CatchDay(d, Agenda.day(s, d, mess = false).filter { e -> e.kind == Entry.Kind.CLASS && e.sessions.any { it.mark == null } }) }
            .filter { it.classes.isNotEmpty() }
    }

    /** Days before [today] that still need marks, and how many classes: the line on Today. */
    fun earlier(s: AppState, today: LocalDate): Pair<Int, Int> {
        val left = s.sessions.filter { it.mark == null && it.key.date.isBefore(today) }
        return left.map { it.key.date }.distinct().size to left.size
    }
}

/** The quick answers to "When did classes start?" in the walkthrough, each with its real date. */
object StartPicks {
    fun options(today: LocalDate): List<Pair<String, LocalDate>> {
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val first = today.withDayOfMonth(1)
        val out = mutableListOf("Today (${fmt(today)})" to today)
        if (monday != today) out += "This Monday (${fmt(monday)})" to monday
        if (first != today && first != monday) out += "1st of this month (${fmt(first)})" to first
        return out
    }

    private fun fmt(d: LocalDate) = "${d.dayOfMonth} ${d.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }}"
}

/** How long ago a day was, for the class sheet tag. */
fun daysAgo(date: LocalDate, today: LocalDate): String = when (val n = ChronoUnit.DAYS.between(date, today)) {
    0L -> "Today"
    1L -> "Yesterday"
    else -> if (n > 0) "$n days ago" else "In ${-n} days"
}

/** Once a day, before the first save, the app copies the save file aside, so a damaged file can be undone. */
object DailyCopy {
    fun due(lastCopy: LocalDate?, today: LocalDate): Boolean = lastCopy == null || lastCopy.isBefore(today)
}
