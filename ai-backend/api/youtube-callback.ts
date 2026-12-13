import type { VercelRequest, VercelResponse } from "@vercel/node";
import { jwtVerify } from "jose";

export default async function handler(req: VercelRequest, res: VercelResponse) {
  if (req.method !== "GET") return res.status(405).send("Method not allowed");
  const code = String(req.query.code || "");
  const state = String(req.query.state || "");
  const error = String(req.query.error || "");
  try {
    const secret = process.env.OAUTH_STATE_SECRET;
    if (!secret || !state) throw new Error("OAuth state is missing.");
    const { payload } = await jwtVerify(state, new TextEncoder().encode(secret));
    if (payload.purpose !== "youtube-connect" || typeof payload.sub !== "string") throw new Error("Invalid OAuth state.");
    const deepLink = new URL("youtubeautomate://oauth");
    if (error) deepLink.searchParams.set("error", error);
    else if (code) {
      deepLink.searchParams.set("code", code);
      deepLink.searchParams.set("state", state);
    } else throw new Error("Google did not return an authorization code.");
    res.writeHead(302, { Location: deepLink.toString(), "Cache-Control": "no-store" });
    return res.end();
  } catch (e: any) {
    return res.status(400).send("YouTube connection failed. Return to the app and try connecting again. " + (e?.message || ""));
  }
}
