package app.retailo.shop

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import app.retailo.shop.data.*
import kotlinx.coroutines.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.*
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.graphicsLayer

internal val LocalVisit = staticCompositionLocalOf<Visit?> { null }
val colors @Composable get() = MaterialTheme.colorScheme
val gap = 14.dp
val gutter = 16.dp
val rounded = RoundedCornerShape(20.dp)
val methods = listOf("cash","card","jazzcash","easypaisa","bank")
fun String.label() = replaceFirstChar { it.uppercase() }
fun money(n: Number) = "Rs " + java.text.DecimalFormat("#,##0.##").format(n)
fun Obj.rs(key: String) = money(optDouble(key, 0.0))
fun String.url() = android.net.Uri.encode(this)
fun join(vararg words: String) = words.filter { it.isNotBlank() }.joinToString("  ·  ")

@Composable fun Page(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(gutter, 6.dp, gutter, 28.dp),
        verticalArrangement = Arrangement.spacedBy(gap), content = content)
}

@Composable fun Panel(accent: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = rounded, color = if (accent) colors.primary else colors.surface,
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(gutter), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}
@Composable fun Heading(text: String) = Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
@Composable fun Hint(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = LocalContentColor.current.copy(alpha = .76f))
@Composable fun Action(label: String, enabled: Boolean = true, click: () -> Unit) {
    Button(click, Modifier.fillMaxWidth().heightIn(min = 50.dp), enabled = enabled) { Text(label) }
}
@Composable fun Link(text: String, danger: Boolean = false, click: () -> Unit) {
    TextButton(onClick = click) { Text(text, color = if (danger) colors.error else colors.primary) }
}
@Composable fun Entry(title: String, note: String = "", value: String = "", photo: String = "", click: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(rounded).background(colors.surface)
        .then(if (click != null) Modifier.clickable(onClick = click) else Modifier)
        .padding(14.dp, 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (photo.isNotBlank()) coil.compose.AsyncImage(if (photo.startsWith("/")) BuildConfig.API + photo else photo,
            null, Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (note.isNotBlank()) Hint(note)
        }
        if (value.isNotBlank()) Text(value, fontWeight = FontWeight.Bold, color = colors.primary)
        if (click != null) Text("›", fontSize = 22.sp, color = colors.onSurfaceVariant)
    }
}
@Composable fun PairRow(title: String, value: String) {
    Row(Modifier.fillMaxWidth()) { Text(title, Modifier.weight(1f)); Text(value, fontWeight = FontWeight.SemiBold) }
}
@Composable fun Field(label: String, value: String, modifier: Modifier = Modifier, kind: String = "", change: (String) -> Unit) {
    val type = when(kind) {
        "number" -> KeyboardType.Decimal
        "email" -> KeyboardType.Email
        "phone" -> KeyboardType.Phone
        "password" -> KeyboardType.Password
        else -> KeyboardType.Text
    }
    var show by remember { mutableStateOf(false) }
    val hint = when {
        kind == "email" -> ContentType.EmailAddress
        kind == "phone" -> ContentType.PhoneNumber
        kind == "password" && label.startsWith("New") -> ContentType.NewPassword
        kind == "password" && label.contains("password",true) -> ContentType.Password
        else -> null
    }
    OutlinedTextField(value, { if (kind != "number" || it.matches(Regex("-?[0-9]{0,10}([.][0-9]{0,3})?"))) change(it) },
        modifier.fillMaxWidth().semantics { if (hint != null) contentType = hint }, label = { Text(label) }, shape = RoundedCornerShape(15.dp),
        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = type),
        visualTransformation = if (kind == "password" && !show) PasswordVisualTransformation() else VisualTransformation.None,
        trailingIcon = if (kind == "password") {{ Link(if (show) "Hide" else "Show") { show = !show } }} else null)
}

class Form {
    val values = mutableStateMapOf<String,String>()
    operator fun get(key: String) = values[key].orEmpty()
    operator fun set(key: String, value: String) { values[key] = value }
    fun payload(vararg keys: String) = Obj().apply { keys.forEach { put(it, this@Form[it].trim()) } }
    @Composable fun Input(key: String, label: String, kind: String = "", initial: String = "") {
        if (key !in values) this[key] = initial
        Field(label, this[key], kind = kind) { this[key] = it }
    }
}
@Composable fun form(): Form = rememberSaveable(saver = androidx.compose.runtime.saveable.mapSaver(
    save = { it.values.filterValues { value -> !value.startsWith("data:image") } }, restore = { map -> Form().apply { map.forEach { (k,v) -> this[k] = v as String } } }
)) { Form() }

@Composable fun Choices(options: List<String>, selected: String, select: (String) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { FilterChip(selected == it, { select(it) }, { Text(it.label()) }, shape = CircleShape) }
    }
}

@Composable fun Picker(label: String, options: List<Obj>, selected: String, optional: Boolean = false, select: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Entry(label, options.find { it.id == selected }?.name ?: if (optional) "Walk-in" else "Choose") { open = true }
    if (open) {
        var search by remember { mutableStateOf("") }
        Sheet(label, { open = false }) {
            Field("Search", search) { search = it }
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                if (optional) item { Entry("Walk-in") { select(""); open = false } }
                items(options.filter { join(it.name, it.s("phone")).contains(search, true) }) {
                    Entry(it.name, it.s("phone")) { select(it.id); open = false }
                }
                if (options.isEmpty()) item { Hint("No records yet.") }
            }
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun Sheet(title: String, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
        Column(Modifier.fillMaxWidth().imePadding().padding(gutter, 0.dp, gutter, 22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) { Heading(title); content() }
    }
}
@Composable fun Skeleton() {
    val opacity = rememberInfiniteTransition(label = "Loading").animateFloat(.35f,.85f,
        infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "Pulse")
    Column(Modifier.padding(gutter).graphicsLayer { alpha = opacity.value }, verticalArrangement = Arrangement.spacedBy(gap)) {
        repeat(5) { Spacer(Modifier.fillMaxWidth().height(if (it == 0) 124.dp else 68.dp).background(colors.surfaceVariant, rounded)) }
    }
}
class MenuSnapshot(var menu: Obj? = null, var offline: Boolean = false)

@Composable fun Shop.Load(path: String, snapshot: MenuSnapshot? = null, content: @Composable (Obj) -> Unit) {
    var data by remember(path) { mutableStateOf(snapshot?.menu) }
    var cached by remember(path) { mutableStateOf(snapshot?.offline ?: false) }
    var problem by remember(path) { mutableStateOf("") }
    var attempt by remember { mutableIntStateOf(0) }
    val active = LocalVisit.current == page
    LaunchedEffect(path, refresh, attempt, active) {
        if (!active || snapshot?.menu != null) return@LaunchedEffect
        problem = ""
        val cacheKey = if(path == "menu" && page.route == "sale") "menu/$scopeKey/${can("menu:cost")}" else null
        try {
            val answer = api.call(path)
            cached = false
            if(cacheKey != null) withContext(Dispatchers.IO) { api.vault.write(cacheKey, answer.toString()) }
            snapshot?.menu = answer
            data = answer
        } catch (e: Exception) {
            if (cacheKey != null && e is java.io.IOException) {
                data = withContext(Dispatchers.IO) { api.vault.read(cacheKey)?.let { Obj(it) } }
                cached = data != null
                snapshot?.menu = data
                snapshot?.offline = cached
            }
            if (!cached) problem = fail(e)
        }
    }
    when {
        problem.isNotEmpty() -> Panel { Hint(problem); Link("Retry") { attempt++ } }
        data == null -> Skeleton()
        cached -> Column {
            Hint("Offline · Last loaded prices and stock")
            content(data!!)
        }
        else -> content(data!!)
    }
}
