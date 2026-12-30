package com.payrelaybd.companion

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import org.json.JSONObject

class QrPairingActivity : AppCompatActivity() {

    private val qrLauncher = registerForActivityResult(ScanContract()) { result ->
        val raw = result.contents ?: return@registerForActivityResult
        try {
            val json = JSONObject(raw)
            val slot = PairedSlot(
                server = json.getString("server").trim().trimEnd('/'),
                deviceId = json.getString("deviceId").trim(),
                deviceSecret = json.getString("deviceSecret").trim(),
                provider = json.optString("provider", "ANY").uppercase(),
                label = json.optString("label", ""),
                accountNumber = json.optString("accountNumber", "")
            )
            PairedSlotStore.upsertSlot(this, slot)
            RelayForegroundService.start(this)
            Toast.makeText(this, "Paired with ${slot.deviceId}!", Toast.LENGTH_LONG).show()
            finish()
        } catch (_: Exception) {
            Toast.makeText(this, "Invalid PayRelay QR Code", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val options = ScanOptions().apply {
            setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            setPrompt("Scan PayRelay BD Device QR Code")
            setBeepEnabled(true)
        }
        qrLauncher.launch(options)
    }
}