import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2";
import { importPKCS8, SignJWT } from "npm:jose@5.9.6";

const MAX_ATTEMPTS = 5;
const PERMANENT_TOKEN_ERRORS = new Set(["UNREGISTERED", "NOT_FOUND", "SENDER_ID_MISMATCH"]);
const TRANSIENT_ERRORS = new Set(["UNAVAILABLE", "INTERNAL", "QUOTA_EXCEEDED", "UNSPECIFIED_ERROR"]);
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;
type Device = { id: string; user_id: string; fcm_token: string };
let tokenCache: { value: string; expiresAt: number } | null = null;

function json(value: unknown, status = 200) {
  return new Response(JSON.stringify(value), { status, headers: { "Content-Type": "application/json" } });
}

async function getAccessToken(raw: string): Promise<string> {
  const nowMs = Date.now();
  if (tokenCache && tokenCache.expiresAt - 60_000 > nowMs) return tokenCache.value;
  const account = JSON.parse(raw);
  const { project_id: projectId, client_email: email, private_key: privateKey } = account;
  if (!projectId || !email || !privateKey) throw new Error("Firebase service account is incomplete.");
  const key = await importPKCS8(privateKey, "RS256");
  const now = Math.floor(nowMs / 1000);
  const assertion = await new SignJWT({ scope: "https://www.googleapis.com/auth/firebase.messaging" })
    .setProtectedHeader({ alg: "RS256", typ: "JWT" })
    .setIssuer(email).setSubject(email)
    .setAudience("https://oauth2.googleapis.com/token")
    .setIssuedAt(now).setExpirationTime(now + 3600).sign(key);
  const response = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion,
    }),
  });
  const body = await response.json().catch(() => ({}));
  if (!response.ok || !body.access_token) throw new Error("Firebase OAuth failed: " + (body.error ?? response.status));
  tokenCache = { value: body.access_token, expiresAt: nowMs + (Number(body.expires_in) || 3600) * 1000 };
  return tokenCache.value;
}

async function sendDevice(
  projectId: string,
  serviceAccount: string,
  device: Device,
  data: Record<string, string>,
  ttlSeconds: number,
  admin: ReturnType<typeof createClient>,
): Promise<"ok" | "permanent" | "transient"> {
  for (let attempt = 0; attempt < 2; attempt++) {
    try {
      const accessToken = await getAccessToken(serviceAccount);
      const response = await fetch("https://fcm.googleapis.com/v1/projects/" + projectId + "/messages:send", {
        method: "POST",
        headers: { Authorization: "Bearer " + accessToken, "Content-Type": "application/json" },
        body: JSON.stringify({
          message: {
            token: device.fcm_token,
            data: { ...data, recipient_id: device.user_id },
            android: { priority: "HIGH", ttl: String(ttlSeconds) + "s" },
          },
        }),
      });
      if (response.ok) return "ok";
      const body = await response.json().catch(() => ({}));
      const code = body?.error?.details?.find((d: any) =>
        d?.["@type"] === "type.googleapis.com/google.firebase.fcm.v1.FcmError"
      )?.errorCode ?? body?.error?.status ?? "HTTP_" + response.status;
      if (PERMANENT_TOKEN_ERRORS.has(code) || response.status === 404 || code === "INVALID_ARGUMENT") {
        await admin.from("device_tokens").delete().eq("id", device.id);
        return "permanent";
      }
      if (response.status === 401 || response.status === 403) tokenCache = null;
      if (response.status >= 500 || TRANSIENT_ERRORS.has(code) ||
          response.status === 401 || response.status === 403) {
        if (attempt === 0) { await new Promise((resolve) => setTimeout(resolve, 400)); continue; }
        return "transient";
      }
      return "permanent";
    } catch (error) {
      console.error("Audio-call FCM delivery failed:", error instanceof Error ? error.message : "unknown");
      if (attempt === 0) { await new Promise((resolve) => setTimeout(resolve, 400)); continue; }
      return "transient";
    }
  }
  return "transient";
}

Deno.serve(async (req: Request) => {
  if (req.method !== "POST") return json({ error: "Method not allowed." }, 405);
  const url = Deno.env.get("SUPABASE_URL");
  const serviceRole = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  const firebaseRaw = Deno.env.get("FIREBASE_SERVICE_ACCOUNT_JSON");
  if (!url || !serviceRole || !firebaseRaw) return json({ error: "Server configuration is incomplete." }, 500);

  const admin = createClient(url, serviceRole, { auth: { persistSession: false, autoRefreshToken: false } });
  const { data: authorized, error: authError } = await admin.rpc("chat_push_verify_secret", {
    p_secret: req.headers.get("x-push-secret") ?? "",
  });
  if (authError || authorized !== true) return json({ error: "Unauthorized." }, 401);

  const input = await req.json().catch(() => null);
  const outboxId = typeof input?.outbox_id === "string" ? input.outbox_id : "";
  if (!UUID.test(outboxId)) return json({ error: "Invalid outbox ID." }, 400);

  const { data: claimed, error: claimError } = await admin.rpc("audio_call_push_claim", {
    p_outbox_id: outboxId,
  });
  if (claimError) {
    console.error("Audio-call outbox claim failed:", claimError.message);
    return json({ error: "Could not claim outbox row." }, 502);
  }
  const row = Array.isArray(claimed) ? claimed[0] : claimed;
  if (!row) return json({ success: true, skipped: true });

  const finish = async (retry: boolean, error: string | null) => {
    const status = retry && row.attempts < MAX_ATTEMPTS ? "pending" : retry ? "failed" : "sent";
    const nextAttempt = new Date(Date.now() + 30_000).toISOString();
    const { error: updateError } = await admin.from("audio_call_push_outbox").update({
      status,
      last_error: error,
      next_attempt_at: status === "pending" ? nextAttempt : new Date().toISOString(),
      processing_started_at: null,
      sent_at: status === "sent" ? new Date().toISOString() : null,
    }).eq("id", row.id);
    if (updateError) console.error("Audio-call outbox update failed:", updateError.message);
    return status;
  };

  try {
    const { data: call, error: callError } = await admin.from("audio_calls")
      .select("id,conversation_id,caller_id,callee_id,status,expires_at")
      .eq("id", row.call_id).maybeSingle();
    if (callError) throw new Error("call lookup: " + callError.message);
    if (!call || call.status !== "ringing" || new Date(call.expires_at).getTime() <= Date.now()) {
      await finish(false, "call is no longer ringing");
      return json({ success: true, skipped: true });
    }

    const [deviceResult, callerResult] = await Promise.all([
      admin.from("device_tokens").select("id,user_id,fcm_token")
        .eq("platform", "android").eq("user_id", call.callee_id),
      admin.from("profiles").select("full_name,username,avatar_url").eq("id", call.caller_id).maybeSingle(),
    ]);
    if (deviceResult.error) throw new Error("device lookup: " + deviceResult.error.message);
    const targets: Device[] = deviceResult.data ?? [];
    if (targets.length === 0) {
      await finish(false, null);
      return json({ success: true, sent: 0, total: 0 });
    }

    const caller = callerResult.data;
    const callerName = (caller?.full_name?.trim() || caller?.username?.trim() || "Incoming audio call").slice(0, 80);
    const remaining = Math.max(1, Math.ceil((new Date(call.expires_at).getTime() - Date.now()) / 1000));
    const payload = {
      type: "audio_call",
      call_id: call.id,
      conversation_id: call.conversation_id,
      caller_id: call.caller_id,
      caller_name: callerName,
      caller_avatar_url: typeof caller?.avatar_url === "string" ? caller.avatar_url : "",
    };
    const results = await Promise.all(targets.map((device) =>
      sendDevice(JSON.parse(firebaseRaw).project_id, firebaseRaw, device, payload, remaining, admin)
    ));
    const sent = results.filter((result) => result === "ok").length;
    const transient = results.filter((result) => result === "transient").length;
    const permanent = results.filter((result) => result === "permanent").length;
    console.log("dispatch-audio-call-push", {
      outbox_id: row.id, attempt: row.attempts, devices: targets.length, sent, transient, permanent,
    });
    if (transient > 0) {
      const status = await finish(true, "transient FCM delivery failure");
      return json({ success: sent > 0, sent, total: targets.length, retry: status === "pending" });
    }
    await finish(false, permanent > 0 ? permanent + " device(s) rejected permanently" : null);
    return json({ success: true, sent, total: targets.length, failed: permanent });
  } catch (error) {
    const detail = error instanceof Error ? error.message.slice(0, 200) : "unknown error";
    console.error("Audio-call dispatcher error:", detail);
    await finish(true, detail);
    return json({ error: "Dispatch failed; will retry." }, 500);
  }
});
