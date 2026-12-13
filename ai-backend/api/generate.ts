import type { VercelRequest, VercelResponse } from "@vercel/node";
import { askGemini, authenticate, handleError, saveRow, send } from "./_lib";

const allowedLanguages = ["English", "Urdu", "Roman Urdu", "English + Urdu"];

export default async function handler(req: VercelRequest, res: VercelResponse) {
  if (req.method !== "POST") return send(res, 405, { error: "Method not allowed" });
  try {
    const { token, userId } = await authenticate(req);
    const body = typeof req.body === "string" ? JSON.parse(req.body) : req.body || {};
    const topic = String(body.topic || "").trim();
    const contentType = body.contentType === "long" ? "long" : "short";
    const language = String(body.language || "English + Urdu");
    const duration = Number(body.durationSeconds || (contentType === "short" ? 45 : 480));
    const niche = String(body.niche || "").trim().slice(0, 180);
    const researchSources = Array.isArray(body.researchSources) ? body.researchSources.slice(0, 12) : [];

    if (!topic || topic.length > 300) return send(res, 400, { error: "Topic is required (maximum 300 characters)." });
    if (!allowedLanguages.includes(language)) return send(res, 400, { error: "Unsupported language." });
    if (!Number.isInteger(duration) || duration < 15 || duration > 3600) {
      return send(res, 400, { error: "Duration must be between 15 and 3600 seconds." });
    }

    const system = `You are a professional bilingual YouTube producer: researcher, scriptwriter, video director and SEO editor. Return ONLY valid JSON with these keys:
title (string), hook (string), script (string), description (string), tags (array of 8-15 strings), hashtags (array of 5-10 strings), thumbnail_prompt (string), outline (array of strings), scenes (array of objects with scene_number, duration_seconds, narration, visual_direction, stock_search_terms, on_screen_text), captions (array of objects with start_seconds, end_seconds, text), fact_check_notes (array of strings), voiceover_direction (string), editing_notes (array of strings).
Write naturally in the requested language. For English + Urdu, use a natural bilingual mix that sounds spoken, not a mechanical line-by-line translation. Fit the script to the target duration and format. Make every scene practical for a cloud video editor using licensed stock footage, generated graphics or user-owned media. Never claim to have generated actual footage or an MP4. Never invent statistics, quotations or sources. Put uncertain factual claims in fact_check_notes. Do not imitate a living creator's style. Avoid repetitive templates and clickbait. The result must add original educational or entertainment value.`;
    const prompt = `Create a complete YouTube ${contentType === "short" ? "Short" : "long-form video"} production package.
Channel niche: ${niche || "General"}.
Topic: ${topic}.
Language: ${language}.
Target duration: ${duration} seconds.
Audience: general viewers interested in the topic.
Research source material (may be empty): ${JSON.stringify(researchSources)}
Requirements: provide a compelling first 2-3 seconds, a coherent beginning-middle-end, scene timings that add up approximately to target duration, concise on-screen captions, SEO metadata and a thumbnail prompt. For Shorts, vertical 9:16 framing. For long-form, 16:9 framing. Keep descriptions accurate and include relevant keywords naturally. Return JSON only.`;

    const result: any = await askGemini(system, prompt);
    const tags = Array.isArray(result.tags) ? result.tags.slice(0, 15).map((v: unknown) => String(v).slice(0, 60)) : [];
    const hashtags = Array.isArray(result.hashtags) ? result.hashtags.slice(0, 12).map((v: unknown) => String(v).replace(/^#/, "").slice(0, 50)) : [];
    const job = await saveRow("ai_content_jobs", {
      user_id: userId,
      content_type: contentType,
      topic,
      language,
      target_duration_seconds: duration,
      status: "draft",
      idea: String(result.hook || topic),
      hook: String(result.hook || ""),
      script: String(result.script || ""),
      title: String(result.title || ""),
      description: String(result.description || ""),
      tags,
      hashtags,
      thumbnail_prompt: String(result.thumbnail_prompt || ""),
      outline: Array.isArray(result.outline) ? result.outline : [],
      scenes: Array.isArray(result.scenes) ? result.scenes : [],
      captions: Array.isArray(result.captions) ? result.captions : [],
      research_sources: researchSources,
      provider: "gemini",
      updated_at: new Date().toISOString()
    }, token);

    return send(res, 200, {
      job,
      production: {
        scenes: Array.isArray(result.scenes) ? result.scenes : [],
        captions: Array.isArray(result.captions) ? result.captions : [],
        factCheckNotes: Array.isArray(result.fact_check_notes) ? result.fact_check_notes : [],
        voiceoverDirection: String(result.voiceover_direction || ""),
        editingNotes: Array.isArray(result.editing_notes) ? result.editing_notes : []
      },
      model: process.env.GEMINI_MODEL || "gemini-2.5-flash",
      status: "draft"
    });
  } catch (error: any) {
    return handleError(res, error);
  }
}
