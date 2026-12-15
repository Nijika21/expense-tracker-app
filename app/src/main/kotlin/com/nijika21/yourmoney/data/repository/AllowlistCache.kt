package com.nijika21.yourmoney.data.repository

import com.nijika21.yourmoney.data.db.dao.WalletDao
import com.nijika21.yourmoney.di.ApplicationScope
import com.nijika21.yourmoney.domain.capture.SourceRegistry
import com.nijika21.yourmoney.domain.model.WalletCatalog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * O(1) in-memory active package allowlist for `TxNotificationListenerService`.
 * Avoids launching coroutines or writing SQLCipher rows on unrelated chat/social notifications.
 */
@Singleton
class AllowlistCache {

    private val walletDao: WalletDao?
    private val scope: CoroutineScope?

    @Volatile
    private var packageToWallet: Map<String, String> = emptyMap()

    @Volatile
    private var initialized: Boolean = false

    private val _discoveryScanEnabled = MutableStateFlow(false)
    val discoveryScanEnabled: StateFlow<Boolean> = _discoveryScanEnabled.asStateFlow()

    @Inject
    constructor(
        walletDao: WalletDao,
        @ApplicationScope scope: CoroutineScope,
    ) {
        this.walletDao = walletDao
        this.scope = scope
        startObserving()
    }

    /** Test-only constructor without background observation. */
    constructor(initialMap: Map<String, String> = emptyMap()) {
        this.walletDao = null
        this.scope = null
        this.packageToWallet = initialMap
        this.initialized = true
    }

    private fun startObserving() {
        val dao = walletDao ?: return
        val s = scope ?: return
        s.launch {
            dao.observeWithBalances().collect { activeWallets ->
                rebuildFrom(activeWallets.map { it.id to it.packageHint })
            }
        }
    }

    suspend fun refreshNow() {
        val dao = walletDao ?: return
        val active = runCatching { dao.observeWithBalances().first() }.getOrDefault(emptyList())
        rebuildFrom(active.map { it.id to it.packageHint })
    }

    private fun rebuildFrom(activeIdAndHint: List<Pair<String, String?>>) {
        val map = LinkedHashMap<String, String>()
        for ((id, hint) in activeIdAndHint) {
            for (pkg in WalletCatalog.packagesFor(id)) {
                map[pkg] = id
            }
            hint?.trim()?.takeIf { it.isNotEmpty() }?.let { pkg ->
                map[pkg] = id
            }
        }
        packageToWallet = map
        initialized = true
    }

    fun setDiscoveryScanEnabled(enabled: Boolean) {
        _discoveryScanEnabled.value = enabled
    }

    /** True when the Binder thread should hand off this package to [CaptureRepository]. */
    fun shouldAcceptOnBinder(packageName: String): Boolean {
        if (_discoveryScanEnabled.value) return true
        if (!initialized) return SourceRegistry.isCaptured(packageName)
        return packageName in packageToWallet
    }

    /** Returns the active wallet ID bound to [packageName], or null if unmapped/inactive. */
    fun activeWalletIdFor(packageName: String): String? =
        packageToWallet[packageName]

    fun hasAnyActiveLinkedWallet(): Boolean = packageToWallet.isNotEmpty()
}
