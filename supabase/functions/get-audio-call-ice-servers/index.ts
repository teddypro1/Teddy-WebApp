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

type IceServer = {
  urls: string | string[];
  username?: string;
  credential?: string;
};

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return json({ error: "Method not allowed." }, 405);

  const authorization = req.headers.get("Authorization");
  if (!authorization?.startsWith("Bearer ")) return json({ error: "Authentication required." }, 401);
  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY");
  if (!supabaseUrl || !anonKey) return json({ error: "Authentication service is unavailable." }, 503);

  const userClient = createClient(supabaseUrl, anonKey, {
    auth: { persistSession: false, autoRefreshToken: false },
    global: { headers: { Authorization: authorization } },
  });
  const { data: { user }, error: userError } = await userClient.auth.getUser();
  if (userError || !user) return json({ error: "Invalid or expired session." }, 401);

  const keyId = Deno.env.get("TURN_KEY_ID") ?? "";
  const keySecret = Deno.env.get("TURN_KEY_API_TOKEN") ?? "";
  if (!keyId || !keySecret) {
    return json({
      error: "Cloudflare TURN is not configured. STUN fallback remains available.",
      code: "TURN_NOT_CONFIGURED",
    }, 503);
  }

  const configuredTtl = Number(Deno.env.get("TURN_TTL_SECONDS") ?? "86400");
  const ttl = Number.isFinite(configuredTtl)
    ? Math.max(60, Math.min(172800, Math.floor(configuredTtl)))
    : 86400;

  let cloudflareResponse: Response;
  try {
    cloudflareResponse = await fetch(
      `https://rtc.live.cloudflare.com/v1/turn/keys/${encodeURIComponent(keyId)}/credentials/generate-ice-servers`,
      {
        method: "POST",
        headers: {
          Authorization: `Bearer ${keySecret}`,
          "Content-Type": "application/json",
        },
        body: JSON.stringify({ ttl, customIdentifier: user.id }),
        signal: AbortSignal.timeout(8000),
      },
    );
  } catch {
    return json({ error: "Cloudflare TURN credential service is temporarily unavailable.", code: "TURN_PROVIDER_UNAVAILABLE" }, 502);
  }

  if (!cloudflareResponse.ok) {
    // Do not expose provider response bodies or credentials to clients/logs.
    return json({ error: "Cloudflare TURN credentials could not be generated.", code: "TURN_CREDENTIALS_UNAVAILABLE" }, 502);
  }

  let payload: { iceServers?: IceServer[] };
  try {
    payload = await cloudflareResponse.json();
  } catch {
    return json({ error: "Cloudflare returned an invalid TURN response.", code: "TURN_INVALID_RESPONSE" }, 502);
  }

  if (!Array.isArray(payload.iceServers) || payload.iceServers.length === 0) {
    return json({ error: "Cloudflare returned no ICE servers.", code: "TURN_INVALID_RESPONSE" }, 502);
  }

  const iceServers: IceServer[] = [...payload.iceServers];
  // Keep Google's STUN as an additional discovery option; it is not a TURN fallback.
  iceServers.push({ urls: ["stun:stun.l.google.com:19302"] });

  // Optional Open Relay backup. Configure only after obtaining its credentials.
  const backupUrls = (Deno.env.get("OPENRELAY_TURN_URLS") ?? "")
    .split(",").map((value) => value.trim()).filter((value) => /^turns?:/i.test(value));
  const backupUsername = Deno.env.get("OPENRELAY_TURN_USERNAME") ?? "";
  const backupCredential = Deno.env.get("OPENRELAY_TURN_CREDENTIAL") ?? "";
  if (backupUrls.length && backupUsername && backupCredential) {
    iceServers.push({ urls: backupUrls, username: backupUsername, credential: backupCredential });
  }

  return json({
    expires_at: Math.floor(Date.now() / 1000) + ttl,
    ice_servers: iceServers,
  });
});
