package com.example.data

import android.content.Context
import android.os.Build
import java.util.UUID

/**
 * Persists a unique installation ID used to enforce the 2-device active session limit per account.
 */
class DeviceIdStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    val deviceId: String
        get() {
            val existing = prefs.getString(KEY_DEVICE_ID, null)
            if (!existing.isNullOrBlank()) return existing
            val generated = "DEV_" + UUID.randomUUID().toString().replace("-", "").take(16).uppercase()
            prefs.edit().putString(KEY_DEVICE_ID, generated).apply()
            return generated
        }

    val deviceName: String
        get() {
            val manufacturer = Build.MANUFACTURER.orEmpty().trim()
            val model = Build.MODEL.orEmpty().trim()
            val raw = when {
                model.startsWith(manufacturer, ignoreCase = true) -> model
                manufacturer.isBlank() -> model.ifBlank { "Finday Android" }
                else -> "${manufacturer.replaceFirstChar { it.uppercase() }} $model"
            }
            return raw.take(80)
        }

    private companion object {
        const val PREFS_NAME = "cashpointf_device_identity"
        const val KEY_DEVICE_ID = "install_device_id"
    }
}
