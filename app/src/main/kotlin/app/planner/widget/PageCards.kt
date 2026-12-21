package app.planner.widget

import app.planner.core.Agenda
import app.planner.core.AppState
import app.planner.core.Band
import app.planner.core.CardId
import app.planner.core.Copy
import app.planner.core.GridCard
import app.planner.core.GridLayout
import app.planner.core.ItemKind
import app.planner.core.LayoutMode
import app.planner.core.Meal
import app.planner.core.Words
import app.planner.core.ahead
import app.planner.core.upcoming
import app.planner.ui.Fmt
import app.planner.ui.pct
import java.time.LocalDateTime

/** One card on the full-page widget: plain words, the screen it opens, and what TalkBack says. */
data class PageCard(
    val id: String, val screen: String, val label: String, val main: String, val sub: String,
    /** The label as said aloud. Labels are shown in capitals, so dates and names need their own spoken form. */
    val said: String = label.lowercase().replaceFirstChar { it.uppercase() },
) {
    val speech: String get() = listOf(said, main, sub.replace('\n', ',')).filter { it.isNotBlank() }.joinToString(". ") + ". Opens Planner"
}

/** One row of the full-page widget. */
sealed interface PageRow {
    data class Full(val card: PageCard, val tall: Boolean) : PageRow
    data class Columns(val left: List<Pair<PageCard, Boolean>>, val right: List<Pair<PageCard, Boolean>>) : PageRow
}

/** The cards of the full-page home screen widget, in the same order as the swipe-left page layout. */
object PageCards {
    fun order(s: AppState): List<CardId> {
        val page = s.feed
        val ids = if (page.mode == LayoutMode.GRID) page.grid.cards.map { it.id }
        else page.free.cards.sortedWith(compareBy({ it.rect.y }, { it.rect.x })).map { it.id }
        return ids.mapNotNull(CardId::of)
    }

    fun all(s: AppState, now: LocalDateTime): List<PageCard> = order(s).map { card(it, s, now) }

    /** The layout the user arranged on the swipe-left page (free mode is shown as its nearest grid). */
    fun grid(s: AppState): GridLayout = if (s.feed.mode == LayoutMode.GRID) s.feed.grid else s.feed.free.toGrid()

    /** The widget's rows: same order, widths and tall cards as the swipe-left page. Unknown cards are skipped. */
    fun rows(s: AppState, now: LocalDateTime): List<PageRow> {
        fun c(g: GridCard) = CardId.of(g.id)?.let { card(it, s, now) to g.tall }
        return grid(s).bands().mapNotNull { b ->
            when (b) {
                is Band.Full -> c(b.card)?.let { PageRow.Full(it.first, it.second) }
                is Band.Columns -> PageRow.Columns(b.left.mapNotNull(::c), b.right.mapNotNull(::c)).takeIf { it.left.isNotEmpty() || it.right.isNotEmpty() }
            }
        }
    }

    fun card(id: CardId, s: AppState, now: LocalDateTime): PageCard {
        val today = now.toLocalDate()
        return when (id) {
            CardId.NEXT -> {
                val (cur, next) = Agenda.nowAndNext(s, now)
                val up = Agenda.upcoming(s, now)
                when {
                    cur != null -> PageCard(id.id, "today", "NOW", cur.title, "Until ${Fmt.timeA(cur.end!!)}" + (next?.let { "\nThen ${it.title} at ${Fmt.timeA(it.start!!)}" } ?: ""))
                    up != null -> PageCard(id.id, "today", "NEXT CLASS", up.second.title, "${Fmt.relative(up.first, today)}, ${Fmt.timeA(up.second.start!!)}")
                    else -> PageCard(id.id, "today", "NEXT CLASS", "No classes this week", "")
                }
            }
            CardId.TODAY -> {
                val (day, all) = Agenda.ahead(s, now)
                val word = if (day == today) "TODAY" else "TOMORROW"
                PageCard(
                    id.id, "today", "$word · ${Fmt.dayShort(day).uppercase()}",
                    if (all.isEmpty()) "Nothing planned" else "${all.size} ${if (all.size == 1) "thing" else "things"}",
                    all.take(8).joinToString("\n") { "${it.start?.let(Fmt::time) ?: "Any time"}  ${it.title}" },
                    said = "${if (day == today) "Today" else "Tomorrow"}, ${Fmt.dayShort(day)}",
                )
            }
            CardId.ATTENDANCE -> {
                val st = s.book.totalStatus()
                PageCard(id.id, "attendance", "ATTENDANCE", if (st.percent == null) "No classes yet" else pct(st), if (st.percent == null) "" else Copy.status(st, s.prefs.attendance.target))
            }
            CardId.SUBJECTS -> PageCard(
                id.id, "attendance", "SUBJECTS", "",
                s.subjects.filter { it.counted }.joinToString("\n") { "${pct(s.book.status(it.id))}  ${it.short}" },
            )
            CardId.CHECKIN -> {
                val n = s.sessions.count { it.mark == null }
                PageCard(id.id, "unmarked", "CHECK-IN", if (n == 0) "All marked" else "$n to mark", if (n == 0) "Nothing waiting" else "Tap to mark them")
            }
            CardId.MESS -> {
                val menu = s.mess
                val t = now.toLocalTime()
                val meal = menu?.times?.firstOrNull { t < it.end }?.meal ?: Meal.BREAKFAST
                val day = if (menu?.times?.all { t >= it.end } == true) today.plusDays(1) else today
                PageCard(id.id, "mess", "MESS", Words.meal(meal) + if (day != today) " tomorrow" else "", menu?.dish(day.dayOfWeek, meal).orEmpty().ifBlank { "No menu" })
            }
            CardId.TASKS -> {
                val open = s.items.filter { it.kind == ItemKind.TASK && !it.doneFor(today) && (it.on(today) || it.date == null) }
                PageCard(id.id, "plan", "TASKS", if (open.isEmpty()) "All done" else "${open.size} open", open.take(5).joinToString("\n") { it.title })
            }
            CardId.THOUGHTS -> {
                val th = s.items.filter { it.kind == ItemKind.THOUGHT }.maxByOrNull { it.id }
                PageCard(id.id, "thoughts", "THOUGHTS", "", th?.let { it.note.ifBlank { it.title } } ?: "Tap to write one")
            }
            CardId.WEEK -> {
                val mon = today.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
                val days = (0L until 7L).map { mon.plusDays(it) }.filter { s.timetable.plan(it) is app.planner.core.DayPlan.Classes }
                PageCard(id.id, "week", "THIS WEEK", "${days.size} class days", days.joinToString("  ") { Fmt.dow(it.dayOfWeek) })
            }
        }
    }
}
