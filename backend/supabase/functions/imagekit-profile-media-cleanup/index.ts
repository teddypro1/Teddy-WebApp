import "jsr:@supabase/functions-js/edge-runtime.d.ts";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, x-client-info, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};
const IMAGEKIT_API = "https://api.imagekit.io/v1";

function json(body: Record<string, unknown>, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json", "Cache-Control": "no-store" },
  });
}

function imagePath(value: unknown): string | null {
  if (typeof value !== "string" || !value.startsWith("https://ik.imagekit.io/teddylab/")) return null;
  try { return new URL(value).pathname; } catch { return null; }
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "POST") return json({ error: "Method not allowed." }, 405);

  const authorization = req.headers.get("Authorization");
  if (!authorization?.startsWith("Bearer ")) return json({ error: "A signed-in user session is required." }, 401);

  try {
    const supabaseUrl = Deno.env.get("SUPABASE_URL");
    const supabaseKey = Deno.env.get("SUPABASE_ANON_KEY") ?? Deno.env.get("SUPABASE_PUBLISHABLE_KEY");
    const privateKey = Deno.env.get("IMAGEKIT_PRIVATE_KEY");
    if (!supabaseUrl || !supabaseKey || !privateKey) {
      console.error("Profile media cleanup is not configured.");
      return json({ error: "Profile media cleanup is not configured." }, 503);
    }

    const authResponse = await fetch(`${supabaseUrl}/auth/v1/user`, {
      headers: { apikey: supabaseKey, Authorization: authorization },
    });
    if (!authResponse.ok) return json({ error: "Invalid or expired user session." }, 401);
    const user = await authResponse.json();
    if (typeof user?.id !== "string") return json({ error: "Could not verify account identity." }, 401);

    const headers = { apikey: supabaseKey, Authorization: authorization, Accept: "application/json" };
    const profileUrl = new URL(`${supabaseUrl}/rest/v1/profiles`);
    profileUrl.searchParams.set("select", "avatar_url");
    profileUrl.searchParams.set("id", `eq.${user.id}`);
    profileUrl.searchParams.set("limit", "1");
    const profileResponse = await fetch(profileUrl, { headers });
    if (!profileResponse.ok) return json({ error: "Could not verify the saved profile photo. No files were deleted." }, 502);
    const profiles = await profileResponse.json();
    if (!Array.isArray(profiles) || profiles.length !== 1) {
      return json({ error: "Saved profile was not found. No files were deleted." }, 409);
    }

    const customUrl = new URL(`${supabaseUrl}/rest/v1/profile_customizations`);
    customUrl.searchParams.set("select", "cover_url");
    customUrl.searchParams.set("user_id", `eq.${user.id}`);
    customUrl.searchParams.set("limit", "1");
    const customResponse = await fetch(customUrl, { headers });
    if (!customResponse.ok) return json({ error: "Could not verify the saved cover photo. No files were deleted." }, 502);
    const customizations = await customResponse.json();
    if (!Array.isArray(customizations)) {
      return json({ error: "Could not verify profile customization. No files were deleted." }, 502);
    }

    const activePaths = new Set<string>();
    const avatarPath = imagePath(profiles[0].avatar_url);
    if (avatarPath) activePaths.add(avatarPath);
    const coverPath = imagePath(customizations[0]?.cover_url);
    if (coverPath) activePaths.add(coverPath);

    const folder = `/profiles/${user.id}`;
    const imageKitAuth = `Basic ${btoa(privateKey + ":")}`;
    const listUrl = new URL(`${IMAGEKIT_API}/files`);
    listUrl.searchParams.set("path", folder + "/");
    listUrl.searchParams.set("type", "file");
    listUrl.searchParams.set("limit", "1000");
    listUrl.searchParams.set("skip", "0");

    const listResponse = await fetch(listUrl, { headers: { Authorization: imageKitAuth, Accept: "application/json" } });
    if (!listResponse.ok) {
      console.error("ImageKit asset listing failed:", listResponse.status);
      return json({ error: "Could not list your profile images. No files were deleted." }, 502);
    }
    const assets = await listResponse.json();
    if (!Array.isArray(assets)) return json({ error: "ImageKit returned an unexpected asset list. No files were deleted." }, 502);

    let deletedCount = 0;
    let failedCount = 0;
    for (const asset of assets) {
      const fileId = typeof asset?.fileId === "string" ? asset.fileId : "";
      const filePath = typeof asset?.filePath === "string" ? asset.filePath : "";
      const tags = Array.isArray(asset?.tags) ? asset.tags : [];
      const assetUrlPath = imagePath(asset?.url);
      const managedTag = tags.includes("profile-avatar") || tags.includes("profile-cover");
      const belongsToUserFolder = filePath.startsWith(folder + "/");
      if (!fileId || !managedTag || !belongsToUserFolder || (assetUrlPath && activePaths.has(assetUrlPath))) continue;

      const deleteResponse = await fetch(`${IMAGEKIT_API}/files/${encodeURIComponent(fileId)}`, {
        method: "DELETE",
        headers: { Authorization: imageKitAuth, Accept: "application/json" },
      });
      if (deleteResponse.ok || deleteResponse.status === 404) deletedCount++;
      else failedCount++;
    }

    return json({
      success: true,
      deletedCount,
      failedCount,
      message: failedCount > 0 ? "Some old images could not be deleted and will be retried on the next save." : "Old profile images cleaned.",
    });
  } catch (error) {
    console.error("Profile media cleanup failed:", error);
    return json({ error: "Could not safely clean old profile images." }, 500);
  }
});
