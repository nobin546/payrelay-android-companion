package com.payrelaybd.companion

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import androidx.work.*
import java.util.concurrent.TimeUnit

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        val grouped = mutableMapOf<String, StringBuilder>()

        for (sms in messages) {
            val sender = sms.displayOriginatingAddress ?: "UNKNOWN"
            grouped.getOrPut(sender) { StringBuilder() }.append(sms.messageBody ?: "")
        }

        for ((sender, bodyBuilder) in grouped) {
            val rawBody = bodyBuilder.toString().trim()
            if (rawBody.isBlank()) continue
            // Strictly drop OTP / PIN alerts locally on-device before queueing network work
            if (PairedSlotStore.isOtpOrPinMessage(sender, rawBody)) continue
            if (!isMfsCandidate(sender, rawBody)) continue

            val workData = workDataOf(
                "senderId" to sender,
                "rawBody" to rawBody,
                "source" to "SMS_BROADCAST"
            )
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<GatewaySyncWorker>()
                .setInputData(workData)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
                .build()

            WorkManager.getInstance(context).enqueue(request)
        }
    }

    private fun isMfsCandidate(sender: String, body: String): Boolean {
        val hay = "$sender $body".lowercase()
        val keywords = listOf(
            "bkash", "nagad", "16167", "16216", "16268", "rocket", "dbbl", "upay",
            "trxid", "txnid", "বিকাশ", "নগদ", "রকেট", "উপায়", "উপায়", "টাকা"
        )
        return keywords.any { hay.contains(it) }
    }
}