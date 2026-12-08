package com.gymisland.timer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class RestAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val serviceIntent = Intent(context, TimerForegroundService::class.java).apply {
            action = TimerForegroundService.ACTION_ALARM_FIRED
        }
        context.startForegroundService(serviceIntent)
    }
}
