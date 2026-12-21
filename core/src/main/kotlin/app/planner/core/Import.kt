package app.planner.core

import java.time.DayOfWeek

/** A word read by OCR, with its box in image pixels. */
data class Word(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val cx get() = (left + right) / 2
    val cy get() = (top + bottom) / 2
}

/** What the importer read: a proposed week, any new subjects, and the cells it is unsure about. */
data class Imported(val week: WeekTemplate, val subjects: List<Subject>, val unsure: Set<Pair<DayOfWeek, Int>>, val daysFound: Int)

/**
 * Reads a timetable grid from OCR words. Scans are messy ("ICSl60I", "rcs160r"), so codes are matched
 * loosely: letters that look like digits are read as digits, and a code matches a subject by its 4 digits.
 * Anything not read with confidence is marked for the user to check; nothing is guessed silently.
 */
object TimetableImport {
    private val dayWords = mapOf(
        "MON" to DayOfWeek.MONDAY, "TUE" to DayOfWeek.TUESDAY, "WED" to DayOfWeek.WEDNESDAY,
        "THU" to DayOfWeek.THURSDAY, "FRI" to DayOfWeek.FRIDAY, "SAT" to DayOfWeek.SATURDAY, "SUN" to DayOfWeek.SUNDAY,
    )
    private val code = Regex("""([A-Z]{2,4}) ?([0-9ILTOQDR!|]{4})""")
    private val looksDigit = mapOf('I' to '1', 'L' to '1', 'T' to '1', 'R' to '1', '!' to '1', '|' to '1', 'O' to '0', 'Q' to '0', 'D' to '0')

    /** All course-code digit groups in a piece of OCR text: "ICSl60I/ES" gives ["1601"]. */
    fun codes(text: String): List<String> =
        code.findAll(text.uppercase()).map { m -> m.groupValues[2].map { looksDigit[it] ?: it }.joinToString("") }.toList()

    private fun digitsOf(s: Subject) = Regex("""\d{4}""").findAll(s.code).map { it.value }.toList()

    /** The subject a cell's text names, or null. Words like TUTORIAL are matched to the subject with that name. */
    fun match(text: String, subjects: List<Subject>): Subject? {
        val up = text.uppercase()
        for (d in codes(up)) subjects.firstOrNull { d in digitsOf(it) }?.let { return it }
        val keywords = listOf(
            "ELECTIVE" to listOf("OE", "ELECTIVE"), "TUTOR" to listOf("TUT"), "SELF" to listOf("SELF"),
            "LIBRAR" to listOf("LIB"), "MENTOR" to listOf("MEN"), "LAB" to listOf("LAB"),
        )
        for ((kw, ids) in keywords) if (kw in up) {
            // Ids first: "MEN" must find the mentor hour, not "Big Data ManageMENt".
            (subjects.firstOrNull { s -> ids.any { s.id.startsWith(it) } }
                ?: subjects.firstOrNull { s -> ids.any { s.name.uppercase().startsWith(it) } })?.let { return it }
        }
        return null
    }

    fun parse(words: List<Word>, periods: List<Period>, known: List<Subject>): Imported {
        val n = periods.size
        // 1. Day labels give the rows, top to bottom.
        val labels = words.mapNotNull { w ->
            val t = w.text.uppercase().filter { it.isLetter() }
            dayWords.entries.firstOrNull { t.startsWith(it.key) && t.length <= 9 }?.let { it.value to w }
        }.groupBy { it.first }.mapValues { (_, v) -> v.minBy { it.second.left }.second }
        val rows = labels.entries.sortedBy { it.value.cy }
        if (rows.isEmpty()) return Imported(WeekTemplate(periods, emptyMap()), emptyList(), emptySet(), 0)
        val labelRight = rows.maxOf { it.value.right }
        val rowH = if (rows.size > 1) (rows.last().value.cy - rows.first().value.cy) / (rows.size - 1) else rows.first().value.let { (it.bottom - it.top) * 3 }

        fun band(i: Int): IntRange {
            val c = rows[i].value.cy
            val up = if (i > 0) (rows[i - 1].value.cy + c) / 2 else c - rowH / 2
            val down = if (i < rows.lastIndex) (rows[i + 1].value.cy + c) / 2 else c + rowH / 2
            return up until down
        }
        val cellWords = rows.indices.associateWith { i -> words.filter { it.cy in band(i) && it.left > labelRight && it !in labels.values } }

        // 2. Columns: cluster the centres of cell words, then settle on one column per period.
        val xs = cellWords.values.flatten().filter { it.right - it.left < 3 * (rowH.coerceAtLeast(1)) }.map { it.cx }.sorted()
        val right = cellWords.values.flatten().maxOfOrNull { it.right } ?: (labelRight + n)
        val cols = columns(xs, labelRight, right, n)

        // 3. Each word goes to the column(s) it covers; a wide word (a lab spanning periods) fills them all.
        val subjects = known.toMutableList()
        val days = mutableMapOf<DayOfWeek, List<String?>>()
        val unsure = mutableSetOf<Pair<DayOfWeek, Int>>()
        for ((i, entry) in rows.withIndex()) {
            val day = entry.key
            val texts = Array(n) { StringBuilder() }
            for (w in cellWords[i].orEmpty()) {
                val covered = cols.indices.filter { cols[it] in w.left..w.right }
                val targets = covered.ifEmpty { listOf(cols.indices.minBy { kotlin.math.abs(cols[it] - w.cx) }) }
                for (t in targets) texts[t].append(w.text).append(' ')
            }
            val row = MutableList<String?>(n) { null }
            for (p in 0 until n) {
                val text = texts[p].toString().trim()
                if (text.isEmpty()) continue
                val s = match(text, subjects) ?: codes(text).firstOrNull()?.let { d ->
                    // A code we haven't seen: add it as a new subject for the user to name.
                    Subject("NEW$d", "CODE $d", "Course $d", d).also { subjects += it }
                }
                row[p] = s?.id
                if (s == null || s.id.startsWith("NEW")) unsure += day to p
            }
            days[day] = row
        }
        return Imported(WeekTemplate(periods, days), subjects.filter { it !in known }, unsure, rows.size)
    }

    /** [n] column centres from word centres: gaps split clusters; too many merge, too few fall back to even spacing. */
    internal fun columns(xs: List<Int>, from: Int, to: Int, n: Int): List<Int> {
        val even = List(n) { from + (to - from) * (2 * it + 1) / (2 * n) }
        if (xs.size < n) return even
        val gap = (to - from) / (n * 3)
        val clusters = mutableListOf(mutableListOf(xs.first()))
        for (x in xs.drop(1)) if (x - clusters.last().last() > gap) clusters += mutableListOf(x) else clusters.last() += x
        val centres = clusters.map { it.average().toInt() }.toMutableList()
        while (centres.size > n) {
            val k = (0 until centres.lastIndex).minBy { centres[it + 1] - centres[it] }
            centres[k] = (centres[k] + centres[k + 1]) / 2; centres.removeAt(k + 1)
        }
        return if (centres.size == n) centres else even
    }
}
