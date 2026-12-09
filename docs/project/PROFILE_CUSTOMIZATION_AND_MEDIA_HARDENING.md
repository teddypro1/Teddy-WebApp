# Profile Customization & Image Lifecycle Hardening

Last updated: 2026-12-09

## Scope and status

This follow-up completes the four Profile tasks approved after the Profile overview/editor redesign. Chat Image Attachments are intentionally excluded and remain a separate Phase 2.

- Crop and rotate before upload: implemented in Android source.
- Persisted cover photo, social links, privacy controls, and profile accent: implemented in Android source; the database migration is applied to the live Supabase project.
- Safe replacement/orphan cleanup: implemented and deployed as an authenticated Edge Function; Android device validation is pending.
- Upload security hardening: implemented and deployed as a server-side upload proxy; Android device validation is pending.

## 1. Crop and rotate

- The Android Photo Picker now opens a crop editor before uploading.
- The crop editor supports drag-to-position, zoom, 90-degree rotation, and reset.
- Avatar output is a square 512×512 JPEG.
- Cover output is 1280×720 JPEG (16:9).
- Source decoding is sampled to a maximum 2048px dimension to reduce memory pressure on lower-memory Android devices.
- Temporary cropped files are written to the app cache and removed after the upload attempt.

## 2. Persisted profile customization

The new public.profile_customizations table stores:
- cover_url
- website_url, instagram_url, facebook_url, github_url
- is_discoverable
- show_bio
- show_social_links
- theme_accent (emerald, ocean, violet, rose)
- timestamps

Security:
- user_id is the primary key and references auth.users(id) with cascade delete.
- RLS is enabled.
- Authenticated users receive table privileges, but the single owner policy restricts every operation to auth.uid() = user_id.
- No direct peer/public SELECT policy is added to this table.
- The authenticated search_public_profiles SECURITY DEFINER RPC was updated to expose only the intended search-preview fields and to honor the privacy settings:
  - is_discoverable = false: omit the user from username search.
  - show_bio = false: return an empty bio in search results.
  - show_social_links = false: return null social URLs in search results.
- Existing users without a customization row retain the previous discovery behavior through safe defaults.
- The accent applies to the Profile presentation only; it does not change the app-wide theme.

Migration:
- supabase/migrations/20261209044419_profile_customizations_and_discovery_privacy.sql
- Applied to live Supabase project axklmzuepqcbxsbxvtdn as migration 20261209044419.

## 3. Upload security hardening

The previous V1 client-side ImageKit signature did not bind the folder, MIME type, or size. The old authorization endpoint is therefore changed to return HTTP 410 and must be redeployed alongside the new functions.

New upload path:
1. Android sends the cropped image and purpose (avatar or cover) to imagekit-profile-media-upload.
2. The Edge Function authenticates the Supabase bearer session and derives the user ID itself.
3. It enforces a 5 MB maximum, validates the actual JPEG/PNG/WebP file signature (not only the declared MIME type), and rejects other content.
4. It generates the filename, destination /profiles/<authenticated-user-id>, and managed tag on the server.
5. It forwards the file to ImageKit using IMAGEKIT_PRIVATE_KEY via server-side Basic authentication.
6. The private key never reaches Android, the app response, or GitHub.

The ImageKit Path Policy feature is not used: ImageKit currently documents it as Enterprise-only. Server-side validation is performed by the Supabase upload proxy instead.

## 4. Safe ImageKit cleanup

After both the existing profile row and the customization row have saved successfully, Android calls imagekit-profile-media-cleanup.

The cleanup function:
- Authenticates the user and reads that user's saved profiles.avatar_url and profile_customizations.cover_url through the user's bearer session.
- Lists assets only under /profiles/<authenticated-user-id>.
- Considers only files tagged profile-avatar or profile-cover.
- Preserves assets whose ImageKit URL path matches the currently saved avatar or cover.
- Deletes only the remaining tagged files in that user's own folder.
- Fails closed if it cannot verify the user, saved profile URLs, customization row, or ImageKit file list.
- Does not delete assets outside the user's folder, untagged files, or external/manual URLs.

If cleanup fails after a successful profile save, the app keeps the saved profile and reports that cleanup will be retried after the next profile save. It never deletes the previous asset before the replacement URL has been persisted.

Legacy ImageKit profile assets that lack the expected managed tags are deliberately left untouched for safety.

## 5. Deployment status

Deployment to the existing Supabase project completed on 2026-12-09. All three functions are ACTIVE with JWT verification enabled:
- imagekit-profile-media-upload — ACTIVE version 3
- imagekit-profile-media-cleanup — ACTIVE version 2
- imagekit-profile-upload-auth — ACTIVE version 2; legacy endpoint returns HTTP 410

Required existing secret:
- IMAGEKIT_PRIVATE_KEY — ImageKit private key, stored only in Supabase Edge Function secrets.

The functions also use Supabase-provided SUPABASE_URL and SUPABASE_ANON_KEY (or publishable-key fallback). IMAGEKIT_PUBLIC_KEY is no longer required by this new server-side upload path; an existing configured secret may remain.

Do not copy any secret into Android source, GitHub, logs, or this document.

## 6. Validation checklist

After Android Build:
1. Crop an avatar: drag, zoom, rotate, reset, upload, save, reopen.
2. Crop a 16:9 cover, save, reopen, and confirm the banner renders.
3. Save each social link and confirm it appears on the Profile page and New Chat search preview.
4. Turn off discoverability and confirm the username is absent from New Chat search; turn it back on and confirm it returns.
5. Toggle bio and social-link visibility and confirm the New Chat preview respects both.
6. Change each accent and confirm the Profile header updates and persists after app restart.
7. Replace avatar and cover; verify the newly saved images remain and old tagged files are removed from only that user's folder.
8. Remove avatar and/or cover, save, and verify the saved URL is cleared before the old tagged asset is deleted.
9. Attempt oversized, unsupported, and MIME-spoofed uploads; the Edge Function must reject them.
10. Confirm a different signed-in account cannot read or change another user's customization row or clean another user's ImageKit folder.

## Explicitly excluded

- Chat Image Attachments (Phase 2).
- App-wide theme changes; only the Profile accent is personalized here.
- Deletion of untagged legacy assets or assets outside /profiles/<user-id>/.
- Any Supabase schema/RLS changes for chat media.


## 7. Profile editor UX refinements (2026-12-09)

- The Profile screen status bar follows the selected profile accent color, with light status icons; the existing Messages/New Chat system-bar behavior is preserved.
- The full-screen editor has one save action: the persistent bottom **Save Changes** button. The duplicate header Save button is removed.
- Manual profile-avatar URL entry and its URL display are removed. Avatar selection is through **Choose Profile Picture** and the existing crop/upload flow only. **Remove Profile Picture** remains available to clear the avatar.
- Member-since timestamps are formatted using the device's current locale and timezone, with localized date and time.
- No database, RLS, Edge Function, ImageKit upload, or cleanup behavior is changed.
- Android Build and device validation for this UI refinement remain pending.
