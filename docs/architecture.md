# Teddy-WebApp Architecture

Last reviewed: 2026-12-09.

## Current implementation status

Teddy-WebApp is currently an Android notes and personal-workspace application. The Android client uses Kotlin, Jetpack Compose and OkHttp. It communicates directly with Supabase for supported authentication, database, profile and realtime operations.

Supabase Edge Functions provide privileged server-side workflows for push notification operations, including device-token registration, topic management and notification sending. They are not a replacement for the Android client's direct Supabase data access; they are used where privileged server-side execution is required.

The separate website client and a shared Cloudflare Workers API remain future/planned work. They are not currently part of the deployed Android app request path. This corrects the earlier proposal below that described Workers as the active shared API.

## Current high-level request paths

```text
Android app (Kotlin + Jetpack Compose)
  ├── Supabase Auth
  ├── Supabase PostgreSQL / REST APIs
  ├── Supabase Realtime
  └── Supabase Edge Functions
        ├── FCM device-token registration
        ├── FCM topic preference management
        └── privileged push notification sending

Future / not currently deployed:
Website client ──> possible shared API (Cloudflare Workers) ──> Supabase
```

## Android client

- Native Android UI built with Jetpack Compose and Material 3.
- Local note persistence and account-scoped cache.
- Supabase email/password authentication and session handling.
- Cloud notes/profile APIs, offline pending synchronization and realtime updates.
- Conflict detection and recovery for concurrent/offline note edits.
- Admin Panel, notification inbox and in-app update UI.
- Networking uses OkHttp; profile images use Coil Compose.
- Session persistence uses Android Keystore-backed AES-GCM encryption.

## Supabase responsibilities

- Auth manages user identity and sessions.
- PostgreSQL stores notes, profiles, conflict records and notification-related data.
- RLS protects user-owned records.
- Realtime publishes supported database changes.
- Edge Functions perform privileged notification workflows without embedding service-role credentials in the Android app.

The exact live schema and migration ledger must be inspected before database changes. Historical table names and migration records are summarized in `docs/history/SUPABASE_HISTORY.md`.

## Security boundaries

- Android client must use only the publishable/anon client key; never embed service-role keys.
- Service-role credentials and FCM server credentials remain server-side secrets.
- RLS must enforce ownership for user data.
- Privileged notification operations must be authenticated and authorized server-side.
- Do not rely on UI-only checks for administrator authorization.
- Preserve account isolation in local cache, sync queues and realtime subscriptions.
- Keep secrets, tokens, passwords, signing files and private account information out of Git.

## Planned work (not implemented as current production request path)

- A browser-based website client.
- A shared API layer, potentially using Cloudflare Workers, if the project later requires a common contract across Android and web.
- Cross-client web/Android synchronization through the agreed backend contract.

These are roadmap concepts, not claims about the currently deployed architecture.

## Maintenance rule

When implementation changes, update this document from verified live source and deployed configuration. Distinguish planned architecture from implemented architecture.


## Messaging UI — Teddy-UI incoming bubble parity

- `IncomingMessageBubbleShape.kt` preserves the source 8×13 SVG tail as one continuous Compose silhouette, with an 8dp × 13dp tail and 12dp body radius.
- `IncomingMessageBubble.kt` ports Teddy-UI's full incoming-bubble behavior: adaptive maximum width, native Compose message text, timestamp measurement against the final message line, a 4dp inline gap, and the 2dp lower timestamp placement. It uses Teddy-WebApp's `MaterialTheme.colorScheme` so app theme colors remain authoritative.
- The same composable is used in the active `MessagingChatScreen` and the `ChatMessageArea` theme preview. Tail width is reserved in the text inset.
- Teddy-UI currently defines an incoming bubble only; it does not define a reusable outgoing-bubble component. Teddy-WebApp's existing outgoing bubble remains separate and unchanged.
- No messaging transport, Supabase API, database, realtime subscription, authentication, or message persistence logic changed.
- Implementation commits: `b18b0eadc9001adfd73d29bda30f78bfde37d966`, `e15c5ac7c7b9e795f367118c4ab43b95fc3758b5`, `55241c75508f300a2a59af1d6b96c9e6253fbced`, `c858d193a532fd98e3c4ec2c7d9db95dc4727dd2`, `f66943a4681ca32699362a11fb937b898f3f0861`. New CodeAssist Build and visual verification pending.


## Messaging Chat List — exact tick vectors, row ripple and read-receipt refresh (Build 54; 2026-12-03)

- `ConversationListItem.kt` now uses an explicit bounded Material ripple and an animated pressed background matching the UI Lab's `#ECEFEF` active-row feedback. The ripple is applied to the complete 76dp row.
- The production status indicator now uses the exact single-tick, double-tick and pending-clock vector path data from the supplied `WhatsApp Chat List & Tick States Prototype.html`. Chat List read ticks use `#009DE2`; sent/delivered/pending use `#667781` in light appearance and `#8696A0` in dark appearance. Chat-bubble read ticks retain their separate `#53BDEB` default.
- Chat List tick drawing size is increased slightly from 18×15dp to 19×16dp. Avatar remains 48dp.
- Corrected unread badge modifier order so the 20dp minimum applies to the outer green circle; multi-digit counts can expand to a pill. Outgoing previews no longer prepend `You:`.
- Read receipts are now updated for all unread receipt rows belonging to the authenticated recipient in the active conversation, rather than only message IDs from the latest 100 messages loaded into the UI. Existing receipt RLS and authenticated update permission remain authoritative; no schema migration was added.
- The PATCH requests a representation of changed rows. Only a successful response reporting at least one changed receipt increments the MainActivity refresh token. When the user returns to Chat List, `MessagingHomeScreen` reloads the summary RPC and refreshes the cached unread count.
- Offline behavior remains unchanged: the read-receipt update is attempted only when validated internet is available. No message-send, outbox, notification, presence or realtime protocol changes are intended.
- **CodeAssist Build / Preview / device regression:** Pending user Pull and Build. Do not mark this change verified until user confirms.


## Messaging Chat Screen performance and tick-shape refinement (Build 55; 2026-12-03)

- The outgoing bubble's SENT state now draws the left-hand single-tick subpath extracted from the same legacy double-tick vector used by the restored Chat Screen double tick. DELIVERED/READ continue to draw the complete double tick; the legacy animated pending clock is unchanged.
- Message-list refresh avoids assigning a new UI list when refreshed message data is equal to the current list.
- Read-receipt updates are keyed to the latest incoming message ID and screen lifecycle rather than the entire messages list, preventing outgoing-message refreshes and receipt-only state changes from repeatedly issuing the same conversation-wide read PATCH.
- Initial positioning uses a non-animated scroll once. Subsequent automatic scrolling animates only when the user was already near the bottom; reading older messages is no longer interrupted by incoming list updates.
- Realtime message/receipt events are coalesced over a 300ms window. Presence-table events update presence only instead of triggering a full message-history and receipt reload.
- No Chat List visuals, message sending/outbox, notification routing, authentication, Supabase schema, or RLS behavior changed.
- **CodeAssist Build / device performance verification:** Pending user Pull and Build. Do not claim smoothness or runtime success until the user tests the new build.


## Messaging runtime UX optimization (Build 56; 2026-12-03)

- Message history cache writes and successful outbox acknowledgement persistence now run on a dedicated single-thread worker, keeping SQLite and Android Keystore encryption work off the Compose main thread. The worker preserves write ordering.
- The in-memory message cache is checked before disk, and unchanged message lists are not re-encrypted and written again.
- Removed a redundant first cache write during successful history loading; the merged server + pending list is persisted once.
- Receipt history loading is scoped to the newest message page by message IDs instead of fetching every receipt in the conversation.
- LazyColumn message rows now declare stable incoming/outgoing content types to improve item reuse, and message timestamp formatting reuses a formatter rather than allocating one per composed row.
- Chat entry renders in-memory messages immediately while encrypted disk-cache loading runs asynchronously; message enqueue and pending-outbox reads are also off-main-thread. Overlapping history refreshes are coalesced into at most one trailing refresh rather than allowing concurrent duplicate fetches.
- No UI styling/layout, Chat List visuals, message send protocol, offline outbox semantics, notifications, authentication, Supabase schema, or RLS behavior was intentionally changed.
- **CodeAssist Build / device performance verification:** Pending user Pull and Build. Measure chat-open latency, long-history scroll smoothness, send responsiveness, and receipt updates on device.


## Current source organization (2026-12-09)

The Android source is organized by responsibility under `app/src/main/kotlin/com.teddy.bpositive/`: `data/` contains repositories, Supabase APIs, transport and persistence; `messaging/domain/` contains pure messaging state/coordination rules; `security/` contains encryption and secure-vault code; `model/` contains shared models; and `ui/` contains Compose components, dialogs, screens, messaging sub-screens and theme. JVM tests live under `app/src/test/kotlin/`. See [Repository Structure](REPOSITORY_STRUCTURE.md) for the maintained directory map.

The current implementation also includes profile media upload/cleanup through Supabase Edge Functions, privacy-aware profile customization, messaging with an encrypted local cache/outbox, and a persistent first-visit Admin contact suggestion. Consult the canonical [Project Context](project/PROJECT_CONTEXT.md) for feature-level implementation and verification history. Do not infer that a documented feature has passed a new build/device test unless its verification status says so.

The canonical database migration stream is `../supabase/migrations/`; `backend/supabase/migrations/` is retained historical/legacy material. Review both before database changes and do not replay the legacy directory as a second migration stream.


## Messaging Chat List — refresh summaries on chat exit

- Returning from an active chat now increments the existing `messagingReadRefreshToken` unconditionally, through one shared `returnToChatList()` path used by both the in-app chat back action and the app-level system BackHandler.
- `MessagingHomeScreen` already observes `(session.userId, refreshToken)` and immediately calls `refreshConversations()`. This ensures the sender reloads the conversation-summary RPC as soon as the Chat List is restored, even when no read-receipt rows changed.
- Existing Chat List Realtime subscriptions, 45-second fallback refresh, message send/outbox, receipt handling, cache merge, Supabase RPC/schema/RLS and UI are unchanged. Recipient-side Realtime behavior remains unchanged.
- Runtime/device verification is pending; do not claim the UX fix is verified until the user tests it on devices.


## Messaging — app-scoped live conversation synchronization

- The prior screen-scoped Chat List Realtime subscription stopped when MessagingHomeScreen was disposed for an active chat route. A return-only refresh could not keep conversation summaries synchronized while the user remained inside the chat.
- Moved ownership of MessagingHomeRealtimeSubscription into MessagingNavigationEffects, which is composed at the authenticated app root. Exactly one user-scoped subscription now remains active across Chat List, Chat Screen and other tabs; it is recreated only when the authenticated user/session token changes and is stopped on sign-out/disposal.
- Every relevant Realtime event invalidates the authoritative conversation-summary loader. Successful loads update the shared in-memory and encrypted local cache, refresh the unread badge, and advance the Chat List cache-observation token. MessagingHomeScreen now observes that shared cache instead of opening a second socket or issuing a duplicate request for every event.
- Realtime event bursts are coalesced with a short 250 ms debounce. A 45-second app-level reconciliation remains as a fallback for missed/disconnected events; it is not the primary update mechanism. Returning from a chat also performs one targeted summary reconciliation after rendering the current cache.
- Existing message-screen Realtime, send/outbox, receipt state machine, summary RPC, database schema, publication, RLS, and UI styling are unchanged. This is app-process foreground continuity while navigating between screens; it does not claim an Android foreground service or guaranteed socket execution after the OS backgrounds/kills the app.
- Cloud Debug Build is required; two-device runtime verification remains pending user testing.


## Messaging — race-safe conversation summary cache (2026-12-11)

- Repository review identified two concrete stale-state paths in the conversation summary cache: asynchronous disk hydration unconditionally replaced an already-populated in-memory cache, and overlapping REST summary loads all published their responses regardless of request age.
- Cold-start disk hydration is now fallback-only: it seeds memory only if no in-memory snapshot exists when the disk read completes. Synchronous cache reads also prefer memory before touching disk.
- Each account's summary load receives a monotonically increasing request generation. Only the newest in-flight generation may publish a REST snapshot; a slower superseded response is ignored and cannot overwrite a newer result. Session-refresh retries retain the original generation.
- Snapshot publication preserves a cached last-message preview when its parsed server timestamp is strictly newer than the incoming row, then re-sorts the list by preview timestamp. Unread count and presence remain server-authoritative so opening a chat can legitimately clear unread state.
- The existing app-scoped Realtime subscription remains the invalidation/reconciliation trigger. No new socket, polling interval, UI redesign, send/outbox path, message-screen Realtime, receipt state machine, Supabase RPC/schema/publication/RLS, or backend migration was introduced.
- Verification boundary: this is a client-side consistency hardening. A successful Cloud Build verifies compilation only; rapid open/back and two-device behavior still require runtime testing.


## Messaging — repository-owned observable conversation state (2026-12-11)

- Promoted the per-account conversation summary cache to a read-only StateFlow API owned by MessagingHomeRepository. The repository MutableStateFlow is now the single in-process source of truth for the live Chat List; screens cannot mutate it directly.
- MessagingHomeScreen collects the user-scoped flow with collectAsStateWithLifecycle(). Its former independent mutable conversation-list copy was removed. When Chat List is disposed while a conversation is open, collection stops; the app-scoped repository and Realtime subscription continue, and the returning screen immediately receives the latest retained StateFlow value without waiting for a refresh-token callback.
- State publication uses atomic MutableStateFlow.update while preserving the existing per-user request-generation gate, newer-preview merge, and server-authoritative unread/presence fields. An older REST result still cannot replace a newer request or local cache write.
- Existing encrypted SQLite remains the durable cold-start/offline snapshot. Disk hydration seeds the StateFlow only when no in-memory value exists; it never overwrites a live state. No Room migration or database schema change was introduced.
- Realtime remains an invalidation signal: relevant events trigger the existing debounced authoritative summary fetch. The existing reconnect/join refresh and 45-second reconciliation fallback remain in place because Supabase documents that Postgres Changes events can be missed during network/reconnect gaps. The UI does not treat the event payload as a complete authoritative conversation object.
- The current loader uses callback-based OkHttp requests on worker threads, not a cancellable Flow request. Therefore flatMapLatest was not added as a cosmetic wrapper: the existing monotonically increasing request-generation gate remains the effective stale-response barrier without rewriting the transport/callback lifecycle.
- Added lifecycle-runtime-compose:2.11.1 and kotlinx-coroutines-android:1.11.0 to both CodeAssist module metadata and the Cloud Build Gradle dependencies.
- Preserved message send/outbox, message-screen Realtime, receipt state machine, chat auto-scroll, RPC/schema/RLS/publication, encrypted store format, navigation, and UI styling. Build and two-device runtime verification are pending; do not treat source changes alone as proof of the rapid open/back scenario.


## Cloud build compatibility correction — 2026-12-11

- Android Cloud Build run `48718278561` failed at `:checkDebugAarMetadata`: `lifecycle-runtime-compose:2.11.1` requires compileSdk 37+ and AGP 9.1+, while this project intentionally remains on compileSdk 36 and AGP 8.13.0.
- Pinned `lifecycle-runtime-compose` to stable `2.10.0` in both CodeAssist module metadata and the Cloud Build Gradle module. This preserves the lifecycle-aware `collectAsStateWithLifecycle()` implementation without changing compileSdk, targetSdk, AGP, Kotlin, app version, or signing configuration.
- Next cloud build must verify this dependency compatibility and then surface any subsequent Kotlin compilation issues, if present.

## Messaging — immediate Chat List preview from message state (2026-12-11)

- The app-scoped authenticated Realtime subscription now applies each complete messages INSERT row directly to the existing shared conversation-summary StateFlow before scheduling the normal debounced summary reconciliation. The REST summary remains authoritative for unread counts, presence and server-derived metadata.
- The shared preview update is also invoked from message-history/cache hydration and synchronously from the optimistic outgoing-message path. Therefore, a user who opens a conversation and immediately returns sees the latest incoming message if no reply was sent, or the optimistic outgoing reply if Send was tapped, without waiting for Chat Screen loading or outbox persistence.
- A matching client_message_id allows the server acknowledgement to replace the optimistic local message identity while preserving monotonic delivery/read state. Older unrelated messages cannot replace a newer preview; applying a known message invalidates any older in-flight summary request.
- The update only changes the existing conversation preview fields and list ordering. Unread counts and presence remain authoritative from the existing summary loader. No message-send RPC, outbox scheduling, receipt state machine, message-screen Realtime, schema, RLS, publication, or UI styling was changed.
- Cloud Debug Build and two-device rapid open/back testing are required; source changes alone do not establish runtime verification.

