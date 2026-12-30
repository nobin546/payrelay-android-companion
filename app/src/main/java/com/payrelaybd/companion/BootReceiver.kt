package com.payrelaybd.companion

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Automatically restarts the PayRelay BD Foreground Relay Service after phone reboot.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (
            action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_LOCKED_BOOT_COMPLETED ||
            action == "android.intent.action.QUICKBOOT_POWERON"
        ) {
            val slots = PairedSlotStore.loadSlots(context)
            if (slots.isNotEmpty()) {
                RelayForegroundService.start(context)
            }
        }
    }
}