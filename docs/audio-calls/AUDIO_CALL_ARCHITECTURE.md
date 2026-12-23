# Teddy Audio Call — One-to-One Architecture

Status: Android one-to-one call controls, WebRTC media orchestration, authenticated Supabase signaling, foreground microphone service, incoming-call notification routing, and current-call Realtime reconciliation are implemented. The audio signaling migration is deployed in production. Two new Edge Functions are deployed: `dispatch-audio-call-push` and authenticated `get-audio-call-ice-servers`. The durable audio-call push outbox/trigger/cron migration is prepared and dry-run validated, but is not yet applied to production. TURN credential delivery is implemented with Metered Open Relay as the primary provider and optional Cloudflare Realtime as secondary. Metered credentials are supplied through Edge Function secrets; real two-device validation remains outstanding.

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

## Backend contract (migration deployed)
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
- Required microphone, audio-routing and microphone-foreground-service permissions are declared. `AudioCallForegroundService` keeps the call visible with an ongoing notification and links back to the active chat.

## Security and reliability invariants
- Only caller and callee may read call/session signals.
- Mutations derive actor identity from verified JWT and validate allowed lifecycle transitions.
- Call and signal client IDs make retries idempotent.
- SDP, ICE candidates, tokens and TURN credentials must never be written to logs.
- No service-role key or long-lived TURN credential is embedded in Android.
- Existing chat message schema, send RPC, outbox, delivery receipts, chat push retry pipeline and production release metadata remain unchanged.

## Remaining work
1. Apply the separately reviewed `20261223040000_audio_call_push_delivery.sql` migration to production. It adds an isolated durable outbox, retry/expiry maintenance and does not modify the existing chat push outbox.
2. Configure Metered Open Relay as the primary TURN provider by setting `OPENRELAY_TURN_URLS`, `OPENRELAY_TURN_USERNAME`, and `OPENRELAY_TURN_CREDENTIAL` in Supabase Edge Function secrets. Optional Cloudflare secondary capacity uses `TURN_KEY_ID`, `TURN_KEY_API_TOKEN`, and optional `TURN_TTL_SECONDS`. Never commit these values.
3. Verify FCM delivery with real device tokens after the outbox migration is applied; the Edge Function is deployed but is not triggered until that migration exists.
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


## Incoming-call delivery and TURN credential endpoints

- `dispatch-audio-call-push` is deployed with JWT verification disabled and an internal `x-push-secret` check through the existing `chat_push_verify_secret` RPC. It reuses the existing server-side Firebase service-account configuration and removes permanently invalid device tokens. It does not change the chat push dispatcher.
- `get-audio-call-ice-servers` is deployed with JWT verification enabled and independently validates the user's Supabase session. It issues coturn REST-style HMAC-SHA1 credentials with a bounded expiry and returns STUN plus TURN ICE servers. It returns HTTP 503 with a clear `TURN_NOT_CONFIGURED` code until `TURN_URLS` and `TURN_SHARED_SECRET` are configured.
- The Android signaling repository fetches ICE servers before creating the peer connection. If the endpoint is not configured or temporarily unavailable, it falls back to public STUN and warns that restrictive networks may fail.
- FCM incoming-call notifications are validated against the locally signed-in recipient and deep-link into the matching direct conversation. The app foreground suppresses a duplicate notification when that exact conversation is already visible; the in-app Realtime incoming-call state remains authoritative.
- After an incoming-call Realtime channel joins, the client queries still-ringing calls for the signed-in callee to recover an INSERT that happened before subscription. This is also how the notification deep link discovers the active call.

## Metered Open Relay and optional Cloudflare configuration

1. Set `OPENRELAY_TURN_URLS` to the comma-separated TURN URLs from the Metered snippet (the four `turn:`/`turns:` URLs; omit the STUN URL because Google STUN is already appended separately).
2. Set `OPENRELAY_TURN_USERNAME` and `OPENRELAY_TURN_CREDENTIAL` to the exact Metered username and password values.
3. Optionally configure Cloudflare Realtime with `TURN_KEY_ID` and `TURN_KEY_API_TOKEN`. Cloudflare errors do not block the Metered primary.
4. Keep all provider credentials in Supabase Edge Function secrets; never commit them or place them in Android resources, BuildConfig, or the APK.

## Legacy Coturn configuration

1. Provision a Coturn server with `use-auth-secret` enabled and `static-auth-secret` set to the same random secret stored in Supabase as `TURN_SHARED_SECRET`.
2. Set `TURN_URLS` to comma-separated `turn:` / `turns:` URLs, including the correct transport and port. Configure the server's relay UDP port range and firewall accordingly; provide a valid TLS certificate when using `turns:`.
3. Add `TURN_SHARED_SECRET` and `TURN_URLS` under Supabase Dashboard → Edge Functions → Secrets. Optionally set `TURN_TTL_SECONDS` (default 300; accepted range 60–3600).
4. Never commit the shared secret or place it in Android resources, BuildConfig, or the app package.


## Teddy call UI and chat history

- The active call now opens a full-screen Teddy-styled emerald call surface for incoming, outgoing, connecting, connected and reconnecting states. It exposes accept/decline, mute, speaker routing and end-call controls.
- Ringing is bounded by the call's 45-second expiry on the client as well as the server. The receiver submits the timeout action when its local expiry is reached; the caller closes its local ringing UI as "No answer" while the server-side missed state remains authoritative.
- The call timer starts when WebRTC reports a connected peer connection and stops on terminal call events.
- The direct chat shows a compact recent-call history strip sourced read-only from participant-visible `audio_calls` rows. It displays incoming/outgoing, missed, declined, cancelled and failed outcomes plus duration where both accepted and ended timestamps exist.
- Call history uses the existing audio-call table and participant RLS. No message rows, message receipts, chat outbox, schema migration, or production release metadata are changed.
