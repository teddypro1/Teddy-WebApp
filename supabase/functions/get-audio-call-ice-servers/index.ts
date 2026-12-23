import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

function json(value: unknown, status = 200) {
  return new Response(JSON.stringify(value), {
    status,
    headers: { ...cors, "Content-Type": "application/json" },
  });
}

function base64(bytes: Uint8Array): string {
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary);
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return json({ error: "Method not allowed." }, 405);

  const authorization = req.headers.get("Authorization");
  if (!authorization?.startsWith("Bearer ")) return json({ error: "Authentication required." }, 401);
  const url = Deno.env.get("SUPABASE_URL");
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY");
  if (!url || !anonKey) return json({ error: "Authentication service is unavailable." }, 503);

  const userClient = createClient(url, anonKey, {
    auth: { persistSession: false, autoRefreshToken: false },
    global: { headers: { Authorization: authorization } },
  });
  const { data: { user }, error: userError } = await userClient.auth.getUser();
  if (userError || !user) return json({ error: "Invalid or expired session." }, 401);

  const urls = (Deno.env.get("TURN_URLS") ?? "")
    .split(",").map((value) => value.trim()).filter((value) => /^turns?:/i.test(value));
  const sharedSecret = Deno.env.get("TURN_SHARED_SECRET") ?? "";
  if (!urls.length || !sharedSecret) {
    return json({ error: "TURN is not configured. STUN fallback remains available.", code: "TURN_NOT_CONFIGURED" }, 503);
  }

  const configuredTtl = Number(Deno.env.get("TURN_TTL_SECONDS") ?? "300");
  const ttl = Number.isFinite(configuredTtl) ? Math.max(60, Math.min(3600, Math.floor(configuredTtl))) : 300;
  const expiry = Math.floor(Date.now() / 1000) + ttl;
  const username = String(expiry) + ":" + user.id;
  const key = await crypto.subtle.importKey(
    "raw", new TextEncoder().encode(sharedSecret), { name: "HMAC", hash: "SHA-1" }, false, ["sign"],
  );
  const signature = new Uint8Array(await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(username)));
  const credential = base64(signature);

  return json({
    expires_at: expiry,
    ice_servers: [
      { urls: ["stun:stun.l.google.com:19302"] },
      { urls, username, credential, credential_type: "password" },
    ],
  });
});
