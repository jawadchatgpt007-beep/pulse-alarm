package com.pulsealarm.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.OverScroller
import androidx.core.content.ContextCompat
import com.pulsealarm.app.R
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Clean divider-free wheel picker matching the reference alarm edit screen:
 * center value is crisp dark bold (#1B1D29), neighboring values are softly muted (#9EA3B0).
 */
class WheelPickerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var items: List<String> = emptyList()
        set(value) {
            field = value
            selectedIndex = if (value.isEmpty()) 0 else selectedIndex.coerceIn(0, value.lastIndex)
            scrollOffsetY = 0f
            invalidate()
        }

    var wrapAround: Boolean = true

    var onValueChanged: ((index: Int, value: String) -> Unit)? = null

    var selectedIndex: Int = 0
        set(value) {
            if (items.isEmpty()) {
                field = 0
                return
            }
            val next = if (wrapAround) {
                ((value % items.size) + items.size) % items.size
            } else {
                value.coerceIn(0, items.lastIndex)
            }
            val changed = field != next
            field = next
            scrollOffsetY = 0f
            invalidate()
            if (changed) {
                onValueChanged?.invoke(next, items[next])
            }
        }

    fun setSelectedIndexSilent(index: Int) {
        if (items.isEmpty()) {
            selectedIndex = 0
            return
        }
        val next = if (wrapAround) {
            ((index % items.size) + items.size) % items.size
        } else {
            index.coerceIn(0, items.lastIndex)
        }
        selectedIndex = next
        scrollOffsetY = 0f
        invalidate()
    }

    private val density = resources.displayMetrics.density
    private val scaledDensity = resources.displayMetrics.scaledDensity

    private val itemHeightPx: Float = 56f * density
    private val textSizeSelectedPx: Float = 36f * scaledDensity
    private val textSizeUnselectedPx: Float = 28f * scaledDensity

    private val colorSelected = ContextCompat.getColor(context, R.color.text_primary)
    private val colorUnselected = ContextCompat.getColor(context, R.color.text_tertiary)

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private val scroller = OverScroller(context)
    private var scrollOffsetY = 0f // pixels offset relative to selectedIndex center
    private var lastReportedIndex = -1
    private var lastScrollerY = 0
    private var isDragging = false

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean {
                if (!scroller.isFinished) scroller.forceFinished(true)
                isDragging = true
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }

            override fun onScroll(
                e1: MotionEvent?,
                e2: MotionEvent,
                distanceX: Float,
                distanceY: Float
            ): Boolean {
                moveBy(distanceY)
                return true
            }

            override fun onFling(
                e1: MotionEvent?,
                e2: MotionEvent,
                velocityX: Float,
                velocityY: Float
            ): Boolean {
                if (items.isEmpty()) return true
                lastScrollerY = 0
                scroller.fling(
                    0, 0,
                    0, (-velocityY * 0.7f).roundToInt(),
                    0, 0,
                    -20000, 20000
                )
                postInvalidateOnAnimation()
                return true
            }

            override fun onSingleTapUp(e: MotionEvent): Boolean {
                val centerY = height / 2f
                val deltaSteps = ((e.y - centerY) / itemHeightPx).roundToInt()
                if (deltaSteps != 0) {
                    smoothStep(deltaSteps)
                }
                return true
            }
        }
    )

    private fun moveBy(dy: Float) {
        if (items.isEmpty()) return
        scrollOffsetY -= dy

        while (scrollOffsetY <= -itemHeightPx / 2f) {
            if (!wrapAround && selectedIndex >= items.lastIndex) {
                scrollOffsetY = (-itemHeightPx / 2f).coerceAtLeast(scrollOffsetY)
                scroller.forceFinished(true)
                break
            }
            scrollOffsetY += itemHeightPx
            advanceIndex(+1)
        }
        while (scrollOffsetY >= itemHeightPx / 2f) {
            if (!wrapAround && selectedIndex <= 0) {
                scrollOffsetY = (itemHeightPx / 2f).coerceAtMost(scrollOffsetY)
                scroller.forceFinished(true)
                break
            }
            scrollOffsetY -= itemHeightPx
            advanceIndex(-1)
        }
        invalidate()
    }

    private fun advanceIndex(delta: Int) {
        val next = if (wrapAround) {
            ((selectedIndex + delta) % items.size + items.size) % items.size
        } else {
            (selectedIndex + delta).coerceIn(0, items.lastIndex)
        }
        if (next != lastReportedIndex) {
            lastReportedIndex = next
            selectedIndex = next
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        } else {
            selectedIndex = next
        }
    }

    private fun smoothStep(steps: Int) {
        if (items.isEmpty()) return
        val targetScroll = (steps * itemHeightPx).roundToInt()
        lastScrollerY = 0
        scroller.startScroll(0, 0, 0, targetScroll, 220)
        postInvalidateOnAnimation()
    }

    private fun snapToNearest() {
        if (abs(scrollOffsetY) < 0.5f) {
            scrollOffsetY = 0f
            invalidate()
            return
        }
        lastScrollerY = 0
        scroller.startScroll(0, 0, 0, scrollOffsetY.roundToInt(), 180)
        postInvalidateOnAnimation()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val handled = gestureDetector.onTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            isDragging = false
            parent?.requestDisallowInterceptTouchEvent(false)
            if (scroller.isFinished) {
                snapToNearest()
            }
        }
        return handled || super.onTouchEvent(event)
    }

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            val currY = scroller.currY
            val dy = (currY - lastScrollerY).toFloat()
            lastScrollerY = currY
            moveBy(dy)
            postInvalidateOnAnimation()
        } else if (!isDragging && abs(scrollOffsetY) > 0.5f) {
            snapToNearest()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredHeight = (itemHeightPx * 3.1f).roundToInt()
        val height = resolveSize(desiredHeight, heightMeasureSpec)
        val width = resolveSize((78f * density).roundToInt(), widthMeasureSpec)
        setMeasuredDimension(width, height)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (items.isEmpty()) return

        val centerX = width / 2f
        val centerY = height / 2f

        for (offset in -2..2) {
            val idx = if (wrapAround) {
                ((selectedIndex + offset) % items.size + items.size) % items.size
            } else {
                val raw = selectedIndex + offset
                if (raw !in items.indices) continue
                raw
            }

            val y = centerY + offset * itemHeightPx + scrollOffsetY
            val distFraction = (abs(y - centerY) / itemHeightPx).coerceIn(0f, 1.5f)
            val t = (1f - distFraction).coerceIn(0f, 1f)

            paint.textSize = textSizeUnselectedPx + (textSizeSelectedPx - textSizeUnselectedPx) * t
            paint.color = blendColors(colorUnselected, colorSelected, t)
            paint.alpha = (if (offset == 0 || distFraction < 1.05f) 255 else 0)
            paint.typeface = if (t > 0.55f) {
                Typeface.create("sans-serif-medium", Typeface.NORMAL)
            } else {
                Typeface.create("sans-serif", Typeface.NORMAL)
            }

            val baseline = y - (paint.descent() + paint.ascent()) / 2f
            canvas.drawText(items[idx], centerX, baseline, paint)
        }
    }

    private fun blendColors(from: Int, to: Int, fraction: Float): Int {
        val inv = 1f - fraction
        val a = ((from ushr 24) * inv + (to ushr 24) * fraction).roundToInt()
        val r = (((from ushr 16) and 0xFF) * inv + ((to ushr 16) and 0xFF) * fraction).roundToInt()
        val g = (((from ushr 8) and 0xFF) * inv + ((to ushr 8) and 0xFF) * fraction).roundToInt()
        val b = ((from and 0xFF) * inv + (to and 0xFF) * fraction).roundToInt()
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }
}
