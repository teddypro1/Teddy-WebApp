(async function () {
  const ribbon = document.createElement("div");
  ribbon.className = "new-year-ribbon";
  ribbon.setAttribute("role", "status");
  ribbon.innerHTML = '<span aria-hidden="true">✦</span><span>Happy New Year 2027 · নতুন বছরের শুভেচ্ছা</span><span aria-hidden="true">✦</span>';
  const header = document.querySelector(".site-header");
  if (header) header.parentNode.insertBefore(ribbon, header);

  try {
    const response = await fetch("./new-year-window.json", { cache: "no-store" });
    if (!response.ok) return;
    const windowInfo = await response.json();
    const expiresAt = Date.parse(windowInfo.expires_at || "");
    const publishedAt = Date.parse(windowInfo.published_at || "");
    const now = Date.now();
    if (!Number.isFinite(expiresAt) || !Number.isFinite(publishedAt) ||
        now < publishedAt || now >= expiresAt) return;

    document.body.classList.add("new-year-active");
    window.setTimeout(() => document.body.classList.remove("new-year-active"), expiresAt - now);
  } catch (_) {
    // If the temporary window config is unavailable, preserve the original landing page.
  }
})();
