package app.retailo.shop

import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import app.retailo.shop.data.*
import java.time.LocalDate

@Composable fun Range(content: @Composable (String) -> Unit) {
    var span by rememberSaveable { mutableStateOf("Today") }
    val now = LocalDate.now(java.time.ZoneId.of("Asia/Karachi"))
    val first = when (span) {
        "7 days" -> now.minusDays(6)
        "Month" -> now.withDayOfMonth(1)
        "Yesterday" -> now.minusDays(1)
        else -> now
    }
    Choices(listOf("Today","Yesterday","7 days","Month"),span) { span = it }
    content("from=$first&to=${if (span == "Yesterday") first else now}")
}
@Composable fun Shop.Home() {
    Page {
        if (terminal) Link("Lock counter") { lockCounter() }
        Entry(branch.name.ifBlank { "Choose a branch" }, me.o("user").name, photo = store.s("logo")) { if (terminal) lockCounter() else go("stores","Your stores") }
        if (can("orders:create")) Action("+   New bill",branch.id.isNotBlank()) { go("sale","New bill") }
        if(can("orders:create")) Pending(link = true)
        if (can("reports:view")) Range { query ->
            Load("dashboard?$query") { data ->
                val stats = data.o("stats")
                Panel(true) {
                    Hint("Sales   /   ${stats.optInt("orderCount")} bills")
                    Text(stats.rs("sales"),fontSize = 32.sp,fontWeight = FontWeight.Bold)
                    HorizontalDivider(color = colors.onPrimary.copy(alpha = .22f))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Cash" to "cash", "Digital" to "digital", "On khata" to "onKhata").forEach { (label,key) ->
                            Column(Modifier.weight(1f)) {
                                Hint(label)
                                Text(stats.rs(key),fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                if (stats.optJSONObject("profit") != null) Panel {
                    PairRow("Gross profit",stats.o("profit").rs("gross"))
                    PairRow("Expenses",stats.o("profit").rs("expenses"))
                    PairRow("Net profit",stats.o("profit").rs("net"))
                }
                if (can("customers:view")) Entry("Customer khata","${stats.optInt("khataCustomers")} customers",stats.rs("khataTotal")) { go("khata","Khata") }
                if (can("menu:view")) Entry("Low stock","Review products",stats.s("lowStock")) { go("products","Products","low") }
                val best = data.rows("top").take(5)
                if (best.isNotEmpty()) Heading("Top products")
                best.forEach { Entry(it.name,join(it.s("sizeName"),it.s("qty"),it.s("unit")),it.rs("sales")) }
            }
        }
        if(can("purchases:manage") && !can("orders:create")) Action("+   New purchase") { go("buy","New purchase") }
        if (can("menu:view")) Entry("Products","Prices and stock") { go("products","Products") }
        if (can("customers:view")) Entry("Customers","Contacts and payments") { go("customers","Customers") }
    }
}
@Composable fun Shop.More() {
    Page {
        Entry(store.name,branch.name,photo = store.s("logo")) { if (terminal) lockCounter() else go("stores","Your stores") }
        val groups = listOf(
            "Store" to listOf(
            Triple("products","Products","menu:view"),Triple("customers","Customers","customers:view"),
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
                            Entry(title) { go(route,title) }
                        }
                    }
                }
            }
        }
        if(terminal) {
            Action("Lock counter") { lockCounter() }
            return@Page
        }
        Entry("My account",me.o("user").s("email")) { go("account","My account") }
        Link("Sign out",true) { signOut() }
    }
}
