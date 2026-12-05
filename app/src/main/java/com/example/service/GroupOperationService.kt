package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.GroupFlowApplication
import com.example.MainActivity
import com.example.R
import com.example.data.local.OperationSessionEntity
import com.example.data.local.OperationStatus
import com.example.data.local.SessionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class GroupOperationService : Service() {

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private val app: GroupFlowApplication
    get() = application as GroupFlowApplication

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onCreate() {
    super.onCreate()
    createNotificationChannel()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_START -> handleStart()
      ACTION_CONFIRM_GROUP -> handleConfirmGroup()
      ACTION_PAUSE -> handlePause()
      ACTION_RESUME -> handleResume()
      ACTION_STEP_OUTCOME -> {
        val entryId = intent.getLongExtra(EXTRA_ENTRY_ID, -1L)
        val statusName = intent.getStringExtra(EXTRA_OUTCOME_STATUS)
        val reason = intent.getStringExtra(EXTRA_OUTCOME_REASON)
        if (entryId > 0 && statusName != null) {
          val status =
            runCatching { OperationStatus.valueOf(statusName) }
              .getOrDefault(OperationStatus.FAILED)
          handleStepOutcome(entryId, status, reason)
        }
      }
      ACTION_STOP -> handleStop()
    }
    return START_STICKY
  }

  private fun handleStart() {
    serviceScope.launch {
      val repo = app.repository
      val network = app.connectivityObserver.networkStatus.value
      val targetGroup = repo.getActiveTargetGroup()
      val pending = repo.getPendingValidEntries()

      if (!network.isOnline) {
        repo.upsertSession(
          OperationSessionEntity(
            sessionState = SessionState.STOPPED.name,
            targetGroupTitle = targetGroup?.groupTitle.orEmpty(),
            lastError = "No internet connection. WhatsApp operations require an active network.",
            updatedAt = System.currentTimeMillis(),
          )
        )
        stopSelf()
        return@launch
      }

      if (targetGroup == null || !targetGroup.isConfirmedByUser) {
        repo.upsertSession(
          OperationSessionEntity(
            sessionState = SessionState.STOPPED.name,
            lastError = "Target WhatsApp group is not confirmed.",
            updatedAt = System.currentTimeMillis(),
          )
        )
        stopSelf()
        return@launch
      }

      if (pending.isEmpty()) {
        repo.upsertSession(
          OperationSessionEntity(
            sessionState = SessionState.COMPLETED.name,
            targetGroupTitle = targetGroup.groupTitle,
            processedCount = 0,
            totalInBatch = 0,
            lastError = null,
            updatedAt = System.currentTimeMillis(),
          )
        )
        stopSelf()
        return@launch
      }

      val first = pending.first()
      val session =
        OperationSessionEntity(
          sessionState = SessionState.AWAITING_GROUP_CONFIRM.name,
          targetGroupTitle = targetGroup.groupTitle,
          currentEntryId = first.id,
          currentPhoneNumber = first.normalizedNumber,
          processedCount = 0,
          totalInBatch = pending.size,
          lastError = null,
          updatedAt = System.currentTimeMillis(),
        )
      repo.upsertSession(session)
      startForegroundCompat(
        buildNotification(
          title = "Confirm target group: ${targetGroup.groupTitle}",
          body = "${pending.size} pending numbers ready. Verify group & admin access.",
          isPaused = false,
        )
      )
    }
  }

  private fun handleConfirmGroup() {
    serviceScope.launch {
      val repo = app.repository
      val current = repo.getSessionSnapshot() ?: return@launch
      val pending = repo.getPendingValidEntries()
      if (pending.isEmpty()) {
        repo.upsertSession(
          current.copy(
            sessionState = SessionState.COMPLETED.name,
            currentEntryId = null,
            currentPhoneNumber = null,
            updatedAt = System.currentTimeMillis(),
          )
        )
        stopForegroundAndSelf()
        return@launch
      }

      val next = pending.first()
      val updated =
        current.copy(
          sessionState = SessionState.AWAITING_MEMBER_CONFIRM.name,
          currentEntryId = next.id,
          currentPhoneNumber = next.normalizedNumber,
          updatedAt = System.currentTimeMillis(),
        )
      repo.upsertSession(updated)
      updateNotification(
        title = "Adding to ${updated.targetGroupTitle}",
        body = "Current: ${next.normalizedNumber} (${updated.processedCount}/${updated.totalInBatch})",
        isPaused = false,
      )
    }
  }

  private fun handlePause() {
    serviceScope.launch {
      val repo = app.repository
      val current = repo.getSessionSnapshot() ?: return@launch
      val updated =
        current.copy(
          sessionState = SessionState.PAUSED.name,
          updatedAt = System.currentTimeMillis(),
        )
      repo.upsertSession(updated)
      updateNotification(
        title = "Operation Paused · ${updated.targetGroupTitle}",
        body = "Progress saved locally (${updated.processedCount}/${updated.totalInBatch}).",
        isPaused = true,
      )
    }
  }

  private fun handleResume() {
    serviceScope.launch {
      val repo = app.repository
      val current = repo.getSessionSnapshot() ?: return@launch
      val network = app.connectivityObserver.networkStatus.value
      if (!network.isOnline) {
        repo.upsertSession(
          current.copy(
            lastError = "Cannot resume while offline. Reconnect to internet first.",
            updatedAt = System.currentTimeMillis(),
          )
        )
        return@launch
      }
      val pending = repo.getPendingValidEntries()
      if (pending.isEmpty()) {
        repo.upsertSession(
          current.copy(
            sessionState = SessionState.COMPLETED.name,
            currentEntryId = null,
            currentPhoneNumber = null,
            lastError = null,
            updatedAt = System.currentTimeMillis(),
          )
        )
        stopForegroundAndSelf()
        return@launch
      }
      val next =
        current.currentEntryId?.let { id -> pending.firstOrNull { it.id == id } } ?: pending.first()
      val nextState =
        if (current.sessionState == SessionState.AWAITING_GROUP_CONFIRM.name) {
          SessionState.AWAITING_GROUP_CONFIRM.name
        } else {
          SessionState.AWAITING_MEMBER_CONFIRM.name
        }
      val updated =
        current.copy(
          sessionState = nextState,
          currentEntryId = next.id,
          currentPhoneNumber = next.normalizedNumber,
          lastError = null,
          updatedAt = System.currentTimeMillis(),
        )
      repo.upsertSession(updated)
      startForegroundCompat(
        buildNotification(
          title = "Resumed · ${updated.targetGroupTitle}",
          body = "Current: ${next.normalizedNumber} (${updated.processedCount}/${updated.totalInBatch})",
          isPaused = false,
        )
      )
    }
  }

  private fun handleStepOutcome(entryId: Long, status: OperationStatus, reason: String?) {
    serviceScope.launch {
      val repo = app.repository
      val current = repo.getSessionSnapshot() ?: return@launch
      val entry = repo.getEntryById(entryId) ?: return@launch

      repo.recordMemberOutcome(
        entry = entry,
        groupTitle = current.targetGroupTitle,
        newStatus = status,
        reason = reason?.takeIf { it.isNotBlank() },
      )

      val remaining = repo.getPendingValidEntries()
      val newProcessed = current.processedCount + 1
      if (remaining.isEmpty()) {
        repo.upsertSession(
          current.copy(
            sessionState = SessionState.COMPLETED.name,
            currentEntryId = null,
            currentPhoneNumber = null,
            processedCount = newProcessed,
            lastError = null,
            updatedAt = System.currentTimeMillis(),
          )
        )
        stopForegroundAndSelf()
      } else {
        val next = remaining.first()
        val updated =
          current.copy(
            sessionState = SessionState.AWAITING_MEMBER_CONFIRM.name,
            currentEntryId = next.id,
            currentPhoneNumber = next.normalizedNumber,
            processedCount = newProcessed,
            lastError = null,
            updatedAt = System.currentTimeMillis(),
          )
        repo.upsertSession(updated)
        updateNotification(
          title = "Adding to ${updated.targetGroupTitle}",
          body = "Next: ${next.normalizedNumber} ($newProcessed/${updated.totalInBatch})",
          isPaused = false,
        )
      }
    }
  }

  private fun handleStop() {
    serviceScope.launch {
      val repo = app.repository
      val current = repo.getSessionSnapshot()
      if (current != null) {
        repo.upsertSession(
          current.copy(
            sessionState = SessionState.STOPPED.name,
            currentEntryId = null,
            currentPhoneNumber = null,
            updatedAt = System.currentTimeMillis(),
          )
        )
      }
      stopForegroundAndSelf()
    }
  }

  override fun onTaskRemoved(rootIntent: Intent?) {
    serviceScope.launch { app.repository.markInterruptedIfWasRunning() }
    super.onTaskRemoved(rootIntent)
  }

  override fun onDestroy() {
    serviceScope.cancel()
    super.onDestroy()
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

  private fun updateNotification(title: String, body: String, isPaused: Boolean) {
    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    nm.notify(NOTIFICATION_ID, buildNotification(title, body, isPaused))
  }

  private fun buildNotification(title: String, body: String, isPaused: Boolean): Notification {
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

    val pauseOrResumeAction =
      if (isPaused) {
        val resumePi =
          PendingIntent.getService(
            this,
            1,
            Intent(this, GroupOperationService::class.java).apply { action = ACTION_RESUME },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
          )
        NotificationCompat.Action(0, getString(R.string.notif_action_resume), resumePi)
      } else {
        val pausePi =
          PendingIntent.getService(
            this,
            2,
            Intent(this, GroupOperationService::class.java).apply { action = ACTION_PAUSE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
          )
        NotificationCompat.Action(0, getString(R.string.notif_action_pause), pausePi)
      }

    val stopPi =
      PendingIntent.getService(
        this,
        3,
        Intent(this, GroupOperationService::class.java).apply { action = ACTION_STOP },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    return NotificationCompat.Builder(this, channelId)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle(title)
      .setContentText(body)
      .setStyle(NotificationCompat.BigTextStyle().bigText(body))
      .setContentIntent(openIntent)
      .setOngoing(!isPaused)
      .setOnlyAlertOnce(true)
      .addAction(pauseOrResumeAction)
      .addAction(0, getString(R.string.notif_action_stop), stopPi)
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
    private const val NOTIFICATION_ID = 4091

    const val ACTION_START = "com.example.service.ACTION_START"
    const val ACTION_CONFIRM_GROUP = "com.example.service.ACTION_CONFIRM_GROUP"
    const val ACTION_PAUSE = "com.example.service.ACTION_PAUSE"
    const val ACTION_RESUME = "com.example.service.ACTION_RESUME"
    const val ACTION_STEP_OUTCOME = "com.example.service.ACTION_STEP_OUTCOME"
    const val ACTION_STOP = "com.example.service.ACTION_STOP"

    const val EXTRA_ENTRY_ID = "extra_entry_id"
    const val EXTRA_OUTCOME_STATUS = "extra_outcome_status"
    const val EXTRA_OUTCOME_REASON = "extra_outcome_reason"

    fun sendAction(context: Context, action: String) {
      val intent = Intent(context, GroupOperationService::class.java).apply { this.action = action }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && action == ACTION_START) {
        context.startForegroundService(intent)
      } else {
        context.startService(intent)
      }
    }

    fun recordOutcome(
      context: Context,
      entryId: Long,
      status: OperationStatus,
      reason: String? = null,
    ) {
      val intent =
        Intent(context, GroupOperationService::class.java).apply {
          action = ACTION_STEP_OUTCOME
          putExtra(EXTRA_ENTRY_ID, entryId)
          putExtra(EXTRA_OUTCOME_STATUS, status.name)
          putExtra(EXTRA_OUTCOME_REASON, reason.orEmpty())
        }
      context.startService(intent)
    }
  }
}
