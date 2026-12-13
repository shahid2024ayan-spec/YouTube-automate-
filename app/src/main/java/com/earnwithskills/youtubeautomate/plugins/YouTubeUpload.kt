package com.earnwithskills.youtubeautomate.plugins

import com.earnwithskills.youtubeautomate.agent.Draft
import com.earnwithskills.youtubeautomate.agent.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Resumable upload through the official YouTube Data API. Called only from the Approve button. */
class YouTubeUpload : UploadPlugin {
    override suspend fun upload(draft: Draft, options: UploadOptions, accessToken: String): String =
        withContext(Dispatchers.IO) {
            val video = File(draft.videoPath)
            check(video.length() > 0) { "Video file nahi mili. Dobara banayein." }
            val tags = mutableListOf<String>()
            var tagLength = 0
            for (tag in draft.tags) {
                tagLength += tag.length + 3
                if (tagLength > 450) break
                tags += tag.replace("<", "").replace(">", "")
            }
            val metadata = JSONObject()
                .put("snippet", JSONObject()
                    .put("title", draft.title.replace("<", "").replace(">", "").take(100))
                    .put("description", draft.description.replace("<", "").replace(">", "").take(4500))
                    .put("tags", JSONArray(tags))
                    .put("categoryId", "22"))
                .put("status", JSONObject()
                    .put("privacyStatus", options.privacy)
                    .put("selfDeclaredMadeForKids", options.madeForKids)
                    .put("containsSyntheticMedia", options.syntheticMedia))
                .toString().toByteArray()

            val start = Http.open(
                "https://www.googleapis.com/upload/youtube/v3/videos?uploadType=resumable&part=snippet,status",
                mapOf(
                    "Authorization" to "Bearer $accessToken",
                    "Content-Type" to "application/json; charset=utf-8",
                    "X-Upload-Content-Type" to "video/mp4",
                    "X-Upload-Content-Length" to video.length().toString()
                )
            )
            start.requestMethod = "POST"
            start.doOutput = true
            start.outputStream.use { it.write(metadata) }
            if (start.responseCode !in 200..299) throw Http.error(start)
            val session = checkNotNull(start.getHeaderField("Location")) { "Upload session nahi mila." }

            val put = Http.open(session, mapOf("Content-Type" to "video/mp4"))
            put.requestMethod = "PUT"
            put.doOutput = true
            put.setFixedLengthStreamingMode(video.length())
            put.outputStream.use { out -> video.inputStream().use { it.copyTo(out) } }
            if (put.responseCode !in 200..299) throw Http.error(put)
            JSONObject(put.inputStream.bufferedReader().readText()).getString("id")
        }
}
