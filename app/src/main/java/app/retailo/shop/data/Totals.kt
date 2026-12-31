package app.retailo.shop.data

import kotlin.math.roundToLong

data class Line(val product: String, val size: String, val title: String, val unit: String,
                val price: String, val quantity: String = "1") {
    val amount get() = ((price.toDoubleOrNull() ?: 0.0) * (quantity.toDoubleOrNull() ?: 0.0) * 10000)
        .roundToLong().let { (it + 5000) / 10000 }
    fun valid() = price.matches(Regex("[0-9]{1,9}([.][0-9]{1,2})?")) && price.toDouble() <= 100000000 &&
        quantity.matches(Regex("[0-9]{1,7}([.][0-9]{1,3})?")) && quantity.toDouble() > 0 &&
        quantity.toDouble() <= 1000000 && (quantity.toDouble() % 1 == 0.0 ||
        unit in setOf("dozen", "gallon", "litre", "kg", "ft", "m", "length"))
}
data class Totals(val lines: List<Line>, val discount: Long, val rate: Double, val fee: Long) {
    val subtotal = lines.sumOf { it.amount }
    val net = (subtotal - discount).coerceAtLeast(0)
    val tax = (net * rate / 100).roundToLong()
    val total = net + tax + fee
}
