package com.payrelaybd.companion

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class PairedSlot(
    val server: String,
    val deviceId: String,
    val deviceSecret: String,
    val provider: String = "ANY",
    val label: String = "",
    val accountNumber: String = ""
)

/**
 * Multi-SIM / Multi-Account paired device slot store.
 * Allows pairing 2+ SIMs (e.g. SIM 1 bKash + SIM 2 Nagad) on ONE Android phone without overwriting.
 */
object PairedSlotStore {
    private const val PREFS_NAME = "payrelay_prefs"
    private const val KEY_SLOTS = "paired_slots_json"

    fun loadSlots(context: Context): List<PairedSlot> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_SLOTS, null)
        val list = mutableListOf<PairedSlot>()

        if (!raw.isNullOrBlank()) {
            try {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val devId = obj.optString("deviceId").trim()
                    val secret = obj.optString("deviceSecret").trim()
                    val server = obj.optString("server").trim().trimEnd('/')
                    if (devId.isNotEmpty() && secret.isNotEmpty() && server.isNotEmpty()) {
                        list.add(
                            PairedSlot(
                                server = server,
                                deviceId = devId,
                                deviceSecret = secret,
                                provider = obj.optString("provider", "ANY").uppercase(),
                                label = obj.optString("label", ""),
                                accountNumber = obj.optString("accountNumber", "")
                            )
                        )
                    }
                }
            } catch (_: Exception) {
                // Fall back to legacy single-slot keys below if JSON is corrupted
            }
        }

        // Backward compatibility with legacy single-slot preference keys
        if (list.isEmpty()) {
            val legacyServer = prefs.getString("server_url", "")?.trim()?.trimEnd('/') ?: ""
            val legacyId = prefs.getString("device_id", "")?.trim() ?: ""
            val legacySecret = prefs.getString("device_secret", "")?.trim() ?: ""
            if (
                legacyServer.isNotEmpty() &&
                legacyId.isNotEmpty() &&
                legacyId != "SCAN_QR_AFTER_INSTALL" &&
                legacyId != "NOT_PAIRED" &&
                legacySecret.isNotEmpty()
            ) {
                list.add(PairedSlot(legacyServer, legacyId, legacySecret))
            }
        }

        return list
    }

    fun upsertSlot(context: Context, slot: PairedSlot): List<PairedSlot> {
        val existing = loadSlots(context).filterNot { it.deviceId == slot.deviceId }.toMutableList()
        existing.add(slot)
        saveSlots(context, existing)

        // Keep legacy keys updated with latest slot
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString("server_url", slot.server.trimEnd('/'))
            .putString("device_id", slot.deviceId)
            .putString("device_secret", slot.deviceSecret)
            .apply()

        return existing
    }

    fun clearAll(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .remove(KEY_SLOTS)
            .remove("server_url")
            .remove("device_id")
            .remove("device_secret")
            .apply()
    }

    private fun saveSlots(context: Context, slots: List<PairedSlot>) {
        val arr = JSONArray()
        for (s in slots) {
            arr.put(
                JSONObject().apply {
                    put("server", s.server.trimEnd('/'))
                    put("deviceId", s.deviceId)
                    put("deviceSecret", s.deviceSecret)
                    put("provider", s.provider)
                    put("label", s.label)
                    put("accountNumber", s.accountNumber)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_SLOTS, arr.toString())
            .apply()
    }

    fun isOtpOrPinMessage(sender: String, body: String): Boolean {
        val hay = "$sender $body".lowercase()
        val otpTerms = listOf(
            "otp",
            "one time password",
            "one-time password",
            "verification code",
            "security code",
            "do not share",
            "never share",
            "secret pin",
            "your pin",
            "login code",
            "পিন",
            "ওটিপি",
            "কোড কারো সাথে শেয়ার"
        )
        return otpTerms.any { hay.contains(it) }
    }

    fun detectProviderHint(sender: String, body: String): String {
        val hay = "$sender $body".lowercase()
        return when {
            hay.contains("bkash") || hay.contains("বিকাশ") -> "BKASH"
            hay.contains("nagad") || hay.contains("16167") || hay.contains("নগদ") -> "NAGAD"
            hay.contains("16216") || hay.contains("rocket") || hay.contains("dbbl") || hay.contains("রকেট") -> "ROCKET"
            hay.contains("upay") || hay.contains("16268") || hay.contains("উপায়") || hay.contains("উপায়") -> "UPAY"
            else -> "ANY"
        }
    }
}