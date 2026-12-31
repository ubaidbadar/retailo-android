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

@Composable fun Shop.Settings() = Load("settings") { data ->
    val f = form()
    val appearance = data.o("appearance")
    var theme by rememberSaveable { mutableStateOf(appearance.s("theme").ifBlank { "indigo" }) }
    var mode by rememberSaveable { mutableStateOf(appearance.s("mode").ifBlank { "system" }) }
    var custom by rememberSaveable { mutableStateOf(data.o("orderActions").optBoolean("customPrices",true)) }
    Page {
        Panel {
            Photo(f,"logo",store.s("logo"))
            f.input("restaurantName","Store name",initial = store.name)
            if(branch.id.isNotBlank()) Entry("Branch details",branch.name) { go("branch","Branch details") }
        }
        Panel {
            Heading("Appearance")
            Choices(listOf("light","dark","system"),mode) { mode = it }
            Choices(listOf("indigo","saffron","emerald","ocean","bordeaux","onyx"),theme) { theme = it }
            Heading("Custom sale prices")
            Choices(listOf("Allow","Disable"),if(custom) "Allow" else "Disable") { custom = it == "Allow" }
        }
        Panel {
            Heading("Tax by payment method")
            methods.forEach { f.input(it,it.label()+" (%)","number",data.o("taxByPaymentMethod").s(it).ifBlank { "0" }) }
        }
        Panel {
            Heading("Receipt")
            listOf("ntn","strn","footer").forEach { f.input(it,if(it == "footer") "Closing line" else it.uppercase(), initial = data.o("receipt").s(it)) }
        }
        Panel {
            Heading("WhatsApp messages")
            listOf("khata","winback").forEach { f.input(it,it.label(),initial = data.o("whatsappTemplates").s(it)) }
        }
        Action("Save settings",!busy) {
            val body = f.payload("restaurantName").put("taxByPaymentMethod",f.payload(*methods.toTypedArray()))
                .put("appearance",obj("mode" to mode,"theme" to theme))
                .put("orderActions",obj("customPrices" to custom)).put("receipt",f.payload("ntn","strn","footer"))
                .put("whatsappTemplates",f.payload("khata","winback"))
            if (f["logo"].isNotBlank()) body.put("logo",f["logo"])
            update("settings",body)
        }
    }
}
@Composable fun Shop.Branch() = Load("branches/${branch.id}") { data ->
    val f = form()
    Page {
        listOf("name","address","city","area","phone").forEach { f.input(it,it.label(),initial = data.s(it)) }
        Action("Save branch",!busy) {
            update("branches/${branch.id}",f.payload("name","address","city","area","phone"))
        }
    }
}
@Composable fun Shop.Account() {
    val f = form()
    var pin by remember { mutableStateOf("") }
    var old by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    Page {
        Panel {
            Hint(me.o("user").s("email"))
            f.input("name","Your name",initial = me.o("user").name)
            Link("Save name") { update("me/profile",f.payload("name")) }
        }
        Panel {
            Field("Counter PIN",pin,"password") { pin = it }
            Link("Set PIN") { save("me/pin",obj("pin" to pin)) }
        }
        Panel {
            Field("Current password",old,"password") { old = it }
            Field("New password",new,"password") { new = it }
            Link("Change password") {
                save("auth/change-password",obj("currentPassword" to old,"newPassword" to new,"revokeOtherSessions" to true))
            }
        }
        Heading("Signed-in devices")
        Load("me/sessions") { answer ->
            answer.rows().forEach { session ->
                Entry(session.s("device"),session.s("updatedAt").take(10),if(session.optBoolean("current")) "This device" else "")
            }
            Link("Sign out other devices",true) {
                ask("End all other sessions?") { save("me/sessions/revoke-others",Obj()) {} }
            }
        }
    }
}
