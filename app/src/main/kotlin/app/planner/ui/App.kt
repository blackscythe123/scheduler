package app.planner.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.planner.core.AppState
import app.planner.data.Repo
import app.planner.ui.kit.Button
import app.planner.ui.kit.ButtonKind
import app.planner.ui.kit.Glyph
import app.planner.ui.kit.GlyphIcon
import app.planner.ui.kit.Secondary
import app.planner.ui.kit.T
import app.planner.ui.kit.tap
import app.planner.ui.theme.LocalGlass
import app.planner.ui.theme.LocalReducedMotion
import app.planner.ui.theme.PlannerTheme
import app.planner.ui.theme.Type
import app.planner.ui.theme.c
import kotlinx.coroutines.delay

/** Every place the app can show. Widgets and the swipe-left page open these by name. */
sealed interface Route {
    data object Today : Route
    data object Attendance : Route
    data object Plan : Route
    data object Settings : Route
    data class SettingsPage(val section: SettingsSection) : Route
    data class Subject(val id: String) : Route
    data object CatchUp : Route
    /** Special days, starting on [day] (the day the user came from), or today. */
    data class Specials(val day: java.time.LocalDate? = null) : Route
    data object Timetables : Route
    data class RoutinePage(val id: Long) : Route
    data object Editor : Route
    data object Mess : Route
    data object Feed : Route
    data object Import : Route
    data object Walkthrough : Route
    data class PastSemester(val index: Int) : Route
    data class Thoughts(val dummy: Int = 0) : Route

    companion object {
        val tabs = listOf(Today to "Today", Attendance to "Attendance", Plan to "Plan")

        /** Deep link names used by widgets, notifications and the swipe-left page. */
        fun of(name: String?): Route? = when {
            name == null -> null
            name.startsWith("subject:") -> Subject(name.removePrefix("subject:"))
            else -> when (name) {
                "today", "next", "week" -> Today
                "attendance", "subjects" -> Attendance
                "tasks", "plan" -> Plan
                "thoughts" -> Thoughts()
                "mess" -> Mess
                "unmarked", "checkin" -> CatchUp
                "settings" -> Settings
                "feed" -> Feed
                else -> null
            }
        }
    }
}

class Nav(start: Route) {
    val stack = mutableStateListOf(start)
    /** The menu behind the top-left button. */
    var drawer by androidx.compose.runtime.mutableStateOf(false)
    val top get() = stack.last()
    fun go(r: Route) { drawer = false; if (r in Route.tabs.map { it.first }) { stack.clear(); stack.add(r) } else stack.add(r) }
    fun back(): Boolean = if (stack.size > 1) { stack.removeAt(stack.lastIndex); true } else false
    fun tab(): Route = stack.firstOrNull() ?: Route.Today
}

@Composable
fun App(repo: Repo, nav: Nav) {
    val s by repo.state.collectAsState()
    PlannerTheme(s.prefs.theme) {
        val g = LocalGlass.current
        // Status and navigation bar icons follow the app's theme, not just the phone's.
        val view = androidx.compose.ui.platform.LocalView.current
        androidx.compose.runtime.SideEffect {
            (view.context as? android.app.Activity)?.window?.let { w ->
                androidx.core.view.WindowCompat.getInsetsController(w, view).apply {
                    isAppearanceLightStatusBars = !g.dark
                    isAppearanceLightNavigationBars = !g.dark
                }
            }
        }
        val reduced = LocalReducedMotion.current
        Box(Modifier.fillMaxSize().background(g.bg.c)) {
            if (!s.prefs.setupDone) SetupScreen(repo) else Main(s, repo, nav)
            val problem by repo.problemFlow.collectAsState()
            problem?.let { msg ->
                Column(
                    Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(16.dp).fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp)).background(g.card.c).padding(16.dp)
                        .semantics { liveRegion = LiveRegionMode.Assertive },
                ) {
                    T(msg, Type.body, g.badText.c)
                    val backup = androidx.compose.runtime.remember(msg) { repo.dailyBackup() }
                    if (backup != null) Button("Restore the daily backup", Modifier.fillMaxWidth().padding(top = 8.dp)) { repo.restoreDailyBackup() }
                    Button(if (backup != null) "Keep going without it" else "OK", Modifier.fillMaxWidth().padding(top = 8.dp), ButtonKind.TINTED) { repo.clearProblem() }
                }
            }
        }
    }
}

@Composable
private fun Main(s: AppState, repo: Repo, nav: Nav) {
    val reduced = LocalReducedMotion.current
    Box(Modifier.fillMaxSize()) {
            BackHandler(enabled = nav.stack.size > 1 || nav.drawer) { if (nav.drawer) nav.drawer = false else nav.back() }
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).statusBarsPadding()) {
                    AnimatedContent(
                        targetState = nav.top,
                        transitionSpec = {
                            if (reduced) fadeIn(tween(120)) togetherWith fadeOut(tween(120))
                            else (slideInHorizontally(spring(dampingRatio = 1f, stiffness = 500f)) { it / 6 } + fadeIn(tween(160))) togetherWith fadeOut(tween(120))
                        },
                        label = "screen",
                    ) { r -> Screen(r, s, repo, nav) }
                }
                TabBar(nav, s.sessions.count { it.mark == null })
            }
            if (nav.drawer) Drawer(s, nav)
            UndoToast(repo, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 84.dp))
    }
}

@Composable
private fun Screen(r: Route, s: AppState, repo: Repo, nav: Nav) {
    when (r) {
        Route.Today -> TodayScreen(s, repo, nav)
        Route.Attendance -> AttendanceScreen(s, repo, nav)
        Route.Plan -> PlanScreen(s, repo, nav, PlanTab.TASKS)
        is Route.Thoughts -> PlanScreen(s, repo, nav, PlanTab.THOUGHTS)
        Route.Settings -> SettingsScreen(s, repo, nav, null)
        is Route.SettingsPage -> SettingsScreen(s, repo, nav, r.section)
        is Route.Subject -> SubjectScreen(r.id, s, repo, nav)
        Route.CatchUp -> CatchUpScreen(s, repo, nav)
        is Route.Specials -> SpecialsScreen(s, repo, nav, r.day)
        Route.Timetables -> TimetablesScreen(s, repo, nav)
        is Route.RoutinePage -> RoutineScreen(r.id, s, repo, nav)
        Route.Editor -> EditorScreen(s, repo, nav)
        Route.Mess -> MessScreen(s, repo, nav)
        Route.Feed -> FeedEditorScreen(s, repo, nav)
        Route.Import -> ImportScreen(s, repo, nav)
        Route.Walkthrough -> SetupScreen(repo, again = true) { nav.back() }
        is Route.PastSemester -> PastSemesterScreen(r.index, s, nav)
    }
}

/** The menu: the four things that are not daily. Each is a plain button for TalkBack. */
@Composable
private fun Drawer(s: AppState, nav: Nav) {
    val g = LocalGlass.current
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = if (g.dark) 0.6f else 0.32f)).tap("Close menu") { nav.drawer = false })
        Column(
            Modifier.fillMaxHeight().fillMaxWidth(0.78f).clip(RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp)).background(g.card.c)
                .statusBarsPadding().padding(horizontal = 12.dp, vertical = 16.dp),
        ) {
            T("Planner", Type.title, modifier = Modifier.padding(horizontal = 12.dp))
            Secondary(s.semesterName, Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
            app.planner.ui.kit.Space(12.dp)
            val n = 1 + (if (s.mess != null) 1 else 0) + s.routines.size
            DrawerRow("Timetables", "$n") { nav.go(Route.Timetables) }
            DrawerRow("Past semesters", if (s.semesters.isEmpty()) "None yet" else "${s.semesters.size}") {
                if (s.semesters.isEmpty()) nav.go(Route.Attendance) else nav.go(Route.PastSemester(s.semesters.lastIndex))
            }
            DrawerRow("Settings", null) { nav.go(Route.Settings) }
            DrawerRow("Walkthrough", null) { nav.go(Route.Walkthrough) }
        }
    }
}

@Composable
private fun DrawerRow(title: String, value: String?, onClick: () -> Unit) {
    val g = LocalGlass.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).tap(onClick = onClick).padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        T(title, Type.bodyStrong, modifier = Modifier.weight(1f))
        if (value != null) T(value, Type.body, g.secondary.c)
    }
}

private const val TAB_MAX_FONT_SCALE = 1.15f

/** Bottom tabs: icon and word. Each tab is a radio button for TalkBack; the badge is read with it. */
@Composable
private fun TabBar(nav: Nav, toMark: Int) {
    val g = LocalGlass.current
    Column(Modifier.fillMaxWidth().background(g.glass.c).navigationBarsPadding()) {
        HorizontalDivider(thickness = 0.5.dp, color = g.line.c)
        Row(Modifier.fillMaxWidth().selectableGroup().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            val current = nav.tab()
            val d = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, minOf(d.fontScale, TAB_MAX_FONT_SCALE)),
            ) {
                for ((r, name) in Route.tabs) {
                    val on = current == r
                    val glyph = when (r) { Route.Today -> Glyph.TODAY; Route.Attendance -> Glyph.RING; else -> Glyph.CHECK }
                    val badge = if (r == Route.Attendance && toMark > 0) toMark else 0
                    Column(
                        Modifier.weight(1f).selectable(on, role = Role.Tab) { nav.go(r) }
                            .semantics { contentDescription = name + if (badge > 0) ", $badge to mark" else "" }
                            .padding(top = 8.dp, bottom = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box {
                            GlyphIcon(glyph, if (on) g.accentText.c else g.secondary.c, filled = on)
                            if (badge > 0) Box(
                                Modifier.align(Alignment.TopEnd).offset(x = 12.dp, y = (-4).dp).clip(RoundedCornerShape(50)).background(g.badText.c)
                                    .padding(horizontal = 5.dp),
                            ) { T(if (badge > 99) "99+" else "$badge", Type.captionStrong, if (g.dark) g.bg.c else g.card.c) }
                        }
                        T(name, if (on) Type.captionStrong else Type.caption, if (on) g.accentText.c else g.secondary.c, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** "Marked present. Undo" toast. Announced by TalkBack; stays 6 seconds. */
@Composable
private fun UndoToast(repo: Repo, modifier: Modifier) {
    val u by repo.undo.collectAsState()
    val g = LocalGlass.current
    val cur = u ?: return
    LaunchedEffect(cur) { delay(6000); if (repo.undo.value == cur) repo.dismissUndo() }
    Row(
        modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (g.dark) g.card.c else g.text.c)
            .padding(start = 16.dp).semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        T(cur.label, Type.body, if (g.dark) g.text.c else g.bg.c, Modifier.weight(1f))
        val undoColor = if (g.dark) g.accentText.c else app.planner.ui.theme.Glass.Dark.accentText.c
        Box(Modifier.tap("Undo: ${cur.label}") { repo.undoLast() }.padding(horizontal = 16.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
            T("Undo", Type.bodyStrong, undoColor)
        }
    }
}
