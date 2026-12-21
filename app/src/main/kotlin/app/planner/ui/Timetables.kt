package app.planner.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import app.planner.core.AppState
import app.planner.core.Item
import app.planner.core.LabBatch
import app.planner.core.Routines
import app.planner.data.Repo
import app.planner.ui.kit.AppBar
import app.planner.ui.kit.Space
import app.planner.ui.kit.Segmented
import app.planner.ui.kit.Button
import app.planner.ui.kit.ButtonKind
import app.planner.ui.kit.Divider
import app.planner.ui.kit.Dot
import app.planner.ui.kit.Glyph
import app.planner.ui.kit.GlyphButton
import app.planner.ui.kit.Group
import app.planner.ui.kit.Line
import app.planner.ui.kit.ScreenPadding
import app.planner.ui.kit.Secondary
import app.planner.ui.kit.ToggleLine
import app.planner.ui.theme.LocalGlass
import app.planner.ui.theme.c

/** The pages behind Settings. */
enum class SettingsSection(val title: String) {
    REMINDERS("Reminders"), APPEARANCE("Appearance"), PHONE("Phone setup"), HOME("Home screen"), DATA("Backup and restore"), ABOUT("About"),
}

/** What Android must allow for reminders to arrive on time. Each one opens Android's own pop-up or page. */
object PhoneSetup {
    fun notificationsOk(ctx: Context) =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun exactOk(ctx: Context) = Build.VERSION.SDK_INT < 31 || ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    fun batteryOk(ctx: Context) = ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)

    /** Android's "Let Planner always run in the background?" pop-up. Phones like OnePlus delay alarms without it. */
    @SuppressLint("BatteryLife")
    fun askBattery(ctx: Context) {
        runCatching { ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}"))) }
            .onFailure { ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
    }

    /** After two "Don't allow" answers Android stops showing the pop-up, so the app's notification page is the way back. */
    fun openNotificationSettings(ctx: Context) {
        ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
    }

    fun everythingOk(ctx: Context) = notificationsOk(ctx) && exactOk(ctx) && batteryOk(ctx)
}

/** How many timetables you have, by name. Show or hide each on Today; add, rename, delete. */
@Composable
fun TimetablesScreen(s: AppState, repo: Repo, nav: Nav) {
    val g = LocalGlass.current
    var adding by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            AppBar("Timetables", Glyph.BACK, "Back", { nav.back() }, right = { GlyphButton(Glyph.PLUS, "Add a timetable", filled = true) { adding = true } })
        }
        item {
            Group(footer = "Classes count attendance, so this one stays. Edit it, or import a new one, any time. A new semester keeps it too.") {
                Line(
                    "${s.semesterName} classes", "Counts attendance · ${s.subjects.count { it.counted }} subjects",
                    leading = { Dot(g.accent.c) }, onClick = { nav.go(Route.Editor) },
                )
                Divider()
                Line("Special days", "Holidays, exams, working Saturdays", value = "${s.specials.size}", onClick = { nav.go(Route.Specials()) })
                Divider()
                Line("Import from a PDF or photo", "Replaces the class timetable after you check it", onClick = { nav.go(Route.Import) })
            }
        }
        if (LabBatch.applies(s)) item {
            Secondary("Lab batch")
            Space(6.dp)
            Segmented(LabBatch.batches.map<Int, Pair<Int?, String>> { it to "Batch $it" }, s.prefs.labBatch) { b ->
                if (b != null) repo.update("Batch $b: ${LabBatch.describe(s, b)}", reconcile = true) { LabBatch.set(it, b) }
            }
            Space(4.dp)
            Secondary(
                s.prefs.labBatch?.let { LabBatch.describe(s, it) + ". Switching keeps every mark on the day you made it." }
                    ?: "Pick your batch so each lab shows on the right day.",
            )
        }
        s.mess?.let { m ->
            item {
                Group {
                    Line("Mess", "${m.times.size} meals, Sunday and holiday times", leading = { Dot(g.warn.c) }, onClick = { nav.go(Route.Mess) })
                    Divider()
                    ToggleLine("Show the mess on Today", null, m.shown) { on -> repo.update { st -> st.copy(mess = st.mess?.copy(shown = on)) } }
                }
            }
        }
        for (r in s.routines) item(key = r.id) {
            Group {
                val rows = Routines.items(s, r.id)
                Line(r.name, if (rows.isEmpty()) "Empty. Tap to add times" else rows.joinToString(" · ") { whenText(it).ifBlank { it.title } }, leading = { Dot(g.accentText.c) }, onClick = { nav.go(Route.RoutinePage(r.id)) })
                Divider()
                ToggleLine("Show ${r.name} on Today", null, r.shown) { on -> repo.update { Routines.show(it, r.id, on) } }
            }
        }
        item { Button("Add a timetable", modifier = Modifier, kind = ButtonKind.TINTED) { adding = true } }
        item { Secondary("For gym, sports or study hours. Its times show on Today, folded into one line.") }
    }
    if (adding) NameDialog("New timetable", "", { adding = false }) { n ->
        repo.update("Added $n") { Routines.add(it, n).second }
        adding = false
    }
}

/** One named timetable: its times, rename, delete. */
@Composable
fun RoutineScreen(id: Long, s: AppState, repo: Repo, nav: Nav) {
    val r = s.routines.firstOrNull { it.id == id } ?: run { nav.back(); return }
    var editing by remember { mutableStateOf<Item?>(null) }
    var adding by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    val rows = Routines.items(s, id)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { AppBar(r.name, Glyph.BACK, "Back", { nav.back() }, right = { GlyphButton(Glyph.PLUS, "Add a time", filled = true) { adding = true } }) }
        item {
            Group {
                if (rows.isEmpty()) Line("No times yet", "Tap + to add one, like Gym, Mon Wed Fri at 6 pm")
                rows.forEachIndexed { i, it ->
                    if (i > 0) Divider()
                    Line(it.title, whenText(it), onClick = { editing = it })
                }
            }
        }
        item {
            Group {
                Line("Rename", onClick = { renaming = true })
                Divider()
                Line("Delete ${r.name}", "Removes its times too. You can undo right after.", titleColor = LocalGlass.current.badText.c, onClick = {
                    repo.update("Deleted ${r.name}") { Routines.remove(it, id) }
                    nav.back()
                })
            }
        }
    }
    if (adding) ItemSheet(s, repo, null, kind = app.planner.core.ItemKind.EVENT, routineId = id) { adding = false }
    editing?.let { ItemSheet(s, repo, it, routineId = id) { editing = null } }
    if (renaming) NameDialog("Rename", r.name, { renaming = false }) { n -> repo.update("Renamed") { Routines.rename(it, id, n) }; renaming = false }
}
