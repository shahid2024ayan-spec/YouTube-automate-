import type { VercelRequest, VercelResponse } from "@vercel/node";
import { authenticate, handleError, send } from "./_lib";

export default async function handler(req: VercelRequest, res: VercelResponse) {
  if (req.method !== "POST") return send(res, 405, { error: "Method not allowed" });
  try {
    const { token } = await authenticate(req);
    const body = typeof req.body === "string" ? JSON.parse(req.body) : req.body || {};
    const id = String(body.jobId || "");
    if (!/^[0-9a-f-]{36}$/i.test(id)) return send(res, 400, { error: "A valid draft jobId is required." });
    const base = process.env.NEON_DATA_API_URL;
    const response = await fetch(`${base}/ai_content_jobs?id=eq.${id}&status=eq.draft`, {
      method: "PATCH",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json", Prefer: "return=representation" },
      body: JSON.stringify({ status: "approved", approved_at: new Date().toISOString(), updated_at: new Date().toISOString() })
    });
    const bodyText = await response.text();
    if (!response.ok) throw new Error("Draft approval failed: " + bodyText.slice(0, 200));
    const rows = JSON.parse(bodyText || "[]");
    if (!rows.length) return send(res, 409, { error: "Draft not found, not owned by you, or it is no longer in draft status." });
    return send(res, 200, { approved: true, job: rows[0] });
  } catch (error: any) { return handleError(res, error); }
}
