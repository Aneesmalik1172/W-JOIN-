package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.example.GroupFlowApplication
import com.example.MainActivity
import com.example.R
import com.example.data.local.AutomationStep
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class FloatingControlService : Service() {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
  private var windowManager: WindowManager? = null
  private var overlayRoot: LinearLayout? = null
  private var statusLabel: TextView? = null
  private var actionButton: Button? = null
  private var closeButton: Button? = null

  private val controller: AutomationController
    get() = (application as GroupFlowApplication).automationController

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onCreate() {
    super.onCreate()
    createNotificationChannel()
    windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager

    scope.launch {
      controller.state.collectLatest { state ->
        updateOverlayAndNotification(state)
      }
    }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_STOP -> {
        controller.stopAutomation(byUser = true)
      }
      ACTION_RESUME -> {
        controller.resumeFromOverlay()
      }
      ACTION_DISMISS -> {
        removeOverlay()
        stopForegroundAndSelf()
        return START_NOT_STICKY
      }
      else -> {
        startForegroundCompat(buildNotification(controller.state.value))
        showOverlayIfPermitted()
      }
    }
    return START_STICKY
  }

  override fun onDestroy() {
    removeOverlay()
    scope.cancel()
    super.onDestroy()
  }

  private fun showOverlayIfPermitted() {
    if (overlayRoot != null) return
    if (!Settings.canDrawOverlays(this)) return

    val density = resources.displayMetrics.density
    val padH = (12 * density).toInt()
    val padV = (8 * density).toInt()

    val container =
      LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(padH, padV, padH, padV)
        background =
          GradientDrawable().apply {
            setColor(Color.parseColor("#EE101917"))
            cornerRadius = 24 * density
            setStroke((1.5f * density).toInt(), Color.parseColor("#25D366"))
          }
        elevation = 12 * density
      }

    val infoText =
      TextView(this).apply {
        setTextColor(Color.parseColor("#F1F7F4"))
        textSize = 12.5f
        maxLines = 2
        setPadding(0, 0, (10 * density).toInt(), 0)
        text = "GroupFlow Active"
      }

    val primaryBtn =
      Button(this).apply {
        text = "STOP"
        textSize = 12f
        setTextColor(Color.WHITE)
        minHeight = (36 * density).toInt()
        minimumHeight = (36 * density).toInt()
        setPadding((12 * density).toInt(), 0, (12 * density).toInt(), 0)
        background =
          GradientDrawable().apply {
            setColor(Color.parseColor("#F43F5E"))
            cornerRadius = 18 * density
          }
        setOnClickListener {
          val cur = controller.state.value
          if (cur.isRunning) {
            controller.stopAutomation(byUser = true)
          } else if (cur.step == AutomationStep.STOPPED || cur.step == AutomationStep.ERROR) {
            controller.resumeFromOverlay()
          } else {
            val openApp =
              Intent(this@FloatingControlService, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
              }
            startActivity(openApp)
          }
        }
      }

    val dismissBtn =
      Button(this).apply {
        text = "✕"
        textSize = 12f
        setTextColor(Color.parseColor("#97ACA3"))
        minWidth = (34 * density).toInt()
        minimumWidth = (34 * density).toInt()
        minHeight = (34 * density).toInt()
        minimumHeight = (34 * density).toInt()
        setPadding((6 * density).toInt(), 0, (6 * density).toInt(), 0)
        background = null
        visibility = View.GONE
        setOnClickListener {
          removeOverlay()
          stopForegroundAndSelf()
        }
      }

    container.addView(infoText)
    container.addView(primaryBtn)
    container.addView(dismissBtn)

    val layoutType =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
      } else {
        @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
      }

    val params =
      WindowManager.LayoutParams(
          WindowManager.LayoutParams.WRAP_CONTENT,
          WindowManager.LayoutParams.WRAP_CONTENT,
          layoutType,
          WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
          PixelFormat.TRANSLUCENT,
        )
        .apply {
          gravity = Gravity.TOP or Gravity.END
          x = (16 * density).toInt()
          y = (140 * density).toInt()
        }

    // Draggable floating pill
    var initialX = 0
    var initialY = 0
    var touchX = 0f
    var touchY = 0f
    container.setOnTouchListener { _, event ->
      when (event.action) {
        MotionEvent.ACTION_DOWN -> {
          initialX = params.x
          initialY = params.y
          touchX = event.rawX
          touchY = event.rawY
          true
        }
        MotionEvent.ACTION_MOVE -> {
          params.x = initialX - (event.rawX - touchX).toInt()
          params.y = initialY + (event.rawY - touchY).toInt()
          runCatching { windowManager?.updateViewLayout(container, params) }
          true
        }
        else -> false
      }
    }

    runCatching {
      windowManager?.addView(container, params)
      overlayRoot = container
      statusLabel = infoText
      actionButton = primaryBtn
      closeButton = dismissBtn
    }
  }

  private fun updateOverlayAndNotification(state: LiveAutomationState) {
    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    nm.notify(NOTIFICATION_ID, buildNotification(state))

    val label = statusLabel ?: return
    val btn = actionButton ?: return
    val close = closeButton ?: return
    val density = resources.displayMetrics.density

    val counter =
      if (state.totalPendingInBatch > 0) "${state.processedCount}/${state.totalPendingInBatch}"
      else ""
    label.text =
      when {
        state.isRunning && state.currentEntry != null ->
          "#$counter · ${state.currentEntry.normalizedNumber}"
        state.isRunning -> state.step.label
        state.step == AutomationStep.STOPPED -> "Paused #${state.currentOrderIndex}"
        state.step == AutomationStep.COMPLETED -> "Done ($counter)"
        else -> "Paused"
      }

    if (state.isRunning) {
      btn.text = "STOP"
      btn.background =
        GradientDrawable().apply {
          setColor(Color.parseColor("#F43F5E"))
          cornerRadius = 18 * density
        }
      close.visibility = View.GONE
    } else if (state.step == AutomationStep.STOPPED || state.step == AutomationStep.ERROR) {
      btn.text = "RESUME"
      btn.background =
        GradientDrawable().apply {
          setColor(Color.parseColor("#25D366"))
          cornerRadius = 18 * density
        }
      close.visibility = View.VISIBLE
    } else {
      btn.text = "OPEN APP"
      btn.background =
        GradientDrawable().apply {
          setColor(Color.parseColor("#2DD4BF"))
          cornerRadius = 18 * density
        }
      close.visibility = View.VISIBLE
    }
  }

  private fun removeOverlay() {
    overlayRoot?.let { view ->
      runCatching { windowManager?.removeView(view) }
    }
    overlayRoot = null
    statusLabel = null
    actionButton = null
    closeButton = null
  }

  private fun stopForegroundAndSelf() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
      stopForeground(STOP_FOREGROUND_REMOVE)
    } else {
      @Suppress("DEPRECATION") stopForeground(true)
    }
    stopSelf()
  }

  private fun startForegroundCompat(notification: Notification) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      startForeground(
        NOTIFICATION_ID,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
      )
    } else {
      startForeground(NOTIFICATION_ID, notification)
    }
  }

  private fun buildNotification(state: LiveAutomationState): Notification {
    val channelId = getString(R.string.notif_channel_id)
    val openIntent =
      PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val actionIntent =
      if (state.isRunning) {
        PendingIntent.getService(
          this,
          1,
          Intent(this, FloatingControlService::class.java).apply { action = ACTION_STOP },
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
      } else {
        PendingIntent.getService(
          this,
          2,
          Intent(this, FloatingControlService::class.java).apply { action = ACTION_RESUME },
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
      }

    val title =
      if (state.isRunning) "Auto-Adding to ${state.targetGroupTitle}"
      else "GroupFlow · ${state.step.label}"

    return NotificationCompat.Builder(this, channelId)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle(title)
      .setContentText(state.statusMessage)
      .setContentIntent(openIntent)
      .setOngoing(state.isRunning)
      .setOnlyAlertOnce(true)
      .addAction(0, if (state.isRunning) "Stop" else "Resume", actionIntent)
      .build()
  }

  private fun createNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val channel =
        NotificationChannel(
          getString(R.string.notif_channel_id),
          getString(R.string.notif_channel_name),
          NotificationManager.IMPORTANCE_LOW,
        ).apply { description = getString(R.string.notif_channel_desc) }
      val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      nm.createNotificationChannel(channel)
    }
  }

  companion object {
    private const val NOTIFICATION_ID = 4092

    const val ACTION_START = "com.example.service.FLOAT_START"
    const val ACTION_STOP = "com.example.service.FLOAT_STOP"
    const val ACTION_RESUME = "com.example.service.FLOAT_RESUME"
    const val ACTION_DISMISS = "com.example.service.FLOAT_DISMISS"

    fun start(context: Context) {
      val intent =
        Intent(context, FloatingControlService::class.java).apply { action = ACTION_START }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        context.startForegroundService(intent)
      } else {
        context.startService(intent)
      }
    }

    fun dismiss(context: Context) {
      val intent =
        Intent(context, FloatingControlService::class.java).apply { action = ACTION_DISMISS }
      runCatching { context.startService(intent) }
    }
  }
}
