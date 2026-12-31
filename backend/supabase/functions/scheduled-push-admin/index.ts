import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2";
import { importPKCS8, SignJWT } from "npm:jose@5.9.6";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-scheduler-secret",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};
const json = (data: unknown, status = 200) =>
  new Response(JSON.stringify(data), { status, headers: { ...cors, "Content-Type": "application/json" } });
const MAX_IMAGE_BYTES = 1024 * 1024;
type ScheduledRow = {
  id: string; admin_user_id: string; title: string; body: string;
  audience: "all_users" | "selected_users"; recipient_emails: string[];
  image_url: string | null; scheduled_at: string; attempts: number;
};
type Device = { id: string; user_id: string; fcm_token: string; platform: string; installation_id: string | null };

function supabaseHeaders(key: string) {
  return { apikey: key, Authorization: `Bearer ${key}` };
}
async function adminSession(req: Request, url: string, anon: string, service: string) {
  const auth = req.headers.get("Authorization");
  if (!auth?.startsWith("Bearer ")) throw new Error("Missing user session.");
  const verified = await fetch(url + "/auth/v1/user", { headers: { apikey: anon, Authorization: auth } });
  if (!verified.ok) throw new Error("Invalid or expired user session.");
  const user = await verified.json();
  if (!user?.id) throw new Error("Could not verify signed-in user.");
  const check = await fetch(url + "/rest/v1/admin_users?select=user_id&user_id=eq." +
    encodeURIComponent(user.id) + "&limit=1", { headers: supabaseHeaders(service) });
  if (!check.ok) throw new Error("Could not verify administrator access.");
  const rows = await check.json();
  if (!Array.isArray(rows) || !rows.some((row: any) => row.user_id === user.id)) {
    throw new Error("Administrator access required.");
  }
  return user as { id: string; email?: string };
}
async function getAllUsers(url: string, service: string) {
  const users: any[] = [];
  for (let page = 1; page <= 100; page++) {
    const response = await fetch(`${url}/auth/v1/admin/users?page=${page}&per_page=1000`, {
      headers: supabaseHeaders(service),
    });
    if (!response.ok) throw new Error("Could not load recipient accounts.");
    const data = await response.json();
    const batch = Array.isArray(data.users) ? data.users : [];
    users.push(...batch);
    if (batch.length < 1000) break;
  }
  return users;
}
let cachedToken: { token: string; expires: number } | null = null;
async function firebaseToken() {
  if (cachedToken && cachedToken.expires > Date.now() + 60_000) return cachedToken.token;
  const raw = Deno.env.get("FIREBASE_SERVICE_ACCOUNT_JSON");
  if (!raw) throw new Error("Firebase server configuration is incomplete.");
  const account = JSON.parse(raw);
  if (!account.project_id || !account.client_email || !account.private_key) {
    throw new Error("Firebase service account is incomplete.");
  }
  const key = await importPKCS8(account.private_key, "RS256");
  const now = Math.floor(Date.now() / 1000);
  const assertion = await new SignJWT({ scope: "https://www.googleapis.com/auth/firebase.messaging" })
    .setProtectedHeader({ alg: "RS256", typ: "JWT" })
    .setIssuer(account.client_email).setSubject(account.client_email)
    .setAudience("https://oauth2.googleapis.com/token")
    .setIssuedAt(now).setExpirationTime(now + 3600).sign(key);
  const response = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion,
    }),
  });
  const data = await response.json().catch(() => ({}));
  if (!response.ok || !data.access_token) throw new Error("Could not obtain Firebase access token.");
  cachedToken = { token: data.access_token, expires: Date.now() + 3_500_000 };
  return data.access_token as string;
}
async function sendOne(device: Device, row: ScheduledRow, token: string, projectId: string) {
  const notification: Record<string, string> = { title: row.title, body: row.body };
  if (row.image_url) notification.image = row.image_url;
  const message: any = {
    token: device.fcm_token,
    notification,
    data: { title: row.title, body: row.body, type: "admin_broadcast", image_url: row.image_url ?? "" },
    android: { priority: "HIGH", ttl: "604800s" },
  };
  const response = await fetch(`https://fcm.googleapis.com/v1/projects/${projectId}/messages:send`, {
    method: "POST",
    headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
    body: JSON.stringify({ message }),
  });
  const result = await response.json().catch(() => ({}));
  return { user_id: device.user_id, device_token_id: device.id, token_suffix: device.fcm_token.slice(-6),
    success: response.ok, http_status: response.status,
    error_code: response.ok ? null : (result?.error?.status ?? "FCM_ERROR"),
    error_message: response.ok ? null : String(result?.error?.message ?? "FCM rejected message").slice(0, 200),
    fcm_message_name: response.ok ? (result?.name ?? null) : null, attempts: 1, stale_token_removed: false };
}
async function processScheduled(row: ScheduledRow, url: string, service: string) {
  try {
    const users = await getAllUsers(url, service);
    const recipients = row.audience === "selected_users"
      ? users.filter((u) => row.recipient_emails.some((email) =>
          String(u.email ?? "").toLowerCase() === email.toLowerCase()))
      : users;
    if (row.audience === "selected_users" && recipients.length !== row.recipient_emails.length) {
      throw new Error("One or more selected recipient accounts no longer exist.");
    }
    const userIds = [...new Set(recipients.map((u) => u.id).filter((id) => typeof id === "string"))];
    if (!userIds.length) throw new Error("No recipient accounts were found.");
    for (let i = 0; i < userIds.length; i += 500) {
      const batch = userIds.slice(i, i + 500).map((user_id) => ({
        user_id, title: row.title, body: row.body,
      }));
      const saved = await fetch(url + "/rest/v1/user_notifications", {
        method: "POST", headers: { ...supabaseHeaders(service), "Content-Type": "application/json", Prefer: "return=minimal" },
        body: JSON.stringify(batch),
      });
      if (!saved.ok) throw new Error("Could not save in-app notification copies.");
    }
    const filter = userIds.join(",");
    const tokenUrl = new URL(url + "/rest/v1/device_tokens");
    tokenUrl.searchParams.set("select", "id,user_id,fcm_token,platform,installation_id");
    tokenUrl.searchParams.set("platform", "eq.android");
    if (row.audience === "selected_users") tokenUrl.searchParams.set("user_id", `in.(${filter})`);
    const tokenResponse = await fetch(tokenUrl, { headers: supabaseHeaders(service) });
    if (!tokenResponse.ok) throw new Error("Could not load registered Android devices.");
    const devices = await tokenResponse.json() as Device[];
    const results: any[] = [];
    if (devices.length) {
      const account = JSON.parse(Deno.env.get("FIREBASE_SERVICE_ACCOUNT_JSON") ?? "{}");
      const token = await firebaseToken();
      for (let i = 0; i < devices.length; i += 10) {
        const batch = await Promise.all(devices.slice(i, i + 10).map((device) =>
          sendOne(device, row, token, account.project_id)));
        results.push(...batch);
      }
    }
    const sent = results.filter((r) => r.success).length;
    const failed = results.length - sent;
    const history = await fetch(url + "/rest/v1/notification_history", {
      method: "POST",
      headers: { ...supabaseHeaders(service), "Content-Type": "application/json", Prefer: "return=representation" },
      body: JSON.stringify({
        admin_user_id: row.admin_user_id, title: row.title, body: row.body,
        audience: row.audience, total_devices: devices.length, sent_count: sent, failed_count: failed,
        delivery_details: results,
      }),
    });
    const historyRows = history.ok ? await history.json().catch(() => []) : [];
    const historyId = Array.isArray(historyRows) ? historyRows[0]?.id : null;
    if (results.length && historyId) {
      const attempts = results.map((r, i) => ({
        notification_id: historyId, user_id: r.user_id, device_token_id: r.device_token_id,
        installation_id: devices.find((d) => d.id === r.device_token_id)?.installation_id ?? null,
        token_suffix: r.token_suffix, success: r.success, http_status: r.http_status,
        error_code: r.error_code, error_message: r.error_message, fcm_message_name: r.fcm_message_name,
        attempts: r.attempts, stale_token_removed: false,
      }));
      await fetch(url + "/rest/v1/notification_delivery_attempts", {
        method: "POST",
        headers: { ...supabaseHeaders(service), "Content-Type": "application/json", Prefer: "return=minimal" },
        body: JSON.stringify(attempts),
      });
    }
    await fetch(url + "/rest/v1/scheduled_push_notifications?id=eq." + row.id, {
      method: "PATCH",
      headers: { ...supabaseHeaders(service), "Content-Type": "application/json", Prefer: "return=minimal" },
      body: JSON.stringify({
        status: failed === 0 ? "sent" : "failed", total_devices: devices.length,
        sent_count: sent, failed_count: failed, sent_at: new Date().toISOString(),
        history_id: historyId, last_error: history.ok ? null : "Notification history could not be saved.",
      }),
    });
    return { id: row.id, status: failed === 0 ? "sent" : "failed", total: devices.length, sent, failed };
  } catch (error) {
    const message = error instanceof Error ? error.message : "Scheduled notification failed.";
    await fetch(url + "/rest/v1/scheduled_push_notifications?id=eq." + row.id, {
      method: "PATCH",
      headers: { ...supabaseHeaders(service), "Content-Type": "application/json", Prefer: "return=minimal" },
      body: JSON.stringify({ status: "failed", last_error: message.slice(0, 300) }),
    });
    return { id: row.id, status: "failed", error: message };
  }
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return json({ error: "Method not allowed." }, 405);
  const url = Deno.env.get("SUPABASE_URL");
  const anon = Deno.env.get("SUPABASE_ANON_KEY");
  const service = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!url || !anon || !service) return json({ error: "Server configuration is incomplete." }, 500);
  const supabase = createClient(url, service);
  const action = req.headers.get("x-scheduler-secret") ? "dispatch" : "admin";
  try {
    if (action === "dispatch") {
      const secret = req.headers.get("x-scheduler-secret");
      const verify = await fetch(url + "/rest/v1/rpc/verify_scheduled_push_worker_secret", {
        method: "POST", headers: { ...supabaseHeaders(service), "Content-Type": "application/json" },
        body: JSON.stringify({ candidate: secret }),
      });
      if (!verify.ok || await verify.json() !== true) return json({ error: "Unauthorized scheduler." }, 401);
      const claimed = await supabase.rpc("claim_scheduled_push_notifications", { batch_size: 10 });
      if (claimed.error) throw new Error("Could not claim scheduled notifications.");
      const rows = (claimed.data ?? []) as ScheduledRow[];
      const results = [];
      for (const row of rows) results.push(await processScheduled(row, url, service));
      return json({ success: true, claimed: rows.length, results });
    }

    const user = await adminSession(req, url, anon, service);
    const body = req.headers.get("content-type")?.toLowerCase() ?? "";
    if (body.includes("multipart/form-data")) {
      const form = await req.formData();
      const file = form.get("file");
      if (!(file instanceof File)) return json({ error: "Image file is required." }, 400);
      if (file.size < 1 || file.size > MAX_IMAGE_BYTES) return json({ error: "Image must be 1 MB or smaller." }, 413);
      const allowed = new Map([["image/jpeg","jpg"],["image/png","png"],["image/bmp","bmp"]]);
      const ext = allowed.get(file.type);
      if (!ext) return json({ error: "Use a JPEG, PNG or BMP image." }, 415);
      const path = `${user.id}/${crypto.randomUUID()}.${ext}`;
      const upload = await fetch(url + "/storage/v1/object/notification-images/" + path, {
        method: "POST",
        headers: { ...supabaseHeaders(service), "Content-Type": file.type, "x-upsert": "false" },
        body: await file.arrayBuffer(),
      });
      if (!upload.ok) return json({ error: "Could not upload notification image." }, 502);
      return json({ success: true, image_url: url + "/storage/v1/object/public/notification-images/" + path });
    }
    const input = await req.json().catch(() => ({}));
    if (input.action === "schedule") {
      const title = typeof input.title === "string" ? input.title.trim() : "";
      const text = typeof input.body === "string" ? input.body.trim() : "";
      const scheduledAt = typeof input.scheduled_at === "string" ? Date.parse(input.scheduled_at) : NaN;
      if (!title || title.length > 100 || !text || text.length > 500) return json({ error: "Enter a title (1–100) and message (1–500 characters)." }, 400);
      if (!Number.isFinite(scheduledAt) || scheduledAt < Date.now() + 30_000) return json({ error: "Choose a future time at least 30 seconds from now." }, 400);
      const audience = input.audience === "selected_users" ? "selected_users" : "all_users";
      const emails = audience === "selected_users" && Array.isArray(input.recipient_emails)
        ? [...new Set(input.recipient_emails.filter((v: unknown): v is string => typeof v === "string").map((v: string) => v.trim().toLowerCase()).filter(Boolean))]
        : [];
      if (audience === "selected_users" && (!emails.length || emails.length > 100)) return json({ error: "Select 1–100 recipient accounts." }, 400);
      const imageUrl = typeof input.image_url === "string" && input.image_url.startsWith(url + "/storage/v1/object/public/notification-images/")
        ? input.image_url : null;
      if (input.image_url && !imageUrl) return json({ error: "Image must be uploaded to Teddy notification storage." }, 400);
      const inserted = await supabase.from("scheduled_push_notifications").insert({
        admin_user_id: user.id, title, body: text, audience, recipient_emails: emails,
        image_url: imageUrl, scheduled_at: new Date(scheduledAt).toISOString(), timezone: "Asia/Dhaka",
      }).select("id,title,body,audience,recipient_emails,image_url,scheduled_at,timezone,status,created_at").single();
      if (inserted.error) throw new Error("Could not save scheduled notification.");
      return json({ success: true, notification: inserted.data });
    }
    if (input.action === "list") {
      const listed = await supabase.from("scheduled_push_notifications")
        .select("id,title,body,audience,recipient_emails,image_url,scheduled_at,timezone,status,attempts,total_devices,sent_count,failed_count,last_error,created_at,sent_at")
        .eq("admin_user_id", user.id).order("scheduled_at", { ascending: false }).limit(100);
      if (listed.error) throw new Error("Could not load scheduled notifications.");
      return json({ success: true, notifications: listed.data ?? [] });
    }
    if (input.action === "cancel") {
      const id = typeof input.id === "string" ? input.id : "";
      const cancelled = await supabase.rpc("cancel_scheduled_push_notification", {
        notification_id: id, requesting_admin_id: user.id,
      });
      if (cancelled.error) throw new Error("Could not cancel scheduled notification.");
      return json({ success: true, cancelled: cancelled.data === true });
    }
    return json({ error: "Unsupported action." }, 400);
  } catch (error) {
    const message = error instanceof Error ? error.message : "Unexpected server error.";
    const status = message.includes("Administrator access") ? 403 :
      message.includes("session") ? 401 : 400;
    return json({ error: message }, status);
  }
});
