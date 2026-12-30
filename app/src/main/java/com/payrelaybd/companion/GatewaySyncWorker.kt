package com.payrelaybd.companion

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class GatewaySyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private val client = OkHttpClient()

    override suspend fun doWork(): Result {
        val senderId = inputData.getString("senderId") ?: return Result.failure()
        val rawBody = inputData.getString("rawBody") ?: return Result.failure()
        val source = inputData.getString("source") ?: "SMS_BROADCAST"

        // Defense-in-depth OTP/PIN check before network transmission
        if (PairedSlotStore.isOtpOrPinMessage(senderId, rawBody)) {
            return Result.success()
        }

        val allSlots = PairedSlotStore.loadSlots(applicationContext)
        if (allSlots.isEmpty()) {
            return Result.failure()
        }

        val providerHint = PairedSlotStore.detectProviderHint(senderId, rawBody)
        val targetSlots = if (providerHint != "ANY") {
            val matched = allSlots.filter { it.provider == "ANY" || it.provider == providerHint }
            matched.ifEmpty { allSlots }
        } else {
            allSlots
        }

        val json = JSONObject().apply {
            put("senderId", senderId)
            put("rawBody", rawBody)
            put("source", source)
        }.toString()

        var anyNetworkFailure = false
        for (slot in targetSlots) {
            val signature = hmacSha256(json, slot.deviceSecret)
            val request = Request.Builder()
                .url("${slot.server}/api/v1/device/ingest")
                .addHeader("Content-Type", "application/json")
                .addHeader("X-Device-Id", slot.deviceId)
                .addHeader("X-Device-Secret", slot.deviceSecret)
                .addHeader("X-Device-Signature", signature)
                .post(json.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            try {
                client.newCall(request).execute().use { res ->
                    if (!res.isSuccessful && res.code >= 500) {
                        anyNetworkFailure = true
                    }
                }
            } catch (_: Exception) {
                anyNetworkFailure = true
            }
        }

        return if (anyNetworkFailure) Result.retry() else Result.success()
    }

    private fun hmacSha256(payload: String, secret: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(payload.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }
}