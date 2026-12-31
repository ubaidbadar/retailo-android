package app.retailo.shop

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.ContentScale
import java.math.BigDecimal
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
    val currentVisit = LocalVisit.current
    DisposableEffect(currentVisit,picking,lines.isEmpty()) {
        val handler = {
            when {
                picking && lines.isNotEmpty() -> picking = false
                lines.isEmpty() -> pop()
                else -> ask("Discard this basket?") { pop() }
            }
        }
        if(page == currentVisit) checkoutBack = handler
        onDispose { if(checkoutBack === handler) checkoutBack = null }
    }
    val menuState = remember { MenuSnapshot() }
    if (picking) {
        val picker: @Composable (Obj) -> Unit = { menu ->
            ProductPicker(menu, buy, lines, sum.subtotal, { picking = false }) { line ->
                val old = lines.find { it.size == line.size && it.product == line.product }
                if (old == null) replace(lines + line)
                else replace(lines.map { if (it == old) it.copy(quantity = (it.quantity.toBigDecimalOrNull() ?: java.math.BigDecimal.ZERO).plus(java.math.BigDecimal.ONE).toPlainString()) else it })
            }
        }
        Load("menu",menuState,content = picker)
        return
    }
    Column(Modifier.fillMaxSize().padding(horizontal = gutter)) {
        LazyColumn(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(gap)) {
            item {
                Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                    Heading("Basket (${lines.size})")
                    Spacer(Modifier.weight(1f))
                    Link("+ Add products") { picking = true }
                }
                if(lines.isEmpty()) Empty(Mark.Cart,"Your basket is empty","Add a product to continue.")
            }
            itemsIndexed(lines,key = { _, line -> line.product + line.size }) { index,line ->
                BasketLine(line,buy,editable,
                    change = { next -> replace(lines.toMutableList().apply { set(index,next) }) },
                    remove = { replace(lines - line) })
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
                }
                Spacer(Modifier.height(gap))
                Panel {
                    Heading("Payment")
                    Choices(methods,method,wrap = true) { method = it }
                    if (!buy) Choices(listOf("Paid","Khata"),if(credit) "Khata" else "Paid") { credit = it == "Khata" }
                    if (credit || buy && can("purchases:pay")) f.Input("paid","Paid now","number")
                    if (buy) f.Input("note","Note")
                    HorizontalDivider(color = colors.outlineVariant)
                    PairRow("Subtotal",money(sum.subtotal))
                    if(sum.discount > 0) PairRow("Discount","− "+money(sum.discount))
                    if(fee > 0) PairRow(if(buy) "Additional cost" else "Delivery fee",money(fee))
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
    val variants = remember(menu,buy,search,category) {
        menu.rows("items").asSequence()
            .filter { (buy || !it.optBoolean("hidden")) && (category == "All" || it.s("categoryId") == selectedId) }
            .flatMap { p ->
                val all = join(p.name,p.s("brand"),p.s("description")).contains(search,true)
                p.rows("sizes").asSequence().filter { size ->
                    all || join(size.name,size.s("barcode"),size.s("code"),size.s("colour")).contains(search,true)
                }.map { p to it }
            }.toList()
    }
    Column(Modifier.fillMaxSize().padding(horizontal = gutter)) {
        ProductSearch(search) { search = it }
        if (!buy && (can("menu:quick_add") || can("menu:update"))) {
            var quick by remember { mutableStateOf(false) }
            if(search.isNotBlank() || variants.isEmpty()) Link("+ Quick product") { quick = true }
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
        if(categories.isNotEmpty()) Choices(listOf("All") + categories.map { it.name },category) { category = it }
        else Spacer(Modifier.height(12.dp))
        key(search,category) {
            LazyColumn(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if(variants.isEmpty()) item { Empty(Mark.Search,"No matching products","Try another name or barcode.") }
                items(variants,key = { (p,size) -> p.id + "/" + size.id }) { (p,size) ->
                    val price = size.s(if(buy) "cost" else "price")
                    val title = join(p.name,size.name)
                    val qty = quantities[p.id to size.id]
                    val photo = p.s("photo")
                    Surface(onClick = { add(Line(p.id,size.id,title,p.s("unit"),price)) },
                        shape = rounded, color = colors.surface,
                        border = BorderStroke(1.dp,if(qty == null) colors.outlineVariant else colors.primary)) {
                        Row(Modifier.fillMaxWidth().padding(12.dp),verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if(photo.isBlank()) Tile(Mark.Box)
                            else coil.compose.AsyncImage(if(photo.startsWith("/")) BuildConfig.API + photo else photo,
                                null,Modifier.size(44.dp).clip(control),contentScale = ContentScale.Crop)
                            Column(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(title,style = MaterialTheme.typography.titleSmall,maxLines = 2,overflow = TextOverflow.Ellipsis)
                                val stock = size.optDouble("stock",0.0)
                                val stockLabel = when {
                                    !size.has("stock") -> p.s("unit")
                                    stock <= 0 -> "Out of stock"
                                    else -> "${size.s("stock")} ${p.s("unit")}"
                                }
                                Text(join(p.s("brand"),stockLabel),style = MaterialTheme.typography.bodyMedium,
                                    color = if(size.has("stock") && stock <= 0) colors.error else colors.onSurfaceVariant)
                            }
                            Text(if(price.isBlank()) (if(buy) "Set cost" else "No price") else money(price.toDoubleOrNull() ?: 0),
                                style = MaterialTheme.typography.titleSmall)
                            Box(Modifier.heightIn(min = 32.dp).widthIn(min = 32.dp).background(
                                if(qty == null) colors.primaryContainer else colors.primary,control),contentAlignment = Alignment.Center) {
                                if(qty == null) Glyph(Mark.Plus,Modifier.size(18.dp),colors.primary)
                                else Text("×$qty",Modifier.padding(horizontal = 5.dp),color = colors.onPrimary,fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        if(lines.isEmpty()) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp),verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp,Alignment.CenterHorizontally)) {
                Glyph(Mark.Cart,tint = colors.onSurfaceVariant)
                Hint("Tap a product to add it")
            }
        } else Action("Review (${lines.size})   ·   ${money(amount)}",click = review)
        Spacer(Modifier.height(10.dp))
    }
}


@Composable private fun BasketLine(line: Line,buy: Boolean,editable: Boolean,change: (Line) -> Unit,remove: () -> Unit) {
    var edit by remember { mutableStateOf(false) }
    val quantity = line.quantity.toBigDecimalOrNull() ?: BigDecimal.ZERO
    fun adjust(delta: Int) = change(line.copy(quantity = quantity.add(delta.toBigDecimal()).stripTrailingZeros().toPlainString()))
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(line.title,style = MaterialTheme.typography.titleSmall)
                Hint("${money(line.price.toDoubleOrNull() ?: 0)} / ${line.unit}")
            }
            Text(money(line.amount),style = MaterialTheme.typography.titleMedium)
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.background(colors.background,control),verticalAlignment = Alignment.CenterVertically) {
                IconButton({ adjust(-1) },enabled = quantity > BigDecimal.ONE) {
                    Glyph(Mark.Minus,Modifier.size(18.dp),description = "Decrease quantity")
                }
                TextButton({ edit = true },contentPadding = PaddingValues(0.dp),modifier = Modifier.widthIn(min = 42.dp)) {
                    Text(line.quantity,fontWeight = FontWeight.Bold)
                }
                IconButton({ adjust(1) },enabled = quantity <= BigDecimal("999999")) {
                    Glyph(Mark.Plus,Modifier.size(18.dp),description = "Increase quantity")
                }
            }
            Spacer(Modifier.weight(1f))
            Link("Edit") { edit = true }
            IconButton(remove) { Glyph(Mark.Trash,Modifier.size(20.dp),colors.error,"Remove ${line.title}") }
        }
        if(!line.valid() || !buy && line.price.toDoubleOrNull() == 0.0)
            Text(if(buy) "Enter the unit cost." else "Check quantity and price.",color = colors.error)
    }
    if(edit) {
        var qty by remember { mutableStateOf(line.quantity) }
        var rate by remember { mutableStateOf(line.price) }
        val next = line.copy(quantity = qty,price = rate)
        Sheet(line.title,{ edit = false }) {
            Field("Quantity (${line.unit})",qty,kind = "number") { qty = it }
            if(editable) Field(if(buy) "Unit cost" else "Unit price",rate,kind = "number") { rate = it }
            val valid = next.valid() && (buy || rate.toDouble() > 0)
            if(valid) PairRow("Line total",money(next.amount)) else Hint("Check the unit, quantity and price.")
            Action("Update item",valid) { change(next); edit = false }
        }
    }
}
