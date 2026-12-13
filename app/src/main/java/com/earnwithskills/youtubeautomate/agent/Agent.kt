package com.earnwithskills.youtubeautomate.agent

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.earnwithskills.youtubeautomate.plugins.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

data class AgentInput(
    val topicAreas: String,
    val language: String,
    val isShort: Boolean,
    val seconds: Int,
    val ownAngle: String
)

/** Runs the plugins in order. Lives outside the screen so a rotation does not stop a job. */
object Agent {
    var status by mutableStateOf("Tayyar.")
        private set
    var busy by mutableStateOf(false)
        private set
    var draft by mutableStateOf<Draft?>(null)
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun restore(context: Context) {
        if (draft == null) draft = DraftStore(context).load()
    }

    fun say(message: String) { status = message }

    private fun job(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status = "Masla: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                busy = false
            }
        }
    }

    fun create(context: Context, input: AgentInput, youTubeToken: String?) = job {
        val app = context.applicationContext
        val vault = KeyVault(app)
        val store = DraftStore(app)
        val geminiKey = vault.get("gemini")
        check(geminiKey.isNotBlank()) { "Pehle Gemini API key save karein." }

        var notes = ""
        var warning = ""
        if (youTubeToken != null) {
            status = "1/4 YouTube par research ho rahi hai..."
            val areas = input.topicAreas.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            notes = runCatching { YouTubeResearch().research(areas, youTubeToken) }.getOrElse {
                warning = " (Research fail hui: ${it.message})"
                ""
            }
        } else {
            warning = " (YouTube connected nahi, is liye live research nahi hui.)"
        }

        status = "2/4 Niche select aur script likhi ja rahi hai..."
        val written = GeminiScript(geminiKey) { status = it }.write(
            ScriptRequest(notes, input.topicAreas, input.language, input.isShort, input.seconds, input.ownAngle, store.history())
        )
        val withCredit = if (vault.get("pexels").isBlank()) written
            else written.copy(description = written.description + "\n\nPhotos: Pexels")
        store.save(withCredit)
        draft = withCredit
        store.remember(withCredit.title)

        render(app, withCredit)
        status = "Video tayyar hai. Dekh kar approve karein.$warning"
    }

    fun rerender(context: Context, edited: Draft) = job {
        render(context.applicationContext, edited)
        status = "Nayi video tayyar hai."
    }

    private suspend fun render(app: Context, source: Draft) {
        val store = DraftStore(app)
        val pending = source.copy(videoPath = "")
        store.save(pending)
        draft = pending

        val work = File(app.cacheDir, "work").apply { deleteRecursively(); mkdirs() }
        val (width, height) = if (source.isShort) 720 to 1280 else 1280 to 720
        status = "3/4 Awaaz aur visuals ban rahe hain..."
        val audio = PhoneVoice(app).speak(source.scenes, source.language, work)
        val frames = PexelsVisuals(KeyVault(app).get("pexels")).frames(source.scenes, width, height, work)
        status = "4/4 Video render ho rahi hai..."
        val output = Media3Video(app).render(frames, audio, File(app.filesDir, "video_${System.currentTimeMillis()}.mp4"))
        app.filesDir.listFiles { f -> f.name.startsWith("video_") && f != output }?.forEach { it.delete() }

        val finished = source.copy(videoPath = output.absolutePath)
        store.save(finished)
        draft = finished
        work.deleteRecursively()
    }

    fun approve(context: Context, approved: Draft, options: UploadOptions, token: String) = job {
        status = "YouTube par upload ho rahi hai..."
        val id = YouTubeUpload().upload(approved, options, token)
        discard(context)
        status = "Upload ho gayi (${options.privacy}): https://youtu.be/$id"
    }

    fun discard(context: Context) {
        draft?.videoPath?.takeIf { it.isNotBlank() }?.let { File(it).delete() }
        DraftStore(context.applicationContext).clear()
        draft = null
        status = "Draft hata diya."
    }
}
