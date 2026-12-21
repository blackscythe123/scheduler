package app.planner.core

import java.time.LocalDateTime

data class Reminder(val at: LocalDateTime, val kind: Kind, val title: String, val text: String, val ref: String) {
    enum class Kind { CLASS, CHECK_IN, EVENT, MEAL }

    /** Stable id so a reminder replaces itself instead of stacking. */
    val key: String get() = "$kind:$ref:${at.toLocalDate()}"

    companion object {
        /** The key of a day's check-in, so "All present" can dismiss exactly that notification. */
        fun checkInKey(day: java.time.LocalDate) = "${Kind.CHECK_IN}:checkin:$day"
    }
}

object Reminders {
    /**
     * Every reminder strictly after [after] and up to [until], in time order.
     * Nothing is scheduled inside the quiet (sleep) hours. The daily check-in is only for days with
     * counted classes; whether anything is still unmarked is checked when it fires.
     */
    fun between(s: AppState, after: LocalDateTime, until: LocalDateTime): List<Reminder> {
        val p = s.prefs
        val out = mutableListOf<Reminder>()
        var d = after.toLocalDate()
        while (!d.isAfter(until.toLocalDate())) {
            val day = Agenda.day(s, d, mess = p.mealReminders)
            var hasCounted = false
            for (e in day) {
                val start = e.start ?: continue
                when (e.kind) {
                    Entry.Kind.CLASS -> {
                        if (e.block?.cancelled == true) continue
                        if (s.subjectMap[e.ref]?.counted == true) hasCounted = true
                        if (p.remindBefore > 0) out += Reminder(
                            LocalDateTime.of(d, start).minusMinutes(p.remindBefore.toLong()), Reminder.Kind.CLASS,
                            e.title, "Starts at ${Clock.hm(start)}" + (e.detail.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                            "${e.ref}@${e.block?.first}",
                        )
                    }
                    Entry.Kind.EVENT, Entry.Kind.TASK -> {
                        val item = s.items.firstOrNull { it.id.toString() == e.ref } ?: continue
                        if (!item.remind || e.done) continue
                        val lead = if (e.kind == Entry.Kind.EVENT) p.remindBefore.toLong().coerceAtLeast(0) else 0
                        out += Reminder(
                            LocalDateTime.of(d, start).minusMinutes(lead), Reminder.Kind.EVENT, e.title,
                            if (lead > 0) "At ${Clock.hm(start)}" else "Now", e.ref,
                        )
                    }
                    Entry.Kind.MEAL -> out += Reminder(LocalDateTime.of(d, start), Reminder.Kind.MEAL, e.title, e.detail, e.ref)
                }
            }
            val ci = p.checkIn
            if (ci != null && hasCounted) {
                out += Reminder(LocalDateTime.of(d, ci), Reminder.Kind.CHECK_IN, "Mark today's attendance", "Tap All present, or review each class", "checkin")
            }
            d = d.plusDays(1)
        }
        return out.filter { it.at.isAfter(after) && !it.at.isAfter(until) && !p.quiet(it.at.toLocalTime()) }.sortedBy { it.at }
    }

    fun next(s: AppState, after: LocalDateTime): Reminder? = between(s, after, after.plusDays(8)).firstOrNull()

    /**
     * What to show when the alarm wakes the app at [now]. [armed] is the time the alarm was set for
     * (null if unknown). Everything from just before the armed time up to now is due, never more than an
     * hour back, and anything whose key is in [shown] is skipped so nothing appears twice.
     */
    fun dueOnWake(s: AppState, now: LocalDateTime, armed: LocalDateTime?, shown: Set<String>): List<Reminder> {
        val floor = now.minusHours(1)
        val from = (armed?.minusSeconds(1) ?: now.minusMinutes(1)).let { if (it.isBefore(floor)) floor else it }
        return between(s, from, now.plusSeconds(30)).filter { it.key !in shown }
    }
}

object Clock {
    private val hm = java.time.format.DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.ENGLISH)
    fun hm(t: java.time.LocalTime): String = t.format(hm).lowercase()
}
