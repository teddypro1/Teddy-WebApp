# FCM chat notifications and inline reply

## Intended Android behavior

- Chat notifications use a dedicated high-importance Android notification channel so eligible devices can display heads-up alerts. Android notification permission, channel settings, Do Not Disturb, and device/OEM policy still control actual presentation.
- The notification shows the sender display name and a bounded message preview supplied by the authenticated server-side notification function.
- The notification includes an Android RemoteInput Reply action. The action is marked as authentication-required where the AndroidX notification API supports it; the receiver independently checks device lock state on every supported Android version before accepting a reply.
- The reply is submitted through the existing MessagingRepository.sendMessage() path. The encrypted local outbox, idempotent client_message_id, retry scheduler, and existing Supabase authorization remain the message transport. The reply action does not navigate to the chat screen.
- A notification reply is scoped to the account that received the push. If the user has signed out or switched accounts, the reply is rejected.

## Server payload contract

The source Edge Function at `backend/supabase/functions/send-chat-message-notification/index.ts` includes `sender_name` and `message_body` in the FCM data payload. The body preview is bounded to 700 Unicode code points to remain within FCM's data-message size budget. When an older deployed function has not yet started sending the new fields, Android falls back to one authenticated message-by-ID read (without a receipt query) and uses the existing cached conversation display name when available.

**Deployment note:** committing this Edge Function source does not deploy it to Supabase. The function must be deployed separately before live FCM notifications can include the sender name and message preview directly in the push payload. No database migration or RLS change is part of this feature.

## Notification channel migration

Android does not let an app raise the importance of a channel after the user/device has created it. Chat notifications therefore use the new channel ID `teddy_chat_messages_v2` with HIGH importance; the previous general channel is retained for non-chat notifications. Users can still lower or disable the channel in Android Settings.

## Verification

Cloud Debug Build validates Android compilation. Device testing is still required for heads-up presentation, lockscreen authentication, inline reply, offline outbox retry, sign-out/account-switch rejection, and OEM notification settings.


## Conversation notification presentation

- A single stable notification ID is used per conversation. New incoming messages update the existing notification instead of creating a stack of unrelated alerts.
- AndroidX MessagingStyle stores and displays the latest eight distinct incoming messages (up to 24 hours old). Duplicate FCM deliveries are ignored; long message text is retained in the expanded conversation view and naturally collapsed by Android in compact views.
- The notification small icon uses a monochrome silhouette derived from the Epp launcher foreground mark (the orange droplet/flame brand shape), while the full launcher artwork remains the large icon.
- Successful inline replies clear the replied-to notification history and dismiss the notification when there are no newer messages to preserve. A newer incoming message keeps the conversation notification visible.
- The operating system controls the exact RemoteInput composer layout. The Reply action now uses the app's send glyph and a concise input hint; spacing and alignment can still vary by Android/OEM version.


## Notification layout refinement

- Chat notifications use the standard Android notification template with the Epp app label in the system header and the sender display name as the notification title beneath it. This avoids Android MessagingStyle's OEM-generated single-line "app · participant · time" header.
- A single message expands with BigTextStyle. Multiple messages use InboxStyle with the latest eight entries; long individual lines are bounded for readability while the latest compact preview remains available.
- The status-bar/header small icon is a monochrome vector silhouette derived from the actual Epp launcher foreground mark rather than a generic chat bubble. The full launcher icon remains the notification large icon.
- OS-generated suggested-reply chips are disabled so the notification presents one consistent inline Reply composer. The text field and its submit affordance are rendered by Android SystemUI and cannot be pixel-positioned by the app; their exact geometry remains device/OEM dependent.
- Updating an existing conversation notification is allowed to alert again for each distinct incoming message, while its stable conversation notification ID prevents duplicate notification cards.
