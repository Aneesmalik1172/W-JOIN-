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
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.example.GroupFlowApplication
import com.example.MainActivity
import com.example.R
import com.example.data.local.AutomationStep
import com.example.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs

class FloatingControlService : Service() {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
  private var windowManager: WindowManager? = null
  private var overlayParams: WindowManager.LayoutParams? = null
  private var overlayRoot: FrameLayout? = null
  private var circleBubbleView: FrameLayout? = null
  private var expandedCard: LinearLayout? = null

  private var statusLabel: TextView? = null
  private var speedToggleButton: Button? = null
  private var primaryButton: Button? = null
  private var restartButton: Button? = null
  private var closeButton: Button? = null
  private var speedPanel: LinearLayout? = null
  private var customSpeedRow: LinearLayout? = null
  private var customSpeedInput: EditText? = null

  private var isBubbleExpanded = false
  private var isSpeedPanelVisible = false
  private var isCustomEditOpen = false
  private var bubbleAllowedBySettings = false

  private val app: GroupFlowApplication
    get() = application as GroupFlowApplication

  private val controller: AutomationController
    get() = app.automationController

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onCreate() {
    super.onCreate()
    createNotificationChannel()
    windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager

    scope.launch {
      app.preferencesRepository.settingsFlow.collectLatest { settings ->
        bubbleAllowedBySettings = settings.showFloatingBubble
        if (!bubbleAllowedBySettings) {
          removeOverlay()
        } else if (overlayRoot == null && Settings.canDrawOverlays(this@FloatingControlService)) {
          showOverlayIfPermitted()
          updateOverlayAndNotification(controller.state.value)
        }
      }
    }

    scope.launch {
      controller.state.collectLatest { state ->
        updateOverlayAndNotification(state)
      }
    }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_STOP -> controller.stopAutomation(byUser = true)
      ACTION_RESUME -> controller.resumeFromOverlay()
      ACTION_RESTART -> controller.restartFromOverlay()
      ACTION_DISMISS -> {
        removeOverlay()
        stopForegroundAndSelf()
        return START_NOT_STICKY
      }
      else -> {
        startForegroundCompat(buildNotification(controller.state.value))
        if (bubbleAllowedBySettings) {
          showOverlayIfPermitted()
        }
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
    if (!bubbleAllowedBySettings) return
    if (!Settings.canDrawOverlays(this)) return

    val density = resources.displayMetrics.density
    val rootHolder = FrameLayout(this)

    // 1. Collapsed State: Circular W JOIN Logo Bubble (54dp)
    val circleSize = (54 * density).toInt()
    val circleContainer =
      FrameLayout(this).apply {
        layoutParams = FrameLayout.LayoutParams(circleSize, circleSize)
        background =
          GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#0B2F25"))
            setStroke((2f * density).toInt(), Color.parseColor("#25D366"))
          }
        elevation = 12 * density
        visibility = if (isBubbleExpanded) View.GONE else View.VISIBLE
      }

    val circleLogo =
      ImageView(this).apply {
        val pad = (4 * density).toInt()
        layoutParams =
          FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT,
          ).apply { setMargins(pad, pad, pad, pad) }
        setImageResource(R.drawable.img_wjoin_icon_fg)
        scaleType = ImageView.ScaleType.CENTER_CROP
        clipToOutline = true
        outlineProvider =
          object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
              outline.setOval(0, 0, view.width, view.height)
            }
          }
      }
    circleContainer.addView(circleLogo)

    // 2. Expanded State: Full Control Panel
    val padH = (10 * density).toInt()
    val padV = (8 * density).toInt()
    val panelContainer =
      LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(padH, padV, padH, padV)
        background =
          GradientDrawable().apply {
            setColor(Color.parseColor("#F2101917"))
            cornerRadius = 20 * density
            setStroke((1.5f * density).toInt(), Color.parseColor("#25D366"))
          }
        elevation = 12 * density
        visibility = if (isBubbleExpanded) View.VISIBLE else View.GONE
      }

    val topRow =
      LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
      }

    val collapseLogoBtn =
      ImageView(this).apply {
        val sz = (28 * density).toInt()
        layoutParams = LinearLayout.LayoutParams(sz, sz).apply { marginEnd = (6 * density).toInt() }
        setImageResource(R.drawable.img_wjoin_icon_fg)
        scaleType = ImageView.ScaleType.CENTER_CROP
        clipToOutline = true
        outlineProvider =
          object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
              outline.setOval(0, 0, view.width, view.height)
            }
          }
        setOnClickListener { toggleExpanded(false) }
      }

    val infoText =
      TextView(this).apply {
        setTextColor(Color.parseColor("#F1F7F4"))
        textSize = 11.5f
        maxLines = 2
        setPadding(0, 0, (6 * density).toInt(), 0)
        text = "W JOIN"
      }

    val speedBtn =
      makePillButton(
        label = formatSpeedLabel(controller.stepDelayMs.value),
        bgHex = "#1E2D28",
        textHex = "#5EEAD4",
        density = density,
      ) {
        isSpeedPanelVisible = !isSpeedPanelVisible
        if (!isSpeedPanelVisible) {
          isCustomEditOpen = false
          customSpeedRow?.visibility = View.GONE
          setOverlayFocusable(false)
        }
        speedPanel?.visibility = if (isSpeedPanelVisible) View.VISIBLE else View.GONE
      }

    val primaryBtn =
      makePillButton(
        label = "STOP",
        bgHex = "#F43F5E",
        textHex = "#FFFFFF",
        density = density,
      ) {
        val cur = controller.state.value
        if (cur.isRunning) {
          controller.stopAutomation(byUser = true)
        } else if (cur.step == AutomationStep.STOPPED || cur.step == AutomationStep.ERROR) {
          controller.resumeFromOverlay()
        } else {
          openMainApp()
        }
      }

    val restartBtn =
      makePillButton(
        label = "Restart #1",
        bgHex = "#0EA5E9",
        textHex = "#FFFFFF",
        density = density,
      ) {
        controller.restartFromOverlay()
      }.apply { visibility = View.GONE }

    val minimizeBtn =
      Button(this).apply {
        text = "▾"
        textSize = 12f
        setTextColor(Color.parseColor("#97ACA3"))
        minWidth = (28 * density).toInt()
        minimumWidth = (28 * density).toInt()
        minHeight = (30 * density).toInt()
        minimumHeight = (30 * density).toInt()
        setPadding((4 * density).toInt(), 0, (4 * density).toInt(), 0)
        background = null
        setOnClickListener { toggleExpanded(false) }
      }

    val dismissBtn =
      Button(this).apply {
        text = "✕"
        textSize = 12f
        setTextColor(Color.parseColor("#97ACA3"))
        minWidth = (28 * density).toInt()
        minimumWidth = (28 * density).toInt()
        minHeight = (30 * density).toInt()
        minimumHeight = (30 * density).toInt()
        setPadding((4 * density).toInt(), 0, (4 * density).toInt(), 0)
        background = null
        visibility = View.GONE
        setOnClickListener {
          removeOverlay()
          stopForegroundAndSelf()
        }
      }

    topRow.addView(collapseLogoBtn)
    topRow.addView(infoText)
    topRow.addView(speedBtn, marginEndParams(density, 5))
    topRow.addView(primaryBtn, marginEndParams(density, 5))
    topRow.addView(restartBtn, marginEndParams(density, 4))
    topRow.addView(minimizeBtn)
    topRow.addView(dismissBtn)

    // Speed Preset + Custom Panel (Row 2)
    val speedContainer =
      LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        visibility = View.GONE
        setPadding(0, (8 * density).toInt(), 0, 0)
      }

    val presetRow =
      LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
      }

    val presets = listOf("0.15s" to 150L, "0.35s" to 350L, "0.65s" to 650L, "1.2s" to 1200L)
    presets.forEach { (label, ms) ->
      presetRow.addView(
        makePillButton(label, "#182622", "#E2F1EA", density) {
          controller.setStepDelayMs(ms)
        },
        marginEndParams(density, 4),
      )
    }

    presetRow.addView(
      makePillButton("Edit", "#243B34", "#25D366", density) {
        isCustomEditOpen = !isCustomEditOpen
        customSpeedRow?.visibility = if (isCustomEditOpen) View.VISIBLE else View.GONE
        if (isCustomEditOpen) {
          customSpeedInput?.setText(controller.stepDelayMs.value.toString())
          setOverlayFocusable(true)
          customSpeedInput?.requestFocus()
        } else {
          setOverlayFocusable(false)
        }
      }
    )

    val customRow =
      LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        visibility = View.GONE
        setPadding(0, (6 * density).toInt(), 0, 0)
      }

    val customEdit =
      EditText(this).apply {
        hint = "ms (>=150)"
        inputType = InputType.TYPE_CLASS_NUMBER
        textSize = 12f
        setTextColor(Color.WHITE)
        setHintTextColor(Color.parseColor("#8FA39A"))
        minWidth = (92 * density).toInt()
        setPadding((8 * density).toInt(), (4 * density).toInt(), (8 * density).toInt(), (4 * density).toInt())
        background =
          GradientDrawable().apply {
            setColor(Color.parseColor("#182622"))
            cornerRadius = 10 * density
            setStroke((1 * density).toInt(), Color.parseColor("#2DD4BF"))
          }
      }

    val applyCustomBtn =
      makePillButton("Set ms", "#25D366", "#052E16", density) {
        val raw = customEdit.text?.toString()?.trim()?.toLongOrNull()
        val targetMs =
          (raw ?: controller.stepDelayMs.value).coerceIn(
            UserPreferencesRepository.MIN_STEP_DELAY_MS,
            UserPreferencesRepository.MAX_STEP_DELAY_MS,
          )
        controller.setStepDelayMs(targetMs)
        isCustomEditOpen = false
        customRow.visibility = View.GONE
        setOverlayFocusable(false)
      }

    customRow.addView(customEdit, marginEndParams(density, 6))
    customRow.addView(applyCustomBtn)

    speedContainer.addView(presetRow)
    speedContainer.addView(customRow)

    panelContainer.addView(topRow)
    panelContainer.addView(speedContainer)

    rootHolder.addView(circleContainer)
    rootHolder.addView(panelContainer)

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
          x = (14 * density).toInt()
          y = (132 * density).toInt()
        }

    // Drag anywhere + Tap circle to expand!
    var initialX = 0
    var initialY = 0
    var touchX = 0f
    var touchY = 0f
    var moved = false

    val dragTouchListener =
      View.OnTouchListener { _, event ->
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
            val dx = (event.rawX - touchX).toInt()
            val dy = (event.rawY - touchY).toInt()
            if (abs(dx) > 10 || abs(dy) > 10) {
              moved = true
              params.x = initialX - dx
              params.y = initialY + dy
              runCatching { windowManager?.updateViewLayout(rootHolder, params) }
            }
            true
          }
          MotionEvent.ACTION_UP -> {
            if (!moved && !isBubbleExpanded) {
              toggleExpanded(true)
            }
            true
          }
          else -> false
        }
      }

    circleContainer.setOnTouchListener(dragTouchListener)
    panelContainer.setOnTouchListener(dragTouchListener)

    runCatching {
      windowManager?.addView(rootHolder, params)
      overlayParams = params
      overlayRoot = rootHolder
      circleBubbleView = circleContainer
      expandedCard = panelContainer
      statusLabel = infoText
      speedToggleButton = speedBtn
      primaryButton = primaryBtn
      restartButton = restartBtn
      closeButton = dismissBtn
      speedPanel = speedContainer
      customSpeedRow = customRow
      customSpeedInput = customEdit
    }
  }

  private fun toggleExpanded(expand: Boolean) {
    isBubbleExpanded = expand
    if (!expand) {
      isSpeedPanelVisible = false
      isCustomEditOpen = false
      speedPanel?.visibility = View.GONE
      customSpeedRow?.visibility = View.GONE
      setOverlayFocusable(false)
    }
    circleBubbleView?.visibility = if (expand) View.GONE else View.VISIBLE
    expandedCard?.visibility = if (expand) View.VISIBLE else View.GONE
    overlayRoot?.let { root ->
      overlayParams?.let { p -> runCatching { windowManager?.updateViewLayout(root, p) } }
    }
  }

  private fun setOverlayFocusable(focusable: Boolean) {
    val root = overlayRoot ?: return
    val params = overlayParams ?: return
    params.flags =
      if (focusable) {
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
      } else {
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
          WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
      }
    runCatching { windowManager?.updateViewLayout(root, params) }
  }

  private fun makePillButton(
    label: String,
    bgHex: String,
    textHex: String,
    density: Float,
    onClick: () -> Unit,
  ): Button {
    return Button(this).apply {
      text = label
      textSize = 11f
      isAllCaps = false
      setTextColor(Color.parseColor(textHex))
      minWidth = (42 * density).toInt()
      minimumWidth = (42 * density).toInt()
      minHeight = (32 * density).toInt()
      minimumHeight = (32 * density).toInt()
      setPadding((8 * density).toInt(), (2 * density).toInt(), (8 * density).toInt(), (2 * density).toInt())
      background =
        GradientDrawable().apply {
          setColor(Color.parseColor(bgHex))
          cornerRadius = 16 * density
        }
      setOnClickListener { onClick() }
    }
  }

  private fun marginEndParams(density: Float, dp: Int): LinearLayout.LayoutParams {
    return LinearLayout.LayoutParams(
      LinearLayout.LayoutParams.WRAP_CONTENT,
      LinearLayout.LayoutParams.WRAP_CONTENT,
    ).apply { marginEnd = (dp * density).toInt() }
  }

  private fun formatSpeedLabel(ms: Long): String {
    return if (ms < 1000L) "⚡${ms}ms" else "⚡${String.format("%.1fs", ms / 1000f)}"
  }

  private fun openMainApp() {
    val openApp =
      Intent(this, MainActivity::class.java).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
      }
    startActivity(openApp)
  }

  private fun updateOverlayAndNotification(state: LiveAutomationState) {
    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    nm.notify(NOTIFICATION_ID, buildNotification(state))

    val label = statusLabel ?: return
    val speedBtn = speedToggleButton ?: return
    val primary = primaryButton ?: return
    val restart = restartButton ?: return
    val close = closeButton ?: return
    val density = resources.displayMetrics.density

    speedBtn.text = formatSpeedLabel(state.stepDelayMs)

    val counter =
      if (state.totalPendingInBatch > 0) "${state.processedCount}/${state.totalPendingInBatch}"
      else ""
    label.text =
      when {
        state.isRunning && state.currentEntry != null ->
          "#$counter · ${state.creditsRemaining}cr"
        state.isRunning -> "${state.step.label} (${state.creditsRemaining}cr)"
        state.step == AutomationStep.STOPPED -> "Paused #${state.currentOrderIndex} · ${state.creditsRemaining}cr"
        state.step == AutomationStep.ERROR -> "Paused · Retry"
        state.step == AutomationStep.COMPLETED -> "Done ($counter) · ${state.creditsRemaining}cr"
        else -> "W JOIN · ${state.creditsRemaining}cr"
      }

    if (state.isRunning) {
      primary.text = "STOP"
      primary.background =
        GradientDrawable().apply {
          setColor(Color.parseColor("#F43F5E"))
          cornerRadius = 16 * density
        }
      restart.visibility = View.GONE
      close.visibility = View.GONE
    } else if (state.step == AutomationStep.STOPPED || state.step == AutomationStep.ERROR) {
      val resumeIdx = state.currentOrderIndex.coerceAtLeast(1)
      primary.text = "Resume #$resumeIdx"
      primary.background =
        GradientDrawable().apply {
          setColor(Color.parseColor("#25D366"))
          cornerRadius = 16 * density
        }
      restart.text = "Restart #1"
      restart.visibility = View.VISIBLE
      close.visibility = View.VISIBLE
    } else {
      primary.text = "Open App"
      primary.background =
        GradientDrawable().apply {
          setColor(Color.parseColor("#2DD4BF"))
          cornerRadius = 16 * density
        }
      restart.visibility = View.GONE
      close.visibility = View.VISIBLE
    }
  }

  private fun removeOverlay() {
    overlayRoot?.let { view -> runCatching { windowManager?.removeView(view) } }
    overlayRoot = null
    overlayParams = null
    circleBubbleView = null
    expandedCard = null
    statusLabel = null
    speedToggleButton = null
    primaryButton = null
    restartButton = null
    closeButton = null
    speedPanel = null
    customSpeedRow = null
    customSpeedInput = null
    isSpeedPanelVisible = false
    isCustomEditOpen = false
  }

  private fun stopForegroundAndSelf() {
    runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        stopForeground(STOP_FOREGROUND_REMOVE)
      } else {
        @Suppress("DEPRECATION") stopForeground(true)
      }
    }
    runCatching { stopSelf() }
  }

  private fun startForegroundCompat(notification: Notification) {
    runCatching {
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
      if (state.isRunning) "W JOIN · Adding to ${state.targetGroupTitle}"
      else "W JOIN · ${state.step.label}"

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
      runCatching {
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
  }

  companion object {
    private const val NOTIFICATION_ID = 4092

    const val ACTION_START = "com.example.service.FLOAT_START"
    const val ACTION_STOP = "com.example.service.FLOAT_STOP"
    const val ACTION_RESUME = "com.example.service.FLOAT_RESUME"
    const val ACTION_RESTART = "com.example.service.FLOAT_RESTART"
    const val ACTION_DISMISS = "com.example.service.FLOAT_DISMISS"

    fun start(context: Context) {
      val intent =
        Intent(context, FloatingControlService::class.java).apply { action = ACTION_START }
      runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          context.startForegroundService(intent)
        } else {
          context.startService(intent)
        }
      }
    }

    fun dismiss(context: Context) {
      runCatching { context.stopService(Intent(context, FloatingControlService::class.java)) }
    }
  }
}
