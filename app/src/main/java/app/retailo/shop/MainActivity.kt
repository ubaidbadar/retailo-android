package app.retailo.shop

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import app.retailo.shop.data.*
import kotlinx.coroutines.*
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.retailo.shop.ui.theme.RetailoTheme
import androidx.lifecycle.compose.LocalLifecycleOwner

class MainActivity : ComponentActivity() {
    private val model by viewModels<Shop>()
    override fun onUserInteraction() {
        super.onUserInteraction()
        model.touched = android.os.SystemClock.elapsedRealtime()
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { Retailo(model) }
    }
}

@Composable fun Retailo(shop: Shop) = with(shop) {
    LaunchedEffect(terminal) {
        if (terminal) {
            val idle = me.o("device").o("settings").optLong("idleLockSeconds",90) * 1000L
            while (isActive) {
                delay(500)
                if (!busy && android.os.SystemClock.elapsedRealtime() - touched >= idle) lockCounter()
            }
        }
    }
    val owner = LocalLifecycleOwner.current
    val visible = page.route in listOf("home","orders","bill","products","cash","customers","khata")
    LaunchedEffect(scopeKey,visible,owner) {
        if (visible && can("orders:view")) owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var reconnect = false
            while (isActive) {
                if (reconnect) refresh++
                api.watchOrders().collect { if(!busy) refresh++ }
                reconnect = true
                delay(5000)
            }
        }
    }
    RetailoTheme(settings.o("appearance")) {
        val current = page
        val holder = key(scopeKey) { rememberSaveableStateHolder() }
        BackHandler(stack.size > 1 || busy) { back() }
        Scaffold(Modifier.imePadding(), bottomBar = {
            if (stack.size == 1 && current.route in listOf("home","orders","more")) {
                Column(Modifier.navigationBarsPadding()) {
                    if(current.route in listOf("home","orders") && can("orders:create")) {
                        Box(Modifier.padding(horizontal = gutter,vertical = 4.dp)) {
                            Action("+ New bill",branch.id.isNotBlank() && !busy) { go("sale","New bill") }
                        }
                    }
                    Tabs()
                }
            }
        }) { inset ->
            Column(Modifier.padding(inset).fillMaxSize()) {
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth()) else Spacer(Modifier.height(4.dp))
                if (error.isNotBlank()) Surface(color = colors.errorContainer, modifier = Modifier.fillMaxWidth()
                    .semantics { liveRegion = LiveRegionMode.Polite }) {
                    Row(Modifier.padding(start = gutter), verticalAlignment = Alignment.CenterVertically) {
                        Text(error, Modifier.weight(1f).padding(vertical = 10.dp))
                        IconButton({ error = "" }) { Icon(Icons.Default.Close, "Dismiss message") }
                    }
                }
                key(scopeKey) {
                    AnimatedContent(current, transitionSpec = {
                        val direction = if (backwards) -1 else 1
                        (slideInHorizontally(tween(245)) { direction * it } + fadeIn()) togetherWith
                            (slideOutHorizontally(tween(220)) { -direction * it / 3 } + fadeOut())
                    }, label = "Screen") { visit ->
                        DisposableEffect(visit) {
                            onDispose { if (visit !in stack) holder.removeState(visit.serial) }
                        }
                        holder.SaveableStateProvider(visit.serial) {
                            Column(Modifier.fillMaxSize().background(colors.background)) {
                                Header(visit)
                                CompositionLocalProvider(LocalVisit provides visit) { Screen(visit) }
                            }
                        }
                    }
                }
            }
        }
        confirm?.let { (message, action) ->
            Sheet(message, { confirm = null }) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Link("Cancel") { confirm = null }
                    Link("Confirm", true) { confirm = null; action() }
                }
            }
        }
    }
}


private val authScreens = setOf("login","signup","forgot","reset","verify")
private val refreshable = setOf("home","orders","products","customers","cash","purchases","suppliers","inbox","khata","thread")

@Composable private fun Shop.Header(visit: Visit) {
    val home = visit.route == "home"
    val auth = visit.route in authScreens
    val hasBack = stack.indexOf(visit) > 0
    Row(Modifier.fillMaxWidth().heightIn(min = if(home || auth) 68.dp else 58.dp).padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if(hasBack) IconButton({ back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack,"Back") }
        else Spacer(Modifier.width(gutter))
        when {
            auth -> {
                Image(painterResource(R.drawable.retailo),null,Modifier.size(32.dp))
                Spacer(Modifier.width(9.dp))
                Text("Retailo",style = MaterialTheme.typography.titleLarge,fontSize = 21.sp)
            }
            home -> {
                Row(Modifier.weight(1f).clip(control).clickable(enabled = !terminal && !busy) { go("stores","Your stores") }
                    .padding(vertical = 6.dp),verticalAlignment = Alignment.CenterVertically) {
                    val logo = store.s("logo")
                    if(logo.isBlank()) Tile(Mark.Store)
                    else coil.compose.AsyncImage(if(logo.startsWith("/")) BuildConfig.API + logo else logo,null,Modifier.size(42.dp).clip(control))
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        Text(visit.title,style = MaterialTheme.typography.titleLarge,fontSize = 20.sp,maxLines = 1,overflow = TextOverflow.Ellipsis)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(branch.name.ifBlank { "Choose a branch" },Modifier.weight(1f,fill = false),
                                color = colors.onSurfaceVariant,style = MaterialTheme.typography.bodyMedium,maxLines = 1,overflow = TextOverflow.Ellipsis)
                            if (!terminal) Glyph(Mark.Down,Modifier.size(16.dp),colors.onSurfaceVariant)
                        }
                    }
                }
                if(terminal) Link("Lock") { lockCounter() }
            }
            else -> Text(visit.title,Modifier.weight(1f),style = MaterialTheme.typography.titleLarge,
                maxLines = 1,overflow = TextOverflow.Ellipsis)
        }
        if (visit.route == "stores" && store.id.isBlank()) Link("Sign out",true) { signOut() }
        else if (visit.route in refreshable) IconButton({ refresh++ }) {
            Icon(Icons.Default.Refresh,"Refresh",tint = colors.onSurfaceVariant)
        }
    }
}

private val tabs = listOf(Triple("home","Home",Mark.Home),Triple("orders","Bills",Mark.Bills),Triple("more","More",Mark.Grid))

@Composable private fun Shop.Tabs() {
    Surface(Modifier.padding(horizontal = gutter,vertical = 8.dp), shape = CircleShape, border = BorderStroke(1.dp,colors.outlineVariant),
        shadowElevation = 2.dp, color = colors.surface) {
        Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(5.dp)) {
            tabs.forEach { (route,title,icon) ->
                if (route != "orders" || can("orders:view")) {
                    val active = page.route == route
                    val tint = animateColorAsState(if(active) colors.primaryContainer else colors.surface, tween(170),label = "Tab")
                    val content = if(active) colors.primary else colors.onSurfaceVariant
                    Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape).drawBehind { drawRect(tint.value) }
                        .semantics { selected = active; role = Role.Tab }.clickable(enabled = !active && !busy) {
                            go(route, if(route == "home") store.name else title,root = true)
                        }, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Glyph(icon,Modifier.size(20.dp),content)
                        Spacer(Modifier.width(6.dp))
                        Text(title,color = content,fontSize = 14.sp,fontWeight = if(active) FontWeight.Bold else FontWeight.Medium)
                    }
                }
            }
        }
    }
}
