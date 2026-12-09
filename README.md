# Teddy-WebApp

Teddy-WebApp is the official **Main Application** repository for the Teddy project. The active product is a native Android personal-workspace application built with Kotlin and Jetpack Compose.

> **Current status:** The Android application and its Supabase-backed services are implemented and actively developed. The separate browser website and Cloudflare Workers API remain planned work; they are not part of the currently verified Android request path.

## Project responsibilities

- **Teddy-WebApp:** production Android app, business logic, data access, backend integrations, Supabase contracts, security and final UI.
- **[Teddy-UI](https://github.com/teddypro1/Teddy-UI):** isolated UI/UX experimentation and prototype lab. It is not a runtime dependency and must use mock/sample data rather than production credentials or user records.

See [Repository Strategy](docs/REPOSITORY_STRATEGY.md) for the promotion and cross-repository rules.

## Android application

### Technology

- Kotlin and Jetpack Compose
- Material 3
- CodeAssist module configuration in `app/module.toml`
- OkHttp for HTTP operations
- Coil Compose for profile imagery
- Supabase Auth, PostgreSQL, REST and Realtime
- Supabase Edge Functions for privileged server-side workflows
- Android Keystore-backed encryption for protected local session/data flows

### Implemented application areas

- **Workspace and Notes:** create/edit, pinning, search, sorting, Trash, restore, permanent deletion, offline persistence and cloud synchronization.
- **Sync and recovery:** per-account local data, pending sync queues, realtime updates and conflict-copy recovery for concurrent/offline note edits.
- **Messaging:** direct conversations, Chat List and Chat Screen, encrypted local message cache/outbox, realtime updates, delivery/read receipts and notification integration.
- **Profiles:** profile editing, avatar and cover media, social links, privacy/discoverability controls and profile appearance preferences.
- **Notifications:** user inbox, device-token registration, topic preferences and administrator push-notification workflows.
- **Secure Vault:** protected vault data and encryption-related flows.
- **Administration and updates:** administrator tools, delivery diagnostics and in-app update checking.

Feature details and verification status are recorded in `docs/project/PROJECT_CONTEXT.md` and the focused documents under `docs/`.

## Current architecture

```text
Android app
  ├── Supabase Auth
  ├── Supabase PostgreSQL / REST APIs
  ├── Supabase Realtime
  └── Supabase Edge Functions
        ├── Device-token registration
        ├── Notification topic management
        ├── Push and chat notifications
        └── Profile media upload / cleanup

Planned, not currently deployed:
Browser website ──> possible shared API ──> Supabase
```

The Android client communicates directly with Supabase for supported authentication and data operations. Edge Functions handle workflows that require server-side credentials or privileged execution. Do not introduce a Cloudflare Worker into the current request path unless that architecture is separately designed and approved.

## Repository layout

The maintained source layout is documented in [Repository Structure](docs/REPOSITORY_STRUCTURE.md). At a glance:

- `app/` — Android module and application source.
- `backend/supabase/functions/` — Supabase Edge Function source.
- `supabase/migrations/` — canonical database migration history.
- `backend/supabase/migrations/` — retained historical/legacy migration material; not a second migration stream.
- `docs/` — architecture, feature, history and project handoff documentation.
- `reference/codeassist/` — CodeAssist-specific reference material.
- `web/` — website planning only.

## Development workflow

1. Read the canonical [Project Context](docs/project/PROJECT_CONTEXT.md) and relevant feature notes.
2. Inspect the live source and deployed Supabase contract before making behavior or database changes.
3. Keep changes focused and preserve unrelated features.
4. Review the diff for secrets, local IDE state, generated files and unintended changes.
5. Pull the latest `main` source in CodeAssist using **Source Control → Pull**.
6. Run **Build** in CodeAssist and test affected behavior on the device.
7. Record Build and runtime verification separately; a successful compile alone does not prove runtime correctness.

See [Development Workflow](docs/DEVELOPMENT_WORKFLOW.md) for the detailed checklist.

## Security principles

- Use only a Supabase publishable/anon client key in Android. A client key is not an authorization boundary; RLS and server-side authorization must enforce access.
- Never embed Supabase service-role credentials, Firebase service-account JSON, ImageKit private keys, database passwords, access tokens or signing keys in app source.
- Keep privileged credentials in server-side Supabase secrets.
- Keep RLS enabled and verify grants, policies, function security mode and search paths for database access.
- Preserve account isolation for local caches, sync queues and realtime subscriptions.
- Do not commit user data, local IDE history, signing files, environment files or build output.

Read [Security Policy](SECURITY.md) before reporting or handling a vulnerability.

## License and Copyright

**Proprietary software — All Rights Reserved.**

Copyright © 2026 Teddy-WebApp. All rights reserved.

No open-source license is granted for this project. Except for the limited rights GitHub's Terms of Service grant to users to view and fork public repositories within GitHub, no permission is granted to reproduce, modify, distribute, sublicense, or commercially exploit this project's source code or substantial portions of it without prior written permission from the copyright owner.

Making this repository public does not place the project in the public domain and does not grant a general license to reuse its source code.

The Android application may be distributed separately through official releases. Any permission to install or use a released application binary does not grant permission to reuse, copy, modify, or redistribute the source code.
