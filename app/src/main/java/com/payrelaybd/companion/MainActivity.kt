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

    private lateinit var headerBrandContainer: android.widget.LinearLayout
    private lateinit var tvHeaderBrand: TextView
    private lateinit var tvHeaderSubtitle: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvServer: TextView
    private lateinit var tvDeviceId: TextView

    private lateinit var tvKpiCompleted: TextView
    private lateinit var tvKpiVolume: TextView
    private lateinit var tvKpiPending: TextView
    private lateinit var tvKpiMessages: TextView
    private lateinit var tvPermSummary: TextView

    private lateinit var panelHome: android.view.View
    private lateinit var panelPayments: android.view.View
    private lateinit var panelMessages: android.view.View
    private lateinit var panelSettings: android.view.View

    private lateinit var navHome: Button
    private lateinit var navPayments: Button
    private lateinit var navMessages: Button
    private lateinit var navSettings: Button

    private lateinit var listPaymentsContainer: android.widget.LinearLayout
    private lateinit var listMessagesContainer: android.widget.LinearLayout
    private lateinit var tvPaymentsEmpty: TextView
    private lateinit var tvMessagesEmpty: TextView

    private var activeTabIndex = 0
    private val client = OkHttpClient()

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
            fetchDeviceSummary()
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

        headerBrandContainer = findViewById(R.id.headerBrandContainer)
        tvHeaderBrand = findViewById(R.id.tvHeaderBrand)
        tvHeaderSubtitle = findViewById(R.id.tvHeaderSubtitle)
        tvStatus = findViewById(R.id.tvStatus)
        tvServer = findViewById(R.id.tvServer)
        tvDeviceId = findViewById(R.id.tvDeviceId)

        tvKpiCompleted = findViewById(R.id.tvKpiCompleted)
        tvKpiVolume = findViewById(R.id.tvKpiVolume)
        tvKpiPending = findViewById(R.id.tvKpiPending)
        tvKpiMessages = findViewById(R.id.tvKpiMessages)
        tvPermSummary = findViewById(R.id.tvPermSummary)

        panelHome = findViewById(R.id.panelHome)
        panelPayments = findViewById(R.id.panelPayments)
        panelMessages = findViewById(R.id.panelMessages)
        panelSettings = findViewById(R.id.panelSettings)

        navHome = findViewById(R.id.navHome)
        navPayments = findViewById(R.id.navPayments)
        navMessages = findViewById(R.id.navMessages)
        navSettings = findViewById(R.id.navSettings)

        listPaymentsContainer = findViewById(R.id.listPaymentsContainer)
        listMessagesContainer = findViewById(R.id.listMessagesContainer)
        tvPaymentsEmpty = findViewById(R.id.tvPaymentsEmpty)
        tvMessagesEmpty = findViewById(R.id.tvMessagesEmpty)

        navHome.setOnClickListener { switchTab(0) }
        navPayments.setOnClickListener { switchTab(1); fetchDeviceSummary() }
        navMessages.setOnClickListener { switchTab(2); fetchDeviceSummary() }
        navSettings.setOnClickListener { switchTab(3) }

        findViewById<Button>(R.id.btnRefreshSummary).setOnClickListener {
            fetchDeviceSummary()
        }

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
            fetchDeviceSummary()
        }

        findViewById<Button>(R.id.btnClearSlots).setOnClickListener {
            PairedSlotStore.clearAll(this)
            RelayForegroundService.stop(this)
            tvHeaderBrand.text = "PayRelay BD Companion"
            headerBrandContainer.setBackgroundColor(android.graphics.Color.parseColor("#0F172A"))
            listPaymentsContainer.removeAllViews()
            listMessagesContainer.removeAllViews()
            tvPaymentsEmpty.visibility = android.view.View.VISIBLE
            tvMessagesEmpty.visibility = android.view.View.VISIBLE
            refreshCard()
            Toast.makeText(this, "Cleared all paired SIM slots", Toast.LENGTH_SHORT).show()
        }

        if (PairedSlotStore.loadSlots(this).isNotEmpty()) {
            RelayForegroundService.start(this)
        }
        switchTab(0)
        refreshCard()
        fetchDeviceSummary()
    }

    override fun onResume() {
        super.onResume()
        refreshCard()
        fetchDeviceSummary()
    }

    private fun switchTab(idx: Int) {
        activeTabIndex = idx
        panelHome.visibility = if (idx == 0) android.view.View.VISIBLE else android.view.View.GONE
        panelPayments.visibility = if (idx == 1) android.view.View.VISIBLE else android.view.View.GONE
        panelMessages.visibility = if (idx == 2) android.view.View.VISIBLE else android.view.View.GONE
        panelSettings.visibility = if (idx == 3) android.view.View.VISIBLE else android.view.View.GONE

        val buttons = listOf(navHome, navPayments, navMessages, navSettings)
        buttons.forEachIndexed { i, btn ->
            if (i == idx) {
                btn.setBackgroundColor(android.graphics.Color.parseColor("#EFF6FF"))
                btn.setTextColor(android.graphics.Color.parseColor("#0066FF"))
            } else {
                btn.setBackgroundColor(android.graphics.Color.parseColor("#FFFFFF"))
                btn.setTextColor(android.graphics.Color.parseColor("#475569"))
            }
        }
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

        tvHeaderSubtitle.text = if (slots.isEmpty()) {
            "v2.0 Companion · Tap QR to connect merchant"
        } else {
            "v2.0 · ${slots.size} Paired SIM Slot(s) Active"
        }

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

        tvPermSummary.text =
            "SMS Permission: ${if (hasSms) "Granted ✓" else "Missing ✗"}\n" +
            "Notification Listener: ${if (hasNotif) "Enabled ✓" else "Missing ✗"}\n" +
            "24/7 Battery Unrestricted: ${if (batteryOk) "Allowed ✓" else "Needs Allow ✗"}"

        tvStatus.text = when {
            slots.isEmpty() -> "Waiting for QR Pairing"
            !hasSms -> "Paired (${slots.size}) · Grant SMS Permission in Settings"
            !batteryOk -> "Active · Disable Battery Saver in Settings"
            hasSms && hasNotif -> "Active 24/7 · SMS + Notification Relay Ready"
            else -> "Active 24/7 · SMS Relay Ready"
        }
    }

    private fun fetchDeviceSummary() {
        val slots = PairedSlotStore.loadSlots(this)
        val primary = slots.firstOrNull() ?: return

        thread {
            try {
                val req = Request.Builder()
                    .url("${primary.server}/api/v1/device/summary")
                    .addHeader("X-Device-Id", primary.deviceId)
                    .addHeader("X-Device-Secret", primary.deviceSecret)
                    .get()
                    .build()

                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use
                    val raw = res.body?.string() ?: return@use
                    val json = JSONObject(raw)
                    if (!json.optBoolean("ok", false)) return@use

                    val brandObj = json.optJSONObject("brand")
                    val statsObj = json.optJSONObject("stats")
                    val chargesArr = json.optJSONArray("recentCharges")
                    val msgsArr = json.optJSONArray("recentMessages")

                    runOnUiThread {
                        if (brandObj != null) {
                            val bName = brandObj.optString("brandName", "").trim()
                            if (bName.isNotBlank()) {
                                tvHeaderBrand.text = "$bName · PayRelay"
                            }
                            val hex = brandObj.optString("primaryColor", "#0F172A").trim()
                            try {
                                if (hex.startsWith("#") && (hex.length == 7 || hex.length == 9)) {
                                    headerBrandContainer.setBackgroundColor(android.graphics.Color.parseColor(hex))
                                }
                            } catch (_: Exception) {}
                        }

                        if (statsObj != null) {
                            tvKpiCompleted.text = "${statsObj.optInt("completedCount", 0)}"
                            tvKpiVolume.text = "৳${statsObj.optDouble("totalVolumeBdt", 0.0).toInt()}"
                            tvKpiPending.text = "${statsObj.optInt("pendingCount", 0)}"
                            val paired = statsObj.optInt("pairedMessagesCount", 0)
                            val totalMsg = statsObj.optInt("totalMessagesCount", 0)
                            tvKpiMessages.text = "$paired / $totalMsg"
                        }

                        renderPaymentsList(chargesArr)
                        renderMessagesList(msgsArr)
                    }
                }
            } catch (_: Exception) {}
        }
    }

    private fun renderPaymentsList(arr: org.json.JSONArray?) {
        listPaymentsContainer.removeAllViews()
        if (arr == null || arr.length() == 0) {
            tvPaymentsEmpty.visibility = android.view.View.VISIBLE
            return
        }
        tvPaymentsEmpty.visibility = android.view.View.GONE
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val orderId = item.optString("orderId", "-")
            val provider = item.optString("provider", "MFS")
            val amount = item.optDouble("payableAmount", 0.0)
            val status = item.optString("status", "PENDING")
            val trx = item.optString("matchedTrxId", "")

            val card = com.google.android.material.card.MaterialCardView(this).apply {
                val lp = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.bottomMargin = 18
                layoutParams = lp
                radius = 24f
                strokeWidth = 2
                strokeColor = android.graphics.Color.parseColor("#E2E8F0")
                setCardBackgroundColor(android.graphics.Color.WHITE)
            }
            val tv = TextView(this).apply {
                setPadding(28, 22, 28, 22)
                textSize = 13f
                setTextColor(android.graphics.Color.parseColor("#0F172A"))
                val trxLine = if (trx.isNotBlank()) "\nTrxID: $trx" else ""
                text = "$orderId · $provider · ৳$amount [$status]$trxLine"
            }
            card.addView(tv)
            listPaymentsContainer.addView(card)
        }
    }

    private fun renderMessagesList(arr: org.json.JSONArray?) {
        listMessagesContainer.removeAllViews()
        if (arr == null || arr.length() == 0) {
            tvMessagesEmpty.visibility = android.view.View.VISIBLE
            return
        }
        tvMessagesEmpty.visibility = android.view.View.GONE
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val sender = item.optString("senderId", "SMS")
            val pairStatus = item.optString("pairStatus", "-")
            val provider = item.optString("provider", "")
            val trx = item.optString("trxId", "")
            val preview = item.optString("rawPreview", "")

            val card = com.google.android.material.card.MaterialCardView(this).apply {
                val lp = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.bottomMargin = 18
                layoutParams = lp
                radius = 24f
                strokeWidth = 2
                strokeColor = android.graphics.Color.parseColor("#E2E8F0")
                setCardBackgroundColor(android.graphics.Color.WHITE)
            }
            val tv = TextView(this).apply {
                setPadding(28, 22, 28, 22)
                textSize = 12f
                setTextColor(android.graphics.Color.parseColor("#334155"))
                val meta = listOf(provider, trx, pairStatus).filter { it.isNotBlank() && it != "UNKNOWN" }.joinToString(" · ")
                text = "$sender [$meta]\n$preview"
            }
            card.addView(tv)
            listMessagesContainer.addView(card)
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