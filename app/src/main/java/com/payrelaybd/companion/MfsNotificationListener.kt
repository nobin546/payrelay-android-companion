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
        val bigText = extras.getCharSequence("android.bigText")?.toString() ?: ""
        val shortText = extras.getCharSequence("android.text")?.toString() ?: ""
        val text = if (bigText.length >= shortText.length) bigText else shortText
        if (text.isBlank()) return

        val appTag = when (sbn.packageName) {
            "com.bKash.customerapp" -> "bKash App"
            "com.konasl.nagad" -> "Nagad App"
            "com.dbbl.mbs.apps.main" -> "Rocket App"
            "com.ucb.upay" -> "Upay App"
            else -> sbn.packageName
        }
        val senderId = if (title.isNotBlank()) "[$appTag] $title" else appTag
        val combined = "$title $text".trim()
        // Strictly drop OTP / PIN alerts locally on-device
        if (PairedSlotStore.isOtpOrPinMessage(senderId, combined)) return

        // Drop empty app summary banners without currency amount/TrxID (e.g. "Received Money 03:35am 31/12/2026")
        val withoutTimestamps = combined
            .replace(Regex("\\d{1,2}:\\d{2}\\s*(?:am|pm)?", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4}"), "")
        val hasTxContent = Regex("(?:tk|bdt|\\u09F3|টাকা|trxid|txnid|transaction)", RegexOption.IGNORE_CASE)
            .containsMatchIn(withoutTimestamps)
        if (!hasTxContent) return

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