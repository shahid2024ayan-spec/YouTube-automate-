import type { VercelRequest, VercelResponse } from "@vercel/node";
import { authenticate, handleError, send } from "./_lib";

const prices: Record<string, number> = { creator: 1500, studio: 3500 };
export default async function handler(req: VercelRequest, res: VercelResponse) {
  if (req.method !== "POST") return send(res, 405, { error: "Method not allowed" });
  try {
    const { token, userId } = await authenticate(req);
    const body = typeof req.body === "string" ? JSON.parse(req.body) : req.body || {};
    const planCode = String(body.planCode || "");
    const method = String(body.paymentMethod || "");
    const reference = String(body.transactionReference || "").trim().slice(0, 100);
    if (!(planCode in prices)) return send(res, 400, { error: "Choose a paid plan." });
    if (!["jazzcash", "easypaisa"].includes(method)) return send(res, 400, { error: "Payment method must be JazzCash or Easypaisa." });
    if (reference.length < 5) return send(res, 400, { error: "Enter the transaction reference after making the transfer." });
    const base = process.env.NEON_DATA_API_URL;
    const response = await fetch(`${base}/payment_requests`, {
      method: "POST",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json", Prefer: "return=representation" },
      body: JSON.stringify({ user_id: userId, plan_code: planCode, amount_pkr: prices[planCode], payment_method: method, transaction_reference: reference, status: "pending" })
    });
    const text = await response.text();
    if (!response.ok) throw new Error("Payment request could not be saved: " + text.slice(0, 180));
    return send(res, 201, { request: JSON.parse(text)?.[0] || null, status: "pending", message: "Payment request recorded. Your plan stays inactive until the transfer is verified by the account owner." });
  } catch (error: any) { return handleError(res, error); }
}
