package app.retailo.shop

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import app.retailo.shop.data.*
import androidx.credentials.*
import androidx.credentials.exceptions.NoCredentialException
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
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(when(mode) {
                "signup" -> "Create your account"
                "reset" -> "Choose a new password"
                "forgot" -> "Reset your password"
                else -> v.title
            },fontSize = 29.sp,lineHeight = 35.sp,fontWeight = FontWeight.Bold,letterSpacing = (-.8).sp)
            Hint(when(mode) {
                "login" -> "Welcome back to Retailo."
                "signup" -> "For your whole team. Takes a minute."
                "forgot" -> "We’ll send a reset code to your email."
                else -> "Enter the code sent to ${v.arg}."
            })
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (mode == "signup") f.Input("name","Your name")
            if (v.arg.isEmpty()) f.Input("email","Email","email")
            else f.Input("otp","Email code")
            if (mode !in listOf("forgot","verify")) Field(if (mode == "reset") "New password" else "Password", password,kind = "password") { password = it }
            if(mode == "login") Box(Modifier.fillMaxWidth(),contentAlignment = Alignment.CenterEnd) {
                Link("Forgot password?") { go("forgot","Send reset code") }
            }
            if(mode == "signup") Hint("Use at least 8 characters for your password.")
            Action(v.title, !busy) {
                runTask {
                    val email = v.arg.ifBlank { f["email"].trim() }
                    require(android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) { "Enter a valid email address." }
                    if (mode == "signup") require(f["name"].isNotBlank()) { "Enter your name." }
                    if (mode in listOf("signup","reset")) require(password.length >= 8) { "Use at least 8 characters." }
                    if (mode == "login") require(password.isNotBlank()) { "Enter your password." }
                    if (mode in listOf("reset","verify")) require(f["otp"].isNotBlank()) { "Enter your email code." }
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

        }
        if (mode == "login") {
            if (google.isNotBlank()) OutlinedButton(onClick = {
                runTask {
                    val option = GetSignInWithGoogleOption.Builder(google).build()
                    val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
                    val result = try { CredentialManager.create(context).getCredential(context,request) }
                    catch (_: androidx.credentials.exceptions.GetCredentialCancellationException) { return@runTask }
                    catch (_: NoCredentialException) {
                        error = "No Google account is available. Add an account or sign in with email."
                        return@runTask
                    }
                    val token = GoogleIdTokenCredential.createFrom(result.credential.data).idToken
                    enter(api.call("auth/sign-in/social", obj("provider" to "google","idToken" to obj("token" to token))))
                }
            }, shape = control,modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Text("Continue with Google") }
            Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.Center) {
                Hint("New to Retailo?")
                Link("Create an account") { go("signup","Create account") }
            }
            Box(Modifier.fillMaxWidth(),contentAlignment = Alignment.Center) {
                val uri = androidx.compose.ui.platform.LocalUriHandler.current
                Link("Privacy policy") {
                    runCatching { uri.openUri("https://retailo.restora.live/privacy") }
                        .onFailure { error = "Open retailo.restora.live/privacy in your browser." }
                }
            }
        }
    }
}

@Composable fun Shop.Stores(v: Visit) {
    val f = form()
    Page {
        if (v.route == "setup") {
            Panel {
                Photo(f,"logo")
                f.Input("name","Store name")
                f.Input("branchName","Branch name",initial = "Main branch")
                f.Input("city","City")
                f.Input("area","Area")
                f.Input("phone","Phone","phone")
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
