package app.planner.feed

import android.accessibilityservice.AccessibilityService
import android.animation.ValueAnimator
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import app.planner.MainActivity

/**
 * The edge swipe: on any launcher (built for the OnePlus one, whose left page takes no apps), a thin
 * strip on the left edge of the home screen. Swiping right from it slides the customised Planner page
 * in over the home screen; swiping left, Back, or opening a card closes it.
 *
 * It is an accessibility service because that is the only way an app can know the home screen is
 * showing. It reads nothing but the package name of the window in front, and its windows are
 * accessibility overlays, so it needs no "Display over other apps" permission. Android lets a bound
 * accessibility service open activities from the background, so cards open Planner directly.
 */
class EdgeService : AccessibilityService() {
    private lateinit var wm: WindowManager
    private var strip: View? = null
    private var panel: SlidePanel? = null
    private var home: String? = null

    override fun onServiceConnected() {
        wm = getSystemService(WindowManager::class.java)
        home = homePackage(this)
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent) {
        if (e.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = e.packageName?.toString() ?: return
        if (pkg == home || home == null) home = homePackage(this)
        when (EdgeRules.onWindow(pkg, e.className?.toString(), home, packageName, MainActivity::class.java.name)) {
            EdgeRules.Strip.SHOW -> showStrip()
            EdgeRules.Strip.HIDE -> { hideStrip(); panel?.settle(0f, animate = false) }
            EdgeRules.Strip.KEEP -> {}
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        hideStrip(); panel?.destroy(); panel = null
        super.onDestroy()
    }

    private fun px(dp: Int) = (dp * resources.displayMetrics.density).toInt()

    private fun showStrip() {
        if (strip != null) return
        val v = EdgeStrip(this)
        val lp = WindowManager.LayoutParams(
            px(EdgeRules.STRIP_WIDTH_DP), px(EdgeRules.STRIP_HEIGHT_DP),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.START or Gravity.CENTER_VERTICAL; title = "Planner edge" }
        runCatching { wm.addView(v, lp); strip = v }
    }

    private fun hideStrip() {
        strip?.let { runCatching { wm.removeView(it) } }
        strip = null
    }

    private fun panel(): SlidePanel = panel ?: SlidePanel(this, wm) { screen -> openApp(screen) }.also { panel = it }

    private fun openApp(screen: String) {
        startActivity(
            Intent(this, MainActivity::class.java).putExtra(MainActivity.OPEN, screen)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        )
        panel?.settle(0f, animate = false)
    }

    /** The invisible strip. A rightward drag pulls the page out with the finger. */
    private inner class EdgeStrip(ctx: Context) : View(ctx) {
        private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
        private var downX = 0f
        private var dragging = false
        private var vt: VelocityTracker? = null

        init { contentDescription = "Planner page. Swipe right to open" }

        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            super.onLayout(changed, l, t, r, b)
            // Ask Android's back gesture to leave this short stretch of the edge to Planner.
            if (Build.VERSION.SDK_INT >= 29) systemGestureExclusionRects = listOf(Rect(0, 0, width, height))
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; dragging = false; vt = VelocityTracker.obtain().also { it.addMovement(e) } }
                MotionEvent.ACTION_MOVE -> {
                    vt?.addMovement(e)
                    val dx = e.rawX - downX
                    if (!dragging && dx > slop) { dragging = true; panel().begin() }
                    if (dragging) panel().setProgress(dx / resources.displayMetrics.widthPixels)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    vt?.addMovement(e); vt?.computeCurrentVelocity(1000)
                    val v = (vt?.xVelocity ?: 0f) / resources.displayMetrics.widthPixels
                    vt?.recycle(); vt = null
                    // Decide from where the finger let go: the first draw of the page can lag a few moves behind.
                    val at = (e.rawX - downX) / resources.displayMetrics.widthPixels
                    if (dragging) panel().settle(if (EdgeRules.opensOnRelease(at, v)) 1f else 0f, animate = true)
                    else if (e.actionMasked == MotionEvent.ACTION_UP) performClick()
                    dragging = false
                }
            }
            return true
        }

        override fun performClick(): Boolean {
            super.performClick()
            panel().begin(); panel().settle(1f, animate = true)
            return true
        }
    }

    companion object {
        /** The launcher the phone uses as its home app right now. */
        fun homePackage(ctx: Context): String? =
            ctx.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo?.packageName

        /** True when the user has switched the edge swipe on in Android's Accessibility settings. */
        fun isOn(ctx: Context): Boolean {
            val me = ComponentName(ctx, EdgeService::class.java).flattenToString()
            val list = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            return ctx.getSystemService(AccessibilityManager::class.java).isEnabled && list.split(':').any { it.equals(me, ignoreCase = true) }
        }

        /** Android's Accessibility page, where the edge swipe is switched on. */
        fun openSettings(ctx: Context) {
            ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

/** When the strip shows and when a swipe opens the page. Kept apart from Android so tests can check it. */
object EdgeRules {
    const val STRIP_WIDTH_DP = 20
    /** Android leaves at most 200dp of each edge free of the back gesture. */
    const val STRIP_HEIGHT_DP = 200

    enum class Strip { SHOW, HIDE, KEEP }

    /**
     * The strip is there on the home screen only. The notification shade leaves it as it is, and so do
     * Planner's own strip and page windows (adding one reports a window change from Planner itself).
     * Opening the Planner app's screen hides it, like any other app.
     */
    fun onWindow(pkg: String, cls: String?, home: String?, self: String, selfActivity: String): Strip = when {
        pkg == home -> Strip.SHOW
        pkg == "com.android.systemui" -> Strip.KEEP
        pkg == self && cls != selfActivity -> Strip.KEEP
        else -> Strip.HIDE
    }

    /**
     * Let go past halfway and the page opens; before that, a flick decides, else past a third opens it.
     * Position wins past halfway because the first draw of the page can make the speed reading wrong
     * (seen on the emulator 2026-12-22: a full swipe slid back shut).
     */
    fun opensOnRelease(progress: Float, velocityScreensPerSec: Float): Boolean = when {
        progress > 0.5f -> true
        velocityScreensPerSec > 0.8f -> true
        velocityScreensPerSec < -0.8f -> false
        else -> progress > 0.33f
    }
}

/** The full-screen page that slides in from the left over the home screen. */
private class SlidePanel(private val ctx: Context, private val wm: WindowManager, private val onOpen: (String) -> Unit) {
    var progress = 0f
        private set
    val open get() = progress > 0f
    private var root: Root? = null
    private var owner: PageOwner? = null
    private var anim: ValueAnimator? = null

    /** Adds the window (still off screen) when a swipe starts. */
    fun begin() {
        if (root != null) return
        val o = PageOwner().also { owner = it }
        val r = Root(ctx, this)
        val content = ComposeView(ctx).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent { PlannerPage { onOpen(it) } }
        }
        r.addView(content, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        r.setViewTreeLifecycleOwner(o); r.setViewTreeSavedStateRegistryOwner(o); r.setViewTreeViewModelStoreOwner(o)
        o.registry.currentState = Lifecycle.State.RESUMED
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            title = "Planner page"
            // Cover the status bar too; the page pads its own content below it.
            if (Build.VERSION.SDK_INT >= 30) setFitInsetsTypes(0)
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        r.translationX = -ctx.resources.displayMetrics.widthPixels.toFloat()
        runCatching { wm.addView(r, lp); root = r }
    }

    fun setProgress(p: Float) {
        progress = p.coerceIn(0f, 1f)
        val r = root ?: return
        r.translationX = -r.resources.displayMetrics.widthPixels * (1 - progress)
        if (progress == 0f) remove()
    }

    fun settle(to: Float, animate: Boolean) {
        anim?.cancel()
        if (!animate || root == null) { setProgress(to); return }
        anim = ValueAnimator.ofFloat(progress, to).apply {
            duration = (260L * kotlin.math.abs(to - progress).coerceAtLeast(0.25f)).toLong()
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener { setProgress(it.animatedValue as Float) }
            start()
        }
    }

    private fun remove() {
        anim?.cancel()
        root?.let { runCatching { wm.removeView(it) } }
        root = null
        owner?.registry?.currentState = Lifecycle.State.DESTROYED
        owner = null
    }

    fun destroy() = remove()

    /** Back closes the page; a leftward drag slides it shut with the finger. */
    private class Root(ctx: Context, val p: SlidePanel) : FrameLayout(ctx) {
        private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
        private var downX = 0f
        private var downY = 0f
        private var dragging = false
        private var vt: VelocityTracker? = null

        init { isFocusableInTouchMode = true }

        private var back: Any? = null

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            requestFocus()
            // Planner targets Android 16, where Back reaches windows as a back callback, not a key press.
            if (Build.VERSION.SDK_INT >= 33) findOnBackInvokedDispatcher()?.let { d ->
                val cb = android.window.OnBackInvokedCallback { p.settle(0f, animate = true) }
                d.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb); back = cb
            }
        }

        override fun onDetachedFromWindow() {
            if (Build.VERSION.SDK_INT >= 33) (back as? android.window.OnBackInvokedCallback)?.let { findOnBackInvokedDispatcher()?.unregisterOnBackInvokedCallback(it) }
            back = null
            super.onDetachedFromWindow()
        }

        override fun dispatchKeyEvent(e: KeyEvent): Boolean {
            if (e.keyCode == KeyEvent.KEYCODE_BACK) { if (e.action == KeyEvent.ACTION_UP) p.settle(0f, animate = true); return true }
            return super.dispatchKeyEvent(e)
        }

        override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; dragging = false; vt = VelocityTracker.obtain().also { it.addMovement(e) } }
                MotionEvent.ACTION_MOVE -> {
                    vt?.addMovement(e)
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (dx < -slop && kotlin.math.abs(dx) > kotlin.math.abs(dy) * 1.7f) { dragging = true; downX = e.rawX }
                }
            }
            return dragging
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            vt?.addMovement(e)
            val w = width.coerceAtLeast(1)
            when (e.actionMasked) {
                MotionEvent.ACTION_MOVE -> if (dragging) p.setProgress(1f + (e.rawX - downX) / w)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (dragging) {
                    vt?.computeCurrentVelocity(1000)
                    val v = (vt?.xVelocity ?: 0f) / w
                    p.settle(if (EdgeRules.opensOnRelease(p.progress, v) && p.progress > 0.6f) 1f else 0f, animate = true)
                    dragging = false; vt?.recycle(); vt = null
                } else if (e.actionMasked == MotionEvent.ACTION_UP) performClick()
            }
            return true
        }

        override fun performClick(): Boolean = super.performClick()
    }
}
