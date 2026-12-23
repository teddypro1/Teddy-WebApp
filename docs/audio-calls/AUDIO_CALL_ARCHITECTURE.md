# Teddy Audio Call — One-to-One Architecture

Status: implementation started. The first slice adds a platform-independent call lifecycle and deterministic unit tests. Signaling, WebRTC media, UI, incoming-call delivery and device verification are planned follow-up slices.

## Scope

- First release: **one-to-one audio calls only**, initiated from an existing direct conversation.
- No group calls, video calls, group messaging or call history UI in this phase.
- Existing messaging send/outbox/receipt/Realtime behavior remains unchanged.
- Audio media is never sent through Supabase Database, Realtime payloads or FCM. Those systems carry call control/signaling only.

## Target architecture

```text
Chat screen
  └─ Audio call UI + lifecycle-aware controller
       ├─ Call domain state machine (pure Kotlin)
       ├─ WebRTC audio engine
       │    ├─ microphone capture / audio routing
       │    ├─ SDP offer-answer
       │    └─ ICE candidate exchange
       └─ Call signaling repository
            ├─ Supabase authenticated call-session records
            ├─ Supabase Realtime call-state/signaling events
            └─ FCM high-priority incoming-call wake-up

WebRTC media path:
  Caller  <──── encrypted WebRTC audio (DTLS-SRTP) ────>  Receiver
                       or TURN relay
```

Supabase is the signaling/control plane, not the audio transport. The media connection should be peer-to-peer where possible; a TURN relay is required for reliable connectivity across restrictive NAT/firewall networks. A STUN-only configuration is not considered production-ready.

## Call lifecycle

1. Caller starts a call from a direct conversation; the server validates both active conversation members.
2. A durable call session is created in RINGING state and the callee is notified.
3. Caller and callee exchange SDP offer/answer and ICE candidates through authenticated signaling.
4. Callee accepts or rejects. The caller can cancel while ringing.
5. WebRTC media connection moves the call to CONNECTED; network loss may move it to RECONNECTING.
6. Either participant can end an accepted call. Ring timeout produces MISSED.
7. Every participant action is validated server-side; stale/duplicate events cannot revive a terminal call.

## Planned implementation slices

### Slice 1 — domain foundation (implemented in this commit)
- Add pure Kotlin states/events for IDLE, RINGING, CONNECTING, CONNECTED, RECONNECTING and terminal outcomes.
- Ignore invalid/late events and permit a new call only after the prior call is terminal.
- Add JVM unit tests for the lifecycle.

### Slice 2 — backend signaling contract (not yet deployed)
- Add a canonical migration for call sessions and ICE candidate records.
- Require a direct conversation with exactly two active members.
- Enable RLS and participant-only access; prevent participants/SDP/offer fields from being reassigned.
- Add the required Realtime publication and test RLS against two separate users.
- Do not apply the migration to production until its SQL/RLS review is approved.

### Slice 3 — Android media and foreground call UI
- Add a pinned WebRTC Android AAR dependency.
- Request RECORD_AUDIO only when the user starts/answers a call; add MODIFY_AUDIO_SETTINGS and call audio routing.
- Implement SDP/ICE exchange, mute, speaker, end-call, connection timeout and resource cleanup.
- Keep the existing ChatHeader phone action as the entry point; the video action remains out of scope.

### Slice 4 — incoming-call delivery and lifecycle
- Add a data-only high-priority FCM call invitation, strict recipient validation, notification actions and Android foreground microphone service.
- Handle Android background-start restrictions, notification permission and lock-screen behavior.
- Never put SDP, ICE credentials or audio content in push payloads.

### Slice 5 — network reliability and verification
- Configure an authenticated/short-lived TURN credential source; never ship static TURN credentials in the APK.
- Test Wi-Fi/mobile handoff, symmetric NAT, denied microphone permission, process death, app background/foreground, busy/rejected/missed calls and simultaneous call attempts.
- Verify on two real Android devices and separate accounts.

## Security and compatibility invariants

- Only the caller and callee in the same active direct conversation can read or mutate that call.
- Group conversation types are rejected by the backend, even if a client attempts to create a call.
- Call state transitions are validated; terminal sessions are immutable except for server cleanup metadata.
- SDP, ICE candidates, access tokens and FCM tokens must not be written to logs.
- No service-role key, FCM service-account credential or static TURN secret is embedded in Android.
- No changes to message schema, message send RPC, outbox, delivery receipts, chat push retry pipeline or production release metadata are part of the call feature.

## Current limitations

The domain foundation alone does not place or receive a call. Backend signaling, WebRTC media, UI, FCM and TURN must be implemented and tested before the feature is usable. The production Supabase schema and Edge Functions have not been changed by this slice.
