package app.planner.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** The home screen page widget must copy the swipe-left grid: same order, same widths, same tall cards. */
class BandsTest {
    private fun g(vararg c: String) = GridLayout(c.map { s -> s.split(':').let { GridCard(it[0], wide = 'w' in it.getOrElse(1) { "" }, tall = 't' in it.getOrElse(1) { "" }) } })
    private fun ids(b: List<Band>) = b.map {
        when (it) {
            is Band.Full -> "[${it.card.id}]"
            is Band.Columns -> "${it.left.joinToString("+") { c -> c.id }}|${it.right.joinToString("+") { c -> c.id }}"
        }
    }

    @Test
    fun half_cards_sit_side_by_side_and_wide_cards_take_a_whole_row() {
        assertEquals(listOf("[next]", "attendance|checkin", "[today]", "mess|tasks"), ids(g("next:w", "attendance", "checkin", "today:w", "mess", "tasks").bands()))
    }

    @Test
    fun a_tall_half_card_keeps_two_cards_stacked_beside_it() {
        assertEquals(listOf("subjects|attendance+checkin", "[mess]"), ids(g("subjects:t", "attendance", "checkin", "mess:w").bands()))
    }

    @Test
    fun a_half_card_left_alone_before_a_wide_card_keeps_its_own_row() {
        assertEquals(listOf("attendance|", "[today]", "mess|"), ids(g("attendance", "today:w", "mess").bands()))
    }

    @Test
    fun every_card_appears_exactly_once_in_every_preset() {
        for ((name, page) in Presets.all) {
            val shown = page.grid.bands().flatMap { if (it is Band.Full) listOf(it.card) else (it as Band.Columns).left + it.right }
            assertEquals(page.grid.cards.map { it.id }.sorted(), shown.map { it.id }.sorted(), name)
            assertEquals(page.grid.cards.filter { it.tall }.map { it.id }.toSet(), shown.filter { it.tall }.map { it.id }.toSet(), name)
        }
    }
}
