package app.planner.core

import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ImportTest {
    private val known = Sample.subjects.values.toList()

    @Test fun garbled_codes_from_the_real_scan_still_match_their_subjects() {
        // Strings taken from the text layer of 5Y6A.pdf.
        val cases = mapOf(
            "ICSl60I/ES" to "1601", "ICS16O4/YVL" to "1604", "rcsl662/I1RS" to "1662", "ICSI66I/SMD&JA" to "1661",
            "ICS I6O3,IISH" to "1603", "rcs160r" to "1601", "ICST66T" to "1661", "ICSt604" to "1604",
            "OPEN ELECTIVE" to "OE1", "TUTORTAL" to "TUT", "SELF LEARNING" to "SELF", "LIBRARY" to "LIB", "MENTOR" to "MEN",
        )
        for ((text, id) in cases) assertEquals(id, TimetableImport.match(text, known)?.id, text)
    }

    /** Builds OCR words for a grid laid out like the PDF: day label, then 8 columns 100 px wide. */
    private fun grid(rows: Map<String, List<String?>>, labSpan: Map<String, IntRange> = emptyMap()): List<Word> {
        val out = mutableListOf<Word>()
        rows.entries.forEachIndexed { r, (day, cells) ->
            val y = 200 + r * 60
            out += Word(day, 10, y, 60, y + 20)
            val span = labSpan[day]
            cells.forEachIndexed { c, t ->
                if (t == null || (span != null && c in span && c != span.first)) return@forEachIndexed
                if (span != null && c == span.first) out += Word(t, 100 + c * 100 + 5, y, 100 + (span.last + 1) * 100 - 5, y + 20)
                else t.split(' ').forEachIndexed { k, part -> out += Word(part, 100 + c * 100 + 5 + k * 45, y, 100 + c * 100 + 45 + k * 45, y + 20) }
            }
        }
        return out
    }

    @Test fun a_scanned_grid_reads_back_as_the_timetable() {
        val words = grid(
            linkedMapOf(
                "MON" to listOf("ICSl60I/ES", "ICS1603/HSH", "OPEN ELECTIVE", "OPEN ELECTIVE", "ICS16O4/YVL", "ICS16O2/KRS", "ICS1662/NRS", "MENTOR"),
                "TUE" to listOf("OPEN ELECTIVE", "OPEN ELECTIVE", "ICSl60I/ES", "ICS16O4/YVL", "ICSI662/NRS", "ICS1611/ICS1612", null, null),
            ),
            labSpan = mapOf("TUE" to 5..7),
        )
        val r = TimetableImport.parse(words, Sample.periods, known)
        assertEquals(2, r.daysFound)
        assertEquals(Sample.week.days[DayOfWeek.MONDAY], r.week.days[DayOfWeek.MONDAY])
        assertEquals(Sample.week.days[DayOfWeek.TUESDAY], r.week.days[DayOfWeek.TUESDAY])
        assertTrue(r.unsure.isEmpty())
    }

    @Test fun an_unknown_code_becomes_a_new_subject_marked_for_checking() {
        val words = grid(linkedMapOf("WED" to listOf("CSE9999/XY", "ICS1601/ES", "ICS16O4/YVL", "TUTORIAL", "SELF", "ICS1661/SMD", "ICS1661/SMD", "LIBRARY")))
        val r = TimetableImport.parse(words, Sample.periods, known)
        assertEquals("NEW9999", r.week.days[DayOfWeek.WEDNESDAY]!![0])
        assertTrue(DayOfWeek.WEDNESDAY to 0 in r.unsure)
        assertEquals(listOf("NEW9999"), r.subjects.map { it.id })
    }

    @Test fun a_page_with_no_day_labels_imports_nothing() {
        val r = TimetableImport.parse(listOf(Word("hello", 0, 0, 10, 10)), Sample.periods, known)
        assertEquals(0, r.daysFound)
    }
}
