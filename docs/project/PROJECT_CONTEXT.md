# Teddy-WebApp — Project Context & Progress Log

সর্বশেষ হালনাগাদ: ২০২৬-১২-৩১
Repository: https://github.com/teddypro1/Teddy-WebApp  
এই নথি AI development assistant-এর জন্য canonical project handoff। কোনো কাজ শুরুর আগে এই নথি পড়বে এবং live GitHub/Supabase state যাচাই করবে। নথির কোনো তথ্য পুরোনো হতে পারে; live state সর্বদা অগ্রাধিকার পাবে।

## 1. Project identity

- Project: Teddy-WebApp (My First App)
- Android application namespace / application ID: `com.teddy.bpositive`
- GitHub repository: `teddypro1/Teddy-WebApp`
- Sole working branch: `main`
- Supabase project ref: `axklmzuepqcbxsbxvtdn`
- Supabase URL: `https://axklmzuepqcbxsbxvtdn.supabase.co`
- Last verified Supabase status: `ACTIVE_HEALTHY`; PostgreSQL 17.11.0.019.
- User is based in Bangladesh; use Bangladesh-local date/time when reporting schedules.

## 2. User's development environment and preferences

- Android IDE: CodeAssist 3.48.2 (user-reported update on 2026-11-24).
- Kotlin + Jetpack Compose; Java 17.
- Compile SDK 36, Target SDK 36, Min SDK 26.
- User's test phone: Vivo Y02A, Android 12, 3 GB RAM / 32 GB storage.
- Explain steps in Bengali, with precise file paths, branch names and build numbers.
- User manually fetches/pulls source in CodeAssist and builds/tests on device.
- Work on one Build/change-set at a time.
- Never say a Build succeeded until the user explicitly confirms.
- User wants all future development directly on `main`; do not create feature/release/develop branches unless the user changes this decision.
- The user deleted all other branches. Last live branch check showed only `main`.
- Never publish a GitHub Release, merge a PR, or make destructive production changes without explicit approval. The user's earlier approval to publish v1.0.1 does not grant blanket approval for future releases.

## 3. Application purpose and architecture

Teddy-WebApp is an Android notes and personal-workspace application. Major capabilities include:
- Supabase email/password authentication (email confirmation enabled).
- User profiles and profile editing.
- Local note storage and account-scoped cache.
- Offline note creation/editing and later synchronization.
- Realtime updates.
- Concurrent/offline edit conflict detection, conflict copies and restore-as-note flow.
- Pinning and Trash.
- Settings and user notification inbox.
- Admin panel and push notification management.
- In-app update checking, APK download, checksum verification and Android package installation.

Architecture notes:
- Android client communicates directly with Supabase APIs for supported data operations.
- Supabase Edge Functions are used for privileged backend workflows, including device-token registration, notification topic management and sending push notifications. Do not describe the current project as having no backend functions.
- No Cloudflare Worker is part of the currently verified app request path.
- Supabase Free Plan is the current budget constraint.

## 4. Current source layout (verify against live tree before relying on it)

Main Kotlin package: `app/src/main/kotlin/com.teddy.bpositive/`

Known important files include:
- `MainActivity.kt`
- `data/AdminRepository.kt`
- `data/LocalNotesStorage.kt`
- `data/NoteSyncRepository.kt`
- `data/NoteSyncStore.kt`
- `data/SupabaseAuth.kt`
- `data/SupabaseAuthRepository.kt`
- `data/SupabaseClient.kt`
- `data/SupabaseConfig.kt`
- `data/SupabaseNotesApi.kt`
- `data/SupabaseProfilesApi.kt`
- `data/SupabaseRealtimeSubscription.kt`
- `data/SupabaseSessionManager.kt`
- `ui/screens/AdminPanelScreen.kt`
- `ui/screens/AuthScreen.kt`
- `ui/screens/HomeScreen.kt`
- `ui/screens/NotificationInboxScreen.kt`
- `ui/screens/ProfileScreen.kt`
- `ui/screens/WorkspaceScreens.kt`
- `ui/components/AppBottomNavigationBar.kt`
- `ui/components/NoteComponents.kt`
- `ui/components/WorkspaceTopBar.kt`
- `ui/dialogs/NoteDeletionDialogs.kt`
- `ui/dialogs/ProfileEditorDialog.kt`
- `ui/theme/TeddyAppTheme.kt`
- `utils/DateTimeUtils.kt`, `NetworkUtils.kt`, `NoteUtils.kt`

Other important paths:
- `app/module.toml`: Android module configuration and versionCode/versionName.
- `update.json`: public in-app update metadata.
- `backend/supabase/functions/`: Edge Functions.
- `backend/supabase/migrations/` and `supabase/migrations/`: migration history; inspect both before database changes.
- `docs/architecture.md`: architecture notes.

## 5. Implemented app/data behaviors (historically recorded; verify live source when modifying)

- Supabase email/password authentication; email confirmation enabled.
- Android Keystore AES-GCM session persistence.
- Local note cache uses account-specific key `notes_data_<userId>`.
- User-scoped local/cloud data separation.
- Offline note create/edit and pending sync after reconnect.
- Realtime subscriptions for notes/profiles with user filtering.
- Conflict detection for concurrent/offline edits; Conflict Copies UI and Restore as Note.
- Avoid unnecessary cloud UPDATE for unchanged notes.
- Unauthorized response retry and token refresh coalescing.
- Sign-out clears visible account UI while retaining account-scoped local cache.
- Asynchronous callbacks guarded against stale/changed sessions.
- Profile editing requires verified internet connectivity.

## 6. Supabase schema and security context

Previously recorded public tables:
- `notes`
- `profiles`
- `note_conflicts`

All three were previously verified with RLS enabled. Notification features later added related tables; do not assume the above list is exhaustive. Inspect current live schema before SQL changes.

Previously recorded `notes` fields:
`id`, `created_at`, `user_id`, `title`, `content`, `is_pinned`, `updated_at`, `client_id`, `deleted_at`; unique index on `(user_id, client_id)`.

Previously recorded `profiles` fields:
`id`, `full_name`, `username`, `bio`, `avatar_url`, `created_at`, `updated_at`; case-insensitive unique username index, owner RLS, update timestamp trigger and auth-user profile creation trigger.

Previously recorded `note_conflicts` fields:
`user_id`, `original_client_id`, `title`, `content`, `is_pinned`, `base_cloud_updated_at`, `observed_cloud_updated_at`, `created_at`, `resolved_at`; owner RLS policies.

### Previously applied security migrations

With user approval:
1. `harden_public_function_execute_permissions`: revoked EXECUTE for PUBLIC/anon/authenticated on selected internal public functions:
   - `public.handle_new_user_profile()`
   - `public.rls_auto_enable()`
   - `public.set_notes_updated_at()`
   - `public.set_profile_updated_at()`
2. `optimize_rls_and_index_conflicts`:
   - Set search_path of `handle_new_user_profile()` and `set_profile_updated_at()` to `pg_catalog`.
   - Rewrote eight RLS policies to use `(SELECT auth.uid())`.
   - Added `idx_note_conflicts_user_id` on `public.note_conflicts(user_id)`.

Historical follow-up found policies/index as expected, function-execute findings cleared; performance advisor showed the new index as unused INFO at that time.

### Pending Supabase verification (do not mark complete without evidence)

1. Inspect live SQL definitions of `handle_new_user_profile()` and `set_profile_updated_at()`.
2. Verify schema-qualified references work with `search_path=pg_catalog`.
3. Perform test signup and verify automatic profile-row creation.
4. Regression-test authentication, profile update, notes CRUD, offline sync, realtime and conflict recovery.
5. Re-run Supabase Security, Performance and Health advisors.

## 7. Push notification system — implemented and tested

The repository contains Supabase Edge Functions:
- `register-device-token`
- `manage-notification-topics`
- `send-push-notification`

Relevant migration history includes:
- `20261119052417_add_fcm_delivery_diagnostics.sql`
- `20261119123000_grant_service_role_device_token_cleanup.sql`
- `20261119140000_expand_notification_audience.sql`
- `20261119143000_grant_service_role_profiles_read.sql`
- `20261119160000_build11_installation_scoped_device_registry.sql`
- `20261119170000_build11_fix_device_registry_service_role_upsert.sql`
- `20261119180000_build12_user_notification_inbox.sql`
- `20261119230000_build13_user_topic_subscriptions.sql`
- `20261119231000_build13_allow_topic_notification_history.sql`
- `20261120044420_build14_notification_delivery_tracking.sql`
- `20261120130000_security_hardening_maintenance.sql`
- `20261120133000_default_topic_subscriptions_opt_in.sql`

### Latest historical delivery check (20 Nov 2026)

A read-only query of notification history, per-device delivery attempts, auth users/profiles and active device tokens showed:
- Latest test: 4 FCM delivery attempts; 3 successful HTTP 200, 1 failed HTTP 404.
- The single failure was an old/stale FCM registration token with FCM error `UNREGISTERED` / `NotRegistered`.
- Backend marked that stale token for removal and removed it (`stale_token_removed = true`).
- The same account also had a separate current token that succeeded. Therefore the failure was a stale device token, not an account-level failure.
- Three active device tokens remained after cleanup, one per account; each current token had a successful send in the latest attempt set.
- Earlier tests on 20 Nov had 3/3 successful attempts.
- HTTP 200 means FCM accepted the send request; it does not prove the notification was displayed on the user's screen.
- Do not store user emails, raw FCM tokens, token suffixes or other personal delivery identifiers in this public project context file. Re-query Supabase delivery records if account-level diagnostics are needed.

## 8. In-app update system

### Requirements established by user
- Check for updates on every app launch, regardless of login state.
- Continue app normally if offline or update check fails.
- Optional update prompt: user can choose Later; suppress repeated prompt at most once per calendar day per version. No Skip option.
- Mandatory update when installed versionCode is below `minimumSupportedVersionCode`; block app use until update.
- Download APK inside app with progress and total size.
- Verify SHA-256 before installation.
- Use Android Package Installer.
- Host APKs on GitHub Releases.
- Manually update `update.json` after each release.
- No Supabase DB changes for update metadata.

### Build milestones
- Build 15, commit `2ec4f75f8b362a271681a272c8ec3de812bf4b73`: update checker, Settings status, metadata model/repository, baseline update.json. User confirmed successful.
- Build 16, commit `289733cbe2cecf97d94d1f1663b44d2ec7820d43`: optional/mandatory prompts and initial download action. User confirmed successful.
- Build 17, commit `0e5ef6a0ffcce78cba1aef7da46f94bd6e8e8c31`: Kotlin warning fix. User confirmed successful.
- Build 18, commit `de4cd01fda7c32b799e7652c1a27e65973a81663`: in-app APK download, progress, SHA-256 verification, Android installer and FileProvider. User confirmed successful and reported it was working.
- Build 19: production metadata URL fix. Commit on feature branch `27a12dbfa0685e4d844ad0f1659c847c8134c4a0`; merged PR #3. Main after merge was `6f5621ac454f214783028b0f00882bd13a2f0315`. Production URL changed to raw main-branch update.json:
  `https://raw.githubusercontent.com/teddypro1/Teddy-WebApp/main/update.json`.
- Build 20: version bump to `versionName = "1.0.1"`, `versionCode = 2` in `app/module.toml`. Commit `88cba51eced361403aee3a357c45a01256484f19`; PR #4 squash-merged. Merge commit `706f9d13cf94a4547899b66c790b191391520015`. User confirmed Build Successful on release branch and again after pulling/building main.
- v1.0.1 release: user published GitHub Release tag `v1.0.1`; update was physically tested from installed v1.0.0. User reported successful download, SHA-256 verification, installer prompt and successful installation/update with no issue. Screenshots showed 9.3 MB APK download and successful SHA-256 verification.
- User explicitly identified a product limitation: v1.0.0 was released before admin panel, push notifications and in-app updater existed. Existing v1.0.0 installs therefore cannot be expected to receive in-app update prompts for v1.0.1, because the updater client was absent in v1.0.0. Users installing v1.0.1 can receive future in-app updates, assuming update metadata and release remain correctly maintained.
- Existing v1.0.0 Release must remain unchanged.

### Release metadata / signing
- v1.0.0 Release URL: `https://github.com/teddypro1/Teddy-WebApp/releases/tag/v1.0.0`
- v1.0.0 APK URL: `https://github.com/teddypro1/Teddy-WebApp/releases/download/v1.0.0/app-release.apk`
- v1.0.0 SHA-256: `a4f47c0af1b3e6a13cb788d7e2f7d0c4f7e523a49b33632de5bdd65e18e08892`
- v1.0.0 asset size: 8,318,017 bytes (~8.3 MB).
- Signing keystore file: `teddywebapprelease.jks`; keystore name `TeddyWebAppRelease`; alias `teddywebapp`; 25-year validity; Organization Teddy Universe; Country BD.
- Keystore password is private. Never ask for, reveal, upload or commit keystore/password/signing secrets. Preserve same signing key for in-place upgrades.
- v1.0.1 release APK was shown downloading as 9.3 MB; do not invent its hash or exact asset size. Obtain live GitHub release asset and verify actual checksum if needed.

### update.json
Historical v1.0.0 metadata:
```json
{
  "enabled": true,
  "latestVersionName": "1.0.0",
  "latestVersionCode": 1,
  "minimumSupportedVersionCode": 1,
  "downloadUrl": "https://github.com/teddypro1/Teddy-WebApp/releases/download/v1.0.0/app-release.apk",
  "sha256": "a4f47c0af1b3e6a13cb788d7e2f7d0c4f7e523a49b33632de5bdd65e18e08892",
  "releaseNotes": "Initial release."
}
```
This is historical, not current. Always fetch live `update.json` from main before editing or stating its current contents. After publishing a release, set latestVersionName/code, downloadUrl, verified SHA-256 and release notes. Keep minimumSupportedVersionCode at 1 unless user explicitly chooses to force a mandatory update.

## 9. Build 21 — Settings manual update check improvement (USER-CONFIRMED SUCCESSFUL)

User reported:
- After tapping Later in the update prompt, Settings showed that a new update was available.
- Tapping Settings > Check for Updates appeared to do nothing.
- Button changed/faded too quickly; user wanted visible loading feedback for about 1–1.5 seconds and a clear result.

Changes committed directly to `main`:
1. Commit `15826afa4fee6cdb1078e9ab829213edb5ced50d` — `MainActivity.kt`
   - Manual update check path added via `checkForAppUpdates(manualCheck: Boolean = false)`.
   - Manual check keeps loading state visible for at least 1,200 ms.
   - When an update is available, a manual check bypasses the Later prompt suppression and opens the update dialog.
   - Automatic startup checks retain Later-per-day behavior.
2. Commit `e2e1c5d43e65c793842fd07fa691f557788de9bc` — `WorkspaceScreens.kt`
   - Added Compose AnimatedContent fade transition for Checking/Check for Updates button content.
   - Removed obsolete Settings message claiming in-app download/installation would be enabled in a future build.

Latest verified main HEAD as of 20 Nov 2026:
`e2e1c5d43e65c793842fd07fa691f557788de9bc`

**User confirmation (2026-11-20):** The user explicitly reported that Build 21 was successful and all tests were completed. Do not ask for Build 21 confirmation again. The source commits above and the user's confirmation are both recorded.

## 10. Branch and pull-request policy

User's final decision:
- Keep only `main`.
- All future builds and changes happen directly on `main`.
- No feature branch, release branch or develop branch.
- As of latest live verification, GitHub branch list contained exactly one branch: `main`, at `e2e1c5d43e65c793842fd07fa691f557788de9bc`.
- User personally deleted all other branches.
- Before every write, freshly verify current main HEAD and target file state.
- No open PR was part of the last recorded workflow; verify live if relevant.

## 11. Release history and production decisions

- v1.0.0 is the first release. It predates admin panel, push notifications and in-app update client. It should not be modified/deleted.
- v1.0.1 is the second release, versionCode 2. It includes the in-app update system and newer app capabilities. User tested in-app update from v1.0.0-capable test environment and confirmed successful installation; note that actual old v1.0.0 public users cannot receive updater prompt if v1.0.0 binary lacks updater code.
- Publishing a release and updating `update.json` are separate steps. Confirm actual APK, signing compatibility, asset URL and SHA-256 before metadata update.
- Never state future updates will work “100%” without end-to-end testing of the installed release and current metadata.

## 12. Known remaining work / next priorities

Priority A — Supabase verification:
1. Inspect live SQL function definitions and schema-qualified references with `search_path=pg_catalog`.
2. Test auth signup and automatic profile row creation.
3. Regression-test profile editing, notes CRUD, offline sync, realtime, conflict copy/restore.
4. Re-run advisors.

Priority B — operational:
1. Inspect live SQL function definitions and schema-qualified references with `search_path=pg_catalog`.
2. Test auth signup and automatic profile row creation.
3. Regression-test profile editing, notes CRUD, offline sync, realtime, conflict copy/restore.
4. Re-run advisors.

Priority C — operational:
1. Verify latest release asset and `update.json` after future releases.
2. Periodically inspect notification delivery diagnostics and stale-token cleanup.
3. Keep this document current after significant milestone; never store secrets, raw tokens, passwords or private user email addresses here.

## 13. Security, cost and data-safety rules

- Supabase Free Plan only unless user explicitly approves a paid upgrade.
- No destructive Production Database changes without explicit user approval.
- Inspect before database changes; verify after.
- Never ask for or expose passwords, keystore credentials, service-role keys, FCM tokens, private keys or other secrets.
- Never commit APK/AAB, keystore, `.env`, local.properties or signing credentials.
- Repository is public and README declares Proprietary / All Rights Reserved; public visibility does not prevent copying/forking. Do not call it open source unless a valid open-source license is added.
- Do not store personal account emails or raw push tokens in this public context file.
- Clearly distinguish verified facts, user-reported results, inferred behavior and pending tests.

## 14. Standard workflow for the assistant

Before any source change:
1. Read this context document.
2. Fetch current GitHub branch list and latest `main` commit.
3. Fetch exact source file and current blob SHA before editing.
4. Check Supabase live project status; inspect database only if relevant.
5. Make one focused change-set directly on `main`.
6. Report commit SHA, changed files and exact user-side build/test steps.
7. Wait for user's build confirmation; never assume success.
8. Update this context file after meaningful milestones, using fresh GitHub state and preserving the latest history.

For database work:
1. Inspect schema, policies, functions and migrations first.
2. Obtain explicit approval for destructive or production-impacting changes.
3. Apply only the approved minimal change.
4. Verify database state and report exact outcome.

## 15. New-chat handoff prompt

> আমরা Teddy-WebApp (My First App) Android app নিয়ে কাজ করছি। Repository-এর `PROJECT_CONTEXT.md` আগে পড়ো এবং বর্তমান live GitHub `main` ও প্রয়োজনমতো Supabase state যাচাই করো। সব কাজ শুধু `main` branch-এ হবে; অন্য branch তৈরি করবে না। একবারে একটি Build/change-set নিয়ে কাজ করবে এবং আমি Build সফল নিশ্চিত না করা পর্যন্ত সফল বলবে না। Supabase Free Plan বজায় রাখবে; আমার অনুমতি ছাড়া paid upgrade বা destructive Production Database পরিবর্তন করবে না। Secret, password, keystore বা service-role key চাইবে/প্রকাশ করবে না। বাংলায় উত্তর দেবে।


---

## 16. Documentation system and historical records

This repository uses a hybrid documentation structure. `PROJECT_CONTEXT.md` is the concise master handoff: current verified state, architecture, decisions, active work and next priorities. Detailed chronological records live under `docs/history/`; `CHANGELOG.md` records only significant user-visible or operational milestones. Avoid duplicating full implementation detail in every file.

- [CHANGELOG](../../CHANGELOG.md)
- [Build and implementation history](../history/BUILD_HISTORY_01.md)
- [Supabase migration and security history](../history/SUPABASE_HISTORY.md)
- [Release and in-app update history](../history/RELEASE_HISTORY.md)
- [Architecture](../architecture.md)

History is reconstructed from repository commits, migration records and prior user-confirmed reports available to the assistant. A commit proves that source or migration files were committed; it does not by itself prove that an Android Build was successful or that a migration was applied. User-reported device tests are labeled as such. Pending verification remains pending until fresh evidence is obtained.

## 17. Current live snapshot — verified 2026-11-20

- GitHub repository: public, not archived; default branch `main`.
- Live branch search returned exactly one branch: `main`.
- Latest main commit before this documentation update: `67d3089856858efff228b25bfd8810c893441946` (`Record Build 21 successful Build and test confirmation`).
- Master file blob SHA before this update: refreshed immediately before the documentation commit; see the resulting commit and blob SHA in the handoff report.
- Current `app/module.toml`: versionName `1.0.1`, versionCode `2`, namespace `com.teddy.bpositive`, Java 17, SDK 36/36/26.
- Live `update.json`: enabled; latest version `1.0.1` (code 2); minimum supported code 1; download points to the v1.0.1 GitHub Release APK. The live SHA-256 is recorded in `update.json`; always fetch it before future changes.
- Supabase project status: `ACTIVE_HEALTHY`; PostgreSQL `17.11.0.019`.
- Live Supabase migration ledger returned 18 applied migrations, from `20261118100817` through `20261120061216`. Exact migration names and chronology are in [SUPABASE_HISTORY.md](../history/SUPABASE_HISTORY.md).
- Build 21 manual Settings update-check improvements are committed to main. On 2026-11-20, the user explicitly confirmed that Build 21 built successfully and all tests were completed.
- Live GitHub branch search returned exactly one server-side branch: `main`.

The earlier `docs/architecture.md` was a proposal describing Cloudflare Workers as the planned API. The README and current project context clarify that this proposal is no longer the deployed request path: Android currently talks directly to Supabase for supported operations; Supabase Edge Functions handle privileged notification workflows. The separate website and shared Cloudflare Workers API remain future/planned work only. See the corrected architecture document.

## 18. Historical implementation map

The detailed chronology is maintained in [BUILD_HISTORY_01.md](../history/BUILD_HISTORY_01.md). At a high level:
- Initial Android foundation and UI decomposition: Builds A/B and subsequent extraction/fix commits.
- Notes workspace, authentication, account-scoped persistence, offline synchronization, realtime and conflict recovery.
- Admin Panel and secured push-notification operations (Builds 1–10).
- Installation-scoped FCM token registry, user notification inbox and opt-in topic preferences (Builds 11–13).
- Per-device FCM delivery diagnostics and security maintenance (Build 14).
- In-app update checker, prompts, APK download, SHA-256 verification and installer (Builds 15–18).
- Production update metadata URL and v1.0.1 release preparation (Builds 19–20).
- Settings manual update-check UX/logic refinement (Build 21; user-confirmed successful Build and tests on 2026-11-20).

## 19. Documentation maintenance rules

1. Update this master file when project identity, architecture, key decisions, live version, current active Build or priorities change.
2. Add a concise `CHANGELOG.md` entry for significant completed or implemented milestones; label implementation vs user-confirmed testing.
3. Append detailed Build, migration or release events to the corresponding history file.
4. Keep old history rather than deleting it; correct mistakes with dated notes when necessary.
5. Do not copy secrets, passwords, private account emails, raw FCM tokens or service-role credentials into public documentation.
6. Before documenting a live status, fetch the relevant GitHub/Supabase state again. The snapshot above is dated and will become historical.


## 20. CodeAssist IDE reference documentation

The user supplied screenshots documenting CodeAssist 3.46.0's Git/Source Control interface. Detailed screenshot-derived documentation is maintained separately to keep this master handoff concise:

- [CodeAssist Reference Index](../../reference/codeassist/README.md)
- [Git and Source Control walkthrough](../../reference/codeassist/source-control.md)
- [Modules and Android Module Settings](../../reference/codeassist/modules-and-android-settings.md)

The reference covers the Branches screen and stale/local refs, repository three-dot menu, History, Stashes, GitHub integration, Manage > Accounts, and observed Push status. The user clarified that the actual GitHub repository has only one branch, `main`; old branch entries shown in CodeAssist are not to be treated as active server branches. Continue verifying live GitHub state before changes and work only on `main`. Do not store credentials or personal email addresses in the reference files.


## 21. CodeAssist Modules and Android Module Settings reference

On 2026-11-20, the user supplied screenshots of the CodeAssist 3.46.0 Modules screen and the `app` Android Application module's Settings tab. The screenshot-derived details are maintained in:

- [Modules and Android Module Settings](../../reference/codeassist/modules-and-android-settings.md)

The screenshots show one `app` module, Java 17 selected (choices 8/11/17/21), Platform SDK `Auto (android)`, source sets, namespace `com.teddy.bpositive`, Compile/Target/Min SDK 36/36/26, manifest path, versionCode 2/versionName 1.0.1, enabled Non Transitive RClass/Is Application/Compose toggles, and debug/release Build Types. The reference records visible configuration only; it is not evidence of a successful Build. Build Features, Compiler plugins and Packaging tabs are still awaiting screenshots.


## 22. CodeAssist Build & Run and Privacy settings reference

Additional user-supplied CodeAssist 3.46.0 screenshots dated 2026-11-20 are documented in [Modules and Android Module Settings](../../reference/codeassist/modules-and-android-settings.md). New material covers:
- Dependency conflict resolution options (Newest selected), dependency scopes/variants and user-reported removal of three accidental Quick Add dependencies.
- Preview Sandbox protections and separate-process preview setting (all shown On).
- Build Runtime selections and numeric settings, including separate build process, Forked R8 VM, Auto low-memory mode, automatic prebuilt libraries, forwarded debug logs, Compiler VM, 1536 MB heap and Advanced dexing/compiler VM values.
- SDK Manager's visible Android platform/source versions and JDK source options.
- System > Privacy & Data: ads toggles On, performance analytics Off, cache clearing, logs and project ZIP backup actions.

These are screenshot-derived IDE preferences only. They do not establish that downloads, cache clearing, backups or a successful Build occurred. The user reported removing three accidentally added Quick Add dependencies; the subsequent list screenshot no longer showed Firebase BOM, Firebase Analytics or Play Services Auth, while Firebase Messaging remained. Build verification is still separate.


## 23. Build 22 — Note reader/editor redesign (user-confirmed Build successful)

On 2026-11-20, the user approved Build 22 to replace direct inline note editing with a dedicated full-screen note experience:
- Note List remains a preview only (title + short content excerpt); tapping a note opens a separate screen.
- Note detail opens in Reading Mode by default. The complete content is vertically scrollable.
- Tapping the title/body or Edit action enters Editing Mode; Save writes the updated note to local storage and queues the existing Supabase sync path.
- Note colors are stored in account-scoped local note JSON via a backward-compatible `colorHex` field with a default of `#FFFFFF`; no production DB migration was made. Color is device-local and is not synchronized to other devices.
- The old 3,000-character input guard was removed for note content; existing notes remain readable.
- The note card remains a short preview, with pin/delete controls.
- Editing UI includes basic Markdown text shortcuts (bold, italic, heading and bullet templates). This version inserts Markdown markers into plain text; rich rendered Markdown preview is not yet implemented.

Files changed:
- `app/src/main/kotlin/com.teddy.bpositive/model/Note.kt`
- `app/src/main/kotlin/com.teddy.bpositive/data/LocalNotesStorage.kt`
- `app/src/main/kotlin/com.teddy.bpositive/ui/components/NoteComponents.kt`
- `app/src/main/kotlin/com.teddy.bpositive/ui/screens/HomeScreen.kt`
- `app/src/main/kotlin/com.teddy.bpositive/ui/screens/NoteDetailScreen.kt` (new)
- `app/src/main/kotlin/com.teddy.bpositive/MainActivity.kt`

Implementation commits (directly on `main`):
- `e28271bf2766ace2285b8fee4491e5625b823a24` — note color field
- `df0e3bbd14a62bd57191809ce66008b7399e9f56` — local persistence
- `9754947d9e0d38c907b17e4464b2de8636440ba8` — clickable colored note cards
- `afcf5d09dc858714ebf2b2f4ad8268919215e4ef` — list remains preview
- `282ae2353f69988f657527790f48eb8a05772180` — full-screen detail screen
- `b8d2e0eab551ea3a896e3782c5c947a174a07544` — MainActivity integration
- `cfe9d753a86d593483625c3ee5edb80f444a111c` — preserve local color during cloud refresh
- `c9db6b8fd113446b0d6e5d0cea9d11613ec5ccd0` — remove obsolete 3,000-character indicator
- `2c901c1d60504578885c8bf003c6596574d6e268` — improve Markdown shortcut templates

No Supabase schema/migration or paid plan change was made. Supabase remained `ACTIVE_HEALTHY` at pre-change verification, with 18 applied migrations and existing `public.notes` columns unchanged. GitHub branch verification showed only `main`.

### Dark Mode Note Card correction and reader tap-area fix — user-confirmed Build success

The first Build 22 UI showed white Note Cards in Dark Mode because the saved light `colorHex` continued to control the card background. The focused correction in `NoteComponents.kt` now uses `MaterialTheme.colorScheme.surface` and `onSurface` in Dark Mode, while Light Mode retains the selected per-note color.

- `df684cbd23` — initial text-contrast correction in Note Reader/Editor and Note Card.
- `08b02aec7f` — Note Card background follows the active Dark Theme surface.
- **User-confirmed on 2026-11-20:** the user reported the targeted color behavior works and explicitly confirmed Build Successful.

The user subsequently confirmed that the follow-up reader tap-area correction also built successfully and was tested: tapping the note text enters Editing Mode. This confirms the tested interaction and Build, not exhaustive regression coverage of every offline sync, realtime, conflict recovery or long-note scenario. No Supabase schema/migration or paid plan change was made.



## 24. Home Landing Page and Notes List UI (user-confirmed Build successful) 

User approved a new two-level Home experience based on the supplied Google Keep Notes screenshot. The screenshot is the reference for both the Notes screen header/action-icon arrangement and the note-list card layout; no Reader/Editor redesign was requested yet.

Implementation committed directly to `main`:
- Replaced the old Home Dashboard presentation with a feature-oriented Landing Page. The first feature card introduces Notes and has an Open Notes destination button; the structure can later host other feature cards.
- Added a separate Notes screen with a large top-left Notes title, top-right Checklist/Search/Settings glyphs, equal-height rectangular note cards, title, two-line content preview with ellipsis, and date/time formatted as `dd MMM yyyy, hh:mm a` (example: `21 Nov 2026, 08:30 AM`).
- Added a circular bottom-right plus FAB. The three header icons, FAB and note cards are intentionally presentation-only and do not navigate or trigger actions in this phase.
- Cards use the active Material Theme surface/on-surface colors. No per-note card color is applied in this new list.
- The existing app-wide top bar and Global Bottom Navigation remain. The old dashboard data, local storage, Supabase schema, sync logic, pin/trash/conflict data and existing Reader/Editor implementation are not deleted. The Reader/Editor UI has not been redesigned.
- This is a first implementation pass from the screenshot; exact visual fidelity, spacing and icon geometry remain subject to the user's CodeAssist device review and any screenshot-based adjustments.

Commits:
- `e05a48d536` — replace dashboard with feature landing page
- `61003e446b` — add Notes list screen
- `f1767f7dfc` — route Home and Notes feature screens
- `16e202dc4b` — remove obsolete dashboard route
- `59da046916`, `fa2dac5102`, `c7aca95602` — correct Compose theme color capture in Canvas-drawn icons
- `2b558efa03` — align Notes title and action icon row vertically to the reference screenshot
- `24c79a9b45` — hide the app's WorkspaceTopBar while the dedicated Notes screen is open, allowing the Notes screen to use the screenshot-style header while preserving the Global Bottom Navigation
- `137f27d293` — match the screenshot's yellow circular FAB with a white plus glyph

**User-confirmed on 2026-11-21:** the user reported the new Home Landing Page and Notes List UI Build completed successfully and supplied two device screenshots for review. The screenshots show the Notes title/action row, dark surface cards, title/preview/date-time, yellow FAB and Global Bottom Navigation. The two screenshots are the visual baseline for the next UI refinement phase. No Supabase migration, schema change, destructive database action or paid upgrade was made.


## 25. Build 24 — Source-style Collapsing Notes Header and Scroll Refinement (implementation committed; Build verified later)

The user supplied a 30.35-second source-app screen recording on 2026-11-21. It was inspected at sampled timestamps throughout the recording. Reference behavior: expanded header has a large top-left Notes title and Checklist/Search/Settings icons on a separate right-aligned row; scrolling down collapses the title and moves all three icons onto the same row; scrolling upward expands the header after the list reaches its upper boundary; the final note should not leave a large artificial bottom gap. The global bottom navigation remains.

Implementation committed directly to `main` in `app/src/main/kotlin/com.teddy.bpositive/ui/screens/NotesScreen.kt`:
- Nested-scroll behavior collapses on downward scrolling and expands on upward unconsumed scroll at the list top.
- Animated transition between expanded and collapsed header layouts.
- Kept note cards at 104dp height, two-line ellipsized preview, timestamp format, action icons, yellow FAB and global bottom navigation.
- Reduced LazyColumn bottom content padding from 100dp to 8dp; Scaffold bottom-bar padding remains.
- No Home Landing Page, Reader/Editor, navigation action, database schema, Supabase migration or paid-plan changes.

Commits: `05ad4253d023a388750af75820e6bebc1f32e14e` (implementation), `7260543d4080bb9026819ee83d770c95a88683a4` (import cleanup). Source is committed but not compiled or device-tested by the assistant. User CodeAssist Build and device verification are pending; do not mark successful until the user confirms.


## Build 25 — Continuous Scroll-Driven Notes Header (implementation committed; Build pending)

After user confirmed Build 24 successful, they supplied a new device recording showing the header transition was abrupt and the first note moved upward during collapse. The recording was inspected frame-by-frame at sampled intervals.

Build 25 refinement committed directly to `main`:
- Replaced Boolean expanded/collapsed state with continuous `collapseProgress` (0..1).
- Title font size, title position, action-row position and header height interpolate continuously from the finger's scroll distance; this is not a time-based snap animation.
- Nested scroll consumes downward drag to collapse the header before passing remaining movement to the LazyColumn, preventing the first note from independently scrolling during header collapse.
- Upward expansion is consumed progressively only from unconsumed upward scroll after the list reaches its top boundary.
- Existing note card layout, action icon positions, FAB and global bottom navigation retained.

Commit: `aea5df26b6af0ef59743fa9e5f329377b37234ff`.

No database, Supabase, Landing Page or Reader/Editor changes. User subsequently confirmed Build 25 successfully built and reported that the continuous header collapse and first-card behavior were substantially improved. A remaining issue was title-text jitter during font-size changes; that issue is addressed in the next focused refinement.


## 26. Build 26 — Smooth scroll-linked Notes title scaling (user-confirmed successful)

The user reported that the continuous header collapse was smooth but the `Notes` title visibly jittered/lagged while shrinking. The requested behavior is for title size to track finger/scroll movement continuously, at the same pace, without visible jumps.

Implementation in `app/src/main/kotlin/com.teddy.bpositive/ui/screens/NotesScreen.kt`:
- Keep the title Text composable at a fixed 34sp layout size and fixed 40sp line height.
- Apply a scroll-progress-driven `graphicsLayer` scale from 1.0 to 26/34, anchored at the top-left transform origin.
- This avoids changing `fontSize` and triggering repeated text remeasurement on every scroll delta, which is the suspected source of the jitter.
- Title position, header height and action-row position remain tied to the same continuous `collapseProgress`; the existing nested-scroll behavior and note list are unchanged.
- No database, Supabase, Home Landing Page, note card, FAB, navigation or Reader/Editor changes.

Commit: `e85900fea7872a9d134eb3a35725fe60eb2b8c28`.

User confirmed Build 26 successfully built. Device testing showed modest stability improvement, but the title still did not meet the desired smoothness; a deeper Compose phase-optimization refinement follows in Build 27.


## 27. Build 27 — Compose phase-optimized scroll-driven header (implementation committed; Build pending)

Following Build 26 device testing, the user reported that title scaling was somewhat more stable but still not sufficiently smooth. The current implementation was found to read `collapseProgress` during composition, causing the `NotesScreen` composition scope (including the LazyColumn subtree) to be invalidated for every nested-scroll update.

Build 27 moves scroll-state reads into Compose's rendering phases:
- `collapseProgress` is retained as a `MutableFloatState`, but the header receives it as `State<Float>`.
- Header height reads the state inside a custom `Modifier.layout` measure block.
- Title and action-row offsets read the state inside placement lambdas (`Modifier.offset { ... }`).
- Title scale reads the state inside `graphicsLayer`, keeping the fixed Text layout and updating only the graphics layer.
- The main screen no longer reads the changing float during composition, avoiding per-pixel recomposition of the screen and LazyColumn as the intended optimization.
- Existing nested-scroll consumption logic, card layout, icons, FAB and navigation remain unchanged.

Commit: `1ec5ff1f53948e8741d7047900e77b548091fb4b`.

Source committed on `main`; CodeAssist Build and device verification pending. No Supabase/database changes. Do not mark Build 27 successful until user confirmation.


## Build 28 — Draw-phase Notes title interpolation (user-confirmed successful)

After the user tested Build 27, they reported that overall movement was acceptable but the title still lacked the desired continuous smoothness. The uploaded 59-frame GIF was reviewed. Its frame delays are irregular (including long pauses), so it is not a reliable fixed-frame-rate performance capture; it does show the title/header/list states across the scroll recording.

Build 28 replaces the title's `graphicsLayer` scaling with draw-phase text layout:
- Uses `rememberTextMeasurer()` and Canvas `drawText`.
- Interpolates the actual font size continuously from 34sp to 26sp using the current scroll progress.
- Interpolates line height and vertical title position from the same progress value.
- Glyphs are re-shaped at the interpolated font size rather than scaling an already-laid-out Text layer, targeting the remaining visual jitter/softness.
- Keeps scroll progress as the sole driver; no independent time-based animation or spring is added, so the title should remain directly coupled to finger movement.
- Existing header measure behavior, action icons, list, note cards, FAB and bottom navigation are otherwise unchanged.

Commit: `ecbad69bf6925e52f4b1dd3b593d6d9fcb1e5164`.

Source committed directly to `main`. **User confirmed Build 28 successfully completed** and reported that the result did not materially improve the title smoothness enough. No Supabase/database changes; live Supabase remained ACTIVE_HEALTHY with the existing 18 migrations.


## Build 29 — Header-first two-stage scrolling (implementation in progress)

The user clarified the desired interaction: while the header is expanded or partially collapsed, downward scroll must be dedicated to collapsing the header. Note cards may move upward only as a consequence of the header's shrinking layout, but the LazyColumn's own scroll position must remain unchanged until the header reaches its fully collapsed state. Only subsequent scroll input should scroll the note list. This is a strict two-stage interaction, including when one drag event crosses the collapse threshold: the threshold-crossing delta is consumed by the header and must not also move the list in that same event. Upward scrolling should first return the list to its top, then expand the header.

Build 29 changes the `onPreScroll` ownership rule in `NotesScreen.kt`: if the header is not fully collapsed at the start of a downward nested-scroll event, the header consumes that entire event and updates collapse progress, even if it reaches 1.0 during that event. The residual distance from that same event is intentionally not forwarded to LazyColumn; list scrolling starts with the next nested-scroll event. Existing upward expansion remains in `onPostScroll` after the list cannot consume more at its top boundary. Commit: `0c01a24c37edf48418e3b2aef997b9c402f0e651`. Existing visual geometry, draw-phase title interpolation, note cards, icons, FAB, Home Landing Page, global navigation and note/data behavior are unchanged. No Supabase/database changes. CodeAssist Build and device verification are pending; do not mark Build 29 successful until user confirmation.


## 26. Build 30 — Full-screen Note Reader/Editor (source committed; Build pending)

User-approved reference behavior:
- Opening a note displays a dedicated full-screen screen inspired by the supplied source-app screenshots.
- Reader mode is the initial state. The top row has Back and a yellow Save/check action; note title, modified date/time and character count appear above the body.
- Tapping the title enters editing with title focus. Tapping the body enters editing with the body field focused. The body editor fills the remaining content surface, so tapping blank space below a short note should place the cursor at the end of the content; tapping text should retain the text field's tap-based cursor placement.
- Editing mode shows Undo/Redo affordances, Save, and a bottom formatting toolbar for bullet/checklist/numbered insertion, bold, italic, underline and appearance palette.
- Save updates the local note, queues the existing cloud upsert, hides the keyboard and returns to Reading Mode without closing the detail screen or navigating to the Notes list.
- The Notes screen's LazyListState and header collapse progress are hoisted above the route switch, so opening and closing a note retains the previous list scroll position and expanded/collapsed header state.
- No Supabase schema or migration change; note color remains local-only.

Implementation files:
- `app/src/main/kotlin/com.teddy.bpositive/ui/screens/NoteDetailScreen.kt`
- `app/src/main/kotlin/com.teddy.bpositive/ui/screens/NotesScreen.kt`
- `app/src/main/kotlin/com.teddy.bpositive/MainActivity.kt`

Implementation commits on `main`:
- `c252370c0138591ae45f6c4a98673b0b50d3b5f9` — first full-screen reader/editor implementation
- `2020243b2cc292a1a6a5279e0fbd3a80214cf334` — connect note-card taps and retain Notes LazyListState
- `a27c2a2a8e3ae105ae55c495532a3c050b7b01ac` — defer focus request until edit field is composed
- `fea2949e1b9158ba7c985895607ab21cdb7ede84` — retain header collapse progress across reader navigation

Verification status:
- Source is committed directly to `main`; no assistant-side Android compilation or device test has been performed.
- CodeAssist Build and user device verification are pending. Do not mark Build 30 successful until the user confirms.
- The reminder, export and share panels are currently visual placeholders; the note-list Trash action remains the existing delete workflow. The lock toggle is in-memory only. These secondary actions need their own functional implementation before they can be described as complete.
- Review the Back behavior, title/body focus, blank-area tap-to-end cursor, text cursor placement, Save-without-navigation, keyboard dismissal, and restoration of list scroll/header state.


## Build 30 follow-up — Note Reader/Editor horizontal margin (user-confirmed successful)

- Reduced the Note Reader/Editor content area's horizontal inset from 24dp to 22dp. The visible content layout is otherwise unchanged.
- Commit: `873dead37b946308fc0b7759a54024cbcd01052d`.
- **User-confirmed on 2026-11-21:** CodeAssist Build completed successfully after this change.
- No database, Supabase, navigation or other screen changes.

## Build 31 — Note Reader/Editor tap feedback and full-width margin touch target (source committed; Build pending)

Implemented in `app/src/main/kotlin/com.teddy.bpositive/ui/screens/NoteDetailScreen.kt`:
- Disabled visible ripple/indication feedback for Note Reader/Editor interactions, including Material 3 controls and Foundation clickable elements.
- Preserved the existing 22dp horizontal visual inset while adding a tap handler to the content area's outer width. Tapping any unhandled area of the full content region—including both horizontal margins and the metadata/spacing areas—enters Editing Mode and places the body cursor at the end; title/body taps retain their dedicated focus and cursor behavior.
- The lock state still prevents entering Editing Mode. Header and bottom action controls retain their own actions.
- Commits: `c4c095294e84fd79f5f2a692bab356715723c513`, `970a7926ff3d0abc01851d79f530bf20b5ff4467`.
- CodeAssist Build and device verification are pending. Do not mark Build 31 successful until the user explicitly confirms.
- No Supabase/database/schema changes.


## Build 31 — Note Reader/Editor ripple removal and full-width tap target (user-confirmed successful)

- Removed visible ripple feedback throughout the Note Reader/Editor using the screen's ripple configuration.
- Preserved the 22dp visual horizontal inset and enabled taps across the full content region, including margin and spacing areas, to enter Editing Mode. Title/body controls retain their dedicated focus and cursor behavior.
- The initial source attempt was corrected after CodeAssist reported a nullable `LocalIndication` type error and a missing closing brace. The final source removes the invalid `LocalIndication provides null` entry, retains `LocalRippleConfiguration provides null`, and closes the composable scopes correctly.
- Final source fix commit: `e3800c58e0ea9616a7302719c1c2254c7de99859`.
- **User-confirmed on 2026-11-21:** CodeAssist Build completed successfully; user also verified that ripple feedback was gone and taps across the content area entered Editing Mode.
- No Supabase/database/schema changes.


## Build 32 — Note Reader/Editor top-bar alignment and toolbar icons (source committed; Build pending)

- Aligned the top app-bar controls to the same 22dp horizontal inset used by the note title/content. The Back control is on the left; right-side actions are grouped and right-aligned.
- Replaced text glyphs with custom-drawn outline icons: Back arrow, Reading Mode bookmark, Editing Mode Undo/Redo arrows, and yellow Save checkmark. No new dependency was added.
- Preserved the root `.imePadding()` behavior. The editing toolbar remains attached to the bottom of the available app area: it moves immediately above the software keyboard while the keyboard is open, and returns to the bottom when the keyboard is hidden without leaving Editing Mode.
- Source file: `app/src/main/kotlin/com.teddy.bpositive/ui/screens/NoteDetailScreen.kt`.
- Commit: `31da483988dbb89e4271208b72a5b4cba35fea54`.
- **User-confirmed on 2026-11-21:** CodeAssist Build completed successfully. User tested the screen and reported remaining alignment, reading-scroll and keyboard-toolbar behavior defects, addressed in Build 33.
- No Supabase/database/schema changes.


## Build 33 — Note Reader/Editor alignment, reading scroll and keyboard toolbar (single commit; Build pending)

- Replaced Material `IconButton` controls in the top bar with exact 24dp clickable icon bounds. This removes the default minimum touch-target inset from the visual alignment calculation: the Back icon now starts at the 22dp content inset, and right-side icons end at the matching 22dp inset. Tap targets match the icon bounds and do not add visual padding.
- Added vertical scrolling to the Note content region. Scroll gestures move through long notes in Reading Mode; tap gestures remain the entry to Editing Mode, while the existing body text position calculation is retained for cursor placement.
- Removed vertical `weight` constraints from children inside the scroll container and gave the body area a 240dp minimum height so the scrollable column can measure content correctly.
- Added `android:windowSoftInputMode="adjustResize"` to MainActivity. The screen's existing root `.imePadding()` now receives the keyboard resize/inset and keeps the Editing Toolbar immediately above the keyboard. When the keyboard hides while Editing Mode remains active, the toolbar returns to the bottom of the screen.
- Build 32 successful confirmation was recorded in Master Documentation and Build History in this same commit.
- **Build 33 CodeAssist Build and device verification are pending.** Do not mark successful until the user confirms.
- No Supabase/database/schema changes.


## Build 34 — Compose UI Preview additions (user-confirmed successful Build; Preview Interpreter limitations remain)

- Added Preview composables at the ends of 14 existing UI Kotlin source files, covering reusable components, dialogs, application screens and theme previews. The additions use sample/static data and no-op callbacks where applicable.
- Preview additions were limited to the UI source files; no Supabase, database, repository, Gradle, manifest, or other non-UI source files were changed by this task.
- Commit: `e75317c71ab453cd909012a8e3673ea860b3b835`.
- **User-confirmed on 2026-11-22:** CodeAssist Build completed successfully after the Preview additions.
- During Preview rendering (separate from the successful app Build), CodeAssist reported interpreter errors in dependency/data-layer declarations, including Kotlin standard-library calls, OkHttp extension functions, `org.json` methods, `android.os.Handler`, and functions that could not be lowered after earlier parse failures. These are Preview Interpreter diagnostics and are not, by themselves, evidence of Android compilation failures.
- Initial Preview rendering exposed CodeAssist Interpreter limitations in backend/data dependencies. Follow-up commit `d6f87570ac184def609074db9ce81547f432eed8` replaced the affected files' Preview composables with self-contained sample UI so the Preview Interpreter no longer needs to instantiate those backend models/repositories.
- **User-confirmed on 2026-11-22:** Preview rendering now works in all four checked files: `NotificationInboxScreen.kt`, `ProfileScreen.kt`, `AdminPanelScreen.kt`, and `WorkspaceScreens.kt` (Trash and Settings previews). The user supplied screenshots for Notification Inbox and Profile; the user separately confirmed Admin Panel and Workspace previews also work.
- These previews are static/sample representations with no-op actions; they do not establish that every preview exactly matches the live runtime UI.
- No Supabase/database/schema changes.


## Build 35 — Restore the existing Note Reader/Editor caret auto-scroll baseline (Build pending)

- Compared the current Note Reader/Editor source with commit `409c7b16ca020553f654e33d71d7d6c643d7eafc`. GitHub confirmed the only intervening source change was a four-line conditional bottom-padding addition (`120.dp` while editing, `24.dp` while reading); the cursor measurement, IME-settle wait, viewport comparison and `animateScrollBy()` logic were otherwise unchanged.
- Removed only that extra conditional bottom padding, restoring the earlier content layout while preserving the existing cursor-position calculation and automatic scroll implementation.
- Source commit: `1210f4aff094f1b95cb8df286936f3f8037096f5`.
- No other UI, editor behavior, data, database, Supabase, migration or configuration files changed.
- **CodeAssist Build and device verification are pending user confirmation.**


## Build 36 — Notes Selection Mode and Dedicated Notes Settings (user-confirmed successful)

User confirmed on 2026-11-23 that CodeAssist Build completed successfully after the Notes actions implementation.

Source commits on `main`:
- `9d5c5643ab76bbe9a5f8d060cffb056a0009c80a` — Added Notes selection mode, per-note selection controls, a selection count, select-all/clear selection, bulk Delete action, and a dedicated Notes Settings screen.
- `ee4a9e22298fcb1ef2a6b6321576754397b534c3` — Connected bulk deletion to the existing note-delete synchronization callback and local save path.
- `79406bdcec6d2c40a0284a1195cec0d2383af92d` — Added the vertical-scroll import and prevented the Notes FAB from appearing while the dedicated Notes Settings screen is open.

Implemented in `app/src/main/kotlin/com.teddy.bpositive/ui/screens/NotesScreen.kt`:
- Checklist action opens Selection Mode.
- Visible note cards gain checkboxes; tapping a card toggles its selection while Selection Mode is active.
- The selection header displays the selected count, offers All/None selection for the currently displayed list, and provides bulk Delete and close actions.
- Notes Settings opens as a separate screen within the Notes feature, not the app-wide Settings screen.
- Settings currently include Compact Cards, Larger Text, Newest First / Oldest First sorting, and Reset to Default.
- Notes feature preferences are persisted locally using SharedPreferences.
- Existing Search title/content matching remains integrated with the visible note list and sorting.

Bulk deletion is wired to the existing `syncNoteDelete` callback for each selected note, removes selected IDs from the current local notes collection, and calls the existing save path. No new archive state or Archive action was added because the current Note model does not expose a verified archive workflow.

No Supabase schema/migration, production database, paid plan, or app-wide Settings changes were made.

**User-confirmed on 2026-11-23:** “Successfully Build Completed!” The user explicitly confirmed the CodeAssist Build after these changes. This confirms compilation/build completion; no separate exhaustive device regression test has been reported yet.


## Build 37 — Note Card long-press action dialog (user-confirmed successful)

- Added a long-press gesture to each Note Card (disabled while Selection Mode is active).
- Long press opens an action dialog showing Pin, Lock / Encryption, Share, Delete and Close options.
- This milestone is UI-only: the action rows currently dismiss the dialog and do not execute the corresponding note operations. Existing Selection Mode bulk Delete remains unchanged.
- Implementation file: `app/src/main/kotlin/com.teddy.bpositive/ui/screens/NotesScreen.kt`.
- Commit: `5045f3c32e82be44505e8862b50551a1f8393e1f`.
- **User-confirmed on 2026-11-23:** CodeAssist Build completed successfully.
- No Supabase/database/schema changes.


## Build 38 — Replace Material Icons Extended with lightweight Canvas glyphs (user-confirmed successful)

- User confirmed on 2026-11-23 that CodeAssist Build completed successfully and supplied a screenshot showing the Note actions dialog with the custom icons.
- Removed `androidx.compose.material:material-icons-extended` from `app/module.toml` to avoid packaging the large extended icon library.
- Replaced the five Material icon vector imports/usages in `NotesScreen.kt` with local Canvas-drawn glyphs for Bookmark, Lock, Share, Delete and Close.
- Source commits: `069c7f6433621778e59ec0685dbead6197639dff` (Canvas glyphs) and `9104acd83e287ddbc01873b8a96e9aaa03379a13` (dependency removal). A later local sync commit was `bdfab93888f6c4424b298d4f3b883d9b578c03dd`; merge commit `a391b9322df967bdac3592014161445c8ff2ee1b`.
- User reported the icons looked good. The dialog actions remain UI-only; action rows still only dismiss the dialog.
- No Supabase/database/schema changes.


## Build 39 — Notes vault cryptography foundation (user-confirmed successful Build; feature integration pending)

- User confirmed CodeAssist Build completed successfully after adding `app/src/main/kotlin/com.teddy.bpositive/security/NotesEncryption.kt`.
- Added client-side cryptographic primitives only; no UI, note storage, sync, or Supabase integration has been connected yet.
- Uses AES-256-GCM for authenticated encryption, PBKDF2-HMAC-SHA256 for deriving wrapping keys, a random 256-bit master key, and a generated 256-bit URL-safe Recovery Key.
- The master key is independently wrapped for the Master Password and Recovery Key. The serialized vault envelope contains salts, nonces and wrapped master-key ciphertext; it does not contain the plaintext password, recovery key, or master key.
- Includes password unlock, recovery-key unlock, password re-wrapping, and note-field encrypt/decrypt primitives.
- Implementation commit: `cfdc0cdcbfd186985d0d0b60c01c9bfbbaed11b8`.
- User-confirmed Build success is not a cryptographic security audit or end-to-end test. The primitives are not yet wired into the app, local persistence, Supabase, or the Note action UI. Do not represent notes as encrypted or the Lock feature as functional yet.
- No Supabase schema, migration, production database, or paid-plan changes.

## Build 40 — Note actions: Pin, Delete-to-Trash and Share (user-confirmed successful)

- **User-confirmed on 2026-11-24:** “Successfully Build Completed!” The user confirmed that the CodeAssist Build for this change-set completed successfully.
- Connected the Note Card long-press action dialog to real note actions:
  - Pin / Unpin calls the existing pin-toggle and save/synchronization flow.
  - Pinned Note Cards display a compact custom-drawn pin indicator; no additional icon dependency was introduced.
  - Delete asks for confirmation (“Move note to Trash?”), then uses the existing note-delete synchronization path, removes the note from the active local list and saves the change.
  - Share opens Android's native text-sharing chooser with the note title and content.
- The Lock option is deliberately **not active yet**. Selecting it displays a message that Secure Vault setup is not connected and explicitly states that the note has not been encrypted. Do not claim note encryption or functional locking.
- Source files:
  - `app/src/main/kotlin/com.teddy.bpositive/ui/screens/NotesScreen.kt`
  - `app/src/main/kotlin/com.teddy.bpositive/MainActivity.kt`
- Source commits on `main`:
  - `1338e68d7f4446af57974b1f21449baffb6370e0` — Wire action dialog callbacks, delete confirmation and pinned-card indicator.
  - `cb77c777dc95d8a181a6c7a563ef6e9a79a6581b` — Connect pin/delete/share to the app's existing state, sync and Android share flows.
  - `162af7489945d26e94cd51eeb05092b053d56903` — Clarify that Vault setup is required before note locking.
  - `a89526142c6c6cefaddaee5cd8d88f0737b32a1b` — Show an explicit inactive-vault notice when Lock is selected.
- No Supabase schema, migration, production database, or paid-plan changes. Live Supabase inspection before this change confirmed the existing `public.notes.is_pinned` and `deleted_at` columns and RLS remained in place; no database write was needed.
- Build confirmation establishes successful CodeAssist compilation/build as reported by the user. It does not establish exhaustive device regression testing or encryption security. The earlier cryptography primitives remain groundwork only; Secure Vault persistence, setup/unlock/recovery UI, note encryption integration and sync strategy are still pending.


## Build 41 — Pinned Note Card indicator and tap-to-unpin (user-confirmed successful)

- **User-confirmed on 2026-11-24:** “Successfully Build Completed!” CodeAssist Build completed successfully, as explicitly reported by the user.
- Refined the pinned-note indicator to a custom Canvas pushpin glyph (replacing the previous bookmark-style appearance). No external icon dependency was added.
- The pinned indicator on a Note Card is now clickable; tapping it invokes the existing pin-toggle callback and unpins the note. The Note action dialog's Unpin option remains available as a second way to unpin.
- File changed: `app/src/main/kotlin/com.teddy.bpositive/ui/screens/NotesScreen.kt`.
- Source commits:
  - `20990cab635c128a19516288978d21e5edf04438` — Refine pinned-note icon and tap-to-unpin.
  - `cd7f2fc68c0fd78be2a2da89b473311f1c539a1c` — Keep pushpin Canvas drawing non-composable.
- No Supabase schema, migration, production database or paid-plan changes.
- Secure Vault setup, persistence, recovery and end-to-end note encryption remain unimplemented; Lock remains inactive. Build success confirms compilation only, not a security audit or exhaustive device regression test.

## Build 42 — Secure Vault setup and local envelope persistence (user-confirmed successful)

- **User-confirmed on 2026-11-24:** “Successfully Build Completed!” CodeAssist Build completed successfully, as explicitly reported by the user.
- Added Secure Vault setup and entry from app Settings:
  - Master Password setup requires at least 12 characters and confirmation.
  - Generates a Recovery Key and requires the user to enter it again before saving; the key is shown during setup for the user to copy/store.
  - Existing Vault can be verified/unlocked with the Master Password from the screen.
  - Temporary password character arrays and the setup-returned master-key byte array are cleared after use.
- Added account-scoped local Vault envelope persistence in an app-private no-backup file. The serialized VaultEnvelope is encrypted at rest with Android Keystore AES-GCM; save uses a temporary file/rename strategy and reports storage errors without intentionally replacing the previous file on a failed write.
- Files added/changed:
  - `app/src/main/kotlin/com.teddy.bpositive/security/NotesVaultStorage.kt`
  - `app/src/main/kotlin/com.teddy.bpositive/ui/screens/SecureVaultScreen.kt`
  - `app/src/main/kotlin/com.teddy.bpositive/ui/screens/WorkspaceScreens.kt`
  - `app/src/main/kotlin/com.teddy.bpositive/MainActivity.kt`
- Source commits on `main`:
  - `ebd3b6` — Initial account-scoped Vault storage.
  - `651b43` — Secure Vault setup screen.
  - `af57223b6c1d5986259eb280f3b3d5cc008aa90a` — Secure Vault Settings entry.
  - `03d957e8bc3a53d481f11a832da255ff0859647f` — Secure Vault route/navigation.
  - `63617766e7c06802db268613ec39bc7a585ab177` — Encrypted no-backup local file storage.
  - `fc4e6a214bed8ba7006f94e9d413cab5cc67bcce` — Clear temporary password arrays.
  - `2cb4e81e4c27f60767b81b2dd9c55ea6eb94217e` — Preserve existing vault file if save fails.
  - `48c7a08ab99dafcb0a041142211ad0b93b6a9854` — Handle storage failure safely; latest implementation commit.
- The user confirmed the CodeAssist Build completed successfully. This is not a cryptographic audit or proof of hardware-backed Keystore storage.
- Recovery-Key unlock UI, multi-device envelope sync, password-change/recovery flows and Note Lock integration are not yet implemented. Existing notes are **not encrypted** by this milestone; the Note Lock action remains inactive. Do not claim end-to-end encryption or functional note locking.
- No Supabase schema, migration, production database or paid-plan changes. The existing Supabase Free Plan remains the budget constraint.

## Build 43 — Secure Vault Recovery Key Unlock (user-confirmed successful Build)

- **User-confirmed on 2026-11-24:** “Successfully Build Completed!” CodeAssist Build completed successfully, as explicitly reported by the user.
- Added a Recovery Key unlock mode to the existing Secure Vault unlock card. The user can switch between Master Password and Recovery Key modes; Recovery Key input is masked.
- Recovery Key verification uses the existing `NotesEncryption.unlockWithRecoveryKey()` path. On successful verification, the returned master-key byte array is cleared and the input state is cleared. Failed verification also clears the input state and displays a generic failure message.
- Switching back to Master Password clears the Recovery Key input; the existing Master Password verification path remains available and clears its returned key bytes after verification.
- Updated `deriveRecoveryKey()` to clear its trimmed temporary character array in a `finally` block after key derivation.
- Files changed:
  - `app/src/main/kotlin/com.teddy.bpositive/security/NotesEncryption.kt`
  - `app/src/main/kotlin/com.teddy.bpositive/ui/screens/SecureVaultScreen.kt`
- Implementation commits:
  - `f9c83d5a5c67c0a232553c024c82ae4cac498903` — Clear temporary Recovery Key character array after derivation.
  - `5e27be90bd23cff2247662f7067894d9448a9cb1` — Add Recovery Key unlock mode and retain Master Password fallback.
- **Follow-up user report (2026-11-24):** The user confirmed that Recovery Key Unlock is working. A separate wrong-key rejection test has not been explicitly reported.
- Scope limitations remain: existing notes are not encrypted; Note Lock is not integrated; multi-device Vault-envelope sync and password-change/recovery workflows remain pending. Recovery Key unlock verifies access to the existing Vault master key but does not itself encrypt notes.
- No Supabase schema, migration, production database or paid-plan changes.

## Build 44 — Secure Vault Account Envelope Sync (user-confirmed successful Build)

- User confirmed CodeAssist Build success on 2026-11-24. The user subsequently confirmed that pressing the Account Sync action made the Vault available to the same account on another device.
- Added account-scoped `public.vault_envelopes` storage and client API to synchronize only the encrypted Vault envelope. The Master Password, Recovery Key and unwrapped master key are not uploaded.
- New device behavior: when no local Vault exists, the app checks the signed-in account; if an envelope exists, it restores it into local Android-Keystore-protected storage. If the account check fails, setup is blocked rather than risking creation of a second independent Vault.
- Existing local Vault behavior in this milestone required the user to press the Account Sync button once. A different remote envelope is never overwritten; duplicate/simultaneous first-sync attempts are checked without upsert/overwrite.
- Production Supabase migration applied (additive table only): `backend/supabase/migrations/20261124044324_build44_secure_vault_envelopes.sql`. Table has a user_id primary key referencing auth.users, JSONB envelope, timestamps, RLS, owner-only authenticated SELECT/INSERT, and no client UPDATE/DELETE grant or policy. Live checks verified authenticated SELECT/INSERT, no UPDATE, no anon SELECT, RLS enabled. No paid plan change.
- Files added/changed: `data/SupabaseVaultApi.kt`, `ui/screens/SecureVaultScreen.kt`, `MainActivity.kt`, and the migration above.
- Source commits: `8a03c471b9a76d41c87a957bebca02a16b665560` (migration), `e31639f9bc9014ddc32f899026093b921f4a1239` (API), `5929680d6b5c2141cac856226cfed078526fca1a` (screen), `f4f44fc252fd285700af1d89a387736004364475` and `f63b971c0a9312de5717da4600296504f8a6714e` (session wiring/guard).
- User confirmed successful CodeAssist Build and successful account sync on a second device. This is functional user-reported verification, not a cryptographic audit or exhaustive multi-device/network test.
- Limitations: only the Vault envelope syncs; notes themselves are not encrypted or synchronized by this feature. No remote envelope replacement, password-change synchronization, Vault deletion workflow or continuous background sync. The user initially had to trigger sync manually; Build 45 removes that requirement.

## Build 45 — Automatic Secure Vault Account Sync (user-confirmed successful Build)

- User confirmed CodeAssist Build success on 2026-11-24 and reported that the automatic sync change works.
- When a local Vault is found on Secure Vault screen entry, the app now automatically calls the safe check-before-create sync flow. If the same envelope already exists remotely, it reports already synced; if no envelope exists, it creates the account row; if a different envelope exists, it refuses to overwrite it.
- Removed the manual `Sync Vault to Account` button and its unused callback. The screen now displays automatic sync status/progress text.
- When no local Vault exists, the existing account-first restore/check behavior remains unchanged.
- File changed: `app/src/main/kotlin/com.teddy.bpositive/ui/screens/SecureVaultScreen.kt`.
- Commits: `b8f60cec15a2faacd70d2cb8b4e64d8684a7294f` (automatic sync on local Vault discovery), `d425d700919e644b8d9444994982d6895aa32511` (remove manual sync action).
- User confirmed Build success and earlier verified that the same account's Vault becomes available on the second device after Account Sync. Automatic invocation is now included; do not claim exhaustive offline/race/device testing beyond what the user reported.
- No new database migration or production schema change. The existing Build 44 table and RLS remain in use.
- Limitations remain: only the encrypted Vault envelope syncs, not notes; different remote envelopes are never overwritten; no password-change/replacement/delete workflow or continuous background synchronization.


## Latest user-confirmed state

- Build 45 CodeAssist Build completed successfully (user-confirmed 2026-11-24).
- User reports automatic Vault account sync works. The live Supabase `public.vault_envelopes` table was read-only checked after the two-device test and contained one row.
- Latest source HEAD before documentation update: `d425d700919e644b8d9444994982d6895aa32511`.

## Build 46 — In-memory Vault Unlock Session Foundation (CodeAssist Build pending)

- Source implementation is committed to `main`; the user has not yet built or confirmed this Build.
- Added `security/VaultSessionManager.kt`, which holds a defensive copy of the unlocked 256-bit Vault master key in process memory only, associates it with one user ID, exposes defensive key copies to future consumers, and zeroes the held key on lock/replacement.
- Secure Vault Master Password and Recovery Key verification now place the successfully unwrapped key into the in-memory session manager, then zero the temporary returned byte array. No key is persisted by this manager.
- `MainActivity.onStop()` clears the in-memory Vault key when the app leaves the foreground; sign-out also clears it explicitly.
- Files changed/added:
  - `app/src/main/kotlin/com.teddy.bpositive/security/VaultSessionManager.kt` (new)
  - `app/src/main/kotlin/com.teddy.bpositive/ui/screens/SecureVaultScreen.kt`
  - `app/src/main/kotlin/com.teddy.bpositive/MainActivity.kt`
- Commits: `14cfaf952dfff9c04c53c4a63838186dc25fc773`, `929784b47c6115d54080f1c6b776ce1dfdab0b4c`, `9cca657531fd6cfc3d05c3a1a999704190542e10`, `6e33afa529d71984a50c19c6a3d417e3b2cc91a8`.
- Current implementation is groundwork only: Note Lock is not yet wired; note fields remain plaintext in local storage, pending sync metadata and Supabase. No note encryption, note unlock UI, auto-lock timer, or database change is included in this Build.
- CodeAssist Build and device verification are pending user confirmation. Do not mark Build 46 successful until the user reports it.

## Build 46 — In-memory Vault Unlock Session Foundation (USER-CONFIRMED SUCCESSFUL)

- User explicitly confirmed CodeAssist Build success on 2026-11-24.
- Added `security/VaultSessionManager.kt`: holds a defensive copy of the unlocked 256-bit Vault master key in process memory only, scopes it to one user ID, exposes defensive copies for consumers, and zeroes the held key on lock/replacement.
- Master Password and Recovery Key unlock flows now store the unwrapped key in this in-memory session manager and clear the temporary returned byte array.
- `MainActivity.onStop()` clears the in-memory Vault key when the app leaves the foreground; sign-out clears it explicitly.
- Files: `security/VaultSessionManager.kt` (new), `ui/screens/SecureVaultScreen.kt`, `MainActivity.kt`.
- Commits: `14cfaf952dfff9c04c53c4a63838186dc25fc773`, `929784b47c6115d54080f1c6b776ce1dfdab0b4c`, `9cca657531fd6cfc3d05c3a1a999704190542e10`, `6e33afa529d71984a50c19c6a3d417e3b2cc91a8`.
- User-reported Build compilation success. No separate on-device lifecycle/key-memory test report was supplied.
- Limitations: Note Lock is not wired. Note title/content remain plaintext in local storage, pending sync metadata and Supabase. No note encryption, unlock UI, timed auto-lock or database change in Build 46.

## Build 47 — Versioned Encrypted Note Payload Codec (CodeAssist Build pending)

- Added `security/NoteEncryptionCodec.kt` as a small, versioned serialization boundary for encrypted note title/content fields.
- The codec requires an unlocked Vault session for the matching user ID, obtains a defensive master-key copy from `VaultSessionManager`, encrypts title and content independently with the existing AES-256-GCM field primitive (fresh nonce per field), and clears its key copy in `finally`.
- Decode authenticates both fields and fails closed on unsupported format, malformed ciphertext, wrong key or tampering. The JSON format stores `format_version`, encrypted `title`, and encrypted `content` only.
- New file: `app/src/main/kotlin/com.teddy.bpositive/security/NoteEncryptionCodec.kt`.
- Commit: `a0a73eab627b2f23d55df9ca09e3359d89e684b4`.
- Important: this codec is not yet connected to local note storage, sync queue, Supabase notes/conflict APIs, realtime, search or UI. Existing notes remain plaintext and Note Lock is not active. This Build must not be described as enabling note encryption.
- CodeAssist Build and runtime tests pending user confirmation.

## Build 47 — Versioned Encrypted Note Payload Codec (USER-CONFIRMED SUCCESSFUL)

- User explicitly confirmed CodeAssist Build success on 2026-11-24.
- Added `security/NoteEncryptionCodec.kt` as a versioned serialization boundary for encrypted note title/content fields.
- Codec requires an unlocked Vault session for the matching user ID, obtains a defensive master-key copy, encrypts title and content independently with the existing AES-256-GCM field primitive (fresh nonce per field), and clears its key copy in `finally`.
- Decode authenticates both fields and fails closed on unsupported format, malformed ciphertext, wrong key or tampering. JSON contains `format_version`, encrypted `title`, and encrypted `content`.
- New file: `app/src/main/kotlin/com.teddy.bpositive/security/NoteEncryptionCodec.kt`.
- Commit: `a0a73eab627b2f23d55df9ca09e3359d89e684b4`.
- User-reported Build compilation success. No separate runtime encryption/decryption or tamper test report was supplied.
- Limitations: codec is not connected to local note storage, pending sync, Supabase, realtime, conflict handling, search or UI. Existing notes remain plaintext; Note Lock is not active. No database change.

## Build 48 — Encrypted Local Notes Storage Migration Foundation (CodeAssist Build pending)

- Added `data/EncryptedLocalNotesStorage.kt` as an account-scoped encrypted snapshot store, separate from the currently active plaintext `LocalNotesStorage`.
- Uses `NoteEncryptionCodec` to encrypt each note title/content independently. Note ID, pin state, timestamps and color remain metadata in the local JSON snapshot; do not claim all note metadata is encrypted.
- Includes `stageLegacyMigration()`: copies the existing plaintext note cache into the encrypted snapshot, reads it back and checks full Note equality before reporting staged. It deliberately does not delete or overwrite the original plaintext cache.
- Includes read/write and encrypted-snapshot existence APIs. Decryption requires the matching account's unlocked Vault session.
- New file: `app/src/main/kotlin/com.teddy.bpositive/data/EncryptedLocalNotesStorage.kt`.
- Commit: `b017c8af3d52d1bb0e8713ce8826a361b85c10e7`.
- Important: this is a migration foundation only and is not yet connected to the active Notes UI, normal local save/load, pending sync queue, Supabase, realtime or conflict handling. Active notes remain in the existing plaintext cache and cloud table. The plaintext source is intentionally preserved.
- No Supabase schema/migration or paid-plan changes. CodeAssist Build and runtime migration tests pending user confirmation.

## Build 47 — Versioned Encrypted Note Payload Codec (USER-CONFIRMED SUCCESSFUL)

- User explicitly confirmed CodeAssist Build success on 2026-11-24.
- Added `security/NoteEncryptionCodec.kt` as a versioned serialization boundary for encrypted note title/content fields.
- Codec requires an unlocked Vault session for the matching user ID, obtains a defensive master-key copy, encrypts title and content independently with existing AES-256-GCM field primitive (fresh nonce per field), and clears its key copy in `finally`.
- Decode authenticates both fields and fails closed on unsupported format, malformed ciphertext, wrong key or tampering. JSON contains `format_version`, encrypted `title`, and encrypted `content`.
- New file: `app/src/main/kotlin/com.teddy.bpositive/security/NoteEncryptionCodec.kt`; commit `a0a73eab627b2f23d55df9ca09e3359d89e684b4`.
- User-reported Build compilation success; no separate runtime/tamper test report. Codec not connected to active storage/sync/UI; notes remain plaintext. No database change.


## Build 48 — Encrypted Local Notes Storage Migration Foundation (USER-CONFIRMED SUCCESSFUL)

- User explicitly confirmed CodeAssist Build success on 2026-11-24.
- Added `data/EncryptedLocalNotesStorage.kt`, an account-scoped encrypted snapshot store using `NoteEncryptionCodec` for note title/content. Note ID, pin state, timestamps and color remain metadata.
- `stageLegacyMigration()` copies the existing plaintext cache into encrypted storage, decrypts it again and checks complete Note equality before reporting staged. It does not delete or overwrite the original plaintext cache.
- New file: `app/src/main/kotlin/com.teddy.bpositive/data/EncryptedLocalNotesStorage.kt`; commit `b017c8af3d52d1bb0e8713ce8826a361b85c10e7`.
- User-reported Build compilation success only; no migration runtime result reported. The class is not yet connected to active Notes UI/save/load/sync. Active local and cloud notes remain plaintext. No Supabase migration or paid-plan change.


## Build 49 — Secure Vault Local Notes Migration Action (USER-CONFIRMED SUCCESSFUL)

- Added an explicit action to the Secure Vault Unlock screen: `Prepare Encrypted Local Copy`.
- The action requires the matching account's Vault to be unlocked in `VaultSessionManager`, then invokes `EncryptedLocalNotesStorage.stageLegacyMigration()` for the current user.
- Displays progress and result states: verified encrypted copy with note count, existing snapshot, no legacy local notes, or safely stopped error.
- Original plaintext local notes are not deleted or overwritten. This Build does not cut over the active Notes UI or change the Supabase notes table; cloud notes remain plaintext.
- File changed: `app/src/main/kotlin/com.teddy.bpositive/ui/screens/SecureVaultScreen.kt`.
- Commit: `b1188192b3f43078d5d84e1d1d758755a06a22f2`.
- User confirmed successful CodeAssist Build and reported that 10 notes were staged in the encrypted local copy. Original plaintext notes remain preserved.

## Build 50 — Encrypted Offline Sync Queue Migration Preparation (USER-CONFIRMED BUILD SUCCESS)

- Added `data/EncryptedNoteSyncQueue.kt`, an account-scoped encrypted snapshot for pending note sync records. Note title/content are encrypted through `NoteEncryptionCodec`; operation, local/client IDs, pin state and cloud metadata remain queue metadata.
- Added `stageLegacyMigration()`: requires the matching user's Vault to be unlocked, copies pending legacy queue records, decrypts and compares each title/content and key metadata against the original, persists the encrypted snapshot, then reads it back and authenticates it again.
- Added `loadStagedRecords()` to read/decrypt the staged snapshot only while the matching Vault is unlocked.
- Added a Secure Vault screen action, `Prepare Encrypted Offline Queue`, with progress/result feedback.
- The original plaintext queue is deliberately preserved. This is a staged migration only: `NoteSyncRepository` and existing queue producers/consumers still use the legacy queue. No active queue cutover, local notes storage cutover, Vault startup gate, cloud note encryption, or Supabase schema change is included.
- Files added/changed: `app/src/main/kotlin/com.teddy.bpositive/data/EncryptedNoteSyncQueue.kt`, `app/src/main/kotlin/com.teddy.bpositive/ui/screens/SecureVaultScreen.kt`.
- Implementation commits: `6a533217663e4c8698e3dfa7b435dcc19e7f0b16` (encrypted queue migration class), `c6dce0f91ac66dd744b6adbdfd94d66c595b88e9` (Vault UI action), `db6a4e124b8f19f3563519d1764b94108976baef` (strict comparison against legacy records).
- No Supabase migration, production database mutation or paid-plan change.
- User explicitly confirmed CodeAssist Build success on 2026-11-24. Runtime encrypted-queue migration execution/count has not yet been reported.
- The active sync queue is still plaintext; this milestone only prepares a separate encrypted snapshot. Do not describe active sync as encrypted until a later cutover is implemented.

## Build 51 — Encrypted Offline Queue Migration Integrity Hardening (USER-CONFIRMED SUCCESSFUL)

- Hardened `EncryptedNoteSyncQueue.stageLegacyMigration()` so an existing encrypted snapshot is compared against the complete current legacy pending queue. If queue records have changed, the encrypted snapshot is refreshed instead of incorrectly reporting it as already present.
- Equality verification covers decrypted title/content, local note ID, client ID, operation, pin state, cloud note ID and cloud updated timestamp, both before persistence and after reading the snapshot back.
- Snapshot validation rejects missing/invalid metadata, unsupported operation values, invalid IDs, and unauthenticated or malformed encrypted fields. `loadStagedRecords()` validates the snapshot before decoding records.
- The legacy plaintext queue remains active and unchanged; the encrypted queue remains a staged migration copy. No active queue cutover, local note-storage cutover, Supabase schema change, production DB mutation or paid-plan change.
- File changed: `app/src/main/kotlin/com.teddy.bpositive/data/EncryptedNoteSyncQueue.kt`.
- Implementation commit: `c741818ab6c1551586cbe0b0f651c62c0fe1a8a8`.
- **User confirmation (2026-11-24):** “Successfully Build Completed!” CodeAssist Build completed successfully. Runtime migration execution/count was not separately reported.

## Build 52 — Encrypted Local Notes Migration Integrity Hardening (USER-CONFIRMED SUCCESSFUL)

- Updated `EncryptedLocalNotesStorage.stageLegacyMigration()` to compare an existing encrypted snapshot against the complete current plaintext note cache, including title, content, ID, pin state, timestamps and color.
- If the source notes changed, the encrypted snapshot is refreshed and read back for full Note equality verification. The UI distinguishes a newly staged copy from a refreshed copy.
- Added strict snapshot format, required-field, metadata-type, ID and color validation plus authenticated encrypted-field decoding before a snapshot is loaded or accepted as matching.
- If the plaintext source is empty but an encrypted snapshot already exists, the existing snapshot is retained rather than replaced with an empty copy. The plaintext source is not modified.
- Original plaintext notes remain preserved. This is still a staged migration only: active Notes UI/storage, sync queue, Supabase notes, realtime and conflict flows have not been switched to encrypted storage.
- Files changed:
  - `app/src/main/kotlin/com.teddy.bpositive/data/EncryptedLocalNotesStorage.kt`
  - `app/src/main/kotlin/com.teddy.bpositive/ui/screens/SecureVaultScreen.kt`
- Implementation commits: `6ff3797f74c06381c9270b96eadd7a625386d436`, `042390c568159a0875f1a01ccc35f308cb88a6ce`.
- **User confirmation (2026-11-24):** After updating CodeAssist to 3.48.2, the user reported “Successfully Build Completed!” This confirms the CodeAssist Build completed; encrypted migration runtime checks were not separately reported.
- No Supabase migration, production database mutation or paid-plan change.

## Build 53 — Complete Local Note Snapshot Encryption (USER-CONFIRMED SUCCESSFUL)

- Extended `NoteEncryptionCodec` with full-`Note` encode/decode operations. The complete note object—including ID, title, content, pin state, creation/update timestamps and color—is serialized into one AES-256-GCM authenticated encrypted payload.
- Updated `EncryptedLocalNotesStorage` to write snapshot format version 2. Each stored note entry now contains only the encrypted full-note payload; note metadata is no longer exposed as plaintext in the staged encrypted snapshot.
- Kept format-version-1 snapshot reading and validation for backward compatibility. When the plaintext legacy cache is available, running the migration refreshes a valid version-1 snapshot into version 2 and verifies the full decoded `Note` list after persistence.
- Existing encrypted snapshots are authenticated before replacement. If the legacy plaintext cache is empty, an existing valid snapshot is preserved rather than overwritten.
- The plaintext legacy cache remains unchanged. This is still migration preparation only: active Notes UI/storage, pending sync queue, Supabase notes, realtime and conflict flows are not switched to encrypted storage.
- Files changed:
  - `app/src/main/kotlin/com.teddy.bpositive/security/NoteEncryptionCodec.kt`
  - `app/src/main/kotlin/com.teddy.bpositive/data/EncryptedLocalNotesStorage.kt`
- Implementation commits:
  - `3fde3d500663ea184d67278a79d239fef4a5324b` — full-note encryption codec.
  - `602b9b5301a11f72ef53bb885e9f3b03378c2240` — version-2 encrypted local snapshot and version-1 compatibility.
  - `712099641e95c605c1a9caacdce4f8f6c44978d1` — clarify full-note encryption behavior in the storage documentation comment.
- No Supabase migration, production database mutation or paid-plan change.
- **User confirmation (2026-11-24):** The user explicitly reported “Successfully Build Completed!” This confirms the CodeAssist Build compiled successfully.
- Runtime migration execution, encrypted snapshot version-2 contents, version-1 upgrade behavior and repeated-run idempotency were not separately reported or verified; do not claim those runtime tests passed.


## Build 54 — Encrypted Local Snapshot Atomic Write & Integrity Hardening (USER-CONFIRMED SUCCESSFUL)

- Hardened `EncryptedLocalNotesStorage.saveNotes()` so a new encrypted snapshot is first written to a temporary per-account preference key, read back, authenticated, decrypted and compared with the complete input Note list before it replaces the last known-good snapshot.
- The final promotion writes the verified snapshot and removes the temporary key in one SharedPreferences commit. If staging or verification fails, the temporary key is cleaned up and the existing canonical snapshot is not intentionally replaced.
- Added pre-write validation for positive note IDs, nonblank colors and duplicate IDs.
- Strengthened snapshot validation for both format version 2 and legacy version 1: exact document/entry structure, authenticated payload decoding, valid note identity/color and duplicate-ID rejection.
- This remains encrypted snapshot storage/migration hardening only. The active Notes UI/storage, sync queue, Supabase notes, realtime and conflict flows are not switched to encrypted storage.
- File changed: `app/src/main/kotlin/com.teddy.bpositive/data/EncryptedLocalNotesStorage.kt`.
- Implementation commit: `5b5bfc620a1663db061bc172044680e246434a06`.
- No Supabase migration, production database mutation or paid-plan change.
- **User confirmation (2026-11-24):** The user explicitly reported “Successfully Build Completed!” after pulling Builds 53 and 54 together. This confirms CodeAssist compilation for both Builds.
- Device/runtime migration checks remain unreported; do not claim the atomic-write failure paths or on-device migration were runtime-tested.


## Builds 55–57 — Read-only Encrypted Migration Audit (USER-CONFIRMED CODEASSIST BUILD SUCCESS)

These three closely related milestones are intentionally grouped into one source/documentation commit and one CodeAssist Build to reduce repeated build cycles.

### Build 55 — Local encrypted snapshot audit
- Added `EncryptedLocalNotesStorage.inspectMigration()`, a read-only audit that requires the matching Vault to be unlocked, authenticates/decrypts the stored snapshot, and compares the complete decoded Note list with the current legacy plaintext source.
- Reports matching source, mismatch counts, missing encrypted snapshot, or an empty legacy source where source comparison is unavailable. It does not stage, refresh, overwrite or delete data.

### Build 56 — Encrypted offline queue audit
- Added `EncryptedNoteSyncQueue.inspectMigration()`, a read-only audit that authenticates/decrypts the staged queue and compares complete SyncRecord values with the current legacy pending queue.
- Reports matching source, mismatch counts, missing encrypted snapshot, or an empty legacy queue where source comparison is unavailable. It does not stage, refresh, overwrite or delete data.

### Build 57 — Secure Vault verification UI
- Added a `Verify Encrypted Copies` action to Secure Vault. It runs both audits and displays separate local-note and offline-queue results.
- The action requires the matching Vault to be unlocked. It is read-only; it does not activate encrypted storage or queue cutover.
- Files changed:
  - `app/src/main/kotlin/com.teddy.bpositive/data/EncryptedLocalNotesStorage.kt`
  - `app/src/main/kotlin/com.teddy.bpositive/data/EncryptedNoteSyncQueue.kt`
  - `app/src/main/kotlin/com.teddy.bpositive/ui/screens/SecureVaultScreen.kt`
- No Supabase migration, production database mutation, paid-plan change, active Notes storage cutover or active sync-queue cutover.
- **User confirmation (2026-11-24):** The user explicitly reported “Successfully Build Completed!” after pulling this grouped commit. This confirms CodeAssist compilation for Builds 55–57.
- On-device audit execution and its actual result remain unreported; do not claim the local-note or queue comparison passed at runtime.


## Builds 58–59 — Background Audit Execution & Strict Queue Validation (single grouped commit; USER-CONFIRMED CODEASSIST BUILD SUCCESS)

### Build 58 — Run encrypted migration audits off the UI thread
- Moved the Secure Vault's read-only local-note and encrypted-queue audit work to `Dispatchers.IO` using the Compose coroutine scope.
- Preserves progress feedback and reports unexpected audit execution errors; the coroutine restores the loading state in `finally`.
- This prevents snapshot authentication/decryption and full-list comparisons from blocking Compose UI rendering during the audit.
- Audit remains read-only and requires the matching Vault to be unlocked.

### Build 59 — Strict encrypted queue snapshot validation
- Requires the encrypted queue snapshot root and each record to contain exactly the supported fields.
- Rejects duplicate local note IDs and duplicate client IDs.
- Requires a supported non-null UPSERT/DELETE operation, valid IDs, nonblank client IDs, valid optional cloud IDs/timestamps, and authenticated encrypted fields.
- The stricter validation is used by both staged-record loading and migration comparison; no existing queue data is rewritten by this change.
- Files changed:
  - `app/src/main/kotlin/com.teddy.bpositive/ui/screens/SecureVaultScreen.kt`
  - `app/src/main/kotlin/com.teddy.bpositive/data/EncryptedNoteSyncQueue.kt`
- No Supabase migration, production database mutation, paid-plan change, active Notes storage cutover or active sync-queue cutover.
- **User confirmation (2026-11-24):** The user explicitly reported successful CodeAssist Build after pulling the grouped commit. Runtime audit execution/results were not separately reported.


## 15. Build 60 — Per-note Secure Vault Lock/Unlock integration (USER-CONFIRMED CODEASSIST BUILD SUCCESS)

- Connects the Note Card Action Dialog to the existing Vault master key and AES-GCM full-note codec.
- Locked notes are saved locally as encrypted full-note payloads; plaintext title/content and note metadata are not written into the local note snapshot.
- Cloud sync uses existing `notes.title` and `notes.content` text fields with the versioned `teddy-note-encrypted-v1:` ciphertext envelope. No schema migration or bulk rewrite is needed.
- Cloud hydration recognizes encrypted envelopes and displays a masked placeholder.
- Editing and pinning protected notes refresh the encrypted payload before persistence and sync.
- Protected note content is masked in Compose state when the activity enters the background.
- **User confirmation (2026-11-24):** The user explicitly confirmed that all relevant functionality works in runtime, including per-note Lock/Unlock, encrypted cloud synchronization, and the other Secure Vault workflows.


## 16. Builds 61–63 — Per-note Secure Vault recovery, safety and sync integration (single grouped commit; USER-CONFIRMED CODEASSIST BUILD SUCCESS)

These three milestones are grouped into one source commit so the user pulls once and runs one CodeAssist Build.

### Build 61 — Protected-note action and lifecycle safeguards
- Masked notes no longer expose Pin or Share actions in the Note Card Action Dialog; Delete and Unlock remain available.
- MainActivity rejects pin changes, edits and sharing for masked notes or protected notes when the matching Vault session is not unlocked. This prevents placeholder text from being re-encrypted over the original protected payload.
- When the app enters the background, protected notes are masked and an open protected-note editor is closed with its plaintext editor state cleared before the local note snapshot is saved.

### Build 62 — Encrypted Trash and conflict recovery
- Trash and conflict-copy cards detect the versioned encrypted cloud envelope and display a safe generic description instead of ciphertext.
- Restoring a protected note from Trash or a protected conflict copy reconstructs a masked local Note with its encrypted payload, rather than treating the envelope string as ordinary plaintext note content.
- Existing unencrypted Trash and conflict-copy records retain their previous restore behavior.

### Build 63 — Secure Vault navigation and accurate migration status
- Android system Back is handled inside Secure Vault and invokes the same callback as the visible Back button. This allows a pending per-note Lock/Unlock action to resume after the user returns from Vault.
- Updated Secure Vault explanations to distinguish individually locked notes from the separate legacy encrypted-snapshot migration and the staged encrypted queue copy.
- No new dependency or Supabase schema change.

- Files changed:
  - `app/src/main/kotlin/com.teddy.bpositive/MainActivity.kt`
  - `app/src/main/kotlin/com.teddy.bpositive/ui/screens/NotesScreen.kt`
  - `app/src/main/kotlin/com.teddy.bpositive/ui/components/NoteComponents.kt`
  - `app/src/main/kotlin/com.teddy.bpositive/ui/screens/SecureVaultScreen.kt`
- No Supabase migration, production database mutation, destructive operation or paid-plan change.
- **User confirmation (2026-11-24):** The user confirmed that all work is functioning. This includes the protected-note safeguards, background masking, Trash/conflict recovery and encrypted cloud synchronization.


## 17. Build 64 — Final Secure Vault account-session isolation (USER-CONFIRMED CODEASSIST BUILD SUCCESS)

This is the final planned implementation build for the current per-note Secure Vault task.

- Wipes the in-memory Vault master key when the authenticated account changes or signs out. The previous account's key cannot remain resident for a later account session.
- On account-ID changes, clears any pending per-note Lock/Unlock action and resets open-note/editor state, including plaintext title/content. This prevents a pending action or editor draft from an earlier account being applied to a different account with a colliding local note ID.
- Reuses the existing `VaultSessionManager.lock()` implementation; no new cryptographic primitive, dependency, storage format or cloud schema is introduced.
- Existing app-background key clearing remains unchanged.
- File changed: `app/src/main/kotlin/com.teddy.bpositive/MainActivity.kt`.
- No Supabase migration, production database mutation, destructive operation or paid-plan change.
- **User confirmation (2026-11-24):** The user explicitly confirmed that all work is functioning, including the final Secure Vault/account-session behavior. Runtime verification is considered user-confirmed.
- **Final status (2026-11-24):** Builds 60–64 are CodeAssist-build-confirmed and the user has confirmed that all work functions correctly. The planned per-note Secure Vault implementation and verification task is complete.


## 18. Teddy Messaging — Phase 1: Private Text Chat (PLANNING BASELINE; NOT IMPLEMENTED)

### 18.1 User-approved product scope

The user has approved planning for a new first-class Messaging capability in Teddy-WebApp. Initial release scope:
- One-to-one private text conversations only; group chat is not part of Phase 1.
- Discover registered users through username search.
- Any registered user may start a conversation with another registered user; no message-request/approval gate.
- Message states: Sent, Delivered and Read.
- Online status, Last Seen and live Typing Indicator.
- Delete for Me and Delete for Everyone.
- Push notifications when the recipient app is backgrounded or closed.
- Offline messages remain Pending locally and are sent automatically after connectivity returns.
- Message history is retained indefinitely unless a user deletes it.
- Initial transport/storage security is Supabase Auth + strict Row Level Security (RLS), not end-to-end encryption (E2EE). E2EE is a separately planned future capability.
- Visual direction: original, premium Teddy-WebApp messaging UI informed by WhatsApp/Telegram usability, without copying either product.

### 18.2 Mandatory architecture direction — future-ready foundation

**User's explicit requirement (2026-11-24): design the foundational architecture with future expansion in mind, so later features do not require rebuilding or damaging the core architecture.** Treat this as a standing acceptance criterion for every Messaging Build and future design decision.

Apply these rules:
1. Establish stable domain boundaries and clear separation between UI, domain/use-case logic, repositories/data sources, local persistence, network/realtime transport and notification delivery.
2. Model conversations and participants independently of the current one-to-one UI. Phase 1 exposes only direct conversations, but the data model must not make group conversations, multiple participants, roles or future conversation types structurally impossible.
3. Use stable UUID identities, explicit constraints, foreign keys, idempotency keys and deterministic message ordering. Never rely on client timestamps or UI-only validation for integrity.
4. Prefer additive, forward-compatible database migrations. Do not rename/drop/reinterpret existing production columns or tables to accommodate Messaging. Do not rewrite Notes, Secure Vault or notification data.
5. Version externally persisted payloads and local queue records where format evolution is possible. Define compatibility and migration behavior before changing a persisted format.
6. Keep ephemeral realtime signals (typing/presence) separate from durable message history. Presence/typing transport must be replaceable without changing the message domain model.
7. Keep delivery receipts, read state, per-user deletion and global deletion semantics explicit and independently extensible. Avoid encoding multiple meanings in one status field.
8. Keep push delivery server-side through Edge Functions/FCM; never put service credentials in the Android client. Reuse the existing device-token infrastructure only after checking its actual contracts.
9. Keep local outbox/retry behavior durable, account-scoped and idempotent. Account switching/sign-out must not leak queued plaintext or send one user's pending messages under another account.
10. Apply strict RLS and database constraints as the security boundary. Client-side checks are UX only. Verify every policy against the intended participant-level access model.
11. Plan indexes, cursor pagination and retention semantics from the first schema version. History has no automatic TTL under the approved product scope.
12. Design for future media attachments, voice/video calls, group conversations, message reactions/replies/forwarding, multi-device sessions and E2EE as possible later capabilities, but do not prematurely implement them in Phase 1. Use extensible metadata/attachment boundaries only where justified; avoid speculative columns or complex abstractions without a concrete use.
13. Every Build must preserve existing Notes, Secure Vault, authentication, profile, notification and update workflows. Include regression checks appropriate to touched shared components.
14. Before each implementation Build, inspect the live source and schema. The plan is a design baseline, not permission to assume the existing repository matches it.

### 18.3 Verified current Supabase baseline (2026-11-24; read-only inspection)

Project: `axklmzuepqcbxsbxvtdn`, region `ap-northeast-1`, status `ACTIVE_HEALTHY`, PostgreSQL `17.11.0.019`.

Current public tables observed:
- `notes`
- `note_conflicts`
- `profiles`
- `device_tokens`
- `admin_users`
- `notification_history`
- `user_notifications`
- `user_topic_subscriptions`
- `notification_delivery_attempts`
- `vault_envelopes`

RLS was reported enabled for each table in the live table listing. Existing `profiles` fields include `id`, `full_name`, `username`, `bio`, `avatar_url`, `created_at`, `updated_at`; the live listing showed five profile rows and a case-insensitive unique username index is recorded in the existing project context. Username search must use only approved public profile fields and must not expose email, auth metadata or private account data.

Latest migration observed at this inspection: `20261124044324_build44_secure_vault_envelopes`. No Messaging table, migration or feature was observed in this public-table inventory. This was a read-only inspection; no Supabase schema, data, policy, function, billing or plan changes were made.

### 18.4 Proposed domain and data model (design proposal; not yet migrated)

The following is the starting design to validate against the live schema and Supabase documentation before Build 01. It is not yet a final SQL contract.

- `conversations`: conversation identity, type and lifecycle timestamps. Direct conversations need a database-enforced canonical participant-pair identity so two clients cannot create duplicate one-to-one threads. The design should leave a safe path for future group conversations.
- `conversation_members`: participant membership, membership role/state and per-user read/delivery cursor metadata. Unique membership constraint on conversation + user.
- `messages`: durable message identity, conversation, sender, text body, server timestamps, client-generated idempotency key, edit/delete metadata and future-compatible message kind/version fields. Add deterministic cursor-pagination indexes.
- `message_receipts`: per-recipient delivered/read timestamps, uniquely keyed by message + recipient. Do not confuse FCM acceptance with message delivery.
- `message_deletions`: per-user Delete for Me tombstones, independent of global Delete for Everyone.
- `user_push_tokens`: **do not create by default**; inspect and reuse the existing `device_tokens` installation-scoped registry if it meets messaging notification requirements. Extend it only through a safe additive migration if necessary.

Design details that must be resolved before migration:
- A robust canonical direct-pair uniqueness strategy and transaction-safe conversation creation.
- Whether membership cursors are sufficient for efficient Delivered/Read progression or individual receipt rows are required for every recipient/message; the selected semantics must remain exact.
- Sender-only authorization and recipient visibility for Delete for Everyone, with a durable tombstone/placeholder so message ordering and synchronization remain stable.
- Safe profile search query/index and minimum public fields.
- Exact RLS policies for conversation membership, message reads/inserts/updates, receipts and deletion records; no broad authenticated-only policies.
- Realtime publication/channel authorization and lifecycle cleanup.
- Local database/outbox structure and client-message deduplication.
- Push event design, Edge Function authorization and FCM payload privacy.
- Migration rollback/recovery strategy that does not require destructive production changes.

### 18.5 Realtime and message semantics

- Sent: server confirms the message row was committed.
- Delivered: recipient device receives and durably acknowledges the message; merely publishing a Realtime event or receiving FCM acceptance is not sufficient.
- Read: recipient opens the conversation and advances the read state for eligible messages.
- Typing: ephemeral Realtime Broadcast with throttling/debounce and expiry; do not persist every keystroke.
- Online/Last Seen: Realtime Presence plus app lifecycle/connectivity handling; persist only the minimum Last Seen data required by product behavior.
- Offline send: persist an account-scoped local outbox item with a stable client-generated idempotency key; retry on reconnect and after process restart; reconcile server acknowledgement without duplicate messages.
- Delete for Me: create a per-user tombstone; other participants retain their message.
- Delete for Everyone: authorize the sender's action, preserve a synchronized deleted-message placeholder/tombstone, and do not physically remove data in a way that breaks other participants' history.
- Push: use existing server-side FCM infrastructure where compatible; suppress self-notifications and avoid leaking message body in notification payloads unless the product later explicitly chooses that behavior.

### 18.6 Messaging implementation roadmap (15 Builds)

**Phase A — Foundation**
- Build 01: finalize and document the future-ready Messaging database contract, constraints, indexes, RLS and Realtime strategy; prepare migration for review before applying it.
- Build 02: Messaging navigation, conversation-list and chat-screen UI foundation.
- Build 03: username-based user search, safe public profile preview and start-chat entry point (source + Supabase RPC deployed; CodeAssist Build confirmation pending).

**Phase B — Core private text chat**
- Build 04: transaction-safe one-to-one conversation creation and membership.
- Build 05: text composer, message bubble UI, timestamps, keyboard and scroll behavior.
- Build 06: durable message sending/receiving, Realtime updates, optimistic UI, deduplication and network error handling.

**Phase C — Delivery and presence**
- Build 07: Sent/Delivered/Read receipts.
- Build 08: Online status and Last Seen.
- Build 09: Typing Indicator.

**Phase D — History and controls**
- Build 10: conversation list ordering, previews and unread counts.
- Build 11: indefinite message history with cursor pagination and date grouping.
- Build 12: Delete for Me and Delete for Everyone.

**Phase E — Reliability and notifications**
- Build 13: durable offline outbox and automatic retry.
- Build 14: background/closed-app push notifications using FCM and Edge Functions.

**Phase F — Hardening**
- Build 15: RLS/security audit, multi-account isolation, realtime lifecycle, offline/online regression, large-history performance and final documentation.

Build grouping may be adjusted to reduce repeated CodeAssist build cycles, but each logical change-set must be reviewed and user-confirmed before being marked complete. Do not report a CodeAssist Build successful until the user confirms it.

### 18.7 Build 01 — Messaging database foundation (APPLIED; DATABASE SMOKE TEST PASSED; CLIENT/REALTIME VERIFICATION PENDING)

- User approved the exact Build 01 migration after security review. The membership helper derives caller identity exclusively from `auth.uid()`; it accepts no arbitrary user UUID.
- Applied migration: `20261124110532_build01_messaging_foundation`. Supabase migration history now has 20 entries; the prior 19 entries remain unchanged. No history reset, repair or fabrication occurred.
- All five additive tables exist: `conversations`, `conversation_members`, `messages`, `message_receipts`, `message_deletions`. RLS is enabled on all five; eight public Messaging policies and two Realtime channel policies are present.
- All five tables are in `supabase_realtime`; existing `notes` and `profiles` publication entries remain.
- Helper signature verified safe; no old arbitrary-user signature. Authenticated grants match intended table operations; no `anon` grants on the five Messaging tables.
- A rollback-only SQL smoke test using two existing authenticated user identities passed: direct conversation creation, message send, recipient read, receipt row, Delete for Me isolation, sender visibility and sender-only Delete for Everyone. Transaction rolled back; no test data remains.
- Supabase Health advisor: no findings. Security advisor: three expected warnings for intentionally authenticated SECURITY DEFINER RPC endpoints and one unrelated leaked-password-protection setting. Performance advisor: seven unindexed-FK INFO findings plus unused-index INFO findings; review before optimization.
- Realtime project-wide `Allow public access` setting could not be inspected with available tools. Private Broadcast/Presence enforcement is not verified. Do not change this global setting without assessing Notes/Profile channels and explicit approval; Messaging clients must use `private: true`.
- Full separate-session Android client tests, Realtime channel authorization tests, and Notes/Profile/notification/Vault regression tests remain pending. Build 01 is database-applied, but the overall Messaging foundation is not marked fully complete until these gates pass.
- No Android source code changed; no CodeAssist Build has been run or claimed.
## 18.9 Messaging Build 02 — Navigation and UI foundation (USER-CONFIRMED BUILD SUCCESSFUL)

- Added a dedicated **Chats** destination to the existing bottom navigation. The destination is named `Messages` internally to keep routing explicit.
- Added `app/src/main/kotlin/com.teddy.bpositive/ui/screens/MessagingScreens.kt` with:
  - Messaging conversation-list landing UI and empty state.
  - Search-field visual placeholder (not connected to search yet).
  - Reusable one-to-one chat-screen UI shell with participant header, message area and composer callback; it is not connected to a backend or a conversation route yet.
- Connected the Messages destination in `MainActivity.kt`. The empty-state Find people action currently explains that username search arrives in Build 03; it does not perform a search.
- Updated `AppBottomNavigationBar.kt` to show Chats alongside the existing destinations. Admin remains conditional on verified admin access.
- Source commits, in order:
  - `6fe7102a5517ebd164b7fde27ad5fc528be2a795` — add Messaging UI foundation.
  - `07e0d7346ee42f571a4522865db233367bd71648` — connect Messages route.
  - `d80f0fd51e46d8fe5718ddad6635b80d8229e7df` — add Chats navigation item.
  - `6a92639453ffc126bb27bb4ca5961df8c574c22f` — adjust chat screen content sizing.
- No Supabase schema, data, policies, Realtime settings, Edge Functions, billing or plan changes were made.
- **Build status:** **User confirmed CodeAssist Build completed successfully on 2026-11-24.**
- **Verification approach:** The remaining Notes/Profile/notification/Vault regression checks are deferred to the consolidated integration/hardening pass rather than being used to block forward progress on this UI-only Build. The earlier two-account Notes/Profile private-channel isolation test remains user-confirmed as passed. Keep global Realtime **Allow public access to channels** Enabled until the relevant private-channel migration and regression coverage is complete.

## 18.8 Realtime Compatibility Build — Notes/Profile private channel migration (BUILD AND BASIC DEVICE REALTIME TEST CONFIRMED; CROSS-ACCOUNT/REGRESSION TESTS PENDING)

- User confirmed the Supabase Dashboard setting **Realtime → Allow public access to channels** is currently Enabled. It has deliberately not been toggled because the existing Android Notes/Profile Realtime client previously joined one shared public topic.
- Live GitHub main before this change was 40575b4a69fb55cd79f349de1b6c495858240a9c. Supabase project was ACTIVE_HEALTHY; Build 01's five Messaging tables and migration remained present.
- Added additive migration supabase/migrations/20261124130000_build_realtime_private_notes_channel.sql. Applied successfully to Supabase as migration 20261124112553: build_realtime_private_notes_channel.
- The migration adds one SELECT-only policy, realtime.messages.notes_private_user_channel_receive, allowing authenticated channel authorization only when realtime.topic() = 'notes:user:' || auth.uid() and the extension is Broadcast/Presence. It adds no INSERT permission. Existing public.notes and public.profiles table RLS policies are unchanged; Postgres Changes row delivery continues to be governed by those table policies.
- Updated app/src/main/kotlin/com.teddy.bpositive/data/SupabaseRealtimeSubscription.kt: channel config now sets private = true; topic changed from realtime:public:notes to realtime:notes:user:<current-user-id>. Notes and Profiles remain subscribed together in the same user-scoped private channel.
- Source commit: 599785722b470b39c84e4c4800873b93bb798737.
- Migration-file commit: 8daaabc9516aed30538b92a236a975a28a7c6377.
- Architecture documentation commit: 615816ee4e896ff59675b81986ac0bbf6f665451.
- Live policy verification confirms the new policy exists alongside the two existing Messaging policies. Migration history shows version 20261124112553. No existing Notes/Profile policies, publication entries, application data, or global Realtime settings were changed.
- **User confirmation (2026-11-24):** CodeAssist Build completed successfully. This confirms the Android source compiles/builds in the user's environment; it does not yet prove live Realtime authorization or event delivery.
- **User confirmation (2026-11-24):** After the successful CodeAssist Build, the user tested the app and confirmed the Notes/Profile Realtime behavior works on-device. Treat this as a basic functional device test, not proof of cross-account isolation or every regression path.
- **User confirmation (2026-11-24):** The user completed the two-account isolation test and confirmed the expected result: Account B could not enter Account A's private channel, while Account B's own Notes and Profile continued to work normally. Record this as a user-confirmed cross-account isolation pass for the Notes/Profile private Realtime channel.
- **Pending regression checks:** Notes CRUD and offline sync/conflict recovery; Profile refresh/edit; notifications; Secure Vault regression. Keep global Allow public access Enabled until these regression checks pass and the remaining private Realtime paths have been assessed.
- **Do not disable global Allow public access yet.** The cross-account isolation test passed, but the remaining regression checks are still pending. Do not mark Messaging Build 01 fully complete before those checks.


## 18.10 Messaging Build 03 — Username Search & User Discovery (USER-CONFIRMED BUILD SUCCESSFUL)

- Live pre-change GitHub main HEAD: `c040e4bf3ac986beeb9fcc8fa53606b90fed239b`; Supabase project status: ACTIVE_HEALTHY.
- Inspected live public.profiles schema: id, full_name, username, bio, avatar_url, created_at, updated_at. Existing owner-only SELECT RLS policy and case-insensitive unique username index were preserved.
- Added authenticated RPC public.search_public_profiles(search_query, result_limit):
  - Requires auth.uid(); unauthenticated calls are rejected.
  - Requires at least two query characters; normalizes case and caps query length at 30.
  - Uses literal substring matching via strpos, not user-controlled SQL wildcard patterns.
  - Excludes the current user, returns at most 20 results, exact username matches first.
  - Returns only profile preview fields: id, full_name, username, bio, avatar_url; no email or auth metadata.
  - SECURITY DEFINER uses an empty search_path. EXECUTE revoked from PUBLIC, anon and authenticated before granting only to authenticated.
- Applied migration 20261124125311_build03_username_search. Verified function definition and ACL: authenticated execute=true; anon/public execute=false. Existing profile RLS policies were not changed.
- Added Android data/UserSearchApi.kt using the authenticated session and RPC endpoint, with one token-refresh retry.
- Added MessagingUserSearchScreen: username input, result cards, profile preview dialog and Start Chat entry point. Connected it to Messages. Start Chat identifies the selected user and points to Build 04; conversation creation is not yet wired.
- Source commits:
  - e102af55eb40f137a1544485de3bbac2b2655a4d — authenticated username search API.
  - 241e8e8ecb39bb6ce24085ce7b2230e1b3a7d3b9 — search and profile preview UI.
  - 387cb10b7980af5ee8b13e070842ee5b9127790f — connect search to Messaging navigation.
  - 4ea238d7f0112d07bb1e8a181acaf1554a7e3c37 — add applied migration file.
  - ab5b709b58caf6901651608bd0534e8e9cfee109 — Messaging database architecture documentation.
  - 5115783279e8c2eb852a7125e268465c8f8765e0 — changelog update.
- Supabase Health advisor returned no findings. Security advisor reports this authenticated SECURITY DEFINER RPC in the same expected warning category as existing Messaging RPCs, plus the pre-existing leaked-password-protection warning. Performance advisor still reports seven Messaging foreign-key index INFO findings and unused-index INFO findings.
- No existing profile rows, username values, owner policies, Messaging rows, Realtime settings, billing or plan settings were changed.
- **Build status:** User confirmed CodeAssist Build completed successfully on 2026-11-24. Username-search on-device functional verification is not separately recorded; do not infer it from compilation success.

## 18.11 Messaging Build 04 — One-to-One Private Conversation (USER-CONFIRMED BUILD SUCCESSFUL)

- User confirmed Messaging Build 03's CodeAssist Build completed successfully on 2026-11-24. This is a build confirmation only; it does not independently certify all username-search runtime cases.
- Verified live GitHub main before Build 04: HEAD `23fbc2ad992295f094d542da7f6b78104ff01856`; canonical project context and Messaging source were read before edits.
- Verified Supabase project `axklmzuepqcbxsbxvtdn` is `ACTIVE_HEALTHY`; migrations include Build 01, the private Notes/Profile Realtime migration and Build 03 username search.
- Inspected live `public.create_direct_conversation(p_other_user_id uuid)` definition:
  - Derives caller only from `auth.uid()`; rejects unauthenticated calls, null/self target and non-existent target users.
  - Canonicalizes the user pair and uses the existing partial unique index `conversations_direct_pair_unique`, preventing duplicate direct conversations.
  - Inserts/reactivates both memberships in the same database transaction and returns the existing or newly created conversation UUID.
  - Verified EXECUTE: authenticated=true, anon=false, PUBLIC=false.
- No database migration was needed. Build 01 already provides the required RPC, membership table, uniqueness constraint and RLS model. No production rows, schema, policies, Realtime settings, billing or plan settings were changed.
- Added `app/src/main/kotlin/com.teddy.bpositive/data/DirectConversationApi.kt`: authenticated RPC call with access-token refresh retry and response/error handling.
- Updated `MainActivity.kt`: selecting **Start chat** now calls the RPC; on success it opens the existing one-to-one Chat screen with the selected user's name and username. Returning from Chat goes back to Messages. The composer remains a UI shell; actual message sending is Build 05.
- Source commits:
  - `b398a1067b68836a9ee7217a6c34aebb0e3742ed` — add direct conversation creation API.
  - `752ba36d71bfdcd288efb9f6bacf189f14f009ec` — connect username discovery to private conversations.
- **Build status:** User confirmed CodeAssist Build completed successfully on 2026-11-24. Device-level conversation creation/opening remains to be verified separately.

## 18.12 Messaging Build 05 + Build 06 — Text Composer, Sending, History Load and Realtime Receive (ONE COMBINED COMMIT; USER-CONFIRMED BUILD SUCCESSFUL)

- User confirmed Build 04 completed successfully and explicitly requested Build 05 and Build 06 to be delivered together in a single Git commit.
- Live pre-change GitHub main HEAD: `3bcd5c77ea3228f2f7e9b578351d2b77fb2ea405`; latest Build 04 source and canonical project context were fetched before editing.
- Live Supabase project `axklmzuepqcbxsbxvtdn` remains `ACTIVE_HEALTHY`; current migration history includes Build 01 messaging foundation, private Notes/Profile channel migration and Build 03 username search.
- Reused the existing authenticated `public.send_message(p_conversation_id uuid, p_client_message_id uuid, p_body text)` RPC. Live definition verified: caller identity from `auth.uid()`, active conversation membership required, body length 1–10,000, sender/client UUID idempotency, creates recipient receipt row and advances conversation last-message timestamp. No database schema migration or production data change required.
- Existing `messages` table has RLS-enabled member-only SELECT policy, excluding messages hidden by the requesting user's Delete-for-Me tombstone. The table is already included in `supabase_realtime`.
- Supabase Realtime changelog reviewed. No relevant current breaking change prevents this implementation. Reused Build 01's existing private-channel authorization policies: the client joins `realtime:messaging:conversation:<conversation-uuid>` with `private=true`; the database authorization policy verifies active conversation membership. Message row visibility also relies on the existing messages-table RLS policy. No global Realtime setting or database policy was changed.
- Added `data/MessagingRepository.kt`:
  - Authenticated REST read of the latest 100 messages in ascending order, protected by existing table RLS.
  - Authenticated `send_message` RPC call with a fresh client UUID for idempotency.
  - Access-token refresh retry and network/API error reporting.
- Added `data/MessagingRealtimeSubscription.kt`:
  - Conversation-filtered Postgres Changes INSERT listener on `public.messages`.
  - Heartbeat, reconnect backoff, session refresh handling and stop-on-screen-exit lifecycle.
  - Realtime events trigger an RLS-protected REST refresh rather than trusting event payload as authoritative message content.
- Updated `MessagingScreens.kt`: message bubbles aligned by sender, timestamps, loading/empty states, manual refresh, text input up to 10,000 characters and sending progress.
- Updated `MainActivity.kt`: loads message history when a conversation opens, starts/stops the scoped Realtime subscription, sends through the RPC and refreshes history after success. Session/conversation guards discard stale callbacks.
- Offline durable outbox/retry is deliberately deferred to Build 13. Delivered/Read receipts, typing, presence and push notifications remain later builds.
- **Build status (2026-11-24): USER-CONFIRMED CODEASSIST BUILD SUCCESSFUL.** The user explicitly confirmed that the combined Build 05 + Build 06 completed successfully in CodeAssist. This confirms compilation/build in the user's environment only; it does not by itself prove two-account message send/receive, Realtime authorization/event delivery, or delivery receipts. Two-account runtime send/receive verification remains pending.


## 18.13 Messaging Amendments Build — Start Chat UI-to-Backend Wiring (CODEASSIST BUILD PENDING)

User reported that after searching a username and tapping Start chat, the opened screen showed only the empty-state text and did not expose a usable composer. Live source inspection confirmed the defect: MainActivity still passed a placeholder onSendMessage callback that only displayed “Message sending will be enabled in Build 05.” The chat screen also rendered a static conversation placeholder. In addition, the documented MessagingRepository.kt file was not present in the live repository despite being described in the prior Build 05/06 notes.

Amendments delivered directly to main:
- Commit `8a47bce3ed1f9ed88a1062d8013ceb3f66853842`: added the missing `data/MessagingRepository.kt` with authenticated RLS-protected message history loading and `send_message` RPC integration, client UUID idempotency, access-token refresh retry and error reporting.
- Commit `9ebbf55ba9a84b4c656c3b86635dd2c4ae2df1c1`: replaced the static chat placeholder with a working conversation UI, message bubbles, timestamps, text composer, send/loading state, initial history load and conversation-scoped Realtime subscription lifecycle.
- Commit `b413a6fd102ed11dbac5b41c64f56e6f9356ec0d`: removed the placeholder callback from MainActivity and wired Start Chat to the actual active session and conversation ID.

Verification after source changes:
- Latest main HEAD: `b413a6fd102ed11dbac5b41c64f56e6f9356ec0d`.
- Live source check confirms the old Build 05 placeholder callback is absent.
- Live source check confirms MessagingScreens calls MessagingRepository.loadMessages and sendMessage.
- Live source check confirms MessagingRepository.kt now exists on main.
- Supabase project remains `ACTIVE_HEALTHY`; no SQL, migration, RLS, Realtime policy, public-channel setting, billing or production data changes were made.
- CodeAssist compilation and two-account runtime message send/receive are pending user confirmation. Do not mark this Amendments Build successful until the user confirms the CodeAssist build. After build, request a brief two-account test: send from account A to B and reply from B to A.


### Amendments follow-up — Scaffold inset correction (2026-11-24)

User-provided screenshot after the first Amendments Build showed the empty-state message but the conversation header and composer were obscured. Root cause: `MessagingChatScreen` did not consume the Scaffold `PaddingValues`, so its top conversation header and bottom composer were laid out behind the persistent workspace top bar and bottom navigation.

Correction committed:
- `347d58dcbc77baf2da840de054a7b6258fe0097c`: added `contentPadding` to `MessagingChatScreen` and applied it to the root layout.
- `33388a30953b189d3c6987058448a0f32af414c4`: passed the Scaffold `padding` from MainActivity into the chat screen.

This is a UI layout correction only. Supabase was not changed. CodeAssist Build and visual confirmation that the conversation header, message input and send button are now visible remain pending user confirmation.


## 18.14 Messaging UI-First Decision and Ordered Design Roadmap (USER DECISION — 2026-11-25)

The user explicitly decided to complete the Messaging user interface first, following the exact sequence below, before resuming the remaining Messaging backend/build roadmap. This supersedes the previous immediate next-step plan to start Build 07. Do not start Build 07 or other remaining backend work until the user has completed/approved the UI-first sequence.

**UI-first sequence (follow this order; one step at a time):**
1. **Chat List** — create a polished WhatsApp/Telegram-inspired conversation list.
2. **Chat Header** — profile picture, display name, online status, and call/menu actions (actions may remain UI-only until their backend milestones).
3. **Message Bubbles** — polished incoming/outgoing message presentation.
4. **Message Composer** — emoji, attachment, text input, send, and voice-message controls (unimplemented actions remain clearly UI-only until backend support exists).
5. **Message Details** — timestamp and Sent/Delivered/Read indicators (show real states only when backend receipt work is completed; do not fake status).
6. **User Search** — polished username search and user profile preview.
7. **Empty States** — designed empty states for no conversations/no messages/search results.
8. **UI Polish** — animation, spacing, typography, responsive layout and dark mode.

**Product/navigation direction:** Keep the existing Teddy-WebApp workspace bottom navigation intact for now. Improve the Chats destination into the dedicated Messaging experience; do not introduce a separate global app navigation structure unless the user later changes this decision. Use a consistent Teddy-WebApp visual identity while taking interaction/design cues from WhatsApp and Telegram; do not copy either app pixel-for-pixel.

**Current state and safeguards:**
- Existing messaging backend foundations, Supabase schema/RPC/RLS and current send/history/Realtime implementation must be preserved. UI-first means defer remaining backend milestones, not remove or break existing functionality.
- The user has confirmed the Amendments Build and Scaffold inset correction CodeAssist Build completed; latest screenshot now shows message history, participant header and bottom composer/send control visible. This confirms the current screen is usable at a basic level, not that the full UI roadmap is complete.
- Latest live GitHub main HEAD before this documentation update: `2a9423831b903f27451a72524b7f517a20b51ce3`.
- Supabase project `axklmzuepqcbxsbxvtdn` was rechecked and is `ACTIVE_HEALTHY`. This documentation-only update makes no database changes.
- **Next task: UI Step 01 — Chat List.** Before source edits, re-fetch current main HEAD, the exact relevant UI/navigation files, and current Supabase project status. Keep work to this one UI step and one change-set; do not proceed to Step 02 until the user reviews/approves Step 01.
- The user will manually Pull `main` in CodeAssist, build and review on device. Never mark a Build successful without explicit user confirmation.


### UI Step 01 — Chat List Header component created (2026-11-25)

User instructed that only the currently active Kotlin file should be added to the project tree; later segment files must not be created in advance. Therefore, only this file has been added:
- `app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chatlist/ChatListHeader.kt`
- Git commit: `37c935021c19f53b49c4e5b839ae91d2efd106e4`

Implementation scope:
- Static Compose header based on the supplied WhatsApp Chats screenshot.
- Green “WhatsApp” title aligned left and vertical three-dot glyph aligned right.
- White Material surface, 64dp header height, screenshot-inspired horizontal padding and typography.
- Includes a `@Preview` composable wrapped in `TeddyAppTheme(darkMode = false)`.
- UI-only: no navigation callbacks, menu behavior, state, backend, API, repository or Supabase integration.
- This is the first component implementation, not yet user-reviewed or build-confirmed. Do not mark Step 01 complete until the user inspects the CodeAssist Preview and approves it.
- No other Chat List segment files have been created. Continue one file at a time; only create the next file after the current segment is reviewed and accepted.
- Supabase was checked before the source change and was `ACTIVE_HEALTHY`; no database changes were made.

Next action: user opens/pulls `main` in CodeAssist and inspects the `ChatListHeaderPreview`. Wait for feedback before modifying this component or creating `ChatListSearchBar.kt`.


### ChatListHeader — top-position and proportion refinement (2026-11-25)

User requested that the header render at its actual top-of-screen position rather than centered in the Preview canvas, and that every visual element be measured/considered before implementation.

Updated only `ChatListHeader.kt`:
- Header height set to 48dp; it occupies the top of the app content area immediately below the system status bar.
- Horizontal content insets set to 12dp on both sides.
- Title typography refined to 18sp bold with slightly tightened letter spacing and one-line constraint.
- Three-dot menu glyph refined to 24sp, vertically centered with the title.
- Header surface explicitly white with zero elevation.
- Preview now uses a 360dp × 800dp screen canvas and a 24dp top inset to represent the Android status-bar area; header is top-aligned rather than vertically centered.
- No other Kotlin files were added or modified. Still UI-only; no backend, state, navigation or actions.
- Source commit: `b822ae36cd7d5ab8c5a65c3e1f6e42b5fb9bf7ca`.
- User has not yet reviewed this revised Preview; do not mark ChatListHeader accepted until screenshot/approval.

The original reference screenshot has a 720×1600 raster size; dp/sp values above are an initial calibrated implementation based on the visible proportions and should be checked against CodeAssist Preview by the user. No Supabase changes.


### ChatListHeader — subtle menu icon refinement (2026-11-25)

User approved the proposed small visual refinements and specifically requested Canvas drawing instead of adding a Material Icons dependency, because that dependency causes Build problems in their CodeAssist environment.

Updated only `ChatListHeader.kt`:
- Replaced the bold text glyph `⋮` with three individually drawn circles using Compose `Canvas`; no Material Icons dependency was added.
- Each dot uses a 1.5dp radius, centered horizontally in a 24dp drawing area, with vertical centers at 5dp, 12dp and 19dp.
- Increased the trailing header inset from 12dp to 16dp as planned.
- Preserved the 48dp header height, 12dp leading inset, title color, 18sp bold title typography, top-aligned Preview and 24dp status-bar simulation. No changes to the main title treatment or overall component structure.
- Source commit: `34e919a47493177f4798b6b927db3968235c0afc`.
- No other Kotlin files were changed or created. No backend or Supabase changes.
- Await the user's CodeAssist Preview review and build confirmation before considering this refinement accepted or creating the next UI segment.


### ChatListHeader — three-dot icon geometry correction (2026-11-25)

User reviewed the previous Preview and identified that the dots should be slightly larger, not smaller. User specified increasing radius by 0.2dp from 1.5dp to 1.7dp. The previous implementation also had excessive vertical spacing and placed the icon too far inward because the 24dp-wide Canvas plus 16dp trailing padding were not accounted for as a combined geometry.

Updated only `ChatListHeader.kt`:
- Dot radius: 1.7dp (diameter 3.4dp), following the user's explicit correction.
- Canvas size: 12dp wide × 24dp high, replacing 24dp × 24dp.
- Dot center X: Canvas horizontal center.
- Dot center Y positions: 8dp, 12dp, 16dp (4dp center-to-center spacing).
- Header trailing padding: 12dp, placing the dots closer to the right edge while accounting for the Canvas width and circle radius.
- Header height (48dp), leading padding (12dp), title typography/color, white surface and top-positioned Preview preserved.
- Used `androidx.compose.ui.geometry.Offset` import; no Material Icons dependency.
- Source commit: `2028a7ab3cabeac27659ee8db29fbce55a37a84d`.
- Supabase checked before change: project `ACTIVE_HEALTHY`; no database changes.
- This is a geometry refinement based on the user's screenshot observations; wait for the next CodeAssist Preview screenshot and user approval. Do not create another UI segment yet.


### ChatListHeader — menu dot visible gap set to 1dp (2026-11-25)

User explicitly requested a 1dp visible gap between adjacent menu dots (not 0.6dp).
- Dot radius remains 1.7dp; diameter remains 3.4dp.
- Required center-to-center spacing is therefore 4.4dp (3.4dp diameter + 1dp visible gap).
- Vertically centered positions in the 24dp Canvas are 7.6dp, 12dp and 16.4dp.
- No other geometry or Header styling changed.
- Source commit: `660710033bc0c26c9ca3c13f64d4b20d812e229f`.
- Supabase project was checked and remains ACTIVE_HEALTHY; no database changes.
- Await the user's CodeAssist Preview review.


### ChatListHeader — menu dot visible gap increased to 1.4dp (2026-11-25)

User reviewed the 1dp gap in Preview and requested a further 0.4dp increase.
- Dot radius remains 1.7dp (diameter 3.4dp).
- Visible gap is now 1.4dp.
- Center-to-center spacing is 4.8dp.
- Vertical dot centers in the 24dp Canvas: 7.2dp, 12dp and 16.8dp.
- Only the three vertical center positions changed; all other Header geometry and styling remain unchanged.
- Source commit: `d586758b82035f299cd17a5bd16785f092eb64fa`.
- Supabase status checked before update: ACTIVE_HEALTHY; no database changes.
- Await user Preview review before further adjustments or creating the next segment.


### ChatListHeader — temporary in-app inspection route (2026-11-25)

The user clarified that the existing CodeAssist Live Preview workflow must remain unchanged. Because the Header component is nearly finished, the user requested a one-time real-app inspection before approving the component. This temporary route does not replace or disable the normal `@Preview` composable.

Implemented directly on `main`:
- `2fefd771ed977af157bd17bda1276e00389de68e` — added `ChatListHeaderAppPreview` to the existing `ChatListHeader.kt`. It displays the exact `ChatListHeader()` component at the top of a white app-content surface, followed by a small temporary explanation and a **Continue to Messages** action.
- `ea457cd36f8956f22fde6ac3bfab333d992265df` — updated `MainActivity.kt` so selecting the existing **Messages** bottom-navigation destination opens this temporary Header inspection view first. The workspace top bar is hidden only while this preview is displayed, allowing the Header to be inspected at the top of the content area. Tapping **Continue to Messages** opens the existing `MessagingHomeScreen` without changing its implementation. The existing bottom navigation remains present.
- The original `ChatListHeaderPreview` CodeAssist Live Preview remains intact and usable as before.
- No Supabase schema, data, RLS, Realtime, billing or project settings were changed. Live Supabase status rechecked after source changes: `ACTIVE_HEALTHY`.
- Latest main HEAD after the two source commits: `ea457cd36f8956f22fde6ac3bfab333d992265df`.
- **Build status: pending user-side CodeAssist build.** The assistant cannot run the user's Android CodeAssist build/device installation from GitHub. Do not mark this build successful until the user confirms.

User steps:
1. Pull the latest `main` in CodeAssist.
2. Build and install the app.
3. Open the existing **Messages** bottom-navigation tab. The temporary Header preview should appear first.
4. Inspect the Header in the real app. Tap **Continue to Messages** to return to the existing Messages home screen.
5. The normal CodeAssist Live Preview remains available in `ChatListHeader.kt`.

After the user confirms the app inspection and approves the Header, remove this temporary in-app preview route in a later focused change before proceeding to the next Chat List component. Do not treat the Header as approved until the user explicitly says so.


### ChatListHeader — dot gap and rendering refinement (2026-11-25)

User requested another 0.1dp increase in visible dot spacing and reported that the Canvas-rendered icon still appeared unclear in Preview.
- Dot diameter remains 3.8dp (equivalent to the previous 1.9dp radius).
- Visible gap increased from 1.7dp to 1.8dp; center-to-center spacing is 5.6dp.
- Replaced Canvas drawCircle rendering with three Compose circular Box shapes in a vertically centered Column. This avoids the previous custom Canvas coordinate calculations and uses standard Compose shape rendering; visual sharpness still requires the user's Preview/device confirmation.
- Only ChatListHeader.kt changed for the UI implementation. @Preview and the temporary in-app inspection composable remain present.
- Implementation commits: dcace4b76d3ab450156555f6eba345e0f1d6753e and import cleanup 8876f276bd3285c233b9bcc1ab67bbd565a14781.
- Supabase was checked before the source change and remains ACTIVE_HEALTHY; no database changes.
- Build is not requested. User should Pull main and inspect CodeAssist Live Preview. Do not mark the icon accepted until the user confirms its appearance.


### ChatListHeader — menu dot gap increased to 1.9dp (2026-11-25)

User requested another 0.1dp increase and asked for a new app Build to inspect the Header in-app.
- Dot diameter remains 3.8dp.
- Visible gap is now 1.9dp (Compose `Arrangement.spacedBy(1.9.dp)`); center-to-center spacing is 5.7dp.
- Existing temporary `ChatListHeaderAppPreview` route remains in place; the normal CodeAssist `@Preview` is unchanged.
- Source commit: d4a7c08ad59dd72a936c48a8deb64ce3d37fac8c.
- UI-only change; no Supabase database changes. Supabase project was checked before the update and reported `ACTIVE_HEALTHY`.
- Build request acknowledged. Build execution is not available through the connected GitHub/Supabase tools; do not mark Build successful. The user must pull `main`, build/install in CodeAssist, and confirm the result.


### UI Step 01 — ChatListHeader accepted; ChatListSearchBar scaffold created (2026-11-25)

The user reviewed the actual app Chat List screenshot and explicitly decided the `ChatListHeader.kt` work is finished. The screenshot confirms the header is displayed at the top of the Chat List, with the WhatsApp title and three-dot menu, followed by the search field.

Created only the next empty Kotlin file in the same package directory:
- `app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chatlist/ChatListSearchBar.kt`
- Commit: `49ec793d352f31f883bf68eef1deefd7df85349f`
- The file is intentionally empty. No package declaration, imports, composables, functions, UI code, or dependencies have been added; the user wants to discuss the screenshot and design before implementation.
- Current ChatListSearchBar design discussion has not yet been finalized. Reference screenshot: 720×1600; visible search bar is a light warm-gray rounded pill directly below the header, with a leading search icon and placeholder text “Ask Meta AI or Search”. Exact dp dimensions, spacing, typography, colors and behavior are to be agreed before coding.
- No other new Chat List segment files were created. Continue one file at a time.
- Supabase was checked before this UI-only operation and reported `ACTIVE_HEALTHY`; no database changes were made.
- The temporary in-app Header inspection route remains pending removal as a separate cleanup step before the next implementation work, as recorded above.


### UI Step 01 — ChatListSearchBar first implementation (2026-11-25)

User authorized implementation after asking for careful measurement of position, padding, margins, color, height and subtle visual details from the supplied 720×1600 Chat List screenshot.

Implemented only `app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chatlist/ChatListSearchBar.kt`:
- Outer horizontal inset: 9dp on each side.
- Search pill height: 34dp; fully rounded `RoundedCornerShape(percent = 50)`.
- Background: `#F5F4F2` (soft warm gray, visually sampled/estimated from screenshot).
- Content starts 12dp inside the pill; trailing content inset 14dp.
- Custom Canvas search glyph, 18dp drawing area, 1.8dp stroke, muted gray `#62686D`; avoids Material Icons dependency.
- Placeholder: `Ask Meta AI or Search`, 16sp normal weight, zero letter spacing, same muted gray.
- No text input, click behavior, search logic, state, navigation, repository, API or backend integration yet; static visual component only.
- Added a top-positioned `@Preview` that composes the existing `ChatListHeader()` above `ChatListSearchBar()` on a 360×800dp white canvas with 24dp status-bar inset, matching the screenshot's layout context.
- Source commit: `72ab418fd867d922c9a8533da5a4202c76fc3bc0`.
- This is a first calibrated implementation; exact visual approval remains pending user Preview/device review. Adjust only from user feedback/screenshot.
- Supabase was checked before implementation and reported `ACTIVE_HEALTHY`; no database, migration, RLS, Realtime, billing or backend changes were made.
- No Build has been run or claimed successful. User should Pull `main` and inspect CodeAssist `ChatListSearchBarPreview` before further UI changes.


### ChatListSearchBar visual review and import cleanup (2026-11-25)

User supplied a CodeAssist Live Preview screenshot after the initial implementation. Visual review found no material layout mismatch: pill width/insets, height, warm-gray fill, rounded ends, search glyph and placeholder alignment are broadly consistent with the reference WhatsApp screenshot. The preview is currently 360×800dp at 69% zoom; this zoom is not a device-scale measurement.
- Removed one unused `androidx.compose.material3.Surface` import.
- No visual dimensions, colors, layout, icon geometry, text or behavior changed.
- Cleanup commit: 0ac4031f8c298377f821bc5186754e9cf358e46f.
- User has not yet approved the final Search Bar design; continue to wait for feedback before changing measurements or adding behavior.
- Supabase remains `ACTIVE_HEALTHY`; no backend/database changes.
- No Build was run or claimed successful.


### UI Step 03 — FeaturedChatItem scaffold created (2026-11-25)

The user approved `ChatListSearchBar.kt` and instructed that the next file be created in the project tree only; implementation must wait until the main WhatsApp Chat List screenshot is carefully observed together with the user.

Created only this empty file in `main`:
- `app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chatlist/FeaturedChatItem.kt`
- Creation commit: `f9d4b7c61c0cb194bd1d6ff8380d7f449c31bc57`
- File content is intentionally empty: no package declaration, imports, composables, functions, preview or UI code.
- Based on the user's previously shared UI segmentation plan, this component is the Featured / Draft Conversation Row. The screenshot-based details (avatar/profile image, display name, date, message preview, message status icon, badge/chevron as applicable) are not yet implemented or finalized. Re-observe the actual reference screenshot before writing code; do not infer dimensions or styling from the plan alone.
- Current Chat List directory contains only `ChatListHeader.kt`, `ChatListSearchBar.kt`, and this new `FeaturedChatItem.kt`; create later files only after the active component is approved.
- Supabase project was checked before this UI-only change and reported `ACTIVE_HEALTHY`; no database, migration, RLS, Realtime or billing changes were made.
- No Build was requested or run.


### UI Step 03 — FeaturedChatItem first screenshot-based implementation (2026-11-25)

User authorized writing code after asking to inspect the original WhatsApp Chat List screenshot in detail. Implemented the featured group/draft row visible in the screenshot (the `Tedd Music` row with layered group avatar and right chevron):
- Public composable `FeaturedChatItem(title, sender, draftPreview, modifier)` with screenshot-derived defaults `Tedd Music`, `Ted Music`, and truncated URL-like draft preview.
- Row height 56dp; horizontal inset 9dp; 34×36dp layered avatar region; text block start gap 8dp.
- Title uses 16sp medium dark text; preview uses 14sp secondary gray; `Draft:` is green `#159B58` and semibold.
- Sender is followed by a small custom Canvas chevron; another custom Canvas chevron sits at the far right, avoiding Material Icons dependencies.
- Layered cream rounded-square group avatar is drawn with Canvas group glyph as a placeholder; actual profile images are not wired.
- Added isolated `@Preview` for the single row on a white background.
- This is visual-only: no click handling, real avatar/photo loading, date, message status, badge, conversation model, state, repository, API or backend integration. Those elements are not visible on this specific featured group/draft row in the supplied reference screenshot; do not add them without a further reference/approval.
- Source commit: `ddb361b1ec217750595d2ef329a9867c7493c956`.
- User must inspect CodeAssist Live Preview and provide feedback; visual acceptance is pending. Do not proceed to `ConversationListItem.kt` until this file is approved.
- Supabase status checked before implementation: `ACTIVE_HEALTHY`; no database/schema/RLS/Realtime/billing changes.
- No Build was requested or run.


### Correction — FeaturedChatItem now represents Riya Apu personal conversation row (2026-11-25)

User clarified that the previous `Tedd Music` group/channel-like row was the wrong item. The intended component is the first personal conversation row in the original screenshot: `Riya Apu`.
- Replaced the previous group/draft row entirely; removed `Tedd Music`, `Ted Music`, Draft label, layered group avatar and chevrons.
- New default content: name `Riya Apu`, date `11/21/26`, message preview `Kora to ace`.
- Layout: 34dp circular illustrative avatar placeholder, 8dp gap to text, horizontal row padding 8dp, vertical padding 7dp, min row height 56dp; title 16sp medium, date 11sp, message preview 14sp.
- Avatar uses a sunflower emoji on a pale warm background as a temporary placeholder. The original screenshot contains a real circular profile photo; the actual photo asset has not been provided/extracted, so do not claim this is a faithful photo reproduction. Replace with the exact image only when a usable asset is supplied.
- Preview name updated to `Featured Chat Item - Riya Apu`, fixed 360×120dp white preview.
- Source correction commit: `59efe7831544db156b1f2364d8f033404d92b1bd`.
- User must inspect Live Preview; no Build was run. Do not proceed to the next file until user approves this corrected component.
- Supabase status checked before the change: `ACTIVE_HEALTHY`; no database/backend changes.


### FeaturedChatItem — multi-row WhatsApp-style preview density pass (2026-11-25)

User reviewed the single-row preview and correctly noted that the large blank area below it did not resemble a populated WhatsApp Chat List. User requested several independently invented sample rows in the same Kotlin file so the preview resembles a real list.
- Kept `FeaturedChatItem` as a reusable single-row composable with configurable name, date, message preview, avatar placeholder/background and optional Draft label.
- Reduced row height to 53dp, avatar diameter 34dp, horizontal inset 8dp, avatar-to-text gap 8dp; title 16sp medium, date 11sp, message preview 14sp. No separators were added, matching the clean continuous white-list appearance in the reference screenshot.
- Added private `FeaturedChatListSample()` with eight fictional sample conversations: Riya Apu, Nusrat Jahan, Shakila apu, Teddy Ahsan (You), Mim Akter, Study Group, Soma Bhabi and Tasdit. Includes one Draft example and varied simple avatar placeholders/backgrounds.
- Changed the `@Preview` to show the whole 360×480dp multi-row list, rather than a single 360×120dp row. This should make row density and vertical rhythm easier to judge in CodeAssist Live Preview.
- Sample avatars are illustrative emoji/initial placeholders; no actual personal photos or external image assets are bundled.
- Source commit: `6215ab29e7fd2ef1e0a082585c6b43dd4a13ac7f`.
- This is still visual-only sample content: no click behavior, navigation, real data model, persistence, network, API or backend integration.
- Supabase was checked before this UI-only change and reported `ACTIVE_HEALTHY`; no database/schema/RLS/Realtime/billing changes.
- No Build was requested or run. User should Pull `main`, inspect Live Preview and provide feedback. Do not proceed to `ConversationListItem.kt` until this component is approved.


### Messages tab — integrated WhatsApp-style Chat List preview (2026-11-25)

User approved the multi-row sample list and asked to see it inside the app's actual Messages interface. Integrated the current visual components into the existing Messages destination:
- `MessagingScreens.kt`: replaced the old generic Messages landing card/search placeholder with `ChatListHeader`, `ChatListSearchBar`, and the reusable `FeaturedChatList`; added a green FloatingActionButton wired to the existing `onFindPeople` callback so user-search functionality remains accessible.
- `FeaturedChatItem.kt`: exposed `FeaturedChatList(modifier)` as a reusable scrolling `LazyColumn`; retained the eight fictional sample conversations and the standalone `@Preview`.
- `MainActivity.kt`: removed the temporary Header-only in-app inspection route and its state/import. The Messages tab now opens the integrated list directly. WorkspaceTopBar is hidden on the Messages list (the custom WhatsApp-style Header takes its place), but remains on the chat and user-search screens. Existing bottom navigation remains untouched.
- This is a UI integration using local fictional sample rows only. It does not connect the sample list to Supabase conversations/messages, does not create chat records, and does not change schema, RLS, Realtime, Edge Functions, or billing. Existing Find People flow is preserved through the green FAB.
- Source commits: `0fb62c269b1ec61820fc41229e06c78ac8904b77` (reusable lazy list), `558b70c3a36244483f80b2bfd2e6863ab2baa620` (Messages screen composition), `6871c168f021dfc44b434d46c718e84420bcec85` (MainActivity route).
- Supabase status before change: `ACTIVE_HEALTHY`; no database changes.
- No Build was run or claimed successful. User must pull `main`, build on CodeAssist and confirm success, then inspect the integrated Messages screen. Visual acceptance and build success remain pending.


### Build failure correction — Messages screen malformed Kotlin source (2026-11-25)

User supplied CodeAssist Build screenshots showing 142 Kotlin errors. Root cause confirmed in live `MessagingScreens.kt`: previous automated source replacement corrupted the import/function boundary (`import com.tedd@Composable`), left the tail of the old `MessagingHomeScreen` after the new function, and imported `androidx.compose.foundation.layout.weight` (an internal scope extension). These parser/import errors caused cascading unresolved-reference diagnostics (`Modifier`, `dp`, `ChatListSearchBar`, `FeaturedChatList`, `Alignment`, `FontWeight`, etc.).
- Rewrote the import block cleanly with explicit Compose and chatlist imports.
- Replaced only the `MessagingHomeScreen` declaration and removed the orphaned old function tail; preserved the following `MessagingUserSearchScreen` and subsequent screen implementations.
- Removed the invalid explicit `weight` import; `Modifier.weight` is resolved inside the `Column` scope.
- Correction commit: `d3946c673180767a9ccffefdf024bf4fbaa6e6e2`.
- Verified current source contains clean imports, valid function boundary, explicit `ChatListSearchBar`/`FeaturedChatList` imports, no malformed `com.tedd@Composable`, and no internal `weight` import. MainActivity still has no temporary Header-only route; `FeaturedChatList` remains a public lazy list.
- Supabase status checked before correction: `ACTIVE_HEALTHY`; this is a Kotlin-only correction, no backend/database changes.
- No Build was run by assistant. User must Pull latest `main` and run Build again; success remains unconfirmed.


### Follow-up Build correction — missing TextAlign import (2026-11-25)

After the prior Messages screen syntax/import repair, the user's next CodeAssist Build reported one remaining error: `Unresolved reference 'TextAlign'` at `MessagingScreens.kt:275`. Confirmed that `TextAlign.Center` was used but `androidx.compose.ui.text.style.TextAlign` was not imported. Added the missing import only. Source correction commit: `c09f39a52cf2a4a85f8c3e0e01dfbeb37bd8abd1`. Re-fetched the source and verified the import is present. Supabase was checked and remained `ACTIVE_HEALTHY`; no database changes. No Build was run by assistant; user confirmation is still required.


### Chat List visual refinement — Search Bar and conversation rows (2026-11-25)

User compared the integrated app screenshot with the WhatsApp reference and approved a refinement pass for sizing, vertical rhythm and typography. Updated only the active Chat List components and the spacing between them:
- `ChatListSearchBar.kt`: pill height increased from 34dp to 40dp; inner horizontal content inset adjusted to 14dp start / 16dp end; search glyph drawing area increased from 18dp to 20dp, stroke 2dp and lens radius 5.7dp; placeholder increased from 16sp to 17sp. Kept outer horizontal inset 9dp, warm-gray fill `#F5F4F2`, rounded pill and static-only behavior.
- `FeaturedChatItem.kt`: row height increased from 53dp to 64dp; avatar from 34dp to 40dp; avatar/text gap from 8dp to 10dp; name from 16sp to 17sp with 21sp line height and subtle -0.1sp letter spacing; date from 11sp to 12sp; message preview and Draft label from 14sp to 15sp, preview line height 19sp; preview top gap from 2dp to 3dp. Kept horizontal row inset, sample content, avatar placeholder approach, white list background and no separators.
- `MessagingScreens.kt`: gap between Search Bar and conversation list increased from 5dp to 8dp.
- No changes to ChatListHeader, MainActivity navigation, bottom navigation, floating action button behavior, data sources, repository/API integration or Supabase.
- Source commits: `c4dc08f99559913c2684ac82fc339639b5a0b06f`, `9b068588134268511fe775e389dfd69e9986a87b`, `d7468d55786520c31c4b2662ff1c75b227e8f9a6`.
- Supabase project was checked before the UI-only work and reported `ACTIVE_HEALTHY`; no database/schema/RLS/Realtime/billing changes.
- This is a calibrated visual refinement, not yet user-approved. User must Pull `main`, inspect CodeAssist Live Preview and the actual app screenshot. No Build was run or claimed successful.


### Chat List second visual calibration — Search Bar and conversation rows (2026-11-25)

User confirmed the previous Search Bar/row refinement had been pulled and built, but the resulting app still looked noticeably more compact than the WhatsApp reference. Rechecked the live active call path: `MessagingHomeScreen()` renders `ChatListHeader()`, `ChatListSearchBar()` and `FeaturedChatList()`; the list is rendered from `FeaturedChatItem.kt`. No alternate/legacy Chat List renderer was found in the active screen composition.

Updated directly on `main`:
- `ChatListSearchBar.kt`: height increased from 40dp to 46dp; drawing area for the search icon increased from 20dp to 22dp, with a slightly larger 5.9dp lens radius. Existing 9dp outer horizontal inset, pill fill and placeholder styling remain.
- `FeaturedChatItem.kt`: row height increased from 64dp to 76dp; horizontal content inset changed from 8dp to 10dp; name increased from 17sp to 18sp (22sp line height); date from 12sp to 13sp; preview/Draft text from 15sp to 16sp (20sp preview line height); preview top gap from 3dp to 4dp. Avatar remains 40dp because its rendered size was already close to the reference screenshot.
- Added a row-level `Modifier.clickable` around the full row bounds so the press/ripple feedback covers the complete conversation item. The sample rows use the default no-op callback for visual demonstration; no chat navigation or message action is implied.
- Kept fictional sample data, white background, no separators, existing screen navigation and FAB behavior unchanged.
- Source commits: `de253efa562a7f666a298ee4c8c37393c0e766c8` (Search Bar), `41b353a6eb47034a0b5072a2388d3d822552ecb0` (conversation rows).
- Supabase was checked before the UI-only changes and reported `ACTIVE_HEALTHY`; no database/schema/RLS/Realtime/Edge Function/billing changes.
- No Build was run by the assistant and no Build success is claimed. User must Pull the latest `main`, build in CodeAssist, then compare the app screenshot. Visual acceptance remains pending.


### Chat List avatar and status-bar refinement (2026-11-25)

User approved a focused follow-up after reviewing the latest device screenshot. All other Chat List sizing and spacing were considered acceptable; only avatar size and the Messages interface status bar needed adjustment.

Updated directly on `main`:
- `FeaturedChatItem.kt`: avatar container increased from 40dp to 48dp. Placeholder artwork/text scales slightly with the avatar: single-character initials use 29sp; emoji placeholders use 27sp; line height 30sp. Conversation row remains 76dp, with existing horizontal inset, text sizes, row spacing, search bar, and ripple behavior unchanged.
- `MainActivity.kt`: while the Messages destination is selected in light mode, the Android status bar is set to white and status-bar icons switch to dark for contrast, matching the WhatsApp reference. When leaving Messages or switching to dark mode, the previously captured status-bar color/icon appearance is restored. No app-wide forced white status bar.
- Commits: `670f0462ba8a1b83b6a3157425c28221a23f837a` (avatar), `b0257288cd264e9cfbc3ab7f778869cf1becdb56` (status bar).
- Supabase was checked before the UI-only work and reported `ACTIVE_HEALTHY`; no database/schema/RLS/Realtime/Edge Function/billing changes.
- No Build was run by the assistant. User must Pull latest `main`, build in CodeAssist and visually verify avatar scale and status bar; Build success and visual acceptance remain pending.


### UI Step 04 — ConversationListItem scaffold created (2026-11-26)

User explicitly confirmed the previous avatar/status-bar refinement Build completed successfully and instructed moving to the next file.
- Created only an empty scaffold: `app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chatlist/ConversationListItem.kt`.
- Creation commit: `210531f2fc5a18c47d2fdda8b0d378af67e0b077`.
- No package declaration, imports, composables, functions, previews, sample rows or implementation code have been added yet. The next step is to inspect the user's original WhatsApp Chat List screenshot and agree the ordinary conversation-row details before implementation.
- Keep the existing `FeaturedChatItem.kt` as the separately implemented first featured row unless the user requests a structural change. Do not duplicate or replace it without discussion.
- Live GitHub branch check: only `main`. Supabase project status checked: `ACTIVE_HEALTHY`, PostgreSQL 17.11. No database/backend/billing changes.
- No Build was run for this scaffold creation; the previous Build success is user-confirmed, but this empty file itself has not required a Build.


### UI Step 04 — Merge FeaturedChatItem into ConversationListItem (2026-11-26)

User agreed that `FeaturedChatItem.kt` and the new `ConversationListItem.kt` duplicated the same conversation-row responsibility, and asked for the cleanest consolidation without changing the established UI.

Changes committed directly to `main`:
- Implemented `ConversationListItem.kt` as the single source for the reusable conversation row and the existing sample list.
- Renamed the reusable composable from `FeaturedChatItem()` to `ConversationListItem()`.
- Moved the existing sample data and list renderer into `ConversationList()`, preserving the same eight sample conversations and their order.
- Preserved the established visual values and behavior: 76dp row height, 48dp avatar, 10dp horizontal row inset, 10dp avatar-to-text gap, typography, date/preview styling, Draft green, white list background, bottom list content padding and row ripple.
- Updated `MessagingScreens.kt` to render `ConversationList()` instead of `FeaturedChatList()`.
- Deleted the now-redundant `FeaturedChatItem.kt`; no duplicate compatibility component remains.
- `ChatListHeader.kt`, `ChatListSearchBar.kt`, FAB, navigation, status bar handling, backend/data sources and Supabase were not modified.
- Commits: `abc1e7818698915c050b74de844b14edae1bfca6` (new component), `ff32f23e1477dca05612a18213d4b67a64c8cb24` (active screen call site), `da9e9005bfaf812dd8bb3e7cfc44fd9b773bb362` (remove old component).
- Supabase project was checked before the UI-only change and reported `ACTIVE_HEALTHY`, PostgreSQL 17.11. No database/schema/RLS/Realtime/Edge Function/billing changes.
- No Build was run by the assistant. User must Pull latest `main`, run Build in CodeAssist and confirm success. Visual regression check remains pending.


### UI Step 05 — EncryptionFooter implemented and added to Chat List (2026-11-26)

User approved the proposed centered footer design: a small muted-gray lock icon beside a two-line privacy notice, placed after the conversation rows.
- Implemented public composable `EncryptionFooter(modifier)` in `app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chatlist/EncryptionFooter.kt`.
- The lock is drawn with Compose Canvas primitives (no additional icon-library dependency); it uses muted gray `#667781`.
- Notice text: `Your personal messages are` / `end-to-end encrypted`, 12sp with 16sp line height, centered beside the lock.
- Added 24dp horizontal and 18dp vertical padding. The footer is non-interactive and contains no click action.
- Integrated it as the final item in the existing `ConversationList()` LazyColumn in `ConversationListItem.kt`, so it appears below all eight sample conversation rows and scrolls naturally with the list. Existing row dimensions, sample data/order, list background and bottom content padding were preserved.
- Source commits: `045872d887b30f1790e025d79b19e5692c23453a` (footer implementation), `b84c064d460954744867ff78e5655b67763155db` (list integration).
- The prior empty scaffold commit was `5d0d82d65b755ff33e26b47aafd5b353ccff0dfd`.
- Supabase project was checked before implementation and reported `ACTIVE_HEALTHY`, PostgreSQL 17.11. No database, schema, RLS, Realtime, Edge Function or billing changes were made.
- No Build was run by the assistant. User must Pull latest `main`, inspect CodeAssist Live Preview and run Build if ready. Build success and visual acceptance remain pending.


### UI Step 06 — ChatListFloatingActions scaffold created (2026-11-27)

- User confirmed the latest app Build completed successfully and reviewed the current Chat List screenshot.
- Created only a minimal Kotlin scaffold at `app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chatlist/ChatListFloatingActions.kt`.
- The file currently contains the package declaration and a documentation comment only. No Floating Action Button layout, icons, colors, dimensions, click behavior, preview, or dependencies have been assumed or implemented.
- Creation commit: `a0c17177f083096ccf5925f39070571905855335`.
- User will provide the original WhatsApp main screenshot next. Use that screenshot as the visual source before implementing this component; inspect exact button count, iconography, placement, spacing, dimensions, colors, shadows and any labels. Keep scope limited to this file unless user explicitly approves otherwise.
- Live GitHub branch check: only `main`. Latest prior source commit was `72221497079a5171fd7290a937bc49d1b3f9d104`.
- Supabase project status checked before the scaffold: `ACTIVE_HEALTHY`, PostgreSQL 17.11. No database/backend/billing changes.
- No Build was run or requested for this empty scaffold. Continue using CodeAssist Live Preview for visual iteration; do not ask for a full Build unless the user explicitly requests it or a verified integration step requires it.


### UI Step 06 — New Chat FAB implemented (2026-11-27)

- User clarified that this step includes only the lower green New Chat floating action button; the Meta AI FAB must not be created now.
- Implemented the UI only in `app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chatlist/ChatListFloatingActions.kt`.
- Public composable: `ChatListFloatingActions(modifier, onNewChatClick)`. It positions a single 56dp green rounded-square Material 3 Surface at the bottom-end with 16dp end/bottom inset, 17dp corner radius and 5dp shadow elevation.
- Custom New Chat glyph is drawn using Compose Canvas: white speech-bubble body and tail with a green plus sign inset inside. No emoji or external icon dependency.
- Added standalone `ChatListFloatingActionsPreview()` wrapped in `TeddyAppTheme(darkMode = false)` for CodeAssist Live Preview.
- No Meta AI FAB, no other Kotlin files, no existing screen integration/call-site changes, and no click/navigation behavior beyond the provided callback default no-op were added. Existing app FAB/call site remains untouched by design.
- Source commit: `66efed960ceef8c92fe2ad0006eec24504d1b115`.
- Supabase status checked before the UI-only change: `ACTIVE_HEALTHY`, PostgreSQL 17.11. No database/schema/RLS/Realtime/Edge Function/billing changes.
- No Build was run. User should Pull `main` and inspect `ChatListFloatingActionsPreview()` in CodeAssist Live Preview. Visual acceptance and any later integration remain pending.


### UI Step 06 — New Chat FAB visual calibration (2026-11-27)

User reviewed the standalone CodeAssist Live Preview against the original WhatsApp screenshot and identified that the first implementation was oversized and too rounded. Refined only `ChatListFloatingActions.kt` on `main`:
- FAB size reduced from 56dp to 40dp.
- Corner radius reduced from 17dp to 9dp.
- Shadow elevation reduced from 5dp to 3dp.
- End and bottom insets reduced from 16dp to 12dp.
- Custom Canvas icon reduced from 28dp to 22dp and redrawn as a continuous white chat-bubble silhouette with a small lower-left tail and a green plus optically centered inside the bubble.
- Kept one New Chat FAB only; no Meta AI FAB.
- Kept the existing standalone Live Preview and click callback API. No other Kotlin source files or app integration points were changed.
- Calibration source commit: `c8152acf8aa0561eb4043ea2dcdc9b03be616828`.
- Supabase project status was checked before this UI-only change and reported `ACTIVE_HEALTHY`, PostgreSQL 17.11. No database/backend/billing changes.
- No Build was run. User should Pull `main` and inspect `ChatListFloatingActionsPreview()` in CodeAssist Live Preview. The new measurements are a closer visual calibration from the supplied screenshot and remain subject to user's visual confirmation.


### UI Step 06 — New Chat FAB integrated into Messages screen (2026-11-27)

User asked for a commit that would make the refined New Chat FAB visible in the actual app screen, not only in its isolated Live Preview. Inspection confirmed the component was not yet called by the Messages screen; the screen still used its older Material 3 plus-only FAB.
- Updated `app/src/main/kotlin/com.teddy.bpositive/ui/screens/MessagingScreens.kt` only: replaced the old generic plus FAB in `MessagingHomeScreen` with `ChatListFloatingActions(modifier = Modifier.fillMaxSize(), onNewChatClick = onFindPeople)`.
- Added the import for `ChatListFloatingActions` and removed the now-unused Material3 `FloatingActionButton` import.
- This preserves the existing New Chat action: tapping the custom FAB still calls the existing `onFindPeople` callback. No new navigation/data behavior was introduced.
- The custom FAB component remains in `chatlist/ChatListFloatingActions.kt` with 40dp size, 9dp corner radius, 3dp shadow, 12dp end/bottom inset and Canvas-drawn chat-bubble-plus icon. No Meta AI FAB.
- No other UI components, list data, footer, header, search bar, navigation or Supabase resources were changed.
- Integration commit: `d35b91ac649c9788d049871db58be9c9032feeed`.
- Pre-change live checks: only `main` branch; Supabase project `ACTIVE_HEALTHY`, PostgreSQL 17.11. No database/backend/billing changes.
- No Build was run by the assistant. User should Pull latest `main`, then Build in CodeAssist to see the FAB in the actual Messages screen. Build success and visual acceptance remain pending.


### UI Step 06 — New Chat FAB second visual calibration (2026-11-27)

After the user compared the app screenshot with the WhatsApp reference, the app FAB was visibly too small and too close to the right edge. Updated only `app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chatlist/ChatListFloatingActions.kt`:
- FAB size: 40dp → 56dp.
- Corner radius: 9dp → 16dp.
- Icon Canvas size: 22dp → 28dp.
- Position insets: end 12dp → 24dp; bottom 12dp → 16dp.
- Kept the existing green color, custom chat-bubble-plus drawing, click callback and single-FAB behavior. No Meta AI FAB added.
- Removed an unused Canvas geometry import.
- Source commit: `f62583003fc77735c05eae9371fc56d53f97906c`.
- The only working branch remains `main`. Supabase project was checked before this UI-only change and reported `ACTIVE_HEALTHY`, PostgreSQL 17.11. No database/backend/billing changes.
- No Build was run by the assistant. User should pull the commit and build in CodeAssist to compare the actual Messages screen against the WhatsApp reference. Visual acceptance and Build success remain pending.


### UI Step 06 — New Chat FAB alignment and shadow refinement (2026-11-27)

Following a side-by-side screenshot review, user pointed out the app FAB sat too far left and its shadow looked too hard/weak compared with WhatsApp.
- Updated only `app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chatlist/ChatListFloatingActions.kt`.
- End inset changed from 24dp to 18dp, moving the FAB 6dp toward the right edge. Bottom inset remains 16dp.
- Material 3 Surface shadowElevation increased from 3dp to 6dp to produce a broader/softer elevated shadow. (Actual device rendering still needs user visual confirmation.)
- Kept 56dp FAB size, 16dp corner radius, 28dp Canvas icon, green color, existing custom chat-bubble-plus path and click callback. No Meta AI FAB or other UI/backend changes.
- Source commit: `9d653c1033609455bda3e2b28a3a2733b9bbf3c7`.
- Pre-change checks: only `main` branch; Supabase project `ACTIVE_HEALTHY`, PostgreSQL 17.11. No database/schema/RLS/Realtime/Edge Function/billing changes.
- No Build was run by the assistant. User should Pull latest `main`, build in CodeAssist, and compare the right inset and shadow on device. Build success and visual acceptance remain pending.


### UI Step 06 — New Chat FAB alignment/shadow Build confirmed; Step 07 scaffold created (2026-11-27)

- User explicitly confirmed: **“Successfully Build Completed!”** after pulling and building the FAB alignment/shadow refinement.
- User also confirmed the FAB now looks good. Treat the current New Chat FAB visual state as accepted; do not adjust it unless the user asks.
- Started the next planned Chat List component from the project UI sequence: `ChatListBottomNavigation.kt`.
- Created a minimal scaffold at `app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chatlist/ChatListBottomNavigation.kt`. It currently contains only the package declaration and a KDoc placeholder; no UI, icons, colors, dimensions, navigation behavior, preview or screen integration have been implemented.
- Scaffold commit: `6ea39f01c2bb44864c410c7f82e9fc30b020e129`.
- Existing chat list components and Messages screen integration remain unchanged. Next, user should provide/confirm the WhatsApp bottom-navigation reference details before implementation. Continue to use CodeAssist Live Preview for component iteration; do not require a full Build for a scaffold.
- Supabase was checked before this UI-only step and reported `ACTIVE_HEALTHY`, PostgreSQL 17.11. No database/schema/RLS/Realtime/Edge Function/billing changes.
- Only working branch: `main`. No Build has been run for this new scaffold; the prior FAB Build is user-confirmed successful.


### UI Step 07 — Telegram-inspired floating bottom navigation implemented (2026-11-27)

- User changed the bottom-navigation visual direction from WhatsApp to Telegram and supplied two Telegram screenshots as the sole visual reference.
- Implemented the component in `app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chatlist/ChatListBottomNavigation.kt`.
- The previous scaffold was replaced with a standalone floating white pill: 228dp wide, 40dp high, centered at the bottom with 10dp bottom inset, fully rounded corners, subtle light border and 3dp shadow.
- Added four evenly weighted tabs: Chats, Contacts, Settings and Profile. Chats is selected by default with a pale-blue selected capsule, Telegram-blue icon/text and an unread-count badge showing 18.
- Added Compose Canvas-drawn chat, contact and settings glyphs. The Profile tab currently uses a small illustrated avatar placeholder because the user has not supplied the actual profile photo asset.
- Added `ChatListNavigationTab`, configurable selected tab and unread count, plus a tab-selection callback. The component remains UI-only and standalone.
- Added `ChatListBottomNavigationPreview()` for CodeAssist Live Preview. No existing screen integration or other Kotlin source file was changed. Header, Search Bar, conversation rows, Encryption Footer and New Chat FAB remain untouched.
- Source commit: `67fb024275cf956c0a273bacee1ea34ffdc0a763`.
- Before the change, live GitHub branch check showed only `main`; Supabase project `axklmzuepqcbxsbxvtdn` was `ACTIVE_HEALTHY`, PostgreSQL 17.11. No database/schema/RLS/Realtime/Edge Function/billing changes were made.
- No Build was run. User should Pull latest `main` and inspect `ChatListBottomNavigationPreview()` in CodeAssist Live Preview. Build success, device rendering and visual acceptance remain pending.



### UI Step 07 — Telegram bottom navigation integrated only on Messages list (2026-11-27)

- User authorized adding the Telegram-inspired bottom navigation only to the Messages section UI, with the existing app navigation restored whenever the user leaves Messages.
- Updated only `app/src/main/kotlin/com.teddy.bpositive/MainActivity.kt` for integration.
- The root Scaffold now shows `ChatListBottomNavigation` only when `selectedTab == "Messages"`, and only while the Messages conversation-list screen is active (`!showChatScreen && !showUserSearch`).
- The Telegram navigation is hosted in a 60dp full-width bottom slot; its own floating pill remains centered with the existing 10dp bottom inset. Scaffold content padding therefore reserves space for it and keeps the conversation list/FAB from overlapping the navigation.
- On every other app section, the existing `AppBottomNavigationBar` and its original tab-selection behavior remain unchanged. When the user leaves Messages, the old app navigation returns automatically. The previous bar also remains for the existing in-Messages chat and user-search sub-screens, preserving their prior behavior.
- The Telegram component file and its standalone Live Preview were not changed. No conversation list, header, search, footer, FAB, backend, or Supabase resources were changed.
- Integration source commit: `f874b8229848453e10f6d7b59843a846361c5f8d`.
- Pre-change checks: only the `main` branch exists; Supabase project `axklmzuepqcbxsbxvtdn` is `ACTIVE_HEALTHY`, PostgreSQL 17.11. No database/schema/RLS/Realtime/Edge Function/billing changes.
- No Build was run. User should Pull latest `main` and use CodeAssist Live Preview for routine inspection; a device Build is optional when they want to verify the full root-Scaffold integration. Build success and visual acceptance remain pending.



### UI Step 08 — Telegram bottom navigation visual refinement (2026-11-27)

- User compared the integrated Messages navigation against the supplied Telegram reference and reported that the app version looked undersized, with weak icon quality and insufficiently faithful details.
- Reworked only `ChatListBottomNavigation.kt` visual dimensions and drawing:
  - Main floating pill remains reference-width 228dp and is increased to 54dp height, with a softer 5dp elevation, fine outline and 8dp bottom inset.
  - Selected tab surface is enlarged to 46dp; icons are increased to approximately 23–25dp and labels to 11sp.
  - Chats unread badge is enlarged to 21×16dp with clearer typography and a deliberate overlap.
  - Re-drew the chat, contacts and settings icons with more consistent 2dp strokes and proportions; simplified the profile avatar illustration.
  - Preserved the four Telegram tabs (Chats, Contacts, Settings, Profile), selected Chats state, count 18, click callback API and Live Preview.
- Updated only the Messages-only bottom slot in `MainActivity.kt` from 60dp to 62dp to accommodate the taller pill and its bottom inset. The existing app navigation on all other sections remains unchanged.
- No chat list, header, search, encryption footer, FAB, database, backend or Supabase resources were changed.
- Source commits:
  - Navigation component: `ddfa11cd4d3dd1037118229acbf4079b2f646255`
  - Scaffold slot: `11279f672e49853f5d8b3b2f069a4a20e0a0074c`
- GitHub branch check: only `main`. Supabase project `axklmzuepqcbxsbxvtdn` remains `ACTIVE_HEALTHY`, PostgreSQL 17.11. No database changes.
- No Build was run. User should Pull latest `main`, open `ChatListBottomNavigationPreview()` in CodeAssist Live Preview for fast visual review, then Build only when ready to test the integrated screen. Build success and visual acceptance are pending.


### UI Step 08 — Telegram bottom navigation layout and icon correction (2026-11-27)

User supplied an integrated app screenshot showing the navigation pill was too narrow, Contacts and Settings labels were clipped, the hand-drawn icons were inaccurate, and the Chats unread badge lacked the white outline visible in Telegram's reference.

- Expanded the pill from 228dp × 54dp to 296dp × 58dp, centered with an 8dp bottom inset, a fine outline and a softer 7dp shadow.
- Increased the selected tab surface to 50dp and gave Chats a 1.32 weight so the four labels have sufficient horizontal room.
- Increased labels from 11sp to 13sp (15sp line height) and kept them on one line.
- Re-drew Chats as overlapping conversation bubbles, refined the Contacts person outline, and replaced the sun-ray Settings glyph with a toothed gear and center.
- Enlarged the unread badge to 25dp × 19dp and added a white inset outline around the blue count.
- Increased only the Messages-screen bottom slot in MainActivity from 62dp to 76dp to prevent clipping/overlap. The app's original navigation outside Messages is unchanged.
- Kept the four tabs, selected Chats state, count 18, Profile avatar placeholder, callback API and Live Preview. No chat list, header, search, footer, FAB, backend or Supabase data changed.
- Before editing, verified `main` is the only GitHub branch, fetched current source/docs, and confirmed Supabase project `axklmzuepqcbxsbxvtdn` is `ACTIVE_HEALTHY` on PostgreSQL 17.11. No database/schema/RLS/Realtime/Edge Function/billing changes.
- No Build was run. Pull `main`, inspect `ChatListBottomNavigationPreview()` and the integrated Messages screen in CodeAssist. Build success and visual acceptance remain pending.



### UI Step 08 — Telegram bottom navigation proportion and icon rework (2026-11-27)

User's latest side-by-side screenshots showed that the app pill still differed from Telegram: labels were visually oversized/clipped, tab widths were uneven, Settings was a filled gear rather than an outline, and the overall pill proportions and spacing were off.

- Reworked only `app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chatlist/ChatListBottomNavigation.kt`.
- Increased the pill width from 296dp to 320dp while keeping the floating pill centered; reduced the outer height slightly to 60dp and softened elevation from 7dp to 5dp. Kept the 8dp bottom inset and full capsule shape.
- Changed all four tab slots to equal weights; removed the previous extra width assigned to Chats.
- Reduced label typography from 13sp to 12sp with a 14sp line height and normal weight for unselected tabs, keeping selected Chats semibold. Increased the selected surface height to 50dp and tuned the icon/text vertical allocation to avoid baseline clipping.
- Refined the Chats glyph to use the two overlapping solid speech bubbles seen in the Telegram reference; retained the unread count 18 with a white perimeter ring.
- Kept Contacts as a thin outlined person glyph and redrew Settings as an eight-tooth outlined gear with an outlined center (no filled gear body).
- Reduced the placeholder Profile avatar to 24dp. A real profile image asset has not yet been supplied.
- Preserved the four tabs, selected Chats state, unread count, callback API, standalone Live Preview and Messages-only integration. `MainActivity.kt` and the 76dp Messages bottom slot were not changed; other app sections continue to use the original navigation.
- Source commits:
  - `f7918cd45ede20f76dcb1c7b4d4e39c1ae44d4f1` — main proportion, typography, spacing and icon revision.
  - `c585c79a984c98caa22af3737d1c35411528ca99` — eight-tooth Settings outline refinement.
- Before changes, live GitHub showed only `main`; Supabase project `axklmzuepqcbxsbxvtdn` was `ACTIVE_HEALTHY`, PostgreSQL 17.11. No database/schema/RLS/Realtime/Edge Function/billing changes.
- No Build was run. User should Pull latest `main`, inspect `ChatListBottomNavigationPreview()`, then Build the integrated Messages screen in CodeAssist. Build success and visual acceptance remain pending.

### UI Step 08 — Telegram navigation typography and Chats glyph follow-up (2026-11-27)

User's latest side-by-side screenshots showed excess visual letter spacing in the four labels and requested removal of the Chats unread-count badge for now, plus a closer Telegram-style Chats glyph.

- Updated `app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chatlist/ChatListBottomNavigation.kt`.
- Removed the unread badge from the rendered Chats icon. The `unreadChatsCount` parameter remains temporarily for source-call compatibility, but is not displayed.
- Re-drew the Chats symbol as two overlapping filled speech bubbles with curved corners and a distinct tail; no numeric badge or white badge ring is rendered.
- Tightened label tracking to -0.25sp while retaining 12sp font size and 14sp line height.
- Preserved pill dimensions, equal tab widths, Contacts/Settings outline icons, Profile placeholder, callbacks, Live Preview and Messages-only integration.
- Source commit: `596c97caeab5b30877cc9487e4dd25e9d5d97fe0`.
- Before editing, verified only `main` exists, fetched current source and canonical documentation, and confirmed Supabase project `axklmzuepqcbxsbxvtdn` is `ACTIVE_HEALTHY` on PostgreSQL 17.11. No Supabase data/schema/billing changes.
- Android Build and visual acceptance are pending user testing.



### UI Step 08 — Telegram bottom navigation pill and icon polish (2026-11-27)

- User confirmed the preceding navigation Build completed successfully, but reported the Chats icon still looked poor, the pill's rounded transition looked awkward, and the navigation had an unwanted shadow underneath.
- Updated only `app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chatlist/ChatListBottomNavigation.kt`.
- Removed the pill's Material shadow entirely (`shadowElevation = 0dp)); retained a subtle 0.8dp light outline so the white pill remains distinguishable against the white screen without a bottom shadow.
- Kept the 320dp × 60dp outer pill and 8dp bottom inset; refined internal horizontal/vertical padding and the selected-tab capsule so the four equal-width sections sit more evenly with softer rounded ends.
- Removed custom negative letter spacing; labels now use normal tracking at 12sp/14sp line height.
- Redrew the Chats glyph as two balanced overlapping filled speech bubbles with smoother cubic contours. The unread badge remains hidden, as requested.
- Kept Contacts and Settings as outline icons, with Settings unfilled; preserved the Profile placeholder, selected-tab behavior, callback API and Live Preview.
- No changes to `MainActivity.kt`, the 76dp Messages bottom slot, other app navigation, chat-list components, FAB, backend or Supabase.
- Source commit: `8f709dd979468d94b9753e2fbcac95918315a9a9`.
- Pre-change verification: only `main` branch exists; latest GitHub history was inspected. Supabase project `axklmzuepqcbxsbxvtdn` is `ACTIVE_HEALTHY`, PostgreSQL 17.11. No database/schema/RLS/Realtime/Edge Function/billing changes.
- No Build was run for this refinement. User should Pull latest `main`, inspect `ChatListBottomNavigationPreview()` and the integrated Messages screen in CodeAssist, then report the Build result. Build success and visual acceptance remain pending.


### UI Step 09 — Custom Telegram-style outer pill curve (2026-11-27)

- User clarified that the outer navigation pill should not use a mathematically circular end cap. The ends should remain pill-like and smooth, but slightly narrower/less semicircular, resembling Telegram's softer elongated silhouette.
- Replaced `CircleShape` on the outer navigation Surface with a custom `TelegramPillShape` implemented through Compose `Shape` and cubic Bézier path segments.
- The custom shape uses mirrored left/right end curves, a cap width of 46% of the pill height, and smooth horizontal-to-vertical transitions. The outer dimensions, white fill, subtle outline, zero shadow, four equal tab sections, selected-state behavior and Messages-only integration remain unchanged.
- Chats icon choice confirmed by user: option A, two overlapping filled speech bubbles, with no notification badge. This change-set only adjusts the outer pill geometry; icon refinement remains separate.
- Source commit: `5ea8e07aaa7bf3b10abb921437e97ade60e5d6ff`.
- Pre-change verification: only `main` branch exists; latest source and canonical documentation were fetched. Supabase project `axklmzuepqcbxsbxvtdn` is `ACTIVE_HEALTHY`, PostgreSQL 17.11. No database/schema/RLS/Realtime/Edge Function/billing changes.
- No Android Build was run. User should Pull latest `main`, inspect the pill silhouette in `ChatListBottomNavigationPreview()` and the integrated Messages screen, then report the Build result and visual feedback. Build success and visual acceptance remain pending.


## Telegram Messages Bottom Navigation — LayoutDirection compilation fix (Build pending)

- User reported four CodeAssist Kotlin errors in `ChatListBottomNavigation.kt`; Live Preview did not render because the file failed compilation.
- Root cause: the custom `TelegramPillShape.createOutline()` used the correct Compose Shape method structure, but imported `LayoutDirection` from the incorrect package `androidx.compose.ui.layout`. The Shape API expects `androidx.compose.ui.unit.LayoutDirection`.
- Corrected only that import. The custom pill path, curve geometry, navigation dimensions, icon drawing, labels, spacing, selected state, shadow and integration were left unchanged.
- Fix commit: `c924c6db8a9750b3f74c16f37a43420cc40b1c85`.
- Supabase was checked before this UI-only change and remained `ACTIVE_HEALTHY`; no database, migration, backend or paid-plan changes were made.
- **CodeAssist Build and Live Preview verification are pending user confirmation.** Do not mark this fix successful until the user reports the result.


## Telegram Messages Bottom Navigation — mathematically refined pill curvature (Build pending)

- User compared two screenshots: app navigation outer pill appeared less curved/too compressed at the ends compared with Telegram.
- Replaced the previous custom asymmetric-control-point end curves in `TelegramPillShape` with a symmetric stadium/capsule outline. The path uses radius = height / 2 and the standard cubic Bézier circle-approximation constant 0.5522848 for smooth semicircular end caps, with a straight horizontal body.
- This changes only the outer pill outline geometry. Width (320dp), height (60dp), item distribution, icon paths, typography, selected background, border and zero shadow remain unchanged.
- Source commit: `eb8e0a16d8d7e459a8c07d140dc4def39b5aad47`.
- Pre-change live checks: GitHub latest main and target source fetched; Supabase project `axklmzuepqcbxsbxvtdn` status `ACTIVE_HEALTHY`, PostgreSQL 17.11. No database or billing changes.
- **CodeAssist Build and visual comparison are pending user confirmation.** The new curve is a mathematically defined capsule approximation; exact pixel parity with Telegram cannot be guaranteed from screenshots alone because device density, app version and layout scaling may differ.


## 16. Chat List UI — current phase closed (2026-11-27)

- User clarified that the current Chat List UI work is complete for now; do not continue adding or changing Chat List components unless the user explicitly reopens that scope.
- Chat List component set currently includes:
  - `ChatListHeader.kt`
  - `ChatListSearchBar.kt`
  - `ConversationListItem.kt` (also provides the sample `ConversationList()`)
  - `ChatListBottomNavigation.kt`
  - Existing Messages-screen integration in `MainActivity.kt`
- The obsolete `FeaturedChatItem.kt` was consolidated into `ConversationListItem.kt` and removed. The conversation sample list retains the eight sample entries recorded in the UI history.
- User explicitly confirmed a successful CodeAssist Build after the ConversationListItem consolidation. This confirmation applies to that build only; do not infer that later source changes are built.
- Latest navigation geometry adjustment: user requested restoring the earlier outer-pill curve factor. On 2026-11-27, `ChatListBottomNavigation.kt` was updated back to `0.5522848f` (reverting the intervening `0.60f` adjustment). Commit: `d68294c7f30f9ef28107b30c60a169e52c4282e6`. This latest curve restoration has been verified on GitHub but a subsequent CodeAssist Build/visual confirmation is not yet recorded.
- Current branch remains `main` only. Supabase project `axklmzuepqcbxsbxvtdn` was checked on 2026-11-27 and is `ACTIVE_HEALTHY`, PostgreSQL 17.11. No database/schema/RLS/Realtime/Edge Function/billing changes were made for this UI work.
- Treat Chat List UI as paused/complete for now. Preserve its files and current values while beginning the next scope.

## 17. Next UI phase — Individual Chat / Conversation Screen (planned, not implemented)

- User supplied a WhatsApp individual conversation screenshot and asked to decompose the screen into independently buildable UI components, following the same component-by-component process used for Chat List.
- The screen is referred to as **Chat Screen**, **Conversation Screen**, or **Individual Chat Screen**.
- Planned visual/component breakdown, based on the supplied screenshot:
  1. Chat Header — back navigation, contact avatar, contact name, video-call action, voice-call action, overflow menu. Proposed file: `ChatHeader.kt`.
  2. Date Separator — e.g. “Today”. Proposed file: `ChatDateSeparator.kt`.
  3. Encryption Notice — lock icon, end-to-end encryption message and “Learn more”. Proposed file: `ChatEncryptionNotice.kt`.
  4. Chat Wallpaper — patterned background layer. Proposed file: `ChatWallpaper.kt`.
  5. Message Area — scrollable message-content region, to host incoming/outgoing bubbles and future media/voice messages. Proposed file: `ChatMessageArea.kt`.
  6. Message Composer — emoji, text input, attachment and camera controls. Proposed file: `ChatMessageComposer.kt`.
  7. Voice Message Button — separate microphone action at the right edge. Proposed file: `ChatVoiceMessageButton.kt`.
- Wallpaper and Message Area are separate responsibilities: wallpaper is the background visual layer; message area owns message layout/scrolling/content.
- This is a planning breakdown only. None of the above Chat Screen files has been created or implemented yet.
- Next intended task: start with `ChatHeader.kt`, after inspecting the current repository tree, existing navigation/screen routing, theme and relevant UI patterns. Continue one component at a time and preserve CodeAssist Live Preview workflow. Do not create the entire Chat Screen in one change-set.
- Before implementation, follow the standard GitHub/Supabase verification workflow. No Supabase changes are expected for this UI-only phase.


## 18. Chat Screen UI — first component created (2026-11-27)

- Created `app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chat/ChatHeader.kt` directly on `main`.
- Commit: `af24bab52f03523449ef96cffe9f659c14da97f9`.
- Public composable: `ChatHeader(displayName, modifier, avatarUrl, onBack, onVideoCall, onVoiceCall, onMore)`.
- Visual elements: back arrow, circular contact avatar (optional URL, otherwise an initial fallback), contact name, video-call icon, voice-call icon and overflow-menu icon.
- Icons are drawn locally with Compose Canvas paths/circles; no icon-pack dependency was added.
- Includes a light-theme `@Preview` named “Chat Header - WhatsApp Style”.
- This is a standalone UI component only. It is not yet connected to `MessagingChatScreen`; existing inline header and screen behavior remain unchanged.
- No Build or Live Preview result has been claimed. User should Pull the latest `main` and inspect the component preview in CodeAssist.
- Next step after user review: refine dimensions/visual details if needed, then replace the current inline header in `MessagingChatScreen` with `ChatHeader` as a separate focused change.

## 19. Chat List row → in-app Chat Screen preview route (2026-11-27)

- User requested that tapping any sample Chat List row should open the Chat Screen inside the app, rather than only viewing the standalone ChatHeader.kt preview.
- Added a temporary sample-chat route using the existing showChatScreen state in MainActivity.kt.
- ConversationList() now accepts onConversationClick: (String) -> Unit; each sample row passes its displayed contact name to the callback.
- MessagingHomeScreen() forwards that callback. In MainActivity.kt, selecting a sample row stores its name and opens MessagingChatPreviewScreen.
- Added MessagingChatPreviewScreen() to MessagingScreens.kt. It displays the reusable ChatHeader at the top and a blank white message-content area reserved for the remaining Chat Screen components.
- The sample-row route is deliberately UI-only: sample contacts do not have real Supabase conversation IDs or verified user profiles, so it does not fabricate a backend conversation or attempt message loading/sending.
- The existing real chat flow launched from Find People remains separate and continues to use MessagingChatScreen with its real conversation ID. The sample route does not alter database, messaging API, realtime subscriptions or stored data.
- Hid the workspace top bar and both bottom-navigation bars while an individual chat route is open; the Chat List navigation remains visible on the list, and the existing workspace navigation remains available in Find People.
- Back arrow in ChatHeader returns to the Chat List. Logout clears the sample-chat route state.
- Source commits:
  - dc9a23e9300c56586216b64191612975164028e8 — add sample chat routing in MainActivity.
  - dd40bb99187968f5de604afd194a049d3304905d — add in-app preview route using ChatHeader.
  - cf76be05903fe609b8ab512ea81c92592ec731e8 — forward row click callbacks from ConversationList.
  - f676d1b67ff51d91539580a61f429326dc5fa85d — import preview route and correct top-bar visibility condition.
- Pre-change checks: latest canonical documentation and relevant source files were fetched; GitHub branch list contained only main; Supabase project axklmzuepqcbxsbxvtdn was ACTIVE_HEALTHY (PostgreSQL 17.11). No Supabase/database/schema/RLS/Realtime/Edge Function/billing changes were made.
- No Build or device test has been run by the assistant. User must Pull latest main, Build in CodeAssist, then tap a sample conversation row to verify that the Chat Header opens and the back arrow returns to Chat List. Build success and visual acceptance remain pending.
- Next Chat Screen components remain unimplemented: Date Separator, Encryption Notice, Wallpaper, Message Area and Composer/Voice Message Button.

## 16. Chat Screen — ChatHeader in-app route and alignment refinement (2026-11-27)

- User confirmed the latest Build completed successfully after the sample Chat List row-click route was added. The user also confirmed that tapping a Chat List row opens the individual Chat Screen preview and the header is visible.
- The Chat Screen currently uses `ChatHeader.kt` with a back arrow, 42dp avatar, display name, video-call icon, voice-call icon and overflow menu. It remains a UI-only preview route; no real sample-chat backend or message operations are fabricated.
- User's latest visual refinement request: align the Chat Screen header's overflow (three-dot) menu with the three-dot menu in `ChatListHeader.kt`. The back arrow, avatar size, name and call icons were already considered broadly acceptable and should not be unnecessarily redesigned.
- Source change committed directly to `main`:
  - `c6303a596790bf17d9cb316ccafa54b1da713730` — `ChatHeader.kt`: reduced the trailing overflow IconButton hit-area container from 36dp to 28dp while retaining the 24dp three-dot drawing. With the existing 4dp end inset, this moves the menu's visual center 4dp toward the right, matching the Chat List header menu's 12dp trailing alignment more closely.
- Supabase project was rechecked before this UI-only change and remained `ACTIVE_HEALTHY` (PostgreSQL 17.11.0.019). No database, migration, auth, storage, Edge Function or billing changes were made.
- Build status for commit `c6303a596790bf17d9cb316ccafa54b1da713730`: **pending user Pull/Build and visual confirmation**. Do not mark this refinement successful until the user confirms.
- Next user-side verification: Pull latest `main` in CodeAssist 3.48.2, Build, open any sample conversation and compare the overflow menu's horizontal center against the Chat List header's three-dot menu.

## 20. Chat Screen UI — ChatDateSeparator component created (2026-11-27)

- Created `app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chat/ChatDateSeparator.kt` directly on `main`.
- Public composable: `ChatDateSeparator(date: String, modifier: Modifier = Modifier)`.
- Renders a centered, compact date pill with a white surface, 8dp rounded corners, 1dp elevation, 14sp medium-weight text, and 12dp horizontal / 7dp vertical content padding. The component adds 8dp vertical outer spacing.
- Includes a light-theme `@Preview` using the warm off-white background from the supplied WhatsApp conversation reference.
- Component responsibility is intentionally limited to displaying the date label. Parent screen owns date formatting, message ordering and wallpaper/background.
- Commits:
  - `2f3fd7b037e82e81e2d941080749bb3363dff647` — initial component file.
  - `153ca11d7496cdf81f4acdcd479355e2c1191ea0` — removed an unused import.
- The component has not yet been integrated into the in-app Chat Screen route. No Build, Live Preview or device visual verification has been confirmed.
- The preceding ChatHeader overflow-alignment refinement (`c6303a596790bf17d9cb316ccafa54b1da713730`) also remains pending user Pull/Build/visual confirmation. The next combined user verification should cover both current Chat Screen components before beginning another component.
- No Supabase/database/schema/RLS/Realtime/Edge Function/billing changes were made. Supabase remained `ACTIVE_HEALTHY` (PostgreSQL 17.11.0.019) during the pre-change check.

## 21. Chat Screen Header height matched to Chat List Header (2026-11-27)

- User requested the Chat Screen Header to use the same height as the Chat List Header, while preserving the existing visual sizes of all Chat Screen header items.
- Live source comparison before change: `ChatListHeader.kt` used `height(48.dp)`; `ChatHeader.kt` used `height(56.dp)`.
- Updated only the root ChatHeader row height from 56dp to 48dp.
- Preserved existing item dimensions and typography: back IconButton 40dp, avatar 42dp, video and voice IconButtons 40dp each, overflow IconButton 28dp, icon drawing dimensions and name text typography unchanged.
- Source commit: `35d49569fee46aee553f2a09fc6640422f91aa5d`.
- Supabase project status was checked before this UI-only change and was `ACTIVE_HEALTHY` (PostgreSQL 17.11.0.019). No Supabase or database changes were made.
- Build and visual fit are pending user verification. Although all fixed-size items fit geometrically within 48dp height, verify the actual rendered vertical alignment and touch interactions in CodeAssist/device. If the user reports clipping or cramped touch targets, reassess rather than reducing the item sizes.

## 22. Chat Screen Header typography refinement (2026-11-27)

- Compared the user's minimized-app screenshots of Teddy-WebApp and WhatsApp. The clearest confirmed mismatch in the Chat Screen Header was the contact name using a serif typeface while WhatsApp uses a sans-serif UI typeface.
- Changed only the ChatHeader contact-name Text font family from `FontFamily.Serif` to `FontFamily.Default` (platform default sans-serif).
- Preserved font size (18sp), line height (22sp), bold weight, letter spacing, color, dimensions, row height (48dp), avatar and icon sizes, and callbacks.
- Source commit: `122390354e05c2e5f053a81974c515946773aea1`.
- This is a UI-only change; no Supabase/database changes were made. Supabase was verified ACTIVE_HEALTHY before the change.
- User Pull/Build and visual confirmation are pending. Further geometry adjustments to Chat List / Chat Screen header positioning should be based on a new in-app screenshot comparison, not inferred from the minimized-app overview alone.

## 23. WhatsApp-style wallpaper added to Chat Screen preview (2026-11-27)

- User requested a visible WhatsApp-like patterned background behind the Chat Screen Header's content area so the Header boundary and alignment can be judged against a non-white surface.
- Added `app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chat/ChatWallpaper.kt`.
- `ChatWallpaper` draws a subtle, low-contrast doodle pattern with Compose Canvas over a warm off-white base (`#F7F2EA`); no external image, network request or new dependency is used.
- Integrated the wallpaper only into the blank content area of `MessagingChatPreviewScreen` in `MessagingScreens.kt`. The ChatHeader itself remains white and unchanged. The actual `MessagingChatScreen` route, messaging logic and backend behavior are untouched.
- Commits:
  - `cd5d89a9b7756c1b4d7a0f8de216750f30c7deff` — add ChatWallpaper component.
  - `fe84585eeb18d9ab6a6bae4468c8b30f21f15e0f` — integrate wallpaper into sample preview route.
- Supabase project was checked before changes and was `ACTIVE_HEALTHY` (PostgreSQL 17.11.0.019). No Supabase/database/billing changes were made.
- CodeAssist Pull, Build and visual verification are pending user confirmation.

## 24. Chat List and Chat Screen headers unified at 56dp (2026-11-27)

- User confirmed the desired outcome: both the Chat List Header and Chat Screen Header should be taller than 48dp, with their shared top/bottom boundaries and vertical centerline aligned when navigating between screens.
- Updated only the root Row height in both header components from 48dp to 56dp:
  - `chat/ChatHeader.kt` — 56dp.
  - `chatlist/ChatListHeader.kt` — 56dp.
- Existing internal horizontal padding and item dimensions/typography were retained. Both layouts use `Alignment.CenterVertically`; the ChatHeader overflow menu's existing 28dp width and end padding 4dp place its center at the same 18dp trailing offset as the Chat List menu (12dp width with 12dp end padding). No avatar, call icon, back icon, text size or menu size was changed.
- Commits:
  - `e2d181a651abb534eb40bb826a69430a64891493` — ChatHeader 56dp.
  - `64da0723d12cab2dfec0cc9cfdcb86deb1795ee6` — ChatListHeader 56dp.
- Supabase project `axklmzuepqcbxsbxvtdn` was verified `ACTIVE_HEALTHY` (PostgreSQL 17.11.0.019) before the UI-only change. No database, auth, storage, migration, billing or backend changes were made.
- CodeAssist Pull/Build and visual verification remain pending user confirmation. Compare the two screens at the same device density and app content origin; confirm header height, vertical centerline and right-side overflow alignment before marking accepted.

## 25. Chat List Header-to-Search spacing refinement (2026-11-27)

- Compared the current Chat List layout against the user's WhatsApp screenshots. The explicit 8dp Spacer between `ChatListHeader()` and `ChatListSearchBar()` was creating an unnecessary vertical gap.
- Removed only that 8dp Spacer in `app/src/main/kotlin/com.teddy.bpositive/ui/screens/MessagingScreens.kt`, placing the search bar immediately after the 56dp header.
- Preserved the search bar's 46dp height, horizontal 9dp inset, internal icon/text spacing, and the existing 8dp gap below the search bar before the conversation list.
- Chat Screen Header and both header heights remain unchanged at 56dp. No other UI component, navigation, data flow or backend code was modified.
- Source commit: `f546e928f424fed014a7913145c280772df2a955`.
- Supabase project was checked before this UI-only change and was `ACTIVE_HEALTHY` (PostgreSQL 17.11.0.019). No Supabase/database/billing changes were made.
- CodeAssist Pull/Build and screenshot comparison are pending user confirmation.


## 26. Chat Screen Header horizontal spacing refinement (2026-11-27)

- Compared the user's latest WhatsApp reference and Teddy-WebApp Chat Screen screenshots at the same 720x1600 image dimensions.
- Updated only `app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chat/ChatHeader.kt`:
  - Increased the leading gap before the 42dp avatar from 2dp to 8dp; the Back IconButton itself, its position, size and ripple feedback are unchanged.
  - Reduced the contact-name start padding from 10dp to 6dp so the name shifts only 2dp while the avatar shifts 6dp, approximating the reference alignment.
  - Added 10dp between Video Call and Audio Call IconButtons.
  - Added 8dp between Audio Call and the overflow menu. The overflow IconButton size (28dp), trailing inset and right edge remain unchanged.
- Preserved the 56dp header height, 40dp Back/Video/Audio IconButtons, 42dp avatar size, name typography, callbacks, and all navigation/backend behavior.
- Source commit: `ef1f20915b44ed90b701296858eb04afa249e539`.
- Supabase project `axklmzuepqcbxsbxvtdn` was verified `ACTIVE_HEALTHY` (PostgreSQL 17.11.0.019) before this UI-only change. No database, migration, auth, storage, Edge Function or billing changes were made.
- User must Pull latest `main`, Build in CodeAssist, and inspect the Chat Screen header. Build success and visual acceptance are pending explicit user confirmation.


## 27. Chat Screen Header micro-spacing refinement (2026-11-27)

- User confirmed the previous CodeAssist build completed successfully.
- Re-verified repository `teddypro1/Teddy-WebApp` on `main` and Supabase project `axklmzuepqcbxsbxvtdn` (`ACTIVE_HEALTHY`, PostgreSQL 17.11.0.019) before changes.
- Updated only `app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chat/ChatHeader.kt`:
  - Increased avatar-to-contact-name start padding from 6dp to 9dp (+3dp).
  - Increased Video Call-to-Audio Call spacer from 10dp to 11dp (+1dp).
  - Increased Audio Call-to-overflow-menu spacer from 8dp to 9dp (+1dp).
- Preserved Back Button, avatar size and position, name end padding (4dp), 40dp Video/Audio IconButtons, 28dp overflow IconButton, 56dp header height, ripple feedback, callbacks and all backend behavior.
- Source commit: `d55f6495885df9a9e9900826abcbf91f13f2c83e`.
- No Supabase/database/migration/auth/storage/Edge Function/billing changes.
- Awaiting user Pull + CodeAssist Build and visual confirmation; do not mark this build successful until user confirms.


## 28. Chat Screen overflow-menu ripple size alignment (2026-11-27)

- User requested that the three-dot overflow menu's ripple match the Back Button ripple while leaving the menu icon, its visual position, row spacing and menu action unchanged.
- Re-verified GitHub `main` and Supabase project `axklmzuepqcbxsbxvtdn` (`ACTIVE_HEALTHY`) before the UI-only change.
- Updated only `app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chat/ChatHeader.kt`:
  - Kept the overflow menu's outer layout slot at 28dp, preserving its position, trailing alignment and the 9dp Audio-to-menu spacing.
  - Centered a `Modifier.requiredSize(40.dp)` IconButton inside that 28dp slot so its ripple/touch-feedback size matches the Back Button's 40dp IconButton.
  - Kept `ChatHeaderMoreIcon()` Canvas at 24dp; icon geometry, color, callback and behavior are unchanged.
- Source commit: `e41c72dbe9917824ef28dcc080d297dc040a7373`.
- No Supabase/database/migration/auth/storage/Edge Function/billing changes.
- Awaiting user Pull + CodeAssist Build and visual confirmation. Do not mark the build successful until the user confirms.


## 29. Chat Screen overflow-menu horizontal alignment (2026-11-27)

- User confirmed the previous ripple-size build completed successfully and reported that the 40dp overflow ripple is partly clipped at the right edge; also noted the three-dot icon sits farther right than in the WhatsApp reference screenshot.
- Re-verified GitHub `main` source and Supabase project `axklmzuepqcbxsbxvtdn` (`ACTIVE_HEALTHY`) before editing.
- Updated only `app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chat/ChatHeader.kt`:
  - Added `.offset(x = (-2).dp)` to the existing 28dp overflow-menu container.
  - This shifts the three-dot icon and its 40dp ripple/touch target together 2dp left, improving right-edge clearance and moving the icon toward the WhatsApp reference position.
  - Preserves the 28dp Row allocation, 9dp Audio-to-menu spacer, 40dp ripple IconButton, 24dp menu icon drawing, callback, right-side parent padding and all other header elements.
- Source commit: `a84f4d5a1432d2afb4f442c64d54486eb12745ac`.
- No Supabase/database/migration/auth/storage/Edge Function/billing changes.
- Awaiting user Pull + CodeAssist Build and visual confirmation; do not mark this build successful until user confirms.


## 30. Chat List and Chat Screen overflow-menu right alignment (2026-11-27)

- User confirmed the prior Chat Screen overflow-menu alignment build completed successfully.
- Re-verified GitHub `main`, current ChatListHeader.kt and ChatHeader.kt sources, and Supabase project `axklmzuepqcbxsbxvtdn` (`ACTIVE_HEALTHY`) before changes.
- Updated two UI source files:
  - `app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chatlist/ChatListHeader.kt`: shifted the static three-dot Column 2dp right using `.offset(x = 2.dp)`. Current source shows this Chat List menu as decorative dots, not a clickable IconButton; no menu action or ripple was added.
  - `app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chat/ChatHeader.kt`: changed the overflow container offset from -2dp to -1dp, moving the three-dot icon and 40dp ripple/touch target net 1dp right from its prior position.
- Preserved menu drawing size, Chat Screen 40dp ripple target, Chat Screen 9dp Audio-to-menu spacer, parent layout allocations, all other header positions, callbacks and backend behavior.
- Chat List source commit: `1031a14a8359b976111050b11f97f3ae70f44e28`.
- Chat Screen source commit: `37ddf56e882f3b2cd267dea8c153ad9ed90c8511`.
- No Supabase/database/migration/auth/storage/Edge Function/billing changes.
- Awaiting user Pull + CodeAssist Build and visual confirmation; do not mark this build successful until user confirms.



## 31. Chat List ও Chat Screen overflow menu exact horizontal alignment (2026-11-27)

- User confirmed that the Chat List and Chat Screen three-dot icons should share the same horizontal center position.
- Pre-change live source geometry was compared using the actual Row end padding, menu-slot width and X offset:
  - Chat List: Row end padding 12dp, menu slot width 12dp, previous offset +2dp. Its icon center was 16dp from the right edge of the Row content.
  - Chat Screen: Row end padding 4dp, menu slot width 28dp, offset -1dp. Its icon center was 19dp from the right edge of the Row content.
- Changed only app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chatlist/ChatListHeader.kt: menu Column offset from +2dp to -1dp. This shifts the Chat List dots 3dp left and places their center 19dp from the Row content's right edge, matching the Chat Screen menu center.
- Chat Screen ChatHeader.kt remains unchanged at offset -1dp. The 40dp Chat Screen ripple/touch target, 24dp icon drawing, menu slot dimensions, header heights, other spacing and all callbacks remain unchanged. Chat List dots remain decorative and do not gain a click action or ripple.
- Source commit: 1cf58046e9359616398cbf07abe87db720297713.
- Supabase project axklmzuepqcbxsbxvtdn was checked before the change and remained ACTIVE_HEALTHY (PostgreSQL 17.11.0.019). No database, migration, auth, storage, Edge Function or billing changes were made.
- Pull latest main in CodeAssist and verify the two headers on-device. Build and visual acceptance remain pending explicit user confirmation.


## 32. Both chat overflow menus shifted 2dp left (2026-11-27)

- User requested moving the three-dot menu 2dp left on both Chat List and Chat Screen while retaining their matched horizontal alignment.
- Updated both source files from offset -1dp to offset -3dp:
  - app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chatlist/ChatListHeader.kt
  - app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chat/ChatHeader.kt
- This moves both visible three-dot icons 2dp left together, preserving their previously aligned horizontal centers. Chat Screen's 40dp ripple/touch target moves with its icon; the Chat List dots remain decorative without click/ripple behavior.
- Source commits: Chat List 575ae65c67de4c9460d8df0e814aee87daa32fc7; Chat Screen 9300e2bb6516e14120983c8d6406e88072149d7a.
- Supabase was verified ACTIVE_HEALTHY before the source changes. No database, migration, auth, storage, Edge Function or billing changes were made.
- Build and visual confirmation are pending user Pull/Build and device inspection.

## 33. Both chat overflow menus shifted a further 1dp left (2026-11-27)

- User requested moving both Chat List and Chat Screen three-dot menus a further 1dp left.
- Changed both offsets from -3dp to -4dp:
  - `app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chatlist/ChatListHeader.kt`
  - `app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chat/ChatHeader.kt`
- Both menus move left by the same additional 1dp, preserving their relative horizontal alignment. Chat Screen's 40dp ripple/touch target moves with its icon; Chat List dots remain decorative with no click/ripple behavior.
- Source commits: Chat List `ef779559625e5e57dad1c1f1e55bd0a0d339f63d`; Chat Screen `6e38c047b2975bce2b83bc164390b71c27a93e39`.
- Supabase project was verified `ACTIVE_HEALTHY` before the changes. No database, migration, auth, storage, Edge Function or billing changes were made.
- Pull latest `main`, Build in CodeAssist and inspect both headers. Build and visual acceptance remain pending explicit user confirmation.

## 34. ChatDateSeparator integrated into the in-app Chat Screen preview (2026-11-27)

- User clarified that the current Kotlin files/components are UI-first prototypes: visible UI may later change with time/state and may have functionality that will be implemented when backend work is added. Do not treat every current UI element as a finished static product behavior.
- Integrated the existing `ChatDateSeparator.kt` into the actual in-app `MessagingChatPreviewScreen` in `MessagingScreens.kt`, directly above the wallpaper-backed message area.
- The preview currently displays a centered `Today` date pill at the top of the chat content area so the component can be inspected on-device. This is a temporary UI placeholder, not a live date calculation or message-date grouping implementation.
- Later, when the message timeline/backend behavior is implemented, the parent Chat Screen will supply the appropriate date label and render separators dynamically between date groups. The component itself remains responsible only for rendering the supplied label.
- No message repository, realtime subscription, database schema, migration, authentication, storage, Edge Function or billing behavior was changed.
- Supabase project `axklmzuepqcbxsbxvtdn` was verified `ACTIVE_HEALTHY` before this UI-only source change.
- CodeAssist Pull/Build and device visual confirmation remain pending user confirmation.

## 35. ChatEncryptionNotice created and integrated into the Chat Screen preview (2026-11-27)

- User confirmed the CodeAssist Build after the ChatDateSeparator preview integration completed successfully; proceeded to the next planned Chat Screen component.
- Added `app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chat/ChatEncryptionNotice.kt`.
- The component renders a compact warm-tinted notice card with a custom Canvas lock icon, explanatory text and a green “Learn more” action. The callback is exposed as `onLearnMore` for later navigation/implementation.
- Integrated the notice immediately below the temporary “Today” date separator in `MessagingChatPreviewScreen` within `MessagingScreens.kt`.
- Important security accuracy: the current app uses transport/storage protection, but does **not** currently implement end-to-end encryption (E2EE). Therefore, the notice deliberately says “Messages are protected in transit and at rest.” It does not claim E2EE. The Learn more callback is currently a UI hook with no destination wired yet.
- This remains a UI-first prototype. The copy, visibility and Learn more destination can be made state/data-driven and finalized alongside future messaging security work.
- Supabase project `axklmzuepqcbxsbxvtdn` was checked before changes and reported `ACTIVE_HEALTHY` (PostgreSQL 17.11.0.019). No database, migration, RLS, auth, storage, Realtime, Edge Function or billing changes were made.
- Source commits:
  - `9240a80d5605e62daf2da641b68df62182ed0dd8` — create ChatEncryptionNotice.
  - `72da6a93c0c9fe0472c7899fdf1acc9b05b05289` — integrate notice into Chat Screen preview.
- CodeAssist Pull, Build and device visual verification are pending user confirmation. Do not mark this Build successful until the user confirms.

## 36. ChatEncryptionNotice visual correction (2026-11-27)

- User reviewed the first device Build and supplied a WhatsApp-style reference screenshot. The first implementation was visually incorrect because it placed the notice copy and “Learn more” on separate centered lines.
- Corrected `ChatEncryptionNotice.kt`:
  - The explanatory copy and “Learn more” now form one continuous annotated text block.
  - The complete text block is center-aligned and wraps naturally within the notice card.
  - “Learn more” remains bold and green, inline at the end of the sentence.
  - The lock icon remains at the leading edge of the text block.
  - Adjusted horizontal card inset to 18dp to provide a wider text area closer to the reference.
- Security wording remains accurate: “Messages are protected in transit and at rest.” The screenshot's E2EE claim was not copied because E2EE is not currently implemented in this app.
- Source commit: `6603ceb28895f36bc00c5e768b0dcf6b9e5b4187`.
- Documentation updated after verifying the current source and Supabase project state (`ACTIVE_HEALTHY`). No backend/database changes.
- CodeAssist Pull, Build and visual verification are pending user confirmation.
- Follow-up source hygiene: restored the Preview container's explicit background and standard `Modifier` chain; commit `283c89f7280bccac83929b24b0752a70cacac88b`.

## 37. ChatEncryptionNotice duplicate import build fix (2026-11-27)

- User reported a CodeAssist Build failure with two Kotlin errors: conflicting import for `androidx.compose.ui.Modifier` at lines 16 and 19.
- Verified the live `main` source and found the same import declared twice. This was introduced by the previous Preview modifier cleanup.
- Removed only the duplicate import; no UI/layout/behavior code was changed.
- Source fix commit: `067e75b49f75de772397478370ba1316d99b98a2`.
- Supabase was checked before the fix and remains `ACTIVE_HEALTHY`; no backend/database changes.
- The user must Pull the latest `main` and rerun Build. Do not mark the Build successful until user confirmation.


## 38. ChatMessageArea structural file added (2026-11-29)

- Added `app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chat/ChatMessageArea.kt` to the Chat Screen component directory.
- This is deliberately a structural placeholder only: it exposes a `ChatMessageArea(modifier)` composable, a basic Preview, and an empty full-size Box. No message bubbles, sample messages, scroll behavior, timestamp/status UI or data handling has been designed or implemented yet.
- The next step is to review the user's visual reference and then implement the component's UI in a separate change-set. Keep the component UI-only; message data and dynamic states will be connected at the appropriate later stage.
- The file is not yet integrated into `MessagingChatPreviewScreen` or the live messaging route.
- Source commit: `cdd6ecfe6cdc89b2801478696c6f3372fb190bdf`.
- Supabase project `axklmzuepqcbxsbxvtdn` was checked before the source change and reported `ACTIVE_HEALTHY` (PostgreSQL 17.11.0.019). No database, migration, RLS, auth, storage, Realtime, Edge Function or billing changes were made.
- CodeAssist Pull/Build and visual verification are pending user confirmation. Do not mark the Build successful until the user explicitly confirms.

## 39. ChatMessageArea WhatsApp-style UI implemented and preview-integrated (2026-11-29)

- Implemented the first visual version of `ChatMessageArea.kt` using the user's supplied WhatsApp conversation screenshot as the reference.
- Added a scrollable sample conversation timeline with incoming white bubbles, outgoing light-green bubbles, centered date separators, compact timestamps, outgoing blue double ticks, a quoted/reply message treatment and sample emoji reactions.
- Added static sample messages across multiple date groups to make the visual layout reviewable in CodeAssist and the in-app preview. These are UI placeholders only; they are not fetched from Supabase and do not represent real conversation data or live delivery/read states.
- Integrated `ChatMessageArea` into `MessagingChatPreviewScreen` over the existing `ChatWallpaper`. The earlier standalone static date/encryption notice preview stack was replaced by the message timeline for this reference-matching pass. `ChatEncryptionNotice.kt` remains in the project; this integration does not delete the component.
- The Message Composer remains a separate upcoming component and is intentionally not part of `ChatMessageArea.kt`.
- Kept the implementation UI-only: no repository, authentication, Supabase, Realtime, RLS, database schema, migration, storage, Edge Function or billing changes.
- Source commits:
  - `3d2ccd941bd952f8fd65cd6d88df3999f76c10aa` — implement ChatMessageArea.
  - `202d388b91117a5c8f33651bf1a62b90b6f32af1` — integrate it into the Chat Screen preview.
  - `dec45f0f5db79f0d5a2d4beb7484e777849d3a44` and `0f3801c2743540580c6c08a6b2525b2eb289df36` — refine reply quote accent layout.
- CodeAssist Pull/Build and on-device visual verification are pending user confirmation. Do not mark the Build successful until the user explicitly confirms.

## 40. ChatMessageArea WhatsApp bubble geometry refinement (2026-11-29)

- User compared the first app Build with the WhatsApp reference and identified four primary visual issues: bubbles had excessive fixed width/empty trailing space, timestamps and ticks sat too high, short incoming messages had oversized cards, and message tails were missing.
- Updated `ChatMessageArea.kt` to remove the fixed `fillMaxWidth(0.88f)` bubble sizing. Each bubble now wraps its content naturally while respecting an 88% maximum conversation width, so short messages can remain compact and long messages can wrap.
- Reworked the message content row so the timestamp and outgoing double ticks align to the text's lower baseline/edge rather than appearing vertically centered too high.
- Added a custom Compose `Shape` that draws an integrated top-left incoming tail and top-right outgoing tail as part of the bubble outline.
- Reduced bubble padding and tightened message spacing to bring short-message card dimensions closer to the supplied WhatsApp reference.
- Added the missing initial `June 23, 2026` date separator visible in the reference screenshot.
- Kept reply quote, reactions, sample conversation content, wallpaper and date separator UI-only. No backend, repository, Supabase, database, migration, RLS, auth, Realtime, storage, Edge Function or billing changes.
- Source commit: `35109bc554a5fb6cd353ae9f7361649198d40d1e`.
- CodeAssist Pull/Build and device visual verification are pending user confirmation. Do not mark the Build successful until the user explicitly confirms.

## 41. ChatMessageArea tail and timestamp second refinement (2026-11-29)

- User confirmed the previous Build but rejected the first custom tail geometry and reported that timestamp placement still did not match the WhatsApp reference.
- Removed the previous custom outline path that altered the whole bubble silhouette. The bubble now uses a conventional rounded rectangle, with a separate small curved Canvas flap extending from the appropriate upper outer corner: incoming at top-left, outgoing at top-right.
- Replaced the separate text/time horizontal Row with Compose inline text content. Timestamp and optional double ticks now occupy an inline placeholder appended to the message text, so the metadata follows the final text line and naturally moves to the next line when there is insufficient room, matching WhatsApp's inline/bottom-edge behavior more closely.
- Retained content-wrapping bubble width and sample timeline. No backend or Supabase changes.
- Source commits:
  - `38a4d178b8e3605f62f6126b5fabf4fd43b5bc86` — revised bubble tails and inline metadata.
  - `c7968bfd52bed58ccce35de1b540b276293220a4` — corrected Compose imports.
- This source update has not yet been pulled, built or visually confirmed by the user. Do not mark its Build successful until the user confirms.


## 42. ChatMessageArea bubble-tail and timestamp refinement (2026-11-30)

- User supplied an on-device screenshot and confirmed the previous CodeAssist Build completed successfully, while identifying remaining visual defects: tail geometry, timestamp alignment/placement, clipped bubble content and other small spacing differences.
- Refined only `ChatMessageArea.kt`: replaced the oversized detached-looking Canvas flap with a smaller overlapping curved tail at the correct top outer corner; changed inline timestamp placeholder width from fixed values to a width based on the actual time string and optional outgoing ticks; increased the inline slot height and aligned its contents centrally; removed the extra trailing text space before metadata.
- Preserved the existing preview timeline, all messages/date separators, quote/reaction UI, colors, overall component structure and data behavior. No repository/data/backend/Supabase/schema/auth/Realtime/storage changes.
- Source commit: `f766e8586394c41a9e1222f78f11819dc4e64496`.
- User-confirmed successful Build applies to the immediately preceding implementation; this new refinement still requires Pull, Build and fresh device screenshot review. Do not mark this commit's Build as successful until the user confirms.


## 43. ChatMessageArea timestamp anchoring and integrated bubble tail (2026-11-30; CodeAssist Build pending)

- User supplied a second device screenshot and identified that the timestamp was incorrectly appended directly after the final message words; the desired position is the bubble's bottom-right for both short and multiline messages. The screenshot also showed the tail remained absent/unclear and metadata clipping/spacing still needed correction.
- Reworked only `ChatMessageArea.kt`:
  - Removed the timestamp from the message's inline text content. Message text and timestamp are now separate layout elements; the timestamp row is aligned to the bottom-end of the bubble and no longer consumes or clips the final text line.
  - Replaced the detached Canvas tail with a single `GenericShape` silhouette that includes the incoming/outgoing tail in the bubble's own outline.
  - Preserved the preview timeline, date separators, quoted message, reactions, message text, colors and existing screen/component structure.
- Source commits:
  - `7c30608e50ce7b7cae82d7f75955b0c97ee8c454` — timestamp anchored to bottom-right and bubble silhouette rebuilt.
  - `8d5b97dc8dcca3518c206ccee04589b7ad4d2cfd` — removed obsolete inline timestamp/Canvas imports.
  - `2658cfe91ace44389ed775f105148a9c8148d444` — cleaned remaining obsolete imports.
- UI-only change. No backend, Supabase, database, schema, authentication, storage or Realtime changes.
- The user has not yet pulled or built these commits. Build and device visual verification are pending; do not claim compile success or pixel-perfect match until confirmed.


## 44. Chat bubble shape density compile fix (2026-11-30; CodeAssist Build pending)

- User reported a Kotlin compilation failure in `ChatMessageArea.kt`: `Dp.toPx()` was called where no Compose `Density` receiver was available inside the `GenericShape` path builder.
- Fixed by reading `LocalDensity.current` in the composable shape factory and converting all dp dimensions to pixel floats inside `with(density) { ... }` before entering the path-builder lambda. The path now uses only those precomputed pixel values.
- Added the required `Shape` and `LocalDensity` imports. No unrelated UI, data, backend or project structure changes.
- Commits:
  - `220c225def75636caa190bb11d1600778d14ea0a` — initial Density-aware conversion.
  - `8bc51232234d83abb6c1182a33c238f8af2e4229` — completed path coordinate conversion.
  - `e825c3560e0ca527dbae1d6b66e06284a39fcf52` — corrected precomputed dp-to-pixel constants.
- Build has not yet been rerun by the user; compilation and visual verification remain pending.


## 45. Chat bubble shape syntax fix (2026-11-30; CodeAssist Build pending)

- User reported a Kotlin syntax error at `ChatMessageAreaPreview`: `private` was interpreted as being inside a local function and the parser expected a closing brace.
- Root cause: the `GenericShape { ... }` lambda had its closing brace, but the enclosing `chatBubbleShape` function did not. Added the missing function-closing brace, keeping the path builder closure distinct.
- File: `app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chat/ChatMessageArea.kt`.
- Commit: `bd34a0fbe40678d2d4435d24d650c9d550bbbbb2`.
- No other code or behavior changed. Build must be rerun; compilation is not yet verified.

## 46. ChatMessageArea bubble width and timestamp layout correction (2026-11-30; CodeAssist Build pending)

- User requested correction of the remaining code-level defects before opening Preview. Review of current main identified the main width regression: the timestamp row used Modifier.fillMaxWidth(), forcing short message bubbles to expand to the available maximum width.
- Removed the full-width timestamp row. Replaced it with a content-sized inline metadata placeholder appended to the message text. Placeholder width is calculated from the actual time string and whether outgoing double ticks are shown; it has a fixed 14sp height and TextBottom alignment. This lets short messages keep compact content-based width and lets metadata follow the final text line / wrap when needed without clipping the text.
- Retained the maximum bubble width constraint (88% of available message area) for long messages.
- Rebuilt the incoming top-left and outgoing top-right tail as smooth curved sections in the same GenericShape silhouette, rather than separate overlaid graphics. All dp-to-pixel dimensions are captured using LocalDensity.current before constructing the path builder.
- Restored the reply quote accent bar's 38dp height after review found its height was missing in the current source.
- Preserved preview message content, date separators, reactions, reply quote, colors, and UI-only architecture. No backend, Supabase, database, auth, RLS, Realtime, storage, Edge Function, migration or billing changes.
- Source commits:
  - cfd507432c42baf2ef4a0f6e53068f80737e4be6 — content-sized inline metadata and bubble-width correction.
  - 53335b28815695c33063247524b2032ee956b52b — shape density and reply accent sizing correction.
- CodeAssist Pull/Build and device Preview verification are pending. Do not mark the Build successful until the user explicitly confirms.

## 46. ChatMessageArea bubble width and timestamp layout correction (2026-11-30; CodeAssist Build pending)

- User requested correction of the remaining code-level defects before opening Preview. Review of current main identified the main width regression: the timestamp row used Modifier.fillMaxWidth(), forcing short message bubbles to expand to the available maximum width.
- Removed the full-width timestamp row. Replaced it with a content-sized inline metadata placeholder appended to the message text. Placeholder width is calculated from the actual time string and whether outgoing double ticks are shown; it has a fixed 14sp height and TextBottom alignment. This lets short messages keep compact content-based width and lets metadata follow the final text line / wrap when needed without clipping the text.
- Retained the maximum bubble width constraint (88% of available message area) for long messages.
- Rebuilt the incoming top-left and outgoing top-right tail as smooth curved sections in the same GenericShape silhouette, rather than separate overlaid graphics. All dp-to-pixel dimensions are captured using LocalDensity.current before constructing the path builder.
- Restored the reply quote accent bar's 38dp height after review found its height was missing in the current source.
- Preserved preview message content, date separators, reactions, reply quote, colors, and UI-only architecture. No backend, Supabase, database, auth, RLS, Realtime, storage, Edge Function, migration or billing changes.
- Source commits:
  - cfd507432c42baf2ef4a0f6e53068f80737e4be6 — content-sized inline metadata and bubble-width correction.
  - 53335b28815695c33063247524b2032ee956b52b — shape density and reply accent sizing correction.
- CodeAssist Pull/Build and device Preview verification are pending. Do not mark the Build successful until the user explicitly confirms.

## 47. Build 46 confirmed and message-group tail behavior requirement (2026-11-30)

- User explicitly confirmed: "Successfully Build Completed!" for the latest ChatMessageArea bubble-width, inline timestamp and curved-tail source update.
- Build 46 is therefore marked successful based on user confirmation.
- User clarified an important future UI/data-driven behavior: tails belong only to the first bubble in a consecutive message group. A single incoming message shows a top-left tail; when the same sender has two or more consecutive messages, only the first bubble has the tail and subsequent bubbles do not. Outgoing groups follow the mirrored rule with the tail at the top-right of the first bubble only.
- This must be modeled as message-group presentation state (e.g. group boundary / whether the message starts a consecutive sender group), not as a permanent property of every incoming/outgoing bubble. When backend/message data is connected later, grouping should be derived from adjacent message sender identity and relevant grouping boundaries such as direction/sender changes. UI should accept a tail/group-position parameter rather than embed assumptions into message content.
- Current preview still uses static sample data; this grouping rule is a requirement for the next ChatMessageArea refinement. Do not claim it is implemented yet.
- No source code or Supabase changes in this documentation-only update.


## 43. Sample Chat Preview message visibility fix (2026-11-30)

- User confirmed the empty screen was the UI-only sample Chat Preview opened from a Chat List row, not the backend chat route.
- Verified `ChatMessageArea.kt` contains a populated static `previewTimeline`; the sample route calls `ChatMessageArea` above `ChatWallpaper`.
- Made the message list explicitly render above the wallpaper using `zIndex(1f)` and made the wallpaper use `matchParentSize()` in the parent Box, removing any ambiguity in overlay sizing/layering.
- Removed duplicate `LocalDensity` import and corrected the stale preview-route comment.
- No backend, Supabase, database, or messaging logic changed. Build status remains pending user confirmation.


## 48. Sample Chat Preview timeline rendering isolation (2026-11-30)

- User confirmed the sample Chat Screen displays its Chat Header and wallpaper, but no date separator or message bubbles appear in the message area.
- Re-checked the latest main source: the static previewTimeline contains multiple date and message entries, MessagingChatPreviewScreen calls ChatMessageArea in a weighted Box, and the wallpaper is drawn before the message area.
- Since the whole timeline (including the first date separator) was invisible, changed only the UI-only preview list container in ChatMessageArea.kt from LazyColumn to a regular vertically scrollable Column. The sample timeline is small and static, so lazy composition is unnecessary here; this isolates the issue from LazyColumn item composition while retaining scrolling and the same entry order/spacing.
- No message data, bubble visuals, backend chat screen, Supabase, database, or messaging behavior was changed.
- Source commit: 4f34c3e2eed673e84024cab0ab18848f471f6c31.
- CodeAssist Pull/Build and on-device visibility verification are pending. Do not mark the Build successful until the user explicitly confirms.

## 49. Restore ChatMessageArea to last confirmed Build 46 list implementation (2026-11-30)

- User reported that the sample Chat Screen still showed the header and wallpaper but no message bubbles after the scrollable Column experiment.
- Restored the sample timeline container in ChatMessageArea.kt from a regular vertically scrollable Column to the LazyColumn/items implementation present at the last user-confirmed Build 46 checkpoint (commit e4b6452b891474c6548b8999c64e93523cd6bd32).
- Kept the later duplicate-import cleanup and the message-area zIndex(1f) layering adjustment; did not roll back unrelated Chat Screen, Chat List, or project files.
- Kept the same previewTimeline data, date separators, bubble composables, spacing, padding, and scroll behavior.
- Source commit: 8a00671aa7746aa9280b084ee7ed7354b1572938.
- No Supabase, backend, database, or unrelated UI changes.
- CodeAssist Pull/Build and on-device verification are pending user confirmation. This is a rollback of the unsuccessful list-container experiment, not a claim that the missing-bubble issue is fixed.


## 50. Restore sample Chat Screen rendering layout to Build 46 baseline (2026-11-30)

- User requested continuing from the current main commit and restoring the sample chat messages' previous visible layout.
- Restored only the two sample Chat Screen UI files to their exact Build 46 versions: ChatMessageArea.kt and MessagingScreens.kt.
- This removes the later zIndex layering change and restores the wallpaper's original fillMaxSize sizing; the LazyColumn timeline, sample messages, bubble styling, and date separators remain as they were at the Build 46 checkpoint.
- No other UI files, backend code, Supabase configuration, or database migrations were changed.
- Source baseline: e4b6452b891474c6548b8999c64e93523cd6bd32.
- CodeAssist Pull and Build plus on-device visibility verification are pending. This commit is not marked as a successful Build until the user confirms.


## 51. Simplify sample chat messages to standard cards for visibility diagnosis (2026-11-30)

- After the Build 50 rollback was successfully built, the user confirmed that the sample messages still did not appear.
- Replaced only the custom message bubble rendering in ChatMessageArea.kt with basic Material 3 Cards containing the message text and time; incoming and outgoing cards use simple contrasting background colors and start/end alignment.
- Removed custom bubble tails, inline metadata composition, quote previews, reactions, and custom shape drawing from this diagnostic UI. Kept the existing sample timeline entries, date separator entries, LazyColumn, and scrolling behavior.
- No other UI files, backend code, Supabase configuration, or database migrations were changed.
- CodeAssist Pull/Build and on-device visibility verification are pending user confirmation. This is a diagnostic simplification, not a confirmed fix.


## 52. Rebuild ChatMessageArea from a single centered WhatsApp-style bubble (2026-11-30)

- User confirmed the simple Material 3 message Cards are now visible in the Chat Screen.
- Started the message-area UI again from a minimal baseline: removed the sample timeline, all other sample messages, date separators, and the diagnostic Card implementation from ChatMessageArea.kt.
- ChatMessageArea now centers exactly one incoming-style message bubble in its available area. The bubble is drawn directly with a Compose Path in drawBehind (rounded rectangular body with a top-left tail), with one sample text and timestamp.
- Kept ChatWallpaper only in the Preview composition as the existing background reference; no other UI file was changed.
- This is the first isolated custom-bubble rendering step. CodeAssist Pull/Build and on-device visibility verification are pending; do not mark the Build successful until the user explicitly confirms.


## 53. ChatMessageArea incoming tail calibration (2026-11-30; CodeAssist Preview pending)

- User confirmed the preceding single centered custom incoming bubble is visible in CodeAssist Live Preview and supplied a WhatsApp theme-preview screenshot as the new tail reference.
- Updated only the incoming bubble drawing in `app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chat/ChatMessageArea.kt`:
  - Replaced the previous oversized top-left tail (11dp wide / 21dp high) with a compact 4dp-wide, 9dp-high curve.
  - Rebuilt the connection as a cubic Bézier transition from the bubble's straight left edge to the top-left tip, with a vertical tangent at the body edge and a horizontal tangent at the top edge.
  - Reduced the bubble's start padding from 23dp to 12dp so the text inset remains proportionate to the narrower tail/body edge.
- Kept the sample message, timestamp, bubble color, 9dp corner radius, maximum width, centering, wallpaper, and all other screen files unchanged. No backend, Supabase, database, Realtime, auth, storage or billing changes.
- Source commit: `f65637565f2cb1691cca5f913cf30e5350d221e4`.
- The updated source was fetched again after commit and verified on `main`. The user must Pull and inspect `ChatMessageAreaPreview` in CodeAssist Live Preview; Build/device verification and visual acceptance of this tail refinement remain pending.


## 54. Incoming bubble tail size adjustment (2026-11-30; CodeAssist Preview pending)

- User confirmed the previous compact-tail revision built successfully and looked smooth in CodeAssist Live Preview, but the 4dp × 9dp tail appeared too small.
- Increased only the existing incoming tail dimensions in `ChatMessageArea.kt`: width 4dp → 6dp; height 9dp → 13dp. The same cubic Bézier shape and smooth top/left tangent transitions are retained.
- Kept start padding (12dp), bubble body/corners, text, timestamp, width, alignment, wallpaper and all other files unchanged.
- Commit: `7c074d74e7d1262f1b4be02f1f0d81b6832bd50f`.
- This is a new source revision. CodeAssist Pull, Build and Live Preview review are pending; do not mark this revision successful until user confirms.


## 55. Incoming bubble tail enlarged again (2026-11-30; CodeAssist Preview pending)

- User requested another small increase after reviewing the 6dp × 13dp tail.
- Changed only the incoming tail dimensions in `ChatMessageArea.kt`: width 6dp → 8dp; height 13dp → 16dp. Existing cubic Bézier shape and smooth edge transitions remain unchanged.
- Start padding (12dp), bubble body/corners, text, timestamp, width, alignment, wallpaper and all other files remain unchanged.
- Commit: `37be519e857970369951d2b9f57919d27e5ccba0`.
- CodeAssist Pull, Build and Live Preview review are pending. Do not mark this revision successful until the user confirms.


## 56. Incoming bubble tail enlarged after reference zoom review (2026-11-30; CodeAssist Preview pending)

- Re-examined the user's supplied WhatsApp theme-preview screenshot by zooming into the incoming bubble's upper-left corner. The reference shows a compact swept tail that blends into the straight left edge and top edge without a sharp triangular point.
- User requested another slight enlargement after the 8dp × 16dp iteration. Increased only tail dimensions in `ChatMessageArea.kt`: width 8dp → 10dp; height 16dp → 18dp. Retained the same cubic Bézier transition and curve controls.
- Start padding (12dp), bubble body/corners, text, timestamp, width, alignment, wallpaper and all other files remain unchanged.
- Source commit: `60a846d8a9b9c2c9275b217c7d3deedf0bfabdd3`.
- CodeAssist Pull, Build and Live Preview review are pending. Do not mark this revision successful until user confirms.


## 56. Incoming bubble tail lower edge straightened (2026-11-30; CodeAssist Preview pending)

- User requested that the lower bend/outer edge of the incoming bubble tail be straight instead of curved.
- In `ChatMessageArea.kt`, replaced the tail's cubic Bézier segment from `(tailWidth, tailHeight)` to `(0, 0)` with a straight `lineTo(0f, 0f)` segment. Tail dimensions remain 10dp × 18dp.
- All other bubble geometry, padding, text, timestamp, colors, alignment, wallpaper and other files remain unchanged.
- Commit: `c2f4f8f3523d0f0fb3f47bda30a2de1c1c52578b`.
- CodeAssist Pull, Build and Live Preview review are pending; user confirmation required.


## 57. Remove remaining curve at incoming tail base (2026-11-30; CodeAssist Preview pending)

- User reported a visible bend remained after the previous straight-line change.
- Re-inspected current source and found a remaining `quadraticTo` at the lower tail/body junction. Replaced that curve with a direct `lineTo(tailWidth, size.height)`, followed by the existing straight vertical tail edge and straight diagonal edge to the tip. The tail edges and base junction are now straight; the main bubble's top/right/bottom corner curves remain unchanged.
- Tail dimensions remain 10dp × 18dp. No other UI properties or files changed.
- Commit: `9213649455ef60a0c041e46d442c1dfecf5e2e55`.
- CodeAssist Pull, Build and Live Preview review pending user confirmation.


## ChatMessageArea — reduce incoming tail and restore text inset (2026-11-30; CodeAssist Build/Preview pending)

- User reported the incoming message text appeared too close to the bubble's left start after recent tail refinements.
- Compared the current source with the earlier 8dp × 16dp revision: start padding was unchanged at 12dp, while tail width/height had increased to 10dp × 18dp. This reduced the visible gap between the tail and text.
- Restored the tail to 8dp × 16dp. Kept start padding at 12dp and preserved all other bubble geometry, straight tail edges, timestamp layout and sample content.
- Source commit: `46c329027bb695b0bac253df9d21f8dc4a7fb9e4`.
- CodeAssist Pull, Build and Live Preview review are pending user confirmation. UI-only; no backend/Supabase changes.


## 58. Recreate the two-message WhatsApp theme preview (2026-11-30; CodeAssist Build pending)

- User re-uploaded the WhatsApp theme-preview screenshot. It shows a centered "Today" date chip, one incoming light-gray bubble on the left, and one outgoing light-green bubble on the right.
- Replaced the isolated single sample bubble in `ChatMessageArea.kt` with the two screenshot messages:
  - Incoming: "Swipe left or right to preview more themes 🎨✨", timestamp "4:34 PM", left/top tail.
  - Outgoing: "This will replace your existing default chat theme. Only you see your chat themes.", timestamp "4:34 PM", blue double-check marks, right/top tail.
- Added a centered "Today" chip and separated the two bubbles vertically. Bubble fills use #EDEDED and #D9FDD3; message/time/tick colors are separately defined.
- Only `ChatMessageArea.kt` is changed for this UI step. Existing `ChatWallpaper.kt`, Chat Screen structure, other UI files, backend, Supabase and database are untouched.
- Source commits: `b741c72de140c7b1f945f4415e4b3323c96be0ab` (initial two-bubble implementation), `051d2f2441361b268c405e0840784e3286cb04dd` (simplified left/right layout).
- Documentation commits are recorded in the project history. CodeAssist Pull/Build and Live Preview verification are pending. Do not claim the screenshot match is exact until the user reviews the pulled preview.


## 59. Fix CodeAssist Live Preview symbol resolution (2026-11-30; Build pending)

- User reported Live Preview could not interpret `ChatMessageArea.kt`: `Box` was reported as ambiguous and `Path()` as missing the required `path` argument.
- Added explicit import aliases `ComposeBox` and `ComposePath`, and updated the affected call sites. This makes the intended Compose UI symbols explicit to the CodeAssist preview resolver without changing the two-bubble UI layout or visuals.
- Source commit: `3820354aaeeeecd855f1bc923dbac279a93a92f4`.
- CodeAssist Pull, Build and Live Preview verification are pending. No successful Build is claimed.


## 60. Remove Box from ChatMessageArea preview after CodeAssist still rejected alias (2026-11-30; Build pending)

- User reported that CodeAssist still could not interpret `ComposeBox` in the Preview function, despite the import alias.
- Removed Box usage from `ChatMessageArea.kt` entirely. The date chip now uses `Text` with `background(RoundedCornerShape)`; the preview directly renders `ChatMessageArea` on a white background, avoiding a Box wrapper and wallpaper overlay in this isolated preview.
- Bubble shape still uses the Compose graphics Path alias for its tails. The message text, bubble colors, alignment, timestamps and tick marks are unchanged.
- Source commits: `2b4ccabeabdea93ecc471b29235a2a763f513a18` and `150d4dbb2bcc4afe3934950c7a8a38b8b3b2e301`.
- CodeAssist Pull/Build/Live Preview retest pending. Do not mark Build successful until user confirms.


## 61. Restore ChatMessageArea to the version before the latest Preview fix (2026-11-30)

- User confirmed they wanted to return to the state immediately before the latest Preview fix.
- Restored `ChatMessageArea.kt` content exactly from commit `2b4ccabeabdea93ecc471b29235a2a763f513a18`.
- Revert commit on `main`: `a36bf36137533322b416459408900e047acd897b`.
- This restores the Box-free Preview version as it existed at the selected commit. No other source files were rolled back.
- CodeAssist Pull and Build/Preview verification pending user confirmation.


## 62. Restore missing drawBehind import after rollback (2026-11-30; Build pending)

- User supplied CodeAssist compile errors showing `drawBehind` unresolved in `ChatMessageArea.kt`; the subsequent `toPx`, `size`, and `drawPath` errors were cascading from the unresolved drawing modifier/lambda receiver.
- Added the missing `import androidx.compose.ui.draw.drawBehind` only. Kept the selected pre-latest-preview-fix source structure and all bubble visuals unchanged.
- Source commit: `3b53c4a8fd529b170060db3f40754d2698b3b9f1`.
- CodeAssist Build/Preview verification pending user confirmation.


## 63. Reuse the SVG-matched incoming WhatsApp-style bubble tail (2026-12-03; CodeAssist Build pending)

- Reused the incoming tail geometry that was successfully built and visually approved in the separate Teddy-UI repository. The supplied HTML reference defines an 8×13 SVG path; the Compose shape preserves its cubic Bézier curve and traces it into one continuous silhouette.
- Added `IncomingMessageBubbleShape.kt` with defaults of 8dp tail width, 13dp tail height and 12dp body corner radius.
- Applied the shape to incoming messages in both the isolated `ChatMessageArea` theme preview and the active `MessagingChatScreen` message list. Outgoing bubble rendering was intentionally left unchanged.
- Increased incoming content start padding by the 8dp tail width (preview 19dp; live chat 21dp) to preserve the previous text inset relative to the bubble body. Existing message data, realtime subscription, send flow, timestamps and backend behavior were not changed.
- Source commits: `1fdcc5dc7f42f14ae255aa40185272e7a36d85ab` (shape), `ad4320f6fa4bc5a4f351b17c69a485e4bc20be97` (theme preview), `0a3707e2f55b62c213f75cf18714cf1286a619a8` (active chat screen).
- CodeAssist Pull, Build and Live Preview/device visual verification are pending user confirmation. Do not mark this revision successful until the user confirms.


## 64. Port the complete Teddy-UI incoming-bubble behavior into Teddy-WebApp (2026-12-03; Build pending)

- Reviewed Teddy-UI `IncomingMessageBubble.kt` and confirmed that it is the repository's only reusable message-bubble UI component; Teddy-UI does not define an outgoing bubble component.
- Added `IncomingMessageBubble.kt` in Teddy-WebApp, preserving adaptive width breakpoints (0.88 / 0.72 / 0.60 / 0.52), 14sp message text with 16sp line height, 11sp timestamp, final-line fit measurement, 4dp gap, and 2dp inline timestamp drop. Colors are read from Teddy-WebApp's `MaterialTheme.colorScheme`.
- Reused `IncomingMessageBubbleShape.kt` for the 8×13 SVG tail and 12dp body radius. The composable is now used by both the active `MessagingChatScreen` and the `ChatMessageArea` theme preview.
- Kept outgoing message rendering and all message data, timestamp source, realtime, send, Supabase and persistence logic unchanged.
- Source commits: `b18b0eadc9001adfd73d29bda30f78bfde37d966`, `e15c5ac7c7b9e795f367118c4ab43b95fc3758b5`, `55241c75508f300a2a59af1d6b96c9e6253fbced`, `c858d193a532fd98e3c4ec2c7d9db95dc4727dd2`, `f66943a4681ca32699362a11fb937b898f3f0861`.
- CodeAssist Pull, Build and Live Preview/device visual verification are pending. Do not mark Build 53 successful until the user confirms.


## 65. Official two-repository development strategy (2026-12-03)

- **Teddy-WebApp is the Main Application repository.** It owns production application development, backend/API integrations, Supabase authentication and database access, business logic, persistence, synchronization, security boundaries and final UI integration.
- **Teddy-UI is the UI/UX Lab.** It is used for component prototypes, layout/interaction experiments, visual refinement and isolated testing before accepted work is ported to the Main App.
- The standard path is: prototype in Teddy-UI → Build and inspect the relevant UI → obtain acceptance → adapt/implement in Teddy-WebApp → Build and regression-test the integrated Main App.
- Teddy-UI must remain independent of production backend/data and must not contain production secrets or real user data. Prefer mock/sample data. Teddy-WebApp must not depend on Teddy-UI at runtime.
- See `docs/REPOSITORY_STRATEGY.md` in both repositories for the shared rules.
- Build 53's CodeAssist Build was confirmed successful by the user; the user also reported that the incoming bubble now looks like WhatsApp. Preview/device details were not separately specified.
- This strategy is a documentation/process decision only. No app source, backend, Supabase schema, production data or runtime behavior changed.


## 66. Chat List interaction and unread-state correction — Build 54 (2026-12-03)

- Promoted the approved Teddy-UI Chat List interaction details into Teddy-WebApp production code.
- Added explicit bounded Compose ripple and animated pressed-row background to production chat rows. Tick vector paths now match the supplied HTML reference exactly for Pending, Sent, Delivered and Read; Chat List read blue is `#009DE2`. Tick size is 19×16dp, slightly larger than before; 48dp avatar size is unchanged.
- Corrected unread badge sizing order (20dp single-digit circle, naturally expanding multi-digit pill) and removed the outgoing `You:` prefix.
- Root cause addressed for unread count persistence: the previous chat-screen read update only targeted incoming message IDs currently loaded in the latest 100-message page, and the Chat List summary/cache was not explicitly refreshed after a successful receipt update. The new repository method updates all unread receipt rows scoped to the authenticated recipient and conversation. It uses the existing RLS-protected `message_receipts` table and no new migration.
- The update requests the changed-row representation; MainActivity increments a refresh key only when the server confirms changed rows. On returning to Chat List, the conversation-summary RPC reloads and updates the persisted/in-memory summary cache.
- Offline behavior is preserved: server read updates are attempted only when validated internet is available. Message send, outbox, notification routing, presence and realtime protocols are unchanged.
- **CodeAssist Build / Live Preview / device verification:** Pending user Pull and Build. Do not mark successful until explicitly confirmed.


## 67. Dedicated WhatsApp-style conversation search screen (2026-12-06; CodeAssist Build pending)

- Replaced the editable inline Chat List search bar with a tap target that opens a separate full-content search screen.
- The new screen has a back arrow, focused search field with the Android keyboard requested on entry, and horizontal Unread / Photos / Videos / Links / GIFs filter chips.
- Matching conversation summaries are displayed in the dedicated screen; a query with no match displays the centered text "No results found". Android system Back and the in-screen back arrow return to the Chat List.
- Search remains limited to the conversation summaries currently loaded/cached by the app. The Unread chip filters by the summary unread count. Photos / Videos / Links / GIFs chips are currently visual placeholders because the conversation summary model does not expose attachment-type metadata; selecting them currently yields no results.
- Changed files: `ChatListSearchBar.kt`, `MessagingScreens.kt`.
- No Supabase schema, backend, messaging transport, or database changes.
- Source commit: pending. CodeAssist Pull, Build and on-device visual verification are pending user confirmation.


## 68. New Chat screen redesign — Claude HTML reference ported (2026-12-07; CodeAssist Build pending)

- Replaced the existing `MessagingUserSearchScreen` presentation in `app/src/main/kotlin/com.teddy.bpositive/ui/screens/MessagingScreens.kt` with the user's approved Claude HTML/CSS design direction: deep-green gradient hero, back control, “New chat” heading/subtitle, floating username search field, results heading/count pill, rounded user cards, green Message actions, mint informational tip and fixed privacy footer.
- Reused existing `ic_arrow_back.xml` and the four new user-created resources: `ic_search.xml`, `ic_chat_bubble.xml`, `ic_info.xml`, and `ic_lock.xml`.
- Real Supabase user search remains in place. The screen searches by username automatically after a 350 ms debounce (minimum two characters), filters the displayed results to the current query, supports the keyboard Search action, and avoids overlapping requests. Existing private conversation creation and navigation remain connected to the Message action.
- Real profile avatars are shown when available; initials are used as fallback. No fake/demo user profiles or invented online indicators are shown.
- Changed only `MessagingScreens.kt` for the implementation. No MainActivity routing, UserSearchApi, backend, Supabase schema, database, messaging transport or authentication behavior was changed.
- Source commits: `cd1f081721ac1da1522f7f849c2a9e3d5e2d6ffa` (screen redesign), `cb43321ead45a1b8db55e6d93604d2e3457df68a` (debounce/out-of-order request guard), `ce31a808a7cf47f32a069643fb4de4aeb5cf78bd` (keyboard Search action and disable input while opening a chat).
- CodeAssist Pull, Build and on-device visual/interaction verification are pending. Do not claim Build success until the user confirms.


## 69. New Chat app bars and search shadow refinement (2026-12-07; CodeAssist Build pending)

- User confirmed the previous New Chat redesign built successfully, then requested removal of the global `WorkspaceTopBar` (“Teddy-WebApp” header) and the bottom navigation only while `showUserSearch` is active.
- Updated `MainActivity.kt` so both the global top bar and app bottom navigation are omitted on the New Chat user-search screen. Other screens and their navigation remain unchanged.
- Updated the New Chat search field in `MessagingScreens.kt`: reduced shadow elevation from 14dp to 8dp, applied subtle tinted ambient/spot shadows, and softened the unfocused border to reduce the dark/blurry lower edge.
- Source commits: `8abc84dc69cf92bcf09652e743a25baa8810395f` (hide app bars on New Chat), `dadc6f8ec31e99a1fbcc7eca7d3066bbc2603e7f` (search shadow refinement).
- CodeAssist Pull, Build and on-device visual verification are pending. Do not claim Build success until the user confirms.

## New Chat status bar — latest update
- Updated `app/src/main/kotlin/com.teddy.bpositive/MainActivity.kt` so the New Chat screen's Android status bar matches the top of the approved green hero gradient: solid `#138456` with white system icons.
- Kept the existing white status bar with dark icons on the other Messages screens; other app screens continue restoring their original system-bar appearance.
- The implementation handles both legacy status-bar coloring and Android 15+ edge-to-edge rendering by updating the Compose host/decor backgrounds as well.
- Source commit: `1d0f6f093447b9e7783a09f13a6dd5e8fe188920`.
- Build status: not yet verified by the user; Pull → Build is pending.

## Claude Premium New Chat screen integration — latest
- Added `app/src/main/kotlin/com.teddy.bpositive/ui/screens/MessagingUserSearchScreenPremium.kt` based on the user-uploaded `MessagingUserSearchScreenPremium.kt` source.
- Replaced the former `MessagingUserSearchScreen` implementation in `MessagingScreens.kt`; the existing MainActivity call and callback parameters remain unchanged.
- Reused project drawable resources for the icons: `ic_arrow_back.xml` and `ic_search.xml`. The hand-drawn Canvas back/search glyphs from the uploaded source were not used.
- Added `enableEdgeToEdge()` before `setContent`. The premium screen ignores Scaffold top content padding, applies only bottom padding, and uses `statusBarsPadding()` inside the gradient hero so the hero draws behind the transparent status bar while its controls remain below the system icons.
- Fixed the system-bar effect's remembered state to track `newChatScreen`; New Chat uses a transparent status bar with white system icons, while other Messages screens retain their white status bar with dark icons.
- Kept the existing 350ms username-search debounce and the existing `onStartChat` action.
- Source commits: `d621695fddd55c9321b6350e51880e6bdbcc34b0` (premium screen file), `a5fbd8ec28ff76caa9972e6710a3bc208024e3d6` (replace previous screen), `f5958d8116ca41b0d24c87940fcf324b8f42a1e3` (edge-to-edge setup), `d1866d1c9f568894c66d71229e0c8ac81adf6560` and `8d4572b10b2e19fee10fa50bb9a4507e36ba18d1` (system-bar handling).
- Build status: not yet verified; user should Pull → Build.


## 70. ImageKit Media Architecture — planned direction (2026-12-08; not implemented)

### User decision and scope
- The user agreed to prefer ImageKit as the candidate media platform for a future implementation, initially for Profile Pictures and Chat Images.
- This is an architecture plan only. No ImageKit account setup, SDK integration, Android source change, Edge Function, Supabase schema/migration, Storage configuration or production data change has been performed.
- Do not begin implementation or create an ImageKit account on the user's behalf without the user's next explicit instruction. The user has not yet confirmed whether an ImageKit account exists.
- Re-check ImageKit's current Free Plan, upload limits, bandwidth, storage, terms and feature availability immediately before setup; pricing/limits may change.

### Current verified app state relevant to media
- Profile currently displays avatar images using the existing profile avatar URL field (`profiles.avatar_url`) and Coil image loading.
- The current Profile Editor uses a simple avatar URL entry flow; it does not yet provide a complete Gallery/Camera → crop/preview → upload → save workflow.
- Messaging already has its own conversation, message, receipt, realtime and offline-related architecture, but a complete image attachment upload/rendering flow is not implemented.
- Do not assume a chat attachment table or media-specific schema exists. Inspect the live Supabase schema, both migration directories and current message model/repository before proposing or applying any migration.

### Recommended rollout
1. **Phase 1 — Profile Media**
   - Add Android system Photo Picker / Gallery selection; consider Camera only as a separately scoped enhancement.
   - Add crop/preview and image-size/type validation.
   - Request short-lived upload authorization from an authenticated Supabase Edge Function.
   - Upload directly from the Android client to ImageKit using server-generated authentication parameters.
   - Keep ImageKit Private API Key only in Supabase Edge Function secrets; never put it in Android source, app resources, GitHub or client configuration.
   - After upload, validate/confirm the resulting asset metadata and update the existing profile avatar URL while retaining backward compatibility with existing avatar URLs.
   - Store the ImageKit file/asset identifier and provider metadata where needed for reliable replacement and deletion; design the database change only after inspecting the live schema.
   - Replace the old profile asset only after the new upload and profile update succeed. Handle failed uploads, failed profile updates and orphaned assets safely.

2. **Phase 2 — Chat Image Attachments**
   - Add image selection, preview, upload progress, send state, loading/error/retry behavior and incoming/outgoing image message UI.
   - Design a dedicated attachment data model/table rather than encoding attachment JSON into the text message body.
   - Before creating migrations, inspect the current message tables/RPCs, RLS policies, conversation membership checks, message receipts, realtime flow and both migration directories.
   - Associate each attachment with the message, conversation and authenticated sender; validate membership and ownership on trusted backend paths.
   - Do not expose private conversation media through unrestricted public URLs. Evaluate ImageKit private assets and short-lived signed delivery URLs, with authorization checked against conversation membership.
   - Preserve existing text messaging, offline queue, retry, receipts, realtime and cache behavior.

### Target architecture
- Android app: select, validate, preview and upload media; display transformed/delivered media.
- Supabase Edge Function: authenticate the user, authorize the intended upload purpose (profile vs chat), enforce allowed file types/size and issue short-lived ImageKit upload authentication. Keep the ImageKit Private API Key in server-side secrets.
- ImageKit: store original assets and provide CDN delivery and image transformations.
- Supabase Database: retain ownership/relationship metadata and the URL/asset identifier needed by the app. Keep provider-specific details behind a small media abstraction where practical.
- For private chat attachments, use a trusted authorization path for upload and delivery; conversation membership must be checked server-side before granting access.
- The app should not depend on ImageKit-specific URL construction throughout UI code. Centralize media URL/asset handling so a future provider migration does not require rewriting every screen.

### Provider portability and lifecycle
- Keep the current `profiles.avatar_url` compatible during Phase 1; any new provider/file-id fields require a live-schema review and an approved migration.
- For chat media, use a dedicated attachment record with provider, asset/file ID, media type, URL/path, owner/sender, conversation/message relationship, size/dimensions and lifecycle timestamps as appropriate. Final columns and constraints must be designed from the live schema, not assumed from this proposal.
- Plan safe replacement/deletion and orphan cleanup. Do not delete an old asset until the new asset and database reference are confirmed.
- Maintain a migration path: export/download original assets and metadata, upload them to a replacement provider, update database references, verify delivery, then remove old assets only after successful validation.
- Avoid storing secrets or signed upload credentials in the database, logs, source code or project documentation.

### Implementation gates
- First inspect the current live `main` source and Supabase state; confirm ImageKit account/endpoint and current Free Plan constraints with the user.
- Implement Profile Media as one focused change-set and wait for the user's CodeAssist Pull/Build/device test confirmation.
- Only after Profile Media is verified should Chat Image Attachments be designed and implemented as a separate change-set.
- No paid-plan upgrade, Supabase schema change, destructive media deletion or production-impacting operation without explicit user approval.
- Clearly label this section as planned until source, backend and device tests are actually completed.


## 71. ImageKit Account Setup — confirmed (2026-12-08; integration not implemented)

### Confirmed account details
- The user created an ImageKit account on the Free Plan.
- Account/Media Library Region selected: **Singapore**.
- ImageKit ID: `teddylab`.
- URL Endpoint: `https://ik.imagekit.io/teddylab`.
- The user can see the Public API Key and Private API Key in the ImageKit dashboard.
- Neither API key value has been shared in chat or added to this documentation. Do not request or store the Private API Key in chat, Android source, GitHub, or project docs.
- Account creation and Region selection are confirmed; no upload test, API integration, Edge Function, secret configuration, Android source change, Supabase schema/migration or production media operation has been performed.

### Next implementation preparation
- Before implementation, verify the current ImageKit Free Plan limits and relevant upload/authentication capabilities; do not assume plan quotas from earlier estimates.
- Confirm the dashboard URL Endpoint and use the configured ImageKit ID/endpoint as non-secret configuration where appropriate.
- The ImageKit Private API Key must be configured only as a Supabase Edge Function secret. Generate short-lived upload authentication server-side; never expose the private key to the Android client.
- Next step: inspect the latest Teddy-WebApp `main` source, current Supabase Edge Functions and live schema before designing the Profile Media upload authorization flow.
- Keep the agreed rollout: Profile Media first; wait for user Pull → Build → device-test confirmation; then plan Chat Image Attachments separately.
- No paid-plan upgrade, schema change, destructive media deletion or production-impacting operation without explicit user approval.


## 72. ImageKit implementation workflow and documentation preference (2026-12-08)
- User explicitly authorized starting ImageKit Profile Media implementation.
- User clarified that if the canonical master document becomes too large or unwieldy, create separate focused documentation files and link them from the master document. Keep the master document as the canonical index/context and preserve its full existing content.
- Detailed implementation notes: [docs/project/IMAGEKIT_IMPLEMENTATION.md](IMAGEKIT_IMPLEMENTATION.md).
- Current account: Free Plan, Singapore Region, ImageKit ID `teddylab`, endpoint `https://ik.imagekit.io/teddylab`.
- Initial live-source/database inspection confirmed `profiles.avatar_url` is available and RLS is enabled; Phase 1 does not currently require a schema migration.
- Initial source implementation adds a Photo Picker and direct ImageKit upload flow using short-lived authentication generated by a JWT-protected Supabase Edge Function (source commits `758d0fc063d71dd9ec6144e94e3c8d983124a546`, `7990c35262e137b32b606be4d95ac4dfeec98b69` and `930cf03cfe7136b3356da3d10f59618403825042`). The Private API Key remains server-side. The first iteration's MIME/size checks are client-side only; server-side path/type/size enforcement is a pre-public-release hardening item.
- Edge Function source is committed but must not be deployed until the user adds `IMAGEKIT_PRIVATE_KEY` and `IMAGEKIT_PUBLIC_KEY` to Supabase Edge Function Secrets.
- Build/device test status: not yet verified. Chat image attachments remain Phase 2 and must wait until Profile Media works.


## 73. ImageKit Profile Picture — live database verification and successful device test (2026-12-08)

### User-confirmed device test
- The user pulled the ImageKit Profile Picture source, confirmed Android Build completed successfully, saw the “Choose profile picture” control, selected a photo, observed the upload progress/status, saved the profile, and reopened/checked the profile.
- The user explicitly confirmed the saved avatar is displaying correctly after reopening. Phase 1 Profile Picture upload/save/render flow is therefore user-tested successfully on device.
- The old **Avatar Image URL (optional)** field remains in Profile Editor alongside Photo Picker. This is intentional backward-compatible behavior, not a separate database field or competing upload pipeline.
- Both paths update the same existing `profiles.avatar_url` value. If the user edits the URL manually after uploading, the last saved value becomes the active avatar URL. No schema change or data-model conflict is introduced by keeping the field.
 
### Live Supabase read-only verification
- Re-checked live `public.profiles` schema: `id`, `full_name`, `username`, `bio`, `avatar_url`, `created_at`, `updated_at`.
- Read-only query found **2 profile rows** whose `avatar_url` points to the configured ImageKit endpoint `https://ik.imagekit.io/teddylab/`.
- Both rows use the `ik.imagekit.io` host; the most recently updated matching profile row has `updated_at = 2026-12-08 16:49:21.074469+00` (UTC). The query did not expose or copy full avatar URLs, user IDs or personal profile data into this documentation.
- This verifies that ImageKit URL references are persisted in Supabase `profiles.avatar_url`. The image binary itself is hosted by ImageKit, not stored inside the Supabase database. The ImageKit Media Library object was not independently queried through the ImageKit API in this check.
- No database table, column, policy, RLS rule or migration was changed for this verification.

### Current Phase 1 status
- <strong>Profile Photo Picker → ImageKit upload → preview → Save Profile → reopen/render: user-confirmed successful.</strong>
- Supabase avatar URL persistence: read-only verified.
- Existing manual Avatar URL field: retained and compatible.
- Crop UI, server-side enforcement of allowed upload path/MIME/size, and orphan/old-asset cleanup remain separate hardening/follow-up items; do not imply they are complete.
- Chat image attachments remain Phase 2 and are not implemented.


## 74. Profile Experience Redesign (2026-12-09)
- User approved a focused visual and UX redesign of the existing Profile experience. The dedicated Profile tab remains in place; the existing edit entry points and state flow are preserved.
- Reworked ui/screens/ProfileScreen.kt into a polished profile overview with a gradient hero, identity card, avatar, backend-verified Admin badge, bio, clear edit action, and personal details.
- Reworked ui/dialogs/ProfileEditorDialog.kt into a full-screen editor with grouped sections, photo preview/upload feedback, clearer field guidance, bio character count, and persistent Save action.
- Existing ImageKit Photo Picker/upload and manual Avatar URL paths remain compatible and continue to save to the same profiles.avatar_url field.
- No database schema, migrations, RLS policies, Edge Functions, or backend behavior were changed. The latest scope was visual/UX improvement using existing fields; persistent cover photo/social links/privacy preferences/custom themes are not implemented.
- Crop/rotate, richer persisted customization, and safe old ImageKit asset deletion remain follow-up work.
- Detailed source audit, UI changes, scope boundaries and test checklist: [docs/project/PROFILE_EXPERIENCE_REDESIGN.md](PROFILE_EXPERIENCE_REDESIGN.md).
- User confirmed that the redesigned Profile screen/editor source completed CodeAssist Android Build successfully on 2026-12-09. The additional follow-up in Section 75 has a separate pending Build/device-validation gate.


## 75. Profile Crop, Customization, Privacy & Image Lifecycle Hardening (2026-12-09)

### Scope
- User approved the four remaining Profile tasks as one source commit: crop/rotate, persisted profile customization, safe ImageKit asset cleanup, and server-side upload validation.
- Chat Image Attachments are explicitly excluded and will be handled only after this Profile change-set is successfully built and tested.

### Android source changes in this change-set
- Added ProfileImageCropDialog with drag positioning, zoom, 90-degree rotate/reset, sampled decoding, square avatar output (512×512 JPEG), and 16:9 cover output (1280×720 JPEG).
- Added ProfileCustomizationApi and editor controls for cover photo, website/Instagram/Facebook/GitHub links, discoverability, bio visibility, social-link visibility, and profile accent (Emerald/Ocean/Violet/Rose).
- ProfileScreen renders the saved cover and profile-only accent; the selected accent does not change the app-wide theme.
- UserSearchApi and MessagingUserSearchScreenPremium display only the social links and bio returned by the privacy-aware search RPC.
- Privacy semantics: disabling discoverability removes the user from New Chat username search; hiding bio/social links affects search previews. It does not remove existing conversations or change the existing conversation-peer profile access model.

### Live Supabase migration — applied
- Added owner-only RLS-protected public.profile_customizations table for cover URL, social URLs, privacy preferences, and theme accent.
- Updated authenticated public.search_public_profiles RPC to honor discoverability, bio visibility, and social-link visibility.
- Migration: supabase/migrations/20261209044419_profile_customizations_and_discovery_privacy.sql.
- Live Supabase project axklmzuepqcbxsbxvtdn recorded migration version 20261209044419_profile_customizations_and_discovery_privacy.
- No change to existing public.profiles columns or profile owner RLS policy.

### ImageKit server-side security and cleanup
- New Edge Function source: imagekit-profile-media-upload. It authenticates the user, validates actual JPEG/PNG/WebP magic bytes and a 5 MB maximum, derives the user's folder and managed tags server-side, and uploads with IMAGEKIT_PRIVATE_KEY on the server.
- New Edge Function source: imagekit-profile-media-cleanup. It reads the persisted avatar/cover references through the user's session and deletes only old tagged assets in that authenticated user's /profiles/<user-id>/ folder. It preserves the currently referenced avatar and cover and fails closed if it cannot verify the profile or asset list.
- Existing imagekit-profile-upload-auth is changed to HTTP 410 to disable the less-restrictive legacy V1 direct-upload signature path.
- ImageKit Path Policy is not used because current ImageKit documentation marks it Enterprise-only; the upload proxy performs server-side validation.
- Existing IMAGEKIT_PRIVATE_KEY secret is required; it must remain exclusively in Supabase Edge Function secrets. IMAGEKIT_PUBLIC_KEY is not needed by the new proxy path.

### Documentation
- Detailed implementation, security boundaries, deployment steps and test checklist: docs/project/PROFILE_CUSTOMIZATION_AND_MEDIA_HARDENING.md.
- ImageKit implementation history updated in docs/project/IMAGEKIT_IMPLEMENTATION.md.
- Initial Profile redesign record updated in docs/project/PROFILE_EXPERIENCE_REDESIGN.md.

### Deployment and verification gate
- Edge Functions are deployed ACTIVE with JWT verification enabled: imagekit-profile-media-upload v3, imagekit-profile-media-cleanup v2, and imagekit-profile-upload-auth v2 (legacy endpoint returns HTTP 410).
- Android CodeAssist Build and device regression tests for crop/rotate, avatar/cover upload, customization persistence, privacy search behavior, and safe cleanup: pending user confirmation.
- Do not claim this follow-up is production-complete until Edge Function deployment and user device verification are confirmed.
- Chat Image Attachments remain Phase 2 and are not part of this change-set.


## 76. Profile Editor UX Refinements (2026-12-09)
- Profile status-bar color now follows the saved profile accent (Emerald, Ocean, Violet, Rose), with light system icons for contrast. Messaging and New Chat system-bar behavior remains unchanged.
- Removed the duplicate header Save action; the persistent bottom Save Changes button is the single save action in the full-screen editor.
- Removed manual avatar URL entry and URL display. Profile pictures can only be set through Choose Profile Picture and the crop/upload flow. The existing Remove Profile Picture action clears the saved avatar reference; cover and social-link controls remain unchanged.
- Member-since timestamps on both Profile overview and Edit Profile are formatted with the device locale and current timezone, including localized date and time.
- This is an Android UI-only refinement: no schema, RLS, Edge Function, or upload lifecycle changes.
- Build/device verification for this refinement is pending user confirmation.


## 77. App-Wide Status Bar & Home Screen Refresh (2026-12-09)

### Status bar visibility and contrast
- Replaced the Messages/Profile-only status-bar effect with an app-wide authenticated-screen controller.
- Light appearance uses the app's light canvas with dark Android status icons; dark appearance uses the dark canvas with light icons.
- Messages retains its established white status bar with dark icons. New Chat retains its transparent hero/status-bar treatment and white icons. Profile retains its selected profile-accent status bar and light icons.
- Added an explicit light status-bar treatment to the session-loading and unauthenticated Auth screens so Android status icons remain visible there as well.
- Status-bar appearance is reapplied after Activity resume and Compose theme/screen changes.

### Home screen redesign
- Rebuilt HomeScreen with a responsive scroll layout, theme-driven welcome hero, improved spacing and hierarchy, a refined Notes feature card, and a clear primary Open Notes action.
- All Home surfaces, text, card borders, and CTA colors derive from MaterialTheme.colorScheme so the screen follows the selected light/dark app theme.
- Hid WorkspaceTopBar on the Home tab. Other destinations retain their existing top bar behavior. Profile remains accessible through bottom navigation and Appearance settings remain available in Settings.
- No navigation destinations, Notes behavior, backend, database, Supabase, or ImageKit behavior changed.
- Android Build and device regression verification for this change-set are pending user confirmation.


## 78. Home Screen Emerald Palette Alignment (2026-12-09)
- Updated only HomeScreen visual colors to align with the existing emerald identity used by the main navigation dock, including its `#34D399` emerald accent and deep green surfaces.
- Added coordinated emerald-tinted light and dark palettes for the page canvas, hero gradient, Notes card, supporting surface, borders, text, and primary action. The selected light/dark appearance is detected from the active Material color scheme.
- Kept the emerald palette local to HomeScreen; the app-wide Ocean/blue Material theme and other screens are not changed.
- Preserved Home content, Notes callback, scroll behavior, and the hidden Home WorkspaceTopBar behavior. No navigation, backend, database, Supabase, or ImageKit changes.
- Android Build and device appearance verification for this follow-up are pending user confirmation.


## 79. App-Wide Emerald Surface Theme (2026-12-09)
- Extended the Home Screen emerald identity across authenticated app destinations outside the Messages tab: Home, Trash, Inbox, Notes, Note Detail, Profile, Settings, Secure Vault, and Admin.
- Replaced the former blue-gray light canvas with a soft mint/emerald-tinted background and coordinated near-white green-tinted surfaces/cards, borders, and emerald Material 3 controls. Dark mode uses deep forest-green backgrounds and layered emerald surfaces with readable mint text.
- The emerald Material color scheme is applied conditionally to every non-Messages destination. The Messages tab retains its existing legacy color scheme and white canvas so both Chat List and Chat Screen remain unchanged.
- Updated the Workspace top-bar brand tile and the non-Messages Android status-bar surface to use the emerald palette. Existing Profile accent status bar, New Chat transparent status bar, and Messages white status bar remain unchanged.
- No navigation behavior, chat UI, business logic, backend, database, Supabase, or ImageKit changes.
- Android Build and device verification are pending user confirmation.


## 80. Real Profile Pictures in New Chat Search (2026-12-09)
- Updated only the New Chat user-result cards opened from the Chat List FAB: each card now renders the user's saved `profiles.avatar_url` image using the existing Coil image-loading dependency.
- Preserved the existing username-search flow and privacy-aware `search_public_profiles` RPC. The RPC already returns `avatar_url`, and `UserSearchApi.PublicProfile` already maps it to `avatarUrl`; no new backend function, database column, migration, RLS change, or Supabase deployment was necessary.
- The existing initials avatar remains visible as the fallback when a profile has no saved picture or the image cannot be loaded. Images are cropped to the existing rounded-square avatar frame.
- Scope is limited to `MessagingUserSearchScreenPremium.kt`; Chat List, Chat Screen, navigation, and other profile-picture surfaces are unchanged.
- Android CodeAssist Pull → Build and device verification are pending user confirmation.

## 81. First-Visit Suggested Admin Contact in Chat List (2026-12-09)

### Chat List UI
- Added a compact Suggested Contact — Admin Account card with a soft emerald surface, subtle border, verified-name badge, initial avatar, Message affordance, and dismiss control.
- The card is rendered as an item inside the existing ConversationList LazyColumn, before conversation rows/empty state. It scrolls with the same list and does not overlay the FAB or replace the existing Chat List layout.
- Selecting the card uses the existing canonical DirectConversationApi.createOrGet flow and opens the verified Admin conversation. The card is hidden if the Admin conversation is already present.
- The existing EncryptionFooter and its wording/layout are unchanged. It remains at the end of the same LazyColumn, after the suggested item and conversation content; no encryption capability or end-to-end encryption claim was added.

### One-time eligibility and persistence
- Added public.messaging_admin_suggestion_views, keyed by user_id, with RLS enabled. Authenticated users can insert only their own row through an owner-only WITH CHECK policy; they cannot read, update, or delete suggestion records.
- Added authenticated-only public.claim_new_user_admin_contact_suggestion(); account creation date is irrelevant. It checks whether the signed-in user has ever had any row in public.conversation_members, including inactive memberships.
- Any existing or new account with no conversation history can receive the suggestion once. Accounts that have already had a conversation are marked as evaluated but are not shown the card.
- The public RPC uses SECURITY INVOKER, an empty search path, and execute permission only for authenticated. A narrowly scoped helper in the non-exposed messaging_private schema uses SECURITY DEFINER with an empty search path and checks only auth.uid()'s own membership history.
- The claim row is server-side and shared across devices; a dismissed or opened suggestion does not return on another device.
- Migrations applied to Supabase project axklmzuepqcbxsbxvtdn: 20261209091059_messaging_new_user_admin_contact_suggestion, 20261209091316_messaging_admin_suggestion_invoker_security, 20261209091842_admin_suggestion_for_accounts_without_chats, and 20261209092103_admin_suggestion_check_full_conversation_history.
- Source migrations: supabase/migrations/20261209091059_messaging_new_user_admin_contact_suggestion.sql, supabase/migrations/20261209091316_messaging_admin_suggestion_invoker_security.sql, supabase/migrations/20261209091842_admin_suggestion_for_accounts_without_chats.sql, and supabase/migrations/20261209092103_admin_suggestion_check_full_conversation_history.sql.

### Source files
- Added MessagingOnboardingApi.kt for the authenticated claim RPC.
- Added SuggestedAdminContactCard.kt for the compact Chat List card.
- Updated ConversationListItem.kt, MessagingScreens.kt, and MainActivity.kt to render the card and open the verified Admin conversation.
- No change to existing conversation/message tables, message encryption/cache implementation, message sending, read receipts, navigation destinations, or the New Chat search flow.

### Verification
- Live database check confirmed RLS enabled, SECURITY INVOKER mode, authenticated-only function execution, INSERT-only owner-scoped table access, and no anon function execution. Supabase security advisor no longer reports this new function/table; remaining warnings are pre-existing functions and leaked-password protection.
- Android CodeAssist Pull → Build and on-device first-visit/dismiss/open/second-device checks are pending user confirmation. Do not claim Android compilation or device behavior is verified until the user reports it.



## 82. Suggested Admin Contact — RPC/RLS and repeat-visit reliability fix (2026-12-09)

### Root cause found and corrected
- The earlier claim RPC used `INSERT ... ON CONFLICT (user_id) DO NOTHING` as a SECURITY INVOKER against a deliberately INSERT-only RLS table. PostgreSQL's conflict-check path was rejected by the table's RLS policy, so the app never received a successful claim. A direct authenticated SQL reproduction confirmed the failure.
- The original Android screen also depended on a separately loaded verified Admin ID before it would even call the claim RPC. The revised flow resolves the verified Admin ID and eligibility together in one authenticated RPC, removing that timing/dependency gate.
- The claim helper now runs in the non-exposed `messaging_private` schema as SECURITY DEFINER, with an empty search_path, no parameters, and an explicit `auth.uid()` requirement. The public RPC remains SECURITY INVOKER and authenticated-only.
- The private helper checks the signed-in account's complete conversation membership history (including inactive memberships), obtains the single verified Admin ID, and creates the user's claim row. It returns the suggestion while the account has no conversation history and has not explicitly dismissed/opened the card.
- Added `dismissed_at` and an authenticated-only dismiss RPC. The card remains eligible to reappear if the user leaves and returns to Chat List before acting; dismissing or opening it persists across devices. Existing conversation history still prevents display.
- The table remains private to users: authenticated clients have no table SELECT or UPDATE privilege/policy. Private helpers are scoped to `auth.uid()`; public wrappers use SECURITY INVOKER. No message, encryption, conversation, or footer behavior changed.

### Android changes
- `MessagingOnboardingApi` calls the combined claim RPC and parses both `admin_user_id` and `should_show_suggestion`; it also persists dismiss/open actions.
- `MessagingHomeScreen` no longer waits for MainActivity's separate verified-Admin-ID lookup. It uses the identity returned by the claim RPC and logs claim failures for diagnostics.
- The card remains in the existing ConversationList LazyColumn, hidden if the Admin conversation already exists. The existing EncryptionFooter remains unchanged at the end of the list.

### Live Supabase migrations applied and verified
- `20261209100229_admin_contact_suggestion_rpc_returns_verified_admin_identity`
- `20261209100242_grant_conflict_target_column_select_for_admin_suggestion_claim` (temporary diagnostic privilege; later revoked)
- `20261209100324_fix_admin_suggestion_claim_insert_only_rls_conflict_handling`
- `20261209100357_persist_admin_contact_suggestion_until_user_dismisses`
- A rollback-only authenticated-role test verified: first visit shows, re-entry still shows, dismiss succeeds, post-dismiss is hidden, and accounts with existing conversation history are hidden.
- Post-test privilege check confirms authenticated has no SELECT/UPDATE access to the claim table, authenticated can execute the public RPCs, and anon cannot. Security advisor reports no new suggestion-function/table issue; remaining warnings are pre-existing.

### Validation gate
- Live database logic and permissions: verified.
- Android CodeAssist Pull → Build and on-device display/dismiss/open/re-entry testing: pending user confirmation. Do not claim the Android build or device behavior is verified until the user reports it.


## 83. Android App Orchestration Refactor — First Three Extractions (2026-12-09; USER-CONFIRMED BUILD SUCCESSFUL)

- User confirmed that the source changes across the first three refactor commits completed CodeAssist Build successfully.
- `MainActivity.kt` is now a small Android Activity entry point responsible for Activity lifecycle, notification-intent parsing/state, permission setup, edge-to-edge configuration, and launching `TeddyNotesApp`.
- `app/TeddyNotesApp.kt` remains the Compose application orchestrator and owns app-wide session, navigation, screen state, and composition. Its responsibilities have been reduced by moving focused UI/effect/action implementations into dedicated files.
- `ui/system/AppSystemBarEffects.kt` owns the app-wide authenticated/unauthenticated system-bar appearance effects.
- `ui/dialogs/UpdatePromptDialog.kt` owns the in-app update prompt UI.
- `ui/profile/ProfileDialogs.kt` owns the Profile Editor and profile image crop dialog UI; Profile state and save/upload callbacks remain in the parent composition.
- `app/updates/AppUpdateActions.kt` owns update-check, optional-prompt dismissal, verified APK installation, and download/verification action orchestration. Compose state remains in `TeddyNotesApp`.
- Refactor commits: `05e2bc510155fe485fe2324ec4b69d219dd63436`, `05f8488c9557bfde26af169c591cc575d81ca458`, and `176e9891eba7ea15ad164284fd0e18ebdd33faa3`.
- These changes were source-organization refactors only. No Supabase schema, migrations, RLS policies, Edge Functions, backend request paths, or data behavior were changed.

## 84. Messaging Navigation Effects Extraction (2026-12-09; CodeAssist Build pending)

### Source organization
- Added `app/messaging/MessagingNavigationEffects.kt` to own two app-level Messaging effects previously declared inside `TeddyNotesApp`: periodic unread-chat badge refresh while the user is outside the Messages tab, and notification deep-link resolution/opening.
- `TeddyNotesApp.kt` now delegates those effects to `MessagingNavigationEffects`. It continues to own the actual navigation state and applies state changes through callbacks, keeping Compose state ownership in the parent.
- The existing 60-second refresh interval, local conversation-cache-first lookup, network fallback, stale-account guard, unread-count calculation, notification error message, and notification-route clearing behavior are retained.
- No Messaging screen UI, Messaging API, Supabase query/RPC, database schema, migration, RLS policy, or Edge Function is changed.
- Android CodeAssist Pull → Build and Messaging regression checks are pending user confirmation. Do not mark this extraction Build-successful until the user confirms.


## 85. Refactor Compile Error Fixes (2026-12-09; CodeAssist Build pending)

- Fixed the visibility of `UpdatePromptDialog`: changed its declaration from file-private to public so `TeddyNotesApp.kt` can import and call the composable from a separate source file. The private byte-formatting helper remains private.
- Added the missing `com.teddy.bpositive.app.updates.AppUpdateActions` import to `TeddyNotesApp.kt`. The helper's package declaration was already correct; the unresolved references and downstream lambda type-inference errors were caused by the missing import.
- Added the missing `androidx.compose.runtime.Composable` import to `ui/system/AppSystemBarEffects.kt`. The subsequent composable-context errors were cascading from this unresolved annotation.
- These are compile-scope/import corrections only. No runtime behavior, app feature, Messaging logic, Supabase/backend code, schema, migration, RLS policy, or Edge Function is intentionally changed.
- User-reported CodeAssist compiler errors are the basis for this correction. Android CodeAssist Pull → Build is pending user confirmation; do not claim the errors are resolved in a successful build until the user confirms.

## 86. Isolated GitHub Actions Android Cloud Build (2026-12-10; first run pending)

- Added a separate Gradle adapter under `cloud-build/`. It reads the existing Android source sets and resources from `app/src/`; it does not modify or replace CodeAssist's native workspace configuration.
- Added `.github/workflows/android-cloud-build.yml`, supporting manual `workflow_dispatch` plus an opt-in `push` trigger on `main`. The Android build job runs for a push only when the pushed head commit message contains the exact marker `[cloud-build]`; ordinary pushes do not start a build job.
- Initial target is Debug APK only. The workflow uses Java 17, Android SDK 36, Gradle 8.13, Android Gradle Plugin 8.13.0, Kotlin/Compose compiler plugin 2.3.0, and Google Services plugin 4.4.4.
- Cloud adapter configuration mirrors the currently tracked `app/module.toml` namespace, application ID, SDK levels, version, Compose/BuildConfig flags, source-set locations and declared dependency versions.
- The workflow copies the already tracked `app/google-services.json` into the ignored `cloud-build/` working directory during the runner job. The duplicate is not committed.
- Debug uses the runner's default debug signing. The production release keystore, passwords, Release signing, GitHub Releases, app source behavior, Supabase configuration, migrations, and Edge Functions are not part of this setup.
- Build output is uploaded as a GitHub Actions artifact for 7 days. The artifact is not a published Release.
- **Initial verification status at setup time:** the workflow and isolated Gradle adapter were committed before the first Android Cloud Build. The first successful Android Debug APK build is now recorded in Section 89; the adapter is no longer considered experimental.
- **Repository Hygiene verification (2026-12-10):** the user-provided GitHub Actions screenshot shows `Repository Hygiene #15` completed successfully for commit `d25aa6c` (`ci: add isolated manual Android cloud debug build`) on `main`; displayed run duration was 13 seconds. This confirms the repository-hygiene checks passed for the Cloud Build setup commit, not that Android source compilation or APK generation succeeded. The separate `Android Cloud Build` workflow still requires a manual run and successful artifact upload.

## 87. Opt-in Android Cloud Build Trigger (2026-12-10)

- Updated the Android Cloud Build workflow to support two intentional launch methods: manual **Actions → Android Cloud Build → Run workflow**, or a push to `main` whose pushed head commit message contains `[cloud-build]`.
- Ordinary pushes to `main` do not run the Android build job. GitHub may show a workflow run with the build job skipped; no build runner is consumed for that skipped job.
- Example opt-in commit message: `fix: resolve chat layout [cloud-build]`. If multiple commits are pushed together, the marker must be present in the head commit message for the trigger condition to match.
- Manual `workflow_dispatch` always runs the Debug APK build regardless of commit message.
- This is an isolated workflow trigger change plus documentation. The CodeAssist native build configuration, `app/module.toml`, `.platform/`, Android source, backend and Supabase files are unchanged.
- Verification at setup time: the trigger configuration was committed. The first successful Android Cloud Build and uploaded artifact are recorded in Section 89.


## 88. Kotlin 2.3 Cloud Build DSL Compatibility Fix (2026-12-10)

- The first manual Android Cloud Build attempt reached Gradle project configuration but failed while compiling `cloud-build/build.gradle.kts`: Kotlin 2.3.0 rejects the deprecated `kotlinOptions { jvmTarget = "17" }` DSL.
- Replaced that configuration with the supported Kotlin compiler options DSL: `kotlin { compilerOptions { jvmTarget = JvmTarget.JVM_17 } }`, importing `org.jetbrains.kotlin.gradle.dsl.JvmTarget`.
- Java source/target compatibility remains Java 17. Kotlin bytecode target remains JVM 17.
- This is limited to the isolated `cloud-build/` Gradle adapter and this project context record. CodeAssist native configuration, app source, backend, Supabase, migrations, and production signing remain unchanged.
- The fix was pushed with the opt-in `[cloud-build]` marker and was validated by the successful workflow run documented in Section 89.


## 89. Android Cloud Build — First Successful APK and Manual Run Semantics (2026-12-10)

### Verified successful cloud build
- The first Android Cloud Build completed successfully after the Kotlin 2.3 compiler-options DSL correction.
- Triggering commit: `ca3535b139ad2ee2c2a6ec26073791fd86dc31ac` — `fix: migrate cloud build Kotlin compiler options [cloud-build]`.
- GitHub Actions run ID: `48480589516`; workflow: `Android Cloud Build`; job: `Build Debug APK (cloud)`; conclusion: `success`.
- Run URL: https://github.com/teddypro1/Teddy-WebApp/actions/runs/48480589516
- Successful steps included checkout, Java 17 setup, Gradle 8.13 setup, Android SDK platform 36 installation, Firebase config preparation, `assembleDebug`, and APK artifact upload.
- Uploaded artifact: `teddy-webapp-debug-ca3535b139ad2ee2c2a6ec26073791fd86dc31ac`; artifact ID `16370920961`; size 14,794,207 bytes; SHA-256 `b024cd439860568dbb2a5050d81c8ab230cd315bf169e8148c5f8a6f25b7af63`.
- Artifact retention is 7 days; this run's artifact expires 2026-12-17 05:37:52Z. It is a workflow artifact, not a GitHub Release.
- This verifies that the isolated cloud adapter can compile the Android Debug variant and upload its APK for the recorded commit. It does not verify a Release build, production signing, installation, or runtime/device behavior. CodeAssist Build remains a separate user-run process.

### Manual Run workflow behavior — required default procedure
- In GitHub, open **Actions → Android Cloud Build → Run workflow**.
- Select `main` in the Branch selector before starting the run. The workflow checks out the event's selected ref; when `main` is selected, the build uses the latest `main` HEAD at the time the manual run is dispatched.
- Therefore, after several commits have been pushed to `main`, one manual run with Branch set to `main` builds the complete current source tree at the latest `main` commit. It does not build only the files in the newest commit; Gradle assembles the project from the checked-out repository snapshot.
- If a different branch/ref is selected in the Run workflow dialog, that selected ref is what the workflow checks out. The project's standard policy is to work on `main` only, so select `main`.
- Manual `workflow_dispatch` always runs the Debug APK job, regardless of whether the latest commit message contains `[cloud-build]`.
- A normal push to `main` creates a workflow run, but the Android build job is skipped unless the pushed HEAD commit message contains the exact `[cloud-build]` marker. If multiple commits are pushed together, the marker must be in the pushed HEAD commit message.
- A skipped push run is not an Android APK build and does not consume a build runner for the skipped job.
- After success, download the APK from that run's **Artifacts** section. Artifacts are retained for 7 days by workflow configuration; download before expiry.

### Assistant operating rules
- Read this canonical document before future project work and inspect the live workflow/current `main` state before making assumptions.
- When the user asks to cloud-build after code changes, explain that they can push normally and then manually run **Actions → Android Cloud Build → Run workflow**, explicitly selecting `main`.
- Do not require the user to add `[cloud-build]` when they intend to start the build manually. Use the marker only when the user wants the push itself to trigger the Android build.
- Distinguish workflow runs, skipped jobs, successful Android Debug APK builds, CodeAssist builds, and device/runtime verification. Never treat these as interchangeable.
- Keep the existing CodeAssist-native build workflow intact. Cloud Build remains Debug-only; Release/signing/publishing requires separate explicit approval.


## 90. Find User Search Avatar Loading Flicker Fix (2026-12-10)

- Fixed the brief initials-avatar flash on New Chat / Find User search result cards when a searched account has a saved profile picture.
- In `MessagingUserSearchScreenPremium.kt`, avatar rendering now observes Coil's `rememberAsyncImagePainter` state: while a saved image is loading, the existing per-user gradient avatar background remains visible without rendering initials; once loading succeeds, the cropped profile image is shown.
- Initials are shown immediately when no nonblank avatar URL exists, and are restored if image loading fails. The result-card dimensions, rounded-square crop, search behavior, profile data mapping, and other UI remain unchanged.
- Scope is limited to `MessagingUserSearchScreenPremium.kt` and this documentation entry. No API, backend, Supabase, migration, RLS, navigation, Chat List, or Chat Screen changes.
- Cloud validation is triggered by this commit's `[cloud-build]` marker. Record the GitHub Actions Android Cloud Build result separately; a successful cloud APK build does not replace user-run CodeAssist/device verification.


## 91. Find User Avatar Image Rendering Correction (2026-12-10)

- Follow-up to Section 90 after device testing: the first painter-state implementation prevented the initials flash but the user reported that profile images no longer rendered in Find User results; only the per-user pink/gradient square remained visible.
- Restored Coil `AsyncImage` for the actual image request and rendering path. The gradient remains visible while the request is loading; initials are not rendered during loading. If no nonblank avatar URL exists, initials appear immediately; if the image request fails, initials appear as fallback.
- The `AsyncImage` state callback tracks only request failure; the normal Coil image composable remains responsible for displaying a successful image.
- Scope remains limited to `MessagingUserSearchScreenPremium.kt` and this project context entry. No API, backend, Supabase, database, migration, RLS, navigation, Chat List, or Chat Screen changes.
- A new opt-in Android Cloud Build is triggered by the commit's `[cloud-build]` marker. Record its actual result separately; successful compilation does not by itself confirm device image loading.


## 92. Find User Avatar Rendering Regression Follow-up (2026-12-10)

- Investigation compared the original working implementation at commit `468ced33daa05804fc0bda1970a08af563c91eba`, the painter-state change at `0fe8fd15526db8dba5f5e93028f724389ba8dc53`, and the latest `AsyncImage` restoration at `45c2035dacc0aea61c8457d98bfdf0c8d76f363b`.
- The user reports the original implementation displayed the first-search avatar in approximately 0.4–0.6 seconds, while the recent implementation takes 4–5 seconds on the first search and is instant on subsequent searches. This is user-reported runtime behavior, not a measured benchmark.
- The current callback-based error-state layer is unnecessary for image rendering and differs from the original known-good path. Restored the original simple Coil `AsyncImage` composable and initials-under-image fallback in `MessagingUserSearchScreenPremium.kt`. No explicit painter-state observation or extra state callback remains.
- This change is a targeted rollback to the original rendering behavior; actual improvement must still be verified by the user on-device after installing the new APK.
- Signing-key investigation: `.github/workflows/android-cloud-build.yml` currently builds Debug using the runner's default ephemeral debug keystore. The Cloud Build adapter has no signing configuration. `app/module.toml` defines a named release signing config, but does not expose the CodeAssist Debug keystore. The CodeAssist-local debug keystore is not present in the repository and cannot be inferred or retrieved from GitHub source.
- Therefore, Cloud Build signing-key parity with CodeAssist cannot safely be configured until the user securely supplies the existing CodeAssist Debug keystore through an approved secret mechanism. Do not generate or commit a public/reproducible keystore, do not use or expose production release signing credentials, and do not claim signing-key parity is fixed. The current Cloud Build continues using runner-default Debug signing.
- Scope: avatar rendering source plus this documentation entry only. No backend, Supabase, database, migrations, RLS, API, release signing, or production behavior changes.
- Cloud build validation for this source commit is recorded separately after the workflow completes.


## 93. Persistent Cloud Debug Signing Key Setup (2026-12-10; GitHub Secrets setup required)

- The user confirmed the Find User avatar has safely returned to its prior working behavior; no further avatar source changes are authorized or included in this signing-only change.
- The user requested that only the Cloud Debug signing-key issue be addressed. CodeAssist's local default Debug keystore is not exportable/available to this workflow, so exact signing parity between CodeAssist APKs and Cloud APKs remains unavailable.
- Changed the isolated Cloud Build to use a separate, persistent Cloud Debug keystore supplied through GitHub Actions Secrets. All future Cloud Debug APKs built with the same secrets will share one signing identity and can update earlier Cloud Debug APK installs. CodeAssist-signed APKs remain a different signing identity and cannot update Cloud-signed APKs in place.
- The workflow requires these repository Actions secrets: `CLOUD_DEBUG_KEYSTORE_BASE64`, `CLOUD_DEBUG_STORE_PASSWORD`, `CLOUD_DEBUG_KEY_ALIAS`, and `CLOUD_DEBUG_KEY_PASSWORD`. It decodes the keystore only into the runner's ignored temporary `cloud-build/cloud-debug.jks`, validates it with `keytool`, and does not print secret values. The root `.gitignore` already ignores `*.jks`.
- The isolated Gradle adapter assigns this persistent keystore to the Debug build type. If any required secret is absent or invalid, the cloud build stops before Gradle assembles the APK; it will not silently fall back to a new ephemeral signing key.
- **Required one-time owner action before the next Cloud Build:** create a dedicated non-production Debug keystore (never reuse the production Release keystore), encode the complete JKS file as one-line Base64, then add the four values under GitHub repository **Settings → Secrets and variables → Actions → New repository secret** using the exact names above. Keep the JKS and passwords private; never commit or paste them into chat. The Base64 secret must represent the exact same JKS file for every subsequent run.
- GitHub connector access available during this change cannot create or update Actions Secrets because GitHub's sensitive Secrets API is not supported. Therefore the workflow/code wiring can be committed, but persistent signing is not operational until the owner completes the four secret entries. After saving them, run **Actions → Android Cloud Build → Run workflow** on `main`.
- This change affects only `.github/workflows/android-cloud-build.yml`, `cloud-build/build.gradle.kts`, and this documentation. It does not change CodeAssist's signing configuration, production Release signing, app source, backend, Supabase, database, migrations, or RLS.


## 94. Signing Key Inventory and Release Distribution Plan (2026-12-10)

### Cloud Debug signing
- The Android Cloud Build uses a dedicated persistent Cloud Debug keystore, separate from all production signing credentials.
- The keystore is supplied to GitHub Actions through repository Actions Secrets. Secret names and workflow wiring are documented in Section 93; secret values and keystore bytes must never be recorded in this document or committed.
- The user has added the required secrets and reports that a Cloud Debug APK built successfully and installed. The user also reports that a later Cloud Debug APK installed as an update without uninstalling the earlier Cloud Debug APK. This confirms consistent signing identity across those Cloud Debug runs, based on user-reported installation results.
- CodeAssist-local Debug APKs and Cloud Debug APKs use different signing identities; they cannot update one another in place.

### Production Release upload key
- A separate Production Release keystore has been created locally by the user: `teddy-production-release.jks`, with alias `teddy-production-upload`.
- The user reports backing up the JKS keystore, its Base64 text backup, and the public certificate PEM to Mega.
- These are owner-held backups only. No Production Release signing configuration has been added to the repository or Android Cloud Build workflow yet.
- The Production Release key must remain separate from the Cloud Debug key. Never commit the JKS, Base64 backup, passwords, private-key material, or other signing secrets to GitHub.
- The PEM file is the public certificate; it does not contain the private key. The JKS and Base64 backup are confidential and must remain private.
- The current distribution plan is to publish signed APKs through GitHub Releases when the user is ready. Google Play Store publication is deferred; the key has not been registered or configured for a Play Console release as part of this work.
- Before the first production-signed APK is distributed, inspect and explicitly configure the Release signing path and verify signing compatibility with the intended update lineage. Do not change the existing Debug signing path while doing so.
- No Release APK has been built or published as part of creating or backing up this key.

### Documentation safety
- This public project context may record key purpose, separation, non-secret filenames/alias, backup status, workflow status, and intended distribution channel.
- Never record passwords, Base64 contents, private-key data, secret values, or copies of the keystore in this document, source control, workflow logs, or chat.


## 95. Separate Android Cloud Release Build Workflow (2026-12-10)

- Added a separate manually dispatched GitHub Actions workflow: `.github/workflows/android-cloud-release-build.yml`, named **Android Cloud Release Build**. It builds only the Release variant using the isolated Gradle adapter under `cloud-build/`.
- The existing `.github/workflows/android-cloud-build.yml` Debug workflow is intentionally unchanged. Its persistent Cloud Debug keystore, four Debug secrets, triggers, artifact naming, and behavior remain separate.
- The isolated Gradle adapter now defines a dedicated `productionRelease` signing configuration using `cloud-build/production-release.jks` and the `PRODUCTION_RELEASE_*` environment variables. Only the Release build type uses this signing configuration; Debug continues to use `cloudDebug`.
- Before the first Release run, the repository owner must add these four GitHub Actions repository secrets under **Settings → Secrets and variables → Actions**:
  - `PRODUCTION_RELEASE_KEYSTORE_BASE64`: one-line Base64 encoding of the owner's Production Release JKS file.
  - `PRODUCTION_RELEASE_STORE_PASSWORD`: JKS store password.
  - `PRODUCTION_RELEASE_KEY_ALIAS`: expected alias is `teddy-production-upload`.
  - `PRODUCTION_RELEASE_KEY_PASSWORD`: private-key password for that alias.
- The workflow checks that all four secrets exist, decodes the keystore only into the ignored runner workspace file `cloud-build/production-release.jks`, restricts its file permissions, and validates the keystore/alias with `keytool` before Gradle runs. Secret values and keystore bytes are not printed or committed. If a secret is absent or invalid, the workflow stops rather than building with a different signing identity.
- The workflow runs `assembleRelease` and uploads the resulting APK only as a GitHub Actions Artifact with 7-day retention. It does not create a GitHub Release, publish an asset, deploy to Google Play, or change app version values. The artifact remains subject to repository Actions artifact access/retention rules.
- The Production Release key remains distinct from the Cloud Debug key. The user's existing Production JKS/Base64 backup must remain private and must never be committed to source control.
- No build was triggered as part of this source change. The first actual Release build can be started manually from **Actions → Android Cloud Release Build → Run workflow** after all four Production Release secrets have been saved.
- This Production Release key was created as an upload/distribution key for the user's planned APK distribution. This workflow does not configure Google Play App Signing or register any key in Play Console.
- Scope: new Release workflow, isolated Gradle Release signing configuration, and this documentation section. No change to the existing Debug workflow, application source, CodeAssist configuration, backend, Supabase, database, migrations, or RLS.


## 96. Android Cloud Release Lint Fix — AndroidX Fragment Version (2026-12-10)

- The first manually triggered Android Cloud Release Build reached the Release lint task but failed at `lintVitalRelease` with `InvalidFragmentVersionForActivityResult` on the `registerForActivityResult()` call in `MainActivity.kt`. The failure indicated that the resolved AndroidX Fragment dependency was below the minimum version required by the Activity Result API lint check; Production Release keystore validation had already passed.
- Added an explicit stable AndroidX Fragment dependency, `androidx.fragment:fragment:1.9.1`, to both the isolated cloud Gradle adapter (`cloud-build/build.gradle.kts`) and the CodeAssist dependency manifest (`app/module.toml`) so both build paths declare the same Fragment version.
- No application Kotlin source, permission-request behavior, signing configuration, workflow triggers, or artifact/publishing behavior was changed. The existing Debug workflow and both Debug/Production signing identities remain unchanged.
- The fix is source-configured and committed; an Android Cloud Release Build must be run after this commit to verify that lint passes and an APK artifact is produced. Do not claim Release Build success until that workflow run completes successfully.
- Reference: Android Developers' official Fragment release notes list 1.9.1 as the stable release and document the `androidx.fragment:fragment` dependency coordinate.
- Scope: `cloud-build/build.gradle.kts`, `app/module.toml`, and this documentation section only. No backend, Supabase, database, migrations, RLS, application source, or signing-key changes.


## 97. Production Release Artifact Audit and Owner-Published Release Handoff (2026-12-10)

- The user explicitly approved removing the two existing public GitHub Releases (v1.0.0 and v1.0.1) and replacing them with the new Production-signed Cloud Release APK, using the existing app version values VersionName 1.0.1 / VersionCode 2.
- Current `main` before this documentation update: `eff8a251d240aef8282760df4f7583176ee7ffbc`.
- Successful Android Cloud Release Build: run ID `48506521329`; artifact ID `16385296263`; run URL: https://github.com/teddypro1/Teddy-WebApp/actions/runs/48506521329.
- Downloaded and extracted the artifact. It contains one APK, `TeddyWebAppCloudBuild-release.apk`, size 11,382,263 bytes.
- Verified extracted APK SHA-256: `7569b8f50c8a61462fa3240d126ad798d2ceac9dc4033db13eb964085021ae82`. Do not confuse this with the artifact ZIP checksum.
- APK identity: application ID `com.teddy.bpositive`; VersionName `1.0.1`; VersionCode `2`; Release build uses the separately configured Production Release signing key.
- The new Production Release certificate is not the same as the historical v1.0.1 certificate. An APK signed by the new key cannot update an existing installation signed by the old key. Users must uninstall the old-signed app and install the new APK; local app data may be lost. Release notes and owner communications must disclose this migration.
- The owner must perform the GitHub UI-only publishing steps because the connected GitHub actions available here do not expose Release deletion/creation or release-asset upload: delete the old v1.0.0 and v1.0.1 Releases (including their tags), create a new Release tagged `v1.0.1`, and upload the extracted APK renamed to `app-release.apk`.
- Keep root `update.json` unchanged until the new release asset is publicly available. Then update its SHA-256 to the verified APK checksum above, keep the existing version fields and `minimumSupportedVersionCode` unchanged, and verify the public download URL before considering publication complete.
- No APK was published, no Release/tag was deleted or created, and no update metadata was changed by this audit. No application source, backend, Supabase, database, migration, RLS, signing configuration, or workflow was changed.


## 16. 2026-12-10 — v1.0.1 Production Release finalized and device-tested

- GitHub Release: https://github.com/teddypro1/Teddy-WebApp/releases/tag/v1.0.1
- Asset: `TeddyWebAppCloudBuild-release.apk`; size **11,382,263 bytes**.
- Version: `1.0.1`; VersionCode: `2`; application ID: `com.teddy.bpositive`.
- APK download URL: https://github.com/teddypro1/Teddy-WebApp/releases/download/v1.0.1/TeddyWebAppCloudBuild-release.apk
- Verified APK SHA-256: `7569b8f50c8a61462fa3240d126ad798d2ceac9dc4033db13eb964085021ae82`.
- Production signing certificate SHA-256 fingerprint: `78:AD:2D:DC:C3:53:CB:A0:0B:42:A1:13:F8:BA:F2:50:4D:CE:BE:95:43:6E:ED:90:76:72:C6:2F:E8:FB:60:D7`.
- Previous CodeAssist signing certificate fingerprint: `45:B6:DB:7D:B8:58:F8:16:0E:6B:74:D0:9C:23:42:E1:07:AD:C5:86:D0:82:9D:EE:35:E2:4B:B6:52:8D:BA:48`. These certificates differ. Existing installs signed with the previous key cannot update in place; uninstall the old app before installing this release. Uninstalling may remove local app data.
- User tested the Production release on two phones and reported successful operation. A phone with the old-signed app did not receive an in-app update; this is expected Android signing-certificate mismatch behavior, not a failure of the new release.
- Live `update.json` now points to the exact APK asset URL and verified SHA-256 above. `minimumSupportedVersionCode` remains `1`.
- Metadata correction commit: `58516838982e1cfc29caa06f7c6b4d908ebd9945`.
- Detailed release and signing record: [Release History](../history/RELEASE_HISTORY.md).
- Never store keystore files, private keys, passwords or signing secrets in documentation.


## 17. 2026-12-10 — Messaging foreground delivery latency optimization (Build/device verification pending)

- Source review found that the conversation Realtime client received the complete `messages` INSERT row but discarded it, scheduling a full history-page fetch followed by a separate receipt-page fetch. This avoidable sequential REST path delayed foreground display.
- Implemented direct Realtime-row ingestion into the initialized conversation cache through `MessagingRepository.acceptRealtimeMessage`. Existing observer updates the chat UI; existing encrypted persistence remains asynchronous.
- Stable `client_message_id` continues to reconcile the optimistic outgoing bubble with the server row and prevent duplicates.
- Receipt state is applied directly from the separate `message_receipts` Realtime row; accepted message INSERTs no longer trigger a redundant receipt REST read. Targeted REST reconciliation remains only as fallback when the matching message is not cached or an event is incomplete.
- No UI layout/styling/navigation, send RPC, Supabase schema/migration/RLS/Realtime policy, Edge Function, notification contract or authentication change.
- Source commits: `d48583ff139f07cde05474e195fb8aa3ebc97aed`, `c6d7845d0ffa0f770185339abd5cf4321a92c051`, `032451914f69c4edc28b34c4c7754b7bb27d82b6`, `a4dc3f6f82de0a82138a358dba34a73486a18fc2`, `bc290e3e66b8d6126645e3be902e2dfd452fbc25`.
- CodeAssist Build and device verification pending. Required checks: two-phone foreground send/receive latency; sender status/duplicate prevention; offline send and reconnect; delivered/read receipts; chat open/history and unrelated UI regression. Do not mark successful before owner confirmation.
- Detailed design and fallback behavior: [Messaging Architecture](../messaging/MESSAGING_ARCHITECTURE.md).


## 18. 2026-12-10 — Realtime receipt state and chat auto-scroll hardening

- Follow-up to Section 17 after the owner tested the Cloud Build and reported that sender bubbles still showed the animated pending clock, and new incoming messages did not always scroll into view.
- Live database inspection showed recent messages with one recipient receipt row and `delivered_at` populated. The newest inspected message had `read_at` still null: it was delivered but had not yet been marked seen at inspection time. This points to sender-side UI reconciliation as a separate issue from database receipt creation.
- Realtime `message_receipts` rows are now applied directly to the active in-memory message cache; a targeted REST read is retained only as fallback when the matching message is not yet cached.
- Early receipt events are buffered by canonical server message ID and consumed by a later message INSERT, send acknowledgement, or any later message-cache snapshot. Outbox acknowledgement now merges with the latest cached delivery snapshot, preventing stale SENT state from downgrading DELIVERED/READ.
- Reverse-layout chat auto-scroll is keyed to the newest message identity rather than only the number of messages. This covers optimistic-to-server ID replacement as well as newly received messages, while preserving target-message navigation and the existing UI layout.
- Local encrypted outbox, stable `client_message_id`, existing RPC, RLS, Realtime channel authorization, notification contract, and all UI styling remain unchanged. No Supabase schema or backend migration was made.
- Source commits: `f19cfe895666fa725436afa5e9dc2aa1a464e045`, `22c8ec8121584ab7dcc94427e99529f2c5e5830c`, `21c64729153c9f8cc91dd979a8008e79e893293a`, `65c31115c9c1c2a58df549729be21ba3b127f66c`, `4d3bf69c9640bf29086ec11fac3d9bb340d630e9`, `623dc555d5392bf8616acab1986b502820622ce4`.
- Android Cloud Build run `48530682342` passed and uploaded artifact `16398975462` (`teddy-webapp-debug-dc821f61d3aac50fc1129ac7811928723e3d82e3`). Two-phone runtime verification is still pending. Required checks: sender clock changes to delivered tick promptly; recipient open chat changes sender tick to seen/read; incoming messages scroll into view; duplicate prevention; offline send/reconnect; history and unrelated UI regression.
- Detailed implementation notes: [Messaging Architecture](../messaging/MESSAGING_ARCHITECTURE.md).


## 19. 2026-12-10 — Receipt hydration race closure

- Extended the bounded early-Realtime-receipt handoff so any later message-cache snapshot can consume a receipt by canonical server message ID, including the initial history/cache hydration path. This closes the case where a receipt arrives before the matching message is loaded and no subsequent live INSERT/ACK is observed.
- No transport, database, schema, UI styling, or notification changes.
- Source commit: `6c5b1eed3a003d1fa1364897158b0ac1b1bc43f4`.
- Included in successful Android Cloud Build run `48530682342`; device verification remains pending.


## 20. 2026-12-10 — Final send acknowledgement and Realtime receipt path

- Once the send RPC returns its canonical message ID, the latest cached delivery state is published to Compose immediately; encrypted SQLite acknowledgement and conversation-preview reconciliation follow on the serialized persistence executor.
- Duplicate message INSERT events preserve already observed DELIVERED/READ counters instead of replacing them with a fresh SENT snapshot.
- An accepted message INSERT no longer schedules an additional receipt REST fetch. The separate `message_receipts` Realtime row is applied directly; REST reconciliation remains only as fallback when the matching cache row is unavailable or an event is incomplete.
- This removes the unnecessary post-insert receipt network round trip and closes out-of-order receipt/ACK regressions while retaining the durable encrypted outbox and idempotent RPC.
- Source commits: `d64723365c7cb0ace4fe33423694eee5618c90f4` (scope fix), `a06f6cd35b9ba18a0f59a43deb370f9958fb75ae` (immediate ACK cache publish), `8f3bfa3d51de128b1cbbe06844bda7ce6c93b7dd` (duplicate Realtime row monotonicity), `dc821f61d3aac50fc1129ac7811928723e3d82e3` (remove redundant receipt fetch).
- Android Cloud Build run `48530682342` succeeded for source commit `dc821f61d3aac50fc1129ac7811928723e3d82e3`; artifact ID `16398975462` is available in the run. Two-phone runtime validation remains pending.


## 2026-12-10 — v1.0.2 Production Release Build artifact verified

- Production Release workflow run `48536381915` succeeded on `main`, source commit `a09c4b74162f8dc7959ae3d86a8d969e90b276ee`.
- Version: `1.0.2` / VersionCode `3`; package: `com.teddy.bpositive`.
- Artifact ID `16401385917` contains `TeddyWebAppCloudBuild-release.apk`; extracted APK size `11,382,267` bytes; SHA-256 `fa33740416f184b9e369b7a4e62444694d395b1f0a374645163745c4154d182f`.
- Binary manifest inspection confirms package, versionName, versionCode and compile SDK 36.
- APK v2 signing certificate SHA-256 fingerprint matches the currently published v1.0.1 Production certificate: `78:AD:2D:DC:C3:53:CB:A0:0B:42:A1:13:F8:BA:F2:50:4D:CE:BE:95:43:6E:ED:90:76:72:C6:2F:E8:FB:60:D7`.
- Workflow confirms Production signing keystore/alias validation, successful `assembleRelease`, and artifact upload.
- Artifact retention expires 2026-12-17. GitHub Release publication and `update.json` migration are pending explicit owner approval and publication of the verified APK asset.
- Detailed record: [Release History](../history/RELEASE_HISTORY.md).


## 21. Standard owner-published Production Release workflow (2026-12-10)

This is the user's agreed workflow for every future public Production Release. Follow it in order; do not skip the owner-controlled APK download/inspection gate.

### Phase A — prepare source and documentation in one commit

1. Read this master context and inspect the live repository state before starting.
2. Fetch the current `main` HEAD and the exact target files/blob SHAs. Continue working directly on `main`; do not create a branch.
3. Determine the next appropriate Android `versionName` and increment `versionCode` from the live source/current published release. Confirm the proposed version with the user when needed.
4. Update all required Release source configuration (at minimum `app/module.toml` and `cloud-build/build.gradle.kts`, when both define the app version).
5. Update Release documentation, including `docs/history/RELEASE_HISTORY.md` and this master context where appropriate.
6. Make all Phase A source/configuration/documentation changes together in ONE commit on `main`. Report the commit SHA and changed files.
7. Do not update `update.json` with a new APK hash at this stage. The final APK has not yet been downloaded and verified.

### Phase B — owner builds and downloads the Release artifact

1. Give the user the exact GitHub Actions workflow and run instructions for the Production Release build.
2. The user runs the Release workflow and personally downloads the resulting APK from its Actions Artifact.
3. Wait for the user to confirm that the APK has been downloaded. Do not assume the artifact is available locally to the assistant and do not begin final APK verification before this confirmation.
4. Ask the user to provide the APK file in the conversation if its binary contents are needed for direct inspection. Never claim to have inspected a file that was not actually accessible.

### Phase C — verify the downloaded APK, then update in-app metadata

After the user confirms the artifact download and makes the APK available for inspection:

1. Verify the APK's package/application ID, `versionName`, `versionCode`, file size and SHA-256.
2. Inspect the APK signing certificate and compare its SHA-256 fingerprint with the currently published Production Release signing certificate. Confirm upgrade-signing continuity; clearly report any mismatch before proceeding.
3. Check that the APK identity and version match the intended Release configuration.
4. Only after the APK has been verified, fetch the live `update.json` and update its version fields, exact future GitHub Release asset URL, verified APK SHA-256 and release notes.
5. Preserve `minimumSupportedVersionCode` unless the user explicitly approves a change.
6. Commit the `update.json` change separately on `main`; report the commit SHA. This is intentionally a second commit because the APK hash is unavailable until the downloaded artifact has been verified.

### Phase D — prepare the owner's GitHub Release form

After APK verification and metadata update, provide the user with all three ready-to-copy items:

- **Release title** (for example, `Teddy-WebApp vX.Y.Z`).
- **Tag** (for example, `vX.Y.Z`).
- **Complete Release description**, including concise What's New/release notes and installation instructions.

Also state the exact APK asset filename that must be uploaded. The filename and tag must match the `downloadUrl` recorded in `update.json`. Do not invent or rename the asset.

The user personally fills in the GitHub Release form and publishes the Release. The assistant must not publish it on the user's behalf.

### Phase E — verify after owner publication

After the user says the Release has been published:

1. Fetch the live GitHub Release by tag and confirm it is published (not draft).
2. Verify the exact APK asset filename, public browser download URL, asset size and GitHub-provided digest when available.
3. Compare the published asset digest with the SHA-256 calculated from the downloaded APK.
4. Re-fetch live `update.json` from `main` and confirm version, minimum supported version, URL and hash match the published Release asset.
5. Report the verification outcome and link to the Release and metadata file. Do not claim end-to-end in-app installation testing unless the user has actually performed it and reported the result.

### Non-negotiable Release rules

- All Phase A changes (version configuration plus Release/master documentation) go into one commit on `main`.
- APK artifact download is performed by the user before the assistant's final APK verification.
- `update.json` is updated only after inspecting the downloaded APK; its update is a separate commit from Phase A.
- The user publishes every GitHub Release manually. The assistant prepares Title, Tag, Description and exact asset filename.
- Preserve the Production signing key and verify certificate continuity for in-place Android upgrades.
- Never expose, request, commit or document keystore files, passwords, Base64 keystore data, private keys or GitHub Actions secret values.
- Never lower or change `minimumSupportedVersionCode` without explicit user approval.
- Never claim a build, APK inspection, checksum match, publication or device test succeeded unless it was actually verified.


## 22. 2026-12-10 — Sender Chat List refresh on chat exit

- Root cause: Chat List is disposed while the chat route is active, and the existing return refresh token was incremented only after successful read-receipt changes. A sender returning from a chat may have no unread receipt rows to update, so the immediate summary refresh trigger could be missed; the existing Realtime rejoin and 45-second refresh could update it later.
- Added one shared `returnToChatList()` action in `TeddyNotesApp.kt`, used by both the app-level system BackHandler and `MessagingChatScreen.onBack`. It clears the active chat route and unconditionally increments `messagingReadRefreshToken`.
- The existing `MessagingHomeScreen` refresh-token effect immediately reloads conversation summaries through `MessagingHomeRepository.loadConversations()`. No new polling, duplicate Realtime channel, send-path change, schema/RLS change, or UI redesign.
- Source and documentation are committed together. Cloud Debug Build is requested by the commit message `[cloud-build]`; device/runtime regression remains pending user testing.


## 23. 2026-12-10 — App-scoped live Chat List synchronization

- The previous Chat List Realtime subscription was owned by MessagingHomeScreen; it was disposed whenever the user opened a conversation. The earlier chat-exit refresh-token change alone did not provide background synchronization during the chat session and the user confirmed it did not solve the issue.
- Moved the single MessagingHomeRealtimeSubscription to app-level MessagingNavigationEffects, scoped to the authenticated user/session. It now remains connected while navigating between Chat List, an active Message Screen, and other app tabs, and is stopped/recreated on session disposal/change.
- Relevant Realtime events trigger the authoritative MessagingHomeRepository.loadConversations() loader. Successful results refresh the shared in-memory/encrypted disk cache, unread badge and Chat List cache-observation token. The Chat List screen now observes this shared cache and no longer owns a second Realtime socket.
- Added a 250 ms event debounce to coalesce bursts and moved the 45-second missed-event reconciliation to the app-level effect. Returning from an active chat immediately displays the latest cache and performs one targeted reconciliation.
- No message send/outbox, receipt state machine, message-screen Realtime, RPC, database schema/publication, RLS, or UI redesign change.
- Commit requests the Debug Cloud Build. Build and two-device runtime verification status must be recorded separately; successful compilation does not prove live Realtime behavior.


## 24. 2026-12-10 — App-scoped Chat List synchronization build correction

- The first Debug Cloud Build for Section 23 caught compile-time issues before APK assembly: the app root needed the MessagingHomeRepository import, and the app-level effect used delegated rememberUpdatedState values without importing the Compose getValue delegate.
- Corrected the app-root import and accessed rememberUpdatedState values explicitly through State.value, avoiding a delegate dependency.
- A fresh Debug Cloud Build is required for this correction. Do not mark the implementation build-verified or device-verified until the new run and two-device test complete.


## 25. 2026-12-11 — Race-safe Chat List summary cache hardening

- User reported a subtle remaining two-device case: a newly received message updates the live Chat List; opening that row and immediately returning can expose a stale conversation preview.
- Source inspection found two concrete cache races in MessagingHomeRepository: (1) loadCachedConversationsAsync/cachedConversations could load an older encrypted disk snapshot and overwrite a newer in-memory snapshot; (2) overlapping conversationSummaries REST calls committed in completion order, so an older request finishing last could roll back the latest summary.
- Added per-user monotonically increasing request generations. Only the newest request generation may publish a REST result; JWT refresh retries preserve their original generation. Superseded results cannot update cache or screen callbacks.
- Disk hydration is now cold-start fallback only and never overwrites an already-existing in-memory snapshot. Synchronous cached reads prefer memory first.
- Summary publication preserves a cached last-message preview when its timestamp is newer than the incoming REST row, then sorts by last-message timestamp. Unread counts and presence remain server-authoritative so read actions and presence transitions are not blocked by a max-value merge.
- No change to message send/outbox, message-screen Realtime, receipt handling, Supabase schema/RPC/RLS/publication, or UI styling/navigation. The existing app-scoped Realtime invalidation channel and chat-return reconciliation remain.
- Build/device verification pending. Required test: device B receives a new preview; tap that conversation; immediately Back; verify the exact latest preview/order remains visible with no loading flash. Also test repeated rapid open/back, overlapping REST responses, read/unread transition, offline cache hydration, reconnect and two-account isolation.

## 26. 2026-12-11 — Immediate message-to-Chat-List preview synchronization

- Fixed the missing state handoff between the message cache/outbox and the repository-owned Chat List preview.
- App-scoped Realtime now publishes complete incoming messages INSERT rows into the shared conversation summary immediately, then keeps the existing debounced REST summary refresh for unread counts, presence and other server-authoritative fields.
- Message history/cache hydration also reconciles its newest cached message into the conversation preview. The outgoing optimistic message publishes its preview synchronously before background encrypted outbox persistence begins, so an immediate Back after Send still shows that reply.
- Canonical server acknowledgement with the same client_message_id replaces the optimistic local ID while preserving delivery/read monotonicity. Older unrelated message timestamps cannot roll back a newer preview; a locally observed message invalidates summary requests that began before it.
- No send RPC, durable outbox behavior, receipt logic, message-screen Realtime, Supabase schema/RLS/publication, or UI styling changes.
- Verification: Cloud Debug Build and user two-device rapid open/back testing pending. Required scenarios: receive then open/back without replying; receive then send a reply and immediately back; rapid repeat; offline cached history; delivery/read tick progression; unread count and presence reconciliation.



## 2026-12-18 — Current Production Release baseline and v1.0.3 preparation

- Verified live published baseline: GitHub Release `v1.0.2`, VersionName `1.0.2`, VersionCode `3`, package `com.teddy.bpositive`.
- Live `main/update.json` points to the v1.0.2 asset and verified SHA-256 `fa33740416f184b9e369b7a4e62444694d395b1f0a374645163745c4154d182f`; `minimumSupportedVersionCode` is still `1`.
- Next Release source configuration is prepared as VersionName `1.0.3` / VersionCode `4` in both `app/module.toml` and `cloud-build/build.gradle.kts`.
- v1.0.3 Release workflow is owner-triggered manually: Actions → Android Cloud Release Build → Run workflow on `main`. Required Production Release secrets must already be configured; never send them in chat.
- Do not change `update.json` until the downloaded v1.0.3 APK is inspected for package, version, file size, SHA-256 and Production signing-certificate continuity. Keep `minimumSupportedVersionCode` unchanged. The user publishes the GitHub Release manually; do not create a Release/tag or upload assets on the user's behalf.
- Production Cloud Release Build was verified successful: run **50291017437**, artifact **17222509272**, source commit `1ed0eca81489af24273eb6808d922442cc36eb7f`. The owner's supplied APK was byte-for-byte identical to the APK extracted from that Actions artifact.
- Verified APK: `TeddyWebAppCloudBuild-release.apk`, 11,432,239 bytes, SHA-256 `ad900185c17b0fd3d80e0659b0a9031f904f59d7db374b740d66a0c7a76201db`; package `com.teddy.bpositive`, VersionName `1.0.3`, VersionCode `4`, compile SDK 36.
- APK v2 signing certificate fingerprint `78:AD:2D:DC:C3:53:CB:A0:0B:42:A1:13:F8:BA:F2:50:4D:CE:BE:95:43:6E:ED:90:76:72:C6:2F:E8:FB:60:D7` matches the established Production Release certificate; the v2 signed-data signature verified.
- GitHub Release publication and `update.json` update are still pending the owner uploading this verified APK. Do not update metadata until the public Release asset URL and digest are confirmed.


## 2026-12-18 — v1.0.3 Release published and updater metadata synchronized

- Owner confirmed publication; verified live GitHub Release: https://github.com/teddypro1/Teddy-WebApp/releases/tag/v1.0.3.
- Release asset `TeddyWebAppCloudBuild-release.apk` is publicly available; size **11,432,239 bytes**; GitHub digest **`sha256:ad900185c17b0fd3d80e0659b0a9031f904f59d7db374b740d66a0c7a76201db`**. This exactly matches the APK previously verified against Production Cloud Release run **50291017437** / artifact **17222509272**.
- Root `update.json` on `main` now advertises VersionName `1.0.3`, VersionCode `4`, the public v1.0.3 APK URL and matching SHA-256. `minimumSupportedVersionCode` remains `1`.
- Metadata commit and Release-history documentation commit are recorded in GitHub; fetch live `main/update.json` to confirm current values before future Release work.
- Publication and asset integrity are verified; do not claim device-side in-app update/install testing unless the user separately reports it.


## 2026-12-18 — Instant composer and recipient durable ACK

- The chat composer now expands from local Compose state and requests focus/keyboard without waiting for repository or network work.
- Foreground Realtime delivery ACK is sent only after the complete message is persisted in the account-scoped encrypted SQLite cache.
- FCM delivery ACK queue now verifies canonical message persistence, fetching the full server row when needed, before updating the recipient receipt. Immediate processing is attempted; JobScheduler remains the durable retry/recovery path.
- ACK processing is single-flight per process. Diagnostic timings cover incoming persistence and recipient ACK completion without logging message content or tokens.
- No Supabase schema, RPC, RLS, Realtime publication, trigger, Edge Function, FCM payload, or signing/version metadata changed.
- Cloud Debug Build is requested by the implementation commit. Two-device foreground/background, offline/reconnect, process-death and duplicate-event verification remain pending.

## 2026-12-18 — Cursor-based chat history pagination

- Initial online chat history loads the newest 100 server messages and their receipt rows.
- Scrolling near the oldest end requests additional 50-message pages with keyset pagination on `(created_at, id)`, avoiding offset drift when new messages arrive.
- Older pages merge into the latest in-memory/encrypted local cache snapshot, preserving concurrent Realtime events and pending outgoing messages. The reverse-layout LazyColumn retains stable message keys and the user's reading anchor.
- Loaded pages continue to be persisted in the account-scoped encrypted SQLite history and remain available offline.
- Existing message send/outbox, recipient durable ACK, receipt state machine, Realtime contract, Supabase schema/RPC/RLS, notification pipeline and composer are unchanged.
- Build and two-device/deep-history runtime validation are pending until the Cloud Debug Build and owner testing complete.

## 2026-12-18 — Chat scrolling and rendering performance optimization
- Updated `MessagingScreens.kt` to reuse a remembered reverse-order message view and memoize per-row timestamp/date parsing and formatting, reducing repeated work during list recompositions.
- Older-message prefetch now begins when the visible range is within 16 rows of the oldest end (previously 8), allowing more time for the next page to arrive while preserving the current visible anchor.
- Jump to Latest now guards against rapid repeated taps launching competing scroll animations and continues to use Compose `LazyListState.animateScrollToItem(0)` for virtualized long-distance movement.
- Explicitly preserved the existing reverse-layout list, stable message keys, cursor pagination, SQLite cache, scroll anchoring, Realtime ingestion, receipt state, send/outbox, and delivery ACK behavior. No backend schema or release-signing metadata changed.
- Runtime performance profiling on physical devices and long-history stress verification remain pending; no measured frame-time or WhatsApp-equivalence claim is made.


## 2026-12-18 — Priority-aware immediate message send path

- Added a dedicated durable-enqueue executor and bounded fast-send executor for newly tapped messages, isolated from general pending-outbox scans/retries.
- New messages claim the existing account-scoped in-flight key before queue visibility, persist to encrypted SQLite, then call the existing idempotent send RPC directly.
- Persistent JobScheduler remains the crash/offline/transient-failure recovery path. Server acceptance is reconciled monotonically; existing receipt and ACK behavior remains.
- No Supabase schema/RPC/RLS/trigger/Edge Function, push payload, SQLite schema, UI layout, scroll behavior or release metadata changed.
- Cloud Debug Build and device-level latency/two-account delivery verification remain pending.


## 2026-12-18 — Dependency-first message send scheduling refinement
- Split the durable outbox row write from encrypted conversation-list preview bookkeeping. The durable message row remains a hard prerequisite; preview update is deferred until after the direct fast-send path has been dispatched.
- Deferred preview writes preserve an already accepted/delivered/read state and refuse to overwrite a newer conversation preview if they race with a fast server acknowledgement or a subsequent message.
- Added send executor queue-wait and deferred preview timing diagnostics. JobScheduler recovery, idempotency, receipt monotonicity and existing backend contracts are unchanged.
- Android Cloud Debug Build and physical two-device latency/failure verification are required; no measured speedup is claimed.
- The Send-button's optimistic conversation preview now updates in-memory UI state without synchronous SQLite persistence. The disk preview update is deferred until after the direct network send has been submitted; the durable encrypted message row remains the hard dependency before network dispatch.


## 2026-12-23 — One-to-one audio call foundation
- First audio-call scope is direct one-to-one only. Group calls, video calls and group messaging are explicitly deferred.
- Added pure Kotlin call lifecycle state machine and unit tests in `messaging/domain/AudioCallStateMachine.kt`.
- Prepared (not deployed) `supabase/migrations/20261223030000_audio_calls_signaling_foundation.sql`: participant-only RLS, RPC-only state/signaling writes, direct-conversation validation, per-user busy-call serialization, expiry and Realtime publication.
- Added `messaging/media/WebRtcAudioEngine.kt` for audio-only WebRTC SDP/ICE and audio routing; added the pinned WebRTC SDK and required manifest permissions.
- Not yet implemented: Supabase call-signaling client/Realtime subscription, phone-button wiring, incoming-call FCM, microphone foreground service, short-lived TURN credentials, and real two-device verification.
- Do not apply the migration to production until the user explicitly approves the reviewed SQL/RLS changes. No production schema was changed by the code commit.


## 2026-12-23 — Audio-only WebRTC package-size refinement
- Use `io.github.webrtc-sdk:android-prefixed-stripped:150.7871.09` for the first audio-only implementation; this avoids bundling unused software video codecs. Package imports use `livekit.org.webrtc`.


## 2026-12-31 — Google OAuth Branding verification follow-up

### Completed / confirmed
- Google Sign-In implementation remains merged into `main` and was previously tested successfully by the owner on the installed Debug APK. Do not treat the current branding review as a blocker to the already-working sign-in flow.
- Google OAuth consent-screen publishing status was set to **In production** by the owner.
- Google Data Access Verification Center previously stated that verification is not required because the app is not requesting sensitive or restricted scopes. The app uses the basic sign-in identity scopes (`openid`, `email`, `profile`).
- Branding information was entered and saved by the owner: app name Teddy Web App, homepage `https://teddy-website.pages.dev/`, privacy policy `https://teddy-website.pages.dev/privacy/`, terms `https://teddy-website.pages.dev/terms/`, logo uploaded, and contact/support information supplied by the owner. Do not store personal email addresses or OAuth client secrets in this public document.
- The first Branding verification attempt reported: the homepage URL `https://teddy-website.pages.dev/` was not registered to the owner. Google instructed the owner to verify homepage ownership and wait 24 hours before retrying.
- To support Search Console ownership verification without requiring the owner to upload the HTML file, added `web/google34bd30eff1817a8e.html` with the exact Google-provided verification content. Commit: `943e02f593be63685d74465b3cb736e9d0d91a61` (message: `Add Google Search Console ownership verification file`).
- The owner opened `https://teddy-website.pages.dev/google34bd30eff1817a8e.html` and confirmed Google Search Console displayed **Ownership Verified** for the URL-prefix property `https://teddy-website.pages.dev/`.
- Google then sent a generic Search Console “Get started” email. This is an informational onboarding email confirming the site is listed in Search Console; it is **not** an approval notice for Google OAuth Branding verification.
- After Search Console ownership was verified, the owner reports submitting another Branding re-verification request. Current Branding review outcome is **pending / not yet confirmed**.

### Important limitation / risk
- Search Console verification confirms ownership of the specific URL-prefix property `https://teddy-website.pages.dev/`; it does not establish that the owner owns Cloudflare's shared parent domain `pages.dev`.
- Therefore Search Console ownership verification may help Google's re-check, but it does not guarantee Google OAuth Branding verification will pass. The shared-domain issue may still be raised.
- Do not invent a success probability or percentage. No reliable approval-rate data is available for this specific setup.
- The owner prefers to avoid buying a custom domain and wants free options prioritized. Do not pressure the owner to purchase a domain.
- If Branding verification is rejected again for shared-domain ownership, explain the limitation clearly and evaluate free alternatives. Do not mark Branding as verified unless the Google Verification Center explicitly confirms approval.

### Next-session handoff
1. Open Google Auth Platform Verification Center: `https://console.cloud.google.com/auth/verification` and select the correct Google Cloud project (`Teddy Web App`).
2. Check the latest **Branding verification** status and any reviewer feedback. The owner has already submitted re-verification; do not submit another request unless the current result or Google instructions justify it.
3. If still pending, wait for Google's review and check again later. The earlier Google message instructed waiting 24 hours after Search Console ownership verification before retrying; the owner has since reported that a re-verification request was submitted. Record the actual submission/result rather than assuming timing or approval.
4. Keep the distinction clear: Search Console Ownership Verified ≠ OAuth Branding Approved.
5. Do not change OAuth client IDs, Supabase Google provider secrets/settings, app source, or working sign-in configuration merely to address the Branding review unless a specific verified issue requires it.
6. Never request or record the Google OAuth Client Secret. It is already configured directly in Supabase.



## 2026-12-31 — v1.0.6 Release preparation handoff

- Live GitHub Release baseline checked: `v1.0.5`, VersionName `1.0.5`, VersionCode `6`, package `com.teddy.bpositive`.
- The published v1.0.5 APK asset is `TeddyWebAppCloudBuild-release.apk`, size **45,580,260 bytes**, SHA-256 `5e31e9887225e66ed440dc260d7d92896760999c77eca1190f033f0af08f4b44`. Live `update.json` matches this release; keep its active metadata unchanged until the next APK is built, inspected and published.
- Next Release source configuration is prepared as VersionName `1.0.6` / VersionCode `7` in both `app/module.toml` and `cloud-build/build.gradle.kts`.
- Release notes must be based on the actual included changes; no What's New claims have been finalized in this preparation.
- Owner-triggered workflow: Actions → **Android Cloud Release Build** → Run workflow, selecting `main`. The workflow uses Java 17, Gradle 8.13, Android SDK 36 and the configured Production Release signing secrets.
- Expected artifact APK filename: `TeddyWebAppCloudBuild-release.apk`.
- After the owner downloads the artifact, verify package, versionName, versionCode, file size, SHA-256 and signing-certificate continuity. The owner publishes the GitHub Release manually. Only then update `update.json` in a separate commit with the exact public asset URL and verified APK checksum.
- `minimumSupportedVersionCode` remains `1`; do not change it without explicit approval.
- Current status: source version bump and documentation preparation only; no Release Build, APK verification or GitHub Release publication is claimed.


## 2026-12-31 — Chat notification custom sound implementation

- Owner supplied and tested the custom audio asset `water_drop.wav`; the committed Android resource is `app/src/main/res/raw/water_drop.wav`. The original candidate remains in `docs/notification-sound-candidates/water_drop.wav`.
- Chat notifications now use dedicated Android channel ID `teddy_chat_messages_v3`. The channel is configured with the bundled WAV using notification audio attributes; the new ID is intentional because Android notification-channel sound settings are immutable after channel creation.
- `TeddyFirebaseMessagingService.kt` selects v3 for chat notifications. On Android O and newer, channel configuration controls sound. On pre-O devices, the chat notification builder applies the custom sound and vibration defaults. Non-chat notification sound behavior and the separate incoming-call channel are preserved.
- Chat notification vibration remains enabled. The user installed/tested a Debug build and confirmed the custom sound plays; their observed sequence was vibration first, then sound. Source inspection found no intentional timer/delay between notification posting and alert configuration. Exact simultaneous screen presentation and speaker playback cannot be guaranteed by the app; Android/OEM scheduling, audio startup, device settings and Do Not Disturb may affect perceived timing.
- The implementation was initially corrected after a Kotlin compile error caused by a misplaced `.setWhen(timestampMs)` chain. Fix commit: `081486ade34c6c57a9c41a1f14255ddeb3820cdb`. Build-trigger commit: `746fac5a430b6e0a372860e123358b5376ff6ab7`.
- Verified Android Cloud Build run **52984056584** completed with conclusion **success**. Repository Hygiene run **52984056723** also completed successfully. This verifies the source build, not a published Release.
- Existing installations that have not installed a build containing the v3 channel and bundled audio will continue using the previous chat channel/system-default notification sound; they cannot play the new custom WAV. Users need an updated compatible APK for the custom sound. Do not change `update.json` or publish a Release as part of this notification change without the usual owner-led release and APK/signing verification.
- User observed the custom sound on the tested device. Further device testing should include locked screen, background/terminated app, DND/volume/channel settings, and multiple rapid incoming messages. Do not claim identical timing across all Android devices.

## 2026-12-31 — Background update capability assessment (proposal only)

- The app already has an in-app updater that checks metadata, downloads an APK, verifies SHA-256 and launches Android's Package Installer. The existing behavior must be distinguished from unattended self-installation.
- A future enhancement can automatically check for updates in the background and download a verified APK, subject to Android background-execution, network and battery restrictions. It can then notify the user and launch the Package Installer when the user taps Install.
- Ordinary Android apps cannot silently replace themselves or guarantee unattended installation on consumer devices. The Package Installer requires user/system approval unless the device is provisioned under an eligible managed-device/device-owner arrangement. Google Play In-App Updates is an alternative only if distribution moves to Google Play and the app meets Play requirements.
- Proposed safe UX: background check with throttling/backoff; Wi-Fi/mobile-data policy and battery/network constraints; verify package identity, signing-certificate continuity, versionCode and SHA-256; stage download with resumable progress; notify when ready; install only after explicit user action. Keep current launch-time check as fallback and preserve optional/mandatory update policy.
- Status: **not implemented**. No WorkManager/background downloader, automatic APK staging, install prompt notification, Play in-app update integration, or silent-install capability was added by this documentation update. Design and implement only after the owner approves the desired behavior and data/network policy.

## 2026-12-31 — Admin scheduled and image push notifications

- Added the public.scheduled_push_notifications queue with owner-scoped admin records, Asia/Dhaka timezone metadata, statuses (pending, processing, sent, failed, cancelled), delivery counts, timestamps and a link to normal notification history.
- The queue has RLS enabled and direct anon/authenticated table privileges revoked. Admin actions go through the scheduled-push-admin Edge Function, which validates the current Auth session and checks the user against public.admin_users on every request.
- Added an atomic FOR UPDATE SKIP LOCKED claim RPC. A processing lease older than 10 minutes is marked failed for manual review rather than silently remaining stuck or being automatically resent. The scheduled-admin-push-dispatch pg_cron job invokes the worker every 30 seconds through pg_net. Its independent shared secret is stored in Supabase Vault as scheduled_push_worker_secret; it is not committed to source control. The worker verifies this secret through a service-role-only RPC before claiming work.
- Added a public-read, server-upload-only notification-images Storage bucket, limited to 1 MiB and JPEG/PNG/BMP. The Edge Function accepts image uploads only after Admin authentication. Only URLs from this bucket are accepted for push delivery.
- The scheduled-push-admin Edge Function handles image uploads, schedule creation/list/cancel and dispatch. Scheduled sends preserve in-app inbox copies, normal notification history and per-device delivery attempts.
- Updated send-push-notification so immediate admin broadcasts can also include an uploaded image. FCM notification payloads include the image URL and the data payload carries type=admin_broadcast and image_url.
- Updated the Android Admin Panel with image selection/preview, Bangladesh local date/time scheduling (YYYY-MM-DD HH:mm), scheduled queue listing, refresh and pending cancellation. Listed timestamps are rendered in Asia/Dhaka local time. Selected image can be used for either immediate broadcast or a scheduled broadcast. The Android repository routes schedule/list/cancel actions to the dedicated scheduled-push-admin function and keeps existing immediate-send/history actions on send-push-notification.
- Updated TeddyFirebaseMessagingService to download small HTTPS notification images with a 1 MiB cap and short timeouts, then render a Big Picture notification when the app is foregrounded. For background delivery, FCM receives the standard notification image field.
- Verification performed: queue table exists; bucket exists with the expected public-read and MIME/size restrictions; cron job is active and running every 30 seconds; pg_net responses show HTTP 200 with success=true and claimed=0 while the queue is empty; invalid scheduler secret is rejected; Supabase critical issue scan returned no critical findings.
- The first Cloud Debug compilation exposed two source issues in the new Android UI path (a generic upload-result type inference and an escaped newline in Compose state declarations); both were corrected. The subsequent Debug build is the authoritative verification for the corrected source.
- Caveats: no real recipient broadcast was sent during verification. Admin-authenticated upload/schedule/cancel flows and an end-to-end image push still require device testing. A new Android Debug APK is required before the Admin Panel controls and foreground image renderer are available on a device. Do not run or publish a Release workflow without separate explicit approval.

### Verification addendum — 2026-12-31

- Scheduler health test: inserted one temporary due queue item targeting a deliberately nonexistent email. The 30-second cron worker claimed it, the Edge Function marked it failed with “One or more selected recipient accounts no longer exist”, and the temporary row was deleted. No real user or FCM device was targeted.
- Unauthenticated schedule-creation probe returned HTTP 401 with “Missing user session”; no queue row was created.
- The corrected Android source passed messaging unit tests and assembled a signed Cloud Debug APK in GitHub Actions run 53005984680 (conclusion: success). Artifact: teddy-webapp-debug-e2670c44b72b40885d5a0115c716a37f652616ed (37,798,975 bytes; expires 2027-01-07).
- This confirms compilation and packaging only. An administrator must still install the Debug APK and test authenticated image upload, schedule creation/cancellation, a real scheduled delivery to a controlled test account, and foreground/background image rendering before production Release approval.


## 2027-01-02 — My Life 2027 personal tracker (initial implementation)

- User approved 2027 as the first tracked year and selected Settings as the app entry point.
- Settings now contains a My Life 2027 card and opens the dedicated daily tracker screen.
- Added `app/src/main/kotlin/com.teddy.bpositive/data/MyLifeRepository.kt` and `ui/screens/MyLifeScreen.kt`.
- Added canonical migration `supabase/migrations/20270102091421_my_life_2027_personal_tracker.sql`; applied to Supabase project `axklmzuepqcbxsbxvtdn`.
- Added `public.daily_life_entries`, unique per user/date, with JSONB payload, draft/in-progress/completed status, timestamp trigger and index.
- RLS enabled; four owner-only CRUD policies use `(select auth.uid()) = user_id`. Table privileges revoked then explicitly granted to authenticated; anon SELECT privilege verified false.
- Temporary transaction-based RLS probe returned one visible row for the simulated owner and confirmed owner-only filtering; transaction rolled back. No real daily-life records were inserted. The two migration filenames were aligned with the exact versions recorded by Supabase's migration ledger.
- Critical Supabase security issue scan after schema creation returned no critical findings.
- Initial UI included the daily form and month history; it was subsequently expanded with Usage Access import, yearly calendar, trends, CSV export and derived calculations as documented in the expanded implementation section below.
- Privacy boundary: app Admin Panel and other signed-in accounts cannot read another user's entries. This is RLS isolation, not end-to-end encryption; Supabase project owners/operators with direct database privileges remain privileged infrastructure administrators. Diary payloads must never be logged.
- Cloud Debug compilation and packaging later passed (see final verification below); device-level save/load/history and permission-flow validation remains pending.
- Feature details and remaining scope: `docs/features/MY_LIFE_2027.md`.


## 2027-01-02 — My Life 2027 expanded implementation

- Added a dedicated opt-in Android UsageStats importer in `MyLifeUsageStats.kt`; declared `PACKAGE_USAGE_STATS` in the manifest. The app only reads the selected date after the user grants Android Usage Access and taps Import; it does not collect continuously or in the background. The imported total and Top 5 app labels/durations remain in the form until the user saves the diary record.
- Added full-year 2027 history loading (at most 366 daily rows), a 12-month calendar heatmap with selectable dates, yearly and monthly summary metrics, completed-day streak, average recorded mood, monthly expense/vocabulary/study trend bars, and user-initiated CSV export through Android's document picker.
- Refined form controls: separate prayer status and time for all five prayers; explicit choice fields for Duolingo and special-day status; numeric keyboard and range/non-negative validation for mood, counts and expenses; proper date-picker restricted to 2027.
- Added one-time access-token refresh and retry for My Life REST calls through the existing encrypted Supabase session manager. Requests and payloads are never logged.
- Updated `docs/features/MY_LIFE_2027.md` with the completed scope and limitations.
- Cloud Debug build verification later passed (see final verification below). Device-level Usage Access, CSV export and real-account data round-trip tests remain pending; do not claim these user journeys are fully verified until tested on device.


- Settings entry point now requires a signed-in account; signed-out users see an explanation instead of opening a dead-end tracker.
- Cloud Debug verification requested for this full expanded feature set. No Release workflow has been dispatched.


- Final screen structure: three tabs — Overview, Daily log, History. The app opens on Daily log; calendar/history date selection routes into that date's form.
- Save-time calculations: overnight sleep duration from previous-night bedtime to today's wake time; nap duration from start/end; English word count from non-empty vocabulary lines when the count is blank; expense total from line-leading amounts when the total is blank. Explicit values take precedence.
- Added monthly completed-day consistency, completed-prayer counts, monthly mood averages, annual mood averages, study-time trends, expenses and vocabulary trends.
- Final Cloud Debug workflow run `53278517431` completed successfully on commit `10b2f5757f39aa7b087f2fca5bf2371783bd6897`; messaging unit tests, Debug APK assembly and artifact upload all passed.
- Artifact: `teddy-webapp-debug-10b2f5757f39aa7b087f2fca5bf2371783bd6897`, 37,903,349 bytes, expires 2027-01-09. Workflow page: https://github.com/teddypro1/Teddy-WebApp/actions/runs/53278517431
- No Release workflow was started. User/device validation of Supabase save/load, Usage Access permission/import, calendar navigation and CSV export remains outstanding.
