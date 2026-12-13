package com.earnwithskills.youtubeautomate

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private const val YT_BACKEND = "https://youtube-automate-ai-backend.vercel.app"

class YouTubeConnectActivity : ComponentActivity() {
    private lateinit var accessToken: String
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        accessToken = SecureSessionStore(this).get("jwt").orEmpty()
        setContent {
            MaterialTheme {
                YouTubeConnectScreen(
                    token = accessToken,
                    callbackUri = intent?.data,
                    onOpenBrowser = { url -> startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) },
                    onBack = { finish() }
                )
            }
        }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        recreate()
    }
}

private data class YtHttpReply(val code: Int, val body: String)

private fun youtubeRequest(path: String, token: String, payload: JSONObject? = null): YtHttpReply {
    val connection = (URL(YT_BACKEND + path).openConnection() as HttpURLConnection).apply {
        requestMethod = if (payload == null) "GET" else "POST"
        connectTimeout = 20000
        readTimeout = 60000
        setRequestProperty("Accept", "application/json")
        setRequestProperty("Authorization", "Bearer $token")
        if (payload != null) {
            setRequestProperty("Content-Type", "application/json")
            doOutput = true
        }
    }
    try {
        if (payload != null) connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        return YtHttpReply(code, stream?.bufferedReader()?.use { it.readText() }.orEmpty())
    } finally { connection.disconnect() }
}

@Composable
private fun YouTubeConnectScreen(
    token: String,
    callbackUri: Uri?,
    onOpenBrowser: (String) -> Unit,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("Connect your YouTube channel. Publishing is always approval-gated.") }
    var busy by remember { mutableStateOf(false) }
    var channel by remember { mutableStateOf("") }
    var jobId by remember { mutableStateOf("") }
    var scheduledAt by remember { mutableStateOf("") }

    LaunchedEffect(callbackUri, token) {
        val uri = callbackUri ?: return@LaunchedEffect
        if (uri.scheme == "youtubeautomate" && uri.host == "oauth") {
            val error = uri.getQueryParameter("error")
            val code = uri.getQueryParameter("code")
            val state = uri.getQueryParameter("state")
            if (!error.isNullOrBlank()) status = "Google OAuth cancelled: $error"
            else if (!code.isNullOrBlank() && !state.isNullOrBlank() && token.isNotBlank()) {
                busy = true
                try {
                    val reply = withContext(Dispatchers.IO) {
                        youtubeRequest("/api/youtube-complete", token, JSONObject().put("code", code).put("state", state))
                    }
                    val json = JSONObject(reply.body)
                    if (reply.code !in 200..299) error(json.optString("error", "YouTube connection failed."))
                    channel = json.optString("channelTitle")
                    status = "Connected successfully: $channel"
                } catch (e: Exception) { status = e.message ?: "YouTube connection failed." }
                finally { busy = false }
            }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("YouTube Channel", style = MaterialTheme.typography.headlineSmall)
            TextButton(onClick = onBack) { Text("Back") }
        }
        Text("Connect with Google OAuth. Never enter your Google password in this app.")
        Button(
            onClick = {
                scope.launch {
                    busy = true
                    try {
                        val reply = withContext(Dispatchers.IO) { youtubeRequest("/api/youtube-authorize", token, JSONObject()) }
                        val json = JSONObject(reply.body)
                        if (reply.code !in 200..299) error(json.optString("error", "Could not start OAuth."))
                        onOpenBrowser(json.getString("authorizationUrl"))
                        status = "Google consent page opened. Approve YouTube access, then return to this app."
                    } catch (e: Exception) { status = e.message ?: "OAuth start failed." }
                    finally { busy = false }
                }
            },
            enabled = !busy && token.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (busy) "Please wait..." else "Connect YouTube channel") }

        OutlinedButton(
            onClick = {
                scope.launch {
                    busy = true
                    try {
                        val reply = withContext(Dispatchers.IO) { youtubeRequest("/api/youtube-status", token) }
                        val json = JSONObject(reply.body)
                        if (reply.code !in 200..299) error(json.optString("error", "Status check failed."))
                        val account = json.optJSONObject("account")
                        channel = account?.optString("channel_title").orEmpty()
                        status = if (json.optBoolean("connected")) "Connected: $channel" else "No YouTube channel connected yet."
                    } catch (e: Exception) { status = e.message ?: "Status check failed." }
                    finally { busy = false }
                }
            },
            enabled = !busy && token.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) { Text("Check connection") }

        Divider()
        Text("Approval and scheduling", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(
            value = jobId, onValueChange = { jobId = it.trim() },
            label = { Text("Draft job ID") }, modifier = Modifier.fillMaxWidth(), singleLine = true
        )
        Button(
            onClick = {
                scope.launch {
                    busy = true
                    try {
                        val reply = withContext(Dispatchers.IO) {
                            youtubeRequest("/api/youtube-approve", token, JSONObject().put("jobId", jobId))
                        }
                        val json = JSONObject(reply.body)
                        if (reply.code !in 200..299) error(json.optString("error", "Approval failed."))
                        status = "Draft approved. It is not published yet."
                    } catch (e: Exception) { status = e.message ?: "Approval failed." }
                    finally { busy = false }
                }
            },
            enabled = !busy && token.isNotBlank() && jobId.matches(Regex("(?i)^[0-9a-f-]{36}$")),
            modifier = Modifier.fillMaxWidth()
        ) { Text("Approve draft") }

        OutlinedTextField(
            value = scheduledAt, onValueChange = { scheduledAt = it },
            label = { Text("Schedule time (ISO 8601, e.g. 2027-01-01T13:00:00Z)") },
            modifier = Modifier.fillMaxWidth(), singleLine = true
        )
        OutlinedButton(
            onClick = {
                scope.launch {
                    busy = true
                    try {
                        val reply = withContext(Dispatchers.IO) {
                            youtubeRequest("/api/youtube-schedule", token, JSONObject().put("jobId", jobId).put("scheduledAt", scheduledAt))
                        }
                        val json = JSONObject(reply.body)
                        if (reply.code !in 200..299) error(json.optString("error", "Schedule failed."))
                        status = "Schedule saved. Automatic publishing still needs the cloud render and publisher worker."
                    } catch (e: Exception) { status = e.message ?: "Schedule failed." }
                    finally { busy = false }
                }
            },
            enabled = !busy && token.isNotBlank() && jobId.matches(Regex("(?i)^[0-9a-f-]{36}$")) && scheduledAt.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) { Text("Schedule approved draft") }

        Text(status, color = MaterialTheme.colorScheme.primary)
        Text(
            "Safety: connecting the channel does not publish anything. A draft must be explicitly approved. Scheduled publishing is not active until the MP4 render and upload worker is configured.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}
