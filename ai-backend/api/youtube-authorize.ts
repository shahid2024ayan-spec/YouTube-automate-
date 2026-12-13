import type { VercelRequest, VercelResponse } from "@vercel/node";
import { SignJWT } from "jose";
import { authenticate, handleError, send } from "./_lib";

export default async function handler(req: VercelRequest, res: VercelResponse) {
  if (req.method !== "POST") return send(res, 405, { error: "Method not allowed" });
  try {
    const { userId } = await authenticate(req);
    const clientId = process.env.YOUTUBE_CLIENT_ID;
    const redirectUri = process.env.YOUTUBE_REDIRECT_URI;
    const secret = process.env.OAUTH_STATE_SECRET;
    if (!clientId || !redirectUri || !secret) {
      return send(res, 503, { error: "YouTube OAuth is not configured. Add YOUTUBE_CLIENT_ID, YOUTUBE_REDIRECT_URI and OAUTH_STATE_SECRET in Vercel." });
    }
    const state = await new SignJWT({ purpose: "youtube-connect" })
      .setProtectedHeader({ alg: "HS256" })
      .setSubject(userId)
      .setIssuedAt()
      .setExpirationTime("10m")
      .sign(new TextEncoder().encode(secret));
    const url = new URL("https://accounts.google.com/o/oauth2/v2/auth");
    url.searchParams.set("client_id", clientId);
    url.searchParams.set("redirect_uri", redirectUri);
    url.searchParams.set("response_type", "code");
    url.searchParams.set("scope", "https://www.googleapis.com/auth/youtube.upload https://www.googleapis.com/auth/youtube.readonly");
    url.searchParams.set("access_type", "offline");
    url.searchParams.set("prompt", "consent");
    url.searchParams.set("include_granted_scopes", "true");
    url.searchParams.set("state", state);
    return send(res, 200, { authorizationUrl: url.toString(), expiresInSeconds: 600 });
  } catch (error: any) { return handleError(res, error); }
}
