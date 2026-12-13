import type { VercelRequest, VercelResponse } from "@vercel/node";
import { send } from "./_lib";

const plans = [
  { code: "starter", name: "Starter", pricePkr: 0, videosPerDay: 1, features: ["AI topic and script drafts", "Manual review and export"] },
  { code: "creator", name: "Creator", pricePkr: 1500, videosPerDay: 5, features: ["5 planned videos per day", "Research and SEO drafts", "YouTube scheduling tools"] },
  { code: "studio", name: "Studio", pricePkr: 3500, videosPerDay: 10, features: ["10 planned videos per day", "Priority generation queue", "Multi-channel workflow (when connected)"] }
];
export default function handler(req: VercelRequest, res: VercelResponse) {
  if (req.method !== "GET") return send(res, 405, { error: "Method not allowed" });
  return send(res, 200, { currency: "PKR", plans, paymentMethods: ["jazzcash", "easypaisa"], paymentMode: "manual_review" });
}
