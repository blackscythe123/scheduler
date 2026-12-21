package app.planner.ui

import app.planner.ui.kit.AppBar
import app.planner.ui.kit.Glyph
import app.planner.ui.kit.GlyphButton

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.planner.core.AppState
import app.planner.core.Category
import app.planner.core.Item
import app.planner.core.ItemKind
import app.planner.core.Words
import app.planner.data.Repo
import app.planner.ui.kit.Button
import app.planner.ui.kit.ButtonKind
import app.planner.ui.kit.Divider
import app.planner.ui.kit.GlyphTap
import app.planner.ui.kit.Group
import app.planner.ui.kit.LargeTitle
import app.planner.ui.kit.Line
import app.planner.ui.kit.ScreenPadding
import app.planner.ui.kit.Secondary
import app.planner.ui.kit.Segmented
import app.planner.ui.kit.Space
import app.planner.ui.kit.T
import app.planner.ui.kit.ToggleLine
import app.planner.ui.kit.tap
import app.planner.ui.theme.LocalGlass
import app.planner.ui.theme.Type
import app.planner.ui.theme.c
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

enum class PlanTab { TASKS, EVENTS, THOUGHTS }

fun whenText(i: Item): String = buildList {
    if (i.repeats) add(if (i.repeat.size == 7) "Every day" else i.repeat.sorted().joinToString(", ") { Fmt.dow(it) })
    else i.date?.let { add(Fmt.relative(it)) }
    i.time?.let { t -> add(Fmt.timeA(t) + (i.end?.let { " to ${Fmt.timeA(it)}" } ?: "")) }
    if (i.category != Category.GENERAL) add(Words.category(i.category))
}.joinToString(" · ")

@Composable
fun PlanScreen(s: AppState, repo: Repo, nav: Nav, start: PlanTab) {
    val g = LocalGlass.current
    var tab by rememberSaveable { mutableStateOf(if (start == PlanTab.THOUGHTS) PlanTab.THOUGHTS else PlanTab.TASKS) }
    var editing by remember { mutableStateOf<Item?>(null) }
    var adding by remember { mutableStateOf(false) }
    var quick by remember { mutableStateOf("") }
    val today = LocalDate.now()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            AppBar("Plan", Glyph.MENU, "Menu", { nav.drawer = true }, right = { GlyphButton(Glyph.PLUS, if (tab == PlanTab.THOUGHTS) "Add a note" else "Add a to-do", filled = true) { adding = true } })
            Segmented(listOf(PlanTab.TASKS to "To-do", PlanTab.THOUGHTS to "Notes"), tab) { tab = it; quick = "" }
            Space(4.dp)
        }
        if (tab == PlanTab.THOUGHTS) {
            val thoughts = s.items.filter { it.kind == ItemKind.THOUGHT }.sortedByDescending { it.id }
            item { QuickAdd(quick, "Write a note", single = false) { quick = it } }
            item {
                if (quick.isNotBlank()) Button("Save note", Modifier.fillMaxWidth()) {
                    val t = quick.trim(); quick = ""
                    repo.update("Note saved") { st -> val (id, st1) = st.newId(); st1.copy(items = st1.items + Item(id, ItemKind.THOUGHT, t.lineSequence().first().take(80), note = t)) }
                }
            }
            if (thoughts.isEmpty()) item { Secondary("Notes to yourself. Nothing here yet.") }
            items(thoughts, key = { it.id }) { th ->
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(g.card.c)
                        .tap("Note: ${th.title}. Edit") { editing = th }.padding(14.dp),
                ) { T(th.note.ifBlank { th.title }, Type.body) }
            }
        } else {
            val todos = s.items.filter { it.kind != ItemKind.THOUGHT && it.routineId == null }
            val repeating = todos.filter { it.repeats }
            val dated = todos.filter { !it.repeats && it.date != null && !it.doneFor(today) }
            val todayList = dated.filter { !it.date!!.isAfter(today) }.sortedWith(compareBy({ it.date }, { it.time }))
            val upcoming = dated.filter { it.date!!.isAfter(today) }.sortedWith(compareBy({ it.date }, { it.time }))
            val anyDay = todos.filter { !it.repeats && it.date == null && !it.doneFor(today) }
            val done = todos.filter { !it.repeats && it.doneFor(today) }
            item { QuickAdd(quick, "Add a to-do") { quick = it } }
            item {
                if (quick.isNotBlank()) Button("Add to-do", Modifier.fillMaxWidth()) {
                    val t = quick.trim(); quick = ""
                    repo.update("To-do added") { st -> val (id, st1) = st.newId(); st1.copy(items = st1.items + Item(id, ItemKind.TASK, t)) }
                }
            }
            if (todos.isEmpty()) item { Secondary("Nothing to do yet. A to-do with a time also shows on Today, and Planner warns you if it clashes with a class.") }
            for ((name, list) in listOf("Today" to todayList, "Upcoming" to upcoming, "Any day" to anyDay, "Repeating" to repeating, "Done" to done)) {
                if (list.isEmpty()) continue
                item { Space(4.dp); Secondary(name.uppercase(), Modifier.padding(start = 4.dp)) }
                items(list, key = { it.id }) { TaskRow(it, today, repo) { editing = it } }
            }
        }
    }
    if (adding) ItemSheet(s, repo, null, kind = if (tab == PlanTab.THOUGHTS) ItemKind.THOUGHT else ItemKind.TASK) { adding = false }
    editing?.let { ItemSheet(s, repo, it) { editing = null } }
}

@Composable
private fun QuickAdd(text: String, hint: String, single: Boolean = true, onChange: (String) -> Unit) =
    TextInput(text, hint, singleLine = single, onChange = onChange)

@Composable
private fun TaskRow(t: Item, today: LocalDate, repo: Repo, onEdit: () -> Unit) {
    val g = LocalGlass.current
    val done = t.doneFor(today)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(g.card.c),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).heightIn(min = 56.dp).toggleable(done, role = Role.Checkbox) {
                repo.update(if (done) "Task not done" else "Task done") { st -> st.copy(items = st.items.map { if (it.id == t.id) it.toggled(today) else it }) }
            }.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(24.dp).clip(CircleShape).background(if (done) g.okText.c else g.fill.c))
            Spacer(Modifier.width(12.dp))
            Column {
                T(t.title, Type.body, if (done) g.secondary.c else g.text.c)
                val w = whenText(t)
                Secondary(listOfNotNull(if (done) "Done" else null, w.ifBlank { null }).joinToString(" · ").ifBlank { "No date" })
            }
        }
        Box(Modifier.tap("Edit ${t.title}", onClick = onEdit), contentAlignment = Alignment.Center) { T("›", Type.title, g.hint.c) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemSheet(s: AppState, repo: Repo, item: Item?, kind: ItemKind = ItemKind.TASK, defaultDate: LocalDate? = null, routineId: Long? = item?.routineId, onClose: () -> Unit) {
    val g = LocalGlass.current
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var k by remember { mutableStateOf(item?.kind ?: kind) }
    var title by remember { mutableStateOf(item?.title ?: "") }
    var note by remember { mutableStateOf(item?.note ?: "") }
    var cat by remember { mutableStateOf(item?.category ?: Category.GENERAL) }
    var date by remember { mutableStateOf(item?.date ?: if (item == null && kind != ItemKind.THOUGHT) defaultDate else null) }
    var time by remember { mutableStateOf(item?.time) }
    var end by remember { mutableStateOf(item?.end) }
    var repeat by remember { mutableStateOf(item?.repeat ?: emptySet()) }
    var remind by remember { mutableStateOf(item?.remind ?: true) }
    var pick by remember { mutableStateOf<String?>(null) }
    ModalBottomSheet(onClose, sheetState = sheet, containerColor = g.bg.c) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            T(if (item == null) (if (routineId != null) "New time" else "What's on?") else "Edit", Type.title)
            Space(10.dp)
            if (routineId == null) {
                // Events made before v0.4 keep their kind; new plans are to-dos, with or without a time.
                val todo = if (k == ItemKind.THOUGHT) ItemKind.TASK else k
                Segmented(listOf(todo to "To-do", ItemKind.THOUGHT to "Note"), k) { k = it }
                Space(10.dp)
            }
            TextInput(title, "Title") { title = it }
            Space(8.dp)
            TextInput(note, "Note (optional)", singleLine = false) { note = it }
            if (k == ItemKind.EVENT) {
                Space(10.dp)
                Segmented(listOf(Category.GYM, Category.SLEEP, Category.MEETING, Category.STUDY, Category.GENERAL).map { it to Words.category(it) }, cat) { cat = it }
            }
            if (k != ItemKind.THOUGHT) {
                Group {
                    Line("Date", value = if (repeat.isNotEmpty()) "Repeats" else date?.let { Fmt.dayShort(it) } ?: "None", onClick = { pick = "date" })
                    Divider()
                    Line("Time", value = time?.let { Fmt.timeA(it) } ?: "None", onClick = { pick = "time" })
                    run {
                        Divider()
                        Line("Ends", value = end?.let { Fmt.timeA(it) } ?: "None", onClick = { pick = "end" })
                    }
                    Divider()
                    ToggleLine("Remind me", if (k == ItemKind.EVENT) "Uses your class reminder time" else "At the time set", remind) { remind = it }
                }
                Secondary("Repeat on")
                Space(6.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (d in DayOfWeek.entries) {
                        val on = d in repeat
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (on) g.accent.c else g.card.c)
                                .toggleable(on, role = Role.Checkbox) { repeat = if (on) repeat - d else repeat + d }
                                .heightIn(min = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) { T(Fmt.dow(d).take(2), Type.captionStrong, if (on) g.onAccent.c else g.text.c) }
                    }
                }
                val on = date ?: if (repeat.isNotEmpty()) null else LocalDate.now()
                val t0 = time
                if (t0 != null && on != null && routineId == null) {
                    val hits = app.planner.core.Clashes.with(s, on, t0, end)
                    if (hits.isNotEmpty()) {
                        Space(8.dp)
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(g.fill.c).padding(12.dp)) {
                            T("Clashes with " + hits.joinToString(", ") { "${it.title} ${Fmt.time(it.start!!)} to ${Fmt.time(it.end!!)}" }, Type.body, g.warnText.c)
                            Secondary("Saving keeps both. If you miss the class, mark it Absent as usual.")
                            Button("Pick another time", Modifier.fillMaxWidth(), ButtonKind.PLAIN) { pick = "time" }
                        }
                    }
                }
                if (date != null || time != null || end != null) {
                    Space(6.dp)
                    Button("Clear date and time", Modifier.fillMaxWidth(), ButtonKind.PLAIN) { date = null; time = null; end = null }
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Button(if (item == null) "Add" else "Save", Modifier.fillMaxWidth(), enabled = title.isNotBlank()) {
                repo.update(if (item == null) "Added" else "Saved") { st ->
                    val (id, st1) = if (item == null) st.newId() else item.id to st
                    val it2 = Item(
                        id, k, title.trim(), note.trim(), if (k == ItemKind.EVENT) cat else Category.GENERAL,
                        if (k == ItemKind.THOUGHT) null else date, if (k == ItemKind.THOUGHT) null else time,
                        if (k == ItemKind.THOUGHT) null else end, if (k == ItemKind.THOUGHT) emptySet() else repeat, remind,
                        item?.doneOn ?: emptySet(), item?.pinned ?: false, routineId,
                    )
                    st1.copy(items = if (item == null) st1.items + it2 else st1.items.map { if (it.id == id) it2 else it })
                }
                onClose()
            }
            if (item != null) {
                Space(8.dp)
                Button("Delete", Modifier.fillMaxWidth(), ButtonKind.DANGER) {
                    repo.update("Deleted ${item.title}") { st -> st.copy(items = st.items.filterNot { it.id == item.id }) }
                    onClose()
                }
            }
            Space(8.dp)
        }
        }
    }
    when (pick) {
        "date" -> DateDialog(date ?: LocalDate.now(), { pick = null }) { date = it; pick = null }
        "time" -> TimeDialog(time ?: LocalTime.of(18, 0), { pick = null }) { time = it; pick = null }
        "end" -> TimeDialog(end ?: (time ?: LocalTime.of(18, 0)).plusHours(1), { pick = null }) { end = it; pick = null }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(initial: LocalTime, onDismiss: () -> Unit, onPick: (LocalTime) -> Unit) {
    val g = LocalGlass.current
    val st = rememberTimePickerState(initial.hour, initial.minute, is24Hour = false)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton({ onPick(LocalTime.of(st.hour, st.minute)) }) { T("Done", Type.bodyStrong, g.accentText.c) } },
        dismissButton = { TextButton(onDismiss) { T("Cancel", Type.body, g.accentText.c) } },
        text = { TimePicker(st) },
        containerColor = g.card.c,
    )
}
