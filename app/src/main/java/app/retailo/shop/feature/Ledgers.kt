package app.retailo.shop

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import app.retailo.shop.data.*
import java.util.UUID
import android.content.Intent
import android.net.Uri

@Composable fun Shop.People(v: Visit) {
    val supplier = v.route.startsWith("supplier")
    val path = if(supplier) "suppliers" else "customers"
    val title = if(supplier) "Supplier" else "Customer"
    val balance = if(supplier) "balance" else "khataBalance"
    val edit = can(if(supplier) "purchases:manage" else "customers:manage")
    val pay = can(if(supplier) "purchases:pay" else "customers:khata")
    val root = "$path/${v.arg}"
    val f = form()
    when(v.route) {
        "suppliers","customers","khata" -> {
            var q by rememberSaveable { mutableStateOf("") }
            val khata = v.route == "khata"
            var filter by rememberSaveable { mutableStateOf(if(khata) "khata" else "all") }
            Column(Modifier.padding(horizontal = gutter),verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Field("Find by name, area or phone",q,kind = "search") { q = it }
                if(!supplier && !khata) Choices(listOf("all","khata","vip","inactive"),filter) { filter = it }
                if(!khata && (edit || !supplier && can("customers:import"))) FlowRow {
                    if(edit) Link("+ New ${title.lowercase()}") { go(title.lowercase()+"Edit","New ${title.lowercase()}") }
                    if(!supplier && can("customers:import")) Link("Import CSV") { go("importCustomers","Import customers") }
                }
                Load(if(supplier) path else "customers?segment=$filter") { result ->
                    val all = remember(result) {
                        val rows = result.rows()
                        if(khata) rows.filter { it.optDouble(balance,0.0) > 0 }
                            .sortedByDescending { it.optDouble(balance,0.0) } else rows
                    }
                    if(khata) {
                        val total = remember(all) { all.sumOf { it.optDouble(balance,0.0) } }
                        Panel {
                            PairRow("Total outstanding",money(total))
                            PairRow("Customers owing",all.size.toString())
                        }
                    }
                    val people = remember(all,q) {
                        val term = q.trim()
                        val digits = term.filter(Char::isDigit).replaceFirst(Regex("^(0092|92|0)(?=3)"),"")
                        if(term.isBlank()) all else all.filter {
                            it.name.contains(term,true) || it.s("area").contains(term,true) ||
                                digits.isNotEmpty() && it.s("phone").filter(Char::isDigit).contains(digits)
                        }
                    }
                    key(filter,q) {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp),contentPadding = PaddingValues(bottom = 16.dp)) {
                            if(people.isEmpty()) item {
                                Empty(if(khata) Mark.Book else Mark.People,when {
                                    q.isNotBlank() -> "No matching contacts"
                                    khata -> "No outstanding balances"
                                    else -> "No contacts here yet"
                                })
                            }
                            items(people,key = { it.id }) { row ->
                                Entry(row.name,join(row.s("phone"),row.s("area")),row.rs(balance),initials = true) {
                                    go(title.lowercase(),row.name,row.id)
                                }
                            }
                        }
                    }
                }
            }
        }
        "customerEdit","supplierEdit" -> {
            val fields: @Composable (Obj) -> Unit = { person ->
                Page {
                    Panel {
                        f.Input("name","Name",initial = person.name)
                        f.Input("phone","Mobile","phone",person.s("phone"))
                        if (!supplier) {
                            f.Input("altPhone","Other number","phone",person.s("altPhone"))
                            f.Input("area","Area",initial = person.s("area"))
                        }
                        f.Input("notes","Notes",initial = person.s("notes"))
                        if (v.arg.isBlank()) f.Input("opening","Opening balance","number")
                    }
                    Action("Save", !busy && f["name"].isNotBlank()) {
                        val data = f.payload("name","phone","notes")
                        if (!supplier) data.put("altPhone",f["altPhone"]).put("area", f["area"])
                        if(v.arg.isBlank()) {
                            data.put(if(supplier) "openingBalance" else "openingKhata",f["opening"].ifBlank { "0" })
                            save(path,data)
                        } else save(root,data,"PATCH")
                    }
                }
            }
            if(v.arg.isBlank()) fields(Obj()) else Load(root,content = fields)
        }
        "customerPay","supplierPay" -> Payment("$root/khata",false)
        else -> Load(root) { person ->
            val context = LocalContext.current
            val phone = person.s("phone")
            Page {
                Panel(true) {
                    Hint(if(supplier) "We owe" else "Customer balance")
                    Text(person.rs(balance),fontSize = 30.sp,fontWeight = FontWeight.Bold)
                    Hint(join(phone,person.s("area"),person.s("notes")))
                }
                if (pay) Action(if(supplier) "Pay supplier" else "Record payment") { go(v.route+"Pay",person.name,v.arg) }
                FlowRow {
                    if (edit) Link("Edit") { go(v.route+"Edit","Edit ${title.lowercase()}",v.arg) }
                    if(phone.isNotBlank()) Link("Call") {
                        runCatching { context.startActivity(Intent(Intent.ACTION_DIAL,Uri.fromParts("tel",phone,null))) }
                            .onFailure { error = "No phone app available." }
                    }
                    Link("Share balance") { context.share("${store.name}\n${person.name}\nBalance: ${person.rs(balance)}") }
                }
                if(supplier || can("orders:view")) Entry(if(supplier) "Purchases" else "Bills") {
                    go(if(supplier) "purchases" else "orders",person.name,person.id)
                }
                if(!supplier && can("customers:delete")) {
                    var merge by remember { mutableStateOf(false) }
                    Link("Merge duplicate") { merge = !merge }
                    if(merge) Load("customers") { people ->
                        Picker("Choose duplicate",people.rows().filter { it.id != person.id },"") { id ->
                            val other = people.rows().first { it.id == id }
                            ask("Move bills and balance from ${other.name} (${other.s("phone")}) to ${person.name} and remove the duplicate?") {
                                save("$root/merge",obj("customerId" to id)) { merge = false }
                            }
                        }
                    }
                }
                if(if(supplier) edit else can("customers:delete")) Link("Delete contact",true) {
                    ask("Delete ${person.name}?") { save(root,Obj(),"DELETE") }
                }
                Heading("Khata")
                if(supplier) Ledger(person.rows("entries"),null)
                else Load("$root/khata") { Ledger(it.rows(),if(pay) root else null) }
            }
        }
    }
}
@Composable private fun Shop.Ledger(entries: List<Obj>, root: String?) {
    if (entries.isEmpty()) Hint("No entries yet.")
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 540.dp),verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(entries,key = { it.id }) { e ->
        Entry(e.s("type").label(),join(e.s("createdAt").take(10),e.s("method"),e.s("note"),"Balance ${e.rs("balanceAfter")}"),e.rs("amount"))
        if (root != null && e.s("type") in listOf("payment","adjustment") && e.s("reversedAt").isBlank())
            Link("Reverse entry",true) {
                ask("Reverse ${e.rs("amount")} on this account?") { save("$root/khata/${e.id}/reverse",Obj()) {} }
            }
        }
    }
}
@Composable fun Shop.Payment(path: String, cash: Boolean) {
    val f = form()
    var type by rememberSaveable { mutableStateOf(if(cash) "expense" else "payment") }
    var method by rememberSaveable { mutableStateOf("cash") }
    val id = rememberSaveable { UUID.randomUUID().toString() }
    Page {
        Panel {
            Choices(if(cash) listOf("expense","in","out") else listOf("payment","adjustment"),type) { type = it }
            if(type == "adjustment") Hint("Positive increases the balance. Negative reduces it.")
            f.Input("amount","Amount in rupees","number")
            Choices(methods,method,wrap = true) { method = it }
            f.Input("note","Note")
        }
        val amount = f["amount"].toLongOrNull() ?: 0L
        Action("Save $type", !busy && (amount > 0 || type == "adjustment" && amount < 0) && (!cash || f["note"].isNotBlank())) {
            val data = obj("type" to type,"method" to method,"amount" to amount,"note" to f["note"])
            if (cash) data.put("clientId",id)
            save(path,data)
        }
    }
}
@Composable fun Shop.Cash() {
    Page {
        if(can("cash:manage")) Action("+ Cash entry") { go("cashEntry","Cash entry") }
        Range { range ->
            Load("cash?$range") { data ->
                Panel(true) {
                    PairRow("Opening cash",data.o("drawer").rs("opening"))
                    PairRow("Closing cash",data.o("drawer").rs("closing"))
                }
                Panel { methods.forEach { PairRow(it.label(),data.o("net").rs(it)) } }
                Heading("Entries")
                if(data.rows("entries").isEmpty()) Hint("No entries for these dates.")
                data.rows("entries").forEach { e ->
                    Entry(e.s("note"),join(e.s("type"),e.s("method"),e.s("dayKey")),e.rs("amount"))
                    if (can("cash:manage") && e.s("dayKey") == java.time.LocalDate.now(java.time.ZoneId.of("Asia/Karachi")).toString())
                        Link("Remove",true) { ask("Remove ${e.rs("amount")} from the cash book?") { save("cash/${e.id}",Obj(),"DELETE") {} } }
                }
            }
        }
    }
}
fun android.content.Context.share(text: String) {
    startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,text),"Share"))
}
