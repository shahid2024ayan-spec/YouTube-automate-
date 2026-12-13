package com.earnwithskills.youtubeautomate.plugins

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.earnwithskills.youtubeautomate.agent.Http
import com.earnwithskills.youtubeautomate.agent.Scene
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URLEncoder

/** One captioned picture per scene. Without a Pexels key the background is a plain colour. */
class PexelsVisuals(private val apiKey: String) : VisualPlugin {
    private val colours = intArrayOf(0xFF1E3A5F.toInt(), 0xFF4A1D5C.toInt(), 0xFF14532D.toInt(), 0xFF7C2D12.toInt())

    override suspend fun frames(scenes: List<Scene>, width: Int, height: Int, dir: File): List<File> =
        withContext(Dispatchers.IO) {
            scenes.mapIndexed { i, scene ->
                val frame = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(frame)
                canvas.drawColor(colours[i % colours.size])
                photo(scene.imageQuery, width > height, i)?.let { cover(canvas, it, width, height) }
                caption(canvas, scene.caption, width, height)
                val file = File(dir, "frame$i.jpg")
                file.outputStream().use { frame.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                frame.recycle()
                file
            }
        }

    private fun photo(query: String, landscape: Boolean, index: Int): Bitmap? {
        if (apiKey.isBlank() || query.isBlank()) return null
        return runCatching {
            val q = URLEncoder.encode(query, "UTF-8")
            val shape = if (landscape) "landscape" else "portrait"
            val photos = Http.json(
                "https://api.pexels.com/v1/search?query=$q&orientation=$shape&per_page=8",
                mapOf("Authorization" to apiKey)
            ).getJSONArray("photos")
            val src = photos.getJSONObject(index % photos.length()).getJSONObject("src")
            val bytes = Http.bytes(src.getString(if (landscape) "landscape" else "portrait"))
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }

    private fun cover(canvas: Canvas, image: Bitmap, width: Int, height: Int) {
        val scale = maxOf(width / image.width.toFloat(), height / image.height.toFloat())
        val w = (width / scale).toInt()
        val h = (height / scale).toInt()
        val left = (image.width - w) / 2
        val top = (image.height - h) / 2
        canvas.drawBitmap(image, Rect(left, top, left + w, top + h), Rect(0, 0, width, height), Paint(Paint.FILTER_BITMAP_FLAG))
        image.recycle()
    }

    private fun caption(canvas: Canvas, text: String, width: Int, height: Int) {
        if (text.isBlank()) return
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = minOf(width, height) / 13f
            isFakeBoldText = true
        }
        val textWidth = (width * 0.84f).toInt()
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, textWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.15f)
            .build()
        val left = (width - textWidth) / 2f
        val top = height * 0.68f - layout.height / 2f
        val box = RectF(left - 24, top - 24, left + textWidth + 24, top + layout.height + 24)
        canvas.drawRoundRect(box, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xB0000000.toInt() })
        canvas.save()
        canvas.translate(left, top)
        layout.draw(canvas)
        canvas.restore()
    }
}
