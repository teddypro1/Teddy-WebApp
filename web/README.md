# Teddy Website

**Status: Initial static landing page.**

This directory contains the browser-facing Teddy website and is deployed independently from the Android application through Cloudflare Pages.

## Hosting

- Platform: Cloudflare Pages
- Project: `teddy-website`
- Public hostname: `https://teddy-website.pages.dev`
- Repository: `teddypro1/Teddy-WebApp`
- Production branch: `main`
- Pages root directory: `web`
- Build command: none (static HTML/CSS)
- Build output directory: `.`

## Local preview

Open `index.html` directly in a browser, or run a local static server from this directory, for example:

```sh
python3 -m http.server 8000
```

Then visit `http://localhost:8000`.

## Scope and safety

- Website files remain isolated in `web/`; do not move or modify Android application files for website-only work.
- The current page is informational. It does not implement browser authentication, messaging, notes synchronization, or API calls.
- Do not add Supabase service-role keys, private API keys, signing keys, or other secrets to public website assets.
- Privacy Policy, Terms of Service, app download, and email verification routes should be added only after their exact requirements and destinations are reviewed.
- Keep product claims aligned with functionality verified in the Android application.

## Files

- `index.html` — landing page content and semantic structure.
- `styles.css` — responsive visual design.
