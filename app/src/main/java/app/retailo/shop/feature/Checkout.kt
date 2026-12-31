package app.retailo.shop

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.unit.*
import app.retailo.shop.data.*
import org.json.JSONArray
import java.util.UUID

private fun Line.json(buy: Boolean): Obj {
    if (!buy && product.startsWith("quick-")) {
        return obj("newItem" to obj("name" to title, "unit" to unit), "price" to price, "qty" to quantity)
    }
    return obj("itemId" to product, "sizeId" to size,
    "qty" to quantity, (if (buy) "cost" else "price") to price)
}

// Serialize only when Android saves the screen. Quantity edits stay in memory.
private val basketSaver = androidx.compose.runtime.saveable.listSaver<List<Line>,String>(
    save = { basket -> basket.flatMap { listOf(it.product,it.size,it.title,it.unit,it.price,it.quantity) } },
    restore = { values -> values.chunked(6).map { Line(it[0],it[1],it[2],it[3],it[4],it[5]) } }
)

@Composable fun Shop.Checkout(buy: Boolean) {
    val f = form()
    var lines by rememberSaveable(stateSaver = basketSaver) { mutableStateOf(emptyList<Line>()) }
    fun replace(next: List<Line>) { lines = next }
    var picking by rememberSaveable { mutableStateOf(true) }
    var method by rememberSaveable { mutableStateOf("cash") }
    var credit by rememberSaveable { mutableStateOf(false) }
    var delivery by rememberSaveable { mutableStateOf(false) }
    var party by rememberSaveable { mutableStateOf("") }
    val clientId = rememberSaveable { UUID.randomUUID().toString() }
    val fee = if (delivery || buy) f["fee"].toLongOrNull() ?: 0 else 0
    val taxRate = if (buy) 0.0 else settings.o("taxByPaymentMethod").optDouble(method,0.0)
    val discount = f["discount"].toLongOrNull() ?: 0
    val sum = remember(lines,discount,taxRate,fee) { Totals(lines,discount,taxRate,fee) }
    val editable = buy || can("orders:discount") && settings.o("orderActions").optBoolean("customPrices",true)
    val paid = if (buy || credit) f["paid"].toLongOrNull() ?: 0 else sum.total
    val path = if (buy) "purchases" else "orders"
    androidx.activity.compose.BackHandler(!busy && picking && lines.isNotEmpty()) { picking = false }
    val menuState = remember { MenuSnapshot() }
    if (picking) {
        val picker: @Composable (Obj) -> Unit = { menu ->
            ProductPicker(menu, buy, lines, sum.subtotal, { picking = false }) { line ->
                val old = lines.find { it.size == line.size && it.product == line.product }
                if (old == null) replace(lines + line)
                else replace(lines.map { if (it == old) it.copy(quantity = (it.quantity.toBigDecimalOrNull() ?: java.math.BigDecimal.ZERO).plus(java.math.BigDecimal.ONE).toPlainString()) else it })
            }
        }
        Load("menu",menuState,picker)
        return
    }
    Column(Modifier.fillMaxSize().padding(horizontal = gutter)) {
        LazyColumn(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(gap)) {
            item { Link("+ Add products") { picking = true } }
            itemsIndexed(lines,key = { _, line -> line.product + line.size }) { index,line ->
                Panel {
                    PairRow(line.title,money(line.amount))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp),verticalAlignment = Alignment.CenterVertically) {
                        Field("Qty (${line.unit})",line.quantity,Modifier.weight(1f),"number") { q ->
                            replace(lines.toMutableList().apply { set(index,line.copy(quantity = q)) })
                        }
                        if (editable) Field(if(buy) "Cost" else "Price",line.price,Modifier.weight(1f),"number") { price ->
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
                    if (buy) f.Input("billNo","Supplier bill number")
                    else Choices(listOf("Counter","Delivery"),if (delivery) "Delivery" else "Counter") { delivery = it == "Delivery" }
                    if (delivery) {
                        f.Input("address","Delivery address")
                        f.Input("area","Area")
                        f.Input("rider","Rider")
                    }
                    if (buy || can("orders:discount")) f.Input("discount","Discount (Rs)","number")
                    if (buy || delivery) f.Input("fee",if(buy) "Additional cost" else "Delivery fee","number")
                    Heading("Payment")
                    Choices(methods,method) { method = it }
                    if (!buy) Choices(listOf("Paid","Khata"),if(credit) "Khata" else "Paid") { credit = it == "Khata" }
                    if (credit || buy && can("purchases:pay")) f.Input("paid","Paid now","number")
                    if (buy) f.Input("note","Note")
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

@Composable private fun Shop.ProductPicker(menu: Obj, buy: Boolean, lines: List<Line>, amount: Long, review: () -> Unit, add: (Line) -> Unit) {
    var search by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("All") }
    val categories = remember(menu) { menu.rows("categories") }
    val selectedId = remember(categories,category) { categories.find { it.name == category }?.id }
    val quantities = remember(lines) { lines.associate { (it.product to it.size) to it.quantity } }
    val products = remember(menu, buy, search, category) { menu.rows("items").filter { p -> (buy || !p.optBoolean("hidden")) && p.matchesProduct(search) &&
        (category == "All" || p.s("categoryId") == selectedId) } }
    Column(Modifier.fillMaxSize().padding(horizontal = gutter)) {
        ProductSearch(search) { search = it }
        if (!buy && (can("menu:quick_add") || can("menu:update"))) {
            var quick by remember { mutableStateOf(false) }
            if(search.isNotBlank() || products.isEmpty()) Link("+ Quick product") { quick = true }
            if(quick) {
                var name by remember { mutableStateOf(search) }
                var rate by remember { mutableStateOf("") }
                var unit by remember { mutableStateOf("pc") }
                Sheet("Quick product", { quick = false }) {
                    Field("Name",name) { name = it }
                    Field("Price",rate,kind = "number") { rate = it }
                    Choices(units,unit) { unit = it }
                    Hint("This product will be saved with the bill.")
                    Action("Add to bill",name.isNotBlank() && (rate.toDoubleOrNull() ?: 0.0) > 0) {
                        add(Line("quick-"+UUID.randomUUID(),"",name.trim(),unit,rate))
                        quick = false
                        search = ""
                    }
                }
            }
        }
        Choices(listOf("All") + categories.map { it.name },category) { category = it }
        LazyColumn(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (products.isEmpty()) item { Hint("No matching products. Add stock in Products.") }
            items(products,key = { it.id }) { p ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    p.rows("sizes").forEach { size ->
                        val title = join(p.name,size.name)
                        val price = size.s(if(buy) "cost" else "price")
                        val qty = quantities[p.id to size.id]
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
