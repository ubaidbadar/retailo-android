package app.retailo.shop

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import java.io.ByteArrayOutputStream
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import app.retailo.shop.data.*
import org.json.JSONArray
import org.junit.*

class CounterTest {
    @get:Rule val ui = createComposeRule()

    private val cashier = java.util.UUID.randomUUID().toString()
    private val sent = mutableListOf<String>()
    private var menuCalls = 0
    private var customerCalls = 0
    private var historyRequest = ""
    private fun start(permissions: List<String>, failFirst: Boolean = false, dropped: Boolean = false, expired: Boolean = false, signedIn: Boolean = true) {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val fake = object : Api(Vault(app)) {
            override fun hasSession() = signedIn
            override fun watchOrders() = kotlinx.coroutines.flow.flow<Unit> { kotlinx.coroutines.awaitCancellation() }
            override suspend fun call(path: String, body: Obj?, method: String): Obj = when(path.substringBefore("?")) {
                "dashboard" -> obj("stats" to obj("sales" to 42850,"orderCount" to 34,"cash" to 25000,"digital" to 12850,
                    "onKhata" to 5000,"khataCustomers" to 8,"khataTotal" to 14600,"lowStock" to 4,
                    "stockValue" to 178000,"supplierTotal" to 46200,"newCustomers" to 6,"cancelledCount" to 2,
                    "profit" to obj("gross" to 12200,"expenses" to 1450,"net" to 10750)),
                    "top" to JSONArray().put(obj("name" to "Primer","qty" to 15,"sales" to 3600)))
                "auth/sign-in/email" -> {
                    check(body?.s("email") == "cashier@example.com")
                    check(body?.s("password") == "sample-password")
                    obj("me" to call("me"))
                }
                "me" -> obj("user" to obj("name" to "Test cashier","id" to cashier),"workplace" to obj(
                    "restaurant" to obj("_id" to "shop", "name" to "Paint House"),
                    "branch" to obj("_id" to "b","name" to "City branch"),
                    "permissions" to JSONArray(permissions)))
                "menu" -> {
                    menuCalls++
                    if (expired) throw Failure(401,"signed_out","Session expired")
                    if (failFirst && menuCalls == 1) throw Failure(503,"unavailable","Store unavailable")
                    obj("items" to JSONArray().put(obj("_id" to "product","name" to "Primer",
                    "brand" to "Master","unit" to "litre","sizes" to JSONArray().put(obj("_id" to "size","price" to 240,"stock" to 5))))
                        .put(obj("_id" to "p2","name" to "Silk Emulsion","brand" to "Royal","unit" to "gallon",
                            "sizes" to JSONArray().put(obj("_id" to "s2","price" to 3290,"stock" to 18))))
                        .put(obj("_id" to "p3","name" to "Wall Putty","unit" to "kg",
                            "sizes" to JSONArray().put(obj("_id" to "s3","name" to "Small","price" to 320,"stock" to 0))
                                .put(obj("_id" to "s4","name" to "Large","barcode" to "51234567","price" to 540,"stock" to 12)))))
                }
                "customers" -> {
                    customerCalls++
                    obj("rows" to JSONArray()
                        .put(obj("_id" to "1","name" to "Ali","phone" to "03001234567","khataBalance" to 250))
                        .put(obj("_id" to "2","name" to "Noor","phone" to "03005557777","khataBalance" to 500))
                        .put(obj("_id" to "3","name" to "Ayan","khataBalance" to 0)))
                }
                "orders/history" -> {
                    historyRequest = path
                    obj("summary" to obj("count" to 2,"sales" to 240,"byPayment" to obj("paid" to 1,"khata" to 1)),
                        "orders" to if("payment=khata" in path) JSONArray() else JSONArray().put(call("orders/sale")))
                }
                "orders" -> {
                    check(body?.rows("items")?.single()?.s("qty") == "1")
                    check(body?.s("branchId") == "b")
                    sent.add(requireNotNull(body).s("clientId"))
                    if (dropped && sent.size == 1) throw java.io.IOException("Connection dropped")
                    obj("_id" to "sale")
                }
                "orders/sale" -> obj("_id" to "sale","dailyToken" to 19,"total" to 240,
                    "items" to JSONArray().put(obj("name" to "Primer","qty" to 1,"unit" to "litre","price" to 240)),
                    "paymentStatus" to "paid","paymentMethod" to "cash","paid" to 240,"dayKey" to "2026-12-31")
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
        ui.onNodeWithContentDescription("New bill").performClick()
        ui.waitUntil(15000) { ui.onAllNodesWithText("Primer").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Primer").performClick()
        ui.onNodeWithTag("lineQuantity").performTextReplacement("1")
        ui.onNodeWithText("Add to bill").performClick()
        ui.onNodeWithText("View bill").performClick()
        ui.onNodeWithText("Save bill",substring = true).performClick()
        ui.waitUntil(10000) { ui.onAllNodesWithText("Bill #19").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Bill #19").assertExists()
        preview("receipt")
    }
    @Test fun restrictedStaffCannotSell() {
        start(emptyList())
        ui.onNodeWithText("Paint House").assertExists()
        ui.onNodeWithContentDescription("New bill").assertDoesNotExist()
        ui.onNodeWithContentDescription("Products").assertDoesNotExist()
        ui.onNodeWithContentDescription("Bills").assertDoesNotExist()
        ui.onNodeWithContentDescription("More").performClick()
        ui.onNodeWithText("Store settings").assertDoesNotExist()
        ui.onNodeWithText("Sign out").performScrollTo().performClick()
        ui.onNodeWithText("Cancel").performClick()
        ui.onNodeWithText("My account").assertExists()
    }

    @Test fun filterAndDiscardWithoutExtraMenuRequests() {
        start(listOf("orders:create","menu:view"))
        ui.onNodeWithContentDescription("New bill").performClick()
        ui.waitUntil(15000) { ui.onAllNodesWithText("Primer").fetchSemanticsNodes().isNotEmpty() }
        ui.onNode(hasSetTextAction()).performTextInput("Missing")
        ui.onNodeWithText("Primer").assertDoesNotExist()
        ui.onNode(hasSetTextAction()).performTextClearance()
        ui.waitUntil(15000) { ui.onAllNodesWithText("Primer").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Primer").performClick()
        ui.onNodeWithTag("lineQuantity").performTextReplacement("1")
        ui.onNodeWithText("Add to bill").performClick()
        ui.onNodeWithText("View bill").performClick()
        ui.onNodeWithText("Add products").performClick()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithText("Cancel").performClick()
        ui.onNodeWithText("View bill").assertExists()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithText("Discard").performClick()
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
        ui.onNodeWithContentDescription("New bill").performClick()
        ui.waitUntil(15000) { ui.onAllNodesWithText("Primer").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Primer").performClick()
        ui.onNodeWithTag("lineQuantity").performTextReplacement("1")
        ui.onNodeWithText("Add to bill").performClick()
        ui.onNodeWithText("View bill").performClick()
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
        preview("login")
        val submit = hasText("Sign in") and hasClickAction()
        ui.onNode(submit).performClick()
        ui.onNodeWithText("Enter a valid email address.").assertExists()
        ui.onAllNodes(hasSetTextAction())[0].performTextInput("cashier@example.com")
        ui.onAllNodes(hasSetTextAction())[1].performTextInput("sample-password")
        ui.onNode(submit).performScrollTo().performClick()
        ui.onNodeWithText("Paint House").assertExists()
    }

    // Only this test's synthetic store is captured. Never capture credentials or production data.
    private fun preview(name: String) {
        ui.waitForIdle()
        val bitmap = if(name == "cart" || name == "calendar") {
            // Compose root capture omits dialogs in separate Android windows.
            val test = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
            test.waitForIdleSync()
            requireNotNull(test.uiAutomation.takeScreenshot())
        } else ui.onRoot().captureToImage().asAndroidBitmap()
        val mini = Bitmap.createScaledBitmap(bitmap,360,bitmap.height * 360 / bitmap.width,true)
        val bytes = ByteArrayOutputStream()
        mini.compress(Bitmap.CompressFormat.JPEG,82,bytes)
        android.util.Base64.encodeToString(bytes.toByteArray(),android.util.Base64.NO_WRAP).chunked(3000)
            .forEachIndexed { index, data -> android.util.Log.i("RetailoPreview","$name:$index:$data") }
    }

    @Test fun previewStoreScreens() {
        start(listOf("orders:create","orders:view","menu:view","customers:view","reports:view",
            "cash:view","purchases:view","settings:manage","staff:view"))
        ui.onNodeWithContentDescription("Home").assertIsSelected()
        preview("home")
        ui.onNodeWithContentDescription("Products").performClick()
        ui.onNodeWithContentDescription("Products").assertIsSelected()
        ui.onNodeWithText("Primer").assertExists()
        preview("stock")
        ui.onNodeWithContentDescription("Bills").performClick()
        ui.waitUntil(15000) { ui.onAllNodesWithText("#19",substring = true).fetchSemanticsNodes().isNotEmpty() }
        preview("history")
        ui.onNodeWithContentDescription("More").performClick()
        preview("more")
        ui.onNodeWithContentDescription("Home").performClick()
        ui.onNodeWithContentDescription("New bill").performClick()
        ui.waitUntil(15000) { ui.onAllNodesWithText("Primer").fetchSemanticsNodes().isNotEmpty() }
        preview("products")
        ui.onNodeWithText("Primer").performClick()
        ui.onNodeWithTag("lineQuantity").performTextReplacement("1")
        ui.onNodeWithText("Add to bill").performClick()
        ui.onNodeWithText("View bill").performClick()
        ui.onNodeWithText("Add products").assertIsDisplayed()
        preview("cart")
    }

    @Test fun editBasketAndReturnFromPicker() {
        start(listOf("orders:create","menu:view"))
        ui.onNodeWithContentDescription("New bill").performClick()
        ui.waitUntil(15000) { ui.onAllNodesWithText("Primer").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Primer").performClick()
        ui.onNodeWithTag("lineQuantity").performTextReplacement("1")
        ui.onNodeWithText("Add to bill").performClick()
        ui.onNodeWithText("View bill").performClick()
        ui.onNodeWithContentDescription("Increase quantity").performClick()
        ui.onNode(hasText("Save bill",substring = true) and hasText("480",substring = true)).assertExists()
        ui.onNodeWithContentDescription("Decrease quantity").performClick()
        ui.onNodeWithText("Edit").performClick()
        ui.onNodeWithTag("lineQuantity").performTextReplacement("1.5")
        ui.onNodeWithText("Update item").performClick()
        ui.onNodeWithText("Add products").performClick()
        ui.onNodeWithText("View bill").performClick()
        ui.onNode(hasText("Save bill",substring = true) and hasText("360",substring = true)).assertExists()
        Assert.assertEquals(1,menuCalls)
    }

    @Test fun groupedSizesKeepSearchAndFractionalQuantity() {
        start(listOf("orders:create","menu:view"))
        ui.onNodeWithContentDescription("New bill").performClick()
        ui.waitUntil(15000) { ui.onAllNodesWithText("Wall Putty").fetchSemanticsNodes().isNotEmpty() }
        ui.onNode(hasSetTextAction()).performTextInput("Putty")
        ui.onNodeWithText("Wall Putty").assertExists()
        ui.onNodeWithText("Large").performClick()
        ui.onNodeWithTag("lineQuantity").performTextReplacement("1.5")
        ui.onNodeWithText("Add to bill").performClick()
        ui.onNodeWithText("View bill").performClick()
        ui.onNode(hasText("Save bill",substring = true) and hasText("810",substring = true)).assertExists()
        ui.onNodeWithText("Add products").performClick()
        ui.onNodeWithText("Putty").assertExists()
        ui.onNodeWithText("Primer").assertDoesNotExist()
        Assert.assertEquals(1,menuCalls)
    }

    @Test fun parkedBillRestoresAfterLeavingCounter() {
        start(listOf("orders:create","menu:view"))
        ui.onNodeWithContentDescription("New bill").performClick()
        ui.waitUntil(15000) { ui.onAllNodesWithText("Primer").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Primer").performClick()
        ui.onNodeWithTag("lineQuantity").performTextReplacement("2")
        ui.onNodeWithText("Add to bill").performClick()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithText("Keep draft").performClick()
        ui.waitUntil(15000) { ui.onAllNodesWithContentDescription("New bill").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithContentDescription("New bill").performClick()
        ui.waitUntil(15000) { ui.onAllNodesWithText("Resume bill").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Resume bill").performClick()
        ui.onNode(hasText("Save bill",substring = true) and hasText("480",substring = true)).assertExists()
        Assert.assertTrue(sent.isEmpty())
    }

    @Test fun dateAndPaymentFilters() {
        start(listOf("orders:view","reports:view"))
        ui.onNodeWithContentDescription("Bills").performClick()
        ui.onNodeWithContentDescription("Pick dates").performClick()
        ui.onNodeWithText("Yesterday").assertIsDisplayed()
        preview("calendar")
        ui.onNodeWithText("Yesterday").performClick()
        ui.onNodeWithText("Khata").performClick()
        ui.onNodeWithText("No bills found").assertExists()
        val date = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Karachi")).minusDays(1)
        Assert.assertTrue(historyRequest.contains("from=$date&to=$date"))
        Assert.assertTrue(historyRequest.contains("payment=khata"))
        ui.onNodeWithText("All").performClick()
        ui.onNodeWithText("#19",substring = true).assertExists()
    }

    @Test fun exactBarcodeAddsOnceAndClearsSearch() {
        start(listOf("orders:create","menu:view"))
        ui.onNodeWithContentDescription("New bill").performClick()
        ui.waitUntil(15000) { ui.onAllNodesWithText("Primer").fetchSemanticsNodes().isNotEmpty() }
        val search = ui.onNode(hasSetTextAction())
        search.performTextInput("51234567")
        search.performImeAction()
        ui.onNodeWithText("Primer").assertExists()
        ui.onNodeWithText("View bill").performClick()
        ui.onNode(hasText("Save bill",substring = true) and hasText("540",substring = true)).assertExists()
        Assert.assertEquals(1,menuCalls)
    }

    @Test fun khataUsesOutstandingTotalsDuringLocalSearch() {
        start(listOf("customers:view"))
        ui.onNodeWithText("Customer khata").performClick()
        ui.onNodeWithText("Rs 750").assertExists()
        ui.onNodeWithText("Ayan").assertDoesNotExist()
        preview("khata")
        ui.onNode(hasSetTextAction()).performTextInput("+92 300 1234567")
        ui.onNodeWithText("Ali").assertExists()
        ui.onNodeWithText("Noor").assertDoesNotExist()
        ui.onNodeWithText("Rs 750").assertExists()
        Assert.assertEquals(1,customerCalls)
    }

    @Test fun selectAcrossMonthsOnCompactScreen() {
        start(listOf("orders:view","reports:view"))
        val end = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Karachi")).withDayOfMonth(1)
        val begin = end.minusDays(1)
        val format = java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy",java.util.Locale.ENGLISH)
        ui.onNodeWithContentDescription("Bills").performClick()
        ui.onNodeWithContentDescription("Pick dates").performClick()
        ui.onNodeWithContentDescription("Previous month").performClick()
        ui.onNodeWithContentDescription(begin.format(format)).performScrollTo().performClick()
        ui.onNodeWithContentDescription("Next month").performClick()
        ui.onNodeWithContentDescription(end.format(format)).performClick()
        ui.onNodeWithText("Apply ·",substring = true).performClick()
        ui.waitForIdle()
        Assert.assertTrue(historyRequest.contains("from=$begin&to=$end"))
    }
}
