package app.retailo.shop

import android.app.Application
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.retailo.shop.data.*
import kotlinx.coroutines.*

data class Visit(val route: String, val title: String, val arg: String = "", val serial: Long = System.nanoTime())

class Shop @JvmOverloads constructor(app: Application, val api: Api = Api(Vault(app))) : AndroidViewModel(app) {
    var me by mutableStateOf(Obj())
        private set
    val work get() = me.o("workplace")
    val store get() = work.o("restaurant")
    val branch get() = work.o("branch")
    val settings get() = work.o("settings")
    val scopeKey get() = listOf(BuildConfig.API, me.o("user").s("id"), store.id, branch.id).joinToString("/")
    fun can(permission: String): Boolean {
        val values = work.optJSONArray("permissions") ?: return false
        return (0 until values.length()).any { values.optString(it) == permission }
    }

    var stack by mutableStateOf(listOf(Visit("start", "Retailo")))
        private set
    val page get() = stack.last()
    var busy by mutableStateOf(false)
    var error by mutableStateOf("")
    var refresh by mutableIntStateOf(0)
    var confirm by mutableStateOf<Pair<String, () -> Unit>?>(null)
    var backwards = false
    fun go(route: String, title: String, arg: String = "", root: Boolean = false) {
        backwards = false
        error = ""
        val next = Visit(route, title, arg)
        stack = if (root) listOf(next) else stack + next
    }
    fun pop() {
        if (stack.size > 1) {
            error = ""
            backwards = true
            stack = stack.dropLast(1)
        }
    }
    var checkoutBack: (() -> Unit)? = null
    fun back() {
        if (busy) return
        if(page.route in listOf("sale","buy")) checkoutBack?.let { it(); return }
        if (page.route in listOf("sale", "buy", "productEdit"))
            ask("Discard unsaved changes?") { pop() }
        else pop()
    }
    fun ask(text: String, action: () -> Unit) { confirm = text to action }
    fun enter(data: Obj) {
        touched = android.os.SystemClock.elapsedRealtime()
        me = data.optJSONObject("me") ?: data
        if (store.id.isEmpty()) go("stores", "Your stores", root = true)
        else go("home", store.name, root = true)
    }
    val terminal get() = me.s("mode") == "pos"
    var touched by mutableLongStateOf(android.os.SystemClock.elapsedRealtime())
    fun locked() {
        me = Obj()
        confirm = null
        go("locked","Unlock counter",root = true)
    }
    fun lockCounter() = runTask {
        locked()
        api.call("pos/lock",Obj())
    }
    fun update(path: String, data: Obj) = runTask {
        api.call(path,data,"PATCH")
        enter(api.call("me"))
    }
    fun fail(e: Exception): String {
        if (e is CancellationException) throw e
        if (e is Failure && e.code == "pos_locked") {
            locked()
            return ""
        }
        if (e is Failure && e.code == "context_lost") {
            me = Obj()
            go("start","Retailo",root = true)
        }
        if (e is Failure && e.status == 401 && (me.has("user") || page.route == "start" || e.code == "signed_out")) {
            me = Obj()
            confirm = null
            go("login", "Sign in", root = true)
            return ""
        }
        return when(e) {
            is Failure, is IllegalArgumentException -> e.message ?: "Check the details."
            else -> "Could not reach the store. Check your connection. If saving, check the record before retrying."
        }
    }
    fun runTask(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = ""
        viewModelScope.launch {
            try { block() } catch (e: Exception) { error = fail(e) }
            finally { busy = false }
        }
    }
    fun save(path: String, data: Obj, method: String = "POST", done: (Obj) -> Unit = { pop() }) = runTask {
        val answer = api.call(path, data, method)
        refresh++
        done(answer)
    }
    fun signOut() = ask("Sign out of Retailo?") {
        runTask {
            withContext(Dispatchers.IO) {
                try { api.call("auth/sign-out", Obj()) } catch (_: Exception) { /* Local sign-out remains available offline. */ }
                api.vault.clearDrafts(me.o("user").s("id"))
                api.clear()
            }
            me = Obj()
            go("login", "Sign in", root = true)
        }
    }
    fun restore() = runTask {
        if (!withContext(Dispatchers.IO) { api.hasSession() }) {
            go("login","Sign in",root = true)
            return@runTask
        }
        val result = api.call("me")
        if (result.s("mode") == "pos") {
            locked()
            api.call("pos/lock",Obj())
        } else enter(result)
    }
    init { restore() }
}
