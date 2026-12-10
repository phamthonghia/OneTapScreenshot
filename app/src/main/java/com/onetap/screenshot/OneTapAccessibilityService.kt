package com.onetap.screenshot

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.ImageButton
import androidx.annotation.RequiresApi
import java.util.concurrent.Executors

class OneTapAccessibilityService : AccessibilityService() {

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var floatingView: View? = null
    private var isFloatingVisible = false

    companion object {
        private const val TAG = "OneTapA11yService"
        private const val PREFS_NAME = "onetap_prefs"
        private const val KEY_FLOATING_ENABLED = "floating_enabled"
        const val ACTION_CAPTURE_NOW = "com.onetap.screenshot.ACTION_CAPTURE_NOW"
        const val ACTION_UPDATE_FLOATING = "com.onetap.screenshot.ACTION_UPDATE_FLOATING"

        @Volatile
        private var instance: OneTapAccessibilityService? = null

        fun isServiceRunning(): Boolean = instance != null

        fun setFloatingPreference(context: Context, enabled: Boolean) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_FLOATING_ENABLED, enabled)
                .apply()
            instance?.syncFloatingButton()
        }

        fun getFloatingPreference(context: Context): Boolean {
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_FLOATING_ENABLED, false)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        syncFloatingButton()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CAPTURE_NOW -> triggerScreenshot()
            ACTION_UPDATE_FLOATING -> syncFloatingButton()
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Không tự động chụp khi người dùng không thao tác
    }

    override fun onInterrupt() {
        Log.w(TAG, "AccessibilityService interrupted")
    }

    override fun onDestroy() {
        removeFloatingButton()
        instance = null
        executor.shutdown()
        super.onDestroy()
    }

    fun triggerScreenshot() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            Log.e(TAG, "takeScreenshot requires API 30+")
            return
        }
        captureScreenApi30()
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun captureScreenApi30() {
        try {
            takeScreenshot(
                android.view.Display.DEFAULT_DISPLAY,
                executor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshotResult: AccessibilityService.ScreenshotResult) {
                        ScreenshotSaver.saveScreenshot(applicationContext, screenshotResult) { ok, info ->
                            Log.d(TAG, "Save result ok=$ok info=$info")
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        Log.e(TAG, "takeScreenshot failed with errorCode=$errorCode")
                    }
                }
            )
        } catch (e: Exception) {
            Log.e(TAG, "Exception while calling takeScreenshot", e)
        }
    }

    private fun syncFloatingButton() {
        mainHandler.post {
            val shouldShow = getFloatingPreference(this) &&
                Settings.canDrawOverlays(this)
            if (shouldShow) {
                showFloatingButton()
            } else {
                removeFloatingButton()
            }
        }
    }

    private fun showFloatingButton() {
        if (isFloatingVisible || windowManager == null) return

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 24
            y = 320
        }

        val view = LayoutInflater.from(this).inflate(R.layout.floating_trigger, null)
        val btn = view.findViewById<ImageButton>(R.id.btnFloatingShot)

        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        btn.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (touchX - event.rawX).toInt()
                    val dy = (touchY - event.rawY).toInt()
                    if (kotlin.math.abs(dx) > 10 || kotlin.math.abs(dy) > 10) {
                        moved = true
                        params.x = initialX + dx
                        params.y = initialY - dy
                        windowManager?.updateViewLayout(view, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        v.performClick()
                    }
                    true
                }
                else -> false
            }
        }

        btn.setOnClickListener {
            triggerScreenshot()
        }

        try {
            windowManager?.addView(view, params)
            floatingView = view
            isFloatingVisible = true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to add floating button", e)
        }
    }

    private fun removeFloatingButton() {
        if (!isFloatingVisible) return
        try {
            floatingView?.let { windowManager?.removeView(it) }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to remove floating button", e)
        } finally {
            floatingView = null
            isFloatingVisible = false
        }
    }
}
