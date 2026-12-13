import type { VercelRequest, VercelResponse } from "@vercel/node";
import { createRemoteJWKSet, jwtVerify } from "jose";

const JWKS_URL = process.env.NEON_JWKS_URL!;
const DATA_API_URL = process.env.NEON_DATA_API_URL!;
const MODEL = process.env.AI_MODEL || "gpt-4o-mini";
const jwks = createRemoteJWKSet(new URL(JWKS_URL));

function send(res: VercelResponse, status: number, body: unknown) {
  res.status(status).json(body);
}

export default async function handler(req: VercelRequest, res: VercelResponse) {
  if (req.method !== "POST") return send(res, 405, { error: "Method not allowed" });
  if (!process.env.OPENAI_API_KEY || !JWKS_URL || !DATA_API_URL) {
    return send(res, 503, { error: "AI backend is not configured yet. Server environment variables are required." });
  }

  try {
    const auth = req.headers.authorization || "";
    const token = auth.startsWith("Bearer ") ? auth.slice(7) : "";
    if (!token) return send(res, 401, { error: "Sign in required." });

    const { payload } = await jwtVerify(token, jwks);
    const userId = typeof payload.sub === "string" ? payload.sub : "";
    if (!userId || payload.role !== "authenticated") {
      return send(res, 403, { error: "A valid signed-in creator session is required." });
    }

    const body = typeof req.body === "string" ? JSON.parse(req.body) : req.body || {};
    const topic = String(body.topic || "").trim();
    const contentType = body.contentType === "long" ? "long" : "short";
    const language = String(body.language || "English + Urdu");
    const duration = Number(body.durationSeconds || (contentType === "short" ? 45 : 480));
    const allowedLanguages = ["English", "Urdu", "Roman Urdu", "English + Urdu"];
    if (!topic || topic.length > 300) return send(res, 400, { error: "Topic is required (maximum 300 characters)." });
    if (!allowedLanguages.includes(language)) return send(res, 400, { error: "Unsupported language." });
    if (!Number.isInteger(duration) || duration < 15 || duration > 3600) return send(res, 400, { error: "Duration must be between 15 and 3600 seconds." });

    const system = `You are a careful YouTube content strategist and scriptwriter. Return ONLY valid JSON with keys: title, script, description, tags (array of 8-15 strings), thumbnail_prompt, hook, outline (array of strings). Write in the requested language. Make the script suitable for the requested format and duration. Do not invent statistics, quotes, sources, or claims. If factual claims are necessary, clearly mark facts that need verification in a short [VERIFY] note inside the script. Create original, engaging content; do not imitate a living creator's style.`;
    const userPrompt = `Create a YouTube ${contentType === "short" ? "Short" : "long-form video"} package. Topic: ${topic}. Language: ${language}. Target duration: ${duration} seconds. Include a strong opening hook, natural spoken script, useful structure, SEO title/description/tags and a thumbnail image prompt. Return JSON only.`;

    const aiResponse = await fetch("https://api.openai.com/v1/chat/completions", {
      method: "POST",
      headers: { Authorization: `Bearer ${process.env.OPENAI_API_KEY}`, "Content-Type": "application/json" },
      body: JSON.stringify({
        model: MODEL,
        temperature: 0.7,
        response_format: { type: "json_object" },
        messages: [{ role: "system", content: system }, { role: "user", content: userPrompt }]
      })
    });
    const aiJson: any = await aiResponse.json();
    if (!aiResponse.ok) {
      const message = aiJson?.error?.message || "AI provider request failed.";
      return send(res, aiResponse.status === 429 ? 429 : 502, { error: message });
    }
    const raw = aiJson?.choices?.[0]?.message?.content;
    if (!raw) return send(res, 502, { error: "AI returned an empty response." });

    let result: any;
    try { result = JSON.parse(raw); } catch { return send(res, 502, { error: "AI returned invalid JSON. Please retry." }); }
    const tags = Array.isArray(result.tags) ? result.tags.slice(0, 15).map((v: unknown) => String(v).slice(0, 60)) : [];
    const job = {
      user_id: userId,
      content_type: contentType,
      topic,
      language,
      target_duration_seconds: duration,
      status: "ready",
      idea: String(result.hook || topic),
      script: String(result.script || ""),
      title: String(result.title || ""),
      description: String(result.description || ""),
      tags,
      thumbnail_prompt: String(result.thumbnail_prompt || ""),
      provider: "openai",
      updated_at: new Date().toISOString()
    };

    const save = await fetch(`${DATA_API_URL}/ai_content_jobs`, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${token}`,
        "Content-Type": "application/json",
        Prefer: "return=representation"
      },
      body: JSON.stringify(job)
    });
    const savedText = await save.text();
    if (!save.ok) {
      return send(res, 502, { error: "Content was generated but could not be saved to your private library.", detail: savedText.slice(0, 300) });
    }
    let saved: any[] = [];
    try { saved = JSON.parse(savedText); } catch { /* return generated content even if response body is empty */ }
    return send(res, 200, { job: saved[0] || job, outline: Array.isArray(result.outline) ? result.outline : [], model: MODEL });
  } catch (error: any) {
    if (error?.code?.startsWith?.("ERR_JWT")) return send(res, 401, { error: "Session expired. Sign in again." });
    return send(res, 500, { error: error?.message || "Unexpected AI backend error." });
  }
}
