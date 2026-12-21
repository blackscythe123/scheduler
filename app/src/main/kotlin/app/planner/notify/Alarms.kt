package app.planner.notify

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.planner.MainActivity
import app.planner.R
import app.planner.core.Mark
import app.planner.core.Reminder
import app.planner.core.Reminders
import app.planner.data.Repo
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Only the next reminder is ever scheduled. When it fires, everything due is shown and the
 * following one is scheduled. Any change to the data reschedules, so edits take effect at once.
 */
object Alarms {
    private const val PREFS = "alarms"
    const val CH_CLASS = "classes"
    const val CH_CHECKIN = "checkin"
    const val CH_PLAN = "plan"

    fun channels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_CLASS, "Class reminders", NotificationManager.IMPORTANCE_HIGH).apply { description = "Before each class" })
        nm.createNotificationChannel(NotificationChannel(CH_CHECKIN, "Attendance check-in", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Once a day, to mark attendance" })
        nm.createNotificationChannel(NotificationChannel(CH_PLAN, "Tasks, events and meals", NotificationManager.IMPORTANCE_DEFAULT))
    }

    private const val ARMED = "armed"
    private const val SHOWN = "shown"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, 0)
    private fun armed(ctx: Context) = prefs(ctx).getString(ARMED, null)?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
    private fun shown(ctx: Context): Set<String> = prefs(ctx).getStringSet(SHOWN, emptySet()) ?: emptySet()

    private fun intent(ctx: Context) = PendingIntent.getBroadcast(
        ctx, 1, Intent(ctx, AlarmReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val now = LocalDateTime.now()
        val shown = shown(ctx)
        // The next reminder not yet shown (one due this very second still counts).
        val next = Reminders.between(Repo.get(ctx).now, now.minusSeconds(30), now.plusDays(8)).firstOrNull { it.key !in shown }
        val pi = intent(ctx)
        if (next == null) { am.cancel(pi); prefs(ctx).edit().remove(ARMED).apply(); return }
        prefs(ctx).edit().putString(ARMED, next.at.toString()).apply()
        val at = next.at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    /** Shows everything due since the last run (at most an hour back, so nothing stale floods in). */
    fun fire(ctx: Context) {
        val repo = Repo.get(ctx)
        repo.refresh()
        val now = LocalDateTime.now()
        val due = Reminders.dueOnWake(repo.now, now, armed(ctx), shown(ctx))
        // Remember what was shown (keys carry the date, so keep only the recent ones).
        val keep = (shown(ctx) + due.map { it.key }).toList().takeLast(200).toSet()
        prefs(ctx).edit().putStringSet(SHOWN, keep).apply()
        due.forEach { show(ctx, it) }
        schedule(ctx)
    }

    private fun open(ctx: Context, screen: String, code: Int) = PendingIntent.getActivity(
        ctx, code, Intent(ctx, MainActivity::class.java).putExtra(MainActivity.OPEN, screen).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun show(ctx: Context, r: Reminder) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = NotificationManagerCompat.from(ctx)
        val b = when (r.kind) {
            Reminder.Kind.CHECK_IN -> {
                val st = Repo.get(ctx).now
                val n = st.sessions.count { it.key.date == LocalDate.now() && it.mark == null }
                if (n == 0) return
                NotificationCompat.Builder(ctx, CH_CHECKIN)
                    .setContentTitle(r.title)
                    .setContentText("$n ${if (n == 1) "class" else "classes"} not marked yet")
                    .setContentIntent(open(ctx, "today", 10))
                    .addAction(0, "All present", PendingIntent.getBroadcast(
                        ctx, 11, Intent(ctx, ActionReceiver::class.java).setAction(ActionReceiver.ALL_PRESENT),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    ))
                    .addAction(0, "Review", open(ctx, "today", 12))
            }
            Reminder.Kind.CLASS -> NotificationCompat.Builder(ctx, CH_CLASS)
                .setContentTitle(r.title).setContentText(r.text).setContentIntent(open(ctx, "today", 20))
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
            Reminder.Kind.EVENT -> NotificationCompat.Builder(ctx, CH_PLAN)
                .setContentTitle(r.title).setContentText(r.text).setContentIntent(open(ctx, "plan", 30))
            Reminder.Kind.MEAL -> NotificationCompat.Builder(ctx, CH_PLAN)
                .setContentTitle(r.title).setContentText(r.text).setStyle(NotificationCompat.BigTextStyle().bigText(r.text))
                .setContentIntent(open(ctx, "mess", 40))
        }
        b.setSmallIcon(R.drawable.ic_notify).setAutoCancel(true)
        runCatching { nm.notify(r.key.hashCode(), b.build()) }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val p = goAsync()
        Thread { try { Alarms.fire(ctx) } finally { p.finish() } }.start()
    }
}

/** Re-arms the next reminder after a reboot, an app update, or a clock or time zone change. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action in ACTIONS) Alarms.schedule(ctx)
    }

    private companion object {
        val ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED, AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
        )
    }
}

class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != ALL_PRESENT) return
        val repo = Repo.get(ctx)
        val today = LocalDate.now()
        repo.update { st ->
            st.sessions.filter { it.key.date == today && it.mark == null }.fold(st) { a, s -> a.mark(s.key, Mark.PRESENT) }
        }
        NotificationManagerCompat.from(ctx).cancel(Reminder.checkInKey(today).hashCode())
    }

    companion object { const val ALL_PRESENT = "app.planner.ALL_PRESENT" }
}
