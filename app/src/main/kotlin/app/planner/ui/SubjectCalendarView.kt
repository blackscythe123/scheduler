package app.planner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.planner.core.AppState
import app.planner.core.DayLook
import app.planner.core.DayTap
import app.planner.core.Mark
import app.planner.core.Subject
import app.planner.core.SubjectCalendar
import app.planner.core.Words
import app.planner.data.Repo
import app.planner.ui.kit.Button
import app.planner.ui.kit.ButtonKind
import app.planner.ui.kit.Dot
import app.planner.ui.kit.GlyphTap
import app.planner.ui.kit.Secondary
import app.planner.ui.kit.Space
import app.planner.ui.kit.T
import app.planner.ui.kit.tap
import app.planner.ui.theme.LocalGlass
import app.planner.ui.theme.Type
import app.planner.ui.theme.c
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val monthTitle = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)

private fun lookWord(l: DayLook?) = when (l) {
    DayLook.PRESENT -> "present"
    DayLook.ABSENT -> "absent"
    DayLook.MIXED -> "partly present"
    DayLook.CANCELLED -> "no class held"
    DayLook.UNMARKED -> "not marked"
    null -> "no class"
}

/** A month of one subject, one colour per day. Tap a past day to mark it; future days are locked. */
@Composable
fun SubjectCalendarView(sub: Subject, s: AppState, repo: Repo) {
    val g = LocalGlass.current
    val today = LocalDate.now()
    var monthText by rememberSaveable(sub.id) { mutableStateOf(YearMonth.from(today).toString()) }
    val month = YearMonth.parse(monthText)
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val looks = SubjectCalendar.month(s, sub.id, month)

    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(g.card.c).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphTap("‹", "Previous month") { monthText = month.minusMonths(1).toString() }
            T(month.format(monthTitle), Type.bodyStrong, modifier = Modifier.weight(1f).semantics { heading() }, align = TextAlign.Center)
            if (month < YearMonth.from(today)) GlyphTap("›", "Next month") { monthText = month.plusMonths(1).toString() }
            else Spacer(Modifier.width(48.dp))
        }
        Space(8.dp)
        Row(Modifier.fillMaxWidth()) {
            for (d in DayOfWeek.entries) T(Fmt.dow(d).take(2), Type.caption, g.secondary.c, Modifier.weight(1f), align = TextAlign.Center)
        }
        Space(4.dp)
        val first = month.atDay(1)
        val lead = first.dayOfWeek.value - 1
        val cells = lead + month.lengthOfMonth()
        for (row in 0 until (cells + 6) / 7) {
            Row(Modifier.fillMaxWidth()) {
                for (col in 0 until 7) {
                    val i = row * 7 + col - lead
                    if (i < 0 || i >= month.lengthOfMonth()) { Spacer(Modifier.weight(1f)); continue }
                    val day = month.atDay(i + 1)
                    DayCell(day, looks[day], day == today, day.isAfter(today), Modifier.weight(1f)) { open = day.toString() }
                }
            }
        }
        Space(8.dp)
        Legend()
    }
    open?.let { DaySheet(sub, s, repo, LocalDate.parse(it), today) { open = null } }
}

@Composable
private fun DayCell(day: LocalDate, look: DayLook?, isToday: Boolean, future: Boolean, modifier: Modifier, onTap: () -> Unit) {
    val g = LocalGlass.current
    val label = if (g.dark) g.bg.c else g.card.c
    // Filled days use the AAA text tokens as fill with the page colour on top (same pairs as MarkControl).
    val (fill, fg) = when (look) {
        DayLook.PRESENT -> g.okText.c to label
        DayLook.ABSENT -> g.badText.c to label
        DayLook.MIXED -> g.warnText.c to label
        DayLook.CANCELLED -> g.secondary.c to label
        DayLook.UNMARKED, null -> Color.Transparent to (if (future) g.secondary.c else g.text.c)
    }
    val words = "${Fmt.dayLong(day)}, " + if (future) "upcoming" else lookWord(look)
    Box(modifier.aspectRatio(1f).padding(3.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(CircleShape).background(fill)
                .then(
                    when {
                        isToday -> Modifier.border(2.dp, g.accent.c, CircleShape)
                        look == DayLook.UNMARKED -> Modifier.border(1.5.dp, g.text.c, CircleShape)
                        else -> Modifier
                    },
                )
                .tap(words, enabled = !future, onClick = onTap),
            contentAlignment = Alignment.Center,
        ) { T(day.dayOfMonth.toString(), if (isToday || look != null) Type.captionStrong else Type.caption, fg, align = TextAlign.Center, maxLines = 1) }
    }
}

@Composable
private fun Legend() {
    val g = LocalGlass.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        for ((c, w) in listOf(g.okText.c to "Present", g.badText.c to "Absent", g.warnText.c to "Mixed")) {
            Row(verticalAlignment = Alignment.CenterVertically) { Dot(c, 8.dp); Spacer(Modifier.width(4.dp)); T(w, Type.caption, g.secondary.c) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(8.dp).aspectRatio(1f).border(1.dp, g.text.c, CircleShape)); Spacer(Modifier.width(4.dp)); T("To mark", Type.caption, g.secondary.c)
        }
    }
}

@Composable
private fun DaySheet(sub: Subject, s: AppState, repo: Repo, day: LocalDate, today: LocalDate, close: () -> Unit) {
    val g = LocalGlass.current
    val kind = SubjectCalendar.tap(s, sub.id, day, today)
    val classes = SubjectCalendar.classes(s, sub.id, day)
    AlertDialog(
        onDismissRequest = close,
        title = { T(Fmt.dayLong(day), Type.title) },
        text = {
            Column {
                Secondary(sub.name)
                Space(12.dp)
                when (kind) {
                    DayTap.MARK -> {
                        val common = classes.map { it.mark }.toSet().singleOrNull()
                        if (classes.size > 1) T("Whole day (${classes.size} classes)", Type.captionStrong, g.secondary.c)
                        MarkControl(common, "${sub.name}, ${Fmt.dayLong(day)}") { m ->
                            repo.update(if (m == null) "Cleared ${Fmt.dayShort(day)}" else "Marked ${Words.mark(m).lowercase()}") {
                                SubjectCalendar.markDay(it, sub.id, day, m, today)
                            }
                            if (classes.size == 1) close()
                        }
                        if (classes.size > 1) classes.forEach { ses ->
                            val p = s.week.periods.getOrNull(ses.key.period)
                            Space(12.dp)
                            T(p?.let { Fmt.timeA(it.start) } ?: "Period ${ses.key.period + 1}", Type.captionStrong, g.secondary.c)
                            MarkControl(ses.mark, "${sub.name} at ${p?.let { Fmt.timeA(it.start) } ?: ""}") { m ->
                                repo.update(if (m == null) "Mark cleared" else "Marked ${Words.mark(m).lowercase()}") { it.mark(ses.key, m) }
                            }
                        }
                    }
                    DayTap.NO_CLASS -> T("No ${sub.name} class on this day.")
                    DayTap.BEFORE_TRACKING -> {
                        T("Not counting this day yet.")
                        Space(8.dp)
                        Secondary("Start counting from ${Fmt.dayLong(day)}? Every class from then until today shows up, not marked, so you can mark each one here.")
                        if (s.baselines.isNotEmpty()) {
                            Space(8.dp)
                            Secondary("If your 'Before tracking' numbers already include these days, lower them on each subject so nothing counts twice.")
                        }
                        Space(12.dp)
                        Button("Start counting from ${Fmt.dayShort(day)}", Modifier.fillMaxWidth()) {
                            repo.update("Counting from ${Fmt.dayShort(day)}") { SubjectCalendar.startFrom(it, day, LocalDateTime.now()) }
                        }
                    }
                    DayTap.FUTURE -> T("Future days can't be marked yet.")
                }
            }
        },
        confirmButton = { TextButton(close) { T("Done", Type.bodyStrong, g.accentText.c) } },
        containerColor = g.card.c,
    )
}
