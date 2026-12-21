package app.planner.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class RouteTest {
    @Test fun the_check_in_card_opens_catch_up_where_the_classes_to_mark_are() {
        assertEquals(Route.CatchUp, Route.of("checkin"))
        assertEquals(Route.CatchUp, Route.of("unmarked"))
    }
}
