package app.retailo.shop

import app.retailo.shop.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

// Drafts are local to a cashier, store and branch. An unconfirmed sale belongs to Pending instead.
internal fun Shop.draftKey() = "draft/$scopeKey"

internal data class SaleDraft(
    val id: String,
    val items: List<Line>,
    val customer: String,
    val payment: String,
    val credit: Boolean,
    val delivery: Boolean,
    val fields: Map<String,String>
) {
    fun encode() = obj("id" to id,"customer" to customer,"method" to payment,"credit" to credit,
        "delivery" to delivery,"fields" to Obj(fields),"items" to JSONArray(items.map {
            obj("product" to it.product,"size" to it.size,"title" to it.title,"unit" to it.unit,
                "price" to it.price,"quantity" to it.quantity)
        })).toString()

    companion object {
        fun decode(value: String): SaleDraft {
            val data = Obj(value)
            val fields = data.o("fields")
            return SaleDraft(data.getString("id"),data.rows("items").map {
                Line(it.s("product"),it.s("size"),it.s("title"),it.s("unit"),it.s("price"),it.s("quantity"))
            },data.s("customer"),data.s("method"),data.optBoolean("credit"),data.optBoolean("delivery"),
                fields.keys().asSequence().associateWith { fields.s(it) })
        }
    }
}

internal suspend fun Shop.readDraft(): SaleDraft? {
    val key = draftKey()
    return withContext(Dispatchers.IO) { api.vault.read(key)?.let { SaleDraft.decode(it) } }
}

internal suspend fun Shop.saveDraft(draft: SaleDraft?) {
    val key = draftKey()
    withContext(Dispatchers.IO) { api.vault.write(key,draft?.encode()) }
}
