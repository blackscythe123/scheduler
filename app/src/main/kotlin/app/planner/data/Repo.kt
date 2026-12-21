package app.planner.data

import android.content.Context
import app.planner.core.AppState
import app.planner.core.Codec
import app.planner.core.Loaded
import app.planner.core.Seed
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.time.LocalDateTime
import java.util.concurrent.Executors

/**
 * The app's one source of truth: everything lives in a single JSON file in private storage.
 * Writes go to a temp file then rename, so a crash mid-write never leaves half a file.
 * A file that can't be read is moved aside (never overwritten) and the user is told.
 */
class Repo private constructor(private val ctx: Context) {
    private val file = File(ctx.filesDir, "planner.json")
    private val writer = Executors.newSingleThreadExecutor()
    private val listeners = mutableListOf<(Context) -> Unit>()

    /** Set when the saved file could not be read; the broken copy is kept next to it. */
    private val _problem = MutableStateFlow<String?>(null)
    val problemFlow: StateFlow<String?> = _problem.asStateFlow()
    fun clearProblem() { _problem.value = null }

    private val _stateInit = load()
    private val _state = MutableStateFlow(_stateInit)
    val state: StateFlow<AppState> = _state.asStateFlow()

    data class Undo(val label: String, val before: AppState)

    private val _undo = MutableStateFlow<Undo?>(null)
    val undo: StateFlow<Undo?> = _undo.asStateFlow()

    val now: AppState get() = _state.value

    /** True when the saved file came from a newer Planner: nothing is written, so it is never damaged. */
    @Volatile private var readOnly = false

    private fun load(): AppState {
        if (!file.exists()) return Seed.state()
        val text = runCatching { file.readText() }.getOrElse { e ->
            return setAside("Your saved data could not be opened (${e.message}).")
        }
        return when (val l = Codec.load(text)) {
            is Loaded.Ok -> {
                // Before the first save in a new format, keep the original untouched next to it.
                if (l.from != null) File(ctx.filesDir, "planner.v${l.from}.json").let { if (!it.exists()) it.writeText(text) }
                l.state
            }
            is Loaded.TooNew -> {
                readOnly = true
                _problem.value = Codec.why(l) + " Nothing will be saved until then, so your data stays safe."
                Seed.state()
            }
            is Loaded.Broken -> setAside(Codec.why(l)!!)
        }
    }

    private fun setAside(why: String): AppState {
        val aside = File(ctx.filesDir, "planner-unreadable-${System.currentTimeMillis()}.json")
        file.renameTo(aside)
        _problem.value = "$why The damaged file is kept aside, in case you need it."
        return Seed.state()
    }

    /**
     * Applies a change. With a [label], the change can be undone from the toast.
     * With [reconcile], attendance records are brought in line with the timetable afterwards.
     */
    fun update(label: String? = null, reconcile: Boolean = false, f: (AppState) -> AppState) {
        synchronized(this) {
            val before = _state.value
            var after = f(before)
            if (reconcile) after = after.reconciled(LocalDateTime.now())
            if (after == before) return
            _state.value = after
            _undo.value = label?.let { Undo(it, before) }
            save(after)
        }
        listeners.forEach { it(ctx) }
    }

    fun undoLast() {
        val u = _undo.value ?: return
        synchronized(this) {
            _state.value = u.before
            _undo.value = null
            save(u.before)
        }
        listeners.forEach { it(ctx) }
    }

    fun dismissUndo() { _undo.value = null }

    /** New classes since the app was last opened appear unmarked. */
    fun refresh() = update { it.reconciled(LocalDateTime.now()) }

    /** Replace everything (restore a backup). Undoable. */
    fun replace(s: AppState, label: String) = update(label, reconcile = true) { s }

    fun export(): String = Codec.encode(_state.value)

    fun onChange(l: (Context) -> Unit) { listeners += l }

    /** Yesterday's (or an earlier day's) copy of the save file, made before the first save of each day. */
    private val backup = File(ctx.filesDir, "planner.backup.json")

    /** The daily copy, if it can be read. Offered when the save file is damaged. */
    fun dailyBackup(): AppState? = backup.takeIf { it.exists() }?.let { runCatching { it.readText() }.getOrNull() }?.let(Codec::decode)

    fun restoreDailyBackup(): Boolean {
        val b = dailyBackup() ?: return false
        replace(b, "Daily backup restored")
        clearProblem()
        return true
    }

    private fun save(s: AppState) {
        if (readOnly) return
        val text = Codec.encode(s)
        writer.execute {
            val last = if (backup.exists()) java.time.Instant.ofEpochMilli(backup.lastModified()).atZone(java.time.ZoneId.systemDefault()).toLocalDate() else null
            if (file.exists() && app.planner.core.DailyCopy.due(last, java.time.LocalDate.now()) && Codec.decode(runCatching { file.readText() }.getOrDefault("")) != null) {
                runCatching { file.copyTo(backup, overwrite = true) }
            }
            val tmp = File(file.parentFile, "planner.json.tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
        }
    }

    companion object {
        @Volatile private var instance: Repo? = null
        fun get(ctx: Context): Repo = instance ?: synchronized(this) {
            instance ?: Repo(ctx.applicationContext).also { instance = it }
        }
    }
}
