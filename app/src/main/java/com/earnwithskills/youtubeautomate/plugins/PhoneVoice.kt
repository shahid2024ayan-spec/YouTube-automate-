package com.earnwithskills.youtubeautomate.plugins

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.earnwithskills.youtubeautomate.agent.Scene
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** Free and unlimited voiceover from the phone's own text-to-speech engine. */
class PhoneVoice(private val context: Context) : VoicePlugin {
    override suspend fun speak(scenes: List<Scene>, language: String, dir: File): List<File> = withContext(Dispatchers.Main) {
        val ready = CompletableDeferred<Int>()
        val tts = TextToSpeech(context) { ready.complete(it) }
        try {
            check(withTimeout(20_000) { ready.await() } == TextToSpeech.SUCCESS) { "Phone ka Text-to-Speech start nahi hua." }
            val locale = if (language == "English") Locale.US else Locale("ur", "PK")
            check(tts.setLanguage(locale) >= TextToSpeech.LANG_AVAILABLE) {
                "${locale.displayName} awaaz phone mein nahi hai. Settings > Text-to-speech > Google engine > voice data install karein."
            }
            val waiting = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String) {}
                override fun onDone(id: String) { waiting[id]?.complete(true) }
                @Deprecated("Deprecated in Java")
                override fun onError(id: String) { waiting[id]?.complete(false) }
            })
            scenes.mapIndexed { i, scene ->
                val file = File(dir, "voice$i.wav")
                val done = CompletableDeferred<Boolean>()
                waiting["s$i"] = done
                val queued = tts.synthesizeToFile(scene.narration, null, file, "s$i")
                check(queued == TextToSpeech.SUCCESS && withTimeout(120_000) { done.await() }) {
                    "Scene ${i + 1} ki awaaz nahi bani."
                }
                file
            }
        } finally {
            tts.shutdown()
        }
    }
}
