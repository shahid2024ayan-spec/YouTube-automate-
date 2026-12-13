import type { VercelRequest, VercelResponse } from "@vercel/node";
import { authenticate, handleError, send } from "./_lib";

export default async function handler(req: VercelRequest, res: VercelResponse) {
  if (req.method !== "POST") return send(res, 405, { error: "Method not allowed" });
  try {
    const { token } = await authenticate(req);
    const body = typeof req.body === "string" ? JSON.parse(req.body) : req.body || {};
    const id = String(body.jobId || "");
    const scheduledAt = new Date(String(body.scheduledAt || ""));
    if (!/^[0-9a-f-]{36}$/i.test(id) || !Number.isFinite(scheduledAt.getTime())) return send(res, 400, { error: "A valid jobId and ISO scheduledAt are required." });
    if (scheduledAt.getTime() < Date.now() + 60_000) return send(res, 400, { error: "Schedule must be at least one minute in the future." });
    const base = process.env.NEON_DATA_API_URL;
    const response = await fetch(`${base}/ai_content_jobs?id=eq.${id}&status=eq.approved`, {
      method: "PATCH",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json", Prefer: "return=representation" },
      body: JSON.stringify({ status: "scheduled", scheduled_at: scheduledAt.toISOString(), updated_at: new Date().toISOString() })
    });
    const bodyText = await response.text();
    if (!response.ok) throw new Error("Scheduling failed: " + bodyText.slice(0, 200));
    const rows = JSON.parse(bodyText || "[]");
    if (!rows.length) return send(res, 409, { error: "Only your approved drafts can be scheduled." });
    return send(res, 200, { scheduled: true, job: rows[0], note: "This stores the schedule. Automatic publishing worker still requires YouTube upload and render storage configuration." });
  } catch (error: any) { return handleError(res, error); }
}
