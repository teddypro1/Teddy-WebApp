-- Durable incoming-call FCM delivery, isolated from the existing chat push outbox.
-- The initial audio_calls insert and its push outbox row commit atomically.
-- Dispatch uses the already configured chat_push_dispatch_secret and Firebase service account.

begin;

create table public.audio_call_push_outbox (
    id uuid primary key default gen_random_uuid(),
    call_id uuid not null references public.audio_calls(id) on delete cascade,
    status text not null default 'pending'
        check (status in ('pending', 'processing', 'sent', 'failed')),
    attempts integer not null default 0 check (attempts >= 0),
    next_attempt_at timestamptz not null default now(),
    processing_started_at timestamptz,
    last_error text,
    created_at timestamptz not null default now(),
    sent_at timestamptz,
    constraint audio_call_push_outbox_call_unique unique (call_id)
);

create index audio_call_push_outbox_pending_idx
    on public.audio_call_push_outbox (next_attempt_at, created_at)
    where status in ('pending', 'processing');

alter table public.audio_call_push_outbox enable row level security;
revoke all on public.audio_call_push_outbox from public, anon, authenticated;
grant select, insert, update, delete on public.audio_call_push_outbox to service_role;

create or replace function public.audio_call_push_claim(p_outbox_id uuid)
returns setof public.audio_call_push_outbox
language plpgsql
security definer
set search_path = ''
as $function$
begin
    return query
    update public.audio_call_push_outbox o
       set status = 'processing',
           attempts = o.attempts + 1,
           processing_started_at = now(),
           last_error = null
     where o.id = p_outbox_id
       and o.attempts < 5
       and (
           (o.status = 'pending' and o.next_attempt_at <= now())
           or
           (o.status = 'processing' and o.processing_started_at < now() - interval '2 minutes')
       )
    returning o.*;
end;
$function$;

revoke all on function public.audio_call_push_claim(uuid) from public, anon, authenticated;
grant execute on function public.audio_call_push_claim(uuid) to service_role;

create or replace function messaging_private.post_audio_call_push(p_outbox_id uuid)
returns void
language plpgsql
security definer
set search_path = ''
as $function$
declare
    v_secret text;
begin
    select s.decrypted_secret into v_secret
      from vault.decrypted_secrets s
     where s.name = 'chat_push_dispatch_secret';
    if v_secret is null then
        return;
    end if;

    perform net.http_post(
        url := 'https://axklmzuepqcbxsbxvtdn.supabase.co/functions/v1/dispatch-audio-call-push',
        headers := jsonb_build_object('Content-Type', 'application/json', 'x-push-secret', v_secret),
        body := jsonb_build_object('outbox_id', p_outbox_id),
        timeout_milliseconds := 5000
    );
exception when others then
    raise warning 'audio-call push dispatch call failed: %', sqlerrm;
end;
$function$;

create or replace function messaging_private.enqueue_audio_call_push()
returns trigger
language plpgsql
security definer
set search_path = ''
as $function$
declare
    v_outbox_id uuid;
begin
    insert into public.audio_call_push_outbox (call_id)
    values (new.id)
    on conflict (call_id) do nothing
    returning id into v_outbox_id;

    if v_outbox_id is not null then
        perform messaging_private.post_audio_call_push(v_outbox_id);
    end if;
    return new;
end;
$function$;

drop trigger if exists audio_calls_enqueue_push on public.audio_calls;
create trigger audio_calls_enqueue_push
after insert on public.audio_calls
for each row execute function messaging_private.enqueue_audio_call_push();

revoke all on function messaging_private.post_audio_call_push(uuid) from public, anon, authenticated;
revoke all on function messaging_private.enqueue_audio_call_push() from public, anon, authenticated;
create or replace function messaging_private.maintain_audio_call_delivery()
returns void
language plpgsql
security definer
set search_path = ''
as $function$
declare
    r record;
begin
    -- Expire unanswered calls so clients receive a terminal Realtime update.
    update public.audio_calls
       set status = 'missed',
           updated_at = now(),
           ended_at = now()
     where status = 'ringing'
       and expires_at <= now();

    update public.audio_call_push_outbox
       set status = 'failed',
           last_error = coalesce(last_error, 'maximum retry attempts reached'),
           processing_started_at = null
     where status in ('pending', 'processing')
       and attempts >= 5
       and (
           (status = 'pending' and next_attempt_at <= now())
           or
           (status = 'processing' and processing_started_at < now() - interval '2 minutes')
       );

    for r in
        select id
          from public.audio_call_push_outbox
         where attempts < 5
           and (
               (status = 'pending' and next_attempt_at <= now())
               or
               (status = 'processing' and processing_started_at < now() - interval '2 minutes')
           )
         order by created_at
         limit 100
    loop
        perform messaging_private.post_audio_call_push(r.id);
    end loop;

    delete from public.audio_call_push_outbox
     where created_at < now() - interval '7 days'
       and status in ('sent', 'failed');
end;
$function$;

revoke all on function messaging_private.maintain_audio_call_delivery() from public, anon, authenticated;

do $schedule$
begin
    if not exists (
        select 1 from cron.job where jobname = 'audio-call-delivery-maintenance'
    ) then
        perform cron.schedule(
            'audio-call-delivery-maintenance',
            '30 seconds',
            'select messaging_private.maintain_audio_call_delivery()'
        );
    end if;
end;
$schedule$;

commit;
