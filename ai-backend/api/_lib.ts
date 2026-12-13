import type { VercelRequest, VercelResponse } from "@vercel/node";
import { createRemoteJWKSet, jwtVerify } from "jose";

export type CreatorAuth = { token: string; userId: string };
export type NewsItem = { title: string; url: string; publishedAt: string; source: string };

export function send(res: VercelResponse, status: number, body: unknown) {
  return res.status(status).json(body);
}

export async function authenticate(req: VercelRequest): Promise<CreatorAuth> {
  const jwksUrl = process.env.NEON_JWKS_URL;
  if (!jwksUrl) throw new Error("NEON_JWKS_URL is not configured.");
  const auth = req.headers.authorization || "";
  const token = auth.startsWith("Bearer ") ? auth.slice(7) : "";
  if (!token) {
    const error: any = new Error("Sign in required.");
    error.statusCode = 401;
    throw error;
  }
  const jwks = createRemoteJWKSet(new URL(jwksUrl));
  const { payload } = await jwtVerify(token, jwks);
  const userId = typeof payload.sub === "string" ? payload.sub : "";
  if (!userId || payload.role !== "authenticated") {
    const error: any = new Error("A valid signed-in creator session is required.");
    error.statusCode = 403;
    throw error;
  }
  return { token, userId };
}

export async function askGemini(system: string, prompt: string): Promise<any> {
  const key = process.env.GEMINI_API_KEY;
  if (!key) throw new Error("GEMINI_API_KEY is not configured in the cloud backend.");
  const model = process.env.GEMINI_MODEL || "gemini-2.5-flash";
  const response = await fetch(
    `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(model)}:generateContent?key=${encodeURIComponent(key)}`,
    {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        systemInstruction: { parts: [{ text: system }] },
        contents: [{ role: "user", parts: [{ text: prompt }] }],
        generationConfig: { temperature: 0.7, responseMimeType: "application/json" }
      })
    }
  );
  const data: any = await response.json();
  if (!response.ok) {
    throw new Error(data?.error?.message || `Gemini request failed (HTTP ${response.status}).`);
  }
  const text = data?.candidates?.[0]?.content?.parts?.map((p: any) => p.text || "").join("").trim();
  if (!text) throw new Error("Gemini returned an empty response.");
  try { return JSON.parse(text); }
  catch { throw new Error("Gemini returned invalid JSON. Please retry."); }
}

export async function saveRow(table: string, row: Record<string, unknown>, token: string) {
  const base = process.env.NEON_DATA_API_URL;
  if (!base) throw new Error("NEON_DATA_API_URL is not configured.");
  const response = await fetch(`${base}/${table}`, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${token}`,
      "Content-Type": "application/json",
      Prefer: "return=representation"
    },
    body: JSON.stringify(row)
  });
  const text = await response.text();
  if (!response.ok) throw new Error(`Database save failed: ${text.slice(0, 240)}`);
  try { return JSON.parse(text)?.[0] || row; } catch { return row; }
}

export function parseRss(xml: string): NewsItem[] {
  const items: NewsItem[] = [];
  const blocks = xml.match(/<item>[\s\S]*?<\/item>/gi) || [];
  const clean = (value: string) => value
    .replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, "$1")
    .replace(/<[^>]+>/g, "")
    .replace(/&amp;/g, "&").replace(/&quot;/g, '"')
    .replace(/&#39;|&apos;/g, "'").replace(/&lt;/g, "<").replace(/&gt;/g, ">")
    .trim();
  for (const block of blocks.slice(0, 12)) {
    const get = (tag: string) => clean(block.match(new RegExp(`<${tag}[^>]*>([\\s\\S]*?)<\\/${tag}>`, "i"))?.[1] || "");
    const title = get("title");
    const url = get("link");
    if (title && url) items.push({ title, url, publishedAt: get("pubDate"), source: get("source") });
  }
  return items;
}

export function handleError(res: VercelResponse, error: any) {
  const status = Number(error?.statusCode) || (String(error?.code || "").startsWith("ERR_JWT") ? 401 : 500);
  return send(res, status, { error: error?.message || "Unexpected backend error." });
}
