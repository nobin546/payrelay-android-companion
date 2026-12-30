package com.payrelaybd.companion

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import kotlin.concurrent.thread

/**
 * PayRelay BD Universal Android Companion v1.5.0 (4-Color Brand Theme).
 * Features:
 * - Multi-SIM / Multi-Account QR pairing on one phone (no overwriting)
 * - Persistent Foreground Service (Android 14/15 dataSync) + Battery Optimization bypass
 * - Boot Auto-Start + Android 13/14/15 sideload Restricted Settings helper
 * - On-device OTP/PIN filter + HMAC-SHA256 signed HTTPS ingestion
 */
class MainActivity : AppCompatActivity() {

    private val client = OkHttpClient()

    private lateinit var tvStatus: TextView
    private lateinit var tvServer: TextView
    private lateinit var tvDeviceId: TextView

    private val qrLauncher = registerForActivityResult(ScanContract()) { result ->
        val raw = result.contents ?: return@registerForActivityResult
        try {
            val json = JSONObject(raw)
            val serverUrl = json.getString("server").trim().trimEnd('/')
            val deviceId = json.getString("deviceId").trim()
            val deviceSecret = json.getString("deviceSecret").trim()
            val provider = json.optString("provider", "ANY").uppercase()
            val label = json.optString("label", "")
            val accountNumber = json.optString("accountNumber", "")

            val slot = PairedSlot(
                server = serverUrl,
                deviceId = deviceId,
                deviceSecret = deviceSecret,
                provider = provider,
                label = label,
                accountNumber = accountNumber
            )
            val allSlots = PairedSlotStore.upsertSlot(this, slot)
            RelayForegroundService.start(this)

            refreshCard()
            sendHeartbeatsAll()
            Toast.makeText(
                this,
                "Paired $provider ($deviceId) · Total slots: ${allSlots.size}",
                Toast.LENGTH_LONG
            ).show()
        } catch (_: Exception) {
            Toast.makeText(this, "Invalid PayRelay BD QR Code", Toast.LENGTH_SHORT).show()
        }
    }

    private val smsPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            refreshCard()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tvStatus)
        tvServer = findViewById(R.id.tvServer)
        tvDeviceId = findViewById(R.id.tvDeviceId)

        findViewById<Button>(R.id.btnScanQr).setOnClickListener {
            val options = ScanOptions().apply {
                setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                setPrompt("Scan PayRelay BD SIM QR Code (Supports Multi-SIM)")
                setBeepEnabled(true)
            }
            qrLauncher.launch(options)
        }

        findViewById<Button>(R.id.btnPermissions).setOnClickListener {
            val perms = mutableListOf(
                Manifest.permission.RECEIVE_SMS,
                Manifest.permission.READ_SMS,
                Manifest.permission.CAMERA
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                perms.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            smsPermissionLauncher.launch(perms.toTypedArray())
            if (!isNotificationListenerEnabled()) {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        }

        findViewById<Button>(R.id.btnBattery).setOnClickListener {
            requestBatteryOptimizationBypass()
        }

        findViewById<Button>(R.id.btnAppInfo).setOnClickListener {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:$packageName")
            }
            startActivity(intent)
        }

        findViewById<Button>(R.id.btnHeartbeat).setOnClickListener {
            if (PairedSlotStore.loadSlots(this).isNotEmpty()) {
                RelayForegroundService.start(this)
            }
            sendHeartbeatsAll()
        }

        findViewById<Button>(R.id.btnClearSlots).setOnClickListener {
            PairedSlotStore.clearAll(this)
            RelayForegroundService.stop(this)
            refreshCard()
            Toast.makeText(this, "Cleared all paired SIM slots", Toast.LENGTH_SHORT).show()
        }

        if (PairedSlotStore.loadSlots(this).isNotEmpty()) {
            RelayForegroundService.start(this)
        }
        refreshCard()
    }

    override fun onResume() {
        super.onResume()
        refreshCard()
    }

    @SuppressLint("BatteryLife")
    private fun requestBatteryOptimizationBypass() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm != null && !pm.isIgnoringBatteryOptimizations(packageName)) {
                try {
                    val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                        data = Uri.parse("package:$packageName")
                    }
                    startActivity(intent)
                    return
                } catch (_: Exception) {
                    startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    return
                }
            }
        }
        Toast.makeText(this, "Battery optimization already unrestricted!", Toast.LENGTH_SHORT).show()
    }

    private fun isBatteryUnrestricted(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        return pm?.isIgnoringBatteryOptimizations(packageName) == true
    }

    private fun refreshCard() {
        val slots = PairedSlotStore.loadSlots(this)
        val hasSms = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECEIVE_SMS
        ) == PackageManager.PERMISSION_GRANTED
        val hasNotif = isNotificationListenerEnabled()
        val batteryOk = isBatteryUnrestricted()

        tvServer.text = if (slots.isEmpty()) {
            "Gateway: https://payrelaybd.site (Not paired yet)"
        } else {
            "Gateway: ${slots.first().server} · ${slots.size} Paired SIM Slot(s)"
        }

        tvDeviceId.text = if (slots.isEmpty()) {
            "Paired SIMs: None — Tap 'Scan / Add SIM QR Code'"
        } else {
            slots.joinToString("\n") { s ->
                val numPart = if (s.accountNumber.isNotBlank()) " (${s.accountNumber})" else ""
                "• ${s.provider}$numPart · ${s.deviceId}"
            }
        }

        tvStatus.text = when {
            slots.isEmpty() -> "Waiting for QR Pairing"
            !hasSms -> "Paired (${slots.size}) · Grant SMS Permission Below"
            !batteryOk -> "Active · Tap 'Disable Battery Saver' for 24/7 Reliability"
            hasSms && hasNotif -> "Active 24/7 · SMS + Notification Relay Ready"
            else -> "Active 24/7 · SMS Relay Ready (Notification Optional)"
        }
    }

    private fun sendHeartbeatsAll() {
        val slots = PairedSlotStore.loadSlots(this)
        if (slots.isEmpty()) {
            Toast.makeText(this, "Scan a SIM QR code first", Toast.LENGTH_SHORT).show()
            return
        }

        thread {
            var okCount = 0
            var lastError = ""
            for (slot in slots) {
                try {
                    val payload = JSONObject().put("deviceId", slot.deviceId).toString()
                    val req = Request.Builder()
                        .url("${slot.server}/api/v1/device/heartbeat")
                        .addHeader("Content-Type", "application/json")
                        .addHeader("X-Device-Id", slot.deviceId)
                        .addHeader("X-Device-Secret", slot.deviceSecret)
                        .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                        .build()

                    client.newCall(req).execute().use { res ->
                        if (res.isSuccessful) okCount++ else lastError = "HTTP ${res.code}"
                    }
                } catch (e: Exception) {
                    lastError = e.localizedMessage ?: "Network error"
                }
            }

            runOnUiThread {
                val msg = if (okCount == slots.size) {
                    "Gateway Connected · $okCount/${slots.size} SIM Heartbeat 200 OK"
                } else {
                    "Heartbeat: $okCount/${slots.size} OK ($lastError)"
                }
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun isNotificationListenerEnabled(): Boolean {
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        val me = ComponentName(this, MfsNotificationListener::class.java).flattenToString()
        return flat.contains(me)
    }
}