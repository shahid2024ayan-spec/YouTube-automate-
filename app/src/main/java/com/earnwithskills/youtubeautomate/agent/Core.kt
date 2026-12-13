package com.earnwithskills.youtubeautomate.agent

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class Scene(val narration: String, val caption: String, val imageQuery: String)

data class Draft(
    val niche: String,
    val whyNiche: String,
    val title: String,
    val description: String,
    val tags: List<String>,
    val scenes: List<Scene>,
    val language: String,
    val isShort: Boolean,
    val videoPath: String = ""
) {
    fun toJson(): JSONObject = JSONObject()
        .put("niche", niche).put("why", whyNiche).put("title", title)
        .put("description", description).put("tags", JSONArray(tags))
        .put("language", language).put("short", isShort).put("video", videoPath)
        .put("scenes", JSONArray(scenes.map {
            JSONObject().put("narration", it.narration).put("caption", it.caption).put("image_query", it.imageQuery)
        }))

    companion object {
        fun fromJson(j: JSONObject): Draft {
            val s = j.getJSONArray("scenes")
            val t = j.optJSONArray("tags") ?: JSONArray()
            return Draft(
                niche = j.optString("niche"),
                whyNiche = j.optString("why"),
                title = j.optString("title").take(100),
                description = j.optString("description"),
                tags = (0 until t.length()).map { t.getString(it) },
                scenes = (0 until s.length()).map {
                    val o = s.getJSONObject(it)
                    Scene(o.getString("narration"), o.optString("caption"), o.optString("image_query"))
                },
                language = j.optString("language", "English"),
                isShort = j.optBoolean("short", true),
                videoPath = j.optString("video")
            )
        }
    }
}

/** The last draft and past titles survive an app restart. */
class DraftStore(context: Context) {
    private val draftFile = File(context.filesDir, "draft.json")
    private val historyFile = File(context.filesDir, "history.txt")

    fun save(draft: Draft) = draftFile.writeText(draft.toJson().toString())
    fun load(): Draft? = runCatching { Draft.fromJson(JSONObject(draftFile.readText())) }.getOrNull()
    fun clear() { draftFile.delete() }
    fun history(): List<String> = if (historyFile.exists()) historyFile.readLines().takeLast(30) else emptyList()
    fun remember(title: String) = historyFile.appendText(title.replace("\n", " ") + "\n")
}

/** API keys are encrypted with the Android Keystore and never leave the phone except to their own service. */
class KeyVault(context: Context) {
    private val prefs = context.getSharedPreferences("agent_keys", Context.MODE_PRIVATE)
    private val alias = "youtube_agent_keys"

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return generator.generateKey()
    }

    fun put(name: String, value: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val data = cipher.iv + cipher.doFinal(value.trim().toByteArray())
        prefs.edit().putString(name, Base64.encodeToString(data, Base64.NO_WRAP)).apply()
    }

    fun get(name: String): String = runCatching {
        val data = Base64.decode(prefs.getString(name, null)!!, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data.copyOfRange(0, 12)))
        String(cipher.doFinal(data.copyOfRange(12, data.size)))
    }.getOrDefault("")
}

class HttpError(val code: Int, message: String) : Exception(message)

object Http {
    fun open(url: String, headers: Map<String, String> = emptyMap()): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 30_000
            readTimeout = 120_000
            setRequestProperty("User-Agent", "YouTubeAutomate/0.3 (Android)")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }

    fun bytes(url: String, headers: Map<String, String> = emptyMap(), body: String? = null): ByteArray {
        val c = open(url, headers)
        try {
            if (body != null) {
                c.requestMethod = "POST"
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                c.outputStream.use { it.write(body.toByteArray()) }
            }
            if (c.responseCode !in 200..299) throw error(c)
            return c.inputStream.use { it.readBytes() }
        } finally {
            c.disconnect()
        }
    }

    fun json(url: String, headers: Map<String, String> = emptyMap(), body: String? = null) =
        JSONObject(String(bytes(url, headers, body)))

    fun error(c: HttpURLConnection): HttpError {
        val text = c.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
        val message = runCatching { JSONObject(text).getJSONObject("error").getString("message") }
            .getOrDefault(text.take(300))
        return HttpError(c.responseCode, "HTTP ${c.responseCode}: $message")
    }
}
