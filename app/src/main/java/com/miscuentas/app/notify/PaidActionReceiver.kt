package com.miscuentas.app.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.miscuentas.app.app
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Acción "Marcar pagada" desde la notificación. */
class PaidActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(EXTRA_BILL_ID, -1)
        if (id < 0) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                context.app.repository.markPaidById(id)
                Notifications.cancel(context, id)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val EXTRA_BILL_ID = "bill_id"
    }
}
