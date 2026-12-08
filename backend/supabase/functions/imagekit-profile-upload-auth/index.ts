import "jsr:@supabase/functions-js/edge-runtime.d.ts";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, x-client-info, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

function json(body: Record<string, unknown>, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json", "Cache-Control": "no-store" },
  });
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "POST") return json({ error: "Method not allowed." }, 405);

  const authorization = req.headers.get("Authorization");
  if (!authorization?.startsWith("Bearer ")) {
    return json({ error: "A signed-in user session is required." }, 401);
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const supabaseKey = Deno.env.get("SUPABASE_ANON_KEY") ?? Deno.env.get("SUPABASE_PUBLISHABLE_KEY");
  const imageKitPrivateKey = Deno.env.get("IMAGEKIT_PRIVATE_KEY");
  const imageKitPublicKey = Deno.env.get("IMAGEKIT_PUBLIC_KEY");

  if (!supabaseUrl || !supabaseKey || !imageKitPrivateKey || !imageKitPublicKey) {
    console.error("ImageKit profile upload authorization is not configured.");
    return json({ error: "Image upload service is not configured yet." }, 503);
  }

  try {
    const userResponse = await fetch(`${supabaseUrl}/auth/v1/user`, {
      headers: { apikey: supabaseKey, Authorization: authorization },
    });
    if (!userResponse.ok) return json({ error: "Invalid or expired user session." }, 401);

    const user = await userResponse.json();
    if (typeof user?.id !== "string") {
      return json({ error: "Authenticated user could not be verified." }, 401);
    }

    // ImageKit requires HMAC-SHA1(token + expire) signed with the private key.
    // Keep this key exclusively in Supabase Edge Function secrets.
    const token = crypto.randomUUID();
    const expire = Math.floor(Date.now() / 1000) + 5 * 60;
    const signingKey = await crypto.subtle.importKey(
      "raw",
      new TextEncoder().encode(imageKitPrivateKey),
      { name: "HMAC", hash: "SHA-1" },
      false,
      ["sign"],
    );
    const signatureBytes = await crypto.subtle.sign(
      "HMAC",
      signingKey,
      new TextEncoder().encode(token + String(expire)),
    );
    const signature = Array.from(new Uint8Array(signatureBytes))
      .map((value) => value.toString(16).padStart(2, "0"))
      .join("");

    return json({ token, expire, signature, publicKey: imageKitPublicKey });
  } catch (error) {
    console.error("ImageKit upload auth generation failed:", error);
    return json({ error: "Could not generate upload authorization." }, 500);
  }
});
