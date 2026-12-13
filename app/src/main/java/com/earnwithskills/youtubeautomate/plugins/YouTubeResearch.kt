package com.earnwithskills.youtubeautomate.plugins

import com.earnwithskills.youtubeautomate.agent.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Looks at the most viewed videos of the last 7 days in each topic area. */
class YouTubeResearch : ResearchPlugin {
    private val api = "https://www.googleapis.com/youtube/v3"

    override suspend fun research(topicAreas: List<String>, accessToken: String): String = withContext(Dispatchers.IO) {
        val auth = mapOf("Authorization" to "Bearer $accessToken")
        val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        format.timeZone = TimeZone.getTimeZone("UTC")
        val since = format.format(Date(System.currentTimeMillis() - 7L * 24 * 3600 * 1000))

        // search.list has its own small daily quota, so at most 5 areas per run.
        topicAreas.take(5).joinToString("\n\n") { area ->
            val q = URLEncoder.encode(area, "UTF-8")
            val search = Http.json("$api/search?part=id&type=video&order=viewCount&maxResults=10&publishedAfter=$since&q=$q", auth)
            val items = search.getJSONArray("items")
            val ids = (0 until items.length()).map { items.getJSONObject(it).getJSONObject("id").getString("videoId") }
            if (ids.isEmpty()) return@joinToString "AREA: $area\nNo videos found."
            val videos = Http.json("$api/videos?part=snippet,statistics&id=${ids.joinToString(",")}", auth).getJSONArray("items")
            val rows = (0 until videos.length()).map {
                val v = videos.getJSONObject(it)
                val views = v.getJSONObject("statistics").optString("viewCount", "0").toLongOrNull() ?: 0L
                views to v.getJSONObject("snippet").getString("title")
            }.sortedByDescending { it.first }
            val median = rows.getOrNull(rows.size / 2)?.first ?: 0L
            "AREA: $area (median views this week: $median)\n" +
                rows.take(6).joinToString("\n") { "- ${it.first} views: ${it.second.take(100)}" }
        }
    }
}
