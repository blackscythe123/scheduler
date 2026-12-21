package app.planner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.planner.core.Actually
import app.planner.core.AppState
import app.planner.core.CatchUp
import app.planner.core.Change
import app.planner.core.DayPlan
import app.planner.core.Effects
import app.planner.core.Entry
import app.planner.core.Mark
import app.planner.core.Scope
import app.planner.core.daysAgo
import app.planner.core.withActually
import app.planner.data.Repo
import app.planner.ui.kit.AppBar
import app.planner.ui.kit.Button
import app.planner.ui.kit.ButtonKind
import app.planner.ui.kit.Divider
import app.planner.ui.kit.Dot
import app.planner.ui.kit.Glyph
import app.planner.ui.kit.Group
import app.planner.ui.kit.Line
import app.planner.ui.kit.Pill
import app.planner.ui.kit.ScreenPadding
import app.planner.ui.kit.Secondary
import app.planner.ui.kit.Segmented
import app.planner.ui.kit.Space
import app.planner.ui.kit.T
import app.planner.ui.kit.tap
import app.planner.ui.kit.toneText
import app.planner.ui.theme.LocalGlass
import app.planner.ui.theme.Type
import app.planner.ui.theme.c
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters

private enum class What(val words: String) {
    SWAP("Swapped with another period"), OTHER("A different subject"), LONGER("A longer class"), NONE("No class that day"),
}

/**
 * One class on one day, from anywhere. Marks apply at once (with undo) and show what they do.
 * "It was actually" records a swap, another subject, a longer class or no class, on the day or days later.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClassSheet(s: AppState, repo: Repo, nav: Nav, date: LocalDate, e: Entry, onClose: () -> Unit) {
    val g = LocalGlass.current
    val block = e.block ?: run { onClose(); return }
    val period = block.first
    val today = LocalDate.now()
    // Read the class fresh from the state, so marks made here show at once.
    val live = app.planner.core.Agenda.day(s, date, mess = false).firstOrNull { it.kind == Entry.Kind.CLASS && it.block?.first == period } ?: e
    val keys = live.sessions.map { it.key }
    val st = s.book.status(e.ref)
    var what by remember { mutableStateOf<What?>(null) }
    var otherDate by remember { mutableStateOf(date) }
    var otherPeriod by remember { mutableIntStateOf(if (period + 1 < s.week.periods.size) period + 1 else 0) }
    var subject by remember { mutableStateOf(s.subjects.firstOrNull { it.id != e.ref }?.id ?: e.ref) }
    var extra by remember { mutableIntStateOf(1) }
    var scopeKind by remember { mutableIntStateOf(0) }
    var until by remember { mutableStateOf(date.plusWeeks(4)) }
    var pickUntil by remember { mutableStateOf(false) }
    val changesHere = s.changes.filter { c -> (c.date == date && c.period in block.periods) || (c is Change.Swap && c.otherDate == date && c.otherPeriod in block.periods) }

    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = g.bg.c) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                T(live.title, Type.title)
                Secondary("${Fmt.dayLong(date)} · ${Fmt.timeA(live.start!!)} to ${Fmt.timeA(live.end!!)}")
                Space(6.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill(daysAgo(date, today), g.text.c)
                    if (st.percent != null) Pill("Now ${pct(st)}", toneText(st.tone))
                }
                Space(12.dp)
                if (keys.isNotEmpty()) {
                    MarkWithEffect(s, e.ref, keys, live.mark, live.title) { m ->
                        repo.update(if (m == null) "Cleared" else "${live.title}: ${markWord(m).lowercase()}") { it.markBlock(date, block, m) }
                    }
                } else if (s.subjectMap[e.ref]?.counted == false) {
                    Secondary("This period doesn't count for attendance. You can still swap it or change it below.")
                } else if (block.cancelled) {
                    Secondary("This class was not held, so it does not count.")
                } else {
                    Secondary("You can mark it once it has finished.")
                }
                if (changesHere.isNotEmpty()) {
                    Space(12.dp)
                    Group {
                        changesHere.forEachIndexed { i, c ->
                            if (i > 0) Divider()
                            Line(describe(c, s), "Tap to undo this change. Marks come back with it.", titleColor = g.text.c, onClick = {
                                repo.update("Change removed", reconcile = true) { it.copy(changes = it.changes.filterNot { x -> x.id == c.id }) }
                            })
                        }
                    }
                }
                Space(12.dp)
                T("It was actually", Type.captionStrong, g.secondary.c, Modifier.padding(start = 4.dp))
                Group {
                    Column(Modifier.selectableGroup()) {
                        What.entries.forEachIndexed { i, w ->
                            if (i > 0) Divider()
                            Radio(what == w, w.words) { what = if (what == w) null else w }
                        }
                    }
                }
                when (what) {
                    What.SWAP -> {
                        Secondary("Swapped with which day?")
                        Space(6.dp)
                        val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                        DayStrip(monday, otherDate, today) { otherDate = it }
                        Space(8.dp)
                        Group {
                            val row = s.timetable.baseRow(otherDate)
                            if (row == null) Line("No classes that day")
                            else Column(Modifier.selectableGroup()) {
                                s.week.periods.forEachIndexed { i, p ->
                                    if (otherDate == date && i in block.periods) return@forEachIndexed
                                    val nm = row[i]?.let { s.subjectMap[it]?.name } ?: "Free"
                                    Radio(otherPeriod == i, "${Fmt.timeA(p.start)}  $nm") { otherPeriod = i }
                                }
                            }
                        }
                    }
                    What.OTHER -> Group {
                        Column(Modifier.selectableGroup()) {
                            s.subjects.filter { it.id != e.ref }.forEach { sub -> Radio(subject == sub.id, sub.name) { subject = sub.id } }
                        }
                    }
                    What.LONGER -> {
                        Secondary("It ran on into the next")
                        Space(6.dp)
                        Segmented(listOf(1 to "1 period", 2 to "2 periods"), extra) { extra = it }
                    }
                    What.NONE -> Secondary("It won't count for or against you. If you had marked it, the mark is kept aside and comes back if you undo this.")
                    null -> {}
                }
                if (what != null) {
                    Space(12.dp)
                    Secondary("Repeat")
                    Space(6.dp)
                    Segmented(listOf(0 to "Just that day", 1 to "Every week", 2 to "Until a date"), scopeKind) { scopeKind = it }
                    if (scopeKind == 2) Group { Line("Last week it applies", value = Fmt.dayShort(until), onClick = { pickUntil = true }) }
                }
                Space(8.dp)
                Group { Line("Open ${live.title}", "Calendar and numbers", onClick = { onClose(); nav.go(Route.Subject(e.ref)) }) }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button("Close", Modifier.weight(1f), ButtonKind.TINTED) { onClose() }
                Button("Save", Modifier.weight(2f), enabled = what != null) {
                    val w = what ?: return@Button
                    val scope = when (scopeKind) { 0 -> Scope.Once; 1 -> Scope.FromNow; else -> Scope.Until(until) }
                    val a = when (w) {
                        What.SWAP -> Actually.Swapped(otherDate, otherPeriod)
                        What.OTHER -> Actually.OtherSubject(subject)
                        What.LONGER -> Actually.Longer(extra)
                        What.NONE -> Actually.NoClass
                    }
                    repo.update("Saved: ${w.words.lowercase()}") { it.withActually(date, period, a, scope, LocalDateTime.now()) }
                    onClose()
                }
            }
        }
    }
    if (pickUntil) DateDialog(until, { pickUntil = false }) { until = it; pickUntil = false }
}

/** A radio row with a visible ring, read by TalkBack as a radio button. */
@Composable
fun Radio(on: Boolean, text: String, onClick: () -> Unit) {
    val g = LocalGlass.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(on, role = Role.RadioButton, onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.width(22.dp).heightIn(min = 22.dp).clip(RoundedCornerShape(50))
                .background(if (on) g.accent.c else g.fill.c),
            contentAlignment = Alignment.Center,
        ) { if (on) Box(Modifier.width(8.dp).heightIn(min = 8.dp).clip(RoundedCornerShape(50)).background(g.onAccent.c)) }
        Spacer(Modifier.width(12.dp))
        T(text, Type.body, modifier = Modifier.weight(1f))
    }
}

/** Present / Absent / No class, each saying what it does to the subject's percentage. */
@Composable
private fun MarkWithEffect(s: AppState, subjectId: String, keys: List<app.planner.core.SessionKey>, mark: Mark?, what: String, onMark: (Mark?) -> Unit) {
    val g = LocalGlass.current
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (m in listOf(Mark.PRESENT, Mark.ABSENT, Mark.CANCELLED)) {
            val on = mark == m
            val effect = if (m == Mark.CANCELLED) "Not counted" else pct(Effects.after(s, subjectId, keys, m))
            val label = if (g.dark) g.bg.c else g.card.c
            val (bg, fg) = when {
                !on -> g.fill.c to g.text.c
                m == Mark.PRESENT -> g.okText.c to label
                m == Mark.ABSENT -> g.badText.c to label
                else -> g.secondary.c to label
            }
            Column(
                Modifier.weight(1f).heightIn(min = 56.dp).clip(RoundedCornerShape(12.dp)).background(bg)
                    .selectable(on, role = Role.RadioButton) { onMark(if (on) null else m) }
                    .semantics { contentDescription = "${markWord(m)}, $what. " + (if (m == Mark.CANCELLED) effect else "Then $effect") + if (on) ". Tap again to clear" else "" }
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                T(markWord(m), Type.captionStrong, fg, align = TextAlign.Center, maxLines = 1)
                T(if (m == Mark.CANCELLED) effect else "Then $effect", Type.caption, fg, align = TextAlign.Center, maxLines = 1)
            }
        }
    }
}

/** Every day with classes still to mark, newest first. The evening check-in opens this page. */
@Composable
fun CatchUpScreen(s: AppState, repo: Repo, nav: Nav) {
    val g = LocalGlass.current
    val days = CatchUp.days(s)
    var sheet by remember { mutableStateOf<Pair<LocalDate, Entry>?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { AppBar("Catch up", Glyph.BACK, "Back", { nav.back() }) }
        if (days.isEmpty()) item {
            Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                T("All marked", Type.title)
                Secondary("Every class so far has a mark.")
            }
        }
        for (d in days) {
            item(key = d.date.toString()) {
                val plan = s.timetable.plan(d.date)
                val follows = (plan as? DayPlan.Classes)?.special?.follows?.let { " · follows ${Fmt.dowLong(it)}" } ?: ""
                Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    T(Fmt.heading(d.date) + follows, Type.captionStrong, g.secondary.c, Modifier.weight(1f))
                }
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(g.card.c).padding(vertical = 4.dp)) {
                    d.classes.forEachIndexed { i, e ->
                        if (i > 0) Divider()
                        Row(
                            Modifier.fillMaxWidth().tap("${e.title} at ${Fmt.timeA(e.start!!)}. Open to change") { sheet = d.date to e }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            T(Fmt.time(e.start!!), Type.captionStrong, g.secondary.c, Modifier.width(48.dp))
                            Dot(subjectColor(s, e.ref)); Spacer(Modifier.width(12.dp))
                            T(e.title, Type.body, modifier = Modifier.weight(1f), maxLines = 2)
                        }
                        Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
                            MarkControl(null, "${e.title}, ${Fmt.dayLong(d.date)}") { m ->
                                repo.update(if (m == null) "Cleared" else "${e.title}: ${markWord(m).lowercase()}") { it.markBlock(d.date, e.block!!, m) }
                            }
                        }
                    }
                }
                Space(4.dp)
                Button("All present on ${Fmt.dow(d.date.dayOfWeek)} ${d.date.dayOfMonth}", Modifier.fillMaxWidth(), ButtonKind.TINTED) {
                    val keys = d.classes.flatMap { it.sessions }.filter { it.mark == null }.map { it.key }.toSet()
                    repo.update("${keys.size} marked present") { st -> st.copy(sessions = st.sessions.map { if (it.key in keys) it.copy(mark = Mark.PRESENT) else it }) }
                }
            }
        }
    }
    sheet?.let { (d, e) -> ClassSheet(s, repo, nav, d, e) { sheet = null } }
}
