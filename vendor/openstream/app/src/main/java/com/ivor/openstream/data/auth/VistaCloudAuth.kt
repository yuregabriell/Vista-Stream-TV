package com.ivor.openstream.data.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import org.json.JSONArray
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Vista Cloud Auth / Supabase. Only the PUBLIC publishable key is bundled in VS.
 * This client does not transmit media bytes, playback sources or local caches.
 * Every API request must execute on a background thread.
 */
class VistaCloudAuth(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("vista_cloud_secure_auth_v1", Context.MODE_PRIVATE)
    private val lock = SESSION_LOCK

    companion object {
        const val URL = "https://hleekwlptmisfvamgext.supabase.co"
        const val PUBLISHABLE_KEY = "sb_publishable_7H5NVq8e6_6aNsgU8p7S-A_lBdiLspn"
        private const val ALIAS = "vista-stream-supabase-v1"
        private val SESSION_LOCK = Any()
    }

    data class Pairing(
        val id: String,
        val pollSecret: String,
        val verificationCode: String,
        val qrUri: String,
        val expiresAtMs: Long
    )
    data class PollResult(val pending: Boolean, val username: String? = null)
    data class Identity(val username: String, val displayName: String, val email: String = "")
    data class PairDetails(val id: String, val code: String)

    private fun key(): SecretKey {
        val keystore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val entry = keystore.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry
        if (entry != null) return entry.secretKey
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build())
        return generator.generateKey()
    }

    private fun store(session: JSONObject) = synchronized(lock) {
        require(session.optString("access_token").isNotEmpty() &&
            session.optString("refresh_token").isNotEmpty()) { "Sessão Supabase inválida" }
        if (!session.has("expires_at")) {
            session.put("expires_at", System.currentTimeMillis() / 1000 + session.optLong("expires_in", 3600))
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encrypted = cipher.doFinal(session.toString().toByteArray(Charsets.UTF_8))
        prefs.edit()
            .putString("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString("payload", Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .commit()
        Unit
    }

    private fun load(): JSONObject? = synchronized(lock) {
        val iv = prefs.getString("iv", null) ?: return@synchronized null
        val payload = prefs.getString("payload", null) ?: return@synchronized null
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(),
                GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
            JSONObject(String(cipher.doFinal(Base64.decode(payload, Base64.NO_WRAP)), Charsets.UTF_8))
        } catch (_: Exception) {
            prefs.edit().remove("iv").remove("payload").commit()
            null
        }
    }

    fun hasSession(): Boolean = load() != null

    /** User identity cached inside the Keystore session, not another network call. */
    fun localUserId(): String? = load()?.optJSONObject("user")
        ?.optString("id")?.takeIf { it.isNotBlank() }
    fun logout() {
        // Revoke the current device session when network is available.
        try { request("POST", "/auth/v1/logout?scope=local", JSONObject(), bearer = token()) }
        catch (_: Exception) { /* Local logout must still succeed offline. */ }
        synchronized(lock) { prefs.edit().remove("iv").remove("payload").commit() }
    }

    private fun request(method: String, path: String, body: JSONObject? = null, bearer: String? = null): String {
        val connection = URL(URL + path).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 12_000
            connection.readTimeout = 18_000
            connection.setRequestProperty("apikey", PUBLISHABLE_KEY)
            connection.setRequestProperty("Accept", "application/json")
            if (!bearer.isNullOrBlank()) connection.setRequestProperty("Authorization", "Bearer " + bearer)
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            val data = (if (status >= 400) connection.errorStream else connection.inputStream)
                ?.bufferedReader()?.use { it.readText().take(150_000) }.orEmpty()
            if (status !in 200..299) {
                val info = runCatching { JSONObject(data) }.getOrNull()
                val message = info?.optString("error_description")?.takeIf { it.isNotBlank() }
                    ?: info?.optString("msg")?.takeIf { it.isNotBlank() }
                    ?: info?.optString("error")?.takeIf { it.isNotBlank() }
                    ?: "Erro HTTP " + status
                throw IllegalStateException(if (status == 429) "Demasiadas tentativas. Tenta novamente." else message)
            }
            return data
        } finally { connection.disconnect() }
    }

    private fun post(path: String, body: JSONObject, bearer: String? = null): JSONObject =
        JSONObject(request("POST", path, body, bearer))

    private fun action(name: String, body: JSONObject = JSONObject(), bearer: String? = null): JSONObject =
        post("/functions/v1/vs-auth", body.put("action", name), bearer)

    private fun cleanEmail(value: String): String {
        val email = value.trim().lowercase(Locale.ROOT)
        require(email.length <= 254 && android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            "Indica um e-mail válido."
        }
        return email
    }

    /** Device credential is random, encrypted with Android Keystore, never the email. */
    private fun deviceSecret(create: Boolean): String? = synchronized(lock) {
        val iv = prefs.getString("device_iv", null)
        val data = prefs.getString("device_payload", null)
        if (iv != null && data != null) {
            try {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
                return@synchronized String(cipher.doFinal(Base64.decode(data, Base64.NO_WRAP)), Charsets.UTF_8)
            } catch (_: Exception) {
                prefs.edit().remove("device_iv").remove("device_payload").commit()
            }
        }
        if (!create) return@synchronized null
        val bytes = ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }
        val value = Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        check(prefs.edit().putString("device_iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString("device_payload", Base64.encodeToString(encrypted, Base64.NO_WRAP)).commit())
        value
    }

    fun trustDevice() {
        val secret = deviceSecret(true) ?: error("Dispositivo indisponível")
        action("trust_device", JSONObject().put("device_secret", secret), token())
    }

    fun hasDeviceCredential(): Boolean = deviceSecret(false) != null

    /** True means the email is unused and a username is required. */
    fun signInEmail(value: String): Boolean {
        val secret = deviceSecret(false) ?: error("Autoriza primeiro este dispositivo através do QR Code.")
        val result = action("email_login", JSONObject().put("email", cleanEmail(value)).put("device_secret", secret))
        if (result.optString("status") == "new_account") return true
        require(result.optString("status") == "signed_in") { "Não foi possível entrar." }
        verifyTokenHash(result.getString("token_hash"), result.getString("type"))
        return false
    }

    fun registerEmail(value: String, username: String) {
        val name = username.trim().lowercase(Locale.ROOT)
        require(name.matches(Regex("[a-z0-9_]{3,24}"))) { "Nome de utilizador: 3 a 24 letras, números ou _." }
        val secret = deviceSecret(false) ?: error("Autoriza primeiro este dispositivo através do QR Code.")
        val result = action("email_register", JSONObject().put("email", cleanEmail(value))
            .put("username", name).put("device_secret", secret))
        require(result.optString("status") == "signed_in") { "Não foi possível criar a conta." }
        verifyTokenHash(result.getString("token_hash"), result.getString("type"))
    }

    fun linkEmail(value: String) {
        trustDevice()
        action("link_email", JSONObject().put("email", cleanEmail(value))
            .put("device_secret", deviceSecret(false)), token())
    }

    fun forgetDevice() {
        deviceSecret(false)?.let { action("forget_device", JSONObject().put("device_secret", it)) }
        synchronized(lock) { prefs.edit().remove("device_iv").remove("device_payload").commit() }
        logout()
    }

    fun pairingDetails(raw: String): PairDetails {
        val uri = android.net.Uri.parse(raw)
        require(uri.scheme == "vistastream" && uri.host == "pair" &&
            uri.path.isNullOrEmpty() && uri.queryParameterNames == setOf("request")) {
            "QR Code não pertence ao VistaStream."
        }
        val id = uri.getQueryParameter("request") ?: error("QR inválido")
        require(Regex("[0-9a-fA-F-]{36}").matches(id)) { "QR inválido." }
        val data = action("pair_details", JSONObject().put("request_id", id), token())
        return PairDetails(id, data.getString("verification_code"))
    }

    fun approvePairing(pair: PairDetails) {
        action("pair_approve", JSONObject().put("request_id", pair.id)
            .put("verification_code", pair.code), token())
    }

    private fun verifyTokenHash(hash: String, type: String = "email") {
        require(hash.length in 20..1024) { "Token de autenticação inválido" }
        val verified = post("/auth/v1/verify",
            JSONObject().put("token_hash", hash).put("type", type))
        store(verified)
    }

    fun token(): String = synchronized(lock) {
        var session = load() ?: throw IllegalStateException("Inicia sessão no VistaStream.")
        if (session.optLong("expires_at") < System.currentTimeMillis() / 1000 + 90) {
            val updated = post("/auth/v1/token?grant_type=refresh_token",
                JSONObject().put("refresh_token", session.getString("refresh_token")))
            store(updated)
            session = updated
        }
        session.getString("access_token")
    }

    fun profile(): Identity {
        val result = action("profile", bearer = token())
        return Identity(result.optString("username"), result.optString("display_name"), result.optString("email"))
    }

    fun createPairing(): Pairing {
        val result = action("pair_create", JSONObject().put("app_id", "vs"))
        return Pairing(
            result.getString("request_id"),
            result.getString("poll_secret"),
            result.getString("verification_code"),
            result.getString("qr_uri"),
            System.currentTimeMillis() + result.optLong("expires_in", 120) * 1_000
        )
    }

    fun pollPairing(pairing: Pairing): PollResult {
        if (System.currentTimeMillis() >= pairing.expiresAtMs) {
            throw IllegalStateException("Este QR expirou. Gera outro.")
        }
        val result = action("pair_redeem",
            JSONObject().put("request_id", pairing.id)
                .put("poll_secret", pairing.pollSecret))
        if (result.optString("status") == "pending") return PollResult(true)
        require(result.optString("status") == "approved") { "Ligação não aprovada" }
        verifyTokenHash(result.getString("token_hash"), result.optString("type", "magiclink"))
        return PollResult(false)
    }

    fun skipMarkers(episodeKey: String, cut: String, duration: Long): JSONArray {
        require(episodeKey.matches(Regex("(tv|movie):[0-9]+:[0-9]+:[0-9]+")) && cut.matches(Regex("[0-9a-f]{64}")))
        return JSONArray(request("GET", "/rest/v1/vs_skip_markers?select=segment_type,mode,start_ms,end_ms,client_updated_at&episode_key=eq." +
            episodeKey + "&cut_hash=eq." + cut + "&duration_ms=eq." + duration, bearer = token()))
    }

    fun saveSkipMarker(episodeKey: String, cut: String, duration: Long, marker: JSONObject) {
        val id = localUserId() ?: error("Conta indisponível")
        val payload = JSONObject(marker.toString()).put("user_id", id).put("episode_key", episodeKey)
            .put("cut_hash", cut).put("duration_ms", duration)
        val request = Request.Builder().url(URL + "/rest/v1/vs_skip_markers?on_conflict=user_id,episode_key,cut_hash,duration_ms,segment_type")
            .header("apikey", PUBLISHABLE_KEY).header("Authorization", "Bearer " + token())
            .header("Prefer", "resolution=merge-duplicates,return=minimal")
            .post(payload.toString().toRequestBody("application/json".toMediaType())).build()
        OkHttpClient.Builder().callTimeout(8, java.util.concurrent.TimeUnit.SECONDS).build()
            .newCall(request).execute().use { check(it.isSuccessful) { "Falha ao sincronizar marcações" } }
    }

    fun cloudData(): JSONObject {
        val result = request("GET",
            "/rest/v1/vs_user_data?select=settings,favorites,progress,version,updated_at&limit=1",
            bearer = token())
        val rows = org.json.JSONArray(result)
        require(rows.length() == 1) { "Dados VistaStream indisponíveis" }
        return rows.getJSONObject(0)
    }
    fun markVistaStreamConnected() {
        // The existing vs_user_data row is keyed to the same Auth UUID.
        action("connected", bearer = token())
    }

    fun userId(): String {
        val info = JSONObject(request("GET", "/auth/v1/user", bearer = token()))
        val id = info.getString("id")
        require(Regex("[0-9a-fA-F-]{36}").matches(id)) { "Conta inválida" }
        return id
    }

    /**
     * Optimistic concurrency: only update if the row version still matches.
     * The server RLS checks the signed user ID, so a caller can't write to others.
     */
    fun patchCloudData(userId: String, version: Long, favorites: JSONArray, progress: JSONObject): Boolean {
        val payload = JSONObject().put("favorites", favorites).put("progress", progress)
        val request = Request.Builder()
            .url(URL + "/rest/v1/vs_user_data?user_id=eq." + userId + "&version=eq." + version)
            .header("apikey", PUBLISHABLE_KEY)
            .header("Authorization", "Bearer " + token())
            .header("Prefer", "return=representation")
            .patch(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        val client = OkHttpClient.Builder()
            .callTimeout(java.time.Duration.ofSeconds(20))
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IllegalStateException("Erro ao sincronizar (" + response.code + ")")
            return JSONArray(body).length() == 1
        }
    }

}
