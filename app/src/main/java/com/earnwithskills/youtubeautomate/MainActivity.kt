package com.earnwithskills.youtubeautomate

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val AUTH_URL = "https://ep-wandering-tree-bi20wl0a.neonauth.c-5.ap-southeast-1.aws.neon.tech/neondb/auth"
private const val DATA_URL = "https://ep-wandering-tree-bi20wl0a.apirest.c-5.ap-southeast-1.aws.neon.tech/neondb/rest/v1"
private const val APP_ORIGIN = "http://localhost:3000"

private data class CreatorSettings(
    val niche: String = "Earn with Skills",
    val language: String = "English + Urdu",
    val shortsPerDay: Int = 2,
    val longPerDay: Int = 1,
    val shortDuration: Int = 45,
    val longDuration: Int = 8,
    val publishTime: String = "18:00",
    val requireReview: Boolean = true
)

private data class AuthSession(val email: String, val userId: String, val jwt: String)
private data class HttpResult(val code: Int, val body: String, val jwt: String?)

internal class SecureSessionStore(context: Context) {
    private val prefs = context.getSharedPreferences("secure_session", Context.MODE_PRIVATE)
    private val alias = "youtube_automate_auth_key"

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    fun put(name: String, value: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val combined = cipher.iv + encrypted
        prefs.edit().putString(name, Base64.encodeToString(combined, Base64.NO_WRAP)).apply()
    }

    fun get(name: String): String? {
        val encoded = prefs.getString(name, null) ?: return null
        return try {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            val iv = combined.copyOfRange(0, 12)
            val payload = combined.copyOfRange(12, combined.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(payload), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun clear() {
        prefs.edit().clear().apply()
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        store.deleteEntry(alias)
    }
}

private class NeonApi(context: Context) {
    private val secureStore = SecureSessionStore(context)

    fun accessToken(): String = secureStore.get("jwt").orEmpty()

    fun hasSavedSession(): Boolean = !secureStore.get("cookie").isNullOrBlank()

    private fun rawRequest(
        base: String,
        path: String,
        method: String,
        body: String? = null,
        includeCookie: Boolean = false,
        bearer: String? = null
    ): HttpResult {
        val connection = (URL(base + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20000
            readTimeout = 20000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Origin", APP_ORIGIN)
            if (body != null) setRequestProperty("Content-Type", "application/json")
            if (method == "POST" && path.contains("on_conflict=")) {
                setRequestProperty("Prefer", "resolution=merge-duplicates,return=minimal")
            }
            if (includeCookie) secureStore.get("cookie")?.let { setRequestProperty("Cookie", it) }
            if (!bearer.isNullOrBlank()) setRequestProperty("Authorization", "Bearer $bearer")
            if (body != null) doOutput = true
        }
        try {
            if (body != null) {
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val responseBody = stream?.bufferedReader()?.use { it.readText() }.orEmpty()

            val cookies = connection.headerFields.entries
                .filter { it.key?.equals("Set-Cookie", ignoreCase = true) == true }
                .flatMap { it.value ?: emptyList() }
                .mapNotNull { it.substringBefore(";").takeIf(String::isNotBlank) }
            if (cookies.isNotEmpty()) secureStore.put("cookie", cookies.joinToString("; "))
            val jwt = connection.getHeaderField("Set-Auth-Jwt")
                ?: connection.getHeaderField("set-auth-jwt")
            if (!jwt.isNullOrBlank()) secureStore.put("jwt", jwt)

            return HttpResult(code, responseBody, jwt)
        } finally {
            connection.disconnect()
        }
    }

    private fun ensureSuccess(result: HttpResult): HttpResult {
        if (result.code !in 200..299) {
            val message = try {
                JSONObject(result.body).optString("message").ifBlank {
                    JSONObject(result.body).optString("error")
                }
            } catch (_: Exception) { "" }
            throw IllegalStateException(message.ifBlank { "Request failed (HTTP ${result.code})." })
        }
        return result
    }

    suspend fun signUp(name: String, email: String, password: String): AuthSession =
        withContext(Dispatchers.IO) {
            val payload = JSONObject()
                .put("name", name)
                .put("email", email)
                .put("password", password)
                .put("callbackURL", APP_ORIGIN)
            ensureSuccess(rawRequest(AUTH_URL, "/sign-up/email", "POST", payload.toString()))
            fetchSession()
        }

    suspend fun signIn(email: String, password: String): AuthSession = withContext(Dispatchers.IO) {
        val payload = JSONObject().put("email", email).put("password", password)
        ensureSuccess(rawRequest(AUTH_URL, "/sign-in/email", "POST", payload.toString()))
        fetchSession()
    }

    suspend fun restoreSession(): AuthSession = withContext(Dispatchers.IO) { fetchSession() }

    private fun fetchSession(): AuthSession {
        val result = ensureSuccess(
            rawRequest(AUTH_URL, "/get-session", "GET", includeCookie = true)
        )
        val json = JSONObject(result.body)
        val user = json.optJSONObject("user")
            ?: throw IllegalStateException("Session response mein user nahi mila. Dobara sign in karein.")
        val email = user.optString("email")
        val userId = user.optString("id")
        val jwt = secureStore.get("jwt").orEmpty()
        if (email.isBlank() || userId.isBlank() || jwt.isBlank()) {
            throw IllegalStateException("Secure session token nahi mila. Dobara sign in karein.")
        }
        secureStore.put("email", email)
        secureStore.put("user_id", userId)
        return AuthSession(email, userId, jwt)
    }

    suspend fun signOut() = withContext(Dispatchers.IO) {
        try {
            rawRequest(AUTH_URL, "/sign-out", "POST", "{}", includeCookie = true)
        } finally {
            secureStore.clear()
        }
    }

    private suspend fun dataRequest(path: String, method: String, body: String? = null): HttpResult =
        withContext(Dispatchers.IO) {
            var token = secureStore.get("jwt")
                ?: throw IllegalStateException("Session expire ho gaya. Dobara sign in karein.")
            var result = rawRequest(DATA_URL, path, method, body, bearer = token)
            if (result.code == 401) {
                val refreshed = fetchSession()
                token = refreshed.jwt
                result = rawRequest(DATA_URL, path, method, body, bearer = token)
            }
            ensureSuccess(result)
        }

    suspend fun loadSettings(displayName: String): CreatorSettings {
        val profileResult = dataRequest("/creator_profiles?select=user_id&limit=1", "GET")
        val profiles = JSONArray(profileResult.body)
        if (profiles.length() == 0) {
            val profile = JSONObject().put("display_name", displayName)
            dataRequest(
                "/creator_profiles?on_conflict=user_id",
                "POST",
                profile.toString(),
            ).also { /* created for this signed-in user */ }
        }

        val settingsResult = dataRequest("/creator_settings?select=*&limit=1", "GET")
        val rows = JSONArray(settingsResult.body)
        if (rows.length() == 0) {
            dataRequest(
                "/creator_settings?on_conflict=user_id",
                "POST",
                JSONObject().toString()
            )
            return CreatorSettings()
        }
        val row = rows.getJSONObject(0)
        return CreatorSettings(
            niche = row.optString("niche", "Earn with Skills"),
            language = row.optString("language", "English + Urdu"),
            shortsPerDay = row.optInt("shorts_per_day", 2),
            longPerDay = row.optInt("long_per_day", 1),
            shortDuration = row.optInt("short_duration_seconds", 45),
            longDuration = row.optInt("long_duration_minutes", 8),
            publishTime = row.optString("preferred_publish_time", "18:00:00").take(5),
            requireReview = row.optBoolean("require_review", true)
        )
    }

    suspend fun saveSettings(displayName: String, settings: CreatorSettings) {
        val profile = JSONObject().put("display_name", displayName)
        dataRequest(
            "/creator_profiles?on_conflict=user_id",
            "POST",
            profile.toString()
        )
        val row = JSONObject()
            .put("niche", settings.niche)
            .put("language", settings.language)
            .put("shorts_per_day", settings.shortsPerDay)
            .put("long_per_day", settings.longPerDay)
            .put("short_duration_seconds", settings.shortDuration)
            .put("long_duration_minutes", settings.longDuration)
            .put("preferred_publish_time", settings.publishTime)
            .put("require_review", settings.requireReview)
        dataRequest(
            "/creator_settings?on_conflict=user_id",
            "POST",
            row.toString()
        )
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                YouTubeAutomateApp(this)
            }
        }
    }
}

@Composable
private fun YouTubeAutomateApp(context: Context) {
    val api = remember { NeonApi(context) }
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("creator_settings", Context.MODE_PRIVATE) }

    var authenticated by remember { mutableStateOf(false) }
    var accountEmail by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var isSignUp by remember { mutableStateOf(false) }
    var nameInput by remember { mutableStateOf("") }
    var emailInput by remember { mutableStateOf("") }
    var passwordInput by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Welcome! Sign in ya account create karein.") }

    var niche by remember { mutableStateOf(prefs.getString("niche", "Earn with Skills") ?: "Earn with Skills") }
    var language by remember { mutableStateOf(prefs.getString("language", "English + Urdu") ?: "English + Urdu") }
    var shorts by remember { mutableIntStateOf(prefs.getInt("shorts", 2)) }
    var longs by remember { mutableIntStateOf(prefs.getInt("longs", 1)) }
    var shortDuration by remember { mutableIntStateOf(prefs.getInt("short_duration", 45)) }
    var longDuration by remember { mutableIntStateOf(prefs.getInt("long_duration", 8)) }
    var publishTime by remember { mutableStateOf(prefs.getString("publish_time", "18:00") ?: "18:00") }
    var review by remember { mutableStateOf(prefs.getBoolean("review", true)) }
    var languageExpanded by remember { mutableStateOf(false) }

    fun applySettings(s: CreatorSettings) {
        niche = s.niche
        language = s.language
        shorts = s.shortsPerDay
        longs = s.longPerDay
        shortDuration = s.shortDuration
        longDuration = s.longDuration
        publishTime = s.publishTime
        review = s.requireReview
        prefs.edit()
            .putString("niche", s.niche)
            .putString("language", s.language)
            .putInt("shorts", s.shortsPerDay)
            .putInt("longs", s.longPerDay)
            .putInt("short_duration", s.shortDuration)
            .putInt("long_duration", s.longDuration)
            .putString("publish_time", s.publishTime)
            .putBoolean("review", s.requireReview)
            .apply()
    }

    fun finishLogin(session: AuthSession, name: String) {
        authenticated = true
        accountEmail = session.email
        displayName = name.ifBlank { session.email.substringBefore("@") }
        scope.launch {
            try {
                applySettings(api.loadSettings(displayName))
                status = "Account connected. Settings cloud se sync ho gayi hain."
            } catch (e: Exception) {
                status = "Login ho gaya, lekin cloud settings load nahi hui: ${e.message}"
            }
        }
    }

    LaunchedEffect(Unit) {
        if (api.hasSavedSession()) {
            busy = true
            try {
                val session = api.restoreSession()
                finishLogin(session, session.email.substringBefore("@"))
            } catch (e: Exception) {
                status = "Purana session expire ho gaya. Dobara sign in karein."
            } finally {
                busy = false
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("YouTube Automate", style = MaterialTheme.typography.headlineMedium)
        if (!authenticated) {
            Text(if (isSignUp) "Create your account" else "Sign in to your account", style = MaterialTheme.typography.titleLarge)
            if (isSignUp) {
                OutlinedTextField(
                    value = nameInput, onValueChange = { nameInput = it },
                    label = { Text("Your name") }, modifier = Modifier.fillMaxWidth(), singleLine = true
                )
            }
            OutlinedTextField(
                value = emailInput, onValueChange = { emailInput = it.trim() },
                label = { Text("Email") }, modifier = Modifier.fillMaxWidth(), singleLine = true
            )
            OutlinedTextField(
                value = passwordInput, onValueChange = { passwordInput = it },
                label = { Text("Password (minimum 8 characters)") },
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(), singleLine = true
            )
            Button(
                onClick = {
                    scope.launch {
                        busy = true
                        status = if (isSignUp) "Account create ho raha hai..." else "Sign in ho raha hai..."
                        try {
                            val session = if (isSignUp) {
                                api.signUp(nameInput.trim(), emailInput.trim(), passwordInput)
                            } else {
                                api.signIn(emailInput.trim(), passwordInput)
                            }
                            finishLogin(session, nameInput.trim())
                            passwordInput = ""
                        } catch (e: Exception) {
                            status = e.message ?: "Authentication failed."
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = !busy && emailInput.contains("@") && passwordInput.length >= 8 &&
                    (!isSignUp || nameInput.isNotBlank()),
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (busy) "Please wait..." else if (isSignUp) "Create account" else "Sign in") }
            TextButton(onClick = { isSignUp = !isSignUp; status = "" }) {
                Text(if (isSignUp) "Already have an account? Sign in" else "New user? Create account")
            }
            Text("Har user ka apna private account aur cloud settings hongi.")
        } else {
            Text("Signed in: $accountEmail", style = MaterialTheme.typography.bodyMedium)
            Text("Creator settings • Cloud sync enabled", style = MaterialTheme.typography.titleMedium)
            Button(
                onClick = {
                    context.startActivity(
                        Intent(context, AiStudioActivity::class.java)
                            .putExtra("access_token", api.accessToken())
                            .putExtra("account_email", accountEmail)
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Open AI Content Studio") }

            OutlinedButton(
                onClick = {
                    context.startActivity(Intent(context, YouTubeConnectActivity::class.java))
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("YouTube connection • approvals • scheduling") }

            OutlinedTextField(
                value = niche, onValueChange = { niche = it },
                label = { Text("Channel niche / topic") }, modifier = Modifier.fillMaxWidth(), singleLine = true
            )

            Text("Content language", style = MaterialTheme.typography.titleMedium)
            Box {
                OutlinedButton(onClick = { languageExpanded = true }) { Text(language) }
                DropdownMenu(expanded = languageExpanded, onDismissRequest = { languageExpanded = false }) {
                    listOf("English", "Urdu", "Roman Urdu", "English + Urdu").forEach { option ->
                        DropdownMenuItem(text = { Text(option) }, onClick = {
                            language = option
                            languageExpanded = false
                        })
                    }
                }
            }

            NumberSetting("Shorts per day", shorts, 0, 10) { shorts = it }
            NumberSetting("Long videos per day", longs, 0, 5) { longs = it }
            NumberSetting("Shorts duration (seconds)", shortDuration, 15, 180) { shortDuration = it }
            NumberSetting("Long video duration (minutes)", longDuration, 1, 60) { longDuration = it }

            OutlinedTextField(
                value = publishTime, onValueChange = { publishTime = it },
                label = { Text("Preferred daily time (24-hour, e.g. 18:00)") },
                modifier = Modifier.fillMaxWidth(), singleLine = true
            )

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text("Review before publishing", style = MaterialTheme.typography.titleMedium)
                    Text("Videos approval ke baghair publish nahi hongi.")
                }
                Switch(checked = review, onCheckedChange = { review = it })
            }

            Button(
                onClick = {
                    scope.launch {
                        busy = true
                        status = "Settings secure cloud database mein save ho rahi hain..."
                        val settings = CreatorSettings(
                            niche.trim(), language, shorts, longs, shortDuration,
                            longDuration, publishTime.trim(), review
                        )
                        try {
                            api.saveSettings(displayName, settings)
                            prefs.edit()
                                .putString("niche", settings.niche)
                                .putString("language", settings.language)
                                .putInt("shorts", settings.shortsPerDay)
                                .putInt("longs", settings.longPerDay)
                                .putInt("short_duration", settings.shortDuration)
                                .putInt("long_duration", settings.longDuration)
                                .putString("publish_time", settings.publishTime)
                                .putBoolean("review", settings.requireReview)
                                .apply()
                            status = "Cloud save successful. Aapki settings account ke sath sync ho gayi hain."
                        } catch (e: Exception) {
                            status = "Cloud save failed: ${e.message}"
                        } finally {
                            busy = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !busy && niche.isNotBlank() &&
                    publishTime.matches(Regex("^([01]?[0-9]|2[0-3]):[0-5][0-9]$"))
            ) { Text(if (busy) "Syncing..." else "Save to cloud") }

            OutlinedButton(
                onClick = {
                    scope.launch {
                        busy = true
                        try {
                            api.signOut()
                        } finally {
                            authenticated = false
                            accountEmail = ""
                            status = "Aap sign out ho gaye hain."
                            busy = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !busy
            ) { Text("Sign out") }
        }

        Text(status, color = MaterialTheme.colorScheme.primary)
        Text(
            "Modules 1–5: account, AI drafts, YouTube connection and approvals, and billing foundations. Final cloud rendering and live upload still require provider setup.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun NumberSetting(label: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label)
            Text(value.toString(), style = MaterialTheme.typography.titleMedium)
        }
        Slider(
            value = value.toFloat(), onValueChange = { onChange(it.toInt()) },
            valueRange = min.toFloat()..max.toFloat(), steps = (max - min - 1).coerceAtLeast(0)
        )
    }
}
