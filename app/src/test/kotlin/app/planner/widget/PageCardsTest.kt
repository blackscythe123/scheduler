package app.planner.widget

import app.planner.core.CardId
import app.planner.core.Presets
import app.planner.core.Seed
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PageCardsTest {
    private val mon = LocalDate.of(2026, 12, 21)
    private val s = Seed.state()

    @Test fun the_full_page_widget_follows_the_swipe_left_page_layout() {
        for ((_, preset) in Presets.all) {
            val st = s.copy(feed = preset)
            assertEquals(preset.grid.cards.map { it.id }, PageCards.order(st).map { it.id })
        }
    }

    @Test fun the_full_page_widget_copies_the_grid_widths_and_tall_cards() {
        val now = LocalDateTime.of(mon, LocalTime.of(9, 0))
        val st = s.copy(feed = Presets.studentDay)
        val rows = PageCards.rows(st, now)
        val shape = rows.map {
            when (it) {
                is PageRow.Full -> "[${it.card.id}${if (it.tall) " tall" else ""}]"
                is PageRow.Columns -> it.left.joinToString("+") { c -> c.first.id } + "|" + it.right.joinToString("+") { c -> c.first.id }
            }
        }
        assertEquals(listOf("[next]", "attendance|checkin", "[today tall]", "[mess]", "tasks|"), shape)
    }

    @Test fun a_free_layout_is_shown_as_its_nearest_grid_with_every_card() {
        val now = LocalDateTime.of(mon, LocalTime.of(9, 0))
        val st = s.copy(feed = Presets.everything.copy(mode = app.planner.core.LayoutMode.FREE))
        val shown = PageCards.rows(st, now).flatMap { if (it is PageRow.Full) listOf(it.card.id) else (it as PageRow.Columns).let { c -> (c.left + c.right).map { p -> p.first.id } } }
        assertEquals(Presets.everything.grid.cards.map { it.id }.sorted(), shown.sorted())
    }

    @Test fun every_card_opens_a_screen_the_app_knows_and_says_what_it_shows() {
        val now = LocalDateTime.of(mon, LocalTime.of(9, 0))
        val known = setOf("today", "attendance", "unmarked", "mess", "plan", "thoughts", "week")
        for (id in CardId.entries) {
            val c = PageCards.card(id, s, now)
            assertTrue(c.screen in known, "${id.id} opens ${c.screen}")
            assertTrue(c.speech.endsWith("Opens Planner") && c.label.isNotBlank())
        }
    }

    @Test fun in_the_evening_the_today_card_shows_tomorrow() {
        val c = PageCards.card(CardId.TODAY, s, LocalDateTime.of(mon, LocalTime.of(22, 0)))
        assertTrue(c.label.startsWith("TOMORROW"), c.label)
        assertTrue(c.sub.isNotBlank())
    }

    @Test fun a_spoken_card_keeps_the_date_capitals() {
        val now = LocalDateTime.of(mon, LocalTime.of(9, 0))
        val speech = PageCards.card(app.planner.core.CardId.TODAY, s, now).speech
        assertTrue(speech.startsWith("Today, Mon 21 Dec."), speech)
    }
}
