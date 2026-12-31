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
import androidx.compose.material.icons.automirrored.filled.List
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
            if (stack.size == 1 && current.route in listOf("home","orders","more")) Tabs()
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
                                Row(Modifier.fillMaxWidth().height(60.dp).padding(end = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    if (stack.indexOf(visit) > 0) IconButton({ back() }) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                                    } else Spacer(Modifier.width(gutter))
                                    Text(visit.title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                    if (visit.route == "stores" && store.id.isBlank()) Link("Sign out", true) { signOut() }
                                    else if (visit.route in listOf("home","orders","products","customers","cash","purchases","suppliers","inbox"))
                                        IconButton({ refresh++ }) { Icon(Icons.Default.Refresh, "Refresh") }
                                }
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

@Composable private fun Shop.Tabs() {
    Surface(Modifier.navigationBarsPadding().padding(12.dp, 8.dp), shape = CircleShape, shadowElevation = 4.dp, color = colors.surface) {
        Row(Modifier.fillMaxWidth().height(64.dp).padding(6.dp)) {
            listOf(Triple("home","Home", Icons.Default.Home), Triple("orders","Bills",Icons.AutoMirrored.Filled.List),
                Triple("more","More",Icons.Default.MoreVert)).forEach { (route,title,icon) ->
                if (route != "orders" || can("orders:view")) {
                    val active = page.route == route
                    val tint = animateColorAsState(if (active) colors.primary else colors.surface, label = "Tab")
                    Row(Modifier.weight(1f).fillMaxHeight().clip(CircleShape).drawBehind { drawRect(tint.value) }
                        .semantics { selected = active; role = Role.Tab }.clickable(enabled = !active && !busy) { go(route, if (route == "home") store.name else title, root = true) },
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        CompositionLocalProvider(LocalContentColor provides if (active) colors.onPrimary else colors.onSurface) {
                            Icon(icon, null); Spacer(Modifier.width(5.dp)); Text(title)
                        }
                    }
                }
            }
        }
    }
}
