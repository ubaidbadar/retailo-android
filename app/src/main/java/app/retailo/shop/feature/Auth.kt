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

import androidx.credentials.*
import com.google.android.libraries.identity.googleid.*

@Composable fun Shop.Auth(v: Visit) {
    val f = form()
    val context = LocalContext.current
    var password by remember { mutableStateOf("") }
    var google by remember { mutableStateOf("") }
    val mode = v.route
    if (mode == "login") LaunchedEffect(Unit) {
        google = runCatching { api.call("public/sign-in-providers").s("googleClientId") }.getOrDefault("")
    }
    Page {
        Spacer(Modifier.height(12.dp))
        Text("Retailo", color = colors.primary, fontSize = 38.sp, fontWeight = FontWeight.ExtraBold)
        if (v.arg.isNotBlank()) Hint("Enter the code sent to ${v.arg}")
        Panel {
            if (mode == "signup") f.input("name","Your name")
            if (v.arg.isEmpty()) f.input("email","Email address","email")
            else f.input("otp","Email code")
            if (mode !in listOf("forgot","verify")) Field(if (mode == "reset") "New password" else "Password", password,"password") { password = it }
            Action(v.title, !busy) {
                runTask {
                    val email = v.arg.ifBlank { f["email"].trim() }
                    val body = obj("email" to email, "password" to password)
                    when (mode) {
                        "login" -> try {
                            enter(api.call("auth/sign-in/email", body.put("rememberMe", true)))
                        } catch (e: Failure) {
                            if (e.code == "EMAIL_NOT_VERIFIED") go("verify","Verify email", email) else throw e
                        }
                        "signup" -> {
                            val result = api.call("auth/sign-up/email", body.put("name", f["name"].trim()))
                            if (result.has("me")) enter(result) else go("verify","Verify email",email)
                        }
                        "verify" -> enter(api.call("auth/email-otp/verify-email", obj("email" to email, "otp" to f["otp"].trim())))
                        "forgot" -> {
                            api.call("auth/request-password-reset", obj("email" to email))
                            go("reset","Reset password",email)
                        }
                        "reset" -> {
                            api.call("auth/email-otp/reset-password", body.put("otp",f["otp"].trim()))
                            go("login","Sign in",root = true)
                        }
                    }
                }
            }
            if (mode == "login") Link("Forgot password?") { go("forgot","Send reset code") }
        }
        if (mode == "login") {
            if (google.isNotBlank()) OutlinedButton(onClick = {
                runTask {
                    val option = GetSignInWithGoogleOption.Builder(google).build()
                    val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
                    val result = try { CredentialManager.create(context).getCredential(context,request) }
                    catch (_: androidx.credentials.exceptions.GetCredentialCancellationException) { return@runTask }
                    val token = GoogleIdTokenCredential.createFrom(result.credential.data).idToken
                    enter(api.call("auth/sign-in/social", obj("provider" to "google","idToken" to obj("token" to token))))
                }
            }, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Text("Continue with Google") }
            Link("Create an account") { go("signup","Create account") }
        }
    }
}

@Composable fun Shop.Stores(v: Visit) {
    val f = form()
    Page {
        if (v.route == "setup") {
            Panel {
                Photo(f,"logo")
                f.input("name","Store name")
                f.input("branchName","Branch name",initial = "Main branch")
                f.input("city","City")
                f.input("area","Area")
                f.input("phone","Phone","phone")
            }
            Action("Create store", !busy) { save("onboarding",f.payload("name","branchName","city","area","phone").apply { if (f["logo"].isNotBlank()) put("logo",f["logo"]) },done = ::enter) }
        } else {
            Hint(me.o("user").s("email"))
            me.rows("restaurants").forEach { r ->
                Entry(r.name, r.s("status"), if (r.id == store.id) "Current" else "", r.s("logo")) {
                    if (r.s("status").isBlank()) save("me/workplace",obj("restaurantId" to r.id),done = ::enter)
                }
            }
            if (work.rows("branches").size > 1) {
                Heading("Branch")
                work.rows("branches").forEach { b ->
                    Entry(b.name, value = if (b.id == branch.id) "Current" else "") { save("me/branch",obj("branchId" to b.id),done = ::enter) }
                }
            }
            Action("Create a store") { go("setup","New store") }
            Load("my-invitations") { data ->
                data.rows().forEach {
                    Entry(it.s("restaurantName"), "Accept invitation") {
                        save("my-invitations/${it.id}/accept",Obj(),done = ::enter)
                    }
                }
            }
        }
    }
}
