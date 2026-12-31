package app.retailo.shop

import android.app.Application
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import app.retailo.shop.data.*
import org.json.JSONArray
import org.junit.*

class CounterTest {
    @get:Rule val ui = createComposeRule()

    private fun start(permissions: List<String>) {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val fake = object : Api(Vault(app)) {
            override fun watchOrders() = kotlinx.coroutines.flow.emptyFlow<Unit>()
            override suspend fun call(path: String, body: Obj?, method: String): Obj = when(path) {
                "me" -> obj("user" to obj("name" to "Test cashier"),"workplace" to obj(
                    "restaurant" to obj("_id" to "shop", "name" to "Paint House"),
                    "branch" to obj("_id" to "b","name" to "City branch"),
                    "permissions" to JSONArray(permissions)))
                "menu" -> obj("items" to JSONArray().put(obj("_id" to "product","name" to "Primer",
                    "unit" to "litre","sizes" to JSONArray().put(obj("_id" to "size","price" to 240,"stock" to 5)))))
                "orders" -> {
                    check(body?.rows("items")?.single()?.s("qty") == "1")
                    check(body?.s("branchId") == "b")
                    obj("_id" to "sale")
                }
                "orders/sale" -> obj("_id" to "sale","dailyToken" to 19,"total" to 240)
                else -> Obj()
            }
        }
        lateinit var model: Shop
        ui.runOnUiThread {
            model = Shop(app,fake)
        }
        ui.setContent { Retailo(model) }
        ui.waitForIdle()
    }
    @Test fun cashierCanReviewAndSave() {
        start(listOf("orders:create","orders:view","menu:view"))
        ui.onNodeWithText("New bill",substring = true).performClick()
        ui.onNodeWithText("Primer").performClick()
        ui.onNodeWithText("Review (1)",substring = true).performClick()
        ui.onNodeWithText("Save bill",substring = true).performClick()
        ui.waitUntil(10000) { ui.onAllNodesWithText("Bill #19").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Bill #19").assertExists()
    }
    @Test fun restrictedStaffCannotSell() {
        start(emptyList())
        ui.onNodeWithText("Paint House").assertExists()
        ui.onNodeWithText("New bill",substring = true).assertDoesNotExist()
        ui.onNodeWithText("More").performClick()
        ui.onNodeWithText("Store settings").assertDoesNotExist()
        ui.onNodeWithText("Sign out").performScrollTo().performClick()
        ui.onNodeWithText("Cancel").performClick()
        ui.onNodeWithText("My account").assertExists()
    }
}
