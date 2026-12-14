package com.nijika21.yourmoney.ui.format

/** Maps cursor offsets between raw rupiah digits (`205000`) and grouped text (`205.000`). */
object RupiahOffsets {

    const val PREFIX_LENGTH = 2

    fun separatorsBefore(rawIndex: Int, digitCount: Int): Int {
        var count = 0
        for (j in 1..minOf(rawIndex, digitCount - 1)) {
            if ((digitCount - j) % 3 == 0) count++
        }
        return count
    }

    fun rawToFormatted(rawIndex: Int, digitCount: Int, prefixLength: Int = PREFIX_LENGTH): Int {
        val clamped = rawIndex.coerceIn(0, digitCount)
        return prefixLength + clamped + separatorsBefore(clamped, digitCount)
    }

    fun formattedToRaw(formattedIndex: Int, digitCount: Int, prefixLength: Int = PREFIX_LENGTH): Int {
        if (formattedIndex <= prefixLength) return 0
        for (i in 0..digitCount) {
            if (rawToFormatted(i, digitCount, prefixLength) >= formattedIndex) return i
        }
        return digitCount
    }
}
