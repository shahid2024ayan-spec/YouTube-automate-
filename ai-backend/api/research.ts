import type { VercelRequest, VercelResponse } from "@vercel/node";
import { askGemini, authenticate, handleError, parseRss, saveRow, send } from "./_lib";

export default async function handler(req: VercelRequest, res: VercelResponse) {
  if (req.method !== "POST") return send(res, 405, { error: "Method not allowed" });
  try {
    const { token, userId } = await authenticate(req);
    const body = typeof req.body === "string" ? JSON.parse(req.body) : req.body || {};
    const niche = String(body.niche || body.query || "").trim();
    const language = String(body.language || "English + Urdu");
    if (!niche || niche.length > 180) return send(res, 400, { error: "Enter a niche or topic (maximum 180 characters)." });
    if (!["English", "Urdu", "Roman Urdu", "English + Urdu"].includes(language)) {
      return send(res, 400, { error: "Unsupported language." });
    }

    const rssUrl = `https://news.google.com/rss/search?q=${encodeURIComponent(niche)}&hl=en-US&gl=US&ceid=US:en`;
    const rssResponse = await fetch(rssUrl, { headers: { "User-Agent": "YouTubeAutomateResearch/1.0" } });
    const news = rssResponse.ok ? parseRss(await rssResponse.text()) : [];
    const sourceSummary = news.map((item, i) => `${i + 1}. ${item.title} | ${item.source} | ${item.publishedAt} | ${item.url}`).join("\n");
    const system = "You are a careful YouTube audience and topic research analyst. Return valid JSON only with keys: niche_summary, audience, content_gaps (array), ideas (array of objects with topic, angle, format [short|long], hook, keyword, why_it_matters, source_urls array), recommended_mix (object with shorts and long), cautions (array). Use only the supplied headlines as current-news evidence. Never claim search volume, viral probability, or facts not supported by the source list. If the source list is empty, produce evergreen topic hypotheses and explicitly say they are not verified trends.";
    const prompt = `Research YouTube content opportunities for niche: ${niche}. Output language: ${language}. Recent Google News RSS items (may be empty):\n${sourceSummary || "No current news items were retrieved."}\nCreate 8 differentiated ideas suitable for an English + Urdu channel. At least 5 ideas should be Shorts-friendly and at least 2 long-form. Include source URLs only when an idea is directly supported by a supplied item. Mark ideas as "news-backed" or "evergreen hypothesis" in why_it_matters. Do not invent metrics.`;
    const result = await askGemini(system, prompt);
    const row = await saveRow("ai_research_runs", {
      user_id: userId, niche, language, source_items: news, research_result: result,
      provider: "google-news-rss+gemini", created_at: new Date().toISOString()
    }, token);
    return send(res, 200, { research: result, sources: news, researchRun: row, evidenceMode: news.length ? "news-backed-plus-ai-analysis" : "evergreen-ai-hypotheses" });
  } catch (error: any) {
    return handleError(res, error);
  }
}
