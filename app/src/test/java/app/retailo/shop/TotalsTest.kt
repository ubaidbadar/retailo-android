package app.retailo.shop
import app.retailo.shop.data.*
import org.junit.Assert.*
import org.junit.Test

class TotalsTest {
    private val line = Line("a", "b", "Paint", "litre", "100.20", "2.5")
    @Test fun roundsLinesBeforeDiscountAndTax() {
        val sum = Totals(listOf(line, line), 2, 16.0, 20)
        assertEquals(502L, sum.subtotal)
        assertEquals(600L, sum.total)
    }
    @Test fun quantityAndRatePrecision() {
        assertTrue(line.valid())
        assertFalse(line.copy(unit = "pc").valid())
        assertFalse(line.copy(quantity = "0").valid())
        assertFalse(line.copy(price = "5.555").valid())
        assertFalse(line.copy(quantity = "1.0001").valid())
    }
}
