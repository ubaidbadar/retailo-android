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

@Composable fun Shop.Screen(v: Visit) {
    when (v.route) {
        "start" -> if (busy) Skeleton() else Page { Action("Try again") { restore() } }
        "login","signup","forgot","reset","verify" -> Auth(v)
        "stores","setup" -> Stores(v)
        "home" -> Home()
        "more" -> More()
        "products","categories","product","productEdit" -> Products(v)
        "count" -> Count(v)
        "sale","buy" -> Checkout(v.route == "buy")
        "customers","suppliers","khata","customer","supplier","customerEdit","supplierEdit","customerPay","supplierPay" -> People(v)
        "cash" -> Cash()
        "cashEntry" -> Payment("cash",true)
        "orders","purchases" -> Records(v)
        "purchase","bill" -> Record(v)
        "return" -> Return(v)
        "settings" -> Settings()
        "account" -> Account()
        "branch" -> Branch()
        "inbox","thread" -> Inbox(v)
        "register","locked" -> Counter(v)
        "importProducts","importCustomers" -> Import(v.route == "importProducts")
        "pending" -> Pending()
        else -> Team(v)
    }
}
