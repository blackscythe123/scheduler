package app.planner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.planner.core.AppState
import app.planner.core.Mark
import app.planner.core.Subject
import app.planner.core.Words
import app.planner.ui.kit.T
import app.planner.ui.theme.LocalGlass
import app.planner.ui.theme.Type
import app.planner.ui.theme.c
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

object Fmt {
    private val hm = DateTimeFormatter.ofPattern("h:mm", Locale.ENGLISH)
    private val hma = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
    private val dayLong = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)
    private val dayShort = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
    fun time(t: LocalTime): String = t.format(hm)
    fun timeA(t: LocalTime): String = t.format(hma).lowercase()
    fun dayLong(d: LocalDate): String = d.format(dayLong)
    fun dayShort(d: LocalDate): String = d.format(dayShort)
    fun dow(d: DayOfWeek): String = d.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
    fun dowLong(d: DayOfWeek): String = d.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    fun relative(d: LocalDate, today: LocalDate = LocalDate.now()): String = when (d) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        today.plusDays(1) -> "Tomorrow"
        else -> dayShort(d)
    }

    /** "Yesterday, Sun 20 Dec", or just "Fri 18 Dec" when the day has no nearer name. Never says a date twice. */
    fun heading(d: LocalDate, today: LocalDate = LocalDate.now()): String =
        listOf(relative(d, today), dayShort(d)).distinct().joinToString(", ")
}

/** A subject's dot colour. Uncounted ones (tutorial, library) are grey. */
@Composable
fun subjectColor(s: AppState, id: String?): Color {
    val g = LocalGlass.current
    val sub = s.subjects.firstOrNull { it.id == id } ?: return g.hint.c
    if (!sub.counted) return g.hint.c
    val i = s.subjects.filter { it.counted }.indexOf(sub)
    return g.subjects[i.coerceAtLeast(0) % g.subjects.size].c
}

fun Subject.label() = name

/**
 * Present / Absent / Cancelled for one class. Tapping the chosen one again clears it (not marked).
 * Read by TalkBack as three radio buttons named for the class.
 */
@Composable
fun MarkControl(mark: Mark?, what: String, onMark: (Mark?) -> Unit) {
    val g = LocalGlass.current
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (m in listOf(Mark.PRESENT, Mark.ABSENT, Mark.CANCELLED)) {
            val on = mark == m
            // Selected: the AAA text colour becomes the fill and the page colour the label,
            // so the pair is the one GlassContrastTest already checks (text token on bg/card).
            val label = if (g.dark) g.bg.c else g.card.c
            val (bg, fg) = when {
                !on -> g.fill.c to g.text.c
                m == Mark.PRESENT -> g.okText.c to label
                m == Mark.ABSENT -> g.badText.c to label
                else -> g.secondary.c to label
            }
            val word = markWord(m)
            Box(
                Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).background(bg)
                    .selectable(on, role = Role.RadioButton) { onMark(if (on) null else m) }
                    .semantics { contentDescription = "$word, $what" + if (on) ". Tap again to clear" else "" }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) { T(word, Type.captionStrong, fg, align = TextAlign.Center, maxLines = 1) }
        }
    }
}

/** A labelled text field with Glass colours. The placeholder doubles as the TalkBack label. */
@Composable
fun TextInput(value: String, placeholder: String, modifier: Modifier = Modifier, singleLine: Boolean = true, onChange: (String) -> Unit) {
    val g = LocalGlass.current
    androidx.compose.material3.TextField(
        value, onChange, modifier.fillMaxWidth(),
        placeholder = { T(placeholder, Type.body, g.hint.c) },
        singleLine = singleLine,
        textStyle = Type.body,
        shape = RoundedCornerShape(12.dp),
        colors = androidx.compose.material3.TextFieldDefaults.colors(
            focusedContainerColor = g.fill.c, unfocusedContainerColor = g.fill.c,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            focusedTextColor = g.text.c, unfocusedTextColor = g.text.c, cursorColor = g.accentText.c,
        ),
    )
}
