import type { VercelRequest, VercelResponse } from "@vercel/node";
import { authenticate, handleError, send } from "./_lib";

export default async function handler(req: VercelRequest, res: VercelResponse) {
  if (req.method !== "GET") return send(res, 405, { error: "Method not allowed" });
  try {
    const { token } = await authenticate(req);
    const base = process.env.NEON_DATA_API_URL;
    const [payments, subscriptions] = await Promise.all([
      fetch(`${base}/payment_requests?select=id,plan_code,amount_pkr,payment_method,transaction_reference,status,created_at&order=created_at.desc`, { headers: { Authorization: `Bearer ${token}` } }),
      fetch(`${base}/creator_subscriptions?select=plan_code,status,starts_at,expires_at&limit=1`, { headers: { Authorization: `Bearer ${token}` } })
    ]);
    if (!payments.ok || !subscriptions.ok) throw new Error("Billing status could not be loaded.");
    return send(res, 200, { payments: await payments.json(), subscription: (await subscriptions.json())?.[0] || null });
  } catch (error: any) { return handleError(res, error); }
}
