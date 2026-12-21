package app.planner

import android.app.Application
import app.planner.data.Repo
import app.planner.notify.Alarms
import app.planner.widget.Widget

class PlannerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Alarms.channels(this)
        val repo = Repo.get(this)
        // Every change re-arms the next reminder and redraws widgets.
        repo.onChange { ctx -> Alarms.schedule(ctx); Widget.refresh(ctx) }
        Alarms.schedule(this)
    }
}
