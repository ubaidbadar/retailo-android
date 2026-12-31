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

    private val sent = mutableListOf<String>()
    private var menuCalls = 0
    private fun start(permissions: List<String>, failFirst: Boolean = false, dropped: Boolean = false, expired: Boolean = false, signedIn: Boolean = true) {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val fake = object : Api(Vault(app)) {
            override fun hasSession() = signedIn
            override fun watchOrders() = kotlinx.coroutines.flow.flow<Unit> { kotlinx.coroutines.awaitCancellation() }
            override suspend fun call(path: String, body: Obj?, method: String): Obj = when(path) {
                "auth/sign-in/email" -> {
                    check(body?.s("email") == "cashier@example.com")
                    check(body?.s("password") == "sample-password")
                    obj("me" to call("me"))
                }
                "me" -> obj("user" to obj("name" to "Test cashier"),"workplace" to obj(
                    "restaurant" to obj("_id" to "shop", "name" to "Paint House"),
                    "branch" to obj("_id" to "b","name" to "City branch"),
                    "permissions" to JSONArray(permissions)))
                "menu" -> {
                    menuCalls++
                    if (expired) throw Failure(401,"signed_out","Session expired")
                    if (failFirst && menuCalls == 1) throw Failure(503,"unavailable","Store unavailable")
                    obj("items" to JSONArray().put(obj("_id" to "product","name" to "Primer",
                    "unit" to "litre","sizes" to JSONArray().put(obj("_id" to "size","price" to 240,"stock" to 5)))))
                }
                "orders" -> {
                    check(body?.rows("items")?.single()?.s("qty") == "1")
                    check(body?.s("branchId") == "b")
                    sent.add(requireNotNull(body).s("clientId"))
                    if (dropped && sent.size == 1) throw java.io.IOException("Connection dropped")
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
        ui.waitUntil(10000) {
            ui.onAllNodesWithText(if(signedIn) "Paint House" else "Create an account").fetchSemanticsNodes().isNotEmpty()
        }
        ui.waitForIdle()
    }
    @Test fun cashierCanReviewAndSave() {
        start(listOf("orders:create","orders:view","menu:view"))
        ui.onNodeWithText("New bill",substring = true).performClick()
        ui.waitUntil(15000) { ui.onAllNodesWithText("Primer").fetchSemanticsNodes().isNotEmpty() }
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

    @Test fun filterAndDiscardWithoutExtraMenuRequests() {
        start(listOf("orders:create","menu:view"))
        ui.onNodeWithText("New bill",substring = true).performClick()
        ui.waitUntil(15000) { ui.onAllNodesWithText("Primer").fetchSemanticsNodes().isNotEmpty() }
        ui.onNode(hasSetTextAction()).performTextInput("Missing")
        ui.onNodeWithText("Primer").assertDoesNotExist()
        ui.onNode(hasSetTextAction()).performTextClearance()
        ui.waitUntil(15000) { ui.onAllNodesWithText("Primer").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Primer").performClick()
        ui.onNodeWithText("Review (1)",substring = true).performClick()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithText("Cancel").performClick()
        ui.onNodeWithText("Save bill",substring = true).assertExists()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithText("Confirm").performClick()
        ui.onNodeWithText("Paint House").assertExists()
        Assert.assertEquals(1,menuCalls)
    }

    @Test fun failedLoadCanRetry() {
        start(listOf("menu:view"),failFirst = true)
        ui.onNodeWithText("Products").performClick()
        ui.onNodeWithText("Store unavailable").assertExists()
        ui.onNodeWithText("Retry").performClick()
        ui.onNodeWithText("Primer").assertExists()
        Assert.assertEquals(2,menuCalls)
    }

    @Test fun expiredSessionClearsPrivateScreens() {
        start(listOf("menu:view"),expired = true)
        ui.onNodeWithText("Products").performClick()
        ui.waitUntil(10000) { ui.onAllNodesWithText("Create an account").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Paint House").assertDoesNotExist()
        ui.onNodeWithContentDescription("Back").assertDoesNotExist()
    }

    @Test fun retryAfterLostResponseReusesBillId() {
        start(listOf("orders:create","orders:view","menu:view"),dropped = true)
        ui.onNodeWithText("New bill",substring = true).performClick()
        ui.waitUntil(15000) { ui.onAllNodesWithText("Primer").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Primer").performClick()
        ui.onNodeWithText("Review (1)",substring = true).performClick()
        ui.onNodeWithText("Save bill",substring = true).performClick()
        ui.waitUntil(15000) { ui.onAllNodesWithText("Check and sync").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Check and sync").performScrollTo().performClick()
        ui.waitUntil(15000) { ui.onAllNodesWithText("Bill #19").fetchSemanticsNodes().isNotEmpty() }
        Assert.assertEquals(2,sent.size)
        Assert.assertTrue(sent.first().isNotBlank())
        Assert.assertEquals(sent.first(),sent.last())
    }

    @Test fun signInValidatesAndOpensStore() {
        start(emptyList(),signedIn = false)
        val submit = hasText("Sign in") and hasClickAction()
        ui.onNode(submit).performClick()
        ui.onNodeWithText("Enter a valid email address.").assertExists()
        ui.onAllNodes(hasSetTextAction())[0].performTextInput("cashier@example.com")
        ui.onAllNodes(hasSetTextAction())[1].performTextInput("sample-password")
        ui.onNode(submit).performScrollTo().performClick()
        ui.onNodeWithText("Paint House").assertExists()
    }
}
