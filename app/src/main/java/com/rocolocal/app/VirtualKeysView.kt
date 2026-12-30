package com.rocolocal.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView

/** On-screen keys that deliver Android key events to the focused WebView. */
@SuppressLint("ViewConstructor")
class VirtualKeysView(
    context: Context,
    private val keyListener: (keyCode: Int, down: Boolean) -> Unit,
) : LinearLayout(context) {
    private val density = resources.displayMetrics.density

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        setPadding(dp(7f), dp(7f), dp(7f), dp(7f))
        setBackgroundResource(R.drawable.control_pad)
        elevation = 8f * density

        val directions = GridLayout(context).apply {
            columnCount = 3
            rowCount = 3
            alignmentMode = GridLayout.ALIGN_BOUNDS
        }
        directions.addView(key("↑", KeyEvent.KEYCODE_DPAD_UP), cell(0, 1))
        directions.addView(key("←", KeyEvent.KEYCODE_DPAD_LEFT), cell(1, 0))
        directions.addView(key("↓", KeyEvent.KEYCODE_DPAD_DOWN), cell(2, 1))
        directions.addView(key("→", KeyEvent.KEYCODE_DPAD_RIGHT), cell(1, 2))
        addView(directions)

        val actions = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
        }
        actions.addView(key("Esc", KeyEvent.KEYCODE_ESCAPE, 50f))
        actions.addView(key("空格", KeyEvent.KEYCODE_SPACE, 58f))
        actions.addView(key("回车", KeyEvent.KEYCODE_ENTER, 50f))
        addView(actions)
    }

    private fun cell(row: Int, column: Int): GridLayout.LayoutParams =
        GridLayout.LayoutParams(GridLayout.spec(row), GridLayout.spec(column)).apply {
            width = dp(42f)
            height = dp(37f)
            setMargins(dp(2f), dp(2f), dp(2f), dp(2f))
        }

    private fun key(label: String, keyCode: Int, widthDp: Float = 42f): TextView =
        TextView(context).apply {
            text = label
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            includeFontPadding = false
            minWidth = dp(widthDp)
            minimumHeight = dp(36f)
            background = GradientDrawable().apply {
                cornerRadius = dp(10f).toFloat()
                setColor(0x88305269.toInt())
                setStroke(dp(1f), 0x55FFFFFF)
            }
            setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        view.alpha = 0.58f
                        keyListener(keyCode, true)
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        view.alpha = 1f
                        keyListener(keyCode, false)
                        view.performClick()
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        view.alpha = 1f
                        keyListener(keyCode, false)
                        true
                    }
                    else -> true
                }
            }
        }

    private fun dp(value: Float): Int = (value * density).toInt()
}
