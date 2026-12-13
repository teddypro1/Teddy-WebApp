import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2";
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
    if (typeof user?.id !== "string") {
      return json({ error: "Authenticated user could not be verified." }, 401);
    }

    const input = await req.json().catch(() => null);
    const messageId = typeof input?.message_id === "string" ? input.message_id : "";
    if (!/^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(messageId)) {
      return json({ error: "Invalid message ID." }, 400);
    }

    const admin = createClient(supabaseUrl, serviceRoleKey, {
      auth: { persistSession: false, autoRefreshToken: false },
    });

    const { data: message, error: messageError } = await admin
      .from("messages")
      .select("id,conversation_id,sender_id,body,deleted_at")
      .eq("id", messageId)
      .maybeSingle();
    if (messageError) {
      console.error("Chat notification message lookup failed:", messageError.code, messageError.message);
      return json({ error: "Could not verify the message.", stage: "message_lookup" }, 502);
    }
    if (!message || message.sender_id !== user.id || message.deleted_at) {
      return json({ error: "Message not found or not owned by the authenticated sender." }, 403);
    }

    const { data: senderProfile, error: senderProfileError } = await admin
      .from("profiles")
      .select("full_name,username")
      .eq("id", message.sender_id)
      .maybeSingle();
    if (senderProfileError) {
      console.warn("Chat notification sender profile lookup failed:", senderProfileError.code);
    }
    const senderName = String(senderProfile?.full_name ?? "").trim() ||
      String(senderProfile?.username ?? "").trim() || "New message";
    const messagePreview = Array.from(String(message.body ?? "")).slice(0, 700).join("");

    const { data: senderMembership, error: senderMembershipError } = await admin
      .from("conversation_members")
      .select("user_id")
      .eq("conversation_id", message.conversation_id)
      .eq("user_id", user.id)
      .eq("membership_state", "active")
      .maybeSingle();
    if (senderMembershipError) {
      console.error("Chat notification sender membership lookup failed:", senderMembershipError.code);
      return json({ error: "Could not verify active conversation membership." }, 502);
    }
    if (!senderMembership) return json({ error: "Only active conversation members can send chat notifications." }, 403);

    const { data: members, error: memberError } = await admin
      .from("conversation_members")
      .select("user_id")
      .eq("conversation_id", message.conversation_id)
      .eq("membership_state", "active")
      .neq("user_id", user.id);
    if (memberError) {
      console.error("Chat notification recipient lookup failed:", memberError.code, memberError.message);
      return json({ error: "Could not load message recipients.", stage: "recipient_lookup" }, 502);
    }

    const recipientIds = [...new Set((members ?? [])
      .map((row: { user_id: string }) => row.user_id)
      .filter((id: unknown): id is string => typeof id === "string"))];
    if (recipientIds.length === 0) return json({ success: true, sent: 0, total: 0, failed: 0 });

    const { data: devices, error: deviceError } = await admin
      .from("device_tokens")
      .select("id,user_id,fcm_token")
      .eq("platform", "android")
      .in("user_id", recipientIds);
    if (deviceError) {
      console.error("Chat notification device lookup failed:", deviceError.code, deviceError.message);
      return json({ error: "Could not load recipient devices.", stage: "device_lookup" }, 502);
    }
    if (!devices || devices.length === 0) {
      console.log("No registered Android devices for chat recipients.", { recipient_count: recipientIds.length });
      return json({ success: true, sent: 0, total: 0, failed: 0 });
    }

    const serviceAccount = JSON.parse(serviceAccountRaw);
    const projectId = serviceAccount.project_id;
    const clientEmail = serviceAccount.client_email;
    const privateKey = serviceAccount.private_key;
    if (!projectId || !clientEmail || !privateKey) {
      console.error("Firebase service account JSON is missing required fields.");
      return json({ error: "Firebase server configuration is incomplete." }, 500);
    }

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
    const oauthData = await oauthResponse.json().catch(() => ({}));
    if (!oauthResponse.ok || !oauthData.access_token) {
      console.error("Firebase OAuth failed:", oauthData.error ?? "unknown");
      return json({ error: "Could not obtain Firebase access token.", stage: "firebase_oauth" }, 502);
    }

    const title = senderName;
    const results = await Promise.all(devices.map(async (device: {
      id: string; user_id: string; fcm_token: string;
    }) => {
      try {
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
                // Data-only HIGH priority messages invoke onMessageReceived in background.
                data: {
                  type: "chat_message",
                  title,
                  sender_name: senderName,
                  message_body: messagePreview,
                  message_id: message.id,
                  conversation_id: message.conversation_id,
                },
                android: {
                  priority: "HIGH",
                  ttl: "86400s",
                },
              },
            }),
          },
        );
        const fcmBody = await response.json().catch(() => ({}));
        if (!response.ok) {
          const fcmCode = fcmBody?.error?.details?.find((item: any) =>
            item?.["@type"] === "type.googleapis.com/google.firebase.fcm.v1.FcmError"
          )?.errorCode ?? fcmBody?.error?.status ?? "FCM_SEND_FAILED";
          console.error("FCM chat delivery failed:", {
            user_id: device.user_id,
            http_status: response.status,
            error_code: fcmCode,
            message: String(fcmBody?.error?.message ?? "").slice(0, 180),
          });
          if (fcmCode === "UNREGISTERED") {
            const { error: deleteError } = await admin.from("device_tokens").delete().eq("id", device.id);
            if (deleteError) console.warn("Could not remove stale FCM token:", deleteError.code);
          }
          return false;
        }

        // FCM acceptance is not the same as device delivery. Android writes
        // delivered_at after its FirebaseMessagingService receives this message.
        return true;
      } catch (error) {
        console.error("FCM chat send threw an error:", {
          user_id: device.user_id,
          message: error instanceof Error ? error.message : "Unknown error",
        });
        return false;
      }
    }));

    const sent = results.filter(Boolean).length;
    const failed = results.length - sent;
    console.log("Chat FCM send completed.", {
      message_id: message.id,
      recipient_count: recipientIds.length,
      device_count: devices.length,
      sent,
      failed,
    });
    return json({ success: sent > 0, sent, total: devices.length, failed });
  } catch (error) {
    console.error("Chat notification error:", error);
    return json({
      error: "Unexpected server error while sending chat notifications.",
      detail: error instanceof Error ? error.message.slice(0, 180) : "Unknown error",
    }, 500);
  }
});
