package com.rocolocal.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.webkit.WebView
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

/**
 * A transparent cursor and bottom-right trackpad.
 *
 * Touches outside the trackpad pass through to the WebView. Inside the pad, one-finger motion
 * creates mouse hover events, a tap creates a left click, a hold starts a drag, and two-finger
 * motion sends wheel events.
 */
@SuppressLint("ClickableViewAccessibility", "ViewConstructor")
class VirtualMouseView(
    context: Context,
    private val webView: WebView,
) : View(context) {
    private val density = resources.displayMetrics.density
    private val touchSlop = 8f * density
    private val padRect = RectF()
    private val handler = Handler(Looper.getMainLooper())
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xB310202C.toInt() }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x66FFFFFF
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xDDEAF2F7.toInt()
        textSize = 11f * density
        textAlign = Paint.Align.CENTER
    }
    private val cursorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
        setShadowLayer(3f * density, 0f, 1f * density, 0xAA000000.toInt())
    }
    private val cursorStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xCC101820.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * density
    }
    private val cursorPath = Path()

    private var cursorX = 0f
    private var cursorY = 0f
    private var activePointerId = MotionEvent.INVALID_POINTER_ID
    private var pointerDown = false
    private var scrollMode = false
    private var dragging = false
    private var lastX = 0f
    private var lastY = 0f
    private var downX = 0f
    private var downY = 0f
    private var travel = 0f
    private var twoFingerY = 0f
    private var scrollTravel = 0f
    private var dragDownTime = 0L

    private val startDrag = Runnable {
        if (pointerDown && !scrollMode && !dragging && travel <= touchSlop) {
            dragging = true
            dragDownTime = SystemClock.uptimeMillis()
            dispatchMouse(ACTION_DOWN, MotionEvent.BUTTON_PRIMARY, dragDownTime)
        }
    }

    init {
        setWillNotDraw(false)
        isClickable = false
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        val side = min(132f * density, min(width * 0.18f, height * 0.28f)).coerceAtLeast(82f * density)
        val margin = 18f * density
        padRect.set(width - side - margin, height - side - margin, width - margin, height - margin)
        if (cursorX == 0f && cursorY == 0f) {
            cursorX = width * 0.5f
            cursorY = height * 0.5f
        }
        cursorX = cursorX.coerceIn(0f, width.toFloat())
        cursorY = cursorY.coerceIn(0f, height.toFloat())
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRoundRect(padRect, 18f * density, 18f * density, fillPaint)
        canvas.drawRoundRect(padRect, 18f * density, 18f * density, strokePaint)

        val centerX = padRect.centerX()
        val centerY = padRect.centerY()
        canvas.drawCircle(centerX, centerY - 10f * density, 17f * density, strokePaint)
        canvas.drawCircle(centerX, centerY - 10f * density, 3f * density, textPaint)
        canvas.drawText("拖动悬停", centerX, padRect.bottom - 25f * density, textPaint)
        canvas.drawText("点按左键", centerX, padRect.bottom - 9f * density, textPaint)

        cursorPath.reset()
        val x = cursorX
        val y = cursorY
        cursorPath.moveTo(x, y)
        cursorPath.lineTo(x, y + 22f * density)
        cursorPath.lineTo(x + 5.5f * density, y + 17f * density)
        cursorPath.lineTo(x + 10f * density, y + 26f * density)
        cursorPath.lineTo(x + 14f * density, y + 24f * density)
        cursorPath.lineTo(x + 9.5f * density, y + 15.5f * density)
        cursorPath.lineTo(x + 16f * density, y + 15f * density)
        cursorPath.close()
        canvas.drawPath(cursorPath, cursorPaint)
        canvas.drawPath(cursorPath, cursorStrokePaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!padRect.contains(event.x, event.y)) return false
                activePointerId = event.getPointerId(0)
                pointerDown = true
                scrollMode = false
                dragging = false
                lastX = event.x
                lastY = event.y
                downX = event.x
                downY = event.y
                travel = 0f
                scrollTravel = 0f
                handler.postDelayed(startDrag, LONG_PRESS_MS)
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                if (!pointerDown || event.pointerCount < 2) return true
                handler.removeCallbacks(startDrag)
                if (dragging) finishDrag()
                scrollMode = true
                twoFingerY = averageY(event)
                scrollTravel = 0f
            }

            MotionEvent.ACTION_MOVE -> {
                if (!pointerDown) return true
                if (scrollMode && event.pointerCount >= 2) {
                    val currentY = averageY(event)
                    val delta = currentY - twoFingerY
                    twoFingerY = currentY
                    scrollTravel += abs(delta)
                    dispatchWheel(delta)
                    return true
                }

                val index = event.findPointerIndex(activePointerId)
                if (index < 0) return true
                val x = event.getX(index)
                val y = event.getY(index)
                val deltaX = x - lastX
                val deltaY = y - lastY
                lastX = x
                lastY = y
                travel += hypot(deltaX, deltaY)
                if (travel > touchSlop && !dragging) handler.removeCallbacks(startDrag)

                moveCursor(deltaX * CURSOR_SCALE, deltaY * CURSOR_SCALE)
                if (dragging) {
                    dispatchMouse(ACTION_MOVE, MotionEvent.BUTTON_PRIMARY, dragDownTime)
                } else {
                    dispatchHover()
                }
            }

            MotionEvent.ACTION_UP -> {
                handler.removeCallbacks(startDrag)
                if (!pointerDown) return true
                when {
                    scrollMode -> {
                        if (scrollTravel <= touchSlop) dispatchRightClick()
                        resetGesture()
                    }
                    dragging -> finishDrag()
                    else -> {
                        if (travel <= touchSlop) dispatchLeftClick()
                        resetGesture()
                    }
                }
            }

            MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(startDrag)
                if (dragging) finishDrag()
                resetGesture()
            }
        }
        return true
    }

    private fun moveCursor(deltaX: Float, deltaY: Float) {
        cursorX = (cursorX + deltaX).coerceIn(0f, width.toFloat())
        cursorY = (cursorY + deltaY).coerceIn(0f, height.toFloat())
        invalidate()
    }

    private fun dispatchLeftClick() {
        dispatchHover()
        val down = SystemClock.uptimeMillis()
        dispatchMouse(ACTION_DOWN, MotionEvent.BUTTON_PRIMARY, down)
        dispatchMouse(ACTION_UP, 0, down)
    }

    private fun dispatchRightClick() {
        dispatchHover()
        val down = SystemClock.uptimeMillis()
        dispatchMouse(ACTION_DOWN, MotionEvent.BUTTON_SECONDARY, down)
        dispatchMouse(ACTION_UP, 0, down)
    }

    private fun finishDrag() {
        dispatchMouse(ACTION_UP, 0, dragDownTime)
        dragging = false
        resetGesture()
    }

    private fun resetGesture() {
        pointerDown = false
        scrollMode = false
        activePointerId = MotionEvent.INVALID_POINTER_ID
    }

    private fun dispatchHover() {
        dispatchMouse(ACTION_HOVER_MOVE, 0, SystemClock.uptimeMillis())
    }

    private fun dispatchMouse(action: Int, buttonState: Int, downTime: Long) {
        val properties = arrayOf(
            MotionEvent.PointerProperties().apply {
                id = 0
                toolType = MotionEvent.TOOL_TYPE_MOUSE
            },
        )
        val coordinates = arrayOf(
            MotionEvent.PointerCoords().apply {
                x = cursorX
                y = cursorY
                pressure = if (action == MotionEvent.ACTION_UP) 0f else 1f
                size = 1f
            },
        )
        val event = MotionEvent.obtain(
            downTime,
            SystemClock.uptimeMillis(),
            action,
            1,
            properties,
            coordinates,
            0,
            buttonState,
            1f,
            1f,
            0,
            0,
            InputDevice.SOURCE_MOUSE,
            0,
        )
        try {
            if (action == ACTION_HOVER_MOVE) {
                webView.dispatchGenericMotionEvent(event)
            } else {
                webView.dispatchTouchEvent(event)
            }
        } finally {
            event.recycle()
        }
    }

    private fun dispatchWheel(deltaY: Float) {
        val properties = arrayOf(
            MotionEvent.PointerProperties().apply {
                id = 0
                toolType = MotionEvent.TOOL_TYPE_MOUSE
            },
        )
        val coordinates = arrayOf(
            MotionEvent.PointerCoords().apply {
                x = cursorX
                y = cursorY
                setAxisValue(MotionEvent.AXIS_VSCROLL, -deltaY * WHEEL_SCALE)
            },
        )
        val now = SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(
            now,
            now,
            MotionEvent.ACTION_SCROLL,
            1,
            properties,
            coordinates,
            0,
            0,
            1f,
            1f,
            0,
            0,
            InputDevice.SOURCE_MOUSE,
            0,
        )
        try {
            webView.dispatchGenericMotionEvent(event)
        } finally {
            event.recycle()
        }
    }

    private fun averageY(event: MotionEvent): Float {
        var total = 0f
        for (index in 0 until event.pointerCount) total += event.getY(index)
        return total / event.pointerCount
    }

    companion object {
        private const val LONG_PRESS_MS = 380L
        private const val CURSOR_SCALE = 1.18f
        private const val WHEEL_SCALE = 0.02f
        private const val ACTION_DOWN = MotionEvent.ACTION_DOWN
        private const val ACTION_UP = MotionEvent.ACTION_UP
        private const val ACTION_MOVE = MotionEvent.ACTION_MOVE
        private const val ACTION_HOVER_MOVE = MotionEvent.ACTION_HOVER_MOVE
    }
}
