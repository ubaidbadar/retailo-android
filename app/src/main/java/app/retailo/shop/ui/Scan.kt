package app.retailo.shop

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

@Composable fun ProductSearch(value: String, scan: ((String) -> Unit)? = null, change: (String) -> Unit) {
    val context = LocalContext.current
    var unavailable by remember { mutableStateOf(false) }
    val latest by rememberUpdatedState(scan ?: change)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Field("Product or barcode",value,kind = "search",modifier = Modifier.weight(1f),submit = scan?.let { action -> { action(value) } },change = change)
        Spacer(Modifier.width(8.dp))
        androidx.compose.material3.FilledTonalIconButton(onClick = {
            unavailable = false
            GmsBarcodeScanning.getClient(context).startScan()
                .addOnSuccessListener { result -> result.rawValue?.let(latest) }
                .addOnFailureListener { unavailable = true }
        },modifier = Modifier.size(52.dp),shape = control,
            colors = androidx.compose.material3.IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = colors.primaryContainer,contentColor = colors.primary)) {
            Glyph(Mark.Scan,description = "Scan barcode")
        }
    }
    if (unavailable) Hint("Scanner unavailable. Enter the barcode or use a connected scanner.")
}
