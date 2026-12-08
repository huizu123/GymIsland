package com.gymisland.timer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import androidx.core.app.NotificationCompat

object NotificationHelper {
    const val CHANNEL_ID = "gym_island_live_timer"
    const val NOTIFICATION_ID = 1001

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "健身组间歇实况计时",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "用于后台保活、状态栏实时倒计时与 Android 实况通知"
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    fun buildNotification(context: Context, state: WorkoutState): Notification {
        ensureChannel(context)

        val openAppIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val add15Intent = servicePendingIntent(context, TimerForegroundService.ACTION_ADD_15S, 1)
        val nextSetIntent = servicePendingIntent(context, TimerForegroundService.ACTION_NEXT_SET, 2)
        val stopIntent = servicePendingIntent(context, TimerForegroundService.ACTION_STOP, 3)

        val ex = state.currentExercise
        val exName = ex?.name ?: "健身训练"
        val setText = if (ex != null) "第 ${state.currentSet}/${ex.totalSets} 组" else ""

        val title: String
        val content: String
        val shortChip: String

        when (state.phase) {
            TimerPhase.RESTING -> {
                val timeStr = formatCountdown(state.remainingMs)
                title = "组间休息 · $timeStr"
                content = "$exName（$setText）结束后继续下一组"
                shortChip = timeStr
            }
            TimerPhase.ALERTING -> {
                title = "休息结束！开始下一组"
                content = "$exName · 准备进行下一组"
                shortChip = "开始!"
            }
            TimerPhase.WORKING -> {
                title = "训练中 · $exName"
                content = "$setText · 做完点击胶囊开始休息"
                shortChip = "${state.currentSet}/${ex?.totalSets ?: 4}组"
            }
            TimerPhase.IDLE -> {
                title = "健身灵动岛已就绪"
                content = "点击进入应用开始记录组间歇"
                shortChip = "就绪"
            }
        }

        // Android 16 / 17 (API 36+) 原生 Live Updates 实况通知
        if (Build.VERSION.SDK_INT >= 36) {
            val noIcon: Icon? = null
            val builder = Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_timer_notify)
                .setContentTitle(title)
                .setContentText(content)
                .setContentIntent(openAppIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_STOPWATCH)
                .setShortCriticalText(shortChip)

            if (state.phase == TimerPhase.RESTING) {
                val endWallClock = System.currentTimeMillis() + state.remainingMs
                builder
                    .setWhen(endWallClock)
                    .setShowWhen(true)
                    .setUsesChronometer(true)
                    .setChronometerCountDown(true)

                val progressPercent = (state.progressFraction * 100).toInt().coerceIn(0, 100)
                val progressStyle = Notification.ProgressStyle()
                    .setProgress(progressPercent)
                    .setProgressSegments(listOf(Notification.ProgressStyle.Segment(100)))
                builder.setStyle(progressStyle)
                builder.addAction(Notification.Action.Builder(noIcon, "+15秒", add15Intent).build())
                builder.addAction(Notification.Action.Builder(noIcon, "下一组", nextSetIntent).build())
            } else {
                builder.addAction(Notification.Action.Builder(noIcon, "下一组", nextSetIntent).build())
                builder.addAction(Notification.Action.Builder(noIcon, "结束训练", stopIntent).build())
            }

            // 请求系统提升为 Live Update 状态栏实况胶囊
            builder.addExtras(Bundle().apply {
                putBoolean("android.requestPromotedOngoing", true)
            })
            return builder.build()
        }

        // Android 10–15 兼容前台通知
        val compat = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_timer_notify)
            .setContentTitle(title)
            .setContentText(content)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)

        if (state.phase == TimerPhase.RESTING) {
            compat.setWhen(System.currentTimeMillis() + state.remainingMs)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .addAction(0, "+15秒", add15Intent)
                .addAction(0, "下一组", nextSetIntent)
        } else {
            compat.addAction(0, "下一组", nextSetIntent)
                .addAction(0, "结束训练", stopIntent)
        }

        return compat.build()
    }

    private fun servicePendingIntent(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, TimerForegroundService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
