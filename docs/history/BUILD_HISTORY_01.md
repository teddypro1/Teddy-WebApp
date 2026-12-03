# Teddy-WebApp — Build & Implementation History

Last reconstructed: 2026-11-24. This file records the major implementation path, not every tiny commit. Commit references are shortened for readability; open the linked GitHub commit for the exact diff.

## How to read status

- **Committed** means the code or migration is present in Git history.
- **User-confirmed Build** means the user explicitly reported a successful local Build.
- **User-reported device test** means the user described a real-device test as successful.
- A commit alone is not proof of successful compilation, deployment, migration application or device behavior.

## Foundation and UI architecture

The app began as a native Android application in package `com.teddy.bpositive`, using Kotlin and Jetpack Compose. The initial project was intentionally built as a simple UI before cloud/backend integration. Later implementation separated large screen and utility code into focused files.

Notable early commits recorded in the prior project history:
- Build A foundation — `4d4670aa44`
- Build B UI components — `0cd3b5ead7`
- Home screen extraction — `fa33bee2f7`
- Profile editor extraction — `9ae6ab1242`
- Navigation and deletion dialogs — `b740483140`
- Workspace top app bar — `13376202a1`
- Workspace top app bar fix — `66aeeaf0b8`
- Theme extraction — `de528607f1`
- Note utility extraction — `6a2b0a09f7`
- Note utility fix — `51ab8c81db`
- Warning fixes — `a49fba608e`
- README licensing update — `edb02ddfa7`
- README project overview update — `d43cb3aa4a`

The app subsequently gained Supabase email/password authentication, encrypted session persistence, account-scoped local notes, cloud notes/profile APIs, offline pending sync, realtime subscriptions and conflict detection/recovery. These behaviors are summarized in the master file and README; always inspect live source before modifying them.

## Admin and push notification development (Builds 1–10)

Commit history from 18–19 Nov 2026 shows the following implementation sequence:

### Admin foundation and notification controls
- Added admin-gated notification backend and admin-only notification history endpoint.
- Added Android administrator dashboard and authenticated admin notification repository.
- Integrated Admin Panel navigation, with visibility restricted to verified admins.
- Restricted test-notification controls to verified admins and guarded admin navigation against stale account-switch state.
- Added custom push broadcast preparation and audience migration, then a confirmed all-user custom push composer.
- Added selected-user and all-user audience controls, recipient parsing and confirmation flow.
- Added secure targeted/broadcast push audience support.
- Added searchable admin user directory and server-side directory access; service-role profile-directory read grant followed.
- Relevant commits include `32e21e0d4c`, `ccd2a5fa03`, `0f77c709ab`, `1e110d9019`, `3bc00aaa46`, `906c2b64d1`, `8cd493c679`, `7788f9511a`, `9857722bdd`, `ed36ab4b9d`, `2756d63680`, `5f11905e12`, `a66b0e458a`, `a5ba5f1978`, `41f1afd8c7`.

### FCM token lifecycle and delivery diagnostics
- Added token freshness/rotation handling and synchronization of refreshed tokens with Supabase.
- Added persistent per-device FCM delivery diagnostics, detailed per-device results in Admin Panel and diagnostics Edge Function updates.
- Hardened stale-token cleanup error handling and granted the backend required cleanup permissions.
- Added notification analytics, searchable history and security review in Admin Panel; followed by Material 3 compatibility and safe-area/responsive layout fixes (Builds 5–7).
- Relevant commits include `b2ad8a02ed`, `ae0aa1a030`, `16ed23edc2`, `7927de3a15`, `532fc27d9c`, `bf6f3a8a78`, `4bbf016fb5`, `56954edebb`, `bc59049a11`, `7b00acc883`, `b7b2cbf473`.

### Build 10 — searchable user directory
- Added secure user directory repository, searchable selection UI, load/refresh flow, Edge Function source and service-role read grant.
- Commit group: `2756d63680`, `5f11905e12`, `a66b0e458a`, `a5ba5f1978`, `41f1afd8c7`.

## Build 11 — installation-scoped device registry

Commit group on 19 Nov 2026:
- `4dff58510e`: stable app installation identity.
- `f63f41f365`: register FCM tokens through secure installation registry.
- `75a617b9e0`: authenticated installation device registry.
- `39a3d14420`: installation-scoped registry migration.
- `1751f49309`: token rotation and sign-out cleanup hardening.
- `da54c8bc36`: service-role upsert privilege hotfix.

Purpose: track device tokens per app installation rather than treating one account as having only one device token; improve rotation and sign-out cleanup.

## Build 12 — in-app notification inbox

Commit group:
- `83dc64a3a3`: inbox repository.
- `0294de351b`: inbox screen.
- `711d715b74`: Inbox navigation tab.
- `e41e7598e9`: per-account inbox integration.
- `11c706d4cb`: persist in-app notifications for target accounts.
- `b5f3cd2473`, `2a85205455`, `c07bb37edb`, `111b235c0d`: persistence reporting, secure inbox table and admin feedback count.

Purpose: retain notifications inside the app for each targeted account and expose an Inbox screen.

## Build 13 — FCM topic preferences and broadcast

Commit group:
- `fc6fc146a1`: secure per-user FCM topic preferences.
- `ab8a8dcd2b`: secure topic-management Edge Function.
- `371d4295e3`: allow topic notification history audiences.
- `7369fa582a`: Android topic subscription repository.
- `30a5cb0538`: topic preferences in Settings.
- `532da1a813`: load/update signed-in user's topic preferences.
- `87e8a38ebd`: Admin topic broadcast controls.
- `cd73cfc827`: connect Admin topic broadcast to secure server action.
- `e2c8e12637`: align topic history audience and secure delivery.
- `83f27b0921`, `f8dbad8d5c`, `9155d3dea9`: default preferences to opt-in.
- `fed7e0dfa1`: label topic broadcasts in notification history.
- Later fixes: `26c4b2d4a6` (upsert conflict target), `720b5b3286` (exclude topic receipts from per-device parser), `08faf24d00` (clarify topic history delivery status).

Purpose: user-controlled topic subscriptions default to opt-in, plus secure Admin topic broadcast.

## Build 14 — structured per-device delivery tracking

- `d50a1d4288`: structured per-device FCM delivery tracking.
- `197e0e254b`: align migration filename with applied version.
- `5d098a233e`: retain legacy per-device history details.
- Related migration: `20261120044420_build14_notification_delivery_tracking.sql`.

The diagnostic model distinguishes per-device attempts and results. A successful FCM HTTP 200 means accepted by FCM, not proof of visible device display.

## Security maintenance after notification features

- `2de00653b0`: tighten public grants and indexes.
- `d72ecbf43e`: make notification topic defaults opt-in.
- Earlier security migrations and their applied status are listed in [SUPABASE_HISTORY.md](SUPABASE_HISTORY.md).

## In-app update system (Builds 15–20)

### Build 15
- `2ec4f75f8b`: account-independent update checker.
- `2b5d172547`: correct metadata branch URL.
- `59bcaf27cd`: clean deprecated Android API warnings.
- User-confirmed Build success is recorded in prior project context.

### Build 16
- `289733cbe2`: optional and mandatory update prompts.
- User-confirmed Build success is recorded in prior project context.

### Build 17
- `0e5ef6a0ff`: remove redundant update metadata null check.
- User-confirmed Build success is recorded in prior project context.

### Build 18
- `0ebcc18313`: APK download and SHA-256 verification.
- `8124b59bb8`: verified in-app update download flow.
- `725bcdaf1e`: secure APK installer access.
- `de4cd01fda`: FileProvider cache paths.
- User confirmed Build success and reported successful update download/verification/installer behavior.

### Build 19
- Production metadata URL corrected to the raw `main` branch update.json URL.
- Main merge commit: `6f5621ac45` (PR #3).
- User confirmed the production URL fix was merged; Build confirmation should be tied to the relevant user report rather than inferred from the commit.

### Build 20 and v1.0.1
- Version bumped in `app/module.toml` to 1.0.1 / versionCode 2.
- Merge commit: `706f9d13cf` (PR #4).
- User explicitly confirmed successful Build on branch and after pulling main.
- User published v1.0.1 and tested in-app update flow, reporting download, SHA-256 verification, package installer and installation succeeded.

## Build 21 — Settings manual update check (user-confirmed successful)

- `15826afa4f`: manual check bypasses the same-day Later suppression and holds loading state for at least 1,200 ms.
- `e2e1c5d43e`: AnimatedContent fade feedback and removes obsolete future-download/install message.
- Both changes are on current main history.
- **User-confirmed:** On 2026-11-20, the user confirmed that Build 21 built successfully and all tests were completed.

## Working policy

Only `main` is used. Older commits may have been developed via temporary branches before the user made the final main-only decision; this historical fact does not change the current policy. No new branches should be created.


## Build 22 — full-screen Note Reader & Editor (user-confirmed Build successful)

User-approved scope:
- Keep Note List as a short preview only.
- Tapping a note opens a separate full-screen detail screen in Reading Mode.
- Long content scrolls vertically; tapping title/body or Edit enters Editing Mode.
- Save updates local note and uses the existing queued Supabase sync path.
- Add note color and basic formatting shortcuts.

Implementation on `main`:
- Added backward-compatible local `colorHex` note property and persistence.
- Note cards open the reader; preview remains truncated.
- Added full-screen reader/editor and hidden app top/bottom navigation while viewing a note.
- Removed the old 3,000-character note content guard.
- Added color palette and Markdown insertion templates. The content is still plain text; rendered rich Markdown is not implemented yet.
- Preserve locally stored note color when refreshing note data from Supabase. Color does not sync across devices.
- No Supabase migration or schema modification.

Commits:
- `e28271bf27` note model color field
- `df0e3bbd14` local color persistence
- `9754947d9e` clickable colored note cards
- `afcf5d09dc` preview list
- `282ae2353f` detail screen
- `b8d2e0eab5` app integration
- `cfe9d753a8` preserve color on cloud refresh
- `c9db6b8fd1` remove old length counter
- `2c901c1d60` formatting shortcut templates

### Build 22 — Dark Mode note-card color correction (user-confirmed Build successful)

After the initial Build 22 implementation, the user reported that Note Cards remained white in Dark Mode because the card background continued using the saved light `colorHex`. The focused correction changed `NoteComponents.kt` so:
- Dark Mode Note Cards use `MaterialTheme.colorScheme.surface` and `onSurface`.
- Light Mode retains the selected per-note color.
- No database/schema change was made.

Commits:
- `df684cbd23` — initial text-contrast correction in Note Reader/Editor and Note Card.
- `08b02aec7f` — make Note Card background follow the active Dark Theme surface.

**User-confirmed:** On 2026-11-20, the user reported the color issue was working as expected and explicitly confirmed Build Successful after pulling the correction. This confirms the reported Build and the targeted visual fix only; it does not imply every Build 22 regression scenario (offline sync, realtime, conflicts, long-note persistence) was exhaustively tested.




## Build 22 follow-up — full Reader tap target (user-confirmed)

- Expanded the Reading Mode tap target so tapping the blank area of the reader also enters Editing Mode, not only the title/body text.
- Commit: `7b7bf8bc913c441592dba53843bf0683fa6783ba` is the preceding change-set baseline; follow-up commit recorded in GitHub history as the tap-target fix.
- **User-confirmed:** Build succeeded and the user tested that tapping the note content enters Editing Mode. The user has now approved replacing the current Home and Note List presentation, while leaving the Reader/Editor redesign for a later stage.

## New Home Landing Page and Notes List UI — user-confirmed Build successful

- Replaced the Home Dashboard UI with a feature landing page and Notes feature destination.
- Added a separate Notes list screen based on the user's supplied Google Keep screenshot: large Notes title, Checklist/Search/Settings icons at top-right, same-height rectangular cards, title, two-line ellipsized preview, and date/time format `dd MMM yyyy, hh:mm a`.
- Added a round bottom-right plus FAB. Header icons, FAB and note cards are deliberately inert until their destination screens and actions are designed in a later phase.
- Existing app-wide top bar and Global Bottom Navigation remain. Existing notes data, database, sync, pin/trash/conflict logic and Reader/Editor source remain; Reader/Editor visual redesign is explicitly deferred.
- Note list cards use the current theme's surface/on-surface colors, without per-note custom colors.
- Commits: `e05a48d536`, `61003e446b`, `f1767f7dfc`, `16e202dc4b`, `59da046916`, `fa2dac5102`, `c7aca95602`, `2b558efa03`, `24c79a9b45`, `137f27d293`.
- The dedicated Notes screen hides the workspace top bar so its own title/action controls occupy the reference positions; the Global Bottom Navigation remains.
- **User-confirmed on 2026-11-21:** Build completed successfully and the user tested the screen, supplying two screenshots. These screenshots are retained as the visual baseline for subsequent comparison and refinement.
- No Supabase migration or schema change.


## Build 24 — Source-style Collapsing Notes Header and Scroll Refinement (Build pending)

Reference: the user's 30.35-second source-app recording, sampled throughout. Expanded header shows a large Notes title above right-aligned Checklist/Search/Settings icons. Downward scrolling collapses the title and places the three icons on the same row. Upward scrolling expands the header only after the list reaches its top boundary. The final card should not leave a large artificial bottom gap.

Implemented in `app/src/main/kotlin/com.teddy.bpositive/ui/screens/NotesScreen.kt`:
- Nested-scroll connection collapses on downward scroll and expands on upward unconsumed scroll at the list top.
- Animated transition between expanded and collapsed header.
- Retains 104dp note cards, two-line ellipsized preview, timestamp, visual-only action icons, yellow FAB and global bottom navigation.
- LazyColumn bottom content padding reduced from 100dp to 8dp; Scaffold bottom-bar inset remains.
- No Landing Page, Reader/Editor, database or Supabase changes.

Commits: `05ad4253d023a388750af75820e6bebc1f32e14e`, `7260543d4080bb9026819ee83d770c95a88683a4`.

Source committed; CodeAssist Build and device testing pending user confirmation.


## Build 25 — Continuous Scroll-Driven Header (Build pending)

User confirmed Build 24 successful, then supplied a 24-second device recording showing abrupt header state changes and unintended first-card movement during collapse. Recording inspected at sampled intervals.

Implemented in `NotesScreen.kt`:
- Replaced Boolean header state with continuous `collapseProgress` (0..1).
- Header height, Notes title font size/position and action-row position now interpolate directly with scroll distance, so slow finger movement produces gradual shrinking.
- Nested scroll consumes downward movement to collapse the header before LazyColumn receives the remaining drag; first card should not independently scroll during this phase.
- Upward expansion is consumed progressively from unconsumed upward scroll after the list reaches its top.
- Note cards, icons, FAB and global navigation retained.

Commit: `aea5df26b6af0ef59743fa9e5f329377b37234ff`.

Build and device verification pending user confirmation.


## Build 26 — Smooth scroll-linked Notes title scaling (user-confirmed successful)

After Build 25, the user reported that the header itself moved smoothly but the `Notes` title looked unstable/jittery while shrinking. The user requested that title scaling match the exact scroll speed and remain smooth during slow or fast gestures.

Implemented in `app/src/main/kotlin/com.teddy.bpositive/ui/screens/NotesScreen.kt`:
- Text layout now remains fixed at 34sp with a 40sp line height.
- `graphicsLayer` scales the rendered title continuously from 1.0 to `26/34`, using a top-left transform origin.
- Avoids changing the Text composable's font size on every scroll update, reducing repeated text measurement/layout work that could produce jitter.
- Scale and title position remain driven by the same `collapseProgress`; no time-based animation or easing is inserted, so the visual response remains directly coupled to scroll distance.
- No other screen, card, navigation, FAB, data, database or Supabase behavior changed.

Commit: `e85900fea7872a9d134eb3a35725fe60eb2b8c28`.

User confirmed Build 26 successfully built. Device testing showed the title was somewhat more stable but still not sufficiently smooth, so a deeper Compose phase-optimization was prepared in Build 27.


## Build 27 — Compose phase-optimized scroll-driven Notes header (implementation committed; Build pending)

The user confirmed Build 26 successful but reported only a modest improvement in title smoothness. Inspection of the live source showed `collapseProgress` was read in composition by `NotesScreen`, causing the screen subtree to be recomposed on every nested-scroll update.

Implemented in `NotesScreen.kt`:
- `collapseProgress` remains a `MutableFloatState`, but is passed to the header as `State<Float>` without reading its value during composition.
- Header height reads progress inside a custom `Modifier.layout` measure block.
- Title and action-row positions read progress inside placement lambdas.
- Title scale reads progress inside `graphicsLayer`, preserving fixed Text measurement and updating the rendered layer.
- The intent is to confine invalidation to measure/placement/draw phases and avoid recomposing the Notes screen and LazyColumn for every scroll delta.
- Nested-scroll math and visual geometry, note cards, action icons, FAB and bottom navigation are otherwise unchanged.

Commit: `1ec5ff1f53948e8741d7047900e77b548091fb4b`.

CodeAssist Build/device verification pending. Test gradual and rapid drag, reversing direction mid-motion, repeated collapse/expand, first-card stability and list scroll performance. No database/Supabase changes.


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

Source committed directly to `main`. **User confirmed Build 28 successfully completed**, but reported that the title smoothness still did not reach the expected level. No Supabase/database changes; live Supabase remained ACTIVE_HEALTHY with the existing 18 migrations.


## Build 29 — Header-first two-stage scroll handoff (implementation in progress)

User requirement: scrolling down while the header is not fully collapsed must only collapse the header. The first note card can translate upward because the header above it becomes shorter, but the LazyColumn scroll offset must stay fixed. Even the scroll delta that completes the collapse must not also scroll the list in that same nested-scroll event; list scrolling begins on the next scroll delta after the header is already fully collapsed. Scrolling upward should scroll the list back to its top first, then expand the header.

Implemented in `NotesScreen.kt` by changing `onPreScroll`: while the header is not fully collapsed at the beginning of a downward nested-scroll event, it consumes the entire event and updates collapse progress. If that event completes the collapse, its remaining distance is deliberately discarded instead of being passed to LazyColumn; list scrolling starts only on the next nested-scroll event. Existing upward expansion remains after the list reaches its top. Commit: `0c01a24c37edf48418e3b2aef997b9c402f0e651`. Existing title draw-phase interpolation, header geometry, note-card UI, action icons, FAB and global navigation are preserved. No data, database, Supabase, Home Landing Page or Reader/Editor changes. CodeAssist Build/device verification pending user confirmation.


## Build 30 — Full-screen Note Reader/Editor (implementation committed; Build pending)

User supplied three source-app screenshots and approved a full-screen note experience. The first screenshot shows the editing state with Back, Undo/Redo and Save in the top row, plus a lower editing toolbar. The second shows Reading Mode with Back, Save, note title, date/time and character count, body, and a bottom action row. The third shows the expanded formatting toolbar.

Implemented directly on `main`:
- Replaced the previous generic Reader/Editor layout with a source-inspired full-screen layout.
- Reading Mode is the initial state. Title and body tap targets enter Editing Mode; title tap requests title focus, while body tap opens the body editor with cursor at the end when entering from the blank reading surface.
- The body field fills the remaining content area; normal text taps use BasicTextField cursor placement.
- Editing toolbar includes bullet/checklist/numbered insertion, bold, italic, underline and a local appearance palette.
- Save persists title/body/color through the existing local storage and queued Supabase upsert callback, hides the keyboard and returns to Reading Mode without leaving the open note.
- Notes LazyListState and header collapse progress are held in the parent route so the list can return to its prior scroll/header state after Back.
- No Supabase migration, schema modification, paid upgrade or production database operation.

Commits:
- `c252370c0138591ae45f6c4a98673b0b50d3b5f9`
- `2020243b2cc292a1a6a5279e0fbd3a80214cf334`
- `a27c2a2a8e3ae105ae55c495532a3c050b7b01ac`
- `fea2949e1b9158ba7c985895607ab21cdb7ede84`

Known incomplete secondary actions: reminder, export and share panels are currently placeholders; lock is session-only; delete remains through the existing Notes-list Trash action. These are not yet complete functional workflows.

CodeAssist Build and device verification pending user confirmation. Do not report Build 30 successful until the user confirms.


## Build 30 follow-up — Note Reader/Editor horizontal margin (user-confirmed successful)

- Reduced the Note Reader/Editor content horizontal padding from 24dp to 22dp without changing the visible layout otherwise.
- Commit: `873dead37b946308fc0b7759a54024cbcd01052d`.
- **User-confirmed on 2026-11-21:** CodeAssist Build completed successfully.
- No Supabase/database changes.

## Build 31 — Note Reader/Editor ripple removal and full-width margin tap target (implementation committed; Build pending)

Implemented in `NoteDetailScreen.kt`:
- Suppressed Material 3 ripple feedback and Foundation indication feedback throughout the Note Reader/Editor screen.
- Added tap handling to the full-width content container while retaining the 22dp horizontal visual margin. Taps anywhere in the full content region that are not handled by the title/body controls—including horizontal margins and metadata/spacing areas—enter Editing Mode and place the body cursor at the end; title/body tap handling is retained.
- Editing remains blocked while the note is locked. Header and bottom action controls keep their dedicated actions.
- Commits: `c4c095294e84fd79f5f2a692bab356715723c513`, `970a7926ff3d0abc01851d79f530bf20b5ff4467`.
- CodeAssist Build and device testing are pending user confirmation. A commit is not evidence of a successful Build.
- No database, Supabase, migration or paid-plan changes.


## Build 31 — Note Reader/Editor ripple removal and full-width tap target (user-confirmed successful)

- Removed visible ripple feedback throughout Note Reader/Editor while retaining the 22dp visual content margin.
- Taps across the full content region, including the horizontal margins and spacing areas, now enter Editing Mode; title/body tap behavior remains dedicated.
- CodeAssist initially reported `LocalIndication provides null` as a nullable-type error and a missing `}` at the end of `NoteDetailScreen.kt`. The source was corrected by removing the invalid LocalIndication entry, keeping `LocalRippleConfiguration provides null`, and adding the missing closing brace.
- Final fix commit: `e3800c58e0ea9616a7302719c1c2254c7de99859`.
- **User-confirmed on 2026-11-21:** Build completed successfully; ripple was removed and tapping across the screen entered Editing Mode.
- No Supabase/database/schema changes.


## Build 32 — Note Reader/Editor top-bar alignment and toolbar icons (implementation committed; Build pending)

- Changed the top bar to use the same 22dp horizontal inset as the note content, aligning Back at the left and the action group against the right edge.
- Added custom-drawn outline icons matching the supplied reference: Back arrow, bookmark in Reading Mode, Undo/Redo arrows and yellow Save checkmark in Editing Mode. No external icon dependency was added.
- Kept `.imePadding()` on the screen's root content column. This keeps the Editing toolbar above the keyboard while the IME is visible and lets it return to the bottom when the keyboard is hidden, without exiting Editing Mode.
- Commit: `31da483988dbb89e4271208b72a5b4cba35fea54`.
- **User-confirmed on 2026-11-21:** CodeAssist Build completed successfully. Follow-up device testing exposed alignment, reading-scroll and keyboard-toolbar defects; Build 33 addresses them.
- No Supabase/database/schema changes.


## Build 33 — Note Reader/Editor alignment, reading scroll and keyboard toolbar (single commit; Build pending)

- Replaced Material `IconButton` controls in the top bar with exact 24dp clickable icon bounds. This removes the default minimum touch-target inset from the visual alignment calculation: the Back icon now starts at the 22dp content inset, and right-side icons end at the matching 22dp inset. Tap targets match the icon bounds and do not add visual padding.
- Added vertical scrolling to the Note content region. Scroll gestures move through long notes in Reading Mode; tap gestures remain the entry to Editing Mode, while the existing body text position calculation is retained for cursor placement.
- Removed vertical `weight` constraints from children inside the scroll container and gave the body area a 240dp minimum height so the scrollable column can measure content correctly.
- Added `android:windowSoftInputMode="adjustResize"` to MainActivity. The screen's existing root `.imePadding()` now receives the keyboard resize/inset and keeps the Editing Toolbar immediately above the keyboard. When the keyboard hides while Editing Mode remains active, the toolbar returns to the bottom of the screen.
- Build 32 successful confirmation was recorded in Master Documentation and Build History in this same commit.
- **Build 33 CodeAssist Build and device verification are pending.** Do not mark successful until the user confirms.
- No Supabase/database/schema changes.


## Build 34 — Compose UI Preview additions (single commit; user-confirmed successful Build)

- Added `@Preview` composables at the end of 14 existing UI Kotlin files (17 Preview composables total), covering components, dialogs, screens and light/dark theme previews. Sample data and no-op callbacks are used for static UI inspection.
- Only the 14 UI Kotlin files were changed for the implementation; no non-UI source, Gradle, manifest, Supabase or database files were changed.
- Single implementation commit: `e75317c71ab453cd909012a8e3673ea860b3b835`.
- **User-confirmed on 2026-11-22:** CodeAssist Build completed successfully.
- CodeAssist's Preview Interpreter separately reported unresolved/ambiguous calls while parsing dependencies such as `InboxRepository`, `SupabaseProfilesApi` and `SupabaseAuth` (including `firstOrNull`, `ifBlank`, `contains`, `toRequestBody`, `optJSONObject`, `optString`, `has` and `android.os.Handler`), followed by dependent declarations not being lowered. These diagnostics affect Preview interpretation and do not establish that the Android app Build failed.
- Follow-up Preview isolation commit: `d6f87570ac184def609074db9ce81547f432eed8`.
- Replaced the Preview composables in `NotificationInboxScreen.kt`, `ProfileScreen.kt`, `AdminPanelScreen.kt`, and `WorkspaceScreens.kt` with standalone sample-data UI and no-op callbacks. No runtime/backend code was changed by this follow-up.
- **User-confirmed on 2026-11-22:** All four affected file previews render successfully: Notification Inbox, Profile, Admin Panel, and Workspace (Trash and Settings). Screenshots were supplied for the first two; the user confirmed the other two also work.
- These are static Preview representations and are not proof of exact parity with runtime UI.
- No Supabase/database/schema changes.


## Build 35 — Restore Note Reader/Editor scrolling baseline (Build pending)

- Compared `NoteDetailScreen.kt` at `409c7b16ca020553f654e33d71d7d6c643d7eafc` with the current source. The only intervening code difference was the added conditional bottom padding of 120dp in Editing Mode and 24dp in Reading Mode.
- Removed that extra padding only. The existing IME animation wait, caret rectangle calculation, viewport visibility check and `animateScrollBy()` logic remain unchanged.
- Commit: `1210f4aff094f1b95cb8df286936f3f8037096f5`.
- No unrelated source, database, Supabase, migration or configuration changes.
- CodeAssist Build and device testing pending user confirmation.


## Build 36 — Notes Selection Mode and Dedicated Notes Settings (user-confirmed successful)

- Checklist icon now opens Selection Mode. Each visible Note Card receives a checkbox; tapping a card toggles selection. The selection header shows the selected count and provides All/None, Delete and close actions.
- Bulk Delete is connected to the existing `syncNoteDelete` path for each selected note, removes the selected IDs from the local notes collection and invokes the existing save path.
- The Notes Settings icon opens a dedicated Notes feature Settings screen, separate from the app-wide Settings screen.
- Notes Settings currently provide Compact Cards, Larger Text, Newest First / Oldest First sorting, and Reset to Default. Preferences persist locally using SharedPreferences.
- Search filtering by title/content remains combined with the displayed list and selected sorting order.
- Source commits:
  - `9d5c5643ab76bbe9a5f8d060cffb056a0009c80a` — Selection Mode and dedicated Notes Settings.
  - `ee4a9e22298fcb1ef2a6b6321576754397b534c3` — Bulk Delete connected to existing delete synchronization and save flow.
  - `79406bdcec6d2c40a0284a1195cec0d2383af92d` — Settings navigation/import polish; hide Notes FAB while Settings is open.
- **User-confirmed on 2026-11-23:** “Successfully Build Completed!” This confirms the CodeAssist Build completed. No separate exhaustive device regression test has yet been reported.
- Archive was not implemented because the current Note model does not expose a verified archive workflow.
- No Supabase schema, migration, production database, app-wide Settings, or paid-plan changes.


## Build 37 — Note Card long-press action dialog (user-confirmed successful)

- Added long-press on a Note Card to open a dialog with Pin, Lock / Encryption, Share, Delete and Close options.
- This is presentation-only; the option callbacks currently close the dialog and do not yet perform note actions. Selection Mode behavior remains separate.
- File: `app/src/main/kotlin/com.teddy.bpositive/ui/screens/NotesScreen.kt`.
- Commit: `5045f3c32e82be44505e8862b50551a1f8393e1f`.
- **User-confirmed:** CodeAssist Build completed successfully (2026-11-23).
- No database/Supabase changes.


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

- **User-confirmed on 2026-11-24:** “Successfully Build Completed!” CodeAssist Build completed successfully, as explicitly reported by the user.
- Connected the long-press Note Card action dialog:
  - Pin / Unpin uses the existing pin-toggle, local save and synchronization path.
  - Pinned cards show a compact custom Canvas pin glyph.
  - Delete opens a confirmation dialog and then moves the note to Trash through the existing delete synchronization path and local save flow.
  - Share launches Android's native `ACTION_SEND` text chooser with the note title and content.
- Lock remains intentionally inactive. Selecting Lock shows that Secure Vault setup is not connected and that the note has not been encrypted.
- Files changed:
  - `app/src/main/kotlin/com.teddy.bpositive/ui/screens/NotesScreen.kt`
  - `app/src/main/kotlin/com.teddy.bpositive/MainActivity.kt`
- Source commits:
  - `1338e68d7f4446af57974b1f21449baffb6370e0` — Note action callbacks, delete confirmation, pinned-card indicator and custom pin glyph.
  - `cb77c777dc95d8a181a6c7a563ef6e9a79a6581b` — Pin, delete and Android share action wiring.
  - `162af7489945d26e94cd51eeb05092b053d56903` — Lock prerequisite messaging.
  - `a89526142c6c6cefaddaee5cd8d88f0737b32a1b` — Explicit notice that notes are not encrypted because Vault is not connected.
- No Supabase schema/migration, production database or paid-plan changes. Existing `public.notes.is_pinned` and `deleted_at` fields were reused; no database write was made.
- This Build confirmation is not an exhaustive device regression test or a security audit. Secure Vault UI, persistence, recovery and end-to-end note encryption remain future work; do not describe Lock as functional.


## Build 41 — Pinned Note Card indicator and tap-to-unpin (user-confirmed successful)

- **User-confirmed on 2026-11-24:** CodeAssist Build completed successfully.
- Replaced the pinned Note Card's bookmark-like marker with a custom Canvas pushpin glyph; no new dependency.
- Tapping the pinned indicator now unpins the note through the existing toggle callback. The dialog's Unpin action remains available as an alternative.
- File: `app/src/main/kotlin/com.teddy.bpositive/ui/screens/NotesScreen.kt`.
- Source commits: `20990cab635c128a19516288978d21e5edf04438`, `cd7f2fc68c0fd78be2a2da89b473311f1c539a1c`.
- No Supabase/database/schema or paid-plan changes.
- Secure Vault and end-to-end note encryption are not implemented; Lock remains inactive. Build success is not a security audit or exhaustive regression test.

## Build 42 — Secure Vault setup and local envelope persistence (user-confirmed successful)

- **User-confirmed on 2026-11-24:** “Successfully Build Completed!” The user explicitly confirmed that CodeAssist completed the Build.
- Added a Secure Vault setup screen reachable from app Settings. Setup requires a Master Password (minimum 12 characters) and confirmation, generates a Recovery Key, and requires the user to re-enter that key before saving. The Recovery Key is displayed during setup for the user to copy and store.
- For an existing Vault, the screen verifies the Master Password using the existing cryptographic helper.
- Added `NotesVaultStorage.kt`: account-scoped Vault envelope persistence in an app-private no-backup file, encrypted at rest using Android Keystore AES-GCM. Writes use a temporary file and rename; storage errors are surfaced, and failed saves are handled to preserve the prior file where possible.
- Temporary password character arrays and the setup-returned master-key byte array are cleared after use.
- Files added/changed:
  - `app/src/main/kotlin/com.teddy.bpositive/security/NotesVaultStorage.kt`
  - `app/src/main/kotlin/com.teddy.bpositive/ui/screens/SecureVaultScreen.kt`
  - `app/src/main/kotlin/com.teddy.bpositive/ui/screens/WorkspaceScreens.kt`
  - `app/src/main/kotlin/com.teddy.bpositive/MainActivity.kt`
- Implementation commits on `main` (latest: `48c7a08ab99dafcb0a041142211ad0b93b6a9854`):
  - `ebd3b6` — Initial account-scoped Vault storage.
  - `651b43` — Secure Vault setup screen.
  - `af57223b6c1d5986259eb280f3b3d5cc008aa90a` — Secure Vault Settings entry.
  - `03d957e8bc3a53d481f11a832da255ff0859647f` — Vault route/navigation.
  - `63617766e7c06802db268613ec39bc7a585ab177` — Encrypted no-backup local file storage.
  - `fc4e6a214bed8ba7006f94e9d413cab5cc67bcce` — Clear temporary password arrays.
  - `2cb4e81e4c27f60767b81b2dd9c55ea6eb94217e` — Preserve existing Vault file if save fails.
  - `48c7a08ab99dafcb0a041142211ad0b93b6a9854` — Safe storage-failure handling; latest implementation commit.
- No Supabase schema, migration, production database or paid-plan changes.
- Scope limitations: Recovery-Key unlock UI, multi-device Vault-envelope synchronization, password-change/recovery flows and Note Lock integration are still pending. Existing notes are not encrypted by this Build; Lock remains inactive. Build success confirms compilation as reported by the user, not a cryptographic audit, hardware-backed Keystore guarantee or exhaustive device regression test.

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

## Build 46 — In-memory Vault Unlock Session Foundation (USER-CONFIRMED SUCCESSFUL)

- User explicitly confirmed CodeAssist Build success on 2026-11-24.
- Added `security/VaultSessionManager.kt`: holds a defensive copy of the unlocked 256-bit Vault master key in process memory only, scopes it to one user ID, exposes defensive copies for consumers, and zeroes the held key on lock/replacement.
- Master Password and Recovery Key unlock flows now store the unwrapped key in this in-memory session manager and clear the temporary returned byte array.
- `MainActivity.onStop()` clears the in-memory Vault key when the app leaves the foreground; sign-out clears it explicitly.
- Files: `security/VaultSessionManager.kt` (new), `ui/screens/SecureVaultScreen.kt`, `MainActivity.kt`.
- Commits: `14cfaf952dfff9c04c53c4a63838186dc25fc773`, `929784b47c6115d54080f1c6b776ce1dfdab0b4c`, `9cca657531fd6cfc3d05c3a1a999704190542e10`, `6e33afa529d71984a50c19c6a3d417e3b2cc91a8`.
- User-reported Build compilation success. No separate on-device lifecycle/key-memory test report was supplied.
- Limitations: Note Lock is not wired. Note title/content remain plaintext in local storage, pending sync metadata and Supabase. No note encryption, unlock UI, timed auto-lock or database change in Build 46.

## Build 47 — Versioned Encrypted Note Payload Codec (USER-CONFIRMED SUCCESSFUL)

- User explicitly confirmed CodeAssist Build success on 2026-11-24.
- Added `security/NoteEncryptionCodec.kt` as a versioned serialization boundary for encrypted note title/content fields.
- Codec requires an unlocked Vault session for the matching user ID, obtains a defensive master-key copy, encrypts title and content independently with the existing AES-256-GCM field primitive (fresh nonce per field), and clears its key copy in `finally`.
- Decode authenticates both fields and fails closed on unsupported format, malformed ciphertext, wrong key or tampering. JSON contains `format_version`, encrypted `title`, and encrypted `content`.
- New file: `app/src/main/kotlin/com.teddy.bpositive/security/NoteEncryptionCodec.kt`.
- Commit: `a0a73eab627b2f23d55df9ca09e3359d89e684b4`.
- User-reported Build compilation success. No separate runtime encryption/decryption or tamper test report was supplied.
- Limitations: codec is not connected to local note storage, pending sync, Supabase, realtime, conflict handling, search or UI. Existing notes remain plaintext; Note Lock is not active. No database change.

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


## Build 49 — Secure Vault Local Notes Migration Action (CodeAssist Build pending)

- Added an explicit action to the Secure Vault Unlock screen: `Prepare Encrypted Local Copy`.
- The action requires the matching account's Vault to be unlocked in `VaultSessionManager`, then invokes `EncryptedLocalNotesStorage.stageLegacyMigration()` for the current user.
- Displays progress and result states: verified encrypted copy with note count, existing snapshot, no legacy local notes, or safely stopped error.
- Original plaintext local notes are not deleted or overwritten. This Build does not cut over the active Notes UI or change the Supabase notes table; cloud notes remain plaintext.
- File changed: `app/src/main/kotlin/com.teddy.bpositive/ui/screens/SecureVaultScreen.kt`.
- Commit: `b1188192b3f43078d5d84e1d1d758755a06a22f2`.
- CodeAssist Build and device migration tests pending user confirmation.

## Build 50 — Encrypted Offline Sync Queue Migration Preparation (USER-CONFIRMED BUILD SUCCESS)

- Added `data/EncryptedNoteSyncQueue.kt`, an account-scoped encrypted snapshot for pending note sync records. Note title/content are encrypted through `NoteEncryptionCodec`; operation, local/client IDs, pin state and cloud metadata remain queue metadata.
- Added `stageLegacyMigration()`: requires the matching user's Vault to be unlocked, copies pending legacy queue records, decrypts and compares each title/content and key metadata against the original, persists the encrypted snapshot, then reads it back and authenticates it again.
- Added `loadStagedRecords()` to read/decrypt the staged snapshot only while the matching Vault is unlocked.
- Added a Secure Vault screen action, `Prepare Encrypted Offline Queue`, with progress/result feedback.
- The original plaintext queue is deliberately preserved. This is a staged migration only: `NoteSyncRepository` and existing queue producers/consumers still use the legacy queue. No active queue cutover, local notes storage cutover, Vault startup gate, cloud note encryption, or Supabase schema change is included.
- Files added/changed: `app/src/main/kotlin/com.teddy.bpositive/data/EncryptedNoteSyncQueue.kt`, `app/src/main/kotlin/com.teddy.bpositive/ui/screens/SecureVaultScreen.kt`.
- Implementation commits: `6a533217663e4c8698e3dfa7b435dcc19e7f0b16` (encrypted queue migration class), `c6dce0f91ac66dd744b6adbdfd94d66c595b88e9` (Vault UI action), `db6a4e124b8f19f3563519d1764b94108976baef` (strict comparison against legacy records).
- No Supabase migration, production database mutation or paid-plan change.
- **User confirmation (2026-11-24):** “Successfully Build Completed!” CodeAssist Build completed successfully, as explicitly reported by the user. Runtime migration execution/count was not reported.
- The active sync queue is still plaintext; this milestone only prepares a separate encrypted snapshot. Do not describe active sync as encrypted until a later cutover is implemented.

## Build 51 — Encrypted Offline Queue Migration Integrity Hardening (CodeAssist Build pending)

- Hardened the staged encrypted queue migration so an existing snapshot is compared against the complete current legacy queue and refreshed when the legacy queue has changed.
- Verification compares decrypted title/content, local note ID, client ID, operation, pin state, cloud note ID and cloud updated timestamp before persistence and after read-back.
- Added strict snapshot metadata/type validation and authenticate/decode validation before loading staged records.
- The legacy plaintext queue remains the active queue; no queue cutover or note encryption activation is included. No Supabase schema/production database or paid-plan changes.
- File: `app/src/main/kotlin/com.teddy.bpositive/data/EncryptedNoteSyncQueue.kt`.
- Commit: `c741818ab6c1551586cbe0b0f651c62c0fe1a8a8`.
- CodeAssist Build and runtime migration verification pending user confirmation.


## Build 42 — ChatMessageArea tail and timestamp refinement (2026-11-30; Build pending)

- User reported that the preceding ChatMessageArea Build completed successfully, but the device screenshot still showed tail geometry, timestamp placement and clipping/spacing defects.
- Refined the compact Canvas tail to overlap the bubble edge and adjusted its size/curve. Replaced fixed inline metadata placeholder widths with a width derived from the displayed timestamp and optional outgoing ticks; increased placeholder height, centered its contents and reduced the trailing gap before metadata.
- Preserved the full preview conversation and existing component architecture. UI-only change; no backend or Supabase changes.
- Commit: `f766e8586394c41a9e1222f78f11819dc4e64496`.
- CodeAssist Pull/Build and on-device visual verification are pending. The user's successful Build report refers to the previous revision, not this commit.


## Build 43 — ChatMessageArea bottom-right timestamp and integrated tail (CodeAssist Build pending)

- Replaced the inline timestamp appended after message text with a dedicated metadata row aligned to the bubble's bottom-right. This keeps the timestamp in a stable location for both single-line and multiline messages and avoids overlapping/cropping the message's final line.
- Rebuilt the bubble outline using one `GenericShape` path per direction, integrating the tail into the same silhouette instead of drawing a separate Canvas flap.
- Preserved all preview messages, date separators, quote/reaction UI and existing component structure. UI-only; no backend or Supabase changes.
- File: `app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chat/ChatMessageArea.kt`.
- Commits: `7c30608e50ce7b7cae82d7f75955b0c97ee8c454`, `8d5b97dc8dcca3518c206ccee04589b7ad4d2cfd`, `2658cfe91ace44389ed775f105148a9c8148d444`.
- CodeAssist Pull/Build and on-device screenshot review are pending. Do not treat previous Build success as verification of these new commits.


## Build 44 — Chat bubble shape Density compile fix (CodeAssist Build pending)

- Fixed the reported Kotlin compile errors caused by calling `Dp.toPx()` without a `Density` receiver inside the `GenericShape` builder.
- The composable shape factory now obtains `LocalDensity.current` and precomputes all dp-to-pixel dimensions using `with(density)`; the path builder consumes pixel floats only.
- No unrelated files or features changed. Build and device verification pending user confirmation.
- File: `app/src/main/kotlin/com.teddy.bpositive/ui/screens/messaging/chat/ChatMessageArea.kt`.
- Commits: `220c225def75636caa190bb11d1600778d14ea0a`, `8bc51232234d83abb6c1182a33c238f8af2e4229`, `e825c3560e0ca527dbae1d6b66e06284a39fcf52`.


## Build 45 — Chat bubble shape missing brace fix (CodeAssist Build pending)

- Fixed the syntax error where `ChatMessageAreaPreview` was parsed as a local function because the enclosing `chatBubbleShape` function lacked its closing brace.
- Added the missing brace after the `GenericShape` lambda. No other behavior or files changed.
- Commit: `bd34a0fbe40678d2d4435d24d650c9d550bbbbb2`.
- CodeAssist Build and device verification pending.

## Build 46 — ChatMessageArea content-sized bubbles and inline timestamp (CodeAssist Build pending)

- Removed the timestamp row's fillMaxWidth(), which was causing short message bubbles to expand unnecessarily.
- Replaced the separate full-width metadata row with inline timestamp/tick content. Its placeholder width is calculated from the actual timestamp and optional double ticks; message text can wrap and metadata follows the last line without forcing a full-width bubble.
- Kept the 88% maximum width for long messages.
- Refined the single-path curved top-corner tails for incoming and outgoing bubbles; all shape dimensions are converted with LocalDensity before entering the path builder.
- Restored the reply quote accent's 38dp height.
- UI-only change; no backend or Supabase changes.
- Source commits: cfd507432c42baf2ef4a0f6e53068f80737e4be6, 53335b28815695c33063247524b2032ee956b52b.
- CodeAssist Pull/Build and device Preview verification pending user confirmation.

## Build 46 — ChatMessageArea bubble width and timestamp correction — SUCCESS

- User confirmed "Successfully Build Completed!" after pulling the latest ChatMessageArea source.
- Build 46 is confirmed successful.
- Newly clarified UI requirement for the next refinement: show a curved tail only on the first bubble of each consecutive sender/direction group. Subsequent bubbles in the same group have no tail. Incoming first-bubble tail is top-left; outgoing first-bubble tail is top-right.
- Group membership must later be derived from adjacent message sender identity and grouping boundaries when backend data is connected; it must not be hardcoded as a property of every bubble.
- This grouping behavior is recorded as a requirement and is not yet implemented.
- No backend or Supabase changes.


## ChatMessageArea — incoming tail calibration (2026-11-30; CodeAssist Preview pending)

- User confirmed the preceding single centered custom bubble is visible in CodeAssist Live Preview and supplied a WhatsApp theme-preview screenshot to refine its Incoming tail.
- In `ChatMessageArea.kt`, replaced the earlier 11dp × 21dp top-left tail with a compact 4dp × 9dp curve. The new cubic Bézier segment transitions smoothly from the bubble's straight left edge to its top-left tip, approaching vertically at the body edge and horizontally at the top edge.
- Adjusted only the start content padding from 23dp to 12dp to preserve a proportionate inset beside the narrower tail. Sample text/time, body color, corner radius, max width, centering, wallpaper and all other source files remain unchanged.
- Commit: `f65637565f2cb1691cca5f913cf30e5350d221e4`.
- UI-only change; no backend or Supabase changes. User Pull and CodeAssist Live Preview review are pending. Do not treat this revision as built or visually accepted until the user confirms.


## ChatMessageArea — incoming tail slightly enlarged (2026-11-30; Build/Preview pending)

- User confirmed the prior 4dp × 9dp tail revision built successfully and preserved a smooth connection, but requested a slightly larger tail.
- Changed only tail width from 4dp to 6dp and height from 9dp to 13dp. Existing cubic Bézier geometry and all other bubble/UI properties remain unchanged.
- Commit: `7c074d74e7d1262f1b4be02f1f0d81b6832bd50f`.
- CodeAssist Pull, Build and Live Preview confirmation for this new revision are pending. No backend/Supabase changes.


## ChatMessageArea — incoming tail enlarged again (2026-11-30; Build/Preview pending)

- User requested the tail be made a little larger again after the 6dp × 13dp version.
- Changed only tail width from 6dp to 8dp and height from 13dp to 16dp. The existing cubic Bézier curve and all other bubble/UI properties are unchanged.
- Commit: `37be519e857970369951d2b9f57919d27e5ccba0`.
- CodeAssist Pull, Build and Live Preview confirmation are pending. No backend/Supabase changes.


## ChatMessageArea — tail enlarged after zoomed reference review (2026-11-30; Build/Preview pending)

- Re-examined the supplied WhatsApp theme-preview screenshot zoomed into the incoming bubble's top-left corner. The reference tail is a compact swept curve, blending into the top and left edges rather than a sharp triangle.
- Increased only the existing tail dimensions from 8dp × 16dp to 10dp × 18dp. Existing cubic Bézier control behavior and all other bubble/UI properties remain unchanged.
- Commit: `60a846d8a9b9c2c9275b217c7d3deedf0bfabdd3`.
- CodeAssist Pull, Build and Live Preview confirmation are pending. No backend/Supabase changes.


## ChatMessageArea — straighten lower tail edge (2026-11-30; Build/Preview pending)

- User requested a straight lower bend/edge on the incoming message tail rather than a curve.
- Replaced only the tail's cubic Bézier outer segment with a straight line from the tail/body junction to the top-left tip. Tail remains 10dp × 18dp; all other UI properties remain unchanged.
- Commit: `c2f4f8f3523d0f0fb3f47bda30a2de1c1c52578b`.
- CodeAssist Pull, Build and Live Preview confirmation are pending. No backend/Supabase changes.


## ChatMessageArea — remove remaining tail-base curve (2026-11-30; Build/Preview pending)

- User reported that a bend remained in the tail after the previous straight-line edit.
- Removed the remaining `quadraticTo` at the lower tail/body junction, replacing it with a straight line. The vertical and diagonal tail edges are straight; the main bubble corner curves remain unchanged. Tail remains 10dp × 18dp.
- Commit: `9213649455ef60a0c041e46d442c1dfecf5e2e55`.
- CodeAssist Pull, Build and Live Preview confirmation pending. No backend changes.


## ChatMessageArea — reduce incoming tail to restore text spacing (CodeAssist Build/Preview pending)

- Compared current and earlier source after the user reported that message text looked too close to the bubble's left edge.
- The start padding remained 12dp; the recent tail enlargement from 8dp × 16dp to 10dp × 18dp had reduced the visual gap beside the text.
- Restored tail dimensions to 8dp × 16dp without changing the 12dp start padding or other UI properties.
- Source commit: `46c329027bb695b0bac253df9d21f8dc4a7fb9e4`.
- CodeAssist Pull/Build and Live Preview verification pending user confirmation.


## ChatMessageArea — two-bubble WhatsApp theme screenshot recreation (CodeAssist Build pending)

- User re-uploaded the reference theme-preview screenshot (720 × 1600). The visible message area contains a centered "Today" chip, a left-aligned incoming gray bubble and a right-aligned outgoing pale-green bubble.
- Updated `ChatMessageArea.kt` from the single centered sample bubble to the two reference messages:
  - Incoming text: "Swipe left or right to preview more themes 🎨✨"; time "4:34 PM".
  - Outgoing text: "This will replace your existing default chat theme. Only you see your chat themes."; time "4:34 PM"; blue double-check marks.
- Added mirrored top-corner tail paths for incoming (top-left) and outgoing (top-right) bubbles, separate incoming/outgoing fill colors, and the date chip. Kept the existing preview wallpaper component and did not modify it.
- UI-only change. No backend, Supabase, database, authentication, messaging transport or unrelated UI changes.
- Source commits: `b741c72de140c7b1f945f4415e4b3323c96be0ab` (initial two-bubble implementation), `051d2f2441361b268c405e0840784e3286cb04dd` (simplified left/right layout).
- Documentation commits: `5f0920d9e96aab2fc8a71d359b56770296179480` (Project Context), `67c5aa3c7e5954381cb6faffbd121d98e6cc6ad1` (Build History).
- CodeAssist Pull, Build and Live Preview inspection are pending user confirmation. This change is not marked as Build successful.


## ChatMessageArea — CodeAssist Live Preview symbol resolution fix (Build pending)

- Fixed the reported preview interpretation errors by aliasing Compose layout `Box` as `ComposeBox` and graphics `Path` as `ComposePath`, then using those aliases at the date-chip and preview container call sites and for bubble path creation.
- Kept the two-message text, colors, tails, timestamp/ticks, spacing and all other UI unchanged.
- Source commit: `3820354aaeeeecd855f1bc923dbac279a93a92f4`.
- CodeAssist Pull/Build/Live Preview retest pending user confirmation. No successful Build is claimed.


## ChatMessageArea — remove Box from preview after alias resolution failed (Build pending)

- CodeAssist still reported `ComposeBox` as unresolved in the Preview function after the earlier import-alias attempt.
- Removed Box references from this file. Replaced the date-chip wrapper with a rounded Text background and simplified Preview to render ChatMessageArea directly on a white background. The isolated Preview no longer draws ChatWallpaper.
- Kept the two chat bubbles, text, colors, tail geometry, timestamp positions and outgoing ticks unchanged. Restored the required `drawBehind` import for bubble-tail drawing.
- Source commits: `2b4ccabeabdea93ecc471b29235a2a763f513a18`, `150d4dbb2bcc4afe3934950c7a8a38b8b3b2e301`.
- CodeAssist Pull/Build/Preview verification pending user confirmation.


## ChatMessageArea — restore pre-latest Preview-fix version

- User confirmed rollback target: commit `2b4ccabeabdea93ecc471b29235a2a763f513a18`, the version immediately before the latest Preview-fix follow-up.
- Restored the complete `ChatMessageArea.kt` file content from that commit. No unrelated source files changed.
- Revert commit: `a36bf36137533322b416459408900e047acd897b`.
- CodeAssist Pull/Build/Live Preview verification pending user confirmation.


## ChatMessageArea — restore missing drawBehind import (Build pending)

- Fixed the missing `drawBehind` import reported after rollback. The remaining `Dp.toPx`, `size`, and `drawPath` diagnostics were downstream of the drawing lambda not being resolved.
- Only added `import androidx.compose.ui.draw.drawBehind`; no geometry, padding, bubble colors, messages, preview wrapper or layout changed.
- Source commit: `3b53c4a8fd529b170060db3f40754d2698b3b9f1`.
- CodeAssist Build and Live Preview retest pending user confirmation.


## Build 52 — SVG-matched incoming message bubble tail in Teddy-WebApp (CodeAssist Build pending; 2026-12-03)

- Reused the SVG incoming-tail path already implemented and user-approved in Teddy-UI. Added shared `IncomingMessageBubbleShape.kt` with the original 8×13 curve, 8dp × 13dp default tail and 12dp corner radius.
- Applied the shape to incoming bubbles in both `ChatMessageArea.kt` preview and the active `MessagingChatScreen` list. Outgoing bubble shape remains unchanged.
- Adjusted incoming text start padding to account for the tail width and preserve the text inset. No backend, Supabase, realtime, authentication or message persistence logic changed.
- Source commits: `1fdcc5dc7f42f14ae255aa40185272e7a36d85ab`, `ad4320f6fa4bc5a4f351b17c69a485e4bc20be97`, `0a3707e2f55b62c213f75cf18714cf1286a619a8`.
- User confirmed: CodeAssist Build completed successfully. Live Preview/device visual verification was not separately confirmed.


## Build 53 — Port complete Teddy-UI incoming bubble behavior (USER-CONFIRMED BUILD SUCCESS; 2026-12-03)

- Added `IncomingMessageBubble.kt` with Teddy-UI's adaptive width behavior, native text rendering, measured timestamp placement, final-line fit rule, 4dp gap and 2dp inline timestamp drop. Colors follow Teddy-WebApp's Material theme.
- Applied the composable to live incoming messages and the theme preview. Reused the already verified 8×13 incoming tail shape.
- Outgoing bubble, messaging data flow, send behavior, realtime, Supabase and persistence were not changed. Teddy-UI does not contain a reusable outgoing-bubble component.
- Source commits: `b18b0eadc9001adfd73d29bda30f78bfde37d966`, `e15c5ac7c7b9e795f367118c4ab43b95fc3758b5`, `55241c75508f300a2a59af1d6b96c9e6253fbced`, `c858d193a532fd98e3c4ec2c7d9db95dc4727dd2`, `f66943a4681ca32699362a11fb937b898f3f0861`.
- **User confirmation:** CodeAssist Build completed successfully; user also reported that the incoming bubble now looks like WhatsApp. Live Preview/device test details were not separately specified.


## Build 54 — Chat List ripple, exact tick vectors and confirmed read-state refresh (IMPLEMENTED; BUILD PENDING; 2026-12-03)

- Ported the supplied HTML's exact single-tick, double-tick and pending-clock vector paths into the shared production `MessageStatusIndicator`.
- Chat List uses read blue `#009DE2`, light neutral `#667781`, dark neutral `#8696A0`; outgoing message bubbles retain read blue `#53BDEB`.
- Increased Chat List tick drawing size slightly to 19×16dp (from 18×15dp), keeping avatar at 48dp.
- Added explicit bounded Compose ripple and animated pressed-row background `#ECEFEF`, matching Teddy-UI's row interaction.
- Corrected unread badge modifier order: single-digit count is a centered 20dp circle; multi-digit count expands into a pill. Removed the outgoing `You:` preview prefix.
- Fixed the read-state refresh path: the chat screen now PATCHes all unread receipt rows for the authenticated recipient/conversation (not just the latest 100 loaded message IDs), requests the changed-row representation, and notifies MainActivity only when at least one row was updated. Returning to Chat List triggers a fresh conversation-summary RPC and cache update.
- No Supabase schema/migration, message send/outbox, notification, presence, realtime or authentication changes.
- **Changed source files:** `ConversationListItem.kt`, `OutgoingMessageBubble.kt`, `MessagingRepository.kt`, `MessagingScreens.kt`, `MainActivity.kt`.
- **Documentation:** `architecture.md`, `BUILD_HISTORY_01.md`, `PROJECT_CONTEXT.md`.
- **Build / Preview / device:** Not yet run or confirmed for this revision. User must Pull in CodeAssist, Build, then test row ripple, tick states/size, badge geometry, outgoing preview and unread count clearing after opening a conversation and returning.
- **Status:** Implemented-Unverified. No claim of compilation or runtime success.
