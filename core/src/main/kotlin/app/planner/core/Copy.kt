package app.planner.core

/** Every status sentence the app shows. Plain words, no dashes, no emoji (guarded by tools/copy_lint.py and CopyTest). */
object Copy {
    fun status(s: Status, target: Int): String = when (s.tone) {
        Tone.NO_CLASSES -> "No classes yet"
        Tone.BELOW -> "Attend the next ${s.mustAttend} in a row to get back to $target%"
        Tone.ON_THE_LINE -> "On the line. Don't miss the next one"
        Tone.SAFE -> if (s.fromTotal) "Counts toward your total. ${s.canMiss} ${plural(s.canMiss, "miss", "misses")} left overall"
        else "Safe to miss ${s.canMiss} more"
    }

    fun short(s: Status): String = when (s.tone) {
        Tone.NO_CLASSES -> "No classes"
        Tone.BELOW -> "Attend ${s.mustAttend}"
        Tone.ON_THE_LINE -> "On the line"
        Tone.SAFE -> "Can miss ${s.canMiss}"
    }

    fun labUnits(n: Int) = "A 3-period lab counts as $n ${plural(n, "class", "classes")}"

    private fun plural(n: Int, one: String, many: String) = if (n == 1) one else many
}
