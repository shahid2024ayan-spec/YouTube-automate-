package com.earnwithskills.youtubeautomate

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class AiStudioActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val token = intent.getStringExtra("access_token").orEmpty()
        setContent {
            MaterialTheme {
                AiStudioScreen(
                    token = token,
                    onBack = { finish() }
                )
            }
        }
    }
}

private data class ApiReply(val code: Int, val body: String)

private fun callAiApi(baseUrl: String, path: String, token: String, payload: JSONObject? = null): ApiReply {
    val cleanBase = baseUrl.trim().trimEnd('/')
    require(cleanBase.startsWith("https://")) { "Backend URL must start with https://" }
    val connection = (URL(cleanBase + path).openConnection() as HttpURLConnection).apply {
        requestMethod = if (payload == null) "GET" else "POST"
        connectTimeout = 25000
        readTimeout = 60000
        setRequestProperty("Accept", "application/json")
        setRequestProperty("Authorization", "Bearer $token")
        if (payload != null) {
            setRequestProperty("Content-Type", "application/json")
            doOutput = true
        }
    }
    try {
        if (payload != null) connection.outputStream.use {
            it.write(payload.toString().toByteArray(Charsets.UTF_8))
        }
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        return ApiReply(code, body)
    } finally {
        connection.disconnect()
    }
}

@Composable
private fun AiStudioScreen(token: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("ai_studio", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    var backendUrl by remember { mutableStateOf(prefs.getString("backend_url", "https://youtube-automate-ai-backend.vercel.app") ?: "") }
    var niche by remember { mutableStateOf("Earn with Skills") }
    var topic by remember { mutableStateOf("") }
    var language by remember { mutableStateOf("English + Urdu") }
    var format by remember { mutableStateOf("short") }
    var duration by remember { mutableStateOf("45") }
    var languageExpanded by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Research ya video package generate karne ke liye topic likhein.") }
    var researchText by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<JSONObject?>(null) }
    var sourceItems by remember { mutableStateOf(JSONArray()) }

    fun copyText(label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("AI Content Studio", style = MaterialTheme.typography.headlineSmall)
            TextButton(onClick = onBack) { Text("Back") }
        }
        Text("Research • Script • Video plan • SEO", style = MaterialTheme.typography.titleMedium)
        if (token.isBlank()) {
            Text("Session token missing. Sign out and sign in again.", color = MaterialTheme.colorScheme.error)
        }
        OutlinedTextField(
            value = backendUrl, onValueChange = { backendUrl = it },
            label = { Text("Cloud AI backend URL") }, modifier = Modifier.fillMaxWidth(), singleLine = true
        )
        OutlinedButton(
            onClick = {
                prefs.edit().putString("backend_url", backendUrl.trim().trimEnd('/')).apply()
                status = "Backend URL saved on this phone."
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Save backend URL") }

        OutlinedTextField(
            value = niche, onValueChange = { niche = it },
            label = { Text("Channel niche") }, modifier = Modifier.fillMaxWidth(), singleLine = true
        )
        OutlinedTextField(
            value = topic, onValueChange = { topic = it },
            label = { Text("Topic to research / create") }, modifier = Modifier.fillMaxWidth(),
            minLines = 2
        )
        Text("Language", style = MaterialTheme.typography.titleSmall)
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
        Text("Video format", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = format == "short", onClick = { format = "short"; if (duration.toIntOrNull() == null || duration.toInt() > 180) duration = "45" }, label = { Text("Short") })
            FilterChip(selected = format == "long", onClick = { format = "long"; if (duration.toIntOrNull() == null || duration.toInt() < 181) duration = "480" }, label = { Text("Long video") })
        }
        OutlinedTextField(
            value = duration, onValueChange = { duration = it.filter(Char::isDigit).take(4) },
            label = { Text("Duration in seconds") }, modifier = Modifier.fillMaxWidth(), singleLine = true
        )
        Button(
            onClick = {
                scope.launch {
                    busy = true
                    status = "Google News headlines aur AI topic ideas research ho rahe hain..."
                    try {
                        val payload = JSONObject().put("niche", niche).put("query", topic.ifBlank { niche }).put("language", language)
                        val reply = withContext(Dispatchers.IO) { callAiApi(backendUrl, "/api/research", token, payload) }
                        val json = JSONObject(reply.body)
                        if (reply.code !in 200..299) error(json.optString("error", "Research failed (HTTP ${reply.code})."))
                        val research = json.optJSONObject("research") ?: JSONObject()
                        sourceItems = json.optJSONArray("sources") ?: JSONArray()
                        researchText = research.toString(2)
                        status = "Research complete. ${sourceItems.length()} source headlines found."
                    } catch (e: Exception) {
                        status = e.message ?: "Research request failed."
                    } finally { busy = false }
                }
            },
            enabled = !busy && token.isNotBlank() && niche.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (busy) "Working..." else "1. Research topics") }

        if (researchText.isNotBlank()) {
            Text("Research results", style = MaterialTheme.typography.titleLarge)
            Text(researchText, style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = { copyText("Research", researchText) }) { Text("Copy research") }
        }

        Button(
            onClick = {
                scope.launch {
                    busy = true
                    status = "Gemini script, SEO aur scene-by-scene video plan bana raha hai..."
                    try {
                        val seconds = duration.toIntOrNull() ?: if (format == "short") 45 else 480
                        val safeDuration = seconds.coerceIn(15, 3600)
                        val payload = JSONObject()
                            .put("topic", topic)
                            .put("niche", niche)
                            .put("contentType", format)
                            .put("language", language)
                            .put("durationSeconds", safeDuration)
                            .put("researchSources", sourceItems)
                        val reply = withContext(Dispatchers.IO) { callAiApi(backendUrl, "/api/generate", token, payload) }
                        val json = JSONObject(reply.body)
                        if (reply.code !in 200..299) error(json.optString("error", "Generation failed (HTTP ${reply.code})."))
                        result = json
                        status = "Draft package saved to your private cloud library. Not published."
                    } catch (e: Exception) {
                        status = e.message ?: "Generation failed."
                    } finally { busy = false }
                }
            },
            enabled = !busy && token.isNotBlank() && topic.isNotBlank() && niche.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (busy) "Generating..." else "2. Generate complete video package") }

        result?.let { response ->
            val job = response.optJSONObject("job") ?: JSONObject()
            val production = response.optJSONObject("production") ?: JSONObject()
            val title = job.optString("title")
            val script = job.optString("script")
            val description = job.optString("description")
            val tags = job.optJSONArray("tags")?.let { arr -> (0 until arr.length()).joinToString(", ") { arr.optString(it) } }.orEmpty()
            val scenes = production.optJSONArray("scenes") ?: job.optJSONArray("scenes") ?: JSONArray()
            Text("Generated draft • Not published", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            val draftId = job.optString("id")
            Text("Draft ID: $draftId", style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = { copyText("Draft ID", draftId) }, enabled = draftId.isNotBlank()) { Text("Copy draft ID for approval") }
            Text("SEO title", style = MaterialTheme.typography.titleMedium)
            Text(title)
            OutlinedButton(onClick = { copyText("YouTube title", title) }) { Text("Copy title") }
            Text("Hook", style = MaterialTheme.typography.titleMedium)
            Text(job.optString("hook"))
            Text("Full script / voiceover", style = MaterialTheme.typography.titleMedium)
            Text(script)
            OutlinedButton(onClick = { copyText("Video script", script) }) { Text("Copy script") }
            Text("Description", style = MaterialTheme.typography.titleMedium)
            Text(description)
            OutlinedButton(onClick = { copyText("YouTube description", description) }) { Text("Copy description") }
            Text("SEO tags", style = MaterialTheme.typography.titleMedium)
            Text(tags)
            Text("Thumbnail prompt", style = MaterialTheme.typography.titleMedium)
            Text(job.optString("thumbnail_prompt"))
            Text("Video scenes (${scenes.length()})", style = MaterialTheme.typography.titleMedium)
            for (i in 0 until scenes.length()) {
                val scene = scenes.optJSONObject(i) ?: JSONObject()
                Text("Scene ${scene.optString("scene_number", (i + 1).toString())} • ${scene.optString("duration_seconds")} sec")
                Text(scene.optString("narration"))
                Text("Visual: ${scene.optString("visual_direction")}", style = MaterialTheme.typography.bodySmall)
                Text("Search: ${scene.optString("stock_search_terms")}", style = MaterialTheme.typography.bodySmall)
            }
            Text("Fact-check notes", style = MaterialTheme.typography.titleMedium)
            Text(production.optJSONArray("factCheckNotes")?.toString(2) ?: "No additional notes.")
        }
        Text(status, color = MaterialTheme.colorScheme.primary)
        Text("This module creates researched drafts and production plans. Cloud MP4 rendering and YouTube publishing are handled in later implementation steps; no video is published automatically.", style = MaterialTheme.typography.bodySmall)
    }
}
