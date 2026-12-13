package com.earnwithskills.youtubeautomate.agent

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.earnwithskills.youtubeautomate.MainActivity
import com.earnwithskills.youtubeautomate.plugins.UploadOptions
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope

class AgentActivity : ComponentActivity() {
    private var onToken: ((String?) -> Unit)? = null

    private val consent = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val token = runCatching {
            Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(result.data).accessToken
        }.onFailure { Agent.say("YouTube permission nahi mili: ${it.message}") }.getOrNull()
        onToken?.invoke(token)
        onToken = null
    }

    /** Gets a fresh YouTube token. Google's own screen is shown only when interactive is true. */
    private fun withToken(interactive: Boolean, done: (String?) -> Unit) {
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(
                Scope("https://www.googleapis.com/auth/youtube.upload"),
                Scope("https://www.googleapis.com/auth/youtube.readonly")
            ))
            .build()
        Identity.getAuthorizationClient(this).authorize(request)
            .addOnSuccessListener { result ->
                val pending = result.pendingIntent
                if (!result.hasResolution()) done(result.accessToken)
                else if (interactive && pending != null) {
                    onToken = done
                    consent.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                } else done(null)
            }
            .addOnFailureListener {
                if (interactive) Agent.say("YouTube connect nahi hua: ${it.message}")
                done(null)
            }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Agent.restore(applicationContext)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) { Screen() }
            }
        }
    }

    @Composable
    private fun Screen() {
        val vault = remember { KeyVault(applicationContext) }
        val saved = remember { getSharedPreferences("creator_settings", Context.MODE_PRIVATE) }
        var gemini by remember { mutableStateOf(vault.get("gemini")) }
        var pexels by remember { mutableStateOf(vault.get("pexels")) }
        var areas by remember {
            mutableStateOf(saved.getString("niche", null) ?: "AI tools, science facts, history mysteries, productivity, space")
        }
        var angle by remember { mutableStateOf("") }
        var language by remember { mutableStateOf(saved.getString("language", "English") ?: "English") }
        var isShort by remember { mutableStateOf(true) }

        LaunchedEffect(Agent.busy) {
            if (Agent.busy) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }

        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("YouTube AI Agent", style = MaterialTheme.typography.headlineMedium)
            Text(Agent.status, color = MaterialTheme.colorScheme.primary)
            if (Agent.busy) LinearProgressIndicator(Modifier.fillMaxWidth())

            Text("1. Free keys", style = MaterialTheme.typography.titleMedium)
            SecretField("Gemini API key (zaroori)", gemini) { gemini = it }
            SecretField("Pexels API key (photos ke liye)", pexels) { pexels = it }
            Button(onClick = {
                vault.put("gemini", gemini)
                vault.put("pexels", pexels)
                Agent.say("Keys phone par save ho gayin.")
            }) { Text("Save keys") }
            OutlinedButton(onClick = {
                withToken(true) { if (it != null) Agent.say("YouTube connected.") }
            }) { Text("Connect YouTube channel") }

            Text("2. Video banayein", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(areas, { areas = it }, Modifier.fillMaxWidth(), label = { Text("Topic areas (comma se alag)") })
            OutlinedTextField(angle, { angle = it }, Modifier.fillMaxWidth(), label = { Text("Aap ki apni raaye / angle (optional)") })
            Chips(listOf("English", "Urdu", "Roman Urdu", "English + Urdu"), language) { language = it }
            Chips(listOf("Short (45s)", "Long (3 min)"), if (isShort) "Short (45s)" else "Long (3 min)") {
                isShort = it.startsWith("Short")
            }
            Button(
                enabled = !Agent.busy && areas.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val input = AgentInput(areas, language, isShort, if (isShort) 45 else 180, angle)
                    withToken(false) { Agent.create(applicationContext, input, it) }
                }
            ) { Text("Research + Script + Video") }

            Agent.draft?.let { Review(it) }

            TextButton(onClick = { startActivity(Intent(this@AgentActivity, MainActivity::class.java)) }) {
                Text("Cloud account aur settings (purani screen)")
            }
        }
    }

    @Composable
    private fun Review(draft: Draft) {
        var title by remember(draft) { mutableStateOf(draft.title) }
        var description by remember(draft) { mutableStateOf(draft.description) }
        var lines by remember(draft) { mutableStateOf(draft.scenes.map { it.narration }) }
        var captions by remember(draft) { mutableStateOf(draft.scenes.map { it.caption }) }
        var privacy by remember { mutableStateOf("private") }
        var kids by remember { mutableStateOf(false) }
        var synthetic by remember { mutableStateOf(false) }

        fun edited() = draft.copy(
            title = title.take(100),
            description = description,
            scenes = draft.scenes.mapIndexed { i, s -> s.copy(narration = lines[i], caption = captions[i]) }
        )
        val scriptChanged = draft.scenes.map { it.narration } != lines || draft.scenes.map { it.caption } != captions

        HorizontalDivider()
        Text("3. Review aur approval", style = MaterialTheme.typography.titleMedium)
        Text("Niche: ${draft.niche}\n${draft.whyNiche}")

        if (draft.videoPath.isNotBlank()) {
            key(draft.videoPath) {
                AndroidView(
                    modifier = Modifier.fillMaxWidth().height(if (draft.isShort) 420.dp else 220.dp),
                    factory = { context ->
                        VideoView(context).apply {
                            setVideoPath(draft.videoPath)
                            setMediaController(MediaController(context).also { it.setAnchorView(this) })
                            setOnPreparedListener { seekTo(1) }
                        }
                    }
                )
            }
        }

        OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Title") })
        OutlinedTextField(description, { description = it }, Modifier.fillMaxWidth(), label = { Text("Description") })
        lines.forEachIndexed { i, line ->
            OutlinedTextField(line, { new -> lines = lines.toMutableList().also { it[i] = new } },
                Modifier.fillMaxWidth(), label = { Text("Scene ${i + 1} awaaz") })
            OutlinedTextField(captions[i], { new -> captions = captions.toMutableList().also { it[i] = new } },
                Modifier.fillMaxWidth(), label = { Text("Scene ${i + 1} caption") })
        }
        OutlinedButton(enabled = !Agent.busy, onClick = { Agent.rerender(applicationContext, edited()) }) {
            Text("Dobara video banayein")
        }

        Chips(listOf("private", "unlisted", "public"), privacy) { privacy = it }
        Check("Made for kids", kids) { kids = it }
        Check("Realistic AI / altered content hai", synthetic) { synthetic = it }

        Button(
            enabled = !Agent.busy && draft.videoPath.isNotBlank() && !scriptChanged && title.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                val approved = edited()
                val options = UploadOptions(privacy, kids, synthetic)
                withToken(true) { token ->
                    if (token != null) Agent.approve(applicationContext, approved, options, token)
                }
            }
        ) { Text("Approve aur upload") }
        if (scriptChanged) Text("Script badli hai. Pehle dobara video banayein.")
        OutlinedButton(enabled = !Agent.busy, onClick = { Agent.discard(applicationContext) }) { Text("Reject") }
    }

    @Composable
    private fun SecretField(label: String, value: String, onChange: (String) -> Unit) =
        OutlinedTextField(value, onChange, Modifier.fillMaxWidth(), label = { Text(label) },
            visualTransformation = PasswordVisualTransformation(), singleLine = true)

    @Composable
    private fun Chips(options: List<String>, selected: String, onSelect: (String) -> Unit) {
        Column {
            options.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { FilterChip(selected = it == selected, onClick = { onSelect(it) }, label = { Text(it) }) }
                }
            }
        }
    }

    @Composable
    private fun Check(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(value, onChange)
            Text(label)
        }
    }
}
