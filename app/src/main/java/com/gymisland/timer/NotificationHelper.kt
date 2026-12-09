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
            "摸鱼练组间歇计时",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "用于后台保活、状态栏实时倒计时与实况通知"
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
        val exName = ex?.name ?: "摸鱼练"
        val stageText = if (state.isCurrentSetWarmup) {
            "热身 ${state.currentSet}/${ex?.totalWarmupSets ?: 1}"
        } else {
            "正式 ${state.currentSet}/${ex?.totalSets ?: 4}"
        }
        val weightRep = ex?.currentActiveSetEntry?.shortSummary() ?: ""

        val title: String
        val content: String
        val shortChip: String

        when (state.phase) {
            TimerPhase.RESTING -> {
                val timeStr = formatCountdown(state.remainingMs)
                title = if (state.isCurrentSetWarmup) "热身间歇 · $timeStr" else "组间休息 · $timeStr"
                content = "$exName（$stageText）"
                shortChip = timeStr
            }
            TimerPhase.ALERTING -> {
                title = "休息结束"
                content = "$exName · 准备下一组"
                shortChip = "开始"
            }
            TimerPhase.WORKING -> {
                title = "$exName · $weightRep"
                content = "$stageText · 训练中"
                shortChip = if (state.isCurrentSetWarmup) "热${state.currentSet}" else "${state.currentSet}/${ex?.totalSets ?: 4}"
            }
            TimerPhase.COMPLETED -> {
                title = "今日训练已完成"
                content = "共完成 ${state.totalCompletedSets} 正式组 · ${formatTonnage(state.todayCompletedTonnageKg)}"
                shortChip = "完成"
            }
            TimerPhase.IDLE -> {
                title = "摸鱼练已就绪"
                content = "点击进入应用"
                shortChip = "就绪"
            }
        }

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

                val progressPercent = (state.restProgressFraction * 100).toInt().coerceIn(0, 100)
                val progressStyle = Notification.ProgressStyle()
                    .setProgress(progressPercent)
                    .setProgressSegments(listOf(Notification.ProgressStyle.Segment(100)))
                builder.setStyle(progressStyle)
                builder.addAction(Notification.Action.Builder(noIcon, "+15s", add15Intent).build())
                builder.addAction(Notification.Action.Builder(noIcon, "下组", nextSetIntent).build())
            } else {
                builder.addAction(Notification.Action.Builder(noIcon, "下组", nextSetIntent).build())
                builder.addAction(Notification.Action.Builder(noIcon, "结束", stopIntent).build())
            }

            builder.addExtras(Bundle().apply {
                putBoolean("android.requestPromotedOngoing", true)
            })
            return builder.build()
        }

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
                .addAction(0, "+15s", add15Intent)
                .addAction(0, "下组", nextSetIntent)
        } else {
            compat.addAction(0, "下组", nextSetIntent)
                .addAction(0, "结束", stopIntent)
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
