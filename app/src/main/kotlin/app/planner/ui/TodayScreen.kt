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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.planner.core.Agenda
import app.planner.core.AppState
import app.planner.core.CatchUp
import app.planner.core.Clashes
import app.planner.core.Copy
import app.planner.core.DayPlan
import app.planner.core.Entry
import app.planner.core.Mark
import app.planner.core.OffReason
import app.planner.core.SpecialDay
import app.planner.core.SpecialType
import app.planner.core.Words
import app.planner.data.Repo
import app.planner.ui.kit.AppBar
import app.planner.ui.kit.Button
import app.planner.ui.kit.ButtonKind
import app.planner.ui.kit.Chevron
import app.planner.ui.kit.Dot
import app.planner.ui.kit.Glyph
import app.planner.ui.kit.GlyphButton
import app.planner.ui.kit.ScreenPadding
import app.planner.ui.kit.Secondary
import app.planner.ui.kit.Segmented
import app.planner.ui.kit.Space
import app.planner.ui.kit.T
import app.planner.ui.kit.tap
import app.planner.ui.kit.tapOrHold
import app.planner.ui.kit.toneText
import app.planner.ui.theme.LocalGlass
import app.planner.ui.theme.Type
import app.planner.ui.theme.c
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters

@Composable
fun TodayScreen(s: AppState, repo: Repo, nav: Nav) {
    val g = LocalGlass.current
    val ctx = LocalContext.current
    var dateText by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    val date = LocalDate.parse(dateText)
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = LocalDateTime.now() } }
    val today = now.toLocalDate()
    var editing by remember { mutableStateOf<Long?>(null) }
    var adding by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<Entry?>(null) }
    var dayType by remember { mutableStateOf<LocalDate?>(null) }
    var picking by remember { mutableStateOf(false) }
    val notifOk = remember(now) { PhoneSetup.notificationsOk(ctx) }

    // Everything with a time, in one list, every day; things without a time underneath.
    val list = Agenda.today(s, date)
    val plan = s.timetable.plan(date)
    val clashes = Clashes.tagged(list.timed)
    val (earlierDays, earlierClasses) = CatchUp.earlier(s, today)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            AppBar(
                Fmt.dayShort(date), Glyph.MENU, "Menu", { nav.drawer = true },
                titleLabel = "${Fmt.dayLong(date)}. Pick another day", onTitle = { picking = true },
                right = { GlyphButton(Glyph.PLUS, "Add a to-do or event", filled = true) { adding = true } },
            )
            WeekStrip(s, date, today, { dateText = it.toString() }) { dayType = it }
            if (date != today) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Button("Back to today", kind = ButtonKind.TINTED) { dateText = today.toString() }
            }
        }
        item { PercentLine(s, nav) }
        if (earlierDays > 0) item {
            InfoLine(
                "$earlierDays earlier ${if (earlierDays == 1) "day" else "days"} · $earlierClasses to mark",
                g.warnText.c, "Catch up on $earlierClasses unmarked classes",
            ) { nav.go(Route.CatchUp) }
        }
        if (!notifOk) item {
            InfoLine("Reminders are off. Turn them on", g.badText.c, null) { nav.go(Route.SettingsPage(SettingsSection.PHONE)) }
        }
        if (date == today) item { NowCard(s, now) }
        if (plan is DayPlan.Off) item {
            val why = when (plan.reason) {
                OffReason.HOLIDAY -> "Holiday" + (plan.special?.label?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: "")
                OffReason.EXAM -> "Exam day" + (plan.special?.label?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: "")
                OffReason.WEEKEND -> "No classes"
                OffReason.OUTSIDE_SEMESTER -> "Not counting classes on this day"
            }
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(g.card.c).padding(16.dp)) { T(why, Type.bodyStrong) }
        }
        for ((heading, rows) in listOf(null to list.timed, "ANY TIME" to list.anyTime)) {
            if (rows.isEmpty()) continue
            item {
                if (heading != null) Secondary(heading, Modifier.padding(start = 4.dp, top = 8.dp, bottom = 4.dp))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(g.card.c).padding(vertical = 4.dp)) {
                    rows.forEachIndexed { i, e ->
                        if (i > 0) app.planner.ui.kit.Divider()
                        TimelineRow(s, e, date, now, e in clashes, repo, onOpen = {
                            when (e.kind) {
                                Entry.Kind.CLASS -> sheet = e
                                Entry.Kind.MEAL -> nav.go(Route.Mess)
                                else -> editing = e.ref.toLong()
                            }
                        })
                    }
                }
            }
        }
        if (list.timed.isEmpty() && list.anyTime.isEmpty()) item { Secondary("Nothing planned. Tap + to add something.", Modifier.padding(horizontal = 4.dp)) }
        item {
            val shown = listOfNotNull("Classes", s.mess?.takeIf { it.shown }?.let { "Mess" }) + s.routines.filter { it.shown }.map { it.name }
            InfoLine("Showing: " + shown.joinToString(" · "), g.secondary.c, "Timetables shown on Today: ${shown.joinToString(", ")}. Change") { nav.go(Route.Timetables) }
        }
    }
    if (adding) ItemSheet(s, repo, null, defaultDate = date) { adding = false }
    editing?.let { id -> s.items.firstOrNull { it.id == id }?.let { ItemSheet(s, repo, it, defaultDate = date) { editing = null } } ?: run { editing = null } }
    sheet?.let { e -> ClassSheet(s, repo, nav, date, e) { sheet = null } }
    dayType?.let { d -> DayTypeSheet(s, repo, d) { dayType = null } }
    if (picking) DateDialog(date, { picking = false }) { dateText = it.toString(); picking = false }
}

/** Mon to Sun of the shown week. A dot marks days with classes to mark. Hold a day to make it a holiday or exam. */
@Composable
private fun WeekStrip(s: AppState, selected: LocalDate, today: LocalDate, onPick: (LocalDate) -> Unit, onHold: (LocalDate) -> Unit) {
    val g = LocalGlass.current
    val monday = selected.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val toMark = s.sessions.filter { it.mark == null }.map { it.key.date }.toSet()
    Row(Modifier.fillMaxWidth().selectableGroup().padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (i in 0 until 7) {
            val d = monday.plusDays(i.toLong())
            val on = d == selected
            val special = s.specials.firstOrNull { it.date == d }
            val words = Fmt.dayLong(d) + (if (d == today) ", today" else "") + (if (d in toMark) ", classes to mark" else "") +
                (special?.let { ", " + specialWord(it) } ?: "")
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) g.accent.c else androidx.compose.ui.graphics.Color.Transparent)
                    .tapOrHold(words, "Set as holiday, exam or working day", Role.Tab, onHold = { onHold(d) }) { onPick(d) }
                    .semantics { this.selected = on }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                T(Fmt.dow(d.dayOfWeek).take(2), Type.caption, if (on) g.onAccent.c else g.secondary.c, align = TextAlign.Center)
                T(d.dayOfMonth.toString(), Type.bodyStrong, if (on) g.onAccent.c else if (d == today) g.accentText.c else g.text.c, align = TextAlign.Center)
                Box(Modifier.size(5.dp).clip(CircleShape).background(if (d in toMark) (if (on) g.onAccent.c else g.warnText.c) else androidx.compose.ui.graphics.Color.Transparent))
            }
        }
    }
}

private fun specialWord(sp: SpecialDay) = when (sp.type) {
    SpecialType.HOLIDAY -> "holiday"
    SpecialType.EXAM -> "exam"
    SpecialType.WORKING -> "working day, follows ${Fmt.dowLong(sp.follows!!)}"
}

/** "82% · you can miss 3 classes" in one line; opens Attendance. */
@Composable
private fun PercentLine(s: AppState, nav: Nav) {
    val g = LocalGlass.current
    val st = s.book.totalStatus()
    val words = if (st.percent == null) "No classes counted yet" else Copy.status(st, s.prefs.attendance.target)
    Row(
        Modifier.fillMaxWidth().tap((if (st.percent != null) "${pct(st)}. " else "") + "$words. Open attendance") { nav.go(Route.Attendance) }.padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (st.percent != null) { T(pct(st), Type.bodyStrong, toneText(st.tone)); Spacer(Modifier.width(8.dp)) }
        T(words, Type.body, g.text.c, Modifier.weight(1f), maxLines = 2)
        Chevron()
    }
}

@Composable
private fun InfoLine(text: String, color: androidx.compose.ui.graphics.Color, label: String?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().tap(label, onClick = onClick).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        T(text, Type.body, color, Modifier.weight(1f), maxLines = 2)
        Chevron()
    }
}

@Composable
private fun NowCard(s: AppState, now: LocalDateTime) {
    val g = LocalGlass.current
    val (cur, next) = Agenda.nowAndNext(s, now)
    if (cur == null && next == null) return
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(g.card.c).padding(16.dp).semantics(mergeDescendants = true) {}) {
        if (cur != null) {
            Secondary("Now · until ${Fmt.timeA(cur.end!!)}")
            T(cur.title, Type.title)
            val nx = next?.let { "Next: ${it.title} at ${Fmt.timeA(it.start!!)}" }
            Secondary(listOfNotNull(cur.detail.takeIf { it.isNotBlank() }, nx).joinToString(" · ").ifBlank { "Last class today" })
        } else if (next != null) {
            Secondary("Next · ${Fmt.timeA(next.start!!)}")
            T(next.title, Type.title)
            if (next.detail.isNotBlank()) Secondary(next.detail)
        }
    }
}

/** A row: time, dot, name. Finished classes that need a mark get the three buttons under them. */
@Composable
private fun TimelineRow(s: AppState, e: Entry, date: LocalDate, now: LocalDateTime, clash: Boolean, repo: Repo, onOpen: () -> Unit) {
    val g = LocalGlass.current
    val cancelled = e.block?.cancelled == true
    val needsMark = e.kind == Entry.Kind.CLASS && e.sessions.any { it.mark == null }
    val markWord = if (e.kind == Entry.Kind.CLASS && e.sessions.isNotEmpty() && !needsMark) e.mark?.let { markWord(it) } else null
    val tags = listOfNotNull(
        "Clash".takeIf { clash },
        e.detail.takeIf { it.isNotBlank() },
        "Done".takeIf { e.kind == Entry.Kind.TASK && e.done },
    ).joinToString(" · ")
    val spoken = listOfNotNull(e.start?.let { Fmt.timeA(it) }, e.title, tags.ifBlank { null }, markWord).joinToString(", ") +
        if (e.kind == Entry.Kind.CLASS) ". Open to mark or change" else ". Edit"
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).tap(spoken, onClick = onOpen).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            T(e.start?.let(Fmt::time) ?: "", Type.captionStrong, g.secondary.c, Modifier.width(48.dp))
            when (e.kind) {
                Entry.Kind.CLASS -> Dot(subjectColor(s, e.ref))
                Entry.Kind.MEAL -> Dot(g.warn.c)
                else -> Dot(g.accent.c)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                T(e.title, Type.body, if (cancelled || e.done) g.secondary.c else g.text.c, maxLines = 2)
                if (tags.isNotBlank()) T(tags, Type.caption, if (clash) g.warnText.c else g.secondary.c, maxLines = 2)
            }
            if (markWord != null) T(markWord, Type.captionStrong, if (e.mark == Mark.ABSENT) g.badText.c else if (e.mark == Mark.PRESENT) g.okText.c else g.secondary.c)
        }
        if (needsMark) Box(Modifier.padding(start = 76.dp, end = 16.dp, bottom = 12.dp)) {
            MarkControl(null, "${e.title} at ${Fmt.timeA(e.start!!)}") { m ->
                repo.update(if (m == null) "Cleared" else "${e.title}: ${markWord(m).lowercase()}") { it.markBlock(date, e.block!!, m) }
            }
        }
    }
}

fun markWord(m: Mark) = if (m == Mark.CANCELLED) "No class" else Words.mark(m)

private enum class DayKind(val words: String) { NORMAL("Normal day"), HOLIDAY("Holiday"), EXAM("Exam"), WORKING("Working day") }

/** Hold a day in the strip: normal, holiday, exam, or a working day that follows another weekday. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayTypeSheet(s: AppState, repo: Repo, date: LocalDate, onClose: () -> Unit) {
    val g = LocalGlass.current
    val cur = s.specials.firstOrNull { it.date == date }
    var kind by remember { mutableStateOf(when (cur?.type) { SpecialType.HOLIDAY -> DayKind.HOLIDAY; SpecialType.EXAM -> DayKind.EXAM; SpecialType.WORKING -> DayKind.WORKING; null -> DayKind.NORMAL }) }
    var follows by remember { mutableStateOf(cur?.follows ?: DayOfWeek.MONDAY) }
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = g.bg.c) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            T(Fmt.dayLong(date), Type.title)
            Secondary("Marks are never lost. A class that goes away keeps its mark aside and gets it back if the day changes again.")
            Space(8.dp)
            app.planner.ui.kit.Group {
                DayKind.entries.forEach { k -> Choice(kind == k, k.words) { kind = k } }
            }
            if (kind == DayKind.WORKING) {
                Secondary("Runs the timetable of")
                Space(6.dp)
                Segmented(listOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY).map { it to Fmt.dow(it) }, follows) { follows = it }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button("Close", Modifier.weight(1f), ButtonKind.TINTED) { onClose() }
                Button("Save", Modifier.weight(2f)) {
                    repo.update("${Fmt.dayShort(date)}: ${kind.words.lowercase()}", reconcile = true) { st ->
                        val rest = st.specials.filterNot { it.date == date }
                        val sp = when (kind) {
                            DayKind.NORMAL -> null
                            DayKind.HOLIDAY -> SpecialDay(date, SpecialType.HOLIDAY)
                            DayKind.EXAM -> SpecialDay(date, SpecialType.EXAM)
                            DayKind.WORKING -> SpecialDay(date, SpecialType.WORKING, follows)
                        }
                        st.copy(specials = rest + listOfNotNull(sp))
                    }
                    onClose()
                }
            }
        }
    }
}
