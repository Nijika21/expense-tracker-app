package com.nijika21.yourmoney.domain.capture

/** Metadata-only counter for non-whitelisted notification packages (never stores content). */
data class DiscoveredSource(
    val packageName: String,
    val count: Long,
    val firstSeen: Long,
    val lastSeen: Long,
) {
    val isKnownCandidate: Boolean get() = SourceRegistry.isCaptured(packageName)
}
