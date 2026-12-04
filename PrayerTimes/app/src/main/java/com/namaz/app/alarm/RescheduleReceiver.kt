package com.namaz.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.namaz.app.NamazApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Перезагрузка, обновление приложения, смена времени/часового пояса, выдача разрешения на точные будильники. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as NamazApp).container
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                container.alarmScheduler.rescheduleAll()
            } finally {
                pending.finish()
            }
        }
    }
}
