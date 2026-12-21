package app.planner.core

import java.time.LocalDate
import java.time.YearMonth

/** How one day looks on a subject's calendar. */
enum class DayLook { PRESENT, ABSENT, MIXED, CANCELLED, UNMARKED }

/** What tapping a day on a subject's calendar can do. */
enum class DayTap {
    /** The subject had classes that day: mark them. */
    MARK,
    /** No class of this subject that day. */
    NO_CLASS,
    /** Before tracking started: offer to start counting from that day. */
    BEFORE_TRACKING,
    /** Future days can't be marked. */
    FUTURE,
}

/** Per-subject calendar, like a paper register: one colour per day, tap a past day to mark it. */
object SubjectCalendar {
    /** The subject's classes on one day (a lab block is one record; a double period is two). */
    fun classes(s: AppState, subjectId: String, date: LocalDate): List<Session> =
        s.sessions.filter { it.subjectId == subjectId && it.key.date == date }.sortedBy { it.key }

    fun look(sessions: List<Session>): DayLook? {
        if (sessions.isEmpty()) return null
        val marks = sessions.map { it.mark }.toSet()
        return when {
            null in marks -> DayLook.UNMARKED
            marks == setOf(Mark.PRESENT) -> DayLook.PRESENT
            marks == setOf(Mark.ABSENT) -> DayLook.ABSENT
            marks == setOf(Mark.CANCELLED) -> DayLook.CANCELLED
            else -> DayLook.MIXED
        }
    }

    /** Every day of [month] that has a class of the subject, with how it looks. */
    fun month(s: AppState, subjectId: String, month: YearMonth): Map<LocalDate, DayLook> =
        s.sessions.asSequence()
            .filter { it.subjectId == subjectId && YearMonth.from(it.key.date) == month }
            .groupBy { it.key.date }
            .mapNotNull { (d, list) -> look(list)?.let { d to it } }
            .toMap()

    fun tap(s: AppState, subjectId: String, date: LocalDate, today: LocalDate): DayTap = when {
        date.isAfter(today) -> DayTap.FUTURE
        classes(s, subjectId, date).isNotEmpty() -> DayTap.MARK
        s.prefs.trackFrom == null || date.isBefore(s.prefs.trackFrom) -> DayTap.BEFORE_TRACKING
        else -> DayTap.NO_CLASS
    }

    /**
     * Starts counting from an earlier [date]: every class since then appears, not marked, ready to mark.
     * Only moves the start earlier, so nothing already marked can disappear.
     */
    fun startFrom(s: AppState, date: LocalDate, now: java.time.LocalDateTime): AppState {
        val cur = s.prefs.trackFrom
        if (date.isAfter(now.toLocalDate()) || (cur != null && !date.isBefore(cur))) return s
        return s.copy(prefs = s.prefs.copy(trackFrom = date)).reconciled(now)
    }

    /** Marks (or clears) every class of the subject on that day. Never touches a future day. */
    fun markDay(s: AppState, subjectId: String, date: LocalDate, mark: Mark?, today: LocalDate): AppState {
        if (date.isAfter(today)) return s
        return s.copy(sessions = s.sessions.map { if (it.subjectId == subjectId && it.key.date == date) it.copy(mark = mark) else it })
    }
}
