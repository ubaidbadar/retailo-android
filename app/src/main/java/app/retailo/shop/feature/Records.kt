package app.retailo.shop

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import app.retailo.shop.data.*
import kotlinx.coroutines.*
import java.util.UUID
import org.json.JSONArray

@Composable fun Shop.Records(v: Visit) {
    val buy = v.route == "purchases"
    var term by rememberSaveable { mutableStateOf("") }
    var search by remember { mutableStateOf(term) }
    LaunchedEffect(term) { delay(300); search = term }
    Column(Modifier.fillMaxSize().padding(horizontal = gutter),verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if ((buy || stack.size > 1) && v.arg.isEmpty() && can(if(buy) "purchases:manage" else "orders:create"))
            Action(if(buy) "+ New purchase" else "+ New bill",branch.id.isNotBlank()) {
                if(buy) go("buy","New purchase") else go("sale","New bill")
            }
        when {
            buy -> History("purchases?supplierId=${v.arg}","purchases")
            v.arg.isNotBlank() -> History("orders?customerId=${v.arg}&allDates=true","rows")
            else -> {
                Field("Bill, customer or product",term,kind = "search") { term = it }
                Range { dates ->
                    var filter by rememberSaveable(dates,search) { mutableStateOf("All") }
                    val params = mapOf("All" to "","Paid" to "&payment=paid","Khata" to "&payment=khata",
                        "Returned" to "&returned=1","Cancelled" to "&status=cancelled")
                    History("orders/history?$dates&q=${search.url()}${params.getValue(filter)}","orders") { summary ->
                        val counts = listOf(summary.optInt("count"),summary.o("byPayment").optInt("paid"),
                            summary.o("byPayment").optInt("khata"),summary.optInt("returned"),summary.o("byStatus").optInt("cancelled"))
                        val options = params.keys.filterIndexed { i, label -> i == 0 || counts[i] > 0 || filter == label }
                        if(options.size > 2 || filter != "All") Choices(options,filter) { filter = it }
                    }
                }
            }
        }
    }
}

@Composable private fun Shop.History(base: String, field: String, filters: (@Composable (Obj) -> Unit)? = null) {
    val buy = field == "purchases"
    var cursors by rememberSaveable(base) { mutableStateOf<List<String>>(arrayListOf("")) }
    val cursor = cursors.last()
    Load(base + if(cursor.isBlank()) "" else "&${if(buy) "before" else "cursor"}=${cursor.url()}") { result ->
        val rows = result.rows(field)
        key(cursor) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
                if (result.has("summary")) item {
                    val summary = result.o("summary")
                    val count = summary.optInt("count") - summary.o("byStatus").optInt("cancelled")
                    Panel(true) { PairRow(if(count == 1) "1 bill" else "$count bills",summary.rs("sales")) }
                    filters?.invoke(summary)
                }
                if(rows.isEmpty()) item { Empty(if(buy) Mark.Truck else Mark.Bills,if(buy) "No purchases yet" else "No bills found") }
                items(rows,key = { it.id }) { record ->
                    val name = if(buy) record.s("supplierName") else record.o("customer").name
                    val title = join("#" + record.s(if(buy) "number" else "dailyToken"),name)
                    val status = if(record.s("cancelledAt").isNotBlank()) "Cancelled" else join(record.s("status").label(),record.s("paymentStatus").label())
                    Entry(title,join(record.s("dayKey").ifBlank { record.s("createdAt").take(10) },status),record.rs("total"),mark = if(buy) Mark.Truck else Mark.Bills) {
                        go(if(buy) "purchase" else "bill",title,record.id)
                    }
                }
                item {
                    Row {
                        if(cursors.size > 1) Link("Previous") { cursors = ArrayList(cursors.dropLast(1)) }
                        if(result.s("next").isNotBlank()) Link("Next") { cursors = ArrayList(cursors + result.s("next")) }
                    }
                }
            }
        }
    }
}

@Composable fun Shop.Record(v: Visit) {
    val buy = v.route == "purchase"
    val path = (if(buy) "purchases/" else "orders/") + v.arg
    val context = LocalContext.current
    Load(path) { record ->
        val cancelled = record.s("status") == "cancelled" || record.s("cancelledAt").isNotBlank()
        val amounts = listOf("subtotal","discount","tax","deliveryFee","extra","total","paid","returnedTotal")
            .filter { record.has(it) }
        val header = buildList {
            add(store.name)
            add(if (buy) "Purchase #${record.s("number")}" else "Bill #${record.s("dailyToken")}")
            if(!buy) {
                val tax = settings.o("receipt")
                if(tax.s("ntn").isNotEmpty()) add("NTN " + tax.s("ntn"))
                if(tax.s("strn").isNotEmpty()) add("STRN " + tax.s("strn"))
                if(record.s("verificationCode").isNotBlank()) add("Verification " + record.s("verificationCode"))
            }
            add(join(record.s("dayKey"),record.s("supplierName"),record.o("customer").name))
            if (cancelled) add("CANCELLED")
        }.filter { it.isNotBlank() }
        val payments = buildList {
            add(join(record.s("paymentStatus").label(),record.s("paymentMethod").label(),record.s("method").label()))
            record.rows("payments").forEach { add(join(it.s("method").label(),it.rs("amount"))) }
            if (!buy) add(settings.o("receipt").s("footer"))
        }.filter { it.isNotBlank() }
        val receipt = buildList {
            addAll(header)
            record.rows("items").forEach { line ->
                add(join(line.name,line.s("sizeName")))
                add("${line.s("qty")} ${line.s("unit")} × ${line.rs(if (buy) "cost" else "price")}")
            }
            for (key in amounts) add("${key.label()}   ${record.rs(key)}")
            addAll(payments)
        }
        Page {
            Panel {
                Column(Modifier.fillMaxWidth(),horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Tile(if(buy) Mark.Truck else Mark.Bills)
                    Heading(header.first())
                    header.drop(1).forEach { if(it == "CANCELLED") Text(it,color = colors.error) else Hint(it) }
                }
                HorizontalDivider(color = colors.outlineVariant)
                record.rows("items").forEach { line ->
                    Column {
                        Text(join(line.name,line.s("sizeName")),style = MaterialTheme.typography.titleSmall)
                        Hint("${line.s("qty")} ${line.s("unit")} × ${line.rs(if (buy) "cost" else "price")}")
                    }
                }
                amounts.forEach { key ->
                    if(key == "total") {
                        HorizontalDivider(color = colors.outlineVariant)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Heading("Total")
                            Spacer(Modifier.weight(1f))
                            Text(record.rs(key),style = MaterialTheme.typography.titleLarge,color = colors.primary)
                        }
                    } else if(key == "paid" || record.optDouble(key,0.0) != 0.0) PairRow(key.label(),record.rs(key))
                }
                payments.forEach { Hint(it) }
            }
            FlowRow(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceEvenly) {
                Link("Share receipt") { context.share(receipt.joinToString("\n")) }
                Link("Print / PDF") { context.printReceipt(receipt) }
            }
            record.rows("returns").forEach { Entry("Returned",join(it.s("dayKey"),it.s("method"),it.s("note")),it.rs("amount")) }
            if (!cancelled) {
                if (!buy && can("orders:return")) Action("Return items") { go("return","Return items",v.arg) }
                if (can(if (buy) "purchases:manage" else "orders:cancel")) Link(if(buy) "Cancel purchase" else "Cancel bill",true) {
                    ask("Cancel ${receipt[1]} for ${record.rs("total")} and reverse its stock and payments?") {
                        save("$path/cancel", Obj()) {}
                    }
                }
            }
        }
    }
}

@Composable fun Shop.Return(v: Visit) = Load("orders/${v.arg}") { bill ->
    val f = form()
    var method by rememberSaveable { mutableStateOf("cash") }
    var restock by rememberSaveable { mutableStateOf(true) }
    val id = rememberSaveable { UUID.randomUUID().toString() }
    Page {
        bill.rows("items").forEachIndexed { index, line ->
            val available = line.optDouble("qty") - line.optDouble("returnedQty",0.0)
            if (available > 0.0001) Panel {
                Heading(join(line.name,line.s("sizeName")))
                f.Input(index.toString(),"Return quantity (max $available)","number")
            }
        }
        Heading("Refund to")
        Choices(if(bill.s("customerId").isBlank()) methods else methods + "khata",method,wrap = true) { method = it }
        Choices(listOf("Restock","Damaged"),if(restock) "Restock" else "Damaged") { restock = it == "Restock" }
        f.Input("note","Note")
        Action("Review return") {
            val items = JSONArray()
            bill.rows("items").indices.forEach { i ->
                if(f[i.toString()].isNotBlank()) items.put(obj("line" to i,"qty" to f[i.toString()]))
            }
            if(items.length() == 0) error = "Enter a return quantity."
            else ask("Return ${items.length()} lines and refund to $method?") {
                save("orders/${v.arg}/return",obj("items" to items,"method" to method,"restock" to restock,"note" to f["note"],"clientId" to id))
            }
        }
    }
}
