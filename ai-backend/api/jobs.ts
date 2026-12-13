import type { VercelRequest, VercelResponse } from "@vercel/node";
import { authenticate, handleError, send } from "./_lib";

export default async function handler(req: VercelRequest, res: VercelResponse) {
  try {
    const { token } = await authenticate(req);
    const base = process.env.NEON_DATA_API_URL;
    if (!base) return send(res, 503, { error: "NEON_DATA_API_URL is not configured." });
    if (req.method !== "GET") return send(res, 405, { error: "Method not allowed" });
    const response = await fetch(`${base}/ai_content_jobs?select=id,title,topic,content_type,language,status,created_at&order=created_at.desc&limit=30`, {
      headers: { Authorization: `Bearer ${token}`, Accept: "application/json" }
    });
    const text = await response.text();
    if (!response.ok) return send(res, 502, { error: "Could not load your content library.", detail: text.slice(0, 200) });
    return send(res, 200, { jobs: JSON.parse(text) });
  } catch (error: any) {
    return handleError(res, error);
  }
}
