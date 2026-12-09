# Backend Services

Teddy-WebApp uses Supabase as its current backend. The Android client calls Supabase Auth, PostgreSQL/REST and Realtime directly for supported operations. Supabase Edge Functions provide selected server-authorized workflows.

The separate Cloudflare Workers API and browser dashboard are **not implemented** and are not part of the current Android request path.

## Edge Functions

Source lives in `backend/supabase/functions/`.

| Function | Responsibility |
|---|---|
| `imagekit-profile-media-upload` | Authenticates the user and performs validated profile media uploads using server-held ImageKit credentials. |
| `imagekit-profile-media-cleanup` | Validates and removes eligible replaced profile media. |
| `imagekit-profile-upload-auth` | Legacy direct-upload endpoint; intentionally disabled and returns HTTP 410. Do not restore the old client-side signing flow. |
| `register-device-token` | Authenticates device registration and maintains the server-side FCM device registry. |
| `manage-notification-topics` | Manages the supported FCM topic preference/subscription workflow. |
| `send-chat-message-notification` | Handles push notification delivery for chat events. |
| `send-push-notification` | Provides administrator-authorized push broadcasts, history and per-device delivery diagnostics. |

Always inspect the current function source and deployed function configuration before changing or redeploying an endpoint. Verify JWT settings, caller authorization and required secrets independently.

## Server-side secrets

Depending on the function, privileged configuration may include:
- `SUPABASE_SERVICE_ROLE_KEY`
- `FIREBASE_SERVICE_ACCOUNT_JSON`
- `IMAGEKIT_PRIVATE_KEY`
- Other provider credentials required by the deployed function

Store these only in Supabase Edge Function secrets or the appropriate private provider configuration. Never place them in Android code, public web assets, committed environment files or Teddy-UI.

The Android app must use only the Supabase publishable/anon client key. RLS and server-side authorization—not secrecy of a client key—must protect user data and privileged operations.

## Database migrations

**Canonical migration source:** `supabase/migrations/`.

The separate `backend/supabase/migrations/` directory contains retained historical/legacy migration files. It must not be treated as a second automatically applied migration stream. Do not delete, rename, merge or replay those files without auditing the live Supabase migration ledger and the contents of both directories.

Before a database change:
1. Inspect both migration directories.
2. Inspect the live schema, grants, RLS policies and function definitions.
3. Add a new uniquely timestamped migration under the canonical root directory.
4. Review the SQL for ownership, least privilege, safe search paths and rollback implications.
5. Apply only after the change is explicitly approved and the target project is confirmed.
6. Verify the live result and record it in the project context.

## Android FCM client

The Android app registers installation-scoped FCM tokens against the authenticated account. Token handling and notification diagnostics must not expose raw FCM tokens or server credentials in UI/logs.

## Verification boundary

A repository source review does not prove deployed Edge Function settings, secret configuration, database grants, RLS behavior or end-to-end notification delivery. Record source review, deployment state, database verification and device testing separately.
