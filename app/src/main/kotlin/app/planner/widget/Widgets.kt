package app.planner.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import app.planner.MainActivity
import app.planner.R
import app.planner.core.Agenda
import app.planner.core.ahead
import app.planner.core.upcoming
import app.planner.core.AppState
import app.planner.core.Copy
import app.planner.core.Entry
import app.planner.data.Repo
import app.planner.ui.Fmt
import app.planner.ui.pct
import java.time.LocalDateTime

/** Plain RemoteViews widgets: tiny, no extra library. Each one opens its matching screen. */
abstract class Widget(private val screen: String) : AppWidgetProvider() {
    abstract fun fill(v: RemoteViews, s: AppState, now: LocalDateTime)

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val s = Repo.get(ctx).now
        val now = LocalDateTime.now()
        for (id in ids) {
            val v = RemoteViews(ctx.packageName, R.layout.widget_card)
            fill(v, s, now)
            v.setOnClickPendingIntent(R.id.root, openIntent(ctx, screen))
            mgr.updateAppWidget(id, v)
        }
    }

    companion object {
        fun openIntent(ctx: Context, screen: String): PendingIntent = PendingIntent.getActivity(
            ctx, screen.hashCode(),
            Intent(ctx, MainActivity::class.java).putExtra(MainActivity.OPEN, screen).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        /**
         * Asks the home screen to add the full Planner page widget (Android shows its own pop-up).
         * False when this home screen can't do that; the caller then shows the manual steps.
         */
        fun pinPage(ctx: Context): Boolean {
            val mgr = AppWidgetManager.getInstance(ctx)
            return mgr.isRequestPinAppWidgetSupported && mgr.requestPinAppWidget(ComponentName(ctx, PageWidget::class.java), null, null)
        }

        /** How many full Planner page widgets are on the home screen. */
        fun pagesPlaced(ctx: Context): Int = AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, PageWidget::class.java)).size

        /** Redraws every placed widget (after any change, and when a reminder fires). */
        fun refresh(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            for (cls in listOf(NextWidget::class.java, AttendanceWidget::class.java, TodayWidget::class.java, PageWidget::class.java)) {
                val ids = mgr.getAppWidgetIds(ComponentName(ctx, cls))
                if (ids.isNotEmpty()) ctx.sendBroadcast(Intent(ctx, cls).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids))
            }
        }
    }
}

class NextWidget : Widget("today") {
    override fun fill(v: RemoteViews, s: AppState, now: LocalDateTime) {
        val (cur, next) = Agenda.nowAndNext(s, now)
        val up = Agenda.upcoming(s, now)
        v.setTextViewText(R.id.label, if (cur != null) "NOW" else "NEXT CLASS")
        val title = cur?.title ?: up?.second?.title ?: "No classes this week"
        val upText = up?.let { (d, e) -> "${Fmt.relative(d, now.toLocalDate())}, ${Fmt.timeA(e.start!!)}" }
        v.setTextViewText(R.id.main, title)
        v.setTextViewText(R.id.sub, when {
            cur != null -> "Until ${Fmt.timeA(cur.end!!)}" + (next?.let { "\nThen ${it.title} at ${Fmt.timeA(it.start!!)}" } ?: "")
            upText != null -> upText
            else -> ""
        })
        v.setContentDescription(R.id.root, (if (cur != null) "Now: $title" else "Next: $title" + (upText?.let { ", $it" } ?: "")) + ". Opens Today")
    }
}

class AttendanceWidget : Widget("attendance") {
    override fun fill(v: RemoteViews, s: AppState, now: LocalDateTime) {
        val st = s.book.totalStatus()
        val unmarked = s.sessions.count { it.mark == null }
        v.setTextViewText(R.id.label, "ATTENDANCE")
        v.setTextViewText(R.id.main, pct(st))
        v.setTextViewText(R.id.sub, Copy.status(st, s.prefs.attendance.target) + if (unmarked > 0) "\n$unmarked not marked" else "")
        v.setContentDescription(R.id.root, "Attendance ${pct(st)}. ${Copy.status(st, s.prefs.attendance.target)}. Opens Attendance")
    }
}

class TodayWidget : Widget("today") {
    override fun fill(v: RemoteViews, s: AppState, now: LocalDateTime) {
        val (day, all) = Agenda.ahead(s, now)
        val rows = all.take(6)
        val word = if (day == now.toLocalDate()) "TODAY" else "TOMORROW"
        v.setTextViewText(R.id.label, "$word · ${Fmt.dayShort(day).uppercase()}")
        v.setTextViewText(R.id.main, rows.firstOrNull()?.title ?: "Nothing planned")
        v.setTextViewText(R.id.sub, rows.drop(1).joinToString("\n") { "${it.start?.let(Fmt::time) ?: ""}  ${it.title}" }.let { rest ->
            rows.firstOrNull()?.start?.let { "At ${Fmt.timeA(it)}" + if (rest.isNotBlank()) "\n$rest" else "" } ?: rest
        })
        v.setContentDescription(R.id.root, word.lowercase().replaceFirstChar { it.uppercase() } + ": " + rows.joinToString(", ") { "${it.title} at ${it.start?.let(Fmt::timeA) ?: "any time"}" } + ". Opens Today")
    }
}

/**
 * Full-page widget for the leftmost home screen, so any launcher gets a Planner page
 * (the launcher's own swipe-left page is closed to other apps). Cards follow the swipe-left page layout.
 * Android 12+ scrolls them in a list; older phones get a plain column.
 */
class PageWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val s = Repo.get(ctx).now
        val now = LocalDateTime.now()
        val rows = PageCards.rows(s, now)
        for (id in ids) {
            val v = RemoteViews(ctx.packageName, R.layout.widget_page)
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                v.setViewVisibility(R.id.list, android.view.View.VISIBLE)
                val items = RemoteViews.RemoteCollectionItems.Builder().setViewTypeCount(3).setHasStableIds(true)
                rows.forEachIndexed { i, r -> items.addItem(i.toLong(), row(ctx, r) { c, tall -> card(ctx, c, tall).also { it.setOnClickFillInIntent(R.id.root, Intent().putExtra(MainActivity.OPEN, c.screen)) } }) }
                v.setRemoteAdapter(R.id.list, items.build())
                // Fill-in intents need a mutable template; it can only open Planner's own screen.
                v.setPendingIntentTemplate(
                    R.id.list,
                    PendingIntent.getActivity(
                        ctx, 7001,
                        Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
                    ),
                )
            } else {
                v.setViewVisibility(R.id.cards, android.view.View.VISIBLE)
                v.removeAllViews(R.id.cards)
                for (r in rows.take(4)) v.addView(R.id.cards, row(ctx, r) { c, tall -> card(ctx, c, tall).also { it.setOnClickPendingIntent(R.id.root, Widget.openIntent(ctx, c.screen)) } })
            }
            mgr.updateAppWidget(id, v)
        }
    }

    /** One row: a full-width card, or two columns of half cards, exactly as on the swipe-left page. */
    private fun row(ctx: Context, r: PageRow, card: (PageCard, Boolean) -> RemoteViews): RemoteViews = when (r) {
        is PageRow.Full -> card(r.card, r.tall)
        is PageRow.Columns -> RemoteViews(ctx.packageName, R.layout.widget_page_row).apply {
            r.left.forEach { (c, tall) -> addView(R.id.left, card(c, tall)) }
            r.right.forEach { (c, tall) -> addView(R.id.right, card(c, tall)) }
        }
    }

    private fun card(ctx: Context, c: PageCard, tall: Boolean) = RemoteViews(ctx.packageName, if (tall) R.layout.widget_page_item_tall else R.layout.widget_page_item).apply {
        setTextViewText(R.id.label, c.label)
        setTextViewText(R.id.main, c.main)
        setTextViewText(R.id.sub, c.sub)
        setViewVisibility(R.id.main, if (c.main.isBlank()) android.view.View.GONE else android.view.View.VISIBLE)
        setViewVisibility(R.id.sub, if (c.sub.isBlank()) android.view.View.GONE else android.view.View.VISIBLE)
        setContentDescription(R.id.root, c.speech)
    }
}
