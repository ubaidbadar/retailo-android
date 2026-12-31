package app.retailo.shop

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import app.retailo.shop.data.*
import kotlinx.coroutines.*
import org.json.JSONArray
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.graphics.BitmapFactory
import android.graphics.Bitmap
import android.util.Base64
import java.io.ByteArrayOutputStream

@Composable fun Shop.Photo(f: Form, field: String, initial: String = "") {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) runTask {
            f[field] = withContext(Dispatchers.IO) {
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                while (maxOf(options.outWidth,options.outHeight) / options.inSampleSize > 800) options.inSampleSize *= 2
                options.inJustDecodeBounds = false
                val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,options) }
                requireNotNull(bitmap) { "Choose a readable picture." }
                val bytes = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG,82,bytes)
                "data:image/jpeg;base64," + Base64.encodeToString(bytes.toByteArray(),Base64.NO_WRAP)
            }
        }
    }
    Column(Modifier.fillMaxWidth(),horizontalAlignment = Alignment.CenterHorizontally) {
        val image = f[field].ifBlank { initial }
        if (image.isNotEmpty()) coil.compose.AsyncImage(if (image.startsWith("/")) BuildConfig.API + image else image,
            null, Modifier.size(86.dp).clip(CircleShape),contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        Link(if (image.isEmpty()) "Add photo" else "Change photo") { picker.launch("image/*") }
    }
}

val units = listOf("pc","set","pair","box","packet","dozen","bucket","gallon","litre","kg","bag","ft","m","length","roll")
fun Obj.matchesProduct(term: String) = term.isBlank() || join(name,s("brand"),s("description")).contains(term,true) ||
    rows("sizes").any { join(it.name,it.s("barcode"),it.s("code"),it.s("colour")).contains(term,true) }

@Composable fun Shop.Products(v: Visit) = Load("menu") { menu ->
    val products = remember(menu) { menu.rows("items") }
    val categories = remember(menu) { menu.rows("categories") }
    val product = products.find { it.id == v.arg } ?: Obj()
    when (v.route) {
        "products" -> {
            var search by rememberSaveable { mutableStateOf("") }
            var filter by rememberSaveable { mutableStateOf(if (v.arg == "low") "Low stock" else "All") }
            val categoryId = remember(categories,filter) { categories.find { it.name == filter }?.id }
            val shown = remember(menu,search,filter) { products.filter { p -> p.matchesProduct(search) && when(filter) {
                "Low stock" -> p.rows("sizes").any { it.optDouble("stock",0.0) <= it.optDouble("minStock",0.0) }
                "Hidden" -> p.optBoolean("hidden")
                "All" -> true
                else -> p.s("categoryId") == categoryId
            } } }
            LazyColumn(contentPadding = PaddingValues(gutter),verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item { ProductSearch(search) { search = it } }
                item { Choices(listOf("All","Low stock","Hidden") + categories.map { it.name },filter) { filter = it } }
                if (can("menu:update")) item {
                    FlowRow { Link("+ Product") { go("productEdit","New product") }; Link("Import") { go("importProducts","Import products") }; Link("Categories") { go("categories","Categories") } }
                }
                if (shown.isEmpty()) item { Empty(Mark.Box,"No products found","Try another name, barcode or category.") }
                items(shown,key = { it.id }) { p ->
                    val sizes = p.rows("sizes")
                    val stock = sizes.sumOf { it.s("stock").toBigDecimalOrNull() ?: java.math.BigDecimal.ZERO }
                    Entry(p.name,join(p.s("brand"), "${stock.stripTrailingZeros().toPlainString()} ${p.s("unit")}", if(p.optBoolean("hidden")) "Hidden" else ""),
                        sizes.firstOrNull()?.rs("price").orEmpty(), p.s("photo"),mark = Mark.Box) { go("product",p.name,p.id) }
                }
            }
        }
        "categories" -> Page {
            val f = form()
            f.Input("name","Category")
            Action(if (f["id"].isBlank()) "Add category" else "Save category") {
                val id = f["id"]
                save("menu/categories" + if(id.isBlank()) "" else "/$id",f.payload("name"),if(id.isBlank()) "POST" else "PATCH") { f.values.clear() }
            }
            categories.forEach { c -> Entry(c.name,"Edit") { f["id"] = c.id; f["name"] = c.name } }
        }
        "productEdit" -> ProductForm(product, categories)
        else -> Page {
            Entry(product.name,join(product.s("brand"),product.s("description")),photo = product.s("photo"),mark = Mark.Box)
            if (can("menu:update")) Link("Edit product") { go("productEdit","Edit product",product.id) }
            product.rows("sizes").forEach { size ->
                Panel {
                    PairRow(size.name.ifBlank { "Standard" },size.rs("price"))
                    Hint(join("${size.s("stock")} ${product.s("unit")} in stock", size.s("barcode")))
                    if (size.has("cost")) PairRow("Cost",size.rs("cost"))
                    if (can("menu:stock")) Link("Count stock") { go("count","Stock count",product.id + "/" + size.id) }
                }
            }
            Heading("Stock history")
            Load("menu/items/${product.id}/history") { history ->
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 510.dp)) { items(history.rows(),key = { it.id }) { Entry(it.s("type").label(),join(it.s("dayKey"),it.s("sizeName"),it.s("note")),it.s("qty")) } }
            }
        }
    }
}

@Composable private fun Shop.ProductForm(product: Obj, categories: List<Obj>) {
    val f = form()
    val sizes = product.rows("sizes")
    var count by rememberSaveable { mutableIntStateOf(maxOf(1,sizes.size)) }
    var category by rememberSaveable { mutableStateOf(product.s("categoryId")) }
    var unit by rememberSaveable { mutableStateOf(product.s("unit").ifBlank { "pc" }) }
    var hidden by rememberSaveable { mutableStateOf(product.optBoolean("hidden")) }
    Page {
        Panel {
            Photo(f,"photo",product.s("photo"))
            f.Input("name","Product name",initial = product.name)
            f.Input("brand","Brand",initial = product.s("brand"))
            f.Input("description","Description",initial = product.s("description"))
            if (categories.isEmpty()) Link("Add a category first") { go("categories","Categories") }
            else Picker("Category",categories,category) { category = it }
            Heading("Sold by")
            Choices(units,unit) { unit = it }
            Choices(listOf("Visible","Hidden"),if(hidden) "Hidden" else "Visible") { hidden = it == "Hidden" }
        }
        repeat(count) { index ->
            val size = sizes.getOrNull(index) ?: Obj()
            Panel {
                Heading("Variant ${index + 1}")
                for (key in listOf("name","code","colour","pack","barcode")) f.Input("$index$key",if (key == "name") "Size or variant" else key.label(),initial = size.s(key))
                for (key in listOf("price","cost","stock","minStock")) {
                    if (key == "cost" && !can("menu:cost") || key == "stock" && size.id.isNotBlank()) continue
                    f.Input("$index$key",when(key) { "minStock" -> "Low stock level"; "stock" -> "Opening stock"; else -> key.label() },"number",size.s(key))
                }
            }
        }
        Row {
            Link("+ Variant") { count++ }
            if (count > maxOf(1,sizes.size)) Link("Remove last",true) { count-- }
        }
        Action("Save product",category.isNotEmpty() && !busy) {
            val data = f.payload("name","brand","description").put("categoryId",category).put("unit",unit).put("hidden",hidden)
            if (f["photo"].isNotBlank()) data.put("photo",f["photo"])
            val variants = JSONArray()
            repeat(count) { index ->
                val variant = obj("_id" to sizes.getOrNull(index)?.id)
                for (key in listOf("name","code","colour","pack","barcode","price","cost","stock","minStock")) {
                    val value = f["$index$key"]
                    if (value.isNotBlank() || key in listOf("name","barcode","code","colour","pack")) variant.put(key,value)
                }
                variants.put(variant)
            }
            data.put("sizes",variants)
            if (product.id.isBlank()) save("menu/items",data) else save("menu/items/${product.id}",data,"PATCH")
        }
    }
}
@Composable fun Shop.Count(v: Visit) {
    val f = form()
    Page {
        f.Input("counted","Quantity on shelf","number")
        f.Input("note","Note")
        Action("Save count", f["counted"].toDoubleOrNull()?.let { it >= 0 } == true) {
            val row = obj("itemId" to v.arg.substringBefore("/"),"sizeId" to v.arg.substringAfter("/"),"counted" to f["counted"].toDouble())
            save("menu/stock/count",obj("counts" to JSONArray().put(row),"note" to f["note"]))
        }
    }
}
