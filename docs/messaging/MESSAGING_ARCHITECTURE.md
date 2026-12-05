# Teddy-WebApp Messaging Architecture

Status: domain foundation, durable sync coordination, focused domain tests, targeted realtime receipt reconciliation, and a shared authenticated HTTP transport boundary committed; endpoint-specific transport extraction and Android instrumentation coverage remain in progress.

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

The current `MessagingSupabaseTransport` centralizes authenticated OkHttp request creation
and execution for message history, send RPC, receipt operations, conversation summaries,
and presence REST/RPC calls. A focused JUnit test verifies the shared API-key, bearer-token,
Accept headers, and request URL. Existing repositories still own endpoint paths, payloads,
response mapping, and session-refresh policy; those contracts are intentionally unchanged.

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
