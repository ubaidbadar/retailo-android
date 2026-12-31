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

@Composable fun Shop.Counter(v: Visit) {
    val f = form()
    if(v.route == "register") {
        var lock by rememberSaveable { mutableStateOf(true) }
        Page {
            Hint("This phone will sign out and become a shared counter. Set a PIN in My account before continuing.")
            f.input("name","Counter name")
            f.input("idleLockSeconds","Lock after seconds","number","90")
            Choices(listOf("Lock after sale","Stay open"),if(lock) "Lock after sale" else "Stay open") { lock = it == "Lock after sale" }
            Action("Register this phone",work.optBoolean("hasPin") && f["name"].isNotBlank()) {
                ask("Switch this phone to a shared counter?") {
                    runTask {
                        api.call("devices",f.payload("name","idleLockSeconds").put("branchId",branch.id).put("lockAfterOrder",lock))
                        try { api.call("auth/sign-out",Obj()) } finally {
                            withContext(Dispatchers.IO) { api.keepDeviceOnly() }
                            locked()
                        }
                    }
                }
            }
        }
    } else {
        var person by remember { mutableStateOf("") }
        var pin by remember { mutableStateOf("") }
        Page {
            Load("pos/people") { list ->
                list.rows().forEach { p ->
                    val id = p.s("membershipId")
                    val ready = p.optBoolean("hasPin") && !p.optBoolean("locked")
                    Entry(p.name,if(ready) "" else "PIN unavailable", if(person == id) "Selected" else "") {
                        if (ready) { person = id; pin = "" }
                    }
                }
            }
            Field("PIN",pin,"password") { pin = it }
            Action("Unlock",person.isNotBlank() && !busy) {
                val code = pin
                pin = ""
                save("pos/unlock",obj("membershipId" to person,"pin" to code),done = ::enter)
            }
        }
    }
}
