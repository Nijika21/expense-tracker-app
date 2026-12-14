package com.nijika21.yourmoney.platform.oem

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** Checks battery optimization exemption and provides OEM-aware deep links and guidance. */
@Singleton
class BatteryOptimizationHelper @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    fun isIgnoringBatteryOptimizations(): Boolean {
        val pm = context.getSystemService(PowerManager::class.java) ?: return true
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    /** Launches battery exemption settings with safe fallback chain across OEM ROMs. */
    fun launchBatterySettings(activityContext: Context): Boolean {
        val pkgUri = Uri.parse("package:${context.packageName}")
        val intents = listOf(
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply { data = pkgUri },
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply { data = pkgUri },
        )
        for (intent in intents) {
            try {
                activityContext.startActivity(intent)
                return true
            } catch (_: ActivityNotFoundException) {
                // Try next fallback intent.
            } catch (_: SecurityException) {
                // OEM ROM blocked direct request; try general settings list.
            }
        }
        return false
    }

    fun oemBatteryTip(): String {
        val brand = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase(Locale.ROOT)
        return when {
            "infinix" in brand || "tecno" in brand || "itel" in brand ->
                "XOS/HiOS: Aktifkan Mulai Otomatis dan pilih Tanpa Batasan di Pengelolaan Baterai."
            "xiaomi" in brand || "redmi" in brand || "poco" in brand ->
                "MIUI/HyperOS: Aktifkan Mulai Otomatis dan ubah Penghemat Baterai ke Tanpa Batasan."
            "samsung" in brand ->
                "Samsung: Ubah penggunaan baterai ke Tidak dibatasi agar pencatatan otomatis tetap aktif."
            "oppo" in brand || "realme" in brand || "oneplus" in brand ->
                "ColorOS/Realme UI: Izinkan aktivitas latar belakang dan Mulai Otomatis."
            "vivo" in brand || "iqoo" in brand ->
                "FuntouchOS: Aktifkan Konsumsi Daya Latar Belakang Tinggi untuk Your Money."
            else ->
                "Pilih Tidak dibatasi di pengaturan baterai agar pencatatan otomatis dan pengingat berjalan tepat waktu."
        }
    }
}
