package app.retailo.shop

import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.*
import androidx.compose.foundation.*
import androidx.compose.foundation.shape.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.*
import app.retailo.shop.data.*
import java.time.LocalDate

private val storeZone = java.time.ZoneId.of("Asia/Karachi")
private const val DAY_MS = 86_400_000L

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun Range(content: @Composable (String) -> Unit) {
    val today = LocalDate.now(storeZone)
    val presets = linkedMapOf("Today" to today,"Yesterday" to today.minusDays(1),
        "7 days" to today.minusDays(6),"Month" to today.withDayOfMonth(1))
    var selected by rememberSaveable { mutableStateOf("Today") }
    var start by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    var end by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    var open by rememberSaveable { mutableStateOf(false) }
    val first = presets[selected] ?: LocalDate.ofEpochDay(start)
    val last = when(selected) {
        "Yesterday" -> first
        "Custom" -> LocalDate.ofEpochDay(end)
        else -> today
    }
    val format = remember { java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy",java.util.Locale.ENGLISH) }
    Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).clip(control).clickable { open = true }) {
            Text(if(selected == "Custom") "Selected dates" else selected,style = MaterialTheme.typography.titleSmall)
            Hint(if(first == last) first.format(format) else "${first.format(format)} – ${last.format(format)}")
        }
        FilledTonalIconButton({ open = true },colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = colors.primaryContainer,contentColor = colors.primary)) {
            Glyph(Mark.Calendar,description = "Pick dates")
        }
    }
    if(open) {
        val state = rememberDateRangePickerState(first.toEpochDay()*DAY_MS,last.toEpochDay()*DAY_MS,
            initialDisplayedMonthMillis = first.toEpochDay()*DAY_MS,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= today.toEpochDay()*DAY_MS
            })
        ModalBottomSheet(onDismissRequest = { open = false },containerColor = colors.surface,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.fillMaxWidth().heightIn(max = 570.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = gutter),verticalAlignment = Alignment.CenterVertically) {
                    Heading("Pick dates")
                    Spacer(Modifier.weight(1f))
                    Link("Cancel") { open = false }
                }
                Box(Modifier.padding(horizontal = 8.dp)) {
                    Choices(presets.keys.toList(),selected,wrap = true) { selected = it; open = false }
                }
                DateRangePicker(state,modifier = Modifier.weight(1f),title = null,headline = null,
                    colors = DatePickerDefaults.colors(containerColor = colors.surface),showModeToggle = false)
                val from = state.selectedStartDateMillis?.let { LocalDate.ofEpochDay(it / DAY_MS) }
                val to = state.selectedEndDateMillis?.let { LocalDate.ofEpochDay(it / DAY_MS) }
                val label = when {
                    from == null -> "Select a day"
                    to == null || to == from -> from.format(format)
                    else -> "${from.format(format)} – ${to.format(format)}"
                }
                Box(Modifier.padding(horizontal = gutter,vertical = 8.dp)) {
                    Action("Apply · $label",from != null) {
                        start = requireNotNull(from).toEpochDay()
                        end = to?.toEpochDay() ?: start
                        selected = "Custom"
                        open = false
                    }
                }
            }
        }
    }
    content("from=$first&to=$last")
}

private data class Metric(val name: String,val value: String,val note: String = "",val route: String = "")

@Composable private fun Shop.Summary(stats: Obj) {
    val profit = stats.optJSONObject("profit")
    val count = stats.optInt("orderCount")
    val metrics = buildList {
        add(Metric("Sales",stats.rs("sales"),if(count == 1) "1 bill" else "$count bills"))
        if(profit != null) add(Metric("Net profit",profit.rs("net"),if(profit.optInt("uncosted") > 0) "Costs missing" else "After expenses"))
        else add(Metric("Average bill",money(if(count > 0) stats.optDouble("sales",0.0)/count else 0.0)))
        if(stats.has("khataTotal")) add(Metric("Customers owe",stats.rs("khataTotal"),"${stats.optInt("khataCustomers")} customers","khata"))
        if(stats.has("lowStock")) add(Metric("Low stock",stats.s("lowStock"),"Low or sold out","products"))
        if(stats.has("stockValue")) add(Metric("Stock value",stats.rs("stockValue"),if(stats.optInt("uncosted") > 0) "Costs missing" else "At cost","stock"))
        if(stats.has("supplierTotal")) add(Metric("You owe suppliers",stats.rs("supplierTotal"),"Outstanding","suppliers"))
        if(stats.has("newCustomers")) add(Metric("New customers",stats.s("newCustomers")))
        if(stats.has("cancelledCount")) add(Metric("Cancelled bills",stats.s("cancelledCount")))
    }
    Column(Modifier.fillMaxWidth().clip(rounded).background(colors.outlineVariant).padding(1.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp)) {
        metrics.chunked(2).forEachIndexed { row,pair ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                pair.forEach { metric ->
                    val link = when(metric.route) {
                        "products","stock" -> can("menu:view")
                        "khata" -> can("customers:view")
                        "suppliers" -> can("purchases:view")
                        else -> false
                    }
                    Column(Modifier.weight(1f).fillMaxHeight().background(if(row == 0) colors.primaryContainer else colors.surface)
                        .then(if(link) Modifier.clickable {
                            when(metric.route) {
                                "stock" -> go("products","Products",root = true)
                                "products" -> go("products","Low stock","low")
                                "khata" -> go("khata","Khata")
                                else -> go("suppliers","Suppliers")
                            }
                        } else Modifier).padding(12.dp),verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(metric.name,Modifier.weight(1f),style = MaterialTheme.typography.bodyMedium,color = colors.onSurfaceVariant)
                            if(link) Glyph(Mark.Next,Modifier.size(14.dp),colors.onSurfaceVariant)
                        }
                        Text(metric.value,style = MaterialTheme.typography.titleMedium,
                            fontSize = if(metric.value.length > 11) 15.sp else 19.sp,
                            color = if(metric.value.contains("-")) colors.error else if(row == 0) colors.primary else colors.onSurface)
                        if(metric.note.isNotEmpty()) Hint(metric.note)
                    }
                }
            }
        }
    }
}

@Composable fun Shop.Home() {
    Page {
        if(can("orders:create")) Pending(link = true)
        if (can("reports:view")) Range { query ->
            Load("dashboard?$query",onFailure = { Shortcuts() }) { data ->
                val stats = data.o("stats")
                Summary(stats)
                Panel {
                    Heading("How customers paid")
                    PairRow("Cash",stats.rs("cash"))
                    PairRow("Digital",stats.rs("digital"))
                    PairRow("Put on khata",stats.rs("onKhata"))
                    HorizontalDivider(color = colors.outlineVariant)
                    PairRow("Khata payments received",stats.rs("khataReceived"))
                }
                stats.optJSONObject("profit")?.let { profit ->
                    Panel {
                        Heading("Profit")
                        PairRow("Cost of goods",profit.rs("goodsCost"))
                        PairRow("Net profit",profit.rs("net"))
                        HorizontalDivider(color = colors.outlineVariant)
                        PairRow("Gross profit",profit.rs("gross"))
                        PairRow("Expenses",profit.rs("expenses"))
                    }
                }
                if(can("customers:view") && data.rows("slipping").isNotEmpty()) {
                    Heading("Inactive customers")
                    data.rows("slipping").take(5).forEach { customer ->
                        Entry(customer.name,"Last bill ${customer.s("lastOrderAt").take(10)}",initials = true) {
                            go("customer",customer.name,customer.id)
                        }
                    }
                }
                val best = data.rows("top").take(5)
                if (best.isNotEmpty()) {
                    Heading("Top products")
                    best.forEach { Entry(it.name,join(it.s("sizeName"),it.s("qty"),it.s("unit")),it.rs("sales"),mark = Mark.Box) }
                }
            }
        } else Shortcuts()
    }
}

@Composable private fun Shop.Shortcuts() {
    val links = listOf(
        Triple("products","Products",Mark.Box) to "menu:view",
        Triple("customers","Customers",Mark.People) to "customers:view",
        Triple("cash","Cash book",Mark.Cash) to "cash:view",
        Triple("purchases","Purchases",Mark.Truck) to "purchases:view"
    ).filter { can(it.second) }.map { it.first }
    if(links.isNotEmpty()) {
        Surface(shape = rounded,color = colors.surface,border = BorderStroke(1.dp,colors.outlineVariant)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                links.forEach { (route,title,icon) ->
                    val tint = when(icon) {
                        Mark.Cash -> Color(0xff148775)
                        Mark.People -> Color(0xff2776cc)
                        Mark.Truck -> Color(0xffc56c19)
                        else -> colors.primary
                    }
                    Column(Modifier.weight(1f).clip(control).clickable { go(route,title) }.padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Tile(icon,tone = tint)
                        Text(title,style = MaterialTheme.typography.labelMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
        }
    }
    if(!can("reports:view")) {
        if(can("orders:view")) Entry("Bill history","Find a receipt or return items",mark = Mark.Bills) { go("orders","Bills",root = true) }
        if(can("customers:view")) Entry("Customer khata","Balances and payments",mark = Mark.Book) { go("khata","Khata") }
        if(can("purchases:manage")) Action("+ New purchase") { go("buy","New purchase") }
        if(links.isEmpty() && !can("orders:view") && can("orders:create"))
            Empty(Mark.Cart,"Ready for a sale","Tap + to start a bill.")
        if(links.isEmpty() && !can("orders:view") && !can("orders:create"))
            Empty(Mark.Shield,"No store tools assigned","Ask the owner to check your role.")
    }
}

private fun menuIcon(route: String) = when(route) {
    "products" -> Mark.Box
    "customers","members" -> Mark.People
    "khata" -> Mark.Book
    "suppliers" -> Mark.Truck
    "purchases" -> Mark.Cart
    "cash" -> Mark.Cash
    "roles" -> Mark.Shield
    "audit" -> Mark.Time
    "devices" -> Mark.Device
    "inbox" -> Mark.Chat
    else -> Mark.Settings
}

@Composable fun Shop.More() {
    Page {
        if(!terminal) Entry("My account",me.o("user").s("email").ifBlank { me.o("user").name },mark = Mark.People) { go("account","My account") }
        Entry(store.name,branch.name,photo = store.s("logo"),mark = Mark.Store) { if (terminal) lockCounter() else go("stores","Your stores") }
        val groups = listOf(
            "Store" to listOf(
            Triple("customers","Customers","customers:view"),
            Triple("khata","Khata","customers:view"),Triple("suppliers","Suppliers","purchases:view"),
            Triple("purchases","Purchases","purchases:view"),Triple("cash","Cash book","cash:view")),
            "Team and settings" to listOf(
            Triple("inbox","WhatsApp","orders:view"),Triple("members","Staff","staff:view"),
            Triple("roles","Roles","roles:manage"),Triple("audit","Activity","audit:view"),
            Triple("devices","Devices","devices:manage"),Triple("settings","Store settings","settings:manage")
        ))
        groups.forEach { (label, links) ->
            val allowed = links.filter { can(it.third) }
            if (allowed.isNotEmpty()) {
                Heading(label)
                Surface(shape = rounded,color = colors.surface) {
                    Column {
                        allowed.forEachIndexed { index,(route,title,_) ->
                            if(index != 0) HorizontalDivider(Modifier.padding(horizontal = gutter),color = colors.outlineVariant.copy(alpha = .45f))
                            Entry(title,mark = menuIcon(route)) { go(route,title) }
                        }
                    }
                }
            }
        }
        if(terminal) {
            Action("Lock counter") { lockCounter() }
            return@Page
        }
        Link("Sign out",true) { signOut() }
    }
}
