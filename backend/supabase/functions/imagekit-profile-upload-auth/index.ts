import "jsr:@supabase/functions-js/edge-runtime.d.ts";

// Legacy V1 client-side ImageKit signatures do not bind the destination folder,
// file type, or file size. Disable this endpoint so clients cannot bypass the
// authenticated server-side upload validation in imagekit-profile-media-upload.
Deno.serve((req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", {
      headers: {
        "Access-Control-Allow-Origin": "*",
        "Access-Control-Allow-Headers": "authorization, apikey, x-client-info, content-type",
        "Access-Control-Allow-Methods": "POST, OPTIONS",
      },
    });
  }
  return new Response(JSON.stringify({
    error: "Legacy direct uploads are disabled. Please update Teddy-WebApp to the latest version.",
  }), {
    status: 410,
    headers: { "Content-Type": "application/json", "Cache-Control": "no-store" },
  });
});
