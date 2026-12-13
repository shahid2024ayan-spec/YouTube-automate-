import type { VercelRequest, VercelResponse } from "@vercel/node";
import { jwtVerify } from "jose";
import { authenticate, handleError, send } from "./_lib";
import { createCipheriv, randomBytes } from "node:crypto";

function encryptToken(token: string) {
  const key = Uint8Array.from(Buffer.from(process.env.YOUTUBE_TOKEN_ENCRYPTION_KEY || "", "base64"));
  if (key.length !== 32) throw new Error("YOUTUBE_TOKEN_ENCRYPTION_KEY must be a base64-encoded 32-byte key.");
  const iv = Uint8Array.from(randomBytes(12));
  const cipher = createCipheriv("aes-256-gcm", key, iv);
  const encryptedBytes = new Uint8Array([
    ...cipher.update(token, "utf8"),
    ...cipher.final(),
    ...cipher.getAuthTag()
  ]);
  return { ciphertext: Buffer.from(encryptedBytes).toString("base64"), iv: Buffer.from(iv).toString("base64") };
}

async function dbUpsert(table: string, row: Record<string, unknown>, token: string) {
  const base = process.env.NEON_DATA_API_URL;
  if (!base) throw new Error("NEON_DATA_API_URL is not configured.");
  const response = await fetch(`${base}/${table}?on_conflict=user_id`, {
    method: "POST",
    headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json", Prefer: "resolution=merge-duplicates,return=representation" },
    body: JSON.stringify(row)
  });
  const body = await response.text();
  if (!response.ok) throw new Error("Saving YouTube account failed: " + body.slice(0, 200));
  return body ? JSON.parse(body)?.[0] : null;
}

export default async function handler(req: VercelRequest, res: VercelResponse) {
  if (req.method !== "POST") return send(res, 405, { error: "Method not allowed" });
  try {
    const { token, userId } = await authenticate(req);
    const body = typeof req.body === "string" ? JSON.parse(req.body) : req.body || {};
    const code = String(body.code || "");
    const state = String(body.state || "");
    if (!code || !state) return send(res, 400, { error: "OAuth code and state are required." });
    const secret = process.env.OAUTH_STATE_SECRET || "";
    const { payload } = await jwtVerify(state, new TextEncoder().encode(secret));
    if (payload.purpose !== "youtube-connect" || payload.sub !== userId) return send(res, 403, { error: "This YouTube connection was started by a different account." });

    const clientId = process.env.YOUTUBE_CLIENT_ID || "";
    const clientSecret = process.env.YOUTUBE_CLIENT_SECRET || "";
    const redirectUri = process.env.YOUTUBE_REDIRECT_URI || "";
    if (!clientId || !clientSecret || !redirectUri) throw new Error("YouTube OAuth client credentials are missing.");
    const tokenResponse = await fetch("https://oauth2.googleapis.com/token", {
      method: "POST", headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({ code, client_id: clientId, client_secret: clientSecret, redirect_uri: redirectUri, grant_type: "authorization_code" })
    });
    const tokenData: any = await tokenResponse.json();
    if (!tokenResponse.ok || !tokenData.access_token) throw new Error(tokenData.error_description || "Google token exchange failed.");
    if (!tokenData.refresh_token) throw new Error("Google did not issue a refresh token. Disconnect the app in Google Account permissions and reconnect with consent.");
    const channelResponse = await fetch("https://youtube.googleapis.com/youtube/v3/channels?part=id,snippet&mine=true", {
      headers: { Authorization: `Bearer ${tokenData.access_token}` }
    });
    const channelData: any = await channelResponse.json();
    const channel = channelData.items?.[0];
    if (!channel?.id) throw new Error("No YouTube channel was found for this Google account.");
    const encrypted = encryptToken(tokenData.refresh_token);
    await dbUpsert("youtube_accounts", {
      user_id: userId, channel_id: channel.id,
      channel_title: channel.snippet?.title || "",
      refresh_token_ciphertext: encrypted.ciphertext,
      refresh_token_iv: encrypted.iv,
      connected_at: new Date().toISOString(), updated_at: new Date().toISOString()
    }, token);
    return send(res, 200, { connected: true, channelId: channel.id, channelTitle: channel.snippet?.title || "" });
  } catch (error: any) { return handleError(res, error); }
}
