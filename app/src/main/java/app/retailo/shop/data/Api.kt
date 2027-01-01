package app.retailo.shop.data

import android.content.Context
import androidx.core.content.edit
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties.*
import android.util.Base64
import app.retailo.shop.BuildConfig
import java.security.KeyStore
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.awaitClose
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.*

typealias Obj = JSONObject
fun obj(vararg pairs: Pair<String, Any?>) = Obj().apply { pairs.forEach { put(it.first, it.second) } }
fun Obj.s(key: String) = if (isNull(key)) "" else optString(key)
fun Obj.o(key: String) = optJSONObject(key) ?: Obj()
fun Obj.rows(key: String = "rows"): List<Obj> {
    val array = optJSONArray(key) ?: return emptyList()
    return (0 until array.length()).mapNotNull { array.optJSONObject(it) }
}
val Obj.id get() = s("_id")
val Obj.name get() = s("name")
class Failure(val status: Int, val code: String, message: String) : Exception(message)

// Session data and local drafts stay on this device. Encryption keys never leave Android Keystore.
class Vault(context: Context) {
    private val prefs = context.getSharedPreferences("private", 0)
    private val key by lazy {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        store.getKey("retailo", null) as? SecretKey ?: KeyGenerator.getInstance("AES", "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder("retailo", PURPOSE_ENCRYPT or PURPOSE_DECRYPT)
                .setBlockModes(BLOCK_MODE_GCM).setEncryptionPaddings(ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }
    fun clearDrafts(userId: String) {
        val prefix = "draft/${BuildConfig.API}/$userId/"
        val matches = prefs.all.keys.filter { it.startsWith(prefix) }
        prefs.edit { matches.forEach { remove(it) } }
    }
    fun read(name: String): String? {
        val raw = prefs.getString(name, null) ?: return null
        return runCatching {
            val bytes = Base64.decode(raw, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, 0, 12))
            cipher.updateAAD(name.toByteArray())
            String(cipher.doFinal(bytes, 12, bytes.size - 12))
        }.getOrNull()
    }
    fun write(name: String, data: String?) {
        if (data == null) {
            prefs.edit { remove(name) }
            return
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        cipher.updateAAD(name.toByteArray())
        prefs.edit { putString(name, Base64.encodeToString(cipher.iv + cipher.doFinal(data.toByteArray()), Base64.NO_WRAP)) }
    }
}

open class Api(val vault: Vault) : CookieJar {
    private val client = OkHttpClient.Builder().cookieJar(this).followRedirects(false)
        .retryOnConnectionFailure(false).callTimeout(30, java.util.concurrent.TimeUnit.SECONDS).build()
    private val origin = BuildConfig.API.toHttpUrl()
    private val cookies by lazy {
        vault.read(BuildConfig.API).orEmpty().lines().mapNotNull { Cookie.parse(origin, it) }.toMutableList()
    }
    @Synchronized override fun loadForRequest(url: HttpUrl) =
        cookies.filter { it.matches(url) && it.expiresAt > System.currentTimeMillis() }
    @Synchronized override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        for (cookie in cookies) {
            this.cookies.removeAll { it.name == cookie.name && it.path == cookie.path }
            if (cookie.expiresAt > System.currentTimeMillis()) this.cookies.add(cookie)
        }
        vault.write(BuildConfig.API, this.cookies.filter { it.persistent }.joinToString("\n"))
    }
    @Synchronized open fun hasSession() = cookies.any { it.expiresAt > System.currentTimeMillis() }
    @Synchronized fun keepDeviceOnly() {
        cookies.removeAll { it.name != "pos_device_token" }
        saveFromResponse(origin,emptyList())
    }
    @Synchronized fun clear() {
        cookies.clear()
        vault.write(BuildConfig.API, null)
    }
    // The server periodically ends streams. A fresh snapshot after reconnect fills any gap.
    open fun watchOrders(): kotlinx.coroutines.flow.Flow<Unit> = kotlinx.coroutines.flow.callbackFlow {
        val request = Request.Builder().url("${BuildConfig.API}/api/v1/orders/stream")
            .header("Accept","text/event-stream").build()
        val stream = client.newBuilder().callTimeout(0,java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(22,java.util.concurrent.TimeUnit.SECONDS).build().newCall(request)
        stream.enqueue(object : Callback {
            override fun onFailure(call: Call, e: java.io.IOException) { close() }
            override fun onResponse(call: Call, response: Response) {
                try {
                    response.use {
                        if(!it.isSuccessful) {
                            if(it.code == 401 || it.code == 403) trySend(Unit)
                            return
                        }
                        val source = it.body?.source() ?: return
                        while (!call.isCanceled()) {
                            val line = source.readUtf8Line() ?: break
                            if (line.startsWith("event:") && line.contains("order.")) trySend(Unit)
                        }
                    }
                } catch (_: java.io.IOException) {
                    // Retry while the screen is visible.
                } finally { close() }
            }
        })
        awaitClose { stream.cancel() }
    }
    open suspend fun call(path: String, body: Obj? = null, method: String = if (body == null) "GET" else "POST"): Obj =
        withContext(Dispatchers.IO) {
            val request = Request.Builder().url("${BuildConfig.API}/api/v1/$path")
                .method(method, body?.toString()?.toRequestBody("application/json".toMediaType())).build()
            client.newCall(request).execute().use { response ->
                val data = response.body?.string().orEmpty().trim()
                val result = when {
                    data.startsWith("[") -> obj("rows" to JSONArray(data))
                    data.startsWith("{") -> Obj(data)
                    data.isEmpty() && response.isSuccessful -> Obj()
                    else -> throw Failure(response.code, "", "The store server is unavailable. Check your connection.")
                }
                if (!response.isSuccessful) throw Failure(response.code, result.s("code"),
                    result.s("message").ifBlank { "Request failed (${response.code}). Try again." })
                result
            }
        }
}
