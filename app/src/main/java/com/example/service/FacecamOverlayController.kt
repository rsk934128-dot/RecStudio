package com.example.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.example.model.FacecamShape
import com.example.model.FacecamSize

class FacecamOverlayController(private val context: Context) : LifecycleOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    private val windowManager = context.getSystemService(WindowManager::class.java)
    private var containerView: FrameLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var isShowing = false

    @SuppressLint("ClickableViewAccessibility")
    fun show(
        useFrontCamera: Boolean,
        shape: FacecamShape,
        sizeOption: FacecamSize
    ) {
        if (isShowing) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(context)) {
            return
        }

        val density = context.resources.displayMetrics.density
        val sizePx = (sizeOption.dp * density).toInt().coerceAtLeast(160)
        val borderPx = (3f * density).toInt().coerceAtLeast(4)
        val cornerRadiusPx = if (shape == FacecamShape.CIRCLE) sizePx / 2f else (22f * density)

        val container = FrameLayout(context).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#10131C"))
                setStroke(borderPx, Color.parseColor("#FF3B5C"))
                cornerRadius = cornerRadiusPx
            }
            setPadding(borderPx, borderPx, borderPx, borderPx)
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, cornerRadiusPx)
                }
            }
        }

        val previewView = PreviewView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
            clipToOutline = true
            val innerCorner = (cornerRadiusPx - borderPx).coerceAtLeast(0f)
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, innerCorner)
                }
            }
        }
        container.addView(previewView)

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (24 * density).toInt()
            y = (120 * density).toInt()
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f

        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - initialTouchX).toInt()
                    params.y = initialY + (event.rawY - initialTouchY).toInt()
                    runCatching { windowManager.updateViewLayout(container, params) }
                    true
                }
                else -> false
            }
        }

        runCatching {
            windowManager.addView(container, params)
            containerView = container
            layoutParams = params
            isShowing = true

            lifecycleRegistry.currentState = Lifecycle.State.CREATED
            lifecycleRegistry.currentState = Lifecycle.State.STARTED
            lifecycleRegistry.currentState = Lifecycle.State.RESUMED

            bindCamera(previewView, useFrontCamera)
        }.onFailure {
            dismiss()
        }
    }

    private fun bindCamera(previewView: PreviewView, useFrontCamera: Boolean) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener(
            {
                if (!isShowing) return@addListener
                runCatching {
                    val cameraProvider = providerFuture.get()
                    val preview = Preview.Builder().build().apply {
                        surfaceProvider = previewView.surfaceProvider
                    }
                    val preferred = if (useFrontCamera) {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    } else {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    }
                    val fallback = if (useFrontCamera) {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    } else {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    }
                    val selector = when {
                        cameraProvider.hasCamera(preferred) -> preferred
                        cameraProvider.hasCamera(fallback) -> fallback
                        else -> null
                    }
                    cameraProvider.unbindAll()
                    if (selector != null) {
                        cameraProvider.bindToLifecycle(this, selector, preview)
                    }
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    fun dismiss() {
        if (!isShowing && containerView == null) return
        isShowing = false
        runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() }
        runCatching {
            if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.CREATED)) {
                lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
            }
        }
        containerView?.let { view ->
            runCatching { windowManager.removeViewImmediate(view) }
        }
        containerView = null
        layoutParams = null
    }
}
