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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.core.animateFloatAsState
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
            if (stack.size == 1 && tabs.any { it.first == current.route }) Tabs()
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

private val tabs = listOf(
    Triple("home","Home",Mark.Home),
    Triple("products","Products",Mark.Box),
    Triple("orders","Bills",Mark.Bills),
    Triple("more","More",Mark.Menu)
)

@Composable private fun Shop.Tabs() {
    val visible = tabs.filter { (route,_,_) ->
        when(route) {
            "products" -> can("menu:view")
            "orders" -> can("orders:view")
            else -> true
        }
    }
    Row(Modifier.navigationBarsPadding().fillMaxWidth().padding(horizontal = 12.dp,vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(Modifier.weight(1f),shape = CircleShape,shadowElevation = 2.dp,color = colors.surface) {
            BoxWithConstraints(Modifier.fillMaxWidth().padding(4.dp)) {
                // Reserve at least 48 dp for every inactive tab on compact phones.
                val extra = ((maxWidth / 48.dp) - visible.size).coerceIn(0f,1.2f)
                val largeText = LocalDensity.current.fontScale > 1.15f
                val compact = extra < .9f
                Row(Modifier.fillMaxWidth().selectableGroup(),verticalAlignment = Alignment.CenterVertically) {
                    visible.forEach { (route,title,icon) ->
                        val active = page.route == route
                        val progress by animateFloatAsState(if(active) 1f else 0f,tween(190),label = "Tab width")
                        val fill by animateColorAsState(if(active) colors.primary else colors.surface,tween(190),label = "Tab fill")
                        val ink by animateColorAsState(if(active) colors.onPrimary else colors.onSurfaceVariant,tween(190),label = "Tab ink")
                        Row(Modifier.weight(1f + extra * progress).heightIn(min = 48.dp)
                            .clip(CircleShape).background(fill)
                            .selectable(active,enabled = !busy,role = Role.Tab) {
                                if(!active) go(route,if(route == "home") store.name else title,root = true)
                            }.semantics { contentDescription = title },
                            horizontalArrangement = Arrangement.Center,verticalAlignment = Alignment.CenterVertically) {
                            if(!active || !largeText && extra >= .55f) Glyph(icon,Modifier.size(if(active && compact) 18.dp else 21.dp),ink)
                            if(active && progress > .8f) {
                                if(!largeText && extra >= .55f) Spacer(Modifier.width(if(compact) 3.dp else 6.dp))
                                Text(title,modifier = Modifier.clearAndSetSemantics { },color = ink,fontSize = if(compact) 12.sp else 14.sp,
                                    fontWeight = FontWeight.SemiBold,maxLines = 1,overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
        if(can("orders:create") && branch.id.isNotBlank()) {
            FloatingActionButton(onClick = { if(!busy && branch.id.isNotBlank()) go("sale","New bill") },
                modifier = Modifier.size(56.dp),shape = CircleShape,containerColor = colors.primary,
                contentColor = colors.onPrimary,elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 2.dp)) {
                Glyph(Mark.Plus,Modifier.size(32.dp),description = "New bill")
            }
        }
    }
}
