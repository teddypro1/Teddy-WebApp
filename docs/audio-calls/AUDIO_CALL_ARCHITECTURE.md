# Teddy Audio Call — One-to-One Architecture

Status: the audio-only WebRTC engine, authenticated Supabase signaling repository, incoming-call Realtime inbox, direct-chat call controls, microphone foreground service and call UI orchestration are implemented in the Android client. The audio-call signaling migration was applied to the production Supabase project after explicit approval. The Android client currently uses a public STUN server only; reliable connectivity behind restrictive NATs still requires a trusted short-lived TURN credential provider. The FCM client can display incoming-call notifications, but the server-side FCM dispatcher is not deployed. End-to-end two-device validation remains outstanding.

## Scope
- First release: one-to-one audio calls from an existing direct conversation only.
- Group calls, video calls, group messaging and call history UI are out of scope.
- Existing messaging send/outbox/receipt/Realtime behavior remains unchanged.
- Supabase carries call control/signaling only. Audio media uses WebRTC DTLS-SRTP.

## Architecture
```text
Existing direct chat
  └─ Audio call UI / controller (implemented in Android client)
       ├─ AudioCallStateMachine (pure Kotlin)
       ├─ AudioCallSignalingRepository (authenticated RPC + Realtime)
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
- The migration was applied to the production Supabase project after explicit user approval. Two-account RLS and call lifecycle end-to-end tests remain outstanding.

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
1. Provide a trusted short-lived TURN credential service and configure its endpoint/secret; never embed a long-lived TURN secret in the APK.
2. Deploy a server-side data-only FCM dispatcher for the existing audio-call push client path without changing the chat push pipeline.
3. Add a durable call-state/signal snapshot reconciliation path for reconnect and verify Realtime payload compatibility on-device.
4. Test two real Android devices across Wi-Fi/mobile handoff, restrictive NAT, background/lock-screen, denied permissions, process death, busy/rejected/missed calls and duplicate events.


## Android call lifecycle integration additions

- Added an Android microphone foreground-service shell for an ongoing user-visible call. It refuses to start without a call ID and runtime microphone permission; Android 14+ uses the microphone foreground-service type. The call controller must start it while the app is eligible (normally from a visible activity), not from a background FCM receiver.
- Added client handling for data-only `audio_call` FCM payloads. It validates `recipient_id` against the encrypted signed-in session and requires both call and conversation IDs before posting an incoming-call notification that opens the app with call identifiers.
- This notification path is ready for a trusted server dispatcher, but no Edge Function or FCM dispatch pipeline has been deployed yet. Existing chat push infrastructure remains unchanged.
- No TURN credentials are embedded. A trusted short-lived credential endpoint remains necessary for reliable calls across restrictive NATs.


## Direct-chat Android call integration

- The chat header phone action requests microphone permission at call start and creates a one-to-one call through `create_audio_call`.
- The call controller owns the signaling repository and audio-only WebRTC engine, sends/receives SDP and ICE, buffers remote ICE until the remote description is installed, and maps remote terminal states into the pure call state machine.
- Incoming calls are observed while the matching direct chat is open. The call UI provides accept, decline, mute, speaker and end controls. The microphone foreground service starts only after the user initiates or accepts a call while the activity is visible.
- After a call-specific Realtime channel joins, the repository reads already-persisted call signals so an early offer/ICE event is not lost during the subscription hand-off. Signal IDs are deduplicated across REST reconciliation and Realtime.
- Session refresh is single-flight: concurrent unauthorized requests share the refresh result instead of leaving later callbacks unresolved. Unsubscribing the call socket no longer cancels unrelated in-flight HTTP requests.
- Current ICE configuration contains a public STUN server only. This is not a production connectivity guarantee: networks requiring TURN relay may fail until the trusted TURN credential provider is configured.
- Incoming FCM notification handling is present on Android, but a server-side dispatcher is not yet deployed; background/terminated-app incoming-call wake-up is therefore not complete. Two-device E2E verification is still required.

## Required release validation

- Verify caller/callee identity and RLS using two separate signed-in accounts.
- Exercise outgoing, incoming, accept, decline, cancel, timeout, busy, reconnect and remote-end paths.
- Verify microphone permission denial/regrant, mute, speaker routing, Android 14+ foreground-service start/stop and notification behavior.
- Test Wi-Fi/mobile handoff and restrictive NAT with TURN configured; repeat with the app backgrounded and process killed.
- Confirm the final build artifact and signing identity before any production release. No production release is created by this workflow.

The validation checklist above is a release gate; passing a compile-only Cloud Build does not establish call reliability or audio quality.
