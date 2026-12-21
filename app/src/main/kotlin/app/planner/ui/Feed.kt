package app.planner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.planner.core.Agenda
import app.planner.core.ahead
import app.planner.core.upcoming
import app.planner.core.AppState
import app.planner.core.CardId
import app.planner.core.Copy
import app.planner.core.Entry
import app.planner.core.FeedPage
import app.planner.core.FreeLayout
import app.planner.core.ItemKind
import app.planner.core.LayoutMode
import app.planner.core.Meal
import app.planner.core.Presets
import app.planner.core.Rect
import app.planner.core.Words
import app.planner.data.Repo
import app.planner.ui.kit.Button
import app.planner.ui.kit.ButtonKind
import app.planner.ui.kit.Dot
import app.planner.ui.kit.GlyphTap
import app.planner.ui.kit.Group
import app.planner.ui.kit.LargeTitle
import app.planner.ui.kit.Line
import app.planner.ui.kit.Ring
import app.planner.ui.kit.ScreenPadding
import app.planner.ui.kit.Secondary
import app.planner.ui.kit.Segmented
import app.planner.ui.kit.Space
import app.planner.ui.kit.T
import app.planner.ui.kit.tap
import app.planner.ui.kit.toneFill
import app.planner.ui.kit.toneText
import app.planner.ui.theme.LocalGlass
import app.planner.ui.theme.Type
import app.planner.ui.theme.c
import java.time.LocalDateTime
import kotlin.math.roundToInt

/** One card's content. [w] and [h] are its size in cells, so it can show more when bigger. */
@Composable
fun FeedCard(id: CardId, s: AppState, now: LocalDateTime, w: Int, h: Int, onOpen: (String) -> Unit) {
    val g = LocalGlass.current
    val big = h >= 2
    Column(Modifier.fillMaxSize().padding(14.dp)) {
        T(id.title.uppercase(), Type.captionStrong, g.secondary.c, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        when (id) {
            CardId.NEXT -> {
                val cur = Agenda.nowAndNext(s, now).first
                val up = Agenda.upcoming(s, now)
                when {
                    cur != null -> { T(cur.title, Type.bodyStrong, maxLines = 2); Secondary("Now, until ${Fmt.timeA(cur.end!!)}", maxLines = 1) }
                    up != null -> { T(up.second.title, Type.bodyStrong, maxLines = 2); Secondary("${Fmt.relative(up.first, now.toLocalDate())}, ${Fmt.timeA(up.second.start!!)}", maxLines = 1) }
                    else -> T("No classes this week", Type.bodyStrong, maxLines = 2)
                }
            }
            CardId.ATTENDANCE -> {
                val st = s.book.totalStatus()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ring((st.percent ?: 0.0).toFloat() / 100f, toneFill(st.tone), 44.dp, 5.dp)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        if (st.percent != null) { T(pct(st), Type.title, maxLines = 1); Secondary(Copy.short(st), maxLines = 2) }
                        else T("No classes yet", Type.body, maxLines = 2)
                    }
                }
            }
            CardId.CHECKIN -> {
                val n = s.sessions.count { it.mark == null }
                T(if (n == 0) "All marked" else "$n to mark", Type.title, if (n == 0) g.okText.c else g.text.c, maxLines = 1)
                Secondary(if (n == 0) "Nothing waiting" else "Tap to review", maxLines = 1)
            }
            CardId.TODAY -> {
                val (day, all) = Agenda.ahead(s, now)
                val rows = all.take(if (big) 2 * h + 1 else 1)
                if (day != now.toLocalDate() && rows.isNotEmpty()) T("Tomorrow", Type.captionStrong, g.accentText.c)
                if (rows.isEmpty()) T("Nothing planned", Type.body)
                rows.forEach { e ->
                    Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        T(e.start?.let(Fmt::time) ?: "", Type.caption, g.secondary.c, Modifier.width(44.dp))
                        Dot(if (e.kind == Entry.Kind.CLASS) subjectColor(s, e.ref) else g.accent.c, 8.dp)
                        Spacer(Modifier.width(8.dp))
                        T(e.title, Type.caption, maxLines = 1)
                    }
                }
            }
            CardId.SUBJECTS -> {
                val book = s.book
                s.subjects.filter { it.counted }.take(if (big) 2 * h + 1 else 2).forEach { sub ->
                    val st = book.status(sub.id)
                    Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Dot(subjectColor(s, sub.id), 8.dp); Spacer(Modifier.width(8.dp))
                        T(sub.short, Type.caption, modifier = Modifier.weight(1f), maxLines = 1)
                        T(pct(st), Type.captionStrong, toneText(st.tone), maxLines = 1)
                    }
                }
            }
            CardId.MESS -> {
                val menu = s.mess
                val t = now.toLocalTime()
                val meal = menu?.times?.firstOrNull { t < it.end }?.meal ?: Meal.BREAKFAST
                val day = if (menu?.times?.all { t >= it.end } == true) now.toLocalDate().plusDays(1) else now.toLocalDate()
                T(Words.meal(meal) + if (day != now.toLocalDate()) " tomorrow" else "", Type.bodyStrong, maxLines = 1)
                Secondary(menu?.dish(day.dayOfWeek, meal).orEmpty().ifBlank { "No menu" }, maxLines = if (big) 6 else 2)
            }
            CardId.TASKS -> {
                val today = now.toLocalDate()
                val open = s.items.filter { it.kind == ItemKind.TASK && !it.doneFor(today) && (it.on(today) || it.date == null) }
                T(if (open.isEmpty()) "All done" else "${open.size} open", Type.bodyStrong, maxLines = 1)
                open.take(if (big) 2 * h else 1).forEach { Secondary(it.title, maxLines = 1) }
            }
            CardId.THOUGHTS -> {
                val th = s.items.filter { it.kind == ItemKind.THOUGHT }.maxByOrNull { it.id }
                T(th?.let { it.note.ifBlank { it.title } } ?: "Tap to write one", Type.caption, maxLines = if (big) 6 else 3)
            }
            CardId.WEEK -> {
                val tt = s.timetable
                val mon = now.toLocalDate().with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (i in 0 until 7) {
                        val d = mon.plusDays(i.toLong())
                        val on = tt.plan(d) is app.planner.core.DayPlan.Classes
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            T(Fmt.dow(d.dayOfWeek).take(1), Type.caption, if (d == now.toLocalDate()) g.accentText.c else g.secondary.c)
                            Dot(if (on) g.accent.c else g.fill.c, 8.dp)
                        }
                    }
                }
            }
        }
    }
}

/** What a card says to TalkBack when it is not being edited. */
fun cardSpeech(id: CardId, s: AppState, now: LocalDateTime): String = when (id) {
    CardId.NEXT -> Agenda.nowAndNext(s, now).first?.let { "Now: ${it.title}" }
        ?: Agenda.upcoming(s, now)?.let { (d, e) -> "Next: ${e.title}, ${Fmt.relative(d, now.toLocalDate())} at ${Fmt.timeA(e.start!!)}" } ?: "No classes this week"
    CardId.ATTENDANCE -> s.book.totalStatus().let { "Attendance ${pct(it)}. ${Copy.status(it, s.prefs.attendance.target)}" }
    CardId.CHECKIN -> s.sessions.count { it.mark == null }.let { if (it == 0) "All classes marked" else "$it classes to mark" }
    else -> id.title
} + ". Opens ${id.title}"

/**
 * Lays out the page in grid or free mode. Rows grow with the font size, so text is never cut at 200 %.
 * In edit mode a card can be dragged (long press) or moved with its buttons or TalkBack actions.
 */
@Composable
fun FeedBoard(
    page: FeedPage, s: AppState, now: LocalDateTime, modifier: Modifier = Modifier,
    selected: String? = null, onSelect: ((String) -> Unit)? = null, onDrop: ((String, Int, Int) -> Unit)? = null,
    actions: ((String) -> List<CustomAccessibilityAction>)? = null, onOpen: (String) -> Unit,
) {
    val g = LocalGlass.current
    val density = LocalDensity.current
    val gap = 10.dp
    val rowH: Dp = 104.dp * maxOf(1f, density.fontScale)
    val cols = if (page.mode == LayoutMode.GRID) 2 else FreeLayout.COLUMNS
    val rects: Map<String, Rect> = if (page.mode == LayoutMode.GRID) page.grid.placements() else page.free.cards.associate { it.id to it.rect }
    val rows = rects.values.maxOfOrNull { it.bottom } ?: 0
    BoxWithConstraints(modifier.fillMaxWidth().height(rowH * rows + gap * maxOf(0, rows - 1) + 1.dp)) {
        val cw = (maxWidth - gap * (cols - 1)) / cols
        for ((id, r) in rects) {
            val card = CardId.of(id) ?: continue
            var drag by remember(id) { mutableStateOf(Offset.Zero) }
            val sel = selected == id
            val x = (cw + gap) * r.x
            val y = (rowH + gap) * r.y
            val w = cw * r.w + gap * (r.w - 1)
            val h = rowH * r.h + gap * (r.h - 1)
            val editing = onSelect != null
            Box(
                Modifier
                    .offset { IntOffset(x.roundToPx() + drag.x.roundToInt(), y.roundToPx() + drag.y.roundToInt()) }
                    .size(w, h)
                    .zIndex(if (drag != Offset.Zero) 2f else if (sel) 1f else 0f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(g.card.c)
                    .then(if (sel) Modifier.border(3.dp, g.accent.c, RoundedCornerShape(22.dp)) else Modifier)
                    .then(
                        if (editing && onDrop != null) Modifier.pointerInput(id, page) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { onSelect?.invoke(id) },
                                onDragEnd = {
                                    val cx = ((x.toPx() + drag.x) / (cw + gap).toPx()).roundToInt()
                                    val cy = ((y.toPx() + drag.y) / (rowH + gap).toPx()).roundToInt()
                                    drag = Offset.Zero
                                    onDrop(id, cx, cy)
                                },
                                onDragCancel = { drag = Offset.Zero },
                            ) { ch, d -> ch.consume(); drag += d }
                        } else Modifier,
                    )
                    .tap(if (editing) "${card.title} card${if (sel) ", selected" else ""}. Tap to select" else null) {
                        if (editing) onSelect?.invoke(id) else onOpen(card.id)
                    }
                    .semantics {
                        if (!editing) contentDescription = cardSpeech(card, s, now)
                        actions?.invoke(id)?.let { customActions = it }
                    },
            ) { FeedCard(card, s, now, r.w, r.h, onOpen) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FeedEditorScreen(s: AppState, repo: Repo, nav: Nav) {
    val g = LocalGlass.current
    val page = s.feed
    var selected by remember { mutableStateOf<String?>(null) }
    val now = LocalDateTime.now()
    fun set(label: String? = null, f: (FeedPage) -> FeedPage) = repo.update(label) { it.copy(feed = f(it.feed)) }
    fun grid(f: (app.planner.core.GridLayout) -> app.planner.core.GridLayout) = set { p -> p.copy(grid = f(p.grid)) }
    fun free(f: (FreeLayout) -> FreeLayout) = set { p -> p.copy(free = f(p.free)) }

    fun actionsFor(id: String): List<CustomAccessibilityAction> = if (page.mode == LayoutMode.GRID) listOf(
        CustomAccessibilityAction("Move up") { grid { it.moveUp(id) }; true },
        CustomAccessibilityAction("Move down") { grid { it.moveDown(id) }; true },
        CustomAccessibilityAction("Full or half width") { grid { it.toggleWide(id) }; true },
        CustomAccessibilityAction("Tall or short") { grid { it.toggleTall(id) }; true },
        CustomAccessibilityAction("Remove from page") { set("Card removed") { p -> p.copy(grid = p.grid.remove(id), free = p.free.remove(id)) }; true },
    ) else listOf(
        CustomAccessibilityAction("Move left") { free { it.nudge(id, -1, 0) }; true },
        CustomAccessibilityAction("Move right") { free { it.nudge(id, 1, 0) }; true },
        CustomAccessibilityAction("Move up") { free { it.nudge(id, 0, -1) }; true },
        CustomAccessibilityAction("Move down") { free { it.nudge(id, 0, 1) }; true },
        CustomAccessibilityAction("Wider") { free { it.resize(id, it[id].w + 1, it[id].h) }; true },
        CustomAccessibilityAction("Narrower") { free { it.resize(id, it[id].w - 1, it[id].h) }; true },
        CustomAccessibilityAction("Taller") { free { it.resize(id, it[id].w, it[id].h + 1) }; true },
        CustomAccessibilityAction("Shorter") { free { it.resize(id, it[id].w, it[id].h - 1) }; true },
        CustomAccessibilityAction("Remove from page") { set("Card removed") { p -> p.copy(grid = p.grid.remove(id), free = p.free.remove(id)) }; true },
    )

    LazyColumn(Modifier.fillMaxSize(), contentPadding = ScreenPadding) {
        item {
            GlyphTap("‹", "Back") { nav.back() }
            LargeTitle("Swipe-left page", "Long press a card to drag it, or select it and use the buttons")
            Segmented(listOf(LayoutMode.GRID to "Grid", LayoutMode.FREE to "Free"), page.mode) { m -> set { it.copy(mode = m) } }
            Space(8.dp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((name, preset) in Presets.all) Button(name, kind = ButtonKind.TINTED, label = "Use the $name preset") {
                    set("Preset $name") { preset.copy(mode = it.mode) }
                    selected = null
                }
            }
            Space(12.dp)
        }
        item {
            val sel = selected?.takeIf { id -> if (page.mode == LayoutMode.GRID) page.grid.cards.any { it.id == id } else page.free.cards.any { it.id == id } }
            if (sel != null) {
                val title = CardId.of(sel)?.title ?: sel
                Group("$title card") {
                    FlowRow(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (page.mode == LayoutMode.GRID) {
                            val c = page.grid.cards.first { it.id == sel }
                            Button("Up", kind = ButtonKind.TINTED, label = "Move $title up") { grid { it.moveUp(sel) } }
                            Button("Down", kind = ButtonKind.TINTED, label = "Move $title down") { grid { it.moveDown(sel) } }
                            Button(if (c.wide) "Half width" else "Full width", kind = ButtonKind.TINTED) { grid { it.toggleWide(sel) } }
                            Button(if (c.tall) "Short" else "Tall", kind = ButtonKind.TINTED) { grid { it.toggleTall(sel) } }
                        } else {
                            val r = page.free[sel]
                            Button("Left", kind = ButtonKind.TINTED, label = "Move $title left") { free { it.nudge(sel, -1, 0) } }
                            Button("Right", kind = ButtonKind.TINTED, label = "Move $title right") { free { it.nudge(sel, 1, 0) } }
                            Button("Up", kind = ButtonKind.TINTED, label = "Move $title up") { free { it.nudge(sel, 0, -1) } }
                            Button("Down", kind = ButtonKind.TINTED, label = "Move $title down") { free { it.nudge(sel, 0, 1) } }
                            Button("Wider", kind = ButtonKind.TINTED, enabled = r.w < FreeLayout.COLUMNS) { free { it.resize(sel, r.w + 1, r.h) } }
                            Button("Narrower", kind = ButtonKind.TINTED, enabled = r.w > 1) { free { it.resize(sel, r.w - 1, r.h) } }
                            Button("Taller", kind = ButtonKind.TINTED, enabled = r.h < FreeLayout.MAX_HEIGHT) { free { it.resize(sel, r.w, r.h + 1) } }
                            Button("Shorter", kind = ButtonKind.TINTED, enabled = r.h > 1) { free { it.resize(sel, r.w, r.h - 1) } }
                        }
                        Button("Remove", kind = ButtonKind.DANGER, label = "Remove $title from the page") {
                            set("Card removed") { p -> p.copy(grid = p.grid.remove(sel), free = p.free.remove(sel)) }
                            selected = null
                        }
                    }
                }
            } else Secondary("Tap a card to select it.", Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }
        item {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(g.bg.c).border(1.dp, g.line.c, RoundedCornerShape(24.dp)).padding(10.dp)) {
                FeedBoard(
                    page, s, now, selected = selected, onSelect = { selected = it },
                    onDrop = { id, cx, cy ->
                        if (page.mode == LayoutMode.GRID) {
                            val target = page.grid.placements().entries.firstOrNull { (_, r) -> cx in r.x until r.right && cy in r.y until r.bottom }?.key
                            val idx = target?.let { t -> page.grid.cards.indexOfFirst { it.id == t } } ?: page.grid.cards.lastIndex
                            grid { it.move(id, idx) }
                        } else free { it.place(id, cx, cy) }
                    },
                    actions = ::actionsFor,
                ) {}
            }
        }
        item {
            val shown = (if (page.mode == LayoutMode.GRID) page.grid.cards.map { it.id } else page.free.cards.map { it.id }).toSet()
            val missing = CardId.entries.filter { it.id !in shown }
            if (missing.isNotEmpty()) Group("Add a card") {
                missing.forEach { c ->
                    Line(c.title, titleColor = g.accentText.c, label = "Add ${c.title} card", onClick = {
                        set("Card added") { p -> p.copy(grid = p.grid.add(app.planner.core.GridCard(c.id)), free = p.free.add(c.id, 2, 1)) }
                        selected = c.id
                    })
                }
            }
        }
        item {
            Group("Set up in Lawnchair", footer = "Widgets: long press your home screen, choose Widgets, then Planner.") {
                Line("1. Lawnchair settings, Home screen, Feed: turn on Show feed")
                Line("2. Feed provider: choose Planner")
                Line("3. If Planner is not listed", "Lawnchair lists only feeds it knows. Type /lawnchairdebug in the app drawer search, tap the new wrench icon at the top of Lawnchair settings, and turn on pref_ignoreFeedWhitelist.")
                Line("4. In Planner Settings, Swipe-left page", "Tap Open Planner from this page and allow Display over other apps, so tapping a card opens the app")
            }
        }
    }
}
