package com.vishal.max

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import kotlin.math.abs

class FloatingBubbleService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var prefs: MaxPrefs
    private var bubbleView: View? = null
    private var menuPanelView: View? = null

    companion object {
        private const val CHANNEL_ID = "max_bubble_channel"
        private const val NOTIF_ID = 1001

        fun startBubble(context: Context) {
            val prefs = MaxPrefs(context)
            prefs.isBubbleEnabled = true
            val intent = Intent(context, FloatingBubbleService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopBubble(context: Context) {
            val prefs = MaxPrefs(context)
            prefs.isBubbleEnabled = false
            context.stopService(Intent(context, FloatingBubbleService::class.java))
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        prefs = MaxPrefs(this)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
        startForeground(NOTIF_ID, buildNotification())
        showBubble()
    }

    private fun showBubble() {
        if (bubbleView != null) return

        val accentColor = parseAccentColor(prefs.themeColorHex)
        val sizePx = dpToPx(56)

        val bubble = TextView(this).apply {
            text = "Max"
            setTextColor(Color.WHITE)
            textSize = 13f
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#081626"))
                setStroke(dpToPx(2), accentColor)
            }
            elevation = 10f
        }

        val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            layoutFlag,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dpToPx(8)
            y = dpToPx(220)
        }

        var initialX = 0
        var initialY = 0
        var startTouchX = 0f
        var startTouchY = 0f
        var moved = false

        bubble.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    startTouchX = event.rawX
                    startTouchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (startTouchX - event.rawX).toInt()
                    val dy = (event.rawY - startTouchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) {
                        moved = true
                    }
                    params.x = (initialX + dx).coerceAtLeast(0)
                    params.y = (initialY + dy).coerceAtLeast(0)
                    try {
                        windowManager.updateViewLayout(bubble, params)
                    } catch (_: Exception) {
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        toggleQuickMenu(params.x, params.y)
                    }
                    true
                }
                else -> false
            }
        }

        bubbleView = bubble
        try {
            windowManager.addView(bubble, params)
        } catch (_: Exception) {
            stopSelf()
        }
    }

    private fun toggleQuickMenu(anchorX: Int, anchorY: Int) {
        if (menuPanelView != null) {
            removeMenuPanel()
            return
        }

        val accentColor = parseAccentColor(prefs.themeColorHex)
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpToPx(14), dpToPx(12), dpToPx(14), dpToPx(12))
            background = GradientDrawable().apply {
                cornerRadius = dpToPx(16).toFloat()
                setColor(Color.parseColor("#0B1B2E"))
                setStroke(dpToPx(1), accentColor)
            }
            elevation = 14f
        }

        val openBtn = TextView(this).apply {
            text = "Open Max"
            setTextColor(Color.WHITE)
            textSize = 14f
            setPadding(dpToPx(8), dpToPx(8), dpToPx(8), dpToPx(8))
            setOnClickListener {
                removeMenuPanel()
                val launchIntent = Intent(this@FloatingBubbleService, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                startActivity(launchIntent)
            }
        }

        val muteBtn = TextView(this).apply {
            text = if (prefs.isMuted) "Unmute Voice" else "Mute Voice"
            setTextColor(accentColor)
            textSize = 14f
            setPadding(dpToPx(8), dpToPx(8), dpToPx(8), dpToPx(8))
            setOnClickListener {
                prefs.isMuted = !prefs.isMuted
                text = if (prefs.isMuted) "Unmute Voice" else "Mute Voice"
            }
        }

        val stopBtn = TextView(this).apply {
            text = "Stop"
            setTextColor(Color.parseColor("#FF5C77"))
            textSize = 14f
            setPadding(dpToPx(8), dpToPx(8), dpToPx(8), dpToPx(8))
            setOnClickListener {
                removeMenuPanel()
                prefs.isBubbleEnabled = false
                stopSelf()
            }
        }

        panel.addView(openBtn)
        panel.addView(muteBtn)
        panel.addView(stopBtn)

        val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val panelParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutFlag,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = anchorX + dpToPx(64)
            y = anchorY
        }

        menuPanelView = panel
        try {
            windowManager.addView(panel, panelParams)
        } catch (_: Exception) {
        }
    }

    private fun removeMenuPanel() {
        menuPanelView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }
        menuPanelView = null
    }

    private fun removeBubble() {
        removeMenuPanel()
        bubbleView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }
        bubbleView = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Max Bubble",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val intent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Max")
            .setContentText("Bubble active")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    private fun parseAccentColor(hex: String): Int {
        return try {
            Color.parseColor(hex)
        } catch (_: Exception) {
            Color.parseColor(MaxPrefs.DEFAULT_THEME_COLOR)
        }
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * resources.displayMetrics.density).toInt()
    }

    override fun onDestroy() {
        prefs.isBubbleEnabled = false
        removeBubble()
        super.onDestroy()
    }
}
