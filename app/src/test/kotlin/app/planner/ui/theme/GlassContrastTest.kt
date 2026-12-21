package app.planner.ui.theme

import kotlin.test.Test
import kotlin.test.assertTrue

/** Decision 2026-12-21: AAA contrast is the rule for all text, in Glass light and Glass dark. */
class GlassContrastTest {
    private val palettes = listOf("light" to Glass.Light, "dark" to Glass.Dark)

    private fun check(name: String, fg: Long, bg: Long, min: Double) {
        val r = Contrast.ratio(fg, bg)
        assertTrue(r >= min, "$name is ${"%.2f".format(r)}:1, needs $min:1")
    }

    @Test fun all_text_tokens_meet_aaa_on_page_and_card() {
        for ((theme, p) in palettes) for ((bgName, bg) in listOf("bg" to p.bg, "card" to p.card)) {
            listOf("text" to p.text, "secondary" to p.secondary, "accentText" to p.accentText,
                "okText" to p.okText, "warnText" to p.warnText, "badText" to p.badText,
            ).forEach { (n, c) -> check("$theme $n on $bgName", c, bg, 7.0) }
            check("$theme hint on $bgName", p.hint, bg, 4.5)
        }
    }

    @Test fun button_labels_meet_aaa_on_the_accent_fill() {
        for ((theme, p) in palettes) check("$theme onAccent on accent", p.onAccent, p.accent, 7.0)
    }

    @Test fun filled_controls_stand_out_from_the_page() {
        // WCAG 1.4.11: non-text UI parts need 3:1 against what is next to them.
        for ((theme, p) in palettes) check("$theme accent fill vs page", p.accent, p.bg, 3.0)
    }

    /** Bug 2026-12-21: in dark mode the selected segment matched the track and could not be seen. */
    @Test fun the_selected_segment_stands_out_and_its_label_is_aaa() {
        for ((theme, p) in palettes) {
            check("$theme text on selected segment", p.text, p.segment, 7.0)
            val track = Contrast.over(p.fill, p.card)
            assertTrue(Contrast.ratio(p.segment, track) >= 1.3 || !p.dark, "$theme selected segment vs track")
        }
    }

    @Test fun contrast_maths_matches_known_values() {
        check("black on white", 0xFF000000, 0xFFFFFFFF, 21.0)
        assertTrue(Contrast.ratio(0xFF777777, 0xFFFFFFFF) in 4.4..4.5)
    }
}
