package com.gymisland.timer

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class TimerForegroundService : Service() {

    companion object {
        const val ACTION_START_WORKOUT = "com.gymisland.timer.START_WORKOUT"
        const val ACTION_START_REST = "com.gymisland.timer.START_REST"
        const val ACTION_ADD_15S = "com.gymisland.timer.ADD_15S"
        const val ACTION_ADJUST_SEC = "com.gymisland.timer.ADJUST_SEC"
        const val ACTION_NEXT_SET = "com.gymisland.timer.NEXT_SET"
        const val ACTION_ALARM_FIRED = "com.gymisland.timer.ALARM_FIRED"
        const val ACTION_REFRESH_UI = "com.gymisland.timer.REFRESH_UI"
        const val ACTION_RESET_EDGE_POS = "com.gymisland.timer.RESET_EDGE_POS"
        const val ACTION_STOP = "com.gymisland.timer.STOP"

        const val EXTRA_DELTA_SEC = "delta_sec"
        const val EXTRA_CUSTOM_REST_SEC = "custom_rest_sec"

        fun sendAction(context: Context, action: String, extras: (Intent.() -> Unit)? = null) {
            val intent = Intent(context, TimerForegroundService::class.java).apply {
                this.action = action
                extras?.invoke(this)
            }
            if (action == ACTION_STOP) {
                context.startService(intent)
            } else {
                context.startForegroundService(intent)
            }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var tickerJob: Job? = null
    private lateinit var overlay: EdgeDockOverlay

    override fun onCreate() {
        super.onCreate()
        WorkoutStore.init(this)
        overlay = EdgeDockOverlay(
            context = this,
            onOpenApp = { openMainActivity() }
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        WorkoutStore.init(this)
        ensureForeground()

        when (intent?.action) {
            ACTION_START_WORKOUT -> {
                cancelExactAlarm()
                WorkoutStore.startWorkout()
                stopTicker()
                if (WorkoutStore.state.value.phase == TimerPhase.COMPLETED) {
                    finishServiceCleanly()
                    return START_NOT_STICKY
                }
                syncUiAndNotification()
            }

            ACTION_START_REST -> {
                val custom = intent.getIntExtra(EXTRA_CUSTOM_REST_SEC, -1).takeIf { it > 0 }
                handleStartRest(custom)
            }

            ACTION_ADD_15S -> {
                handleAdjustSeconds(15)
            }

            ACTION_ADJUST_SEC -> {
                val delta = intent.getIntExtra(EXTRA_DELTA_SEC, 15)
                handleAdjustSeconds(delta)
            }

            ACTION_NEXT_SET -> {
                handleNextSet()
            }

            ACTION_ALARM_FIRED -> {
                if (WorkoutStore.markRestFinishedFromAlarm()) {
                    onRestFinished()
                } else {
                    syncUiAndNotification()
                }
            }

            ACTION_RESET_EDGE_POS -> {
                val s = WorkoutStore.state.value.settings
                overlay.resetPosition(s.edgeDockRight, s.edgeDockYFraction)
                syncUiAndNotification()
            }

            ACTION_REFRESH_UI -> {
                if (WorkoutStore.state.value.phase == TimerPhase.COMPLETED) {
                    finishServiceCleanly()
                    return START_NOT_STICKY
                }
                syncUiAndNotification()
            }

            ACTION_STOP -> {
                cancelExactAlarm()
                stopTicker()
                WorkoutStore.stopWorkout()
                overlay.hide()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }

            else -> {
                syncUiAndNotification()
            }
        }

        return START_STICKY
    }

    private fun handleStartRest(customSec: Int?) {
        val finishedAll = WorkoutStore.completeCurrentSetAndRest(customSec)
        if (finishedAll) {
            val state = WorkoutStore.state.value
            AlertFeedback.triggerRestComplete(
                context = this,
                playSound = state.settings.soundEnabled,
                vibrate = state.settings.vibrateEnabled
            )
            finishServiceCleanly()
            return
        }
        val state = WorkoutStore.state.value
        scheduleExactAlarm(state.targetEndRealtimeMs)
        startTicker()
        syncUiAndNotification()
    }

    private fun handleAdjustSeconds(deltaSec: Int) {
        WorkoutStore.adjustRestSeconds(deltaSec)
        val state = WorkoutStore.state.value
        if (state.phase == TimerPhase.RESTING) {
            scheduleExactAlarm(state.targetEndRealtimeMs)
            startTicker()
        }
        syncUiAndNotification()
    }

    private fun handleNextSet() {
        cancelExactAlarm()
        stopTicker()
        val completed = WorkoutStore.beginNextSet()
        if (completed) {
            finishServiceCleanly()
            return
        }
        syncUiAndNotification()
    }

    private fun finishServiceCleanly() {
        cancelExactAlarm()
        stopTicker()
        overlay.hide()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = serviceScope.launch {
            var lastSecondRendered = -1L
            while (true) {
                val finished = WorkoutStore.tickRemaining()
                if (finished) {
                    onRestFinished()
                    break
                }
                val state = WorkoutStore.state.value
                val sec = (state.remainingMs + 999L) / 1000L
                if (sec != lastSecondRendered) {
                    lastSecondRendered = sec
                    overlay.showOrUpdate(state)
                    updateNotification(state)
                }
                delay(200L)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun onRestFinished() {
        cancelExactAlarm()
        stopTicker()
        val state = WorkoutStore.state.value
        AlertFeedback.triggerRestComplete(
            context = this,
            playSound = state.settings.soundEnabled,
            vibrate = state.settings.vibrateEnabled
        )
        syncUiAndNotification()
    }

    private fun syncUiAndNotification() {
        val state = WorkoutStore.state.value
        overlay.showOrUpdate(state)
        updateNotification(state)
    }

    private fun ensureForeground() {
        val notification = NotificationHelper.buildNotification(this, WorkoutStore.state.value)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NotificationHelper.NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NotificationHelper.NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(state: WorkoutState) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(
            NotificationHelper.NOTIFICATION_ID,
            NotificationHelper.buildNotification(this, state)
        )
    }

    private fun scheduleExactAlarm(triggerAtElapsedRealtime: Long) {
        if (triggerAtElapsedRealtime <= 0L) return
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = alarmPendingIntent()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    triggerAtElapsedRealtime,
                    pendingIntent
                )
            } else {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    triggerAtElapsedRealtime,
                    pendingIntent
                )
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                triggerAtElapsedRealtime,
                pendingIntent
            )
        }
    }

    private fun cancelExactAlarm() {
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(alarmPendingIntent())
    }

    private fun alarmPendingIntent(): PendingIntent {
        val intent = Intent(this, RestAlarmReceiver::class.java)
        return PendingIntent.getBroadcast(
            this,
            2001,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun openMainActivity() {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        startActivity(intent)
    }

    override fun onDestroy() {
        cancelExactAlarm()
        stopTicker()
        overlay.hide()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
