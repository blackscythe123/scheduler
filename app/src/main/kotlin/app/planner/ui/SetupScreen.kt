package app.planner.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.planner.core.AttendanceRule
import app.planner.core.Baseline
import app.planner.core.Copy
import app.planner.core.LabBatch
import app.planner.core.StartPicks
import app.planner.data.Repo
import app.planner.ui.kit.Button
import app.planner.ui.kit.ButtonKind
import app.planner.ui.kit.Divider
import app.planner.ui.kit.Group
import app.planner.ui.kit.Line
import app.planner.ui.kit.Secondary
import app.planner.ui.kit.Segmented
import app.planner.ui.kit.Space
import app.planner.ui.kit.Stepper
import app.planner.ui.kit.T
import app.planner.ui.kit.ToggleLine
import app.planner.ui.theme.LocalGlass
import app.planner.ui.theme.Type
import app.planner.ui.theme.c
import app.planner.widget.Widget
import java.time.LocalDate

private const val STEPS = 5

/**
 * The walkthrough: when classes started, the timetable, the college rule and earlier classes,
 * the phone permissions (each with Android's own pop-up), then one promise.
 * [again] runs it from the menu: it starts from the current settings and keeps every mark.
 */
@Composable
fun SetupScreen(repo: Repo, again: Boolean = false, onDone: () -> Unit = {}) {
    val s by repo.state.collectAsState()
    val g = LocalGlass.current
    val ctx = LocalContext.current
    val today = LocalDate.now()
    var step by rememberSaveable { mutableIntStateOf(0) }
    var startText by rememberSaveable { mutableStateOf((s.prefs.trackFrom ?: StartPicks.options(today).last().second).toString()) }
    val start = LocalDate.parse(startText)
    var name by rememberSaveable { mutableStateOf(s.semesterName) }
    var target by rememberSaveable { mutableIntStateOf(s.prefs.attendance.target) }
    var rule by rememberSaveable { mutableStateOf(s.prefs.attendance.rule) }
    var lab by rememberSaveable { mutableIntStateOf(s.prefs.attendance.labUnits) }
    var batch by rememberSaveable { mutableStateOf(s.prefs.labBatch) }
    var hadClasses by rememberSaveable { mutableStateOf(s.baselines.isNotEmpty()) }
    val held = remember { mutableStateMapOf<String, Int>().apply { s.baselines.forEach { (k, b) -> put(k, b.held) } } }
    val att = remember { mutableStateMapOf<String, Int>().apply { s.baselines.forEach { (k, b) -> put(k, b.attended) } } }
    var picking by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    fun finish() {
        repo.update(if (again) "Walkthrough saved" else null, reconcile = true) { before ->
            val st = batch?.let { LabBatch.set(before, it) } ?: before
            st.copy(
                semesterName = name.trim().ifBlank { st.semesterName },
                prefs = st.prefs.copy(setupDone = true, trackFrom = start, attendance = st.prefs.attendance.copy(target = target, rule = rule, labUnits = lab)),
                baselines = if (!hadClasses) emptyMap() else held.filterValues { it > 0 }.mapValues { (k, h) -> Baseline((att[k] ?: 0).coerceAtMost(h), h) },
            )
        }
        onDone()
    }

    Column(Modifier.fillMaxSize().background(g.bg.c).statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 16.dp).semantics { contentDescription = "Step ${step + 1} of $STEPS" },
            horizontalArrangement = Arrangement.Center,
        ) {
            for (i in 0 until STEPS) Box(
                Modifier.padding(horizontal = 3.dp).height(7.dp).width(if (i == step) 20.dp else 7.dp).clip(RoundedCornerShape(4.dp))
                    .background(if (i == step) g.accent.c else g.fill.c),
            )
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (step) {
                0 -> item {
                    T("When did classes start?", Type.largeTitle)
                    Secondary("Attendance counts from that day. You can mark past days later, from Today or Catch up.")
                    Space(12.dp)
                    Group {
                        Column(Modifier.selectableGroup()) {
                            val opts = StartPicks.options(today)
                            opts.forEachIndexed { i, (label, d) ->
                                if (i > 0) Divider()
                                Radio(start == d, label) { startText = d.toString() }
                            }
                            Divider()
                            val custom = opts.none { it.second == start }
                            Radio(custom, if (custom) "Another day (${Fmt.dayShort(start)})" else "Another day") { picking = true }
                        }
                    }
                    Space(8.dp)
                    Secondary("Which semester is this?")
                    Space(6.dp)
                    TextInput(name, "Semester 6") { name = it }
                }
                1 -> item {
                    T("Your timetable", Type.largeTitle)
                    Secondary("Your class timetable and the hostel mess menu are already in. Change them any time from the menu, under Timetables, or import a new one from a PDF or photo.")
                    Space(12.dp)
                    Group {
                        val counted = s.subjects.filter { it.counted }
                        Line("${counted.size} subjects", counted.joinToString(", ") { it.short })
                        Divider()
                        Line("${s.week.periods.size} periods a day", "${Fmt.timeA(s.week.periods.first().start)} to ${Fmt.timeA(s.week.periods.last().end)}")
                        if (s.mess != null) { Divider(); Line("Mess menu", "4 meals, with Sunday and holiday times") }
                    }
                    if (LabBatch.applies(s)) {
                        Space(12.dp)
                        Secondary("Your lab batch")
                        Space(6.dp)
                        Segmented(LabBatch.batches.map<Int, Pair<Int?, String>> { it to "Batch $it" }, batch) { batch = it }
                        Space(4.dp)
                        Secondary(batch?.let { LabBatch.describe(s, it) } ?: "The two labs swap days between batches. You can change this later in Timetables.")
                    }
                }
                2 -> {
                    item {
                        T("Your college's rule", Type.largeTitle)
                        Group { Line("Minimum attendance", trailing = { Stepper(target, 50..95, "minimum", 5, { "$it%" }) { target = it } }) }
                        Secondary("Needed in")
                        Space(6.dp)
                        Segmented(listOf(AttendanceRule.EACH_SUBJECT to "Every subject", AttendanceRule.TOTAL to "Overall only", AttendanceRule.BOTH to "Both"), rule) { rule = it }
                        Space(12.dp)
                        Secondary("A 3-period lab counts as")
                        Space(6.dp)
                        Segmented(listOf(1 to "1 class", 2 to "2 classes", 3 to "3 classes"), lab) { lab = it }
                        Space(4.dp)
                        Secondary(Copy.labUnits(lab) + ". Ask your department if unsure.")
                        Space(8.dp)
                        Group { ToggleLine("Already had classes before ${Fmt.dayShort(start)}?", "Enter what your college portal shows, per subject", hadClasses) { hadClasses = it } }
                    }
                    if (hadClasses) for (sub in s.subjects.filter { it.counted }) item(key = sub.id) {
                        Group(sub.name) {
                            Line("Held", trailing = { Stepper(held[sub.id] ?: 0, 0..300, "${sub.short} classes held") { held[sub.id] = it; if ((att[sub.id] ?: 0) > it) att[sub.id] = it } })
                            Divider()
                            Line("Attended", trailing = { Stepper(att[sub.id] ?: 0, 0..(held[sub.id] ?: 0), "${sub.short} classes attended") { att[sub.id] = it } })
                        }
                    }
                }
                3 -> item {
                    @Suppress("UNUSED_EXPRESSION") tick
                    T("Let Planner remind you", Type.largeTitle)
                    Secondary("Each one opens Android's own pop-up. You can do these later in Settings, under Phone setup.")
                    Space(12.dp)
                    Group {
                        val n = PhoneSetup.notificationsOk(ctx)
                        PermRow("Notifications", "Class reminders and the 8:30 pm check-in", n, "Allow") {
                            if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else PhoneSetup.openNotificationSettings(ctx)
                        }
                        Divider()
                        PermRow("Battery", "So OnePlus and others don't delay reminders", PhoneSetup.batteryOk(ctx), "Allow") { PhoneSetup.askBattery(ctx) }
                        Divider()
                        PermRow("Home screen page", "Your cards as a full home screen page", Widget.pagesPlaced(ctx) > 0, "Add") { Widget.pinPage(ctx) }
                    }
                }
                else -> item {
                    Space(80.dp)
                    T("All set", Type.largeTitle, modifier = Modifier.fillMaxWidth(), align = TextAlign.Center)
                    Space(8.dp)
                    val at = s.prefs.checkIn?.let { Fmt.timeA(it) }
                    T(
                        if (at != null) "Tonight at $at you'll get one check-in to mark the day's classes. Tap any class on Today to mark it or say what really happened."
                        else "Tap any class on Today to mark it or say what really happened.",
                        Type.body, g.secondary.c, Modifier.fillMaxWidth(), align = TextAlign.Center,
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (step > 0) Button("Back", Modifier.weight(1f), ButtonKind.TINTED) { step-- }
            else if (again) Button("Close", Modifier.weight(1f), ButtonKind.TINTED) { onDone() }
            Button(
                when (step) { STEPS - 1 -> "Open Today"; 3 -> "Next or skip"; else -> "Next" }, Modifier.weight(2f),
            ) { if (step == STEPS - 1) finish() else step++ }
        }
    }
    if (picking) DateDialog(start, { picking = false }) { d -> startText = (if (d.isAfter(today)) today else d).toString(); picking = false }
}

@Composable
private fun PermRow(title: String, detail: String, done: Boolean, action: String, onClick: () -> Unit) {
    val g = LocalGlass.current
    Line(
        title, detail, chevron = false, label = "$title. $detail. " + if (done) "Done" else action,
        onClick = if (done) null else onClick,
        trailing = { T(if (done) "Done" else action, Type.bodyStrong, if (done) g.okText.c else g.accentText.c) },
    )
}
