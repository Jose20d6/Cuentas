package com.miscuentas.app.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.miscuentas.app.MainActivity
import com.miscuentas.app.R
import com.miscuentas.app.data.Bill
import com.miscuentas.app.domain.Money
import com.miscuentas.app.domain.relativeDue

object Notifications {
    const val CHANNEL_ID = "vencimientos"

    fun createChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL_ID, "Vencimientos", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Avisos de cuentas por vencer"
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun canPost(context: Context): Boolean =
        hasPermission(context) && NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun showDue(context: Context, bill: Bill, daysLeft: Int) {
        if (!canPost(context)) return
        val id = bill.id.toInt()
        val open = PendingIntent.getActivity(
            context, id,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val markPaid = PendingIntent.getBroadcast(
            context, id,
            Intent(context, PaidActionReceiver::class.java).putExtra(PaidActionReceiver.EXTRA_BILL_ID, bill.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = "${relativeDue(daysLeft)} · ${Money.format(bill.amount)}"
        val n = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(bill.name)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open)
            .setAutoCancel(true)
            .addAction(0, "Marcar pagada", markPaid)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, n)
        } catch (_: SecurityException) {
        }
    }

    fun showTest(context: Context): Boolean {
        if (!canPost(context)) return false
        val n = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Mis Cuentas")
            .setContentText("Así se van a ver los avisos de vencimiento.")
            .setAutoCancel(true)
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(-1, n); true
        } catch (_: SecurityException) {
            false
        }
    }

    fun cancel(context: Context, billId: Long) {
        NotificationManagerCompat.from(context).cancel(billId.toInt())
    }
}
