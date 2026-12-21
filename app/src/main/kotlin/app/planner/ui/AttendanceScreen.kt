package app.planner.ui

import app.planner.ui.kit.AppBar
import app.planner.ui.kit.Glyph
import app.planner.ui.kit.GlyphButton
import app.planner.ui.kit.Segmented
import app.planner.ui.kit.Stepper
import androidx.compose.foundation.layout.navigationBarsPadding
import java.time.LocalDate

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.planner.core.AppState
import app.planner.core.AttendanceRule
import app.planner.core.Baseline
import app.planner.core.Copy
import app.planner.core.Mark
import app.planner.core.Session
import app.planner.core.Status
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
import app.planner.ui.kit.Pill
import app.planner.ui.kit.Ring
import app.planner.ui.kit.ScreenPadding
import app.planner.ui.kit.Secondary
import app.planner.ui.kit.Space
import app.planner.ui.kit.Stepper
import app.planner.ui.kit.T
import app.planner.ui.kit.ToggleLine
import app.planner.ui.kit.toneFill
import app.planner.ui.kit.toneText
import app.planner.ui.theme.LocalGlass
import app.planner.ui.theme.Type
import app.planner.ui.theme.c

fun pct(st: Status) = st.percent?.let { "${Math.floor(it).toInt()}%" } ?: "No classes"

@Composable
fun AttendanceScreen(s: AppState, repo: Repo, nav: Nav) {
    val g = LocalGlass.current
    val book = s.book
    val tot = book.totalStatus()
    val count = book.total()
    val target = s.prefs.attendance.target
    var menu by remember { mutableStateOf(false) }
    var rules by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Box {
                AppBar(
                    "${s.semesterName} \u25BE", Glyph.MENU, "Menu", { nav.drawer = true },
                    titleLabel = "${s.semesterName}. Change semester", onTitle = { menu = true },
                    right = { GlyphButton(Glyph.MORE, "College rule: target, labs") { rules = true } },
                )
                SemesterMenu(s, repo, nav, menu) { menu = false }
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(g.card.c).padding(16.dp)
                    .semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Ring((tot.percent ?: 0.0).toFloat() / 100f, toneFill(tot.tone), 96.dp, 10.dp) { if (tot.percent != null) T(pct(tot), Type.title) }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    T(if (tot.percent == null) "No classes counted yet" else Copy.status(tot, target), Type.bodyStrong, toneText(tot.tone))
                    Secondary("${count.attended} of ${count.held} classes · need $target%")
                }
            }
        }
        val unmarked = s.sessions.count { it.mark == null }
        if (unmarked > 0) item {
            Group { Line("$unmarked to mark", "Not counted until you mark them", onClick = { nav.go(Route.CatchUp) }) }
        }
        item {
            Group("Subjects") {
                val counted = s.subjects.filter { it.counted }
                counted.forEachIndexed { i, sub ->
                    val st = book.status(sub.id)
                    Line(
                        sub.name,
                        leading = { Dot(subjectColor(s, sub.id)) },
                        label = "${sub.name}, ${pct(st)}, ${Copy.status(st, target)}",
                        onClick = { nav.go(Route.Subject(sub.id)) },
                        trailing = { Pill(pct(st), toneText(st.tone)) },
                    )
                    if (i < counted.lastIndex) Divider()
                }
            }
        }
    }
    if (rules) RulesSheet(s, repo) { rules = false }
}

/** The title menu: this semester, past ones with their final %, start new, end this one, rename. */
@Composable
private fun SemesterMenu(s: AppState, repo: Repo, nav: Nav, open: Boolean, onClose: () -> Unit) {
    val g = LocalGlass.current
    var dialog by remember { mutableStateOf<String?>(null) }
    androidx.compose.material3.DropdownMenu(open, onClose, containerColor = g.card.c) {
        androidx.compose.material3.DropdownMenuItem({ T("${s.semesterName} (now)", Type.bodyStrong) }, onClose)
        s.semesters.withIndex().reversed().forEach { (i, r) ->
            androidx.compose.material3.DropdownMenuItem(
                { T("${r.name} · ${r.percent?.let { "${Math.floor(it).toInt()}%" } ?: "No classes"}", Type.body) },
                { onClose(); nav.go(Route.PastSemester(i)) },
            )
        }
        androidx.compose.material3.DropdownMenuItem(
            { T("Change start date (" + (s.prefs.trackFrom?.let { Fmt.dayShort(it) } ?: "not set") + ")", Type.body, g.accentText.c) },
            { onClose(); dialog = "start" },
        )
        androidx.compose.material3.DropdownMenuItem({ T("Start new semester", Type.body, g.accentText.c) }, { onClose(); dialog = "new" })
        androidx.compose.material3.DropdownMenuItem({ T("End ${s.semesterName}", Type.body, g.badText.c) }, { onClose(); dialog = "end" })
        androidx.compose.material3.DropdownMenuItem({ T("Rename", Type.body, g.accentText.c) }, { onClose(); dialog = "rename" })
    }
    when (dialog) {
        "new" -> NewSemesterDialog(s, repo) { dialog = null }
        "end" -> DateDialog(s.prefs.semesterEnd ?: LocalDate.now(), { dialog = null }) { d ->
            repo.update("${s.semesterName} ends ${Fmt.dayShort(d)}") { app.planner.core.Semesters.end(it, d) }; dialog = null
        }
        // Moving the start earlier adds the missed days as unmarked classes; marks already made stay.
        "start" -> DateDialog(s.prefs.trackFrom ?: LocalDate.now(), { dialog = null }) { picked ->
            val d = minOf(picked, LocalDate.now())
            repo.update("${s.semesterName} starts ${Fmt.dayShort(d)}", reconcile = true) { it.copy(prefs = it.prefs.copy(trackFrom = d)) }
            dialog = null
        }
        "rename" -> NameDialog("Semester name", s.semesterName, { dialog = null }) { n -> repo.update("Renamed") { it.copy(semesterName = n) }; dialog = null }
    }
}

@Composable
private fun NewSemesterDialog(s: AppState, repo: Repo, onClose: () -> Unit) {
    val g = LocalGlass.current
    var name by remember { mutableStateOf(app.planner.core.Semesters.nextName(s.semesterName)) }
    var from by remember { mutableStateOf(LocalDate.now()) }
    var picking by remember { mutableStateOf(false) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onClose,
        title = { T("Start a new semester", Type.title) },
        text = {
            Column {
                T("${s.semesterName} is filed under past semesters with its numbers. Marks start fresh from the day you pick. Your class timetable stays, so you can edit or replace it.", Type.body)
                Space(10.dp)
                TextInput(name, "Name") { name = it }
                Space(6.dp)
                Group { Line("Classes start", value = Fmt.dayShort(from), onClick = { picking = true }) }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton({
                repo.update("Started ${name.trim()}") { app.planner.core.Semesters.startNew(it, name, from, java.time.LocalDateTime.now()) }
                onClose()
            }, enabled = name.isNotBlank()) { T("Start", Type.bodyStrong, g.accentText.c) }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClose) { T("Cancel", Type.body, g.accentText.c) } },
        containerColor = g.card.c,
    )
    if (picking) DateDialog(from, { picking = false }) { from = it; picking = false }
}

@Composable
fun NameDialog(title: String, initial: String, onClose: () -> Unit, onSave: (String) -> Unit) {
    val g = LocalGlass.current
    var name by remember { mutableStateOf(initial) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onClose,
        title = { T(title, Type.title) },
        text = { TextInput(name, "Name") { name = it } },
        confirmButton = { androidx.compose.material3.TextButton({ onSave(name.trim()) }, enabled = name.isNotBlank()) { T("Save", Type.bodyStrong, g.accentText.c) } },
        dismissButton = { androidx.compose.material3.TextButton(onClose) { T("Cancel", Type.body, g.accentText.c) } },
        containerColor = g.card.c,
    )
}

/** Your college's rule: target, where it applies, lab weight, with a live preview of your numbers. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun RulesSheet(s: AppState, repo: Repo, onClose: () -> Unit) {
    val g = LocalGlass.current
    var a by remember { mutableStateOf(s.prefs.attendance) }
    val preview = s.copy(prefs = s.prefs.copy(attendance = a)).book.totalStatus()
    androidx.compose.material3.ModalBottomSheet(onClose, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = g.bg.c) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp)) {
            T("Your college's rule", Type.title)
            Group { Line("Minimum", trailing = { Stepper(a.target, 50..95, "minimum", step = 5, format = { "$it%" }) { v -> a = a.copy(target = v) } }) }
            Secondary("Needed in")
            Space(6.dp)
            Segmented(listOf(AttendanceRule.EACH_SUBJECT to "Every subject", AttendanceRule.TOTAL to "Overall only", AttendanceRule.BOTH to "Both"), a.rule) { a = a.copy(rule = it) }
            Space(12.dp)
            Secondary("A 3-period lab counts as")
            Space(6.dp)
            Segmented(listOf(1 to "1 class", 2 to "2 classes", 3 to "3 classes"), a.labUnits) { a = a.copy(labUnits = it) }
            Space(12.dp)
            T(
                "Then: " + (if (preview.percent == null) "no classes counted yet" else "${pct(preview)}, ${Copy.status(preview, a.target).replaceFirstChar { it.lowercase() }}"),
                Type.bodyStrong, toneText(preview.tone),
            )
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button("Close", Modifier.weight(1f), ButtonKind.TINTED) { onClose() }
                Button("Save", Modifier.weight(2f)) { repo.update("Rule saved") { it.copy(prefs = it.prefs.copy(attendance = a)) }; onClose() }
            }
        }
    }
}

/** A finished semester: read only. */
@Composable
fun PastSemesterScreen(index: Int, s: AppState, nav: Nav) {
    val g = LocalGlass.current
    val r = s.semesters.getOrNull(index) ?: run { nav.back(); return }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { AppBar(r.name, Glyph.BACK, "Back", { nav.back() }) }
        item {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(g.fill.c).padding(12.dp)) {
                Secondary("Past semester, read only. ${r.from?.let { Fmt.dayShort(it) + " to " } ?: "Until "}${Fmt.dayShort(r.to)}. Target was ${r.target}%.")
            }
        }
        item {
            Group {
                Line("Overall", value = r.percent?.let { "${Math.floor(it).toInt()}%" } ?: "No classes", detail = "${r.attended} of ${r.held} classes")
            }
        }
        item {
            Group("Subjects") {
                r.subjects.forEachIndexed { i, x ->
                    Line(x.name, detail = "${x.attended} of ${x.held}", value = x.percent?.let { "${Math.floor(it).toInt()}%" } ?: "No classes")
                    if (i < r.subjects.lastIndex) Divider()
                }
            }
        }
        if (s.semesters.size > 1) item {
            Group("Other semesters") {
                s.semesters.withIndex().filter { it.index != index }.reversed().forEach { (i, x) ->
                    Line(x.name, value = x.percent?.let { "${Math.floor(it).toInt()}%" } ?: "No classes", onClick = { nav.go(Route.PastSemester(i)) })
                }
            }
        }
    }
}

@Composable
fun SubjectScreen(id: String, s: AppState, repo: Repo, nav: Nav) {
    val g = LocalGlass.current
    val sub = s.subjects.firstOrNull { it.id == id }
    if (sub == null) { nav.back(); return }
    val book = s.book
    val st = book.status(id)
    val c = book.count(id)
    val target = s.prefs.attendance.target
    var baseline by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = ScreenPadding) {
        item {
            AppBar(sub.name, Glyph.BACK, "Back", { nav.back() })
            listOf(sub.code, sub.faculty, sub.room.orEmpty()).filter { it.isNotBlank() }.joinToString(" · ").takeIf { it.isNotBlank() }?.let {
                Secondary(it, Modifier.fillMaxWidth().padding(bottom = 8.dp))
            }
        }
        if (sub.counted) item {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(g.card.c).padding(16.dp).semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Ring((st.percent ?: 0.0).toFloat() / 100f, toneFill(st.tone), 84.dp) { if (st.percent != null) T(pct(st), Type.bodyStrong) }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    T("Present ${c.attended}", Type.body)
                    T("Absent ${c.held - c.attended}", Type.body)
                    T("Total ${c.held}" + if (sub.isLab) " · ${Copy.labUnits(s.prefs.attendance.labUnits)}" else "", Type.body)
                }
            }
            Space(8.dp)
            T(Copy.status(st, target), Type.bodyStrong, toneText(st.tone), Modifier.padding(horizontal = 16.dp))
        }
        if (sub.counted) item {
            Space(12.dp)
            SubjectCalendarView(sub, s, repo)
            Space(6.dp)
            Secondary("Tap a past day to mark it. Future days are locked.", Modifier.padding(horizontal = 16.dp))
            Space(8.dp)
        }
        item {
            Group {
                ToggleLine("Count attendance", "Off for tutorial, library and similar periods", sub.counted) { on ->
                    repo.update(if (on) "Counting ${sub.name}" else "Not counting ${sub.name}", reconcile = true) { st0 ->
                        st0.copy(subjects = st0.subjects.map { if (it.id == id) it.copy(counted = on) else it })
                    }
                }
                Divider()
                ToggleLine("Lab", "A lab block is one record, worth your lab setting", sub.isLab) { on ->
                    repo.update("Updated ${sub.name}", reconcile = true) { st0 ->
                        st0.copy(subjects = st0.subjects.map { if (it.id == id) it.copy(isLab = on) else it })
                    }
                }
                if (sub.counted) {
                    Divider()
                    val b = s.baselines[id]
                    Line("Before tracking", "Classes from before you started using the app", b?.let { "${it.attended} of ${it.held}" } ?: "None", onClick = { baseline = true })
                }
            }
        }
    }
    if (baseline) BaselineDialog(sub.name, s.baselines[id], { baseline = false }) { b ->
        repo.update("Updated starting counts") { st0 ->
            st0.copy(baselines = if (b == null) st0.baselines - id else st0.baselines + (id to b))
        }
        baseline = false
    }
}

@Composable
fun BaselineDialog(name: String, b: Baseline?, onDismiss: () -> Unit, onSave: (Baseline?) -> Unit) {
    val g = LocalGlass.current
    var held by remember { mutableIntStateOf(b?.held ?: 0) }
    var att by remember { mutableIntStateOf(b?.attended ?: 0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { T("Before tracking", Type.title) },
        text = {
            Column {
                Secondary("$name: classes held and attended before you started using the app.")
                Space(12.dp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T("Held", modifier = Modifier.weight(1f)); Stepper(held, 0..300, "classes held") { held = it; if (att > it) att = it }
                }
                Space(8.dp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T("Attended", modifier = Modifier.weight(1f)); Stepper(att, 0..held, "classes attended") { att = it }
                }
            }
        },
        confirmButton = { TextButton({ onSave(if (held == 0) null else Baseline(att, held)) }) { T("Save", Type.bodyStrong, g.accentText.c) } },
        dismissButton = { TextButton(onDismiss) { T("Cancel", Type.body, g.accentText.c) } },
        containerColor = g.card.c,
    )
}
