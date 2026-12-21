package app.planner.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalTime

/** The cards the swipe-left page and widgets can show. Each one opens its matching screen. */
enum class CardId(val id: String, val title: String) {
    NEXT("next", "Next class"),
    TODAY("today", "Today"),
    ATTENDANCE("attendance", "Attendance"),
    SUBJECTS("subjects", "Subjects"),
    CHECKIN("checkin", "Check-in"),
    MESS("mess", "Mess"),
    TASKS("tasks", "Tasks"),
    THOUGHTS("thoughts", "Thoughts"),
    WEEK("week", "This week");

    companion object { fun of(id: String) = entries.firstOrNull { it.id == id } }
}

object Presets {
    private fun g(vararg c: Pair<CardId, String>) = FeedPage.of(GridLayout(c.map { (id, size) -> GridCard(id.id, wide = 'w' in size, tall = 't' in size) }))

    val studentDay = g(CardId.NEXT to "w", CardId.ATTENDANCE to "", CardId.CHECKIN to "", CardId.TODAY to "wt", CardId.MESS to "w", CardId.TASKS to "")
    val focus = g(CardId.NEXT to "w", CardId.TASKS to "wt", CardId.THOUGHTS to "w")
    val attendance = g(CardId.ATTENDANCE to "w", CardId.SUBJECTS to "wt", CardId.CHECKIN to "w", CardId.NEXT to "w")
    val everything = g(
        CardId.NEXT to "w", CardId.ATTENDANCE to "", CardId.CHECKIN to "", CardId.TODAY to "wt", CardId.SUBJECTS to "wt",
        CardId.MESS to "w", CardId.TASKS to "", CardId.THOUGHTS to "", CardId.WEEK to "w",
    )

    val all = listOf("Student day" to studentDay, "Focus" to focus, "Attendance" to attendance, "Everything" to everything)
}

/** What reading a saved file gave: a state (maybe upgraded), a file from a newer app, or a broken file. */
sealed interface Loaded {
    /** [from] is the file's version when it had to be upgraded (keep a copy of the original first), else null. */
    data class Ok(val state: AppState, val from: Int?) : Loaded
    /** Written by a newer Planner. Never read it partly: that would drop what this version doesn't know. */
    data class TooNew(val version: Int) : Loaded
    data class Broken(val reason: String) : Loaded
}

/**
 * Reads and writes the one saved file. A file that can't be read is never overwritten silently.
 * Every file carries its version; older ones are upgraded step by step on the raw JSON before decoding.
 */
object Codec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
        classDiscriminator = "t"
    }

    fun encode(s: AppState): String = json.encodeToString(AppState.serializer(), s.copy(version = AppState.VERSION))

    /**
     * Upgrades from version n to n+1, on the raw JSON. Add one entry per version bump, never edit an old one.
     * 1 -> 2: new fields (semester name, past semesters, named timetables) all have defaults, so only the number changes.
     */
    private val steps: Map<Int, (JsonObject) -> JsonObject> = mapOf(
        1 to { o -> o },
    )

    fun load(text: String): Loaded {
        val obj = try { json.parseToJsonElement(text).jsonObject } catch (e: Exception) {
            return Loaded.Broken(e.message?.lineSequence()?.firstOrNull()?.take(160) ?: "not valid JSON")
        }
        val v = (obj["version"] as? JsonPrimitive)?.intOrNull ?: 1
        if (v > AppState.VERSION) return Loaded.TooNew(v)
        var o = obj
        for (n in v until AppState.VERSION) {
            val step = steps[n] ?: return Loaded.Broken("no upgrade from version $n")
            o = JsonObject(step(o) + ("version" to JsonPrimitive(n + 1)))
        }
        return try {
            Loaded.Ok(SeedFixes.apply(json.decodeFromJsonElement(AppState.serializer(), o)), if (v < AppState.VERSION) v else null)
        } catch (e: Exception) {
            Loaded.Broken(e.message?.lineSequence()?.firstOrNull()?.take(160) ?: "unexpected content")
        }
    }

    /** The state, or null when the text can't be used (tests and simple callers). */
    fun decode(text: String): AppState? = (load(text) as? Loaded.Ok)?.state

    /** Plain words for the user about a file that could not be used. */
    fun why(l: Loaded): String? = when (l) {
        is Loaded.Ok -> null
        is Loaded.TooNew -> "It was saved by a newer version of Planner (file version ${l.version}). Update Planner to open it."
        // The parser's reason stays in Loaded.Broken for debugging; the user only needs to know what happened.
        is Loaded.Broken -> "Part of your saved file is missing or damaged, so Planner could not open it."
    }
}

/** First install: the SSN class timetable and hostel mess menu, so the app is useful before any setup. */
object Seed {
    fun state(): AppState = AppState(subjects = Sample.subjects.values.toList(), week = Sample.week, mess = Mess.ssn)
}

object Mess {
    private fun t(s: String) = LocalTime.parse(s)

    /** From mess.jpeg (SSN Trust Gents Hostel, menu dated 08.06.26). */
    val ssn = MessMenu(
        times = listOf(
            MealTime(Meal.BREAKFAST, t("06:50"), t("07:50"), t("07:30"), t("09:00")),
            MealTime(Meal.LUNCH, t("11:40"), t("13:30"), t("12:00"), t("13:30")),
            MealTime(Meal.SNACKS, t("15:40"), t("17:00"), t("16:00"), t("17:00")),
            MealTime(Meal.DINNER, t("19:00"), t("20:30"), t("19:00"), t("20:30")),
        ),
        menu = mapOf(
            MONDAY to mapOf(
                Meal.BREAKFAST to "Poori, potato masala or chenna masala. Or bread and jam",
                Meal.LUNCH to "White rice, sambar, rasam, poriyal, kottu, egg thokku or potato 65, pappad, curd",
                Meal.SNACKS to "Veg cutlet, tea or milk",
                Meal.DINNER to "Uthappam, sambar, kara chutney, curd rice, banana",
            ),
            TUESDAY to mapOf(
                Meal.BREAKFAST to "Idly, sambar, chutney, medhu vadai. Or bread and jam",
                Meal.LUNCH to "White rice, sambar, rasam, potato poriyal, kootu, wheel chips, curd",
                Meal.SNACKS to "Boiled peanut, tea or milk",
                Meal.DINNER to "Chappathi, dhal makhani, white rice, rasam, pepper chicken masala or gobi manchurian, ice cream, banana",
            ),
            WEDNESDAY to mapOf(
                Meal.BREAKFAST to "Kal dosai, plain salna, coconut chutney. Or bread and jam",
                Meal.LUNCH to "Variety rice (sambar rice and lemon rice), white rice, rasam, poriyal, kootu, wheel chips, curd",
                Meal.SNACKS to "Samosa, sauce, tea or milk",
                Meal.DINNER to "Jeera rice, mixed veg masala or rajma, white rice, rasam, egg masala or potato 65, banana",
            ),
            THURSDAY to mapOf(
                Meal.BREAKFAST to "Idly, vadacurry, peanut chutney. Or bread and jam",
                Meal.LUNCH to "White rice, vatha kuzhambu, rasam, paruppu usili, kootu, pappad, butter milk",
                Meal.SNACKS to "Bajji, chutney, tea or milk",
                Meal.DINNER to "Poori, chenna masala, curd rice, chicken masala or kadai veg, ice cream, banana",
            ),
            FRIDAY to mapOf(
                Meal.BREAKFAST to "Pongal, sambar, coconut chutney, medhu vadai. Or bread and jam",
                Meal.LUNCH to "White rice, dhal, paruppu podi and oil, rasam, poriyal, kesari, pappad, curd",
                Meal.SNACKS to "Ribbon pakoda, tea or milk",
                Meal.DINNER to "Idly, sambar, coconut chutney, podi, oil, curd rice, banana",
            ),
            SATURDAY to mapOf(
                Meal.BREAKFAST to "Rawa kitchadi or semiya, sambar, masala vadai, chutney. Or bread and jam",
                Meal.LUNCH to "White rice, masala sambar, rasam, poriyal, aviyal, appalam, curd",
                Meal.SNACKS to "Mysore bonda, chutney, tea or milk",
                Meal.DINNER to "Chappathi, veg kurma, curd rice, boiled egg or gobi 65, banana",
            ),
            SUNDAY to mapOf(
                Meal.BREAKFAST to "Masala dosai, sambar, coconut chutney. Or bread and jam",
                Meal.LUNCH to "Veg biriyani, brinjal chutney, onion raitha, white rice, rasam, bread halwa, chicken 65 or baby corn fry, ice cream",
                Meal.SNACKS to "White chenna, tea or milk",
                Meal.DINNER to "Idiyappam, kurma, white rice, rasam, banana",
            ),
        ),
    )
}
