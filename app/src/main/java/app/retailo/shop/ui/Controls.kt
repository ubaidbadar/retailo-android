package app.retailo.shop

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.material.icons.filled.Close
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
val gap = 12.dp
val gutter = 16.dp
val rounded = RoundedCornerShape(16.dp)
val control = RoundedCornerShape(12.dp)
val methods = listOf("cash","card","jazzcash","easypaisa","bank")
private val wordBoundary = Regex("(?<=[a-z])(?=[A-Z])")
fun String.label() = replace('_',' ').replace('-',' ').replace(wordBoundary," ").replaceFirstChar { it.uppercase() }
fun money(n: Number) = "Rs " + java.text.DecimalFormat("#,##0.##").format(n)
fun Obj.rs(key: String) = money(optDouble(key, 0.0))
fun String.url() = android.net.Uri.encode(this)
fun join(vararg words: String) = words.filter { it.isNotBlank() }.joinToString("  ·  ")

@Composable fun Page(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(gutter, 6.dp, gutter, 28.dp),
        verticalArrangement = Arrangement.spacedBy(gap), content = content)
}

@Composable fun Panel(accent: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = rounded, border = if(accent) null else BorderStroke(1.dp,colors.outlineVariant), color = if (accent) colors.primary else colors.surface,
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(gutter), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}
@Composable fun Heading(text: String) = Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
@Composable fun Hint(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = LocalContentColor.current.copy(alpha = .76f))
@Composable fun Action(label: String, enabled: Boolean = true, click: () -> Unit) {
    Button(click, Modifier.fillMaxWidth().heightIn(min = 50.dp), shape = control, enabled = enabled,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
        if(label.startsWith("+")) {
            Glyph(Mark.Plus,Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(label.removePrefix("+").trimStart())
    }
}
@Composable fun Link(text: String, danger: Boolean = false, click: () -> Unit) {
    TextButton(onClick = click,shape = control,contentPadding = PaddingValues(horizontal = 8.dp),
        colors = ButtonDefaults.textButtonColors(contentColor = if(danger) colors.error else colors.primary)) {
        if(text.startsWith("+")) Glyph(Mark.Plus,Modifier.size(18.dp))
        if(text == "Sign out") Glyph(Mark.Exit,Modifier.size(18.dp))
        if(text.startsWith("+") || text == "Sign out") Spacer(Modifier.width(5.dp))
        Text(text.removePrefix("+").trimStart(),fontSize = 14.sp)
    }
}
@Composable fun Entry(title: String, note: String = "", value: String = "", photo: String = "", mark: Mark? = null, initials: Boolean = false, click: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(rounded).background(colors.surface)
        .then(if (click != null) Modifier.clickable(onClick = click) else Modifier)
        .padding(14.dp, 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (photo.isNotBlank()) coil.compose.AsyncImage(if (photo.startsWith("/")) BuildConfig.API + photo else photo,
            null, Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        else if (initials) {
            Box(Modifier.size(40.dp).background(colors.primaryContainer,CircleShape),contentAlignment = Alignment.Center) {
                Text(title.trim().split(" ").filter { it.isNotEmpty() }.take(2).joinToString("") { it.take(1) }.uppercase(),color = colors.primary,fontWeight = FontWeight.Bold)
            }
        } else if(mark != null) Tile(mark)
        Column(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (note.isNotBlank()) Hint(note)
        }
        if (value.isNotBlank()) Text(value, fontWeight = FontWeight.Bold, color = colors.primary)
        if (click != null) Glyph(Mark.Next,Modifier.size(17.dp),colors.onSurfaceVariant)
    }
}
@Composable fun PairRow(title: String, value: String) {
    Row(Modifier.fillMaxWidth()) { Text(title, Modifier.weight(1f)); Text(value, fontWeight = FontWeight.SemiBold) }
}
@Composable fun Field(label: String, value: String, modifier: Modifier = Modifier, kind: String = "", submit: (() -> Unit)? = null, change: (String) -> Unit) {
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
        modifier.fillMaxWidth().semantics { if (hint != null) contentType = hint }, label = if(kind == "search") null else {{ Text(label) }},
        placeholder = if(kind == "search") {{ Text(label) }} else null,
        leadingIcon = if(kind == "search") {{ Glyph(Mark.Search,Modifier.size(20.dp)) }} else null,
        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = colors.surface, focusedContainerColor = colors.surface,
            unfocusedBorderColor = if(kind == "search") colors.outlineVariant else colors.outline),
        shape = control,
        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = type,
            imeAction = if(submit == null) ImeAction.Default else ImeAction.Search),
        keyboardActions = if(submit == null) androidx.compose.foundation.text.KeyboardActions.Default
            else androidx.compose.foundation.text.KeyboardActions(onSearch = { submit() }),
        visualTransformation = if (kind == "password" && !show) PasswordVisualTransformation() else VisualTransformation.None,
        trailingIcon = when {
            kind == "password" -> {{ IconButton({ show = !show }) {
                Glyph(if(show) Mark.Hidden else Mark.Eye,description = if(show) "Hide password" else "Show password")
            } }}
            kind == "search" && value.isNotBlank() -> {{ IconButton({ change("") }) {
                Icon(androidx.compose.material.icons.Icons.Default.Close,"Clear search")
            } }}
            else -> null
        })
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

@Composable fun Choices(options: List<String>, selected: String, wrap: Boolean = false, select: (String) -> Unit) {
    val chips: @Composable () -> Unit = {
        options.forEach { option ->
            val active = selected == option
            FilterChip(active,{ select(option) },{
                Text(when(option) {
                    "jazzcash" -> "JazzCash"
                    "easypaisa" -> "Easypaisa"
                    "vip" -> "VIP"
                    else -> option.label()
                },fontSize = 13.sp,fontWeight = if(active) FontWeight.Bold else FontWeight.Medium)
            },shape = RoundedCornerShape(10.dp),border = if(active) null else BorderStroke(1.dp,colors.outlineVariant),
            colors = FilterChipDefaults.filterChipColors(containerColor = colors.surface, labelColor = colors.onSurfaceVariant,
                selectedContainerColor = colors.primaryContainer,selectedLabelColor = colors.primary))
        }
    }
    if(wrap) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { chips() }
    else Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
}

@Composable fun Picker(label: String, options: List<Obj>, selected: String, optional: Boolean = false, select: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Entry(label, options.find { it.id == selected }?.name ?: if (optional) "Walk-in" else "Choose") { open = true }
    if (open) {
        var search by remember { mutableStateOf("") }
        Sheet(label, { open = false }) {
            Field("Search", search,kind = "search") { search = it }
            val matches = remember(options,search) { options.filter { join(it.name,it.s("phone")).contains(search,true) } }
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                if (optional) item { Entry("Walk-in") { select(""); open = false } }
                items(matches) {
                    Entry(it.name, it.s("phone")) { select(it.id); open = false }
                }
                if (matches.isEmpty()) item { Hint(if(search.isBlank()) "No records yet." else "No matches found.") }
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

@Composable fun Shop.Load(path: String, snapshot: MenuSnapshot? = null, onFailure: (@Composable () -> Unit)? = null, content: @Composable (Obj) -> Unit) {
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
        problem.isNotEmpty() -> {
            Panel { Hint(problem); Link("Retry") { attempt++ } }
            onFailure?.invoke()
        }
        data == null -> Skeleton()
        cached -> Column {
            Hint("Offline · Last loaded prices and stock")
            content(data!!)
        }
        else -> content(data!!)
    }
}
