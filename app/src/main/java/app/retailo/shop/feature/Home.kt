package app.retailo.shop

import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.*
import androidx.compose.foundation.*
import androidx.compose.foundation.shape.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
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
    val ranges = listOf("Today","Yesterday","7 days","Month")
    Row(Modifier.fillMaxWidth().background(colors.surface,control).padding(3.dp),
        verticalAlignment = Alignment.CenterVertically) {
        ranges.forEach { label ->
            val active = span == label
            Box(Modifier.weight(if(label == "Yesterday") 1.4f else 1f).clip(control)
                .background(if(active) colors.primaryContainer else colors.surface)
                .then(Modifier.selectable(selected = active) { span = label })
                .heightIn(min = 44.dp).padding(vertical = 5.dp),contentAlignment = Alignment.Center) {
                Text(label,style = MaterialTheme.typography.labelMedium,
                    color = if(active) colors.primary else colors.onSurfaceVariant,
                    fontWeight = if(active) FontWeight.Bold else FontWeight.Medium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
    content("from=$first&to=${if (span == "Yesterday") first else now}")
}
@Composable fun Shop.Home() {
    Page {
        if(can("orders:create")) Pending(link = true)
        if (can("reports:view")) Range { query ->
            Load("dashboard?$query",onFailure = { Shortcuts() }) { data ->
                val stats = data.o("stats")
                SalesCard(stats)
                Shortcuts()
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if(can("customers:view")) Insight("Khata due",stats.rs("khataTotal"),Mark.Book,Modifier.weight(1f)) { go("khata","Khata") }
                    if(can("menu:view")) Insight("Low stock",stats.s("lowStock"),Mark.Box,Modifier.weight(1f)) { go("products","Products","low") }
                }
                stats.optJSONObject("profit")?.let { profit ->
                    Panel {
                        PairRow("Net profit",profit.rs("net"))
                        HorizontalDivider(color = colors.outlineVariant)
                        PairRow("Gross profit",profit.rs("gross"))
                        PairRow("Expenses",profit.rs("expenses"))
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
        if(links.isEmpty() && !can("orders:view") && !can("orders:create"))
            Empty(Mark.Shield,"No store tools assigned","Ask the owner to check your role.")
    }
}

@Composable private fun Insight(title: String,value: String,icon: Mark,modifier: Modifier,click: () -> Unit) {
    Surface(onClick = click,modifier = modifier,shape = rounded,color = colors.surface,border = BorderStroke(1.dp,colors.outlineVariant)) {
        Column(Modifier.padding(14.dp),verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Glyph(icon,Modifier.size(17.dp),colors.onSurfaceVariant)
                Text(title,Modifier.weight(1f),style = MaterialTheme.typography.bodyMedium,color = colors.onSurfaceVariant)
                Glyph(Mark.Next,Modifier.size(14.dp),colors.onSurfaceVariant)
            }
            Text(value,style = MaterialTheme.typography.titleLarge,fontSize = 21.sp)
        }
    }
}

@Composable private fun Shop.SalesCard(stats: Obj) {
    val ink = if(colors.primary.luminance() > .4f) lerp(colors.primary, Color.Black,.5f) else colors.primary
    val amounts = listOf("Cash" to "cash","Digital" to "digital","On khata" to "onKhata")
    val shades = listOf(Color.White,Color(0xff78e5d0),Color(0xffffcd85))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(21.dp))
        .background(Brush.linearGradient(listOf(lerp(ink,Color.Black,.32f),ink)))
        .drawBehind {
            val focus = Offset(size.width*1.03f,size.height * -.22f)
            repeat(3) { drawCircle(Color.White.copy(alpha = .045f),size.height*(.66f + it*.17f),focus) }
        }.padding(18.dp),verticalArrangement = Arrangement.spacedBy(10.dp)) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Total sales",Modifier.weight(1f),fontSize = 14.sp)
                val count = stats.optInt("orderCount")
                Row(Modifier.clip(CircleShape).background(Color.White.copy(alpha=.15f))
                    .padding(horizontal = 10.dp,vertical = 6.dp),verticalAlignment = Alignment.CenterVertically) {
                    Glyph(Mark.Bills,Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(if(count == 1) "1 bill" else "$count bills",style = MaterialTheme.typography.labelMedium)
                }
            }
            Text(stats.rs("sales"),fontSize = 34.sp,lineHeight = 39.sp,fontWeight = FontWeight.Bold,letterSpacing = (-1).sp)
            Row(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(Color.White.copy(alpha=.18f)),
                horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                amounts.forEachIndexed { index,(_,key) ->
                    val part = stats.optDouble(key,0.0).toFloat()
                    if(part > 0) Spacer(Modifier.weight(part).fillMaxHeight().background(shades[index],CircleShape))
                }
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                amounts.forEachIndexed { index,(label,key) ->
                    Column(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Spacer(Modifier.size(6.dp).background(shades[index],CircleShape))
                            Spacer(Modifier.width(5.dp))
                            Text(label,style = MaterialTheme.typography.labelMedium)
                        }
                        Text(stats.rs(key),fontSize = 14.sp,fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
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
        Entry(store.name,branch.name,photo = store.s("logo"),mark = Mark.Store) { if (terminal) lockCounter() else go("stores","Your stores") }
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
        Entry("My account",me.o("user").s("email"),initials = true) { go("account","My account") }
        Link("Sign out",true) { signOut() }
    }
}
