package app.planner.ui

import app.planner.ui.kit.AppBar
import app.planner.ui.kit.Glyph

import android.Manifest
import android.app.AlarmManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import app.planner.core.AppState
import app.planner.widget.Widget
import app.planner.core.AttendanceRule
import app.planner.core.Codec
import app.planner.core.Loaded
import app.planner.core.Copy
import app.planner.core.Meal
import app.planner.core.Seed
import app.planner.core.ThemeChoice
import app.planner.core.Words
import app.planner.data.Repo
import app.planner.ui.kit.Divider
import app.planner.ui.kit.GlyphTap
import app.planner.ui.kit.Group
import app.planner.ui.kit.LargeTitle
import app.planner.ui.kit.Line
import app.planner.ui.kit.ScreenPadding
import app.planner.ui.kit.Secondary
import app.planner.ui.kit.Segmented
import app.planner.ui.kit.Space
import app.planner.ui.kit.Stepper
import app.planner.ui.kit.T
import app.planner.ui.kit.ToggleLine
import app.planner.ui.theme.LocalGlass
import app.planner.ui.theme.Type
import app.planner.ui.theme.c
import java.time.DayOfWeek
import java.time.LocalDate

@Composable
fun SettingsScreen(s: AppState, repo: Repo, nav: Nav, section: SettingsSection?) {
    val ctx = LocalContext.current
    val g = LocalGlass.current
    val p = s.prefs
    var pick by remember { mutableStateOf<String?>(null) }
    var confirmReset by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var notifTick by remember { mutableIntStateOf(0) }
    val notifOk = remember(notifTick) {
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }
    val exactOk = remember(notifTick) {
        Build.VERSION.SDK_INT < 31 || ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    }
    val openOk = remember(notifTick) { app.planner.feed.canOpenApp(ctx) }
    // Re-check permissions when coming back from the system settings.
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) notifTick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    var asked by remember { mutableStateOf(false) }
    val askNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notifTick++ }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching {
            ctx.contentResolver.openOutputStream(uri)!!.use { it.write(repo.export().toByteArray()) }
        }.onSuccess { message = "Backup saved." }.onFailure { message = "Could not save the backup." }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val l = runCatching { ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() } }.getOrNull()?.let(Codec::load)
            when (l) {
                is Loaded.Ok -> repo.replace(l.state, "Backup restored")
                is Loaded.TooNew -> message = "That backup is from a newer version of Planner. Update Planner first. Nothing was changed."
                else -> message = "That file is not a Planner backup. Nothing was changed."
            }
        }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = ScreenPadding) {
        item { AppBar(section?.title ?: "Settings", Glyph.BACK, "Back", { nav.back() }) }
        if (section == null) item {
            val phoneOk = notifOk && exactOk && PhoneSetup.batteryOk(ctx)
            Group {
                Line("Reminders", "${if (p.remindBefore == 0) "Off" else "${p.remindBefore} min before"} · check-in ${p.checkIn?.let { Fmt.timeA(it) } ?: "off"}", onClick = { nav.go(Route.SettingsPage(SettingsSection.REMINDERS)) })
                Divider()
                Line("Appearance", Words.theme(p.theme), onClick = { nav.go(Route.SettingsPage(SettingsSection.APPEARANCE)) })
                Divider()
                Line("Phone setup", if (phoneOk) "All set" else "Needs a tap", titleColor = if (phoneOk) null else g.badText.c, onClick = { nav.go(Route.SettingsPage(SettingsSection.PHONE)) })
                Divider()
                Line("Home screen", if (Widget.pagesPlaced(ctx) > 0) "Planner page added" else "Add the Planner page", onClick = { nav.go(Route.SettingsPage(SettingsSection.HOME)) })
                Divider()
                Line("Backup and restore", "Everything stays on this phone", onClick = { nav.go(Route.SettingsPage(SettingsSection.DATA)) })
                Divider()
                Line("About", "Version ${app.planner.BuildConfig.VERSION_NAME}", onClick = { nav.go(Route.SettingsPage(SettingsSection.ABOUT)) })
            }
        }
        if (section == SettingsSection.PHONE) item {
            val batteryOk = remember(notifTick) { PhoneSetup.batteryOk(ctx) }
            Group(footer = "Each row opens Android's own pop-up or page. If you said no twice, Android stops asking, so the row opens Planner's notification page instead.") {
                Line(
                    "Notifications", if (notifOk) "Allowed" else "Off. Class reminders and the check-in can't reach you",
                    titleColor = if (notifOk) null else g.badText.c, chevron = !notifOk,
                    onClick = if (notifOk) null else ({
                        val act = ctx as? android.app.Activity
                        if (Build.VERSION.SDK_INT >= 33 && act != null && (!asked || act.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))) {
                            asked = true; askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else PhoneSetup.openNotificationSettings(ctx)
                    }),
                )
                Divider()
                Line(
                    "Battery", if (batteryOk) "Allowed to run in the background" else "OnePlus and others may delay reminders. Tap to allow",
                    titleColor = if (batteryOk) null else g.badText.c, chevron = !batteryOk,
                    onClick = if (batteryOk) null else ({ PhoneSetup.askBattery(ctx) }),
                )
                Divider()
                Line(
                    "Exact reminders", if (exactOk) "On time" else "May be a few minutes late. Tap to allow",
                    titleColor = if (exactOk) null else g.badText.c, chevron = !exactOk,
                    onClick = if (exactOk) null else ({ ctx.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}"))) }),
                )
            }
        }
        if (section == SettingsSection.ABOUT) item {
            Group(footer = "Offline, no account, no internet permission. Your data never leaves this phone unless you save a backup.") {
                Line("Planner", value = app.planner.BuildConfig.VERSION_NAME)
                Divider()
                Line("Walkthrough", "Start date, timetable, rule and reminders again", onClick = { nav.go(Route.Walkthrough) })
            }
        }
        if (section == SettingsSection.APPEARANCE) item {
            Group("Appearance") {
                Box(Modifier.padding(12.dp)) {
                    Segmented(ThemeChoice.entries.map { it to Words.theme(it) }, p.theme) { t -> repo.update { it.copy(prefs = it.prefs.copy(theme = t)) } }
                }
            }
        }
        if (section == SettingsSection.REMINDERS) item {
            Group("Notifications", footer = "Nothing rings during quiet hours. The check-in only comes on days with classes.") {
                Box(Modifier.padding(12.dp)) {
                    androidx.compose.foundation.layout.Column {
                        Secondary("Remind before each class")
                        Space(6.dp)
                        Segmented(listOf(0 to "Off", 5 to "5 min", 10 to "10 min", 15 to "15 min", 30 to "30 min"), p.remindBefore) { m ->
                            repo.update { it.copy(prefs = it.prefs.copy(remindBefore = m)) }
                        }
                    }
                }
                Divider()
                ToggleLine("Daily attendance check-in", p.checkIn?.let { "At ${Fmt.timeA(it)}" } ?: "Off", p.checkIn != null) { on ->
                    repo.update { it.copy(prefs = it.prefs.copy(checkIn = if (on) java.time.LocalTime.of(20, 30) else null)) }
                }
                if (p.checkIn != null) {
                    Divider()
                    Line("Check-in time", value = Fmt.timeA(p.checkIn!!), onClick = { pick = "checkin" })
                }
                Divider()
                ToggleLine("Meal reminders", "When the mess opens", p.mealReminders) { on -> repo.update { it.copy(prefs = it.prefs.copy(mealReminders = on)) } }
                Divider()
                Line("Quiet from", value = Fmt.timeA(p.quietFrom), onClick = { pick = "qf" })
                Divider()
                Line("Quiet until", value = Fmt.timeA(p.quietTo), onClick = { pick = "qt" })
            }
        }
        if (section == SettingsSection.HOME) item {
            Group("Home screen", footer = "The Planner page shows your cards in the layout you arranged, on any home screen.") {
                val placed = remember { Widget.pagesPlaced(ctx) }
                Line(
                    "Add the Planner page",
                    if (placed > 0) "Already on your home screen. Tap to add another" else "Your cards as a full home screen page",
                    onClick = {
                        if (!Widget.pinPage(ctx)) message = "This home screen can\u2019t add it for you. Long-press an empty spot on your home screen, tap Widgets, find Planner, and drag Planner page onto a page."
                    },
                )
                Divider()
                Line("Arrange the page", "Grid or free layout, presets, card sizes", onClick = { nav.go(Route.Feed) })
                Divider()
                if (openOk) Line("Open Planner from this page", "Allowed. Tapping a card opens its screen")
                else Line("Open Planner from this page", "Tap, then allow Display over other apps for Planner. Android needs this for cards to open the app", onClick = {
                    ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")))
                })
            }
            Space(16.dp)
            val edgeOn = remember(notifTick) { app.planner.feed.EdgeService.isOn(ctx) }
            Group(
                "Edge swipe",
                footer = "For home screens like OnePlus, whose left page takes no apps. Turn on \"Planner edge swipe\" in Android's Accessibility page. " +
                    "If Android says it is a restricted setting, open Planner's App info, tap the three dots at the top, choose Allow restricted settings, then try again.",
            ) {
                Line(
                    "Swipe in from the left edge", if (edgeOn) "On. Swipe right from the middle of the left edge on your home screen" else "Off. Tap to turn it on in Accessibility",
                    onClick = { app.planner.feed.EdgeService.openSettings(ctx) },
                )
            }
        }
        if (section == SettingsSection.DATA) item {
            Group("Your data", footer = "Everything stays on this phone. A backup is one file you can keep anywhere.") {
                Line("Save a backup", onClick = { export.launch("planner-backup-${LocalDate.now()}.json") })
                Divider()
                Line("Restore a backup", onClick = { restore.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) })
                Divider()
                Line("Start over", "Back to the sample timetable. You can undo right after.", titleColor = g.badText.c, onClick = { confirmReset = true })
            }
        }
    }
    when (pick) {
        "checkin" -> TimeDialog(p.checkIn ?: java.time.LocalTime.of(20, 30), { pick = null }) { t -> repo.update { it.copy(prefs = it.prefs.copy(checkIn = t)) }; pick = null }
        "qf" -> TimeDialog(p.quietFrom, { pick = null }) { t -> repo.update { it.copy(prefs = it.prefs.copy(quietFrom = t)) }; pick = null }
        "qt" -> TimeDialog(p.quietTo, { pick = null }) { t -> repo.update { it.copy(prefs = it.prefs.copy(quietTo = t)) }; pick = null }
    }
    if (confirmReset) AlertDialog(
        onDismissRequest = { confirmReset = false },
        title = { T("Start over?", Type.title) },
        text = { T("Your attendance, tasks and changes will be replaced with the sample timetable. Save a backup first if you may want them.", Type.body) },
        confirmButton = { TextButton({ repo.replace(Seed.state(), "Started over"); confirmReset = false }) { T("Start over", Type.bodyStrong, g.badText.c) } },
        dismissButton = { TextButton({ confirmReset = false }) { T("Cancel", Type.body, g.accentText.c) } },
        containerColor = g.card.c,
    )
    message?.let { m ->
        AlertDialog(
            onDismissRequest = { message = null }, text = { T(m, Type.body) },
            confirmButton = { TextButton({ message = null }) { T("OK", Type.bodyStrong, g.accentText.c) } }, containerColor = g.card.c,
        )
    }
}

@Composable
fun MessScreen(s: AppState, repo: Repo, nav: Nav) {
    val g = LocalGlass.current
    val menu = s.mess
    var dayName by rememberSaveable { mutableStateOf(LocalDate.now().dayOfWeek.name) }
    val day = DayOfWeek.valueOf(dayName)
    var editing by remember { mutableStateOf<Meal?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = ScreenPadding) {
        item {
            GlyphTap("‹", "Back") { nav.back() }
            LargeTitle("Mess", Fmt.dowLong(day))
            Segmented(DayOfWeek.entries.map { it to Fmt.dow(it).take(2) }, day) { dayName = it.name }
        }
        if (menu == null) item { Secondary("No menu yet.") } else for (t in menu.times) item {
            val holiday = day == DayOfWeek.SUNDAY
            Group(Words.meal(t.meal) + " · " + Fmt.timeA(if (holiday) t.holidayStart else t.start) + " to " + Fmt.timeA(if (holiday) t.holidayEnd else t.end)) {
                Line(menu.dish(day, t.meal).ifBlank { "Not set" }, label = "${Words.meal(t.meal)}: ${menu.dish(day, t.meal)}. Edit", onClick = { editing = t.meal })
            }
        }
        item { Secondary("Sunday timings also apply on holidays you mark in Special days.", Modifier.padding(horizontal = 16.dp)) }
    }
    editing?.let { meal ->
        var text by remember(meal, day) { mutableStateOf(menu?.dish(day, meal).orEmpty()) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { T("${Words.meal(meal)}, ${Fmt.dowLong(day)}", Type.title) },
            text = { TextInput(text, "What is served", singleLine = false) { text = it } },
            confirmButton = {
                TextButton({
                    repo.update("Menu updated") { st ->
                        val m = st.mess ?: return@update st
                        val dayMenu = (m.menu[day] ?: emptyMap()) + (meal to text.trim())
                        st.copy(mess = m.copy(menu = m.menu + (day to dayMenu)))
                    }
                    editing = null
                }) { T("Save", Type.bodyStrong, g.accentText.c) }
            },
            dismissButton = { TextButton({ editing = null }) { T("Cancel", Type.body, g.accentText.c) } },
            containerColor = g.card.c,
        )
    }
}

