package dev.pispark.app.web

import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs

/** What a sideways swipe across a page does: the app moves between servers with it. */
interface Swipe {
    fun drag(by: Float)

    /** Let go; [flung]: the finger was still moving fast, so a short swipe still goes on. */
    fun end(flung: Boolean)
}

/**
 * Holds a server's page and takes a sideways swipe from it, for moving between servers. The page says, as
 * each touch begins, whether that spot scrolls sideways itself ([sideways]); only a touch it says doesn't,
 * moving clearly sideways, is taken, and the page then gets a cancel. Until the page has said, nothing is
 * taken, so a page that never says (a PiSpark from before) keeps every touch.
 */
@SuppressLint("ViewConstructor")
class SwipeFrame(
    context: Context,
) : FrameLayout(context) {
    /** What the page said about the touch now going on; null until it has. */
    var sideways: Boolean? = null

    /** Where swipes go; null when there is nowhere to move to. */
    var swipe: Swipe? = null

    private val slop = ViewConfiguration.get(context).scaledTouchSlop * 2
    private var startX = 0f
    private var startY = 0f
    private var lastX = 0f
    private var taking = false
    private var velocity: VelocityTracker? = null
    private val fling = ViewConfiguration.get(context).scaledMinimumFlingVelocity * 4f

    // Seen before the page: the page asks its parents not to take its touches once it moves, so a frame
    // that only intercepted would never get them. Positions are the screen's (raw): this frame moves with the
    // finger while it is taken, and measured against itself the finger would seem to fight the page.
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (taking) return follow(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                sideways = null
                startX = event.rawX
                startY = event.rawY
                lastX = event.rawX
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - startX
                val dy = event.rawY - startY
                // Clearly sideways, far enough, on a spot the page said it leaves alone.
                if (swipe != null && sideways == false && event.pointerCount == 1 && abs(dx) > slop && abs(dx) > abs(dy) * 2) {
                    taking = true
                    lastX = event.rawX
                    velocity = VelocityTracker.obtain()
                    track(event)
                    // The page lets go of the touch it had begun.
                    val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
                    super.dispatchTouchEvent(cancel)
                    cancel.recycle()
                    return true
                }
            }
        }
        return super.dispatchTouchEvent(event)
    }

    private fun follow(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                track(event)
                swipe?.drag(event.rawX - lastX)
                lastX = event.rawX
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                taking = false
                val speed =
                    velocity?.run {
                        computeCurrentVelocity(1000)
                        xVelocity
                    } ?: 0f
                velocity?.recycle()
                velocity = null
                swipe?.end(flung = event.actionMasked == MotionEvent.ACTION_UP && abs(speed) > fling && speed * (event.rawX - startX) > 0)
            }
        }
        return true
    }

    /** Adds the event to the velocity at its place on the screen: the frame itself is moving. */
    private fun track(event: MotionEvent) {
        val onScreen = MotionEvent.obtain(event).apply { setLocation(event.rawX, event.rawY) }
        velocity?.addMovement(onScreen)
        onScreen.recycle()
    }
}
