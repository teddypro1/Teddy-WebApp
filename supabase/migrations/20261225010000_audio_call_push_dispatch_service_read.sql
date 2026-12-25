-- The audio-call dispatcher uses the service-role client to verify a call
-- before sending its FCM notification. Client SELECT remains restricted.
grant select on table public.audio_calls to service_role;
