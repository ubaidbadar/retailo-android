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

import org.json.JSONArray
private val catalog = listOf(
    "orders:view" to "See bills",
    "orders:create" to "Make bills and take payments",
    "orders:discount" to "Give discounts and change prices",
    "orders:return" to "Take back returned goods",
    "orders:cancel" to "Cancel today's bills",
    "menu:view" to "See products",
    "menu:quick_add" to "Quick add a product while billing",
    "menu:update" to "Add and edit products",
    "menu:stock" to "Count and correct stock",
    "menu:cost" to "See cost prices and profit",
    "purchases:view" to "See purchases and suppliers",
    "purchases:manage" to "Enter purchases and suppliers",
    "purchases:pay" to "Pay suppliers",
    "customers:view" to "See customers",
    "customers:manage" to "Add and edit customers",
    "customers:khata" to "Take khata payments",
    "customers:import" to "Import customer lists",
    "customers:delete" to "Merge and delete customers",
    "cash:view" to "See the cash book",
    "cash:manage" to "Enter expenses and cash",
    "reports:view" to "See sales numbers",
    "staff:view" to "See the team",
    "staff:invite" to "Invite people",
    "staff:manage" to "Change people's access",
    "roles:manage" to "Edit roles",
    "settings:manage" to "Edit store settings and tax",
    "devices:manage" to "Set up counters, printers and WhatsApp",
    "audit:view" to "See the activity log"
)
@Composable fun Shop.Team(v: Visit) {
    val context = LocalContext.current
    when (v.route) {
        "members" -> Page {
            if(can("staff:invite")) Action("Invite staff") { go("invite","Invite staff") }
            Load("members") { answer ->
                answer.rows().forEach { m ->
                    Panel {
                        PairRow(m.o("user").name,m.s("status"))
                        Hint(m.o("user").s("email"))
                        if(can("staff:manage") && !m.optBoolean("isOwner") && m.s("userId") != me.o("user").s("id")) {
                            val action = if(m.s("status") == "active") "suspend" else "activate"
                            Row {
                                Link("Access") { go("access",m.o("user").name,m.id) }
                                Link(action.label(),action == "suspend") {
                                    ask("${action.label()} ${m.o("user").name}?") { save("members/${m.id}/$action",Obj()) {} }
                                }
                                if(m.optBoolean("pinLocked")) Link("Unlock PIN") { save("members/${m.id}/unlock-pin",Obj()) {} }
                            }
                        }
                    }
                }
            }
            Heading("Invitations")
            Load("invitations") { answer ->
                answer.rows().forEach { i ->
                    Entry(join(i.s("email"),i.s("phone")),i.s("status"))
                    if(i.s("status") == "pending" && can("staff:invite")) Row {
                        Link("Resend") { save("invitations/${i.id}/resend",Obj()) { if (!it.optBoolean("emailed")) context.share(it.s("inviteUrl")) } }
                        Link("Revoke",true) { ask("Revoke this invitation?") { save("invitations/${i.id}/revoke",Obj()) {} } }
                    }
                }
            }
        }
        "roles" -> Load("roles") { list ->
            Page {
                Action("New role") { go("role","New role") }
                list.rows().forEach { role ->
                    Entry(role.name,"${role.s("memberCount")} members") { go("role",role.name,role.id) }
                }
            }
        }
        "role" -> Load("roles") { list ->
            val role = list.rows().find { it.id == v.arg } ?: Obj()
            val f = form()
            var selected by rememberSaveable { mutableStateOf(role.strings("permissions")) }
            Page {
                f.input("name","Role name",initial = role.name)
                catalog.forEach { (permission,label) ->
                    Toggle(label,permission in selected) { selected = selected.toggle(permission) }
                }
                if(role.s("key") != "owner") Action("Save role",!busy) {
                    val body = f.payload("name").put("permissions",JSONArray(selected))
                    if(v.arg.isBlank()) save("roles",body) else save("roles/${v.arg}",body,"PATCH")
                }
            }
        }
        "invite" -> Access(v,Obj())
        "access" -> Load("members") { list -> list.rows().find { it.id == v.arg }?.let { Access(v,it) } }
        "devices" -> Page {
            if (!terminal) Entry("Set up shared counter","Use a PIN to switch staff on this phone") { go("register","Shared counter") }
            Load("devices") { list ->
                list.rows().forEach { d ->
                    Entry(d.name,"Last active " + d.s("lastSeenAt").take(10))
                    Link("Disconnect",true) { ask("Disconnect ${d.name}?") { save("devices/${d.id}",Obj(),"DELETE") {} } }
                }
            }
        }
        "audit" -> Load("audit?limit=200") { list ->
            LazyColumn(contentPadding = PaddingValues(gutter),verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(list.rows()) { row -> Entry(row.s("action"),join(row.s("at").take(10),row.o("actor").name,row.o("target").s("label"))) }
            }
        }
    }
}
private fun Obj.strings(key: String): ArrayList<String> {
    val array = optJSONArray(key) ?: return arrayListOf()
    return ArrayList((0 until array.length()).map { array.optString(it) })
}
private fun ArrayList<String>.toggle(id: String) = ArrayList(this).apply { if(!remove(id)) add(id) }
@Composable private fun Toggle(label: String, checked: Boolean, toggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { toggle() },verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked,{ toggle() }); Text(label)
    }
}
@Composable private fun Shop.Access(v: Visit, member: Obj) = Load("roles") { roles ->
    val f = form()
    val context = LocalContext.current
    var selected by rememberSaveable { mutableStateOf(member.strings("roleIds")) }
    var all by rememberSaveable { mutableStateOf(member.s("branchScope") == "all") }
    var branches by rememberSaveable { mutableStateOf(member.strings("branchIds")) }
    Page {
        if (v.route == "invite") f.input("email","Email","email")
        Heading("Roles")
        roles.rows().forEach { role -> Toggle(role.name,role.id in selected) { selected = selected.toggle(role.id) } }
        Heading("Branches")
        Toggle("All branches",all) { all = !all }
        if (!all) work.rows("branches").forEach { b -> Toggle(b.name,b.id in branches) { branches = branches.toggle(b.id) } }
        Action(if(v.route == "invite") "Send invitation" else "Save access",selected.isNotEmpty() && (all || branches.isNotEmpty())) {
            val body = obj("roleIds" to JSONArray(selected),"branchScope" to if(all) "all" else "list","branchIds" to JSONArray(branches))
            if(v.route == "invite") save("invitations",body.put("channel","email").put("email",f["email"].trim())) {
                pop()
                if(!it.optBoolean("emailed")) context.share(it.s("inviteUrl"))
            } else save("members/${v.arg}",body,"PATCH")
        }
    }
}
