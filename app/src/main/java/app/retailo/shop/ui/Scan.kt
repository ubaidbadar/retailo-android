package app.retailo.shop

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

@Composable fun ProductSearch(value: String, change: (String) -> Unit) {
    val context = LocalContext.current
    var unavailable by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Field("Product or barcode",value,modifier = Modifier.weight(1f),change = change)
        Spacer(Modifier.width(4.dp))
        Link("Scan") {
            unavailable = false
            GmsBarcodeScanning.getClient(context).startScan()
                .addOnSuccessListener { result -> result.rawValue?.let(change) }
                .addOnFailureListener { unavailable = true }
        }
    }
    if (unavailable) Hint("Scanner unavailable. Enter the barcode or use a connected scanner.")
}
