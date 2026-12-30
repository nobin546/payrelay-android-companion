package com.payrelaybd.companion

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.work.*
import java.util.concurrent.TimeUnit

class MfsNotificationListener : NotificationListenerService() {
    private val targetPackages = setOf(
        "com.bKash.customerapp",
        "com.konasl.nagad",
        "com.dbbl.mbs.apps.main",
        "com.ucb.upay"
    )

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!targetPackages.contains(sbn.packageName)) return
        val extras = sbn.notification.extras
        val title = extras.getString("android.title") ?: ""
        val text = extras.getCharSequence("android.text")?.toString() ?: ""
        if (text.isBlank()) return

        val senderId = title.ifBlank { sbn.packageName }
        val combined = "$title $text".trim()
        // Strictly drop OTP / PIN alerts locally on-device
        if (PairedSlotStore.isOtpOrPinMessage(senderId, combined)) return

        val workData = workDataOf(
            "senderId" to senderId,
            "rawBody" to combined,
            "source" to "NOTIFICATION_LISTENER"
        )
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<GatewaySyncWorker>()
            .setInputData(workData)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .build()

        WorkManager.getInstance(applicationContext).enqueue(request)
    }
}