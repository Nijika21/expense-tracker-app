package com.nijika21.yourmoney.domain.time

import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Injectable clock abstraction so calendar logic stays testable. */
interface TimeProvider {
    val clock: Clock
    fun nowMillis(): Long
    fun today(): LocalDate
    fun zone(): ZoneId
}

/** Resolves `ZoneId.systemDefault()` on every call so timezone changes take effect immediately. */
class SystemTimeProvider : TimeProvider {
    override val clock: Clock get() = Clock.system(ZoneId.systemDefault())
    override fun nowMillis(): Long = System.currentTimeMillis()
    override fun today(): LocalDate = LocalDate.now(clock)
    override fun zone(): ZoneId = ZoneId.systemDefault()
}

/** Deterministic clock double for tests. */
class FixedTimeProvider(
    private var instant: Instant,
    private val zone: ZoneId = ZoneId.of("Asia/Jakarta"),
) : TimeProvider {
    override val clock: Clock get() = Clock.fixed(instant, zone)
    override fun nowMillis(): Long = instant.toEpochMilli()
    override fun today(): LocalDate = LocalDate.ofInstant(instant, zone)
    override fun zone(): ZoneId = zone

    fun advanceMillis(delta: Long) {
        instant = instant.plusMillis(delta)
    }
}
