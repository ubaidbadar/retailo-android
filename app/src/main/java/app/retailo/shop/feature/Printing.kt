package app.retailo.shop

import android.content.Context
import android.graphics.Paint
import android.os.*
import android.print.*
import android.print.pdf.PrintedPdfDocument
import android.text.*
import java.io.FileOutputStream

fun Context.printReceipt(rows: List<String>) {
    val manager = getSystemService(PrintManager::class.java)
    manager.print("Retailo receipt", object : PrintDocumentAdapter() {
        lateinit var attributes: PrintAttributes
        override fun onLayout(old: PrintAttributes?, new: PrintAttributes, cancel: CancellationSignal,
                              callback: LayoutResultCallback, extras: Bundle?) {
            if (cancel.isCanceled) return callback.onLayoutCancelled()
            attributes = new
            callback.onLayoutFinished(PrintDocumentInfo.Builder("Retailo.pdf")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).build(),old != new)
        }
        override fun onWrite(ranges: Array<out PageRange>, destination: ParcelFileDescriptor,
                             cancel: CancellationSignal, callback: WriteResultCallback) {
            try {
                val document = PrintedPdfDocument(this@printReceipt,attributes)
                try {
                    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f }
                    val rect = document.pageContentRect
                    val text = rows.joinToString("\n")
                    val layout = StaticLayout.Builder.obtain(text,0,text.length,paint,rect.width()).setLineSpacing(4f,1f).build()
                    var line = 0
                    var index = 0
                    while (line < layout.lineCount) {
                        if(cancel.isCanceled) return callback.onWriteCancelled()
                        val top = layout.getLineTop(line)
                        do { line++ } while (line < layout.lineCount && layout.getLineBottom(line) - top <= rect.height())
                        if (ranges.any { index in it.start..it.end }) {
                            val page = document.startPage(index)
                            page.canvas.clipRect(0,0,rect.width(),layout.getLineTop(line)-top)
                            page.canvas.translate(0f,-top.toFloat())
                            layout.draw(page.canvas)
                            document.finishPage(page)
                        }
                        index++
                    }
                    FileOutputStream(destination.fileDescriptor).use { document.writeTo(it) }
                    callback.onWriteFinished(ranges)
                } finally { document.close() }
            } catch (_: Exception) { callback.onWriteFailed("Could not print this receipt.") }
        }
    },null)
}
