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

  // Metered Open Relay is the primary provider. Its credential is stored only
  // in Edge Function secrets and returned to an authenticated app session.
  const meteredUrls = (Deno.env.get("OPENRELAY_TURN_URLS") ?? "")
    .split(",").map((value) => value.trim()).filter((value) => /^turns?:/i.test(value));
  const meteredUsername = Deno.env.get("OPENRELAY_TURN_USERNAME") ?? "";
  const meteredCredential = Deno.env.get("OPENRELAY_TURN_CREDENTIAL") ?? "";

  const iceServers: IceServer[] = [];
  if (meteredUrls.length && meteredUsername && meteredCredential) {
    iceServers.push({
      urls: meteredUrls,
      username: meteredUsername,
      credential: meteredCredential,
    });
  }

  // Cloudflare is optional secondary capacity. A provider outage must not
  // prevent the already-configured Metered primary from being returned.
  const keyId = Deno.env.get("TURN_KEY_ID") ?? "";
  const keySecret = Deno.env.get("TURN_KEY_API_TOKEN") ?? "";
  let cloudflareAdded = false;
  if (keyId && keySecret) {
    const configuredTtl = Number(Deno.env.get("TURN_TTL_SECONDS") ?? "86400");
    const ttl = Number.isFinite(configuredTtl)
      ? Math.max(60, Math.min(172800, Math.floor(configuredTtl)))
      : 86400;
    try {
      const response = await fetch(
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
      if (response.ok) {
        const payload = await response.json() as { iceServers?: IceServer[] };
        if (Array.isArray(payload.iceServers)) {
          for (const server of payload.iceServers) {
            if (server && server.urls) iceServers.push(server);
          }
          cloudflareAdded = payload.iceServers.length > 0;
        }
      }
    } catch {
      // Keep Metered available if the optional secondary provider is down.
    }
  }

  if (iceServers.length === 0) {
    return json({
      error: "No TURN provider is configured. Configure Metered Open Relay secrets.",
      code: "TURN_NOT_CONFIGURED",
    }, 503);
  }

  // STUN assists candidate discovery but is not a TURN relay fallback.
  iceServers.push({ urls: "stun:stun.l.google.com:19302" });

  return json({
    ice_servers: iceServers,
    providers: {
      primary: "metered-openrelay",
      secondary: cloudflareAdded ? "cloudflare-realtime" : null,
    },
  });
});
