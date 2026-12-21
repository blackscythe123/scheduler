package app.planner.core

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GridLayoutTest {
    private val g = GridLayout(listOf(GridCard("now", wide = true), GridCard("total"), GridCard("miss"), GridCard("next", wide = true)))

    @Test fun half_cards_sit_side_by_side_and_wide_cards_take_a_row() {
        val p = g.placements()
        assertEquals(Rect(0, 0, 2, 1), p["now"]); assertEquals(Rect(0, 1, 1, 1), p["total"])
        assertEquals(Rect(1, 1, 1, 1), p["miss"]); assertEquals(Rect(0, 2, 2, 1), p["next"])
    }

    @Test fun a_tall_card_lets_two_half_cards_stack_beside_it() {
        val p = GridLayout(listOf(GridCard("week", tall = true), GridCard("a"), GridCard("b"))).placements()
        assertEquals(Rect(0, 0, 1, 2), p["week"]); assertEquals(Rect(1, 0, 1, 1), p["a"]); assertEquals(Rect(1, 1, 1, 1), p["b"])
    }

    @Test fun move_up_and_down_work_without_dragging() {
        assertEquals(listOf("now", "miss", "total", "next"), g.moveUp("miss").cards.map { it.id })
        assertEquals(listOf("total", "now", "miss", "next"), g.moveDown("now").cards.map { it.id })
        assertEquals(g.cards, g.moveUp("now").cards) // already first: no change, no crash
    }

    @Test fun a_card_can_only_be_on_the_page_once() {
        assertEquals(g, g.add(GridCard("now")))
    }

    @Test fun grid_placements_never_overlap() {
        val rnd = Random(1)
        repeat(200) {
            val cards = (0 until rnd.nextInt(1, 12)).map { GridCard("c$it", rnd.nextBoolean(), rnd.nextBoolean()) }
            val r = GridLayout(cards).placements().values.toList()
            for (i in r.indices) for (j in i + 1 until r.size) assertTrue(!r[i].overlaps(r[j]))
        }
    }
}

class FreeLayoutTest {
    private val f = FreeLayout(listOf(FreeCard("a", Rect(0, 0, 2, 1)), FreeCard("b", Rect(2, 0, 2, 1)), FreeCard("c", Rect(0, 1, 4, 2))))

    @Test fun a_card_lands_exactly_where_it_is_dropped_and_gaps_are_kept() {
        val m = f.place("a", 1, 5)
        assertEquals(Rect(1, 5, 2, 1), m["a"])
        assertEquals(Rect(2, 0, 2, 1), m["b"]) // nothing moved up to fill the gap
    }

    @Test fun dropping_onto_cards_pushes_them_down() {
        val m = f.place("b", 0, 1)
        assertEquals(Rect(0, 1, 2, 1), m["b"])
        assertEquals(2, m["c"].y)
    }

    @Test fun cards_are_clamped_to_the_board() {
        assertEquals(Rect(2, 0, 2, 1), f.place("a", 9, -3)["a"].let { it.copy(y = 0) })
        assertEquals(0, f.place("a", 9, -3)["a"].y)
    }

    @Test fun cards_can_be_any_size_up_to_the_board_width() {
        val m = f.resize("a", 1, 3)
        assertEquals(Rect(0, 0, 1, 3), m["a"])
        assertEquals(4, f.resize("b", 9, 1)["b"].w)
    }

    @Test fun nudge_moves_one_cell_without_dragging() {
        assertEquals(Rect(0, 4, 2, 1), f.place("a", 0, 3).nudge("a", 0, 1)["a"])
    }

    @Test fun new_cards_go_to_the_first_free_spot() {
        val m = f.remove("b").add("d", 2, 1)
        assertEquals(Rect(2, 0, 2, 1), m["d"])
    }

    @Test fun no_sequence_of_edits_ever_makes_cards_overlap() {
        val rnd = Random(7)
        var m = f
        repeat(2000) {
            val id = m.cards.random(rnd).id
            m = when (rnd.nextInt(3)) {
                0 -> m.place(id, rnd.nextInt(-1, 5), rnd.nextInt(-1, 8))
                1 -> m.resize(id, rnd.nextInt(1, 5), rnd.nextInt(1, 4))
                else -> m.nudge(id, rnd.nextInt(-1, 2), rnd.nextInt(-1, 2))
            } // FreeLayout's init check throws on any overlap
        }
    }

    @Test fun switching_between_grid_and_free_keeps_every_card_and_its_order() {
        val g = GridLayout(listOf(GridCard("now", wide = true), GridCard("total"), GridCard("week", tall = true), GridCard("miss")))
        val back = g.toFree().toGrid()
        assertEquals(g.cards, back.cards)
    }
}
