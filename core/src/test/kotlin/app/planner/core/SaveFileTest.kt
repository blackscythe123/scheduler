package app.planner.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Guards the rule "no update may ever lose your marks". */
class SaveFileTest {
    private val v1 = javaClass.getResource("/state-v1.json")!!.readText()

    @Test
    fun a_version_1_save_file_opens_with_every_mark_and_setting_kept() {
        val l = Codec.load(v1)
        l as Loaded.Ok
        assertEquals(1, l.from, "an upgraded file must say so, so the app keeps a copy of the original")
        val marks = l.state.sessions.groupingBy { it.mark }.eachCount()
        assertEquals(13, marks[Mark.PRESENT])
        assertEquals(5, marks[Mark.ABSENT])
        assertEquals(1, l.state.changes.size)
        assertEquals(Baseline(20, 24), l.state.baselines.values.single())
        assertTrue(l.state.prefs.setupDone)
        assertEquals(AppState.VERSION, l.state.version)
    }

    @Test
    fun saving_after_an_upgrade_writes_the_current_version_and_reads_back_the_same() {
        val s = (Codec.load(v1) as Loaded.Ok).state
        val again = Codec.load(Codec.encode(s))
        again as Loaded.Ok
        assertNull(again.from)
        assertEquals(s, again.state)
        assertTrue(""""version":${AppState.VERSION}""" in Codec.encode(s))
    }

    @Test
    fun a_file_with_no_version_number_is_read_as_version_1() {
        val noVersion = v1.replace(""""version":1,""", "").replace(""","version":1""", "")
        assertTrue("\"version\"" !in noVersion)
        val l = Codec.load(noVersion)
        l as Loaded.Ok
        assertEquals(1, l.from)
        assertEquals(18, l.state.sessions.count { it.mark != Mark.CANCELLED && it.mark != null })
    }

    @Test
    fun a_file_from_a_newer_planner_is_refused_not_half_read() {
        val newer = v1.replace(""""version":1""", """"version":99""")
        val l = Codec.load(newer)
        assertEquals(Loaded.TooNew(99), l)
        assertNull(Codec.decode(newer))
        assertTrue(Codec.why(l)!!.contains("newer version of Planner"))
    }

    @Test
    fun a_cut_off_file_is_reported_as_broken_with_a_reason() {
        val l = Codec.load(v1.take(v1.length / 2))
        l as Loaded.Broken
        assertTrue(l.reason.isNotBlank())
        assertNotNull(Codec.why(l))
    }

    @Test
    fun a_damaged_file_is_explained_in_plain_words_without_parser_output() {
        for (text in listOf("{broken", v1.take(v1.length / 2), "")) {
            val why = Codec.why(Codec.load(text))!!
            for (jargon in listOf("JSON", "token", "offset", "path:", "\$", "Exception")) {
                assertFalse(why.contains(jargon), "'$why' shows '$jargon'")
            }
        }
    }

    @Test
    fun every_older_version_has_an_upgrade_step() {
        for (v in 1 until AppState.VERSION) {
            val l = Codec.load(v1.replace(""""version":1""", """"version":$v"""))
            assertTrue(l is Loaded.Ok, "no working upgrade from version $v: $l")
        }
    }
}
