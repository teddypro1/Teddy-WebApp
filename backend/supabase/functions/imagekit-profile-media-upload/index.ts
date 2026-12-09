import "jsr:@supabase/functions-js/edge-runtime.d.ts";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, x-client-info, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};
const MAX_IMAGE_BYTES = 5 * 1024 * 1024;
const IMAGEKIT_UPLOAD_URL = "https://upload.imagekit.io/api/v1/files/upload";
const IMAGEKIT_ENDPOINT = "https://ik.imagekit.io/teddylab/";

function json(body: Record<string, unknown>, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json", "Cache-Control": "no-store" },
  });
}

async function authenticate(req: Request) {
  const authorization = req.headers.get("Authorization");
  if (!authorization?.startsWith("Bearer ")) return null;
  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const supabaseKey = Deno.env.get("SUPABASE_ANON_KEY") ?? Deno.env.get("SUPABASE_PUBLISHABLE_KEY");
  if (!supabaseUrl || !supabaseKey) throw new Error("Supabase authentication is not configured.");
  const response = await fetch(`${supabaseUrl}/auth/v1/user`, {
    headers: { apikey: supabaseKey, Authorization: authorization },
  });
  if (!response.ok) return null;
  const user = await response.json();
  return typeof user?.id === "string" ? { id: user.id, authorization, supabaseUrl, supabaseKey } : null;
}

function detectMime(bytes: Uint8Array): string | null {
  if (bytes.length >= 3 && bytes[0] === 0xff && bytes[1] === 0xd8 && bytes[2] === 0xff) return "image/jpeg";
  const png = [0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a];
  if (bytes.length >= 8 && png.every((value, index) => bytes[index] === value)) return "image/png";
  if (bytes.length >= 12 &&
      String.fromCharCode(...bytes.slice(0, 4)) === "RIFF" &&
      String.fromCharCode(...bytes.slice(8, 12)) === "WEBP") return "image/webp";
  return null;
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "POST") return json({ error: "Method not allowed." }, 405);

  try {
    const declaredLength = Number(req.headers.get("content-length") ?? "0");
    if (Number.isFinite(declaredLength) && declaredLength > MAX_IMAGE_BYTES + 256 * 1024) {
      return json({ error: "Profile images must be 5 MB or smaller." }, 413);
    }

    const auth = await authenticate(req);
    if (!auth) return json({ error: "A valid signed-in session is required." }, 401);

    const privateKey = Deno.env.get("IMAGEKIT_PRIVATE_KEY");
    if (!privateKey) {
      console.error("ImageKit private key is not configured.");
      return json({ error: "Image upload service is not configured." }, 503);
    }

    const reader = req.body?.getReader();
    if (!reader) return json({ error: "A multipart image upload is required." }, 400);
    const chunks: Uint8Array[] = [];
    let totalBytes = 0;
    try {
      while (true) {
        const { done, value } = await reader.read();
        if (done) break;
        totalBytes += value.byteLength;
        if (totalBytes > MAX_IMAGE_BYTES + 256 * 1024) {
          await reader.cancel();
          return json({ error: "Profile images must be 5 MB or smaller." }, 413);
        }
        chunks.push(value);
      }
    } catch {
      return json({ error: "Could not read the image upload." }, 400);
    }
    const requestBytes = new Uint8Array(totalBytes);
    let requestOffset = 0;
    for (const chunk of chunks) {
      requestBytes.set(chunk, requestOffset);
      requestOffset += chunk.byteLength;
    }

    let form: FormData;
    try {
      const multipartType = req.headers.get("content-type");
      if (!multipartType?.toLowerCase().startsWith("multipart/form-data;")) {
        return json({ error: "A multipart image upload is required." }, 400);
      }
      const parsedRequest = new Request(req.url, {
        method: "POST",
        headers: { "Content-Type": multipartType },
        body: requestBytes,
      });
      form = await parsedRequest.formData();
    } catch {
      return json({ error: "A multipart image upload is required." }, 400);
    }

    const file = form.get("file");
    const purpose = form.get("purpose");
    if (!(file instanceof File)) return json({ error: "Image file is missing." }, 400);
    if (purpose !== "avatar" && purpose !== "cover") return json({ error: "Unsupported profile image purpose." }, 400);
    if (file.size <= 0 || file.size > MAX_IMAGE_BYTES) {
      return json({ error: "Profile images must be between 1 byte and 5 MB." }, 413);
    }

    const bytes = new Uint8Array(await file.arrayBuffer());
    if (bytes.length !== file.size || bytes.length > MAX_IMAGE_BYTES) {
      return json({ error: "Image size validation failed." }, 413);
    }
    const mime = detectMime(bytes);
    if (!mime) return json({ error: "Only valid JPEG, PNG, and WebP images are accepted." }, 415);

    const extension = mime === "image/jpeg" ? "jpg" : mime === "image/png" ? "png" : "webp";
    const fileName = `${purpose}_${crypto.randomUUID()}.${extension}`;
    const folder = `/profiles/${auth.id}`;
    const tag = purpose === "cover" ? "profile-cover" : "profile-avatar";

    const imageKitForm = new FormData();
    imageKitForm.append("file", new Blob([bytes], { type: mime }), fileName);
    imageKitForm.append("fileName", fileName);
    imageKitForm.append("folder", folder);
    imageKitForm.append("useUniqueFileName", "true");
    imageKitForm.append("overwriteFile", "false");
    imageKitForm.append("isPrivateFile", "false");
    imageKitForm.append("tags", tag);
    imageKitForm.append("checks", '"file.mime" IN ["image/jpeg","image/png","image/webp"] AND "file.size" <= 5242880');

    const imageKitResponse = await fetch(IMAGEKIT_UPLOAD_URL, {
      method: "POST",
      headers: { Authorization: `Basic ${btoa(privateKey + ":")}` },
      body: imageKitForm,
    });
    const responseText = await imageKitResponse.text();
    let uploaded: Record<string, unknown> = {};
    try { uploaded = JSON.parse(responseText); } catch { /* handled below */ }

    if (!imageKitResponse.ok) {
      console.error("ImageKit rejected a profile upload:", imageKitResponse.status);
      return json({
        error: typeof uploaded.message === "string" ? uploaded.message : "ImageKit could not store this image.",
      }, imageKitResponse.status >= 500 ? 502 : 400);
    }

    const url = typeof uploaded.url === "string" ? uploaded.url : "";
    const fileId = typeof uploaded.fileId === "string" ? uploaded.fileId : "";
    if (!url.startsWith(IMAGEKIT_ENDPOINT) || !fileId) {
      console.error("ImageKit returned an incomplete or unexpected upload response.");
      return json({ error: "Image service returned an incomplete upload response." }, 502);
    }

    return json({ success: true, url, fileId, purpose, fileName, filePath: uploaded.filePath ?? null });
  } catch (error) {
    console.error("Profile media upload failed:", error);
    return json({ error: "Could not complete profile image upload." }, 500);
  }
});
