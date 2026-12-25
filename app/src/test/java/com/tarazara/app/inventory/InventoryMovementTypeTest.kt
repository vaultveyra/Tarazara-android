package com.tarazara.app.inventory

import org.junit.Assert.assertEquals
import org.junit.Test

class InventoryMovementTypeTest {
    @Test fun inboundAndOutboundUseSignedFixedPointQuantities() {
        assertEquals(2_500_000L, InventoryMovementType.PURCHASE_IN.signedQuantity(2_500_000L))
        assertEquals(-750_000L, InventoryMovementType.SALE_OUT.signedQuantity(750_000L))
    }

    @Test fun reversalPreservesTypeAndNegatesItsEffect() {
        assertEquals(2_000_000L, InventoryMovementType.SALE_OUT.effectiveSignedQuantity(2_000_000L, true))
        assertEquals(-2_000_000L, InventoryMovementType.PURCHASE_IN.effectiveSignedQuantity(2_000_000L, true))
        assertEquals(-2_000_000L, InventoryMovementType.SALE_OUT.effectiveSignedQuantity(2_000_000L, false))
    }

    @Test(expected = IllegalArgumentException::class)
    fun zeroQuantityIsRejected() { InventoryMovementType.OPENING_IN.signedQuantity(0L) }
}
