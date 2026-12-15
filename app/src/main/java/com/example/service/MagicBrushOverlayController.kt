package com.example.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.R
import com.example.model.MagicBrushColor
import com.example.model.MagicBrushSize
import com.example.model.MagicBrushStyle
import kotlin.math.abs

class MagicBrushOverlayController(private val context: Context) {

    private data class BrushStroke(
        val path: Path,
        val colorInt: Int,
        val widthPx: Float,
        val style: MagicBrushStyle
    )

    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val density = context.resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    private var canvasView: AnnotationCanvasView? = null
    private var canvasParams: WindowManager.LayoutParams? = null
    private var dockView: FrameLayout? = null
    private var dockParams: WindowManager.LayoutParams? = null
    private var isShowing = false

    private var isExpanded = false
    private var isDrawingActive = false
    private var activeStyle = MagicBrushStyle.MAGIC_GLOW
    private var activeColor = MagicBrushColor.CRIMSON
    private var activeSize = MagicBrushSize.MEDIUM

    private val strokes = mutableListOf<BrushStroke>()

    fun show(initialStyle: MagicBrushStyle) {
        if (isShowing) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(context)) {
            return
        }

        activeStyle = initialStyle
        isExpanded = false
        isDrawingActive = false
        strokes.clear()

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val cView = AnnotationCanvasView(context)
        val cParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )

        val dContainer = FrameLayout(context)
        val dParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (16 * density).toInt()
            y = (context.resources.displayMetrics.heightPixels * 0.42f).toInt()
        }

        runCatching {
            windowManager.addView(cView, cParams)
            windowManager.addView(dContainer, dParams)
            canvasView = cView
            canvasParams = cParams
            dockView = dContainer
            dockParams = dParams
            isShowing = true
            rebuildDockUi()
        }.onFailure {
            dismiss()
        }
    }

    fun dismiss() {
        if (!isShowing && canvasView == null && dockView == null) return
        isShowing = false
        strokes.clear()
        dockView?.let { runCatching { windowManager.removeViewImmediate(it) } }
        canvasView?.let { runCatching { windowManager.removeViewImmediate(it) } }
        dockView = null
        dockParams = null
        canvasView = null
        canvasParams = null
    }

    private fun setDrawingMode(enabled: Boolean) {
        isDrawingActive = enabled
        val cView = canvasView ?: return
        val cParams = canvasParams ?: return
        cParams.flags = if (enabled) {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        }
        runCatching { windowManager.updateViewLayout(cView, cParams) }
        rebuildDockUi()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun rebuildDockUi() {
        val container = dockView ?: return
        container.removeAllViews()

        if (!isExpanded) {
            val bubbleSize = (52 * density).toInt()
            val bubble = FrameLayout(context).apply {
                layoutParams = FrameLayout.LayoutParams(bubbleSize, bubbleSize)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#EE131622"))
                    val strokeColor = if (isDrawingActive) {
                        activeColor.argb.toInt()
                    } else {
                        Color.parseColor("#FF38BDF8")
                    }
                    setStroke((2.5f * density).toInt().coerceAtLeast(3), strokeColor)
                }
                elevation = 10f * density
            }

            val icon = ImageView(context).apply {
                val iconPad = (13 * density).toInt()
                setPadding(iconPad, iconPad, iconPad, iconPad)
                setImageDrawable(ContextCompat.getDrawable(context, R.drawable.ic_magic_brush))
                setColorFilter(if (isDrawingActive) activeColor.argb.toInt() else Color.WHITE)
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }
            bubble.addView(icon)
            attachDragOrClick(bubble) {
                isExpanded = true
                setDrawingMode(true)
            }
            container.addView(bubble)
        } else {
            val panel = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                val hPad = (12 * density).toInt()
                val vPad = (10 * density).toInt()
                setPadding(hPad, vPad, hPad, vPad)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 20f * density
                    setColor(Color.parseColor("#F0131622"))
                    setStroke((1.5f * density).toInt().coerceAtLeast(2), Color.parseColor("#3B4566"))
                }
                elevation = 14f * density
            }

            // Row 1: Drag handle / Draw-Lock toggle / Undo / Clear / Minimize
            val topRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val drawBadge = TextView(context).apply {
                text = if (isDrawingActive) "● DRAW" else "○ PASS"
                textSize = 11f
                setTextColor(if (isDrawingActive) Color.WHITE else Color.parseColor("#9BA4BD"))
                setPadding((10 * density).toInt(), (5 * density).toInt(), (10 * density).toInt(), (5 * density).toInt())
                background = GradientDrawable().apply {
                    cornerRadius = 50f * density
                    setColor(
                        if (isDrawingActive) activeColor.argb.toInt()
                        else Color.parseColor("#252A3D")
                    )
                }
                setOnClickListener {
                    setDrawingMode(!isDrawingActive)
                }
            }
            topRow.addView(drawBadge)

            topRow.addView(spacerView(8))

            // Stroke size pill
            val sizeLabel = when (activeSize) {
                MagicBrushSize.THIN -> "S"
                MagicBrushSize.MEDIUM -> "M"
                MagicBrushSize.THICK -> "L"
            }
            val sizeBtn = TextView(context).apply {
                text = sizeLabel
                textSize = 12f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                val sz = (32 * density).toInt()
                layoutParams = LinearLayout.LayoutParams(sz, sz)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#252A3D"))
                }
                setOnClickListener {
                    val entries = MagicBrushSize.entries
                    activeSize = entries[(entries.indexOf(activeSize) + 1) % entries.size]
                    rebuildDockUi()
                }
            }
            topRow.addView(sizeBtn)

            topRow.addView(spacerView(6))

            // Undo button
            topRow.addView(
                makeCircleIconButton(R.drawable.ic_brush_undo) {
                    if (strokes.isNotEmpty()) {
                        strokes.removeAt(strokes.lastIndex)
                        canvasView?.invalidate()
                    }
                }
            )

            topRow.addView(spacerView(6))

            // Clear button
            topRow.addView(
                makeCircleIconButton(R.drawable.ic_brush_clear) {
                    strokes.clear()
                    canvasView?.invalidate()
                }
            )

            topRow.addView(spacerView(6))

            // Collapse back to bubble (switches to touch passthrough while keeping strokes)
            val collapseBtn = TextView(context).apply {
                text = "✕"
                textSize = 13f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                val sz = (32 * density).toInt()
                layoutParams = LinearLayout.LayoutParams(sz, sz)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#33FFFFFF"))
                }
                setOnClickListener {
                    isExpanded = false
                    setDrawingMode(false)
                }
            }
            topRow.addView(collapseBtn)

            attachDragListener(topRow)
            panel.addView(topRow)

            // Row 2: Brush Styles (Glow / Highlight / Pen)
            val styleRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, (8 * density).toInt(), 0, (8 * density).toInt())
            }
            val styles = listOf(
                MagicBrushStyle.MAGIC_GLOW to "Glow",
                MagicBrushStyle.HIGHLIGHTER to "Highlight",
                MagicBrushStyle.PEN to "Pen"
            )
            styles.forEachIndexed { idx, (style, label) ->
                if (idx > 0) styleRow.addView(spacerView(6))
                val selected = activeStyle == style
                val chip = TextView(context).apply {
                    text = label
                    textSize = 11f
                    setTextColor(if (selected) Color.WHITE else Color.parseColor("#9BA4BD"))
                    setPadding((10 * density).toInt(), (5 * density).toInt(), (10 * density).toInt(), (5 * density).toInt())
                    background = GradientDrawable().apply {
                        cornerRadius = 50f * density
                        setColor(
                            if (selected) Color.parseColor("#3B82F6")
                            else Color.parseColor("#1B1F2E")
                        )
                    }
                    setOnClickListener {
                        activeStyle = style
                        if (!isDrawingActive) {
                            setDrawingMode(true)
                        } else {
                            rebuildDockUi()
                        }
                    }
                }
                styleRow.addView(chip)
            }
            panel.addView(styleRow)

            // Row 3: Color Swatches
            val colorRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            MagicBrushColor.entries.forEachIndexed { idx, colorOption ->
                if (idx > 0) colorRow.addView(spacerView(8))
                val selected = activeColor == colorOption
                val dotSize = (26 * density).toInt()
                val swatch = View(context).apply {
                    layoutParams = LinearLayout.LayoutParams(dotSize, dotSize)
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(colorOption.argb.toInt())
                        if (selected) {
                            setStroke((2.5f * density).toInt().coerceAtLeast(3), Color.WHITE)
                        } else {
                            setStroke((1f * density).toInt(), Color.parseColor("#55FFFFFF"))
                        }
                    }
                    setOnClickListener {
                        activeColor = colorOption
                        if (!isDrawingActive) {
                            setDrawingMode(true)
                        } else {
                            rebuildDockUi()
                        }
                    }
                }
                colorRow.addView(swatch)
            }
            panel.addView(colorRow)

            container.addView(panel)
        }
    }

    private fun makeCircleIconButton(iconRes: Int, onClick: () -> Unit): FrameLayout {
        val sz = (32 * density).toInt()
        val btn = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(sz, sz)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#252A3D"))
            }
            setOnClickListener { onClick() }
        }
        val iv = ImageView(context).apply {
            val pad = (7 * density).toInt()
            setPadding(pad, pad, pad, pad)
            setImageDrawable(ContextCompat.getDrawable(context, iconRes))
            setColorFilter(Color.WHITE)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        btn.addView(iv)
        return btn
    }

    private fun spacerView(widthDp: Int): View = View(context).apply {
        layoutParams = LinearLayout.LayoutParams((widthDp * density).toInt(), 1)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragOrClick(view: View, onClick: () -> Unit) {
        var startX = 0
        var startY = 0
        var touchStartX = 0f
        var touchStartY = 0f
        var moved = false

        view.setOnTouchListener { _, event ->
            val params = dockParams ?: return@setOnTouchListener false
            val root = dockView ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchStartX = event.rawX
                    touchStartY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - touchStartX
                    val dy = event.rawY - touchStartY
                    if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
                        moved = true
                    }
                    params.x = startX + dx.toInt()
                    params.y = startY + dy.toInt()
                    runCatching { windowManager.updateViewLayout(root, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        onClick()
                    }
                    true
                }
                else -> false
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragListener(view: View) {
        var startX = 0
        var startY = 0
        var touchStartX = 0f
        var touchStartY = 0f

        view.setOnTouchListener { _, event ->
            val params = dockParams ?: return@setOnTouchListener false
            val root = dockView ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchStartX = event.rawX
                    touchStartY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX + (event.rawX - touchStartX).toInt()
                    params.y = startY + (event.rawY - touchStartY).toInt()
                    runCatching { windowManager.updateViewLayout(root, params) }
                    true
                }
                else -> false
            }
        }
    }

    private inner class AnnotationCanvasView(context: Context) : View(context) {
        private var currentPath: Path? = null
        private var lastX = 0f
        private var lastY = 0f

        private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (!isDrawingActive) return false
            val x = event.x
            val y = event.y
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    val path = Path().apply {
                        moveTo(x, y)
                        lineTo(x + 0.1f, y + 0.1f)
                    }
                    currentPath = path
                    lastX = x
                    lastY = y
                    strokes.add(
                        BrushStroke(
                            path = path,
                            colorInt = activeColor.argb.toInt(),
                            widthPx = activeSize.dp * density,
                            style = activeStyle
                        )
                    )
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val path = currentPath ?: return false
                    val midX = (lastX + x) / 2f
                    val midY = (lastY + y) / 2f
                    path.quadTo(lastX, lastY, midX, midY)
                    lastX = x
                    lastY = y
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    currentPath?.lineTo(x, y)
                    currentPath = null
                    invalidate()
                    return true
                }
            }
            return super.onTouchEvent(event)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            for (stroke in strokes) {
                when (stroke.style) {
                    MagicBrushStyle.MAGIC_GLOW -> {
                        glowPaint.color = stroke.colorInt
                        glowPaint.alpha = 85
                        glowPaint.strokeWidth = stroke.widthPx * 2.5f
                        canvas.drawPath(stroke.path, glowPaint)

                        corePaint.color = stroke.colorInt
                        corePaint.alpha = 245
                        corePaint.strokeWidth = stroke.widthPx
                        canvas.drawPath(stroke.path, corePaint)

                        // Inner bright shimmer core
                        corePaint.color = Color.WHITE
                        corePaint.alpha = 180
                        corePaint.strokeWidth = (stroke.widthPx * 0.35f).coerceAtLeast(2f)
                        canvas.drawPath(stroke.path, corePaint)
                    }
                    MagicBrushStyle.HIGHLIGHTER -> {
                        corePaint.color = stroke.colorInt
                        corePaint.alpha = 98
                        corePaint.strokeWidth = stroke.widthPx * 2.6f
                        canvas.drawPath(stroke.path, corePaint)
                    }
                    MagicBrushStyle.PEN -> {
                        corePaint.color = stroke.colorInt
                        corePaint.alpha = 255
                        corePaint.strokeWidth = stroke.widthPx
                        canvas.drawPath(stroke.path, corePaint)
                    }
                }
            }
        }
    }
}
