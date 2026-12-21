package app.planner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import app.planner.core.Change
import app.planner.core.ChangeTag
import app.planner.core.DayPlan
import app.planner.core.OffReason
import app.planner.core.Scope
import app.planner.core.SpecialDay
import app.planner.core.SpecialType
import app.planner.core.Words
import app.planner.data.Repo
import app.planner.ui.kit.Button
import app.planner.ui.kit.ButtonKind
import app.planner.ui.kit.Divider
import app.planner.ui.kit.Dot
import app.planner.ui.kit.GlyphTap
import app.planner.ui.kit.Group
import app.planner.ui.kit.LargeTitle
import app.planner.ui.kit.Line
import app.planner.ui.kit.ScreenPadding
import app.planner.ui.kit.Secondary
import app.planner.ui.kit.Segmented
import app.planner.ui.kit.Space
import app.planner.ui.kit.T
import app.planner.ui.kit.tap
import app.planner.ui.theme.LocalGlass
import app.planner.ui.theme.Type
import app.planner.ui.theme.c
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.TemporalAdjusters

fun describe(c: Change, s: AppState): String {
    val subs = s.subjectMap
    val tt = s.timetable
    fun at(d: LocalDate, p: Int): String {
        val name = tt.baseRow(d)?.getOrNull(p)?.let { subs[it]?.name } ?: "Free"
        return "$name (${Fmt.dow(d.dayOfWeek)} ${Fmt.timeA(s.week.periods[p].start)})"
    }
    val what = when (c) {
        is Change.Swap -> "Swap ${at(c.date, c.period)} with ${at(c.otherDate, c.otherPeriod)}"
        is Change.Replace -> "${subs[c.subjectId]?.name ?: c.subjectId} instead of ${at(c.date, c.period)}"
        is Change.Extend -> "${at(c.date, c.period)} runs ${c.extra} more ${if (c.extra == 1) "period" else "periods"}"
        is Change.Cancel -> "${at(c.date, c.period)} cancelled"
    }
    val from = if (c.scope == Scope.Once) "on ${Fmt.dayShort(c.date)}" else "from ${Fmt.dayShort(c.date)}"
    return "$what. ${Words.scope(c.scope)}, $from"
}

@Composable
fun WeekScreen(s: AppState, repo: Repo, nav: Nav) {
    val g = LocalGlass.current
    val today = LocalDate.now()
    var dayText by rememberSaveable { mutableStateOf(today.toString()) }
    val day = LocalDate.parse(dayText)
    val monday = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    var change by remember { mutableStateOf<Int?>(null) }
    val tt = s.timetable
    val plan = tt.plan(day)
    val active = s.changes.filter { c ->
        val end = when (val sc = c.scope) { Scope.Once -> c.date; Scope.FromNow -> LocalDate.MAX; is Scope.Until -> sc.last }
        !end.isBefore(today.minusDays(7))
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = ScreenPadding) {
        item {
            LargeTitle("Week", "Week of ${Fmt.dayShort(monday)}") {
                GlyphTap("‹", "Previous week") { dayText = day.minusWeeks(1).toString() }
                Spacer(Modifier.width(8.dp))
                GlyphTap("›", "Next week") { dayText = day.plusWeeks(1).toString() }
            }
            DayStrip(monday, day, today) { dayText = it.toString() }
            Space(8.dp)
        }
        item {
            Group(
                Fmt.dayLong(day),
                footer = if (plan is DayPlan.Classes) "Tap a period to swap it, give it to another subject, extend it or cancel it." else null,
            ) {
                when (plan) {
                    is DayPlan.Off -> Line(
                        when (plan.reason) {
                            OffReason.HOLIDAY -> "Holiday"
                            OffReason.EXAM -> "Exam day"
                            OffReason.WEEKEND -> "No classes"
                            OffReason.OUTSIDE_SEMESTER -> "Before tracking started"
                        },
                        plan.special?.label?.ifBlank { null },
                    )
                    is DayPlan.Classes -> plan.slots.forEachIndexed { i, slot ->
                        val p = s.week.periods[slot.period]
                        val sub = slot.subjectId?.let { s.subjectMap[it] }
                        val tag = when (slot.tag) {
                            ChangeTag.SWAPPED -> "Swapped"; ChangeTag.REPLACED -> "Changed"; ChangeTag.EXTENDED -> "Extended"
                            ChangeTag.CANCELLED -> "Cancelled"; null -> null
                        }
                        Line(
                            sub?.name ?: "Free",
                            detail = listOfNotNull("${Fmt.timeA(p.start)} to ${Fmt.timeA(p.end)}", tag).joinToString(" · "),
                            leading = { Dot(subjectColor(s, slot.subjectId)) },
                            titleColor = if (slot.cancelled) g.secondary.c else null,
                            label = "${Fmt.timeA(p.start)}, ${sub?.name ?: "Free"}${tag?.let { ", $it" } ?: ""}. Change this period",
                            onClick = { change = slot.period },
                        )
                        if (i < plan.slots.lastIndex) Divider()
                    }
                }
            }
        }
        item {
            val sp = s.specials.firstOrNull { it.date == day }
            Group("This day") {
                Line(
                    when (sp?.type) {
                        SpecialType.HOLIDAY -> "Holiday"; SpecialType.EXAM -> "Exam day"
                        SpecialType.WORKING -> "Working day, ${Fmt.dowLong(sp.follows!!)} timetable"; null -> "Normal day"
                    },
                    "Mark as holiday, exam day, or a working day that follows another day",
                    onClick = { nav.go(Route.Specials(day)) },
                )
            }
        }
        item {
            Group("Changes", footer = if (active.isEmpty()) "No changes. Tap any period above to make one." else null) {
                active.forEachIndexed { i, c ->
                    Line(describe(c, s), trailing = {
                        Button("Remove", kind = ButtonKind.PLAIN, label = "Remove change: ${describe(c, s)}") {
                            repo.update("Change removed", reconcile = true) { it.copy(changes = it.changes.filterNot { x -> x.id == c.id }) }
                        }
                    })
                    if (i < active.lastIndex) Divider()
                }
            }
        }
        item {
            Group("Timetable") {
                Line("Edit base timetable", "Subjects, periods and the weekly grid", onClick = { nav.go(Route.Editor) })
                Divider()
                Line("Import from PDF or photo", onClick = { nav.go(Route.Import) })
                Divider()
                Line("Special days", "${s.specials.size} set", onClick = { nav.go(Route.Specials()) })
            }
        }
    }
    change?.let { p -> ChangeSheet(s, repo, day, p) { change = null } }
}

@Composable
fun DayStrip(monday: LocalDate, selected: LocalDate, today: LocalDate, onPick: (LocalDate) -> Unit) {
    val g = LocalGlass.current
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (i in 0 until 7) {
            val d = monday.plusDays(i.toLong())
            val on = d == selected
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) g.accent.c else g.card.c)
                    .selectable(on, role = Role.Tab) { onPick(d) }
                    .semantics { contentDescription = Fmt.dayLong(d) + if (d == today) ", today" else "" }
                    .heightIn(min = 56.dp).padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val fg = if (on) g.onAccent.c else g.text.c
                T(Fmt.dow(d.dayOfWeek).take(3), Type.caption, if (on) g.onAccent.c else g.secondary.c, align = TextAlign.Center)
                T(d.dayOfMonth.toString(), if (d == today) Type.bodyStrong else Type.body, if (d == today && !on) g.accentText.c else fg, align = TextAlign.Center)
            }
        }
    }
}

private enum class Kind(val words: String) { SWAP("Swap"), REPLACE("Other subject"), EXTEND("Extend"), CANCEL("Cancel") }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChangeSheet(s: AppState, repo: Repo, date: LocalDate, period: Int, onClose: () -> Unit) {
    val g = LocalGlass.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var kind by remember { mutableStateOf(Kind.SWAP) }
    var otherDate by remember { mutableStateOf(date) }
    var otherPeriod by remember { mutableIntStateOf(if (period + 1 < s.week.periods.size) period + 1 else 0) }
    var subject by remember { mutableStateOf(s.subjects.first().id) }
    var extra by remember { mutableIntStateOf(1) }
    var scopeKind by remember { mutableIntStateOf(0) }
    var until by remember { mutableStateOf(date.plusWeeks(4)) }
    var picking by remember { mutableStateOf(false) }
    val tt = s.timetable
    val name = (tt.plan(date) as? DayPlan.Classes)?.slots?.getOrNull(period)?.subjectId?.let { s.subjectMap[it]?.name } ?: "Free"
    val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    ModalBottomSheet(onClose, sheetState = sheet, containerColor = g.bg.c) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            T("Change $name", Type.title)
            Secondary("${Fmt.dayLong(date)}, ${Fmt.timeA(s.week.periods[period].start)}")
            Space(12.dp)
            Segmented(Kind.entries.map { it to it.words }, kind) { kind = it }
            Space(12.dp)
            when (kind) {
                Kind.SWAP -> {
                    Secondary("Swap with which day?")
                    Space(6.dp)
                    DayStrip(monday, otherDate, LocalDate.now()) { otherDate = it }
                    Space(10.dp)
                    Secondary("And which period?")
                    Group {
                        val row = tt.baseRow(otherDate)
                        if (row == null) Line("No classes that day")
                        else s.week.periods.forEachIndexed { i, p ->
                            if (otherDate == date && i == period) return@forEachIndexed
                            val nm = row[i]?.let { s.subjectMap[it]?.name } ?: "Free"
                            Choice(otherPeriod == i, "${Fmt.timeA(p.start)}  $nm") { otherPeriod = i }
                        }
                    }
                }
                Kind.REPLACE -> {
                    Secondary("Which subject is taught instead?")
                    Group {
                        s.subjects.forEach { sub -> Choice(subject == sub.id, sub.name) { subject = sub.id } }
                    }
                }
                Kind.EXTEND -> {
                    Secondary("Runs on into the next")
                    Space(6.dp)
                    Segmented(listOf(1 to "1 period", 2 to "2 periods"), extra) { extra = it }
                }
                Kind.CANCEL -> Secondary("The class won't count for or against you.")
            }
            Space(16.dp)
            Secondary("How long?")
            Space(6.dp)
            Segmented(listOf(0 to "Just this once", 1 to "Every week", 2 to "Until a date"), scopeKind) { scopeKind = it }
            if (scopeKind == 2) {
                Space(6.dp)
                Group { Line("Last week it applies", value = Fmt.dayShort(until), onClick = { picking = true }) }
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Button("Save change", Modifier.fillMaxWidth()) {
                val scope = when (scopeKind) { 0 -> Scope.Once; 1 -> Scope.FromNow; else -> Scope.Until(until) }
                repo.update("Timetable changed", reconcile = true) { st ->
                    val (id, st1) = st.newId()
                    val c = when (kind) {
                        Kind.SWAP -> Change.Swap(id, date, period, otherDate, otherPeriod, scope)
                        Kind.REPLACE -> Change.Replace(id, date, period, subject, scope)
                        Kind.EXTEND -> Change.Extend(id, date, period, extra, scope)
                        Kind.CANCEL -> Change.Cancel(id, date, period, scope)
                    }
                    st1.copy(changes = st1.changes + c)
                }
                onClose()
            }
            Space(8.dp)
        }
        }
    }
    if (picking) DateDialog(until, { picking = false }) { until = it; picking = false }
}

@Composable
fun Choice(on: Boolean, text: String, onClick: () -> Unit) {
    val g = LocalGlass.current
    Row(
        Modifier.fillMaxWidth().selectable(on, role = Role.RadioButton, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        T(text, Type.body, modifier = Modifier.weight(1f))
        if (on) T("Selected", Type.captionStrong, g.accentText.c)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateDialog(initial: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val g = LocalGlass.current
    val st = rememberDatePickerState(initial.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton({ st.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) } ?: onDismiss() }) {
                T("Done", Type.bodyStrong, g.accentText.c)
            }
        },
        dismissButton = { TextButton(onDismiss) { T("Cancel", Type.body, g.accentText.c) } },
    ) { DatePicker(st) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpecialsScreen(s: AppState, repo: Repo, nav: Nav, start: LocalDate? = null) {
    val g = LocalGlass.current
    var date by remember { mutableStateOf(start ?: LocalDate.now()) }
    var type by remember { mutableStateOf(SpecialType.HOLIDAY) }
    var follows by remember { mutableStateOf(DayOfWeek.MONDAY) }
    var label by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = ScreenPadding) {
        item {
            GlyphTap("‹", "Back") { nav.back() }
            LargeTitle("Special days")
        }
        item {
            Group("Add", footer = "A working Saturday or Sunday can follow any weekday's timetable.") {
                Line("Date", value = Fmt.dayShort(date), onClick = { picking = true })
                Divider()
                Box(Modifier.padding(12.dp)) {
                    Segmented(listOf(SpecialType.HOLIDAY to "Holiday", SpecialType.EXAM to "Exam", SpecialType.WORKING to "Working day"), type) { type = it }
                }
                if (type == SpecialType.WORKING) {
                    Divider()
                    Box(Modifier.padding(12.dp)) {
                        Segmented(listOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY).map { it to Fmt.dow(it) }, follows) { follows = it }
                    }
                }
                Divider()
                Box(Modifier.padding(12.dp)) { TextInput(label, "Name, for example Pongal (optional)") { label = it } }
                Box(Modifier.padding(12.dp)) {
                    Button("Save special day", Modifier.fillMaxWidth()) {
                        val sp = SpecialDay(date, type, if (type == SpecialType.WORKING) follows else null, label.trim())
                        repo.update("Special day saved", reconcile = true) { it.copy(specials = it.specials.filterNot { x -> x.date == date } + sp) }
                        label = ""
                    }
                }
            }
        }
        item {
            val list = s.specials.sortedBy { it.date }
            Group("Saved", footer = if (list.isEmpty()) "None yet." else null) {
                list.forEachIndexed { i, sp ->
                    val what = when (sp.type) {
                        SpecialType.HOLIDAY -> "Holiday"; SpecialType.EXAM -> "Exam day"
                        SpecialType.WORKING -> "Working day, ${Fmt.dowLong(sp.follows!!)} timetable"
                    }
                    Line(Fmt.dayLong(sp.date), listOf(what, sp.label).filter { it.isNotBlank() }.joinToString(" · "), trailing = {
                        Button("Remove", kind = ButtonKind.PLAIN, label = "Remove special day ${Fmt.dayLong(sp.date)}") {
                            repo.update("Special day removed", reconcile = true) { it.copy(specials = it.specials.filterNot { x -> x.date == sp.date }) }
                        }
                    })
                    if (i < list.lastIndex) Divider()
                }
            }
        }
    }
    if (picking) DateDialog(date, { picking = false }) { date = it; picking = false }
}

