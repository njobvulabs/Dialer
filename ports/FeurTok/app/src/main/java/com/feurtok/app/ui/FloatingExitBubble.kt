package com.feurtok.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Context.MODE_PRIVATE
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
        val startMargin = MonochromeTokens.dp(context, 16f)
        val topMargin = MonochromeTokens.dp(context, 120f)
        view.layoutParams = FrameLayout.LayoutParams(size, size, Gravity.TOP or Gravity.START).apply {
            this.topMargin = topMargin
            this.marginStart = startMargin
        }
        val prefs = context.getSharedPreferences("feurtok_exit_bubble", MODE_PRIVATE)
        val metrics = context.resources.displayMetrics
        val halfOverhang = size / 2f
        val minAbsX = -halfOverhang
        val maxAbsX = (metrics.widthPixels - size + halfOverhang).coerceAtLeast(minAbsX)
        val maxAbsY = (metrics.heightPixels - size).toFloat().coerceAtLeast(0f)
        val minTransX = minAbsX - startMargin
        val maxTransX = maxAbsX - startMargin
        val minTransY = -topMargin.toFloat()
        val maxTransY = maxAbsY - topMargin
        view.translationX = prefs.getFloat("x", 0f).coerceIn(minTransX, maxTransX)
        view.translationY = prefs.getFloat("y", 0f).coerceIn(minTransY, maxTransY)

        var downRawX = 0f
        var downRawY = 0f
        var startTransX = 0f
        var startTransY = 0f
        var moved = false
        val touchSlop = MonochromeTokens.dpF(context, 8f)
        val snapMargin = MonochromeTokens.dpF(context, 24f)

        fun snapAndSave(v: View) {
            val absX = startMargin + v.translationX
            val snappedAbsX = when {
                absX <= minAbsX + snapMargin -> minAbsX
                absX >= maxAbsX - snapMargin -> maxAbsX
                else -> absX
            }
            v.translationX = snappedAbsX - startMargin
            v.translationY = v.translationY.coerceIn(minTransY, maxTransY)
            prefs.edit().putFloat("x", v.translationX).putFloat("y", v.translationY).apply()
        }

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
                        v.translationX = (startTransX + dx).coerceIn(minTransX, maxTransX)
                        v.translationY = (startTransY + dy).coerceIn(minTransY, maxTransY)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (moved) {
                        snapAndSave(v)
                    } else {
                        onExit()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    snapAndSave(v)
                    true
                }
                else -> false
            }
        }
        return view
    }
}
