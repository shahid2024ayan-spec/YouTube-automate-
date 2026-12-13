# YouTube Automate AI backend

This is a private server-side AI endpoint. The Android app sends the signed-in Neon JWT; the endpoint verifies it with Neon JWKS, calls the AI provider using a server-only key, and saves the result to `public.ai_content_jobs` using the user's JWT so Neon Row Level Security enforces ownership.

## Required Vercel environment variables

- `OPENAI_API_KEY` — secret AI provider key. Never put this in the Android app or GitHub.
- `NEON_JWKS_URL` — Neon Auth JWKS endpoint.
- `NEON_DATA_API_URL` — Neon Data API base URL ending in `/rest/v1`.
- `AI_MODEL` — optional; defaults to `gpt-4o-mini`.

## Deploy

Deploy this folder as the Vercel project's root directory (`ai-backend`). Configure the environment variables in Vercel Project Settings before using `/api/generate`.

The endpoint only drafts content. It does not upload or publish videos. Human review remains required.
