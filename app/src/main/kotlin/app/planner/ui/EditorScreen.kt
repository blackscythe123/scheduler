package app.planner.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.planner.core.AppState
import app.planner.core.Period
import app.planner.core.Subject
import app.planner.core.WeekTemplate
import app.planner.data.Repo
import app.planner.ui.kit.Button
import app.planner.ui.kit.ButtonKind
import app.planner.ui.kit.Divider
import app.planner.ui.kit.Dot
import app.planner.ui.kit.GlyphTap
import app.planner.ui.kit.Group
import app.planner.ui.kit.LargeTitle
import app.planner.ui.kit.Line
import app.planner.ui.kit.Pill
import app.planner.ui.kit.ScreenPadding
import app.planner.ui.kit.Secondary
import app.planner.ui.kit.Segmented
import app.planner.ui.kit.Space
import app.planner.ui.kit.T
import app.planner.ui.kit.ToggleLine
import app.planner.ui.theme.LocalGlass
import app.planner.ui.theme.Type
import app.planner.ui.theme.c
import java.time.DayOfWeek

/** A timetable read from a PDF or photo, waiting to be checked in the editor. [unsure] cells are highlighted. */
object Drafts {
    var week: WeekTemplate? = null
    var subjects: List<Subject>? = null
    var unsure: Set<Pair<DayOfWeek, Int>> = emptySet()
    fun clear() { week = null; subjects = null; unsure = emptySet() }
}

@Composable
fun EditorScreen(s: AppState, repo: Repo, nav: Nav) {
    val g = LocalGlass.current
    val fromImport = Drafts.week != null
    var week by remember { mutableStateOf(Drafts.week ?: s.week) }
    var subjects by remember { mutableStateOf(Drafts.subjects ?: s.subjects) }
    var unsure by remember { mutableStateOf(Drafts.unsure) }
    var dayName by rememberSaveable { mutableStateOf(DayOfWeek.MONDAY.name) }
    val day = DayOfWeek.valueOf(dayName)
    var cell by remember { mutableStateOf<Int?>(null) }
    var editSub by remember { mutableStateOf<Subject?>(null) }
    var newSub by remember { mutableStateOf(false) }
    var periodEdit by remember { mutableStateOf<Pair<Int, Boolean>?>(null) }
    val dirty = week != s.week || subjects != s.subjects
    val days = DayOfWeek.entries.filter { it in week.days.keys || it <= DayOfWeek.FRIDAY } + DayOfWeek.SATURDAY
    val subMap = subjects.associateBy { it.id }

    fun leave() { Drafts.clear(); nav.back() }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = ScreenPadding) {
        item {
            GlyphTap("‹", "Back without saving") { leave() }
            LargeTitle(if (fromImport) "Check import" else "Timetable", if (fromImport) "${unsure.size} cells to check" else "Base week, before changes")
            if (fromImport) Secondary("Cells marked Check could not be read with confidence. Tap one to set it.")
            Space(8.dp)
            Segmented(days.distinct().map { it to Fmt.dow(it).take(3) }, day) { dayName = it.name }
        }
        item {
            val row = week.days[day]
            Group(Fmt.dowLong(day), footer = if (row == null) "No classes on this day. Saturdays and Sundays that work follow a weekday, set in Special days." else null) {
                if (row == null) Line("Add classes on ${Fmt.dowLong(day)}", onClick = {
                    week = week.copy(days = week.days + (day to List(week.periods.size) { null }))
                }) else row.forEachIndexed { i, sid ->
                    val sub = sid?.let { subMap[it] }
                    val check = (day to i) in unsure
                    Line(
                        sub?.name ?: "Free",
                        "${Fmt.timeA(week.periods[i].start)} to ${Fmt.timeA(week.periods[i].end)}",
                        leading = { Dot(if (sub?.counted == true) g.subjects[subjects.filter { it.counted }.indexOf(sub) % g.subjects.size].c else g.hint.c) },
                        label = "${Fmt.timeA(week.periods[i].start)}, ${sub?.name ?: "Free"}${if (check) ", needs checking" else ""}. Change",
                        onClick = { cell = i },
                        trailing = if (check) { { Pill("Check", g.warnText.c) } } else null,
                    )
                    if (i < row.lastIndex) Divider()
                }
            }
        }
        item {
            Group("Periods", footer = "A period right after a long break (like lunch) never joins the one before into a block.") {
                week.periods.forEachIndexed { i, p ->
                    Line("Period ${i + 1}", if (!p.joinsPrevious && i > 0) "After a break" else null, "${Fmt.timeA(p.start)} to ${Fmt.timeA(p.end)}", onClick = { periodEdit = i to true })
                    if (i < week.periods.lastIndex) Divider()
                }
            }
        }
        item {
            Group("Subjects") {
                subjects.forEachIndexed { i, sub ->
                    Line(sub.name, listOfNotNull(sub.code, if (!sub.counted) "not counted" else null, if (sub.isLab) "lab" else null).joinToString(" · "), onClick = { editSub = sub })
                    if (i < subjects.lastIndex) Divider()
                }
                Divider()
                Line("Add a subject", titleColor = g.accentText.c, onClick = { newSub = true })
            }
        }
        item {
            Space(8.dp)
            Button("Save timetable", Modifier.fillMaxWidth(), enabled = dirty || fromImport) {
                val w = week; val subs = subjects
                repo.update("Timetable saved", reconcile = true) { it.copy(week = w, subjects = subs) }
                Drafts.clear(); nav.back()
            }
            if (fromImport) {
                Space(8.dp)
                Button("Discard import", Modifier.fillMaxWidth(), ButtonKind.DANGER) { leave() }
            }
        }
    }

    cell?.let { i ->
        AlertDialog(
            onDismissRequest = { cell = null },
            title = { T("${Fmt.dowLong(day)}, ${Fmt.timeA(week.periods[i].start)}", Type.title) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    val cur = week.days[day]?.get(i)
                    (listOf<Subject?>(null) + subjects).forEach { sub ->
                        Choice(cur == sub?.id, sub?.name ?: "Free") {
                            week = week.copy(days = week.days + (day to week.days[day]!!.toMutableList().also { it[i] = sub?.id }))
                            unsure = unsure - (day to i)
                            cell = null
                        }
                    }
                }
            },
            confirmButton = { TextButton({ cell = null }) { T("Close", Type.body, g.accentText.c) } },
            containerColor = g.card.c,
        )
    }
    periodEdit?.let { (i, isStart) ->
        val p = week.periods[i]
        TimeDialog(if (isStart) p.start else p.end, { periodEdit = null }) { t ->
            val np: Period = if (isStart) p.copy(start = t, end = if (p.end <= t) t.plusMinutes(45) else p.end) else p.copy(end = if (t <= p.start) p.start.plusMinutes(45) else t)
            week = week.copy(periods = week.periods.toMutableList().also { it[i] = np })
            periodEdit = if (isStart) i to false else null
        }
    }
    if (newSub || editSub != null) SubjectDialog(editSub, { newSub = false; editSub = null }) { sub ->
        subjects = if (subjects.any { it.id == sub.id }) subjects.map { if (it.id == sub.id) sub else it } else subjects + sub
        newSub = false; editSub = null
    }
}

@Composable
fun SubjectDialog(sub: Subject?, onDismiss: () -> Unit, onSave: (Subject) -> Unit) {
    val g = LocalGlass.current
    var name by remember { mutableStateOf(sub?.name ?: "") }
    var short by remember { mutableStateOf(sub?.short ?: "") }
    var code by remember { mutableStateOf(sub?.code ?: "") }
    var faculty by remember { mutableStateOf(sub?.faculty ?: "") }
    var room by remember { mutableStateOf(sub?.room ?: "") }
    var counted by remember { mutableStateOf(sub?.counted ?: true) }
    var lab by remember { mutableStateOf(sub?.isLab ?: false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { T(if (sub == null) "New subject" else "Edit subject", Type.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                TextInput(name, "Name") { name = it }; Space(6.dp)
                TextInput(short, "Short name (for widgets)") { short = it }; Space(6.dp)
                TextInput(code, "Code, for example ICS1601") { code = it }; Space(6.dp)
                TextInput(faculty, "Faculty (optional)") { faculty = it }; Space(6.dp)
                TextInput(room, "Room (optional)") { room = it }
                ToggleLine("Count attendance", null, counted) { counted = it }
                ToggleLine("Lab", null, lab) { lab = it }
            }
        },
        confirmButton = {
            TextButton({
                if (name.isNotBlank()) onSave(
                    Subject(
                        sub?.id ?: (code.ifBlank { name }.filter { it.isLetterOrDigit() }.uppercase().take(12) + System.currentTimeMillis() % 1000),
                        code.trim().ifBlank { short.ifBlank { name }.take(8) }, name.trim(), short.trim().ifBlank { name.trim().take(16) },
                        faculty.trim(), room.trim().ifBlank { null }, counted, lab,
                    ),
                )
            }) { T("Save", Type.bodyStrong, g.accentText.c) }
        },
        dismissButton = { TextButton(onDismiss) { T("Cancel", Type.body, g.accentText.c) } },
        containerColor = g.card.c,
    )
}

