package com.miscuentas.app.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import com.miscuentas.app.app

/** Botón ✓ del widget: marca la cuenta como pagada sin abrir la app. */
class MarkPaidAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        markPaid(context, parameters)
    }

    companion object {
        val BillIdKey = ActionParameters.Key<Long>("billId")

        /** markPaidById también cancela la notificación y actualiza todos los widgets. */
        suspend fun markPaid(context: Context, parameters: ActionParameters) {
            val id = parameters[BillIdKey] ?: return
            context.app.repository.markPaidById(id)
        }
    }
}
