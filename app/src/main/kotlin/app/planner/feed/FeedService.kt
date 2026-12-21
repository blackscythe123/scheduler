package app.planner.feed

import android.animation.ValueAnimator
import android.app.Dialog
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import androidx.core.os.BundleCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import app.planner.MainActivity
import app.planner.data.Repo
import app.planner.ui.FeedBoard
import app.planner.ui.Fmt
import app.planner.ui.kit.Button
import app.planner.ui.kit.ButtonKind
import app.planner.ui.kit.LargeTitle
import app.planner.ui.theme.LocalGlass
import app.planner.ui.theme.PlannerTheme
import app.planner.ui.theme.c
import com.google.android.libraries.launcherclient.ILauncherOverlay
import com.google.android.libraries.launcherclient.ILauncherOverlayCallback
import kotlinx.coroutines.delay
import java.time.LocalDateTime

/**
 * The swipe-left page for launchers that use the launcher overlay protocol. They bind here with action com.android.launcher3.WINDOW_OVERLAY
 * and data app://<launcher package>:<launcher uid>. We draw a window on the launcher's window token,
 * slide it with the launcher's scroll, and handle the swipe back ourselves.
 * Protocol notes and sources: docs/launcher-feed.md.
 */
class FeedService : Service() {
    private val overlays = mutableMapOf<Int, Overlay>()

    override fun onBind(intent: Intent): IBinder? {
        val uri = intent.data ?: return null
        val uid = uri.port
        // Only the launcher named in the URI, running as that uid, may drive the page.
        if (uid <= 0 || packageManager.getPackagesForUid(uid)?.contains(uri.host) != true) return null
        return overlays.getOrPut(uid) { Overlay(this, uid) }
    }

    override fun onUnbind(intent: Intent): Boolean {
        intent.data?.port?.let { overlays.remove(it)?.destroy() }
        return false
    }

    override fun onDestroy() { overlays.values.forEach { it.destroy() }; overlays.clear(); super.onDestroy() }
}

private class Overlay(private val svc: Service, private val uid: Int) : ILauncherOverlay.Stub() {
    private val main = Handler(Looper.getMainLooper())
    private var cb: ILauncherOverlayCallback? = null
    private var dialog: Dialog? = null
    private var wm: WindowManager? = null
    private var panel: Panel? = null
    private var owner: PageOwner? = null
    private var progress = 0f
    private var lastScroll = 0L
    private var scrollVelocity = 0f
    private var anim: ValueAnimator? = null
    private var back: Any? = null

    private fun check() { if (Binder.getCallingUid() != uid) throw SecurityException("Not the bound launcher") }

    override fun windowAttached(lp: WindowManager.LayoutParams, c: ILauncherOverlayCallback, flags: Int) {
        check(); main.post { attach(lp, c, null) }
    }

    override fun windowAttached2(b: Bundle, c: ILauncherOverlayCallback) {
        check()
        val lp = BundleCompat.getParcelable(b, "layout_params", WindowManager.LayoutParams::class.java) ?: return
        val conf = BundleCompat.getParcelable(b, "configuration", Configuration::class.java)
        main.post { attach(lp, c, conf) }
    }

    private fun attach(launcher: WindowManager.LayoutParams, c: ILauncherOverlayCallback, conf: Configuration?) {
        detach()
        cb = c
        val ctx: Context = if (conf != null) svc.createConfigurationContext(conf) else svc
        val d = Dialog(ctx, android.R.style.Theme_Translucent_NoTitleBar)
        val w = d.window ?: return
        w.setWindowManager(null, launcher.token, ComponentName(svc, svc.javaClass).flattenToShortString(), true)
        val m = w.windowManager
        val lp = WindowManager.LayoutParams().apply {
            copyFrom(launcher)
            width = ViewGroup.LayoutParams.MATCH_PARENT
            height = ViewGroup.LayoutParams.MATCH_PARENT
            flags = flags or WindowManager.LayoutParams.FLAG_SPLIT_TOUCH or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
            alpha = 0f
            dimAmount = 0f
            gravity = Gravity.START
            type = WindowManager.LayoutParams.TYPE_DRAWN_APPLICATION
        }
        w.attributes = lp
        w.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        val o = PageOwner()
        val p = Panel(ctx, this)
        p.addView(content(ctx), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        w.setContentView(p)
        w.decorView.setViewTreeLifecycleOwner(o)
        w.decorView.setViewTreeSavedStateRegistryOwner(o)
        w.decorView.setViewTreeViewModelStoreOwner(o)
        o.registry.currentState = Lifecycle.State.CREATED
        runCatching { m.addView(w.decorView, w.attributes) }.onFailure { return }
        dialog = d; wm = m; panel = p; owner = o
        p.post { setProgress(0f, report = false) }
        runCatching { c.overlayStatusChanged(STATUS_ATTACHED or 8 or 16) }
    }

    private fun content(ctx: Context): View = ComposeView(ctx).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent {
            PlannerPage(notice = {
                if (needsPermission.value && !canOpenApp(ctx)) {
                    app.planner.ui.kit.Group("To open Planner from here") {
                        app.planner.ui.kit.Line(
                            "Allow Display over other apps",
                            "Android blocks this page from opening apps until you allow it. Open Planner from your app drawer, go to Settings, Home screen, and tap Open Planner from this page.",
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }) { open(ctx, it) }
        }
    }

    /** Shown on the page when a card is tapped but Android would block opening Planner. */
    private val needsPermission = androidx.compose.runtime.mutableStateOf(false)

    /**
     * Opens the matching screen. The page is drawn on the launcher's window, which Android does not
     * count as Planner being visible, so since Android 14 a plain startActivity is blocked as a
     * "background activity launch" (seen on the emulator, 2026-12-21; a PendingIntent that opts in to
     * background starts was blocked too). The one exemption open to a normal app is the
     * "Display over other apps" permission, so without it the page explains how to allow it.
     */
    fun open(ctx: Context, screen: String) {
        if (!canOpenApp(ctx)) { needsPermission.value = true; return }
        needsPermission.value = false
        ctx.startActivity(
            Intent(ctx, MainActivity::class.java).putExtra(MainActivity.OPEN, screen)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        )
        settle(0f, animate = true)
    }

    /** Positions the page: 0 hidden off the left edge, 1 fully open. Tells the launcher so it moves in step. */
    fun setProgress(p: Float, report: Boolean = true) {
        val pr = p.coerceIn(0f, 1f)
        progress = pr
        val v = panel ?: return
        v.translationX = -v.width * (1 - pr)
        visible(pr > 0f)
        if (report) runCatching { cb?.overlayScrollChanged(pr) }
    }

    private var shown = false
    private fun visible(on: Boolean) {
        if (on == shown) return
        shown = on
        val d = dialog ?: return
        val w = d.window ?: return
        val lp = w.attributes
        lp.alpha = if (on) 1f else 0f
        val touchFlags = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        lp.flags = if (on) lp.flags and touchFlags.inv() else lp.flags or touchFlags
        runCatching { wm?.updateViewLayout(w.decorView, lp) }
        owner?.registry?.currentState = if (on) Lifecycle.State.RESUMED else Lifecycle.State.CREATED
        if (Build.VERSION.SDK_INT >= 33) {
            val disp = w.decorView.findOnBackInvokedDispatcher() ?: return
            if (on && back == null) {
                val cbk = OnBackInvokedCallback { settle(0f, animate = true) }
                disp.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, cbk); back = cbk
            } else if (!on && back != null) {
                disp.unregisterOnBackInvokedCallback(back as OnBackInvokedCallback); back = null
            }
        }
    }

    fun settle(to: Float, animate: Boolean, velocity: Float = 0f) {
        anim?.cancel()
        if (!animate) { setProgress(to); return }
        val dist = kotlin.math.abs(to - progress)
        anim = ValueAnimator.ofFloat(progress, to).apply {
            duration = (if (velocity > 0.5f) 180L else 280L).times(dist.coerceAtLeast(0.2f)).toLong().coerceAtLeast(80L)
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener { setProgress(it.animatedValue as Float) }
            start()
        }
    }

    override fun startScroll() { check(); main.post { anim?.cancel(); lastScroll = 0L } }

    override fun onScroll(p: Float) {
        check()
        main.post {
            val t = System.nanoTime()
            if (lastScroll != 0L) scrollVelocity = (p - progress) / ((t - lastScroll) / 1e9f)
            lastScroll = t
            setProgress(p)
        }
    }

    override fun endScroll() {
        check()
        main.post {
            val open = if (kotlin.math.abs(scrollVelocity) > 1.2f) scrollVelocity > 0 else progress > 0.4f
            settle(if (open) 1f else 0f, animate = true, velocity = kotlin.math.abs(scrollVelocity))
        }
    }

    override fun windowDetached(isChangingConfigurations: Boolean) { check(); main.post { detach() } }
    override fun closeOverlay(flags: Int) { check(); main.post { settle(0f, animate = flags and 1 != 0) } }
    override fun openOverlay(flags: Int) { check(); main.post { settle(1f, animate = flags and 1 != 0) } }
    override fun onPause() { check() }
    override fun onResume() { check() }
    override fun setActivityState(flags: Int) { check() }
    override fun requestVoiceDetection(start: Boolean) {}
    override fun getVoiceSearchLanguage(): String = "en"
    override fun isVoiceDetectionRunning(): Boolean = false
    override fun hasOverlayContent(): Boolean = true
    override fun unusedMethod() {}
    override fun startSearch(data: ByteArray?, bundle: Bundle?): Boolean = false

    private fun detach() {
        anim?.cancel()
        val d = dialog ?: return
        owner?.registry?.currentState = Lifecycle.State.DESTROYED
        runCatching { wm?.removeViewImmediate(d.window!!.decorView) }
        dialog = null; wm = null; panel = null; owner = null; shown = false; back = null
    }

    fun destroy() {
        main.post {
            runCatching { cb?.overlayStatusChanged(24) }
            detach(); cb = null
        }
    }

    companion object { const val STATUS_ATTACHED = 1 }

    /** The page's root. Once open, a leftward drag slides it closed, following the finger. */
    private class Panel(ctx: Context, val o: Overlay) : FrameLayout(ctx) {
        private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
        private var downX = 0f
        private var downY = 0f
        private var dragging = false
        private var start = 1f
        private var vt: VelocityTracker? = null

        override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; dragging = false; vt = VelocityTracker.obtain().also { it.addMovement(e) } }
                MotionEvent.ACTION_MOVE -> {
                    vt?.addMovement(e)
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    // Mostly sideways and leftward: this is a swipe back to the home screen.
                    if (dx < -slop && kotlin.math.abs(dx) > kotlin.math.abs(dy) * 1.7f) { dragging = true; start = o.progress; downX = e.rawX }
                }
            }
            return dragging
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            vt?.addMovement(e)
            when (e.actionMasked) {
                MotionEvent.ACTION_MOVE -> if (dragging) o.setProgress(start + (e.rawX - downX) / width.coerceAtLeast(1))
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (dragging) {
                    vt?.computeCurrentVelocity(1000)
                    val vx = (vt?.xVelocity ?: 0f) / width.coerceAtLeast(1)
                    val close = vx < -0.8f || o.progress < 0.6f
                    o.settle(if (close) 0f else 1f, animate = true, velocity = kotlin.math.abs(vx))
                    dragging = false
                    vt?.recycle(); vt = null
                } else if (e.actionMasked == MotionEvent.ACTION_UP) performClick()
            }
            return true
        }

        override fun performClick(): Boolean = super.performClick()
    }

}

/** True when the swipe-left page may open Planner (see [Overlay.open]). */
fun canOpenApp(ctx: Context): Boolean =
    android.os.Build.VERSION.SDK_INT < 34 || android.provider.Settings.canDrawOverlays(ctx)
