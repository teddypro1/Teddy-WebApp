# Teddy Audio Call — One-to-One Architecture

Status: the pure Kotlin call lifecycle and tests are implemented. The backend signaling migration is prepared and transactionally dry-run validated, but has **not** been applied to production. The audio-only WebRTC engine is implemented and the reduced-size WebRTC SDK dependency is pinned. The app cannot place or receive a usable call yet: signaling client/realtime subscription, call UI, FCM incoming-call delivery, foreground microphone service and TURN credentials remain.

## Scope
- First release: one-to-one audio calls from an existing direct conversation only.
- Group calls, video calls, group messaging and call history UI are out of scope.
- Existing messaging send/outbox/receipt/Realtime behavior remains unchanged.
- Supabase carries call control/signaling only. Audio media uses WebRTC DTLS-SRTP.

## Architecture
```text
Existing direct chat
  └─ Audio call UI / controller (next integration slice)
       ├─ AudioCallStateMachine (pure Kotlin)
       ├─ CallSignalingRepository (next integration slice)
       │    ├─ audio_calls (participant-only RLS)
       │    ├─ audio_call_signals (SDP / ICE, participant-only RLS)
       │    └─ Supabase Realtime
       └─ WebRtcAudioEngine (implemented media foundation)
            ├─ microphone capture / audio focus / speaker routing
            ├─ SDP offer-answer
            └─ ICE candidate exchange

Caller <──── encrypted WebRTC audio (DTLS-SRTP), direct or TURN relay ────> Callee
```

## Backend contract (migration prepared, not deployed)
Migration: `supabase/migrations/20261223030000_audio_calls_signaling_foundation.sql`

- `create_audio_call(conversation_id, client_call_id)`: derives caller from `auth.uid()`, validates an existing direct conversation and exactly two active members, serializes competing call attempts per user, rejects busy participants, and returns the original call row when the same client-generated call ID is retried.
- `respond_audio_call(call_id, action)`: callee-only accept/reject, caller-only cancel, server-expiry timeout, and participant connection/end/failure updates. Repeated successful actions are idempotent.
- `publish_audio_call_signal(call_id, client_signal_id, type, payload)`: caller-only offer while ringing, callee-only answer after acceptance, and participant ICE signals while active. Repeated signal IDs with identical content return the original signal row.
- Tables expose participant-only SELECT through RLS. Clients have no direct INSERT/UPDATE/DELETE grants; all mutations use scoped SECURITY DEFINER RPCs deriving actor identity from the verified JWT.
- Signal JSON payloads are bounded to 16 KiB. One offer and one answer per call are enforced.
- Both tables are added to Supabase Realtime publication by an idempotent migration block.
- Group conversations are rejected server-side.
- The SQL was run inside a transaction ending in ROLLBACK against the current Supabase schema to validate DDL/function syntax. A follow-up query confirmed neither table persisted. This is a syntax/compatibility dry run, not a two-user RLS authorization test.

## Android media foundation
- Dependency: `io.github.webrtc-sdk:android-prefixed-stripped:150.7871.09`.
- The prefixed stripped artifact removes software video codecs to reduce size for this audio-only feature; its package namespace is `livekit.org.webrtc`.
- `WebRtcAudioEngine` creates an audio-only peer connection, captures microphone audio, negotiates SDP, emits/accepts ICE candidates, supports mute and speaker routing, and restores Android audio mode/focus on close.
- Microphone permission is checked at engine construction; the UI must request it only when a call starts or is answered.
- ICE server configuration is injected. No STUN/TURN endpoint, password, service-role key or static TURN credential is embedded in the APK.
- Required microphone, audio-routing and microphone-foreground-service permissions are declared. The foreground service itself is not implemented yet.

## Security and reliability invariants
- Only caller and callee may read call/session signals.
- Mutations derive actor identity from verified JWT and validate allowed lifecycle transitions.
- Call and signal client IDs make retries idempotent.
- SDP, ICE candidates, tokens and TURN credentials must never be written to logs.
- No service-role key or long-lived TURN credential is embedded in Android.
- Existing chat message schema, send RPC, outbox, delivery receipts, chat push retry pipeline and production release metadata remain unchanged.

## Remaining work
1. Explicitly approve and apply the prepared migration; then verify RLS using two distinct test accounts.
2. Implement Android signaling RPC client and Realtime subscription.
3. Wire the existing direct-chat phone action to a call screen and permission flow.
4. Add incoming-call FCM wake-up and microphone foreground service with Android 14+ restrictions handled.
5. Provide short-lived TURN credentials through a trusted service.
6. Test two real Android devices across Wi-Fi/mobile handoff, restrictive NAT, background/lock-screen, denied permissions, process death, busy/rejected/missed calls and duplicate events.


## Android call lifecycle integration additions

- Added an Android microphone foreground-service shell for an ongoing user-visible call. It refuses to start without a call ID and runtime microphone permission; Android 14+ uses the microphone foreground-service type. The call controller must start it while the app is eligible (normally from a visible activity), not from a background FCM receiver.
- Added client handling for data-only `audio_call` FCM payloads. It validates `recipient_id` against the encrypted signed-in session and requires both call and conversation IDs before posting an incoming-call notification that opens the app with call identifiers.
- This notification path is ready for a trusted server dispatcher, but no Edge Function or FCM dispatch pipeline has been deployed yet. Existing chat push infrastructure remains unchanged.
- No TURN credentials are embedded. A trusted short-lived credential endpoint remains necessary for reliable calls across restrictive NATs.
