package com.nijika21.yourmoney.platform.apps

import android.content.Context
import android.content.Intent
import com.nijika21.yourmoney.domain.capture.SourceRegistry
import com.nijika21.yourmoney.domain.model.WalletCatalog
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class LaunchableApp(
    val packageName: String,
    val label: String,
)

/** Checks which supported bank/e-wallet apps and launchable apps are installed on this device. */
@Singleton
class InstalledWalletDetector @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    /** Returns the subset of built-in catalog wallet IDs whose app is installed. */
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

    /** Lists installed launchable apps for linking a custom wallet to its notification source. */
    suspend fun loadLaunchableApps(): List<LaunchableApp> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val selfPkg = context.packageName
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val seen = HashSet<String>()
        runCatching { pm.queryIntentActivities(intent, 0) }
            .getOrDefault(emptyList())
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == selfPkg || !seen.add(pkg)) return@mapNotNull null
                val label = runCatching { info.loadLabel(pm).toString().trim() }
                    .getOrDefault("")
                    .ifEmpty { pkg }
                LaunchableApp(packageName = pkg, label = label)
            }
            .sortedBy { it.label.lowercase() }
    }

    companion object {
        val supportedAutomatedWalletIds: List<String> = WalletCatalog.presets.map { it.id }
    }
}
