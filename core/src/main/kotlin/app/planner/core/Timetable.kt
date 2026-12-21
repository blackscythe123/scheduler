@file:UseSerializers(LocalDateSer::class, LocalTimeSer::class)

package app.planner.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** One teaching period. [joinsPrevious] is false after a long break (lunch), so blocks never merge across it. */
@Serializable
data class Period(val index: Int, val start: LocalTime, val end: LocalTime, val joinsPrevious: Boolean = true)

@Serializable

data class Subject(
    val id: String,
    val code: String,
    val name: String,
    val short: String,
    val faculty: String = "",
    val room: String? = null,
    /** False for tutorial, self learning, library, mentor hour unless the user turns them on. */
    val counted: Boolean = true,
    /** A lab block is one attendance record, worth the user's lab units (1, 2 or 3). */
    val isLab: Boolean = false,
)

/** The base week: for each weekday, one subject id (or null for free) per period. */
@Serializable
data class WeekTemplate(val periods: List<Period>, val days: Map<DayOfWeek, List<String?>>) {
    init {
        days.forEach { (d, row) -> require(row.size == periods.size) { "$d has ${row.size} slots, expected ${periods.size}" } }
    }
}

@Serializable

enum class SpecialType { HOLIDAY, EXAM, WORKING }

/** A holiday, an exam day, or a working day that runs another weekday's timetable (e.g. a working Saturday). */
@Serializable
data class SpecialDay(val date: LocalDate, val type: SpecialType, val follows: DayOfWeek? = null, val label: String = "") {
    init {
        require((type == SpecialType.WORKING) == (follows != null)) { "Only a working day follows another day's timetable" }
    }
}

/** How long a timetable change lasts. */
@Serializable
sealed interface Scope {
    @Serializable @SerialName("once")
    data object Once : Scope
    @Serializable @SerialName("from_now")
    data object FromNow : Scope
    @Serializable @SerialName("until")
    data class Until(val last: LocalDate) : Scope
}

/** A change to the base week. Each one is anchored at [date] and [period]. */
@Serializable
sealed interface Change {
    val id: Long
    val date: LocalDate
    val period: Int
    val scope: Scope

    /** Two periods trade places. Works within a day or across days. */
    @Serializable @SerialName("swap")
    data class Swap(
        override val id: Long, override val date: LocalDate, override val period: Int,
        val otherDate: LocalDate, val otherPeriod: Int, override val scope: Scope,
    ) : Change

    /** Someone else's subject is taught in this period. */
    @Serializable @SerialName("replace")
    data class Replace(
        override val id: Long, override val date: LocalDate, override val period: Int,
        val subjectId: String, override val scope: Scope,
    ) : Change

    /** The class runs on into the next [extra] periods (1 or 2). */
    @Serializable @SerialName("extend")
    data class Extend(
        override val id: Long, override val date: LocalDate, override val period: Int,
        val extra: Int, override val scope: Scope,
    ) : Change {
        init { require(extra in 1..2) }
    }

    @Serializable @SerialName("cancel")

    data class Cancel(
        override val id: Long, override val date: LocalDate, override val period: Int,
        override val scope: Scope,
    ) : Change
}

enum class ChangeTag { SWAPPED, REPLACED, EXTENDED, CANCELLED }

data class Slot(val period: Int, val subjectId: String?, val tag: ChangeTag? = null, val cancelled: Boolean = false)

enum class OffReason { HOLIDAY, EXAM, WEEKEND, OUTSIDE_SEMESTER }

sealed interface DayPlan {
    val date: LocalDate

    data class Off(override val date: LocalDate, val reason: OffReason, val special: SpecialDay? = null) : DayPlan

    data class Classes(override val date: LocalDate, val slots: List<Slot>, val special: SpecialDay? = null) : DayPlan
}

/** Consecutive periods of the same subject, shown as one row. */
data class Block(val subjectId: String?, val periods: List<Int>, val tag: ChangeTag?, val cancelled: Boolean) {
    val first get() = periods.first()
    val last get() = periods.last()
}

class Timetable(
    val template: WeekTemplate,
    val specials: List<SpecialDay> = emptyList(),
    val changes: List<Change> = emptyList(),
    val semester: ClosedRange<LocalDate>? = null,
) {
    private val specialByDate = specials.associateBy { it.date }

    /** The base row for a date, after special days but before changes. Null when there are no classes. */
    fun baseRow(date: LocalDate): List<String?>? {
        if (semester != null && date !in semester) return null
        val sp = specialByDate[date]
        if (sp != null) return if (sp.type == SpecialType.WORKING) template.days[sp.follows] else null
        return template.days[date.dayOfWeek]
    }

    fun plan(date: LocalDate): DayPlan {
        if (semester != null && date !in semester) return DayPlan.Off(date, OffReason.OUTSIDE_SEMESTER)
        val sp = specialByDate[date]
        when (sp?.type) {
            SpecialType.HOLIDAY -> return DayPlan.Off(date, OffReason.HOLIDAY, sp)
            SpecialType.EXAM -> return DayPlan.Off(date, OffReason.EXAM, sp)
            else -> {}
        }
        val row = baseRow(date) ?: return DayPlan.Off(date, OffReason.WEEKEND)
        val slots = row.mapIndexed { p, sid -> Slot(p, sid) }.toMutableList()

        for (c in changes) when (c) {
            is Change.Swap -> {
                val shift = ChronoUnit.DAYS.between(c.date, c.otherDate)
                if (hits(c.scope, c.date, date, 0)) {
                    baseRow(c.otherDate.plusDays(ChronoUnit.DAYS.between(c.date, date)))
                        ?.let { slots[c.period] = slots[c.period].copy(subjectId = it[c.otherPeriod], tag = ChangeTag.SWAPPED) }
                }
                if (hits(c.scope, c.otherDate, date, shift)) {
                    baseRow(c.date.plusDays(ChronoUnit.DAYS.between(c.otherDate, date)))
                        ?.let { slots[c.otherPeriod] = slots[c.otherPeriod].copy(subjectId = it[c.period], tag = ChangeTag.SWAPPED) }
                }
            }
            is Change.Replace -> if (hits(c.scope, c.date, date, 0)) {
                slots[c.period] = slots[c.period].copy(subjectId = c.subjectId, tag = ChangeTag.REPLACED)
            }
            is Change.Cancel -> if (hits(c.scope, c.date, date, 0)) {
                slots[c.period] = slots[c.period].copy(cancelled = true, tag = ChangeTag.CANCELLED)
            }
            is Change.Extend -> if (hits(c.scope, c.date, date, 0)) {
                val sid = slots[c.period].subjectId
                slots[c.period] = slots[c.period].copy(tag = ChangeTag.EXTENDED)
                for (k in 1..c.extra) {
                    val p = c.period + k
                    if (p < slots.size) slots[p] = slots[p].copy(subjectId = sid, tag = ChangeTag.EXTENDED, cancelled = false)
                }
            }
        }
        return DayPlan.Classes(date, slots, sp)
    }

    /** Merges consecutive periods of one subject into rows, never across a long break. */
    fun blocks(plan: DayPlan.Classes): List<Block> {
        val out = mutableListOf<Block>()
        for (s in plan.slots) {
            val last = out.lastOrNull()
            val joins = template.periods[s.period].joinsPrevious
            if (last != null && joins && last.subjectId == s.subjectId && last.cancelled == s.cancelled && last.last == s.period - 1) {
                out[out.lastIndex] = last.copy(periods = last.periods + s.period, tag = s.tag ?: last.tag)
            } else {
                out += Block(s.subjectId, listOf(s.period), s.tag, s.cancelled)
            }
        }
        return out
    }

    fun withChange(c: Change) = Timetable(template, specials, changes + c, semester)
    fun withoutChange(id: Long) = Timetable(template, specials, changes.filterNot { it.id == id }, semester)
    fun withSpecial(s: SpecialDay) = Timetable(template, specials.filterNot { it.date == s.date } + s, changes, semester)
    fun withoutSpecial(date: LocalDate) = Timetable(template, specials.filterNot { it.date == date }, changes, semester)

    companion object {
        /**
         * Does a change anchored at [anchor] apply on [date]? [shift] is the day offset of a swap's second leg,
         * so a dated range ends on the matching day for both legs.
         */
        internal fun hits(scope: Scope, anchor: LocalDate, date: LocalDate, shift: Long): Boolean = when (scope) {
            Scope.Once -> date == anchor
            Scope.FromNow -> date.dayOfWeek == anchor.dayOfWeek && !date.isBefore(anchor)
            is Scope.Until -> date.dayOfWeek == anchor.dayOfWeek && !date.isBefore(anchor) && !date.isAfter(scope.last.plusDays(shift))
        }
    }
}
