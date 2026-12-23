# Teddy-WebApp Messaging Architecture

Status: domain foundation, durable sync coordination, targeted Realtime reconciliation, instant local composer expansion, recipient durable-persistence-before-ACK, immediate ACK processing with persistent retry, and latency instrumentation committed; Android device/instrumentation verification remains pending.

## Scope and non-goals

This architecture applies only to the Android messaging subsystem in Teddy-WebApp.
It does not redesign the app, alter Compose layouts, change navigation, or introduce a
runtime dependency on Teddy-UI. The existing Supabase schema, RPC names, RLS policies,
Realtime channel protocol, authentication/session handling, and push-notification
contracts are compatibility boundaries.

No database migration, Edge Function, Supabase setting, dependency, or UI file is
changed by the domain-foundation step.

## Verified current building blocks

The current production implementation already contains:

- A Compose chat screen and Chat List connected to messaging repositories.
- Optimistic outgoing message rendering.
- An account-scoped encrypted SQLite message cache and durable outbox, using an
  Android Keystore AES-GCM key.
- A stable client_message_id used by the send_message RPC for retry idempotency.
- A persistent JobScheduler retry path and an app-lifetime connectivity observer.
- Conversation-scoped and user-scoped Supabase Realtime subscriptions.
- Message receipt reads/updates and conversation summary RPC integration.
- Session refresh handling for authenticated HTTP and Realtime operations.

These are retained foundations, not replacement targets.

The `MessagingSupabaseTransport` now owns authenticated HTTP, all messaging REST/RPC
endpoint paths and query construction, request payloads, and OkHttp execution for message
history, send, receipts, conversation summaries, and presence. Repositories retain response
mapping, cache/outbox orchestration, and session-refresh policy. JUnit tests cover endpoint
paths, filters, HTTP verbs, authentication headers, and payload contracts.

## Target ownership boundaries

```text
Compose Messaging UI
  - renders screen state and forwards user intents
  - owns no transport, SQL, retry or receipt aggregation rules

Messaging Domain
  - delivery state and legal state transitions
  - message identity / ordering invariants
  - use-case contracts (introduced incrementally)

Messaging Coordination
  - send orchestration and synchronization lifecycle
  - coalescing, in-flight deduplication and reconciliation
  - owns no UI rendering

Messaging Data
  - Supabase HTTP/RPC and Realtime adapters
  - encrypted local cache and durable outbox
  - maps external records/events into domain facts

Supabase (existing contract)
  - authenticated RPC, PostgreSQL, RLS and Realtime
  - remains authoritative for server acceptance and receipts
```

The intended dependency direction is UI -> coordination -> domain contracts, with data
adapters implementing the required persistence/transport operations. Domain code must
not depend on Android, Compose, OkHttp, SQLite or Supabase.

## State invariants

1. A locally queued message is PENDING until server acceptance is confirmed.
2. Server acceptance advances the message to at least SENT.
3. DELIVERED requires all current recipients to have a delivered receipt.
4. READ requires all current recipients to have a read receipt.
5. A read receipt implies delivery for that recipient.
6. Delayed or out-of-order observations must never regress READ/DELIVERED to SENT.
7. A retry retains the same client_message_id; retries must not create duplicate rows.
8. User/account scoping remains mandatory for cache, outbox and sync work.
9. Local durability must not be removed merely to optimize perceived send latency.
10. Server receipt data remains authoritative; local UI optimism is not a server acknowledgement.

## Incremental migration plan

### Foundation — this commit

- Introduce a pure Kotlin Messaging Domain delivery state model/reducer.
- Keep the existing data/UI import path through a typealias.
- Route the existing message-history and Chat List receipt aggregation through the
  canonical reducer.
- Preserve the current RPC, storage schema, realtime frames, screen composables and
  outbox lifecycle.

### Completed in this slice

- Isolate durable outbox enqueue and pending-queue scans on a dedicated single-thread
  executor, so bulk encrypted history-cache writes cannot queue ahead of a new send.
- Keep the existing durable-before-network guarantee and stable client_message_id.
- Keep server acknowledgement persistence ordered through the existing cache writer to
  avoid races between queued cache snapshots and the durable SENT transition.
- Reduce conversation Realtime invalidation coalescing from 300 ms to 75 ms while still
  merging bursts of Postgres Changes events.
- Add lightweight timing logs for local enqueue, pending-queue scan, send attempt and
  Realtime event arrival. Logs contain timings/counts only, not message bodies or tokens.

### Completed in this slice

- Extract per-message in-flight ownership and send-result policy into a pure Kotlin
  messaging-domain coordinator. The lock key is account-scoped and uses the stable
  client_message_id, so simultaneous sync triggers cannot submit the same queued item
  twice within the process.
- Replace fragile user-facing error-text matching for network failures with an explicit
  retryable result flag. Retryable transport failures pause the current queue pass;
  the existing persistent JobScheduler/connectivity retry path remains responsible
  for the next attempt.
- Keep permanent/non-retryable item failures from blocking later queued messages.
- Add JUnit coverage for delivery-state monotonicity, receipt count sanitization,
  per-account in-flight isolation, duplicate acquisition and sync outcome policy.
- Preserve the existing send RPC, client_message_id idempotency, encrypted SQLite
  outbox, acknowledgement persistence ordering, Realtime protocol and UI call sites.

### Completed in this slice

- Route `message_receipts` Realtime events through a separate trailing-edge batcher.
  Receipt events for multiple message IDs arriving in one burst are coalesced over the
  existing 75 ms window.
- Fetch receipt rows only for the affected message IDs, rather than reloading the full
  newest-message page and its entire receipt set for every receipt event.
- Reconcile returned server aggregates against cached delivery snapshots through the
  domain state machine, preserving monotonic delivery status and updating active chat
  observers plus the encrypted local cache.
- Fall back to the existing full message refresh only when targeted reconciliation fails.
- Keep `messages` INSERT refresh behavior, the existing Supabase REST shape, RLS,
  receipt columns, RPCs, and all Compose visuals unchanged.

### Remaining migration work

1. Move endpoint-specific REST/RPC methods and response mapping behind focused messaging
   transport interfaces while preserving the current request/response contracts.
2. Add Android instrumentation coverage for durable queue recovery, encrypted
   persistence, and reconnect/session-refresh behavior. The current module configuration
   declares an `androidTest` source set but does not yet declare instrumentation test
   dependencies or a test runner, so this slice does not add unverified test wiring.
3. Remove compatibility adapters only after all callers are migrated and regression
   behavior is demonstrated.

## Explicit change-control guardrails

- No edits to non-messaging UI or navigation as part of this refactor.
- No Chat List or Chat Screen visual changes unless separately requested.
- No Supabase schema/RLS/RPC/Edge Function changes without a demonstrated requirement,
  reviewed migration and separate approval.
- No new cloud service or alternate backend as an architectural default.
- Keep changes small enough to review and roll back independently.
- Do not claim runtime/build verification until a real Android build and device test pass.

## Validation checklist for each migration slice

- Existing app compiles with CodeAssist/Gradle.
- Send while online: optimistic bubble appears, server acknowledgement maps to SENT.
- Send offline: durable PENDING item survives process restart and retries on reconnect.
- Duplicate/late acknowledgement does not duplicate or regress a message.
- Delivered/read receipts advance monotonically and match server aggregates.
- Two accounts cannot read or sync each other's local records.
- Realtime reconnect/session refresh still works.
- Chat UI, Chat List visuals, navigation and unrelated screens remain unchanged.


## 2026-12-10 — Foreground message delivery latency fix (implementation committed; device verification pending)

### Root cause found
- The conversation Realtime subscription received the full Postgres Changes row for a new `messages` INSERT, but discarded that row and only scheduled `refreshMessages()`.
- That refresh fetched the latest message page and then fetched receipt rows in a second sequential REST request before the new message could appear in the active conversation.
- This introduced an avoidable network round trip (and the 75 ms coalescing delay) on the foreground receive path even though Realtime had already delivered the message payload.

### Change implemented
- Added `MessagingRepository.acceptRealtimeMessage(...)` to validate the event's conversation/message fields and merge the Realtime row directly into the initialized in-memory conversation cache.
- Merge continues to use the stable `client_message_id`, so the sender's optimistic pending bubble is reconciled with the canonical server row without duplicates.
- The active screen receives the cache update through its existing observer; encrypted SQLite persistence continues through the existing background persistence executor.
- The Realtime subscription now invokes the direct-row callback for `messages` INSERT events. Receipt state is applied directly from the subsequent `message_receipts` Realtime row; accepted message INSERTs no longer trigger a redundant receipt REST read.
- If the event is incomplete or the conversation cache has not initialized, the existing authoritative history refresh remains as a safe fallback.

### Compatibility / scope
- No Compose layout, visual styling, navigation, send RPC, database schema, migration, RLS policy, Realtime authorization policy, Edge Function, notification contract or authentication behavior changed.
- Existing offline outbox, stable idempotency key, encrypted cache and receipt state machine remain in place.
- Source commits: `d48583ff139f07cde05474e195fb8aa3ebc97aed`, `c6d7845d0ffa0f770185339abd5cf4321a92c051`, `032451914f69c4edc28b34c4c7754b7bb27d82b6`, `a4dc3f6f82de0a82138a358dba34a73486a18fc2`, `bc290e3e66b8d6126645e3be902e2dfd452fbc25`.
- CodeAssist Build, two-phone foreground latency test, offline outbox regression and background notification regression are **pending**. Do not claim the fix is device-verified until the owner confirms.


## 2026-12-10 — Realtime receipt and scroll reconciliation hardening

### Findings
- Recent live database rows show that the server is creating recipient receipt rows and setting `delivered_at`; the observed sender-side clock therefore can be a stale client state rather than proof that the message was never delivered.
- The previous client path treated every receipt event as an invalidation and performed another authenticated REST read after a 75 ms debounce. This delayed the tick update and left a window for acknowledgement/receipt races.
- The chat scroll effect was keyed to `messages.size`. Replacing an optimistic local row with its canonical server ID does not change that size, and direct Realtime insertion did not set the explicit auto-scroll flag.

### Changes
- Apply a `message_receipts` Realtime row directly to the in-memory message snapshot and notify the existing Compose observer. A REST receipt read remains a fallback only when the message row is not yet available.
- Buffer a bounded number of early receipt rows by canonical message ID. Consume them when the matching message INSERT, send acknowledgement, or any later message-cache snapshot arrives, so an early receipt cannot be lost before local/server ID reconciliation.
- Preserve the newest cached delivery snapshot when the outbox send acknowledgement arrives. The server-accepted transition is monotonic and must not replace an already observed DELIVERED/READ state with stale SENT state.
- Keep the local encrypted outbox and server `send_message` idempotency key unchanged. The local conversation preview follows the accepted monotonic status.
- Key the reverse-layout scroll effect to the newest message row identity rather than list size. New rows and optimistic-to-server ID replacement now trigger a bottom scroll when the view is already at/near the bottom; explicit user sends continue to request a scroll.
- No visual redesign, navigation change, schema/migration/RLS change, RPC change, Edge Function change, or notification-contract change.

### Verification boundary
- Database inspection confirms the recent receipt rows exist and have `delivered_at`; the newest inspected row had no `read_at` yet, so it was delivered but not yet seen at inspection time.
- Source is committed. Android Cloud Build run `48530682342` completed successfully and uploaded the Debug APK artifact. Two-device runtime verification is still required; do not claim the UI fix is device-verified until the artifact is installed and tested.


### Final send/receipt path refinement
- After the authenticated `send_message` RPC returns its canonical server ID, publish the monotonic SENT/DELIVERED/READ cache snapshot to Compose immediately. Encrypted SQLite acknowledgement/preview reconciliation continues afterward on the serialized persistence executor.
- Duplicate `messages` INSERT rows now merge into the existing cached message and preserve its current receipt counters/status instead of resetting it to SENT.
- For an accepted message INSERT, do not issue a follow-up receipt GET. The recipient's receipt INSERT/UPDATE is the independent Realtime source of delivery/seen progress; only an unavailable cache or incomplete event uses the fallback fetch.
- This keeps the foreground path to: optimistic local bubble → server RPC acknowledgement → direct receipt event → cache/UI update, without the previous avoidable receipt read after each new message.

 
## 2026-12-18 — Instant composer and recipient-confirmed delivery pipeline

### Phase 1 — Compose interaction
- The composer now owns a local expanded state; tapping the input surface expands it and requests focus/keyboard without repository, database or network work.
- The existing BasicTextField stays composed. The container uses a short size animation, a larger multiline limit while expanded, and collapses after focus leaves when the draft is empty.
- Focus and keyboard work remain in Compose; message transport and durable outbox are untouched.

### Phase 2 — Durable recipient ACK
- An accepted foreground Realtime message is merged into the conversation cache and encrypted SQLite persistence is awaited before the delivery ACK is queued.
- The FCM ACK queue remains durable and account-scoped. Before sending any queued receipt, the worker verifies the complete canonical message exists in encrypted local storage; if absent, it fetches the canonical row and persists it first.
- Both foreground Realtime and FCM paths attempt the ACK immediately after persistence, while the existing JobScheduler remains the recovery/retry mechanism.
- ACK processing is single-flight within the process. Failed fetch, persistence or receipt update leaves the item queued; server receipt updates remain idempotent.
- No Supabase schema, RPC, RLS, Realtime publication, trigger, Edge Function, push payload or authentication contract changed.

### Phase 3 — Latency instrumentation
- Added body/token-free timing logs for Realtime-to-durable-save, incoming-message persistence and recipient ACK completion. Existing sender outbox/send timing remains in place.
- These timings support separate measurement of sender enqueue/send, recipient persistence and recipient ACK. They are diagnostic logs, not a guarantee of zero network latency.

### Verification boundary
- Cloud Debug Build is requested by the commit marker. Compilation must be confirmed from GitHub Actions.
- Two-device tests remain required for foreground Realtime, FCM background receive, offline/reconnect, process death, duplicate push/Realtime events, and delayed ACK retry.
- No live Supabase schema or Edge Function deployment is part of this change.

## 2026-12-18 — Cursor-based older-message pagination

- The first online history request continues to fetch the newest 100 messages and their receipt rows.
- When the user scrolls near the oldest end of the reverse-layout message list, the client requests the next 50 older rows using a stable `(created_at, id)` keyset cursor. This avoids offset-pagination drift when new messages arrive.
- Each older page loads its receipt rows, then merges into the latest repository cache snapshot. This preserves pending outgoing messages and any Realtime INSERT/receipt updates that arrive while the page request is in flight.
- The reverse-layout list uses stable message IDs; older rows are appended to the chronological backing list, preserving the existing visible-item anchor rather than scrolling the user away.
- The encrypted local SQLite history remains account/conversation scoped and continues to retain loaded pages for offline display. Existing initial cache hydration and newest-message refresh behavior remain.
- No send/outbox, durable recipient ACK, receipt state machine, Realtime protocol, Supabase schema/RPC/RLS/publication, notification or composer behavior was changed.
- Cloud Debug Build is requested by the implementation commit. Runtime checks remain necessary for deep-history scrolling, page boundaries with equal timestamps, Realtime arrival during pagination, offline cache display, and target-message notification navigation.

## 2026-12-18 — Chat history rendering and jump-to-latest optimization
- Keep the existing reverse-layout `LazyColumn`, stable message IDs, chronological cache, cursor pagination, and visible reading anchor unchanged; this optimization does not alter scroll-position preservation.
- Retain a remembered reverse-order view of the message list instead of creating a new reversed view during every list recomposition.
- Memoize per-row timestamp/date parsing and display formatting by stable message identity and timestamp, reducing repeated work during ordinary scroll recompositions.
- Start older-page fetch when the visible range is within 16 rows of the oldest end (previously 8), giving the network request more runway while preserving the current anchor.
- Guard the Jump to Latest action with a coroutine mutex so rapid repeated taps cannot launch competing long-distance animations. Continue using Compose `LazyListState.animateScrollToItem(0)`, which virtualizes the off-screen range rather than composing every skipped row.
- No Supabase schema/RPC/RLS, messaging delivery/receipt pipeline, SQLite schema, or signing/release metadata changes. Device profiling and long-history runtime validation are still required; these code changes are not a claim of measured WhatsApp-equivalent frame performance.


## 2026-12-18 — Priority-aware fast path for newly tapped messages

- New messages claim the account-scoped in-flight key before becoming visible to the general pending-outbox scanner.
- Encrypted SQLite enqueue uses a dedicated executor, separate from general pending-outbox scans/retries and bulk history-cache writes.
- After durable enqueue, the new message is sent directly through a bounded high-priority executor (2 core / 4 max workers, bounded queue), retaining stable client_message_id idempotency.
- The persistent JobScheduler remains scheduled immediately for process-death, offline and transient-failure recovery. Failed fast sends release in-flight ownership and remain in the durable outbox.
- Server acceptance advances in-memory state monotonically; encrypted local SENT reconciliation is serialized after the cache snapshot write. Existing receipt-before-ACK handling remains.
- No Supabase schema, RPC, trigger, RLS, Realtime publication, Edge Function, FCM payload, SQLite schema, composer, scroll behavior or release metadata changed.
- Cloud Debug Build, two-device testing and measurement of shared SQLite contention plus P50/P95/P99 latency remain pending.


## 2026-12-18 — Dependency-first send scheduling refinement

- The required dependency chain is explicit: optimistic UI publication → encrypted durable outbox row → direct idempotent send RPC → monotonic server-acceptance/receipt reconciliation. A later step cannot run before its prerequisite is complete.
- Durable enqueue now writes only the encrypted message/outbox row. Updating the encrypted conversation-list preview is scheduled on a separate deferred executor after the fast network dispatch has been submitted, so preview decryption/encryption and conversation-row writes are not on the send critical path.
- Deferred preview reconciliation checks message identity and timestamp, and preserves an already accepted/delivered/read status if the server ACK or receipt wins the race. An older deferred preview cannot overwrite a newer conversation preview.
- Added send-executor queue-wait and deferred-preview timing logs alongside existing enqueue and send-attempt timings. Logs contain timing/status metadata only, not message bodies or tokens.
- The persistent JobScheduler is still scheduled immediately after durable enqueue for process-death/offline recovery; the fast RPC remains idempotent and cannot bypass durable persistence.
- This isolates secondary preview work but does not remove the shared SQLite monitor, OS scheduling, network, Supabase transaction, or FCM delivery latency. Physical-device P50/P95/P99 and two-account E2E validation remain required.

- The optimistic conversation-list preview now updates the in-memory StateFlow immediately without doing SQLite work on the caller (Send-button) thread. Its encrypted disk snapshot is persisted by the deferred preview executor after the fast RPC has been submitted.


## Audio call isolation boundary (2026-12-23)
- Audio calls use separate `audio_calls` and `audio_call_signals` tables. The call signaling migration is pending explicit production approval; existing messaging tables and message delivery pipeline are unchanged.
- Only active direct conversations with exactly two active members are eligible. Group conversations are rejected by the call RPC.
- Supabase stores call lifecycle and SDP/ICE signaling only; it never transports audio media.
- Android media foundation is an audio-only WebRTC peer engine. TURN credentials must be short-lived and issued by a trusted service; no static credentials are bundled.
