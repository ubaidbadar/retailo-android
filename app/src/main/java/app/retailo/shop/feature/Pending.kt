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

import java.io.IOException
import org.json.JSONArray

private fun Shop.pendingKey() = "bills/$scopeKey"

private suspend fun Shop.pending(): List<Obj> {
    val key = pendingKey()
    return withContext(Dispatchers.IO) { Obj(api.vault.read(key) ?: "{}").rows() }
}
private suspend fun Shop.storePending(list: List<Obj>) {
    val key = pendingKey()
    withContext(Dispatchers.IO) {
        api.vault.write(key,if(list.isEmpty()) null else obj("rows" to JSONArray(list)).toString())
    }
}

// Keep the exact request and identifier after an ambiguous network failure.
// Never replay automatically under the next cashier or after switching branches.
fun Shop.placeBill(body: Obj, total: Long, done: (Obj) -> Unit) = runTask {
    val id = body.s("clientId")
    val previous = pending().filterNot { it.s("id") == id }
    val entry = obj("id" to id,"total" to total,"body" to body)
    storePending(previous + entry)
    val saved = try {
        api.call("orders",body)
    } catch (e: Failure) {
        if (e.status in 400..499) storePending(previous)
        throw e
    } catch (_: IOException) {
        pop()
        go("pending","Pending bills")
        return@runTask
    }
    storePending(previous)
    refresh++
    if (terminal && me.o("device").o("settings").optBoolean("lockAfterOrder")) {
        locked()
        api.call("pos/lock",Obj())
    } else done(saved)
}

@Composable fun Shop.Pending(link: Boolean = false) {
    var records by remember(scopeKey) { mutableStateOf<List<Obj>?>(null) }
    LaunchedEffect(scopeKey,refresh) { records = pending() }
    if (link) {
        if(!records.isNullOrEmpty()) Entry("Pending bills","Check and sync",records?.size.toString()) { go("pending","Pending bills") }
        return
    }
    Page {
        Hint("These bills have no confirmation. Retry uses the same bill ID. Stock and balances are final only after server confirmation.")
        if(records?.isEmpty() == true) Heading("All caught up")
        records.orEmpty().forEach { entry ->
            val body = entry.o("body")
            Panel {
                PairRow(body.s("placedAt").take(16).replace("T"," ") + " UTC",entry.rs("total"))
                Hint(join("${body.rows("items").size} lines",body.s("paymentMethod"),body.s("paymentStatus")))
                Action("Check and sync",!busy) {
                    runTask {
                        val session = api.call("me")
                        val active = session.o("workplace")
                        require(session.o("user").s("id") == me.o("user").s("id") &&
                            active.o("branch").id == branch.id && active.o("restaurant").id == store.id) {
                            "Reopen your store before syncing."
                        }
                        val sale = api.call("orders",body)
                        storePending(pending().filterNot { it.s("id") == entry.s("id") })
                        refresh++
                        if(can("orders:view")) go("bill","Bill",sale.id)
                    }
                }
                Link("Remove local copy",true) {
                    ask("Remove this unconfirmed copy? This cannot cancel a bill already received by the store.") {
                        runTask {
                            storePending(pending().filterNot { it.s("id") == entry.s("id") })
                            refresh++
                        }
                    }
                }
            }
        }
    }
}
