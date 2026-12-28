package com.example.ui.screens

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Choreographer
import android.view.InputDevice
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.webkit.WebView
import java.lang.ref.WeakReference

/**
 * Real-finger synthetic touch auto-scroller for WebView.
 *
 * Driven strictly by [Choreographer] at the display's native refresh rate (60/90/120Hz)
 * with zero JavaScript IPC, so it scrolls ordinary pages as well as nested
 * `overflow-y: scroll` containers, Shadow DOM, MangaDex, NamiComi, Instagram, and SPAs.
 *
 * Safety invariants:
 * - Always terminates synthetic gestures with [MotionEvent.ACTION_CANCEL] (never `ACTION_UP`)
 *   so Chromium never fires taps, links, heart/like buttons, or unwanted flings.
 * - Uses a safe vertical drag corridor (`x = 42%`, `y = 70% -> 24%`) away from edge-back
 *   swipes, right-side floating action buttons, top toolbars, and bottom pills.
 * - Immediately yields to real user touches and resumes softly after an idle delay.
 */
internal class BrowserTouchAutoScroller {
    private val choreographer: Choreographer = Choreographer.getInstance()
    private val mainHandler: Handler = Handler(Looper.getMainLooper())

    private var webViewRef: WeakReference<WebView>? = null
    private var enabled: Boolean = false
    private var speedMultiplier: Float = 1.0f

    private var isLoopScheduled: Boolean = false
    private var isGestureActive: Boolean = false
    private var isWaitingReanchorFrame: Boolean = false
    private var isUserTouching: Boolean = false
    private var isIdlePausedAfterUser: Boolean = false
    private var hasCrossedSlop: Boolean = false

    private var dragX: Float = 0f
    private var startY: Float = 0f
    private var topLimitY: Float = 0f
    private var currentY: Float = 0f
    private var touchSlopPx: Float = 24f
    private var density: Float = 1f
    private var gestureDownTimeMs: Long = 0L
    private var lastFrameTimeNs: Long = 0L
    private var fractionalDeltaPx: Float = 0f

    /** Guard read by WebView's OnTouchListener so synthetic events never trigger user-yield. */
    @Volatile
    var isDispatchingSynthetic: Boolean = false
        private set

    private val resumeAfterUserRunnable = Runnable {
        if (!isUserTouching) {
            isIdlePausedAfterUser = false
            if (enabled) {
                lastFrameTimeNs = 0L
                ensureLoopScheduled()
            }
        }
    }

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            isLoopScheduled = false
            if (!enabled || isUserTouching || isIdlePausedAfterUser) {
                return
            }
            val wv = webViewRef?.get()
            if (wv == null || !wv.isAttachedToWindow) {
                cancelSyntheticGesture(wv)
                return
            }
            val w = wv.width
            val h = wv.height
            if (w <= 0 || h <= 0) {
                ensureLoopScheduled()
                return
            }

            // Compute clamped frame delta so background stalls never cause huge scroll jumps.
            val dtSec = if (lastFrameTimeNs == 0L) {
                DEFAULT_FRAME_DT_SEC
            } else {
                ((frameTimeNanos - lastFrameTimeNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
            }
            lastFrameTimeNs = frameTimeNanos

            if (isWaitingReanchorFrame) {
                // One quiet frame after ACTION_CANCEL lets Chromium reset gesture state cleanly.
                isWaitingReanchorFrame = false
                ensureLoopScheduled()
                return
            }

            if (!isGestureActive) {
                dragX = w * DRAG_X_FRACTION
                startY = h * START_Y_FRACTION
                topLimitY = h * TOP_LIMIT_Y_FRACTION
                currentY = startY
                fractionalDeltaPx = 0f
                hasCrossedSlop = false
                gestureDownTimeMs = SystemClock.uptimeMillis()
                dispatchTouch(wv, MotionEvent.ACTION_DOWN, dragX, startY, gestureDownTimeMs, gestureDownTimeMs)
                isGestureActive = true
                ensureLoopScheduled()
                return
            }

            // Speed calibrated in dp/sec: 0.4x ≈ 32 dp/s, 1.0x ≈ 80 dp/s, 5.0x ≈ 400 dp/s.
            val targetPxPerSec = BASE_DP_PER_SEC * speedMultiplier * density
            fractionalDeltaPx += targetPxPerSec * dtSec

            // Gently nudge across touch slop in ~3 frames so slow speeds (0.4x) begin smoothly
            // without a noticeable jump or sitting stuck waiting to cross slop.
            val movePx = if (!hasCrossedSlop) {
                val lead = touchSlopPx * 0.36f
                maxOf(fractionalDeltaPx, lead)
            } else {
                fractionalDeltaPx
            }

            if (movePx >= 0.25f) {
                fractionalDeltaPx = (fractionalDeltaPx - movePx).coerceAtLeast(0f)
                currentY -= movePx
                val movedTotal = startY - currentY
                if (movedTotal >= touchSlopPx) {
                    hasCrossedSlop = true
                }
                val now = SystemClock.uptimeMillis()
                if (currentY <= topLimitY) {
                    // Always re-anchor with ACTION_CANCEL so Chromium never taps or flings.
                    dispatchTouch(wv, MotionEvent.ACTION_CANCEL, dragX, topLimitY, gestureDownTimeMs, now)
                    isGestureActive = false
                    hasCrossedSlop = false
                    fractionalDeltaPx = 0f
                    isWaitingReanchorFrame = true
                } else {
                    dispatchTouch(wv, MotionEvent.ACTION_MOVE, dragX, currentY, gestureDownTimeMs, now)
                }
            }

            ensureLoopScheduled()
        }
    }

    /**
     * Synchronizes target WebView, enabled state, and speed multiplier (`0.1f..5.0f`).
     * Safe to call repeatedly from Compose `LaunchedEffect`.
     */
    fun update(webView: WebView?, enabled: Boolean, speed: Float) {
        val clampedSpeed = speed.coerceIn(MIN_SPEED, MAX_SPEED)
        val prevWv = webViewRef?.get()
        if (prevWv !== webView) {
            cancelSyntheticGesture(prevWv)
            stopLoop()
            webViewRef = webView?.let { WeakReference(it) }
            if (webView != null) {
                density = webView.resources.displayMetrics.density.coerceAtLeast(1f)
                touchSlopPx = ViewConfiguration.get(webView.context).scaledTouchSlop + 2f
            }
            isUserTouching = false
            isIdlePausedAfterUser = false
            mainHandler.removeCallbacks(resumeAfterUserRunnable)
        }

        this.speedMultiplier = clampedSpeed
        val wasEnabled = this.enabled
        this.enabled = enabled && webView != null

        if (!this.enabled) {
            mainHandler.removeCallbacks(resumeAfterUserRunnable)
            isIdlePausedAfterUser = false
            cancelSyntheticGesture(webViewRef?.get())
            stopLoop()
        } else if (!wasEnabled || (!isLoopScheduled && !isUserTouching && !isIdlePausedAfterUser)) {
            lastFrameTimeNs = 0L
            ensureLoopScheduled()
        }
    }

    /**
     * Call from the active WebView's `View.OnTouchListener` (returning `false`).
     * Synthetic events dispatched by this scroller are ignored cleanly.
     */
    fun onHostTouchEvent(event: MotionEvent) {
        if (isDispatchingSynthetic) return
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                mainHandler.removeCallbacks(resumeAfterUserRunnable)
                isUserTouching = true
                isIdlePausedAfterUser = true
                if (isGestureActive) {
                    cancelSyntheticGesture(webViewRef?.get())
                }
                stopLoop()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (isUserTouching) {
                    isUserTouching = false
                    if (enabled) {
                        mainHandler.removeCallbacks(resumeAfterUserRunnable)
                        mainHandler.postDelayed(resumeAfterUserRunnable, USER_IDLE_RESUME_MS)
                    } else {
                        isIdlePausedAfterUser = false
                    }
                }
            }
        }
    }

    /** Stops all callbacks and cancels any in-flight synthetic drag cleanly. */
    fun release() {
        enabled = false
        isUserTouching = false
        isIdlePausedAfterUser = false
        mainHandler.removeCallbacks(resumeAfterUserRunnable)
        cancelSyntheticGesture(webViewRef?.get())
        stopLoop()
        webViewRef = null
    }

    private fun ensureLoopScheduled() {
        if (!isLoopScheduled && enabled && !isUserTouching && !isIdlePausedAfterUser) {
            isLoopScheduled = true
            choreographer.postFrameCallback(frameCallback)
        }
    }

    private fun stopLoop() {
        if (isLoopScheduled) {
            choreographer.removeFrameCallback(frameCallback)
            isLoopScheduled = false
        }
        isWaitingReanchorFrame = false
        lastFrameTimeNs = 0L
    }

    private fun cancelSyntheticGesture(wv: WebView?) {
        if (isGestureActive && wv != null && wv.isAttachedToWindow) {
            dispatchTouch(
                wv = wv,
                action = MotionEvent.ACTION_CANCEL,
                x = dragX,
                y = currentY.coerceAtLeast(topLimitY),
                downTime = gestureDownTimeMs,
                eventTime = SystemClock.uptimeMillis()
            )
        }
        isGestureActive = false
        isWaitingReanchorFrame = false
        hasCrossedSlop = false
        fractionalDeltaPx = 0f
    }

    private fun dispatchTouch(
        wv: WebView,
        action: Int,
        x: Float,
        y: Float,
        downTime: Long,
        eventTime: Long
    ) {
        val ev = MotionEvent.obtain(downTime, eventTime, action, x, y, 0)
        ev.source = InputDevice.SOURCE_TOUCHSCREEN
        isDispatchingSynthetic = true
        try {
            wv.dispatchTouchEvent(ev)
        } catch (_: Throwable) {
            // Defend against transient Chromium teardown races.
        } finally {
            isDispatchingSynthetic = false
            ev.recycle()
        }
    }

    private companion object {
        const val MIN_SPEED = 0.1f
        const val MAX_SPEED = 5.0f
        const val BASE_DP_PER_SEC = 80f
        const val DEFAULT_FRAME_DT_SEC = 1f / 60f
        const val DRAG_X_FRACTION = 0.42f
        const val START_Y_FRACTION = 0.70f
        const val TOP_LIMIT_Y_FRACTION = 0.24f
        const val USER_IDLE_RESUME_MS = 1_100L
    }
}
