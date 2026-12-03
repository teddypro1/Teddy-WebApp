import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { importPKCS8, SignJWT } from "npm:jose@5.9.6";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

function json(data: unknown, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "POST") return json({ error: "Method not allowed." }, 405);

  const authorization = req.headers.get("Authorization");
  if (!authorization?.startsWith("Bearer ")) return json({ error: "Missing user session." }, 401);

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY");
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  const serviceAccountRaw = Deno.env.get("FIREBASE_SERVICE_ACCOUNT_JSON");
  if (!supabaseUrl || !anonKey || !serviceRoleKey || !serviceAccountRaw) {
    console.error("Chat notification server configuration is incomplete.");
    return json({ error: "Server configuration is incomplete." }, 500);
  }

  try {
    const authResponse = await fetch(`${supabaseUrl}/auth/v1/user`, {
      headers: { apikey: anonKey, Authorization: authorization },
    });
    if (!authResponse.ok) return json({ error: "Invalid or expired user session." }, 401);
    const user = await authResponse.json();
    if (typeof user?.id !== "string") return json({ error: "Authenticated user could not be verified." }, 401);

    const input = await req.json().catch(() => null);
    const messageId = typeof input?.message_id === "string" ? input.message_id : "";
    if (!/^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(messageId)) {
      return json({ error: "Invalid message ID." }, 400);
    }

    const adminHeaders = { apikey: serviceRoleKey, Authorization: `Bearer ${serviceRoleKey}` };
    const messageUrl = new URL(`${supabaseUrl}/rest/v1/messages`);
    messageUrl.searchParams.set("select", "id,conversation_id,sender_id,body,deleted_at");
    messageUrl.searchParams.set("id", `eq.${messageId}`);
    messageUrl.searchParams.set("limit", "1");
    const messageResponse = await fetch(messageUrl, { headers: adminHeaders });
    if (!messageResponse.ok) return json({ error: "Could not verify the message." }, 502);
    const messageRows = await messageResponse.json();
    const message = Array.isArray(messageRows) ? messageRows[0] : null;
    if (!message || message.sender_id !== user.id || message.deleted_at || typeof message.body !== "string") {
      return json({ error: "Message not found or not owned by the authenticated sender." }, 403);
    }

    const memberUrl = new URL(`${supabaseUrl}/rest/v1/conversation_members`);
    memberUrl.searchParams.set("select", "user_id");
    memberUrl.searchParams.set("conversation_id", `eq.${message.conversation_id}`);
    memberUrl.searchParams.set("membership_state", "eq.active");
    memberUrl.searchParams.set("user_id", `neq.${user.id}`);
    const memberResponse = await fetch(memberUrl, { headers: adminHeaders });
    if (!memberResponse.ok) return json({ error: "Could not load message recipients." }, 502);
    const memberRows = await memberResponse.json();
    const recipientIds = [...new Set((Array.isArray(memberRows) ? memberRows : [])
      .map((row: any) => row?.user_id)
      .filter((id: unknown): id is string => typeof id === "string"))];
    if (recipientIds.length === 0) return json({ success: true, sent: 0, total: 0 });

    const tokenUrl = new URL(`${supabaseUrl}/rest/v1/device_tokens`);
    tokenUrl.searchParams.set("select", "id,user_id,fcm_token");
    tokenUrl.searchParams.set("platform", "eq.android");
    tokenUrl.searchParams.set("user_id", `in.(${recipientIds.join(",")})`);
    const tokenResponse = await fetch(tokenUrl, { headers: adminHeaders });
    if (!tokenResponse.ok) return json({ error: "Could not load recipient devices." }, 502);
    const devices = await tokenResponse.json();
    if (!Array.isArray(devices) || devices.length === 0) {
      return json({ success: true, sent: 0, total: 0 });
    }

    const profileUrl = new URL(`${supabaseUrl}/rest/v1/profiles`);
    profileUrl.searchParams.set("select", "full_name");
    profileUrl.searchParams.set("id", `eq.${user.id}`);
    profileUrl.searchParams.set("limit", "1");
    const profileResponse = await fetch(profileUrl, { headers: adminHeaders });
    const profileRows = profileResponse.ok ? await profileResponse.json() : [];
    const senderName = Array.isArray(profileRows) && typeof profileRows[0]?.full_name === "string"
      ? profileRows[0].full_name
      : "New message";

    const serviceAccount = JSON.parse(serviceAccountRaw);
    const projectId = serviceAccount.project_id;
    const clientEmail = serviceAccount.client_email;
    const privateKey = serviceAccount.private_key;
    if (!projectId || !clientEmail || !privateKey) return json({ error: "Firebase credentials are incomplete." }, 500);

    const key = await importPKCS8(privateKey, "RS256");
    const now = Math.floor(Date.now() / 1000);
    const assertion = await new SignJWT({
      scope: "https://www.googleapis.com/auth/firebase.messaging",
    }).setProtectedHeader({ alg: "RS256", typ: "JWT" })
      .setIssuer(clientEmail).setSubject(clientEmail)
      .setAudience("https://oauth2.googleapis.com/token")
      .setIssuedAt(now).setExpirationTime(now + 3600).sign(key);

    const oauthResponse = await fetch("https://oauth2.googleapis.com/token", {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: new URLSearchParams({
        grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
        assertion,
      }),
    });
    const oauthData = await oauthResponse.json();
    if (!oauthResponse.ok || !oauthData.access_token) {
      console.error("Firebase OAuth failed:", oauthData.error ?? "unknown");
      return json({ error: "Could not obtain Firebase access token." }, 502);
    }

    const title = senderName.slice(0, 100);
    const body = message.body.slice(0, 500);
    const results = await Promise.all(devices.map(async (device: any) => {
      const response = await fetch(
        `https://fcm.googleapis.com/v1/projects/${projectId}/messages:send`,
        {
          method: "POST",
          headers: {
            Authorization: `Bearer ${oauthData.access_token}`,
            "Content-Type": "application/json",
          },
          body: JSON.stringify({
            message: {
              token: device.fcm_token,
              data: {
                type: "chat_message",
                title,
                body,
                message_id: message.id,
                conversation_id: message.conversation_id,
                sender_id: user.id,
                sender_name: senderName,
              },
              android: { priority: "HIGH", ttl: "86400s" },
            },
          }),
        },
      );
      if (!response.ok) {
        const errorBody = await response.json().catch(() => ({}));
        const fcmCode = errorBody?.error?.details?.find((item: any) =>
          item?.["@type"] === "type.googleapis.com/google.firebase.fcm.v1.FcmError"
        )?.errorCode;
        if (fcmCode === "UNREGISTERED") {
          await fetch(
            `${supabaseUrl}/rest/v1/device_tokens?id=eq.${encodeURIComponent(device.id)}`,
            { method: "DELETE", headers: adminHeaders },
          ).catch(() => undefined);
        }
      }
      return response.ok;
    }));

    const sent = results.filter(Boolean).length;
    return json({ success: true, sent, total: devices.length, failed: devices.length - sent });
  } catch (error) {
    console.error("Chat notification error:", error);
    return json({ error: "Unexpected server error while sending chat notifications." }, 500);
  }
});
