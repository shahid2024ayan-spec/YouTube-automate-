package com.earnwithskills.youtubeautomate.plugins

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Renders the MP4 on the phone with Android's Media3 Transformer. No server, no cost. */
class Media3Video(private val context: Context) : VideoPlugin {
    override suspend fun render(frames: List<File>, audio: List<File>, output: File): File {
        require(frames.size == audio.size && frames.isNotEmpty())
        val durationsMs = withContext(Dispatchers.IO) { audio.map { durationMs(it) } }
        val pictures = frames.mapIndexed { i, file ->
            val item = MediaItem.Builder().setUri(Uri.fromFile(file)).setImageDurationMs(durationsMs[i]).build()
            EditedMediaItem.Builder(item).setDurationUs(durationsMs[i] * 1000).setFrameRate(30).build()
        }
        val voices = audio.map { EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(it))).build() }
        val composition = Composition.Builder(
            listOf(EditedMediaItemSequence(pictures), EditedMediaItemSequence(voices))
        ).build()
        output.delete()

        return withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { continuation ->
                val transformer = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            continuation.resume(output)
                        }

                        override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                            continuation.resumeWithException(IllegalStateException("Video render fail: ${exportException.message}", exportException))
                        }
                    })
                    .build()
                transformer.start(composition, output.absolutePath)
            }
        }
    }

    private fun durationMs(file: File): Long {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            return requireNotNull(ms?.takeIf { it > 0 }) { "Awaaz ki file khali hai." }
        } finally {
            retriever.release()
        }
    }
}
