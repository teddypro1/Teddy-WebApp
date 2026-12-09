# Teddy-WebApp — ImageKit Implementation Notes

Last updated: 2026-12-08

## Account configuration (confirmed)
- ImageKit plan: Free.
- Media Library Region: Singapore.
- ImageKit ID: `teddylab`.
- URL Endpoint: `https://ik.imagekit.io/teddylab`.
- User has confirmed that both Public and Private API Keys are visible in the ImageKit dashboard. Key values must never be placed in this file, chat, GitHub, Android source, or logs.
- Required Supabase Edge Function secrets (to be added by the user in Supabase Dashboard): `IMAGEKIT_PRIVATE_KEY`, `IMAGEKIT_PUBLIC_KEY`.

## Inspection findings before implementation
- The live Supabase project is `axklmzuepqcbxsbxvtdn`, status ACTIVE_HEALTHY, PostgreSQL 17.
- Live `public.profiles` contains `id`, `full_name`, `username`, `bio`, `avatar_url`, `created_at`, `updated_at`; RLS is enabled.
- Live profile policies allow authenticated users to insert/update their own profile, and allow profile reads for self or active conversation peers.
- No ImageKit-specific profile fields or media tables exist. Phase 1 can retain `profiles.avatar_url`; no database migration is included in this change.
- Existing Profile UI displays `avatar_url` using Coil. Profile Editor previously offered only a manual avatar URL field.
- Profile state and save flow are hosted in `MainActivity.kt`; profile persistence uses `SupabaseProfilesApi.saveProfile`.
- Active Edge Functions are `register-device-token`, `send-chat-message-notification`, `send-push-notification`, and `manage-notification-topics`; existing functions use JWT verification.
- Both migration directories were inspected: `backend/supabase/migrations/` and `supabase/migrations/`. No media migration was added.
- Existing Profile RLS and notification/messaging Edge Functions are not modified.

## Phase 1 — Profile Picture Upload (initial source implementation)
- Add a new authenticated Edge Function source: `backend/supabase/functions/imagekit-profile-upload-auth/index.ts`.
- It verifies the bearer session through Supabase Auth, then creates a short-lived (5-minute) ImageKit upload token and HMAC-SHA1 signature.
- The ImageKit Private API Key is read only from the Edge Function environment. The response includes only token, expiry, signature and Public API Key.
- Add `ImageKitProfileUploadApi.kt` to Android. It uses the authenticated Edge Function to obtain upload credentials, then uploads JPEG/PNG/WebP files directly to ImageKit's Upload API.
- Client-side image size is limited to 5 MB; uploaded assets use a per-user `/profiles/<user-id>` folder, unique filenames, and the existing `profiles.avatar_url` field after the user saves the Profile.
- Profile Editor gains an Android Photo Picker action, upload status and image preview using the existing avatar image display. Save is disabled while upload is running.
- Cropping is not included in this first source change; treat crop UI as a follow-up after the basic picker/upload/save flow is verified.
- The app enforces the 5 MB and JPEG/PNG/WebP checks for normal UI use. These client checks are not a security boundary: the short-lived ImageKit upload signature does not cryptographically bind the folder, MIME type or size. Before broad public rollout, add an ImageKit Path Policy or move upload through a server-validated proxy to enforce allowed paths/types/size.
- The old avatar URL input and existing Profile fields remain available.
- The new Edge Function source is committed to GitHub but is not deployed until the required secrets are configured.
- No ImageKit API key values, database migrations, schema changes, or production media changes are included.

## Source checkpoint
- Initial implementation committed to `main` as `758d0fc063d71dd9ec6144e94e3c8d983124a546`; Photo Picker compatibility and failed-upload avatar-state handling follow-ups committed as `7990c35262e137b32b606be4d95ac4dfeec98b69` and `930cf03cfe7136b3356da3d10f59618403825042`.

## Remaining setup and verification
1. In Supabase Dashboard → Project → Edge Functions → Secrets, add:
   - `IMAGEKIT_PRIVATE_KEY` = ImageKit Private API Key.
   - `IMAGEKIT_PUBLIC_KEY` = ImageKit Public API Key.
   Do not send either value in chat.
2. After the user confirms the secrets are saved, deploy the new function with JWT verification enabled.
3. Verify unauthenticated requests are rejected and authenticated requests return a short-lived token/signature without exposing the private key. Also configure and verify server-side upload policy enforcement before broad public release.
4. Pull the Android source in CodeAssist, build, then test on device: select image, upload, preview, save profile, reopen Profile, and verify the new avatar loads.
5. Test invalid MIME type, image larger than 5 MB, network failure and upload-auth failure.
6. Old uploaded avatar assets are not deleted in this initial implementation. Do not delete the old asset until new URL persistence and rendering are verified. Orphan cleanup and safe replacement/deletion need a separate follow-up.
7. No chat image attachment implementation is included yet. Start Phase 2 only after Phase 1 is confirmed working.

## User documentation preference
- If the master context document becomes unwieldy, create a separate focused document for substantial feature details and link it from the master document.
- Keep the master document as the canonical index/context, and update it with concise status, decisions, links and implementation gates.
- Preserve the original master documentation; do not truncate or replace it when appending updates.
- Record significant project decisions, source changes, deployment state, test status, and pending user actions in the appropriate documentation.


## Successful device test and live database verification (2026-12-08)

### User-confirmed app test
- User confirmed CodeAssist Android Build completed successfully.
- The Photo Picker control appeared in Profile Editor.
- User selected a photo, saw the upload status, pressed Save Profile, then reopened/checked the profile and confirmed the new avatar remained visible.
- Therefore the Phase 1 Profile Picture upload/save/render flow is confirmed working on the user's device.

### Avatar URL field compatibility
- The existing **Avatar Image URL (optional)** field is intentionally retained beside the Photo Picker.
- Both the manual URL field and the ImageKit upload flow feed the same existing `profiles.avatar_url` value through the existing profile save operation.
- This is not a database/schema conflict. If a user manually changes the URL and saves after an upload, the last saved URL is the active avatar reference.
- No additional ImageKit-specific profile columns or media table were added.

### Live Supabase check (read-only)
- Re-inspected the live `public.profiles` columns: `id`, `full_name`, `username`, `bio`, `avatar_url`, `created_at`, `updated_at`.
- A read-only query found **2 profile records** with `avatar_url` values under `https://ik.imagekit.io/teddylab/`.
- Both matching values resolve to host `ik.imagekit.io`; latest matching profile `updated_at`: `2026-12-08 16:49:21.074469+00` (UTC).
- Full URLs, profile IDs and personal profile data were deliberately not copied into this document.
- This confirms Supabase has persisted ImageKit URL references. Image bytes are stored by ImageKit; the ImageKit Media Library itself was not independently queried via its API during this verification.
- No SQL writes, schema changes, RLS/policy changes or migrations were performed.

### Remaining follow-ups
- Crop UI is not part of the first verified iteration.
- Server-side enforcement of upload folder, MIME type and size remains a hardening item; current client checks alone are not a security boundary.
- Safe old-avatar replacement/deletion and orphan cleanup remain pending. Do not delete the previous asset until a replacement URL is confirmed saved and rendered.
- Chat image attachments remain Phase 2; not implemented.


## 2026-12-09 — Profile media hardening and lifecycle follow-up

The four Profile follow-up items are implemented in source as one change-set; Chat Image Attachments remain excluded.

- Photo Picker now opens an in-app crop editor with pan, zoom, and 90-degree rotation. Avatar crops export to 512×512 JPEG; cover crops export to 1280×720 JPEG.
- Profile customization persists cover URL, website/Instagram/Facebook/GitHub links, discoverability, bio/social-link visibility, and a profile-only accent choice in the new owner-protected public.profile_customizations table.
- Live migration 20261209044419_profile_customizations_and_discovery_privacy was applied. The updated authenticated search_public_profiles RPC respects the three privacy settings while preserving existing defaults for users without a customization row.
- The old V1 client-side upload-signature path is disabled (HTTP 410) because it did not bind the folder, MIME type, or size.
- New imagekit-profile-media-upload authenticates the user, checks the actual JPEG/PNG/WebP byte signature and 5 MB limit, derives the user folder and tags server-side, and uploads to ImageKit using the private key only inside the Edge Function.
- New imagekit-profile-media-cleanup reads the saved avatar and cover URLs, lists only the authenticated user's /profiles/<user-id> folder, and deletes only old tagged profile-avatar/profile-cover assets that are no longer referenced. It fails closed if saved URLs or the asset list cannot be verified.
- The ImageKit Path Policy feature is not used because ImageKit documents it as Enterprise-only. Server-side validation is handled by the Supabase upload proxy.
- Required existing secret: IMAGEKIT_PRIVATE_KEY. Supabase URL and anon/publishable key are read from the Edge Function environment. IMAGEKIT_PUBLIC_KEY is no longer needed by the new server-side upload flow.
- Source documentation: PROFILE_CUSTOMIZATION_AND_MEDIA_HARDENING.md.
- Edge Functions are deployed and ACTIVE with JWT verification enabled: imagekit-profile-media-upload v3, imagekit-profile-media-cleanup v2, and imagekit-profile-upload-auth v2 (legacy endpoint returns HTTP 410). Android Build/device regression tests remain pending user confirmation.
- No chat attachment table, chat media storage, or messaging upload/rendering behavior is included.
