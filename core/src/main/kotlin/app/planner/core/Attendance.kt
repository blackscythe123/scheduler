@file:UseSerializers(LocalDateSer::class, LocalTimeSer::class)

package app.planner.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import java.time.LocalDate
import java.time.LocalDateTime

@Serializable

enum class Mark { PRESENT, ABSENT, CANCELLED }

/** Where a class happened. A theory class has one per period; a lab block has one, at its first period. */
@Serializable
data class SessionKey(val date: LocalDate, val period: Int) : Comparable<SessionKey> {
    override fun compareTo(other: SessionKey) = compareValuesBy(this, other, { it.date }, { it.period })
}

/** A class that was held (or should have been). [mark] null means not marked yet; clearing a mark sets it back to null. */
@Serializable
data class Session(val key: SessionKey, val subjectId: String, val mark: Mark?)

@Serializable

enum class AttendanceRule { EACH_SUBJECT, TOTAL, BOTH }

@Serializable

data class AttendanceSettings(
    /** Percent, 50 to 95. */
    val target: Int = 75,
    val rule: AttendanceRule = AttendanceRule.BOTH,
    /** How many classes one lab block counts as: 1, 2 or 3. */
    val labUnits: Int = 1,
) {
    init {
        require(target in 50..95) { "Target must be 50 to 95" }
        require(labUnits in 1..3) { "A lab counts as 1, 2 or 3 classes" }
    }
}

/** Classes attended and held before the app started tracking (entered at setup). */
@Serializable
data class Baseline(val attended: Int, val held: Int) {
    init { require(attended in 0..held) { "Attended can't be more than held" } }
}

data class Count(val attended: Int, val held: Int)

enum class Tone { NO_CLASSES, SAFE, ON_THE_LINE, BELOW }

data class Status(
    /** Null when no classes have been held. */
    val percent: Double?,
    val canMiss: Int,
    val mustAttend: Int,
    /** True when the numbers come from the total, not the subject itself (rule TOTAL). */
    val fromTotal: Boolean = false,
) {
    val tone: Tone
        get() = when {
            percent == null -> Tone.NO_CLASSES
            mustAttend > 0 -> Tone.BELOW
            canMiss == 0 -> Tone.ON_THE_LINE
            else -> Tone.SAFE
        }
}

object AttendanceMath {
    /** Exact integer maths, so 75.0 % is never read as 74.999 %. */
    fun status(c: Count, target: Int): Status {
        if (c.held == 0) return Status(null, 0, 0)
        val pct = c.attended * 100.0 / c.held
        val have = 100L * c.attended
        val need = target.toLong() * c.held
        return if (have >= need) {
            Status(pct, canMiss = ((have - need) / target).toInt(), mustAttend = 0)
        } else {
            val n = (need - have + (100 - target) - 1) / (100 - target)
            Status(pct, canMiss = 0, mustAttend = n.toInt())
        }
    }
}

class AttendanceBook(
    private val subjects: Map<String, Subject>,
    private val sessions: Collection<Session>,
    private val baselines: Map<String, Baseline> = emptyMap(),
    val settings: AttendanceSettings = AttendanceSettings(),
) {
    private fun weight(id: String) = if (subjects[id]?.isLab == true) settings.labUnits else 1

    fun count(subjectId: String): Count {
        val b = baselines[subjectId] ?: Baseline(0, 0)
        var a = b.attended
        var t = b.held
        for (s in sessions) if (s.subjectId == subjectId) when (s.mark) {
            Mark.PRESENT -> { a++; t++ }
            Mark.ABSENT -> t++
            Mark.CANCELLED, null -> {}
        }
        val w = weight(subjectId)
        return Count(a * w, t * w)
    }

    fun total(): Count {
        var a = 0
        var t = 0
        for ((id, s) in subjects) if (s.counted) {
            val c = count(id); a += c.attended; t += c.held
        }
        return Count(a, t)
    }

    fun totalStatus(): Status = AttendanceMath.status(total(), settings.target)

    /** The status shown for a subject, under the user's rule. */
    fun status(subjectId: String): Status {
        val own = AttendanceMath.status(count(subjectId), settings.target)
        if (own.percent == null) return own
        val tot = totalStatus()
        return when (settings.rule) {
            AttendanceRule.EACH_SUBJECT -> own
            AttendanceRule.TOTAL -> own.copy(canMiss = tot.canMiss, mustAttend = tot.mustAttend, fromTotal = true)
            AttendanceRule.BOTH -> own.copy(
                canMiss = minOf(own.canMiss, tot.canMiss),
                mustAttend = maxOf(own.mustAttend, tot.mustAttend),
            )
        }
    }

    fun unmarked(): List<Session> = sessions.filter { it.mark == null }.sortedBy { it.key }
}

object Sessions {
    /**
     * The classes held on a day up to [now]: one per period for theory, one per lab block.
     * Uncounted subjects (tutorial, library...) and cancelled periods are left out.
     */
    fun held(tt: Timetable, subjects: Map<String, Subject>, date: LocalDate, now: LocalDateTime): List<Pair<SessionKey, String>> {
        val plan = tt.plan(date) as? DayPlan.Classes ?: return emptyList()
        val out = mutableListOf<Pair<SessionKey, String>>()
        for (b in tt.blocks(plan)) {
            val sid = b.subjectId ?: continue
            val sub = subjects[sid] ?: continue
            if (!sub.counted || b.cancelled) continue
            val starts = if (sub.isLab) listOf(b.first) else b.periods
            for (p in starts) {
                val endsAt = if (sub.isLab) tt.template.periods[b.last].end else tt.template.periods[p].end
                if (!LocalDateTime.of(date, endsAt).isAfter(now)) out += SessionKey(date, p) to sid
            }
        }
        return out
    }

    /**
     * Brings stored sessions in line with the timetable after a change, keeping every mark:
     * a class that was swapped or replaced moves its mark to the subject actually taught,
     * and a cancelled one is marked cancelled. New held classes appear unmarked.
     * A session that no longer exists (the day became a holiday, the class was cancelled, the timetable
     * was edited) leaves the list, so it stops counting. If it was marked, the mark is parked; when the
     * class comes back (the change is removed, the timetable restored) the parked mark is put back.
     * No mark is ever lost or rewritten. Undo restores both lists.
     */
    fun reconcile(
        tt: Timetable, subjects: Map<String, Subject>, existing: Collection<Session>,
        dates: Iterable<LocalDate>, now: LocalDateTime, parked: Collection<Session> = emptyList(),
    ): Reconciled {
        val byKey = existing.associateBy { it.key }.toMutableMap()
        val park = parked.associateBy { it.key }.toMutableMap()
        for (d in dates) {
            val held = held(tt, subjects, d, now).toMap()
            for ((k, s) in byKey.filterKeys { it.date == d }) {
                val sid = held[k]
                if (sid != null) byKey[k] = s.copy(subjectId = sid)
                else { byKey.remove(k); if (s.mark != null) park[k] = s }
            }
            for ((k, sid) in held) if (k !in byKey) byKey[k] = Session(k, sid, park.remove(k)?.mark)
        }
        return Reconciled(byKey.values.sortedBy { it.key }, park.values.sortedBy { it.key })
    }

    data class Reconciled(val sessions: List<Session>, val parked: List<Session>)
}
