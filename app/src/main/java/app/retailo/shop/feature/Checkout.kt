package app.retailo.shop

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.testTag
import java.math.BigDecimal
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun Shop.Checkout(buy: Boolean) {
    val f = form()
    var lines by rememberSaveable(stateSaver = basketSaver) { mutableStateOf(emptyList<Line>()) }
    fun replace(next: List<Line>) { lines = next }
    var picking by rememberSaveable { mutableStateOf(true) }
    var method by rememberSaveable { mutableStateOf("cash") }
    var credit by rememberSaveable { mutableStateOf(false) }
    var delivery by rememberSaveable { mutableStateOf(false) }
    var party by rememberSaveable { mutableStateOf("") }
    var clientId by rememberSaveable { mutableStateOf(UUID.randomUUID().toString()) }
    var draftChecked by rememberSaveable { mutableStateOf(buy) }
    var draft by remember { mutableStateOf<SaleDraft?>(null) }
    var leaving by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if(!draftChecked) {
            try { draft = readDraft() }
            catch(e: Exception) { error = fail(e) }
            draftChecked = draft == null
        }
    }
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
                !picking -> picking = true
                lines.isEmpty() -> pop()
                buy -> ask("Discard this basket?") { pop() }
                else -> leaving = true
            }
        }
        if(page == currentVisit) checkoutBack = handler
        onDispose { if(checkoutBack === handler) checkoutBack = null }
    }
    val menuState = remember { MenuSnapshot() }
    val contacts = remember(refresh) { MenuSnapshot() }
    if(leaving) Sheet("Leave this bill?",{ leaving = false }) {
        Hint("Keep a draft on this device or discard the unsaved bill.")
        Action("Keep draft",!busy) {
            val saved = SaleDraft(clientId,lines,party,method,credit,delivery,f.values.toMap())
            runTask {
                saveDraft(saved)
                leaving = false
                pop()
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.End) {
            Link("Cancel") { leaving = false }
            Link("Discard",true) {
                runTask { saveDraft(null); leaving = false; pop() }
            }
        }
    }
    val focus = LocalFocusManager.current
    val picker: @Composable (Obj) -> Unit = { menu ->
            val saved = draft
            if(!draftChecked && saved != null) {
                val available = remember(menu,saved) {
                    menu.rows("items").filterNot { it.optBoolean("hidden") }.associateBy { it.id }
                }
                val restored = remember(menu,saved) { saved.items.mapNotNull { line ->
                    if(line.product.startsWith("quick-")) {
                        if(can("menu:quick_add") || can("menu:update")) line else null
                    } else {
                        val product = available[line.product] ?: return@mapNotNull null
                        val size = product.rows("sizes").find { it.id == line.size } ?: return@mapNotNull null
                        line.copy(price = size.s("price"),unit = product.s("unit"),
                            title = join(product.name,size.s("colour"),size.name,size.s("pack")))
                    }
                } }
                Page {
                    Panel {
                        Heading("Unfinished bill")
                        Hint("${saved.items.size} saved lines. Review current prices and quantities before saving.")
                        if(restored.size < saved.items.size) Hint("${saved.items.size - restored.size} unavailable lines will be left out.")
                        Action("Resume bill",restored.isNotEmpty() && !busy) {
                            clientId = saved.id
                            lines = restored
                            party = if(can("customers:view")) saved.customer else ""
                            method = saved.payment
                            credit = saved.credit && can("customers:view")
                            delivery = saved.delivery
                            f.values.putAll(saved.fields)
                            if(!can("orders:discount")) f.values.remove("discount")
                            draftChecked = true
                            draft = null
                            picking = false
                        }
                        Link("Discard draft",true) {
                            ask("Permanently discard this unfinished bill?") {
                                runTask { saveDraft(null); draftChecked = true; draft = null }
                            }
                        }
                    }
                }
            } else if(!draftChecked) Skeleton()
            else ProductPicker(menu, buy, lines, sum.total, { focus.clearFocus(); picking = false }) { line ->
                val old = lines.find { it.size == line.size && it.product == line.product }
                if (old == null) replace(lines + line)
                else replace(lines.map { if (it == old) it.copy(quantity = (it.quantity.toBigDecimalOrNull() ?: java.math.BigDecimal.ZERO).plus(line.quantity.toBigDecimal()).toPlainString()) else it })
            }
        }
    Load("menu",menuState,content = picker)
    if(picking || page != currentVisit) return
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    fun closeBill() { error = ""; picking = true }
    ModalBottomSheet(onDismissRequest = { closeBill() },sheetState = sheet,
        containerColor = colors.background,shape = RoundedCornerShape(topStart = 24.dp,topEnd = 24.dp)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.91f).imePadding().padding(horizontal = gutter)) {
            LazyColumn(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(gap)) {
                item {
                    Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                        Heading("Basket (${lines.size})")
                        Spacer(Modifier.weight(1f))
                        Link("+ Add products") { scope.launch { sheet.hide(); closeBill() } }
                    }
                    if(lines.isEmpty()) Empty(Mark.Cart,"Your basket is empty","Add a product to continue.")
                }
                itemsIndexed(lines,key = { _, line -> line.product + line.size }) { index,line ->
                    BasketLine(line,buy,editable,
                        change = { next -> replace(lines.toMutableList().apply { set(index,next) }) },
                        remove = { replace(lines - line); if(lines.isEmpty() && !buy) runTask { saveDraft(null) } })
                }
                item {
                    Panel {
                        Heading("Payment")
                        Choices(methods,method,wrap = true) { method = it }
                        if (!buy && can("customers:view")) Choices(listOf("Paid","Khata"),if(credit) "Khata" else "Paid") { credit = it == "Khata" }
                        if (credit || buy && can("purchases:pay")) f.Input("paid","Paid now","number")
                        if (buy) f.Input("note","Note")
                    }
                }
                item {
                    val people = if (buy) "suppliers" else "customers"
                    if (buy || can("customers:view")) Load(people,contacts) {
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
            if(error.isNotBlank()) Text(error,color = colors.error,style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(bottom = 8.dp).semantics { liveRegion = LiveRegionMode.Polite })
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
}

@Composable private fun Shop.ProductPicker(menu: Obj, buy: Boolean, lines: List<Line>, amount: Long, review: () -> Unit, add: (Line) -> Unit) {
    var search by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("All") }
    val categories = remember(menu) { menu.rows("categories") }
    val selectedId = remember(categories,category) { categories.find { it.name == category }?.id }
    val quantities = remember(lines) { lines.associate { (it.product to it.size) to it.quantity } }
    val products = remember(menu,buy) { menu.rows("items").filter { buy || !it.optBoolean("hidden") } }
    val variants = remember(products,search,category) {
        products.mapNotNull { p ->
            if(category != "All" && p.s("categoryId") != selectedId) return@mapNotNull null
            val all = search.isBlank() || join(p.name,p.s("brand"),p.s("description")).contains(search,true)
            val sizes = p.rows("sizes").filter { size ->
                all || join(size.name,size.s("barcode"),size.s("code"),size.s("colour"),size.s("pack")).contains(search,true)
            }
            if(sizes.isEmpty()) null else p to sizes
        }
    }
    var measure by remember { mutableStateOf<Line?>(null) }
    measure?.let { line ->
        var qty by remember { mutableStateOf("") }
        val next = line.copy(quantity = qty)
        Sheet(line.title,{ measure = null }) {
            Field("Quantity (${line.unit})",qty,Modifier.testTag("lineQuantity"),kind = "number") { qty = it }
            if(next.valid()) PairRow("Line total",money(next.amount))
            Action("Add to bill",next.valid() && next.price.toDouble() > 0) { add(next); measure = null }
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = gutter)) {
        ProductSearch(search,scan = { raw ->
            val barcode = raw.trim()
            val matches = if(barcode.isEmpty()) emptyList() else products.flatMap { p ->
                p.rows("sizes").filter { it.s("barcode") == barcode }.map { p to it }
            }
            val hit = matches.singleOrNull()
            if(hit == null) {
                category = "All"
                search = barcode
            } else {
                val (p,size) = hit
                add(Line(p.id,size.id,join(p.name,size.s("colour"),size.name,size.s("pack")),
                    p.s("unit"),size.s(if(buy) "cost" else "price")))
                search = ""
            }
        }) { search = it }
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
                items(variants,key = { it.first.id }) { (p,sizes) ->
                    ProductOptions(p,sizes,buy,quantities) { line ->
                        if(!buy && line.unit in measuredUnits) measure = line else add(line)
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
        } else Button(onClick = review,modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
            shape = control,contentPadding = PaddingValues(horizontal = 14.dp)) {
            Text(lines.size.toString(),Modifier.background(colors.onPrimary.copy(alpha = .16f),control).padding(8.dp,4.dp))
            Spacer(Modifier.width(10.dp))
            Text(money(amount),Modifier.weight(1f),style = MaterialTheme.typography.titleMedium)
            Text(if(buy) "View purchase" else "View bill")
            Glyph(Mark.Next,Modifier.size(18.dp))
        }
        Spacer(Modifier.height(10.dp))
    }
}


private val measuredUnits = setOf("dozen","gallon","litre","kg","ft","m","length")

@Composable private fun ProductOptions(p: Obj,sizes: List<Obj>,buy: Boolean,
    quantities: Map<Pair<String,String>,String>,pick: (Line) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val photo = p.s("photo")
    val shades = remember(sizes) { sizes.groupBy { it.s("colour") } }
    var shade by rememberSaveable(sizes) { mutableStateOf("") }
    val options = shades[shade]?.takeIf { shade.isNotEmpty() } ?: sizes
    val single = if(shades.size <= 1) options.singleOrNull() else null
    fun select(size: Obj) {
        val label = join(p.name,size.s("colour"),size.name,size.s("pack"))
        pick(Line(p.id,size.id,label,p.s("unit"),size.s(if(buy) "cost" else "price")))
    }
    Column(Modifier.fillMaxWidth().clip(rounded).background(colors.surface)
        .border(1.dp,colors.outlineVariant,rounded)
        .then(if(single != null) Modifier.clickable { select(single) } else Modifier)
        .padding(12.dp),verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            if(photo.isNotBlank()) coil.compose.AsyncImage(if(photo.startsWith("/")) BuildConfig.API + photo else photo,
                null,Modifier.size(42.dp).clip(control),contentScale = ContentScale.Crop)
            Column(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(p.name,style = MaterialTheme.typography.titleSmall,maxLines = 2,overflow = TextOverflow.Ellipsis)
                val details = join(p.s("brand"),p.s("unit"))
                if(details.isNotBlank()) Hint(details)
            }
            if(single != null) SizePrice(single,buy,quantities[p.id to single.id],Modifier.weight(.8f))
        }
        if(single == null) {
            if(shades.size > 1 && shades.keys.none { it.isBlank() }) {
                Choices(listOf("All colours") + shades.keys,shade.ifEmpty { "All colours" }) {
                    shade = if(it == "All colours") "" else it
                    expanded = false
                }
            }
            val shown = if(expanded) options else options.take(6)
            shown.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { size ->
                        SizePrice(size,buy,quantities[p.id to size.id],Modifier.weight(1f).clip(control).clickable { select(size) })
                    }
                    if(pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            if(options.size > 6) Link(if(expanded) "Show fewer" else "+ ${options.size - 6} more sizes") { expanded = !expanded }
        }
    }
}

@Composable private fun SizePrice(size: Obj,buy: Boolean,qty: String?,modifier: Modifier) {
    val rate = size.s(if(buy) "cost" else "price")
    val label = join(size.s("colour"),size.name,size.s("pack")).ifBlank { size.s("code") }
    Column(modifier.heightIn(min = 48.dp).background(if(qty == null) colors.background else colors.primaryContainer,control)
        .border(1.dp,if(qty == null) colors.outlineVariant else colors.primary,control).padding(8.dp),
        verticalArrangement = Arrangement.Center) {
        if(label.isNotBlank()) Text(label,style = MaterialTheme.typography.labelMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if(rate.isBlank()) (if(buy) "Set cost" else "No price") else money(rate.toDoubleOrNull() ?: 0),
                Modifier.weight(1f),style = MaterialTheme.typography.titleSmall)
            if(qty == null) Glyph(Mark.Plus,Modifier.size(17.dp),colors.primary)
            else Text("×$qty",style = MaterialTheme.typography.labelMedium,color = colors.primary)
        }
        if(size.has("stock")) {
            val left = size.optDouble("stock",0.0)
            Text(if(left <= 0) "None left" else "${size.s("stock")} left",style = MaterialTheme.typography.labelMedium,
                color = if(left <= 0 && size.optDouble("minStock",0.0) > 0) colors.error else colors.onSurfaceVariant)
        }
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
            Field("Quantity (${line.unit})",qty,Modifier.testTag("lineQuantity"),kind = "number") { qty = it }
            if(editable) Field(if(buy) "Unit cost" else "Unit price",rate,kind = "number") { rate = it }
            val valid = next.valid() && (buy || rate.toDouble() > 0)
            if(valid) PairRow("Line total",money(next.amount)) else Hint("Check the unit, quantity and price.")
            Action("Update item",valid) { change(next); edit = false }
        }
    }
}
