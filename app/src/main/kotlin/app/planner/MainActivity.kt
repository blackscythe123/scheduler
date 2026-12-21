package app.planner

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.planner.data.Repo
import app.planner.ui.App
import app.planner.ui.Nav
import app.planner.ui.Route

class MainActivity : ComponentActivity() {
    private val nav = Nav(Route.Today)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        open(intent)
        setContent { App(Repo.get(this), nav) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        open(intent)
    }

    override fun onResume() {
        super.onResume()
        // Classes held since the app was last open appear unmarked.
        Repo.get(this).refresh()
    }

    /** Widgets, notifications and the swipe-left page open a screen by name. */
    private fun open(i: Intent?) {
        val r = Route.of(i?.getStringExtra(OPEN)) ?: return
        val tab = when (r) { is Route.Subject, Route.CatchUp, Route.Mess, Route.Feed, is Route.Thoughts -> null; else -> r }
        if (tab != null) nav.go(tab) else { nav.go(if (r is Route.Thoughts) Route.Plan else Route.Today); if (r !is Route.Thoughts) nav.go(r) else nav.stack[0] = r }
        i?.removeExtra(OPEN)
    }

    companion object { const val OPEN = "open" }
}
