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

    private lateinit var cardChecklist: com.google.android.material.card.MaterialCardView
    private lateinit var tvChecklistTitle: TextView
    private lateinit var tvChecklistBody: TextView
    private lateinit var btnScanQr: com.google.android.material.button.MaterialButton
    private lateinit var btnPermissions: com.google.android.material.button.MaterialButton
    private lateinit var btnBattery: com.google.android.material.button.MaterialButton
    private lateinit var btnGuideHome: Button
    private lateinit var btnGuideSettings: Button

    private lateinit var btnSupportTickets: com.google.android.material.button.MaterialButton
    private lateinit var btnSupportWhatsapp: com.google.android.material.button.MaterialButton
    private lateinit var btnSupportTelegram: com.google.android.material.button.MaterialButton
    private lateinit var btnSupportEmail: com.google.android.material.button.MaterialButton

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
    private var supportUrl = "https://payrelaybd.site/dashboard?tab=support"
    private var supportEmail = ""
    private var whatsappUrl = ""
    private var telegramUrl = ""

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

        cardChecklist = findViewById(R.id.cardChecklist)
        tvChecklistTitle = findViewById(R.id.tvChecklistTitle)
        tvChecklistBody = findViewById(R.id.tvChecklistBody)
        btnScanQr = findViewById(R.id.btnScanQr)
        btnPermissions = findViewById(R.id.btnPermissions)
        btnBattery = findViewById(R.id.btnBattery)
        btnGuideHome = findViewById(R.id.btnGuideHome)
        btnGuideSettings = findViewById(R.id.btnGuideSettings)

        btnSupportTickets = findViewById(R.id.btnSupportTickets)
        btnSupportWhatsapp = findViewById(R.id.btnSupportWhatsapp)
        btnSupportTelegram = findViewById(R.id.btnSupportTelegram)
        btnSupportEmail = findViewById(R.id.btnSupportEmail)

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

        btnGuideHome.setOnClickListener { showBanglaGuideDialog() }
        btnGuideSettings.setOnClickListener { showBanglaGuideDialog() }

        btnSupportTickets.setOnClickListener { openExternalUrl(supportUrl) }
        btnSupportWhatsapp.setOnClickListener { if (whatsappUrl.isNotBlank()) openExternalUrl(whatsappUrl) }
        btnSupportTelegram.setOnClickListener { if (telegramUrl.isNotBlank()) openExternalUrl(telegramUrl) }
        btnSupportEmail.setOnClickListener {
            if (supportEmail.isNotBlank()) {
                openExternalUrl("mailto:$supportEmail")
            }
        }

        findViewById<Button>(R.id.btnRefreshSummary).setOnClickListener {
            fetchDeviceSummary()
        }

        btnScanQr.setOnClickListener {
            val options = ScanOptions().apply {
                setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                setPrompt("Scan PayRelay BD SIM QR Code (Supports Multi-SIM)")
                setBeepEnabled(true)
            }
            qrLauncher.launch(options)
        }

        btnPermissions.setOnClickListener {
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

        btnBattery.setOnClickListener {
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
            "v2.1 Companion \u00B7 QR স্ক্যান করে কানেক্ট করুন"
        } else {
            "v2.1 \u00B7 ${slots.size} টি সিম অ্যাক্টিভ"
        }

        tvServer.text = if (slots.isEmpty()) {
            "Gateway: https://payrelaybd.site (Not paired yet)"
        } else {
            "Gateway: ${slots.first().server} \u00B7 ${slots.size} Paired SIM Slot(s)"
        }

        tvDeviceId.text = if (slots.isEmpty()) {
            "Paired SIMs: None \u2014 নিচের সবুজ বাটনে QR স্ক্যান করুন"
        } else {
            slots.joinToString("\n") { s ->
                val numPart = if (s.accountNumber.isNotBlank()) " (${s.accountNumber})" else ""
                "\u2022 ${s.provider}$numPart \u00B7 ${s.deviceId}"
            }
        }

        val allSetupDone = slots.isNotEmpty() && hasSms && hasNotif && batteryOk
        val step1 = if (slots.isNotEmpty()) "\u2713 ধাপ ১: সিম QR পেয়ারিং সম্পন্ন (${slots.size}টি)" else "\u2717 ধাপ ১: ড্যাশবোর্ডের SIM Accounts থেকে QR স্ক্যান করুন"
        val step2 = if (hasSms && hasNotif) "\u2713 ধাপ ২: SMS ও Notification অনুমতি চালু আছে" else "\u2717 ধাপ ২: Settings ট্যাবে SMS ও Notification অনুমতি দিন"
        val step3 = if (batteryOk) "\u2713 ধাপ ৩: ২৪/৭ Battery Optimization বন্ধ (সচল)" else "\u2717 ধাপ ৩: Settings ট্যাবে Disable Battery Optimization দিন"

        tvChecklistBody.text = "$step1\n$step2\n$step3"
        if (allSetupDone) {
            tvChecklistTitle.text = "\u2713 সব সেটআপ সম্পন্ন! অটো-পে চালু আছে"
            tvChecklistTitle.setTextColor(android.graphics.Color.parseColor("#047857"))
            cardChecklist.setCardBackgroundColor(android.graphics.Color.parseColor("#ECFDF5"))
            cardChecklist.strokeColor = android.graphics.Color.parseColor("#A7F3D0")
        } else {
            tvChecklistTitle.text = "বাংলা সেটআপ চেকলিস্ট (ধাপে ধাপে)"
            tvChecklistTitle.setTextColor(android.graphics.Color.parseColor("#0F172A"))
            cardChecklist.setCardBackgroundColor(android.graphics.Color.parseColor("#EFF6FF"))
            cardChecklist.strokeColor = android.graphics.Color.parseColor("#BFDBFE")
        }

        btnScanQr.text = if (slots.isEmpty()) {
            "Scan / Add SIM QR Code"
        } else {
            "\u2713 সিম যুক্ত হয়েছে (+ আরেকটি সিম QR স্ক্যান করুন)"
        }

        if (hasSms && hasNotif) {
            btnPermissions.text = "\u2713 SMS ও Notification অনুমতি চালু আছে"
            btnPermissions.setTextColor(android.graphics.Color.parseColor("#047857"))
            btnPermissions.strokeColor = android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#059669"))
        } else {
            btnPermissions.text = "Grant SMS & Notification Access"
            btnPermissions.setTextColor(android.graphics.Color.parseColor("#0066FF"))
            btnPermissions.strokeColor = android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#0066FF"))
        }

        if (batteryOk) {
            btnBattery.text = "\u2713 ২৪/৭ ব্যাকগ্রাউন্ড চালু (Battery OK)"
            btnBattery.setTextColor(android.graphics.Color.parseColor("#047857"))
            btnBattery.strokeColor = android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#059669"))
        } else {
            btnBattery.text = "Disable Battery Optimization (24/7 Relay)"
            btnBattery.setTextColor(android.graphics.Color.parseColor("#D97706"))
            btnBattery.strokeColor = android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#D97706"))
        }

        tvPermSummary.text =
            "QR SIM Pairing: ${if (slots.isNotEmpty()) "Connected \u2713" else "Missing \u2717"}\n" +
            "SMS Permission: ${if (hasSms) "Granted \u2713" else "Missing \u2717"}\n" +
            "Notification Listener: ${if (hasNotif) "Enabled \u2713" else "Missing \u2717"}\n" +
            "24/7 Battery Unrestricted: ${if (batteryOk) "Allowed \u2713" else "Needs Allow \u2717"}"

        tvStatus.text = when {
            slots.isEmpty() -> "QR পেয়ারিং বাকি আছে"
            !hasSms -> "পেয়ার হয়েছে (${slots.size}) \u00B7 Settings থেকে SMS অনুমতি দিন"
            !batteryOk -> "চালু আছে \u00B7 ২৪/৭ রিলে ঠিক রাখতে Battery Saver অফ করুন"
            hasSms && hasNotif -> "\u2713 Active 24/7 \u00B7 SMS + Notification Relay Ready"
            else -> "\u2713 Active 24/7 \u00B7 SMS Relay Ready"
        }
    }

    private fun openExternalUrl(rawUrl: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(rawUrl))
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, "Unable to open link", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showBanglaGuideDialog() {
        val guideMsg = """
            PayRelay BD Companion (A-to-Z বাংলা সেটআপ গাইড)

            ধাপ ১: ড্যাশবোর্ডে সিম যোগ ও QR স্ক্যান
            • আপনার ওয়েবসাইটের Dashboard -> SIM Accounts ট্যাবে গিয়ে bKash, Nagad, Rocket বা Upay নম্বর যোগ করুন।
            • এরপর ওই নম্বরের পাশে 'QR to Pair' বাটনে চাপ দিন এবং এই অ্যাপের সবুজ 'Scan / Add SIM QR Code' বাটন দিয়ে QR স্ক্যান করুন (কোনো পাসওয়ার্ড লাগে না)।

            ধাপ ২: SMS ও Notification অনুমতি (অতি জরুরি)
            • নিচের 'Settings' ট্যাবে গিয়ে 'Grant SMS & Notification Access' বাটনে চাপুন।
            • Android 13/14/15 ফোনে 'Restricted setting' লেখা উঠলে 'Open App Info' -> ওপরে ৩-ডট (⋮) -> 'Allow restricted settings' অন করে ফিরে এসে অনুমতি দিন।

            ধাপ ৩: ২৪/৭ ব্যাকগ্রাউন্ড চালু রাখা
            • Settings ট্যাবে 'Disable Battery Optimization' চাপ দিয়ে 'Allow' দিন যেন Xiaomi/Samsung/Vivo/Oppo ফোন অ্যাপটাকে বন্ধ না করে।

            ধাপ ৪: কানেকশন যাচাই ও পেমেন্ট দেখা
            • সবুজ টিক (✓) দেখানোর পর 'Test Server Heartbeat' চাপুন।
            • নিচের Payments ট্যাবে পেমেন্ট তালিকা, Messages ট্যাবে আসা সব MFS SMS, এবং Settings ট্যাবে সরাসরি সাপোর্ট টিকিট পাবেন!
        """.trimIndent()

        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("বাংলা A-to-Z সেটআপ গাইড")
            .setMessage(guideMsg)
            .setPositiveButton("বুঝেছি") { d, _ -> d.dismiss() }
            .setNeutralButton("Settings-এ যান") { _, _ -> switchTab(3) }
            .show()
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
                    val supportObj = json.optJSONObject("support")
                    val statsObj = json.optJSONObject("stats")
                    val chargesArr = json.optJSONArray("recentCharges")
                    val msgsArr = json.optJSONArray("recentMessages")

                    runOnUiThread {
                        if (brandObj != null) {
                            val bName = brandObj.optString("brandName", "").trim()
                            if (bName.isNotBlank()) {
                                tvHeaderBrand.text = "$bName \u00B7 PayRelay"
                            }
                            val hex = brandObj.optString("primaryColor", "#0F172A").trim()
                            try {
                                if (hex.startsWith("#") && (hex.length == 7 || hex.length == 9)) {
                                    headerBrandContainer.setBackgroundColor(android.graphics.Color.parseColor(hex))
                                }
                            } catch (_: Exception) {}
                        }

                        if (supportObj != null) {
                            val sUrl = supportObj.optString("supportUrl", "").trim()
                            if (sUrl.isNotBlank()) supportUrl = sUrl
                            supportEmail = supportObj.optString("supportEmail", "").trim()
                            whatsappUrl = supportObj.optString("whatsapp", "").trim()
                            telegramUrl = supportObj.optString("telegram", "").trim()

                            btnSupportWhatsapp.visibility = if (whatsappUrl.isNotBlank()) android.view.View.VISIBLE else android.view.View.GONE
                            btnSupportTelegram.visibility = if (telegramUrl.isNotBlank()) android.view.View.VISIBLE else android.view.View.GONE
                            btnSupportEmail.visibility = if (supportEmail.isNotBlank()) android.view.View.VISIBLE else android.view.View.GONE
                            if (supportEmail.isNotBlank()) {
                                btnSupportEmail.text = "Email ($supportEmail)"
                            }
                        }

                        if (statsObj != null) {
                            tvKpiCompleted.text = "${statsObj.optInt("completedCount", 0)}"
                            tvKpiVolume.text = "\u09F3${java.text.NumberFormat.getNumberInstance(java.util.Locale.US).format(statsObj.optDouble("totalVolumeBdt", 0.0).toLong())}"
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
                strokeColor = android.graphics.Color.parseColor(
                    if (status == "COMPLETED") "#A7F3D0" else "#BFDBFE"
                )
                setCardBackgroundColor(android.graphics.Color.WHITE)
            }
            val box = android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                setPadding(28, 22, 28, 22)
            }
            val topLine = TextView(this).apply {
                textSize = 14f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(android.graphics.Color.parseColor("#0F172A"))
                text = "$orderId \u00B7 $provider \u00B7 \u09F3$amount"
            }
            val subLine = TextView(this).apply {
                textSize = 12f
                setPadding(0, 6, 0, 0)
                setTextColor(
                    android.graphics.Color.parseColor(
                        if (status == "COMPLETED") "#047857" else "#0066FF"
                    )
                )
                val trxPart = if (trx.isNotBlank()) " \u00B7 TrxID: $trx" else ""
                val badge = if (status == "COMPLETED") "\u2713 COMPLETED" else status
                text = "$badge$trxPart"
            }
            box.addView(topLine)
            box.addView(subLine)
            card.addView(box)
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

            val isPaired = pairStatus == "PAIRED"
            val card = com.google.android.material.card.MaterialCardView(this).apply {
                val lp = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.bottomMargin = 18
                layoutParams = lp
                radius = 24f
                strokeWidth = 2
                strokeColor = android.graphics.Color.parseColor(
                    if (isPaired) "#A7F3D0" else "#FECACA"
                )
                setCardBackgroundColor(android.graphics.Color.WHITE)
            }
            val box = android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                setPadding(28, 22, 28, 22)
            }
            val head = TextView(this).apply {
                textSize = 13f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(android.graphics.Color.parseColor(if (isPaired) "#047857" else "#B91C1C"))
                val meta = listOf(provider, trx, if (isPaired) "\u2713 PAIRED" else pairStatus)
                    .filter { it.isNotBlank() && it != "UNKNOWN" }
                    .joinToString(" \u00B7 ")
                text = "$sender [$meta]"
            }
            val bodyTv = TextView(this).apply {
                textSize = 12f
                setPadding(0, 6, 0, 0)
                setTextColor(android.graphics.Color.parseColor("#334155"))
                text = preview
            }
            box.addView(head)
            box.addView(bodyTv)
            card.addView(box)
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
                    "\u2713 সার্ভার কানেক্টেড \u00B7 $okCount/${slots.size} SIM Heartbeat 200 OK"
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