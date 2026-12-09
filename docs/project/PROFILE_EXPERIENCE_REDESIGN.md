# Teddy-WebApp — Profile Experience Redesign

Last updated: 2026-12-09

## Goal
Refresh the existing Profile tab and profile editor so they feel polished, consistent with Teddy's Material 3 / emerald visual identity, and easier to use on mobile. Preserve current account data and working integrations.

## Source audit
- The Profile tab is already a dedicated ProfilePage in ui/screens/ProfileScreen.kt; it is not necessary to replace the navigation destination.
- Profile editing is currently hosted by ProfileEditorDialog.kt, invoked from the top-bar avatar and Profile tab.
- MainActivity.kt owns the edit form state and save/upload callbacks. SupabaseProfilesApi.saveProfile persists the existing full name, username, bio and avatar URL.
- The Photo Picker → ImageKit upload flow is already user-tested; it should remain unchanged.
- The server-verified Admin ID is passed into ProfilePage. The verified badge must continue to depend on the backend identity rather than display name/email.
- Live public.profiles currently has id, full_name, username, bio, avatar_url, created_at, and updated_at.

## Implemented UI changes
### Profile overview
- Reworked the page into a responsive, centered layout with a decorative gradient hero, refined identity card, avatar placeholder/image, name and verified badge, username, bio, and clearer Edit Profile action.
- Replaced the dense plain information card with a better-spaced Personal Details section.
- Added a concise, non-data-bearing helper panel. No fabricated follower, post, or engagement statistics are displayed.
- Kept the existing ProfilePage function signature and Profile navigation route so the change does not disturb the bottom navigation or callers.

### Profile editor
- Replaced the compact AlertDialog presentation with a full-screen editor surface while retaining the existing ProfileEditorDialog API and MainActivity callbacks.
- Grouped the current editable fields into Profile Photo, Basic Information, Photo URL, and Account sections.
- Improved photo preview, upload progress/status, field labels, username guidance, bio character count, and persistent Save action.
- Kept the manual Avatar Image URL field for compatibility. It and ImageKit uploads continue to write the same profiles.avatar_url field; last saved value wins.
- Added a clear-photo action by clearing the existing avatar URL field. This removes the profile reference; it does not delete the old ImageKit asset.

## Data and security boundaries
- No new profile columns, tables, migrations, RLS changes, or Edge Function changes were introduced. The user's latest scope was a visual and UX enhancement using the existing Profile data.
- No cover-photo storage, social-link fields, visibility preferences, or server-persisted theme customizations are claimed as implemented.
- ImageKit upload credentials remain server-issued; this UI change does not alter upload authorization or private-key handling.
- The Admin verified badge remains bound to the server-provided verified Admin user ID.

## Verification status
- Source changes are committed to the profile-screen-redesign-20261209 working branch and are intended to be squash-merged as one commit on main.
- Android Build and device-level UI validation have not been run by the assistant. User should Pull → Build in CodeAssist 3.48.2 and inspect Profile overview, full-screen editor, photo picker/upload, manual URL compatibility, Save, Cancel, and remove-photo behavior.
- If Build reports any Compose/API incompatibility, fix it before treating the redesign as complete.
- Crop/rotate controls, richer customization preferences, and safe ImageKit asset deletion are follow-up enhancements, not part of this visual refresh.
