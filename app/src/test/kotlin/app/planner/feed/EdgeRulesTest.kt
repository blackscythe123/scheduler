package app.planner.feed

import app.planner.feed.EdgeRules.Strip
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EdgeRulesTest {
    private val home = "com.android.launcher"
    private val me = "app.planner"
    private val app = "app.planner.MainActivity"
    private val view = "android.view.View"

    @Test fun the_edge_strip_shows_only_on_the_home_screen() {
        assertEquals(Strip.SHOW, EdgeRules.onWindow(home, "x.Launcher", home, me, app))
        assertEquals(Strip.HIDE, EdgeRules.onWindow("com.google.android.youtube", "y.Main", home, me, app))
        assertEquals(Strip.HIDE, EdgeRules.onWindow(me, app, home, me, app), "opening the Planner app hides it")
        assertEquals(Strip.KEEP, EdgeRules.onWindow("com.android.systemui", view, home, me, app), "pulling down the shade keeps it")
    }

    @Test fun the_strip_and_page_appearing_do_not_hide_the_strip() {
        // Found on the emulator 2026-12-22: adding the strip window reports a window change from Planner,
        // which hid the strip straight away.
        assertEquals(Strip.KEEP, EdgeRules.onWindow(me, view, home, me, app))
        assertEquals(Strip.KEEP, EdgeRules.onWindow(me, "android.widget.FrameLayout", home, me, app))
    }

    @Test fun a_swipe_opens_the_page_past_a_third_or_with_a_flick() {
        assertTrue(EdgeRules.opensOnRelease(0.5f, 0f))
        assertFalse(EdgeRules.opensOnRelease(0.2f, 0f))
        assertTrue(EdgeRules.opensOnRelease(0.1f, 1.5f), "a quick flick opens it")
        assertFalse(EdgeRules.opensOnRelease(0.3f, -1.5f), "flicking back early closes it")
        assertTrue(EdgeRules.opensOnRelease(0.73f, -3f), "a full swipe opens even when the speed reading is off")
    }

    @Test fun the_strip_fits_in_the_part_of_the_edge_android_leaves_free_of_the_back_gesture() {
        assertTrue(EdgeRules.STRIP_HEIGHT_DP <= 200)
    }
}
