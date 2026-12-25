package com.feurtok.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import kotlin.math.abs

class FloatingExitBubble(
    private val context: Context,
    private val onExit: () -> Unit,
) {
    fun createView(): View {
        val size = MonochromeTokens.dp(context, 48f)
        val view = object : View(context) {
            private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = MonochromeTokens.dpF(context, 2.2f)
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            private val iconPath = Path().apply {
                val s = MonochromeTokens.dpF(context, 22f)
                val left = -s / 2f
                val right = s / 2f
                val top = -s / 2f
                val bottom = s / 2f
                moveTo(left + s * 0.45f, top)
                lineTo(right, top)
                lineTo(right, bottom)
                lineTo(left + s * 0.45f, bottom)
                moveTo(left, 0f)
                lineTo(left + s * 0.65f, 0f)
                moveTo(left + s * 0.22f, -s * 0.28f)
                lineTo(left, 0f)
                lineTo(left + s * 0.22f, s * 0.28f)
            }

            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                canvas.save()
                canvas.translate(width / 2f, height / 2f)
                canvas.drawPath(iconPath, iconPaint)
                canvas.restore()
            }
        }

        view.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0xE6202124.toInt())
        }
        view.elevation = MonochromeTokens.dpF(context, 8f)
        view.layoutParams = FrameLayout.LayoutParams(size, size, Gravity.TOP or Gravity.START).apply {
            topMargin = MonochromeTokens.dp(context, 120f)
            marginStart = MonochromeTokens.dp(context, 16f)
        }

        var downRawX = 0f
        var downRawY = 0f
        var startTransX = 0f
        var startTransY = 0f
        var moved = false
        val touchSlop = MonochromeTokens.dpF(context, 8f)

        @SuppressLint("ClickableViewAccessibility")
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startTransX = v.translationX
                    startTransY = v.translationY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (abs(dx) > touchSlop || abs(dy) > touchSlop) moved = true
                    if (moved) {
                        v.translationX = startTransX + dx
                        v.translationY = startTransY + dy
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) onExit()
                    true
                }
                else -> false
            }
        }
        return view
    }
}
