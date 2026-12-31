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

@Composable fun Shop.Inbox(v: Visit) {
    val root = "whatsapp/conversations"
    if (v.route == "inbox") Load(root) { list ->
        LazyColumn(contentPadding = PaddingValues(gutter),verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if(list.rows().isEmpty()) item { Hint("No WhatsApp conversations. Connect a number in Retailo Web.") }
            items(list.rows()) { thread ->
                val title = thread.s("customerName").ifBlank { thread.s("phone") }
                Entry(title,thread.o("last").s("text").take(90),if(thread.optBoolean("unread")) "New" else "") {
                    go("thread",title,thread.s("phone")+"/"+thread.s("phoneNumberId"))
                }
            }
        }
    } else {
        val path = "$root/${v.arg.substringBefore("/").url()}"
        val number = v.arg.substringAfter("/")
        var message by rememberSaveable { mutableStateOf("") }
        Column(Modifier.fillMaxSize().padding(gutter)) {
            Box(Modifier.weight(1f)) {
                Load("$path?phoneNumberId=${number.url()}") { data ->
                    val messages = data.rows("messages")
                    val last = messages.lastOrNull { it.s("direction") == "inbound" }?.s("metaMessageId")
                    LaunchedEffect(last) {
                        if(!last.isNullOrBlank()) runCatching { api.call("$path/read",obj("phoneNumberId" to number,"messageId" to last)) }
                    }
                    LazyColumn(reverseLayout = true,verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(messages.reversed()) { msg ->
                            Panel(msg.s("direction") == "outbound") {
                                Text(msg.s("text").ifBlank { msg.s("messageType") })
                                Hint(msg.s("receivedAt").take(16))
                            }
                        }
                    }
                }
            }
            if(can("orders:create")) {
                Field("Reply",message) { message = it }
                Action("Send",message.isNotBlank() && !busy) {
                    save("$path/reply",obj("phoneNumberId" to number,"text" to message)) { message = "" }
                }
            }
        }
    }
}
