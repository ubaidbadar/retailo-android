package app.retailo.shop

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import app.retailo.shop.data.*
import kotlinx.coroutines.*

import org.json.JSONArray
import java.util.UUID

private fun Line.json(buy: Boolean) = obj("itemId" to product, "sizeId" to size,
    "qty" to quantity, (if (buy) "cost" else "price") to price)

@Composable fun Shop.Checkout(buy: Boolean) {
    val f = form()
    var basket by rememberSaveable { mutableStateOf("[]") }
    val lines = remember(basket) {
        obj("rows" to JSONArray(basket)).rows().map {
            Line(it.s("itemId"),it.s("sizeId"),it.name,it.s("unit"),it.s("price"),it.s("qty"))
        }
    }
    fun replace(next: List<Line>) {
        basket = JSONArray().apply {
            next.forEach { put(it.json(false).put("name",it.title).put("unit",it.unit)) }
        }.toString()
    }
    var picking by rememberSaveable { mutableStateOf(true) }
    var method by rememberSaveable { mutableStateOf("cash") }
    var credit by rememberSaveable { mutableStateOf(false) }
    var delivery by rememberSaveable { mutableStateOf(false) }
    var party by rememberSaveable { mutableStateOf("") }
    val clientId = rememberSaveable { UUID.randomUUID().toString() }
    val fee = if (delivery || buy) f["fee"].toLongOrNull() ?: 0 else 0
    val taxRate = if (buy) 0.0 else settings.o("taxByPaymentMethod").optDouble(method,0.0)
    val sum = Totals(lines,f["discount"].toLongOrNull() ?: 0,taxRate,fee)
    val editable = buy || can("orders:discount") && settings.o("orderActions").optBoolean("customPrices",true)
    val paid = if (buy || credit) f["paid"].toLongOrNull() ?: 0 else sum.total
    val path = if (buy) "purchases" else "orders"
    androidx.activity.compose.BackHandler(!busy && picking && lines.isNotEmpty()) { picking = false }
    if (picking) {
        Load("menu") { menu ->
            ProductPicker(menu, buy, lines, sum.subtotal, { picking = false }) { line ->
                val old = lines.find { it.size == line.size && it.product == line.product }
                if (old == null) replace(lines + line)
                else replace(lines.map { if (it == old) it.copy(quantity = (it.quantity.toBigDecimalOrNull() ?: java.math.BigDecimal.ZERO).plus(java.math.BigDecimal.ONE).toPlainString()) else it })
            }
        }
        return
    }
    Column(Modifier.fillMaxSize().padding(horizontal = gutter)) {
        LazyColumn(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(gap)) {
            item { Link("+ Add products") { picking = true } }
            itemsIndexed(lines,key = { _, line -> line.product + line.size }) { index,line ->
                Panel {
                    PairRow(line.title,money(line.amount))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp),verticalAlignment = Alignment.CenterVertically) {
                        Field("Qty (${line.unit})",line.quantity,"number",Modifier.weight(1f)) { q ->
                            replace(lines.toMutableList().apply { set(index,line.copy(quantity = q)) })
                        }
                        if (editable) Field(if(buy) "Cost" else "Price",line.price,"number",Modifier.weight(1f)) { price ->
                            replace(lines.toMutableList().apply { set(index,line.copy(price = price)) })
                        } else Text(money(line.price.toDoubleOrNull() ?: 0))
                        Link("Remove",true) { replace(lines - line) }
                    }
                    if (!line.valid()) Text("Check unit, quantity and rate.",color = colors.error)
                }
            }
            item {
                val people = if (buy) "suppliers" else "customers"
                if (buy || can("customers:view")) Load(people) {
                    Picker(if (buy) "Supplier" else "Customer",it.rows(),party,!buy) { id -> party = id }
                    if (can(if (buy) "purchases:manage" else "customers:manage"))
                        Link(if (buy) "+ Supplier" else "+ Customer") { go(if(buy) "supplierEdit" else "customerEdit",if(buy) "New supplier" else "New customer") }
                }
            }
            item {
                Panel {
                    if (buy) f.input("billNo","Supplier bill number")
                    else Choices(listOf("Counter","Delivery"),if (delivery) "Delivery" else "Counter") { delivery = it == "Delivery" }
                    if (delivery) {
                        f.input("address","Delivery address")
                        f.input("area","Area")
                        f.input("rider","Rider")
                    }
                    if (buy || can("orders:discount")) f.input("discount","Discount (Rs)","number")
                    if (buy || delivery) f.input("fee",if(buy) "Additional cost" else "Delivery fee","number")
                    Heading("Payment")
                    Choices(methods,method) { method = it }
                    if (!buy) Choices(listOf("Paid","Khata"),if(credit) "Khata" else "Paid") { credit = it == "Khata" }
                    if (credit || buy && can("purchases:pay")) f.input("paid","Paid now","number")
                    if (buy) f.input("note","Note")
                    PairRow("Subtotal",money(sum.subtotal))
                    if (!buy) PairRow("Tax ($taxRate%)",money(sum.tax))
                    PairRow("Total",money(sum.total))
                    if (buy || credit) PairRow("Balance",money(sum.total-paid))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Action(if (buy) "Record purchase   ·   ${money(sum.total)}" else "Save bill   ·   ${money(sum.total)}",
            !busy && lines.isNotEmpty()) {
            when {
                lines.any { !it.valid() || !buy && it.price.toDouble() <= 0 } -> error = "Check quantity and rate on each line."
                (buy || credit) && party.isEmpty() -> error = if(buy) "Choose a supplier." else "Choose a customer for khata."
                delivery && f["address"].isBlank() -> error = "Enter the delivery address."
                listOf("discount","fee","paid").any { f[it].isNotBlank() && !f[it].matches(Regex("[0-9]{1,9}")) } ->
                    error = "Use whole rupees for discounts, fees and payments."
                sum.discount > sum.subtotal || paid > sum.total -> error = "Check the discount and amount paid."
                else -> {
                    val body = obj("clientId" to clientId,"discount" to sum.discount,
                        "items" to JSONArray().apply { lines.forEach { put(it.json(buy)) } })
                    if (buy) body.put("supplierId",party).put("method",method).put("paid",paid)
                        .put("billNo",f["billNo"]).put("extra",fee).put("note",f["note"])
                    else {
                        if (party.isNotBlank()) body.put("customerId",party)
                        body.put("branchId",branch.id).put("paymentStatus",if(credit) "khata" else "paid")
                            .put("paymentMethod",method).put("paidNow",paid).put("type",if(delivery) "delivery" else "takeaway")
                        if (delivery) body.put("deliveryFee",fee).put("address",f["address"]).put("area",f["area"]).put("rider",f["rider"])
                    }
                    val done: (Obj) -> Unit = {
                        pop()
                        if (can("$path:view")) go(if(buy) "purchase" else "bill",if(buy) "Purchase" else "Bill",it.id)
                    }
                    if (buy) save(path,body,done = done)
                    else placeBill(body.put("placedAt",java.time.Instant.now().toString()),sum.total,done)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable private fun ProductPicker(menu: Obj, buy: Boolean, lines: List<Line>, amount: Long, review: () -> Unit, add: (Line) -> Unit) {
    var search by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("All") }
    val categories = menu.rows("categories")
    val products = menu.rows("items").filter { p -> (buy || !p.optBoolean("hidden")) && p.matchesProduct(search) &&
        (category == "All" || categories.any { it.id == p.s("categoryId") && it.name == category }) }
    Column(Modifier.fillMaxSize().padding(horizontal = gutter)) {
        Field("Search products or barcode",search) { search = it }
        Choices(listOf("All") + categories.map { it.name },category) { category = it }
        LazyColumn(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (products.isEmpty()) item { Hint("No matching products. Add stock in Products.") }
            items(products,key = { it.id }) { p ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    p.rows("sizes").forEach { size ->
                        val title = join(p.name,size.name)
                        val price = size.s(if(buy) "cost" else "price")
                        val qty = lines.find { it.product == p.id && it.size == size.id }?.quantity
                        Entry(title,join(p.s("brand"),"${size.s("stock")} ${p.s("unit")}",qty?.let { "Basket × $it" }.orEmpty()),
                            if(price.isBlank()) "Add" else money(price.toDoubleOrNull() ?: 0),p.s("photo")) {
                            add(Line(p.id,size.id,title,p.s("unit"),price))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Action("Review (${lines.size})   ·   ${money(amount)}",lines.isNotEmpty(),review)
        Spacer(Modifier.height(10.dp))
    }
}
