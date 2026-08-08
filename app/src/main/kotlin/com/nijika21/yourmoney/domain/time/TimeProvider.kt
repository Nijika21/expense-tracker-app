package com.nijika21.yourmoney.domain.time

import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Every read of "now" goes through here (TDD §10). Nothing in the app calls
 * `System.currentTimeMillis()` or `LocalDate.now()` directly — the day-roller,
 * the 7-day auto-close and the transfer-match window are all untestable
 * otherwise, because they are defined in terms of elapsed calendar time.
 */
interface TimeProvider {
    val clock: Clock
    fun nowMillis(): Long
    fun today(): LocalDate
    fun zone(): ZoneId
}

/**
 * Resolves the zone on **every** call rather than freezing it at construction.
 *
 * `Clock.systemDefaultZone()` captures `ZoneId.systemDefault()` once, and this is
 * a `@Singleton`, so the zone used to be fixed for the life of the process. Fly
 * from Jakarta to Tokyo without the app being killed and every calendar bucket
 * keeps using UTC+7: a purchase at 00:30 local lands on yesterday, and the cash
 * reminder nags about a day that is already finished. `nowMillis` was never
 * affected — epoch millis carry no zone — so only the day-shaped functions drift,
 * which is exactly the kind of bug that looks like a data problem.
 */
class SystemTimeProvider : TimeProvider {
    override val clock: Clock get() = Clock.system(ZoneId.systemDefault())
    override fun nowMillis(): Long = System.currentTimeMillis()
    override fun today(): LocalDate = LocalDate.now(clock)
    override fun zone(): ZoneId = ZoneId.systemDefault()
}

/** Test double. Kept in main so both unit and instrumentation tests can use it. */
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

    fun setTo(newInstant: Instant) {
        instant = newInstant
    }
}
