package com.tarazara.app.documents

import java.math.BigDecimal

/**
 * Computes exact document amounts using fixed-point quantities and whole
 * currency base-unit prices. No currency rounding is applied here.
 */
internal fun calculateDocumentLineAmountExact(
    quantityMicros: Long,
    unitPriceBaseUnits: Long
): BigDecimal? {
    if (quantityMicros <= 0L || unitPriceBaseUnits < 0L) return null
    return BigDecimal.valueOf(quantityMicros)
        .movePointLeft(6)
        .multiply(BigDecimal.valueOf(unitPriceBaseUnits))
}

internal fun calculateDocumentTotalExact(
    lines: List<Pair<Long, Long>>
): BigDecimal? {
    if (lines.isEmpty()) return null
    var total = BigDecimal.ZERO
    for ((quantityMicros, unitPriceBaseUnits) in lines) {
        val lineAmount = calculateDocumentLineAmountExact(quantityMicros, unitPriceBaseUnits)
            ?: return null
        total = total.add(lineAmount)
    }
    return total
}
