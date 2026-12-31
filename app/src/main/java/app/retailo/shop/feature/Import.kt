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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import app.retailo.shop.data.*
import kotlinx.coroutines.*

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import org.json.JSONArray

@Composable fun Shop.Import(products: Boolean) {
    val context = LocalContext.current
    var rows by remember { mutableStateOf<List<Map<String,String>>>(emptyList()) }
    var result by remember { mutableStateOf<Obj?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runTask {
            rows = withContext(Dispatchers.IO) {
                val text = requireNotNull(context.contentResolver.openInputStream(uri)).bufferedReader().use { input ->
                    val buffer = CharArray(8192)
                    val text = StringBuilder()
                    while(true) {
                        val count = input.read(buffer)
                        if(count < 0) break
                        text.append(buffer,0,count)
                        require(text.length <= 2_000_000) { "Choose a smaller file." }
                    }
                    text.toString()
                }
                val parsed = readCsv(text)
                val required = if(products) listOf("name","category","price") else listOf("name","phone")
                require(parsed.first().keys.containsAll(required)) { "Expected ${required.joinToString()}." }
                require(!products || parsed.size <= 1000) { "Import up to 1,000 products." }
                parsed
            }
            result = null
        }
    }
    Page {
        Heading("CSV columns")
        Hint(if(products) "name, category, price, size, unit, stock, barcode, brand, cost" else "name, phone, area, openingKhata")
        Hint(if(products) "The first three columns are required. Use one variant per product. Existing products stay unchanged." else "Name and phone are required. Existing customers stay unchanged.")
        Action("Choose CSV",!busy) { picker.launch(arrayOf("text/*","application/csv","application/vnd.ms-excel")) }
        if (rows.isNotEmpty()) {
            Heading("Preview · ${rows.size} rows")
            rows.take(8).forEach { Entry(it["name"].orEmpty(),it[if(products) "price" else "phone"].orEmpty()) }
            Action("Import ${rows.size} records",!busy) {
                val records = JSONArray()
                rows.forEach { r ->
                    val item = obj("name" to r["name"])
                    if (products) {
                        val size = obj("name" to r["size"],"price" to r["price"],"barcode" to r["barcode"],
                            "stock" to r["stock"]?.ifBlank { null },"cost" to r["cost"]?.ifBlank { null })
                        item.put("category",r["category"]).put("brand",r["brand"]).put("unit",r["unit"].orEmpty().ifBlank { "pc" })
                            .put("sizes",JSONArray().put(size))
                    } else item.put("phone",r["phone"]).put("area",r["area"]).put("openingKhata",r["openingkhata"])
                    records.put(item)
                }
                save(if(products) "menu/bulk" else "customers/import",obj((if(products) "items" else "customers") to records,"onExisting" to "skip")) {
                    result = it
                    rows = emptyList()
                }
            }
        }
        result?.let { data ->
            Heading("Added ${data.optInt("added")} · Skipped ${data.rows("skipped").size} · Unchanged ${data.optInt("unchanged")}")
            data.rows("skipped").take(50).forEach { Entry(it.name.ifBlank { "Row ${it.s("row")}" },it.s("reason")) }
        }
    }
}
