import type { VercelRequest, VercelResponse } from "@vercel/node";
import { authenticate, handleError, send } from "./_lib";

export default async function handler(req: VercelRequest, res: VercelResponse) {
  if (req.method !== "GET") return send(res, 405, { error: "Method not allowed" });
  try {
    const { token } = await authenticate(req);
    const base = process.env.NEON_DATA_API_URL;
    const response = await fetch(`${base}/youtube_accounts?select=channel_id,channel_title,connected_at&limit=1`, { headers: { Authorization: `Bearer ${token}` } });
    const body = await response.text();
    if (!response.ok) throw new Error("Could not load YouTube connection status: " + body.slice(0, 180));
    const account = JSON.parse(body)?.[0];
    return send(res, 200, { connected: !!account, account: account || null });
  } catch (error: any) { return handleError(res, error); }
}
