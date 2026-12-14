package com.nijika21.yourmoney.platform.apps

import android.content.Context
import android.content.Intent
import com.nijika21.yourmoney.domain.capture.SourceRegistry
import com.nijika21.yourmoney.domain.model.WalletIds
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Checks which supported automatic bank/e-wallet apps are installed on this device. */
@Singleton
class InstalledWalletDetector @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    /** Returns the subset of built-in automated wallet IDs whose app is installed. */
    suspend fun detectInstalledWalletIds(): Set<String> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val launchable = runCatching {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(intent, 0)
                .mapNotNullTo(HashSet()) { it.activityInfo?.packageName }
        }.getOrDefault(emptySet())

        val detected = LinkedHashSet<String>()
        for (walletId in supportedAutomatedWalletIds) {
            val packages = SourceRegistry.packagesFor(walletId)
            val installed = packages.any { pkg ->
                pkg in launchable || runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
            }
            if (installed) detected += walletId
        }
        detected
    }

    companion object {
        val supportedAutomatedWalletIds: List<String> = listOf(
            WalletIds.BCA,
            WalletIds.GOPAY,
            WalletIds.OVO,
            WalletIds.SHOPEEPAY,
        )
    }
}
