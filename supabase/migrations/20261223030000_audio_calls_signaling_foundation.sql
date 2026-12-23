-- Teddy Audio Calls: secure one-to-one call signaling foundation.
-- Additive only. This migration is intentionally committed but NOT applied to production.
-- Audio media never passes through Supabase; these tables carry SDP/ICE control data only.

begin;

create table public.audio_calls (
    id uuid primary key default gen_random_uuid(),
    conversation_id uuid not null references public.conversations(id) on delete restrict,
    caller_id uuid not null references auth.users(id) on delete restrict,
    callee_id uuid not null references auth.users(id) on delete restrict,
    client_call_id uuid not null,
    status text not null default 'ringing'
        check (status in ('ringing', 'connecting', 'connected', 'reconnecting',
                          'rejected', 'cancelled', 'missed', 'ended', 'failed')),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    expires_at timestamptz not null default (now() + interval '45 seconds'),
    accepted_at timestamptz,
    ended_at timestamptz,
    constraint audio_calls_distinct_participants check (caller_id <> callee_id),
    constraint audio_calls_caller_client_call_unique unique (caller_id, client_call_id),
    constraint audio_calls_terminal_timestamp check (
        (status in ('rejected', 'cancelled', 'missed', 'ended', 'failed') and ended_at is not null)
        or
        (status not in ('rejected', 'cancelled', 'missed', 'ended', 'failed') and ended_at is null)
    )
);

create index audio_calls_caller_recent_idx on public.audio_calls (caller_id, created_at desc);
create index audio_calls_callee_recent_idx on public.audio_calls (callee_id, created_at desc);
create index audio_calls_conversation_recent_idx on public.audio_calls (conversation_id, created_at desc);
create index audio_calls_active_participants_idx on public.audio_calls (status, caller_id, callee_id)
    where status in ('ringing', 'connecting', 'connected', 'reconnecting');

create table public.audio_call_signals (
    id uuid primary key default gen_random_uuid(),
    call_id uuid not null references public.audio_calls(id) on delete cascade,
    client_signal_id uuid not null,
    sender_id uuid not null references auth.users(id) on delete restrict,
    signal_type text not null check (signal_type in ('offer', 'answer', 'ice_candidate', 'ice_complete')),
    payload jsonb not null,
    created_at timestamptz not null default now(),
    constraint audio_call_signal_client_id_unique unique (call_id, sender_id, client_signal_id),
    constraint audio_call_signal_payload_object check (jsonb_typeof(payload) = 'object'),
    constraint audio_call_signal_payload_size check (octet_length(payload::text) <= 16384)
);

create index audio_call_signals_call_cursor_idx
    on public.audio_call_signals (call_id, created_at, id);
create unique index audio_call_signals_one_offer_idx
    on public.audio_call_signals (call_id) where signal_type = 'offer';
create unique index audio_call_signals_one_answer_idx
    on public.audio_call_signals (call_id) where signal_type = 'answer';

alter table public.audio_calls enable row level security;
alter table public.audio_call_signals enable row level security;

create policy audio_calls_participant_select on public.audio_calls
    for select to authenticated
    using (caller_id = (select auth.uid()) or callee_id = (select auth.uid()));

create policy audio_call_signals_participant_select on public.audio_call_signals
    for select to authenticated
    using (exists (
        select 1 from public.audio_calls c
        where c.id = audio_call_signals.call_id
          and (c.caller_id = (select auth.uid()) or c.callee_id = (select auth.uid()))
    ));

-- No direct client mutations; all writes pass through identity-aware RPCs.
revoke all on public.audio_calls from public, anon, authenticated;
revoke all on public.audio_call_signals from public, anon, authenticated;
grant select on public.audio_calls, public.audio_call_signals to authenticated;

create or replace function public.create_audio_call(p_conversation_id uuid, p_client_call_id uuid)
returns uuid
language plpgsql
security definer
set search_path = ''
as $function$
declare
    v_user_id uuid := auth.uid();
    v_callee_id uuid;
    v_low_id uuid;
    v_high_id uuid;
    v_call_id uuid;
    v_existing_conversation_id uuid;
    v_member_count integer;
begin
    if v_user_id is null then
        raise exception 'Authentication required' using errcode = '28000';
    end if;
    if p_conversation_id is null or p_client_call_id is null then
        raise exception 'Conversation and client call IDs are required' using errcode = '22023';
    end if;

    select case
        when c.direct_user_low_id = v_user_id then c.direct_user_high_id
        when c.direct_user_high_id = v_user_id then c.direct_user_low_id
        else null
    end
    into v_callee_id
    from public.conversations c
    where c.id = p_conversation_id and c.conversation_type = 'direct'
    for share;

    if v_callee_id is null or v_callee_id = v_user_id then
        raise exception 'Audio calls require an existing one-to-one conversation' using errcode = '22023';
    end if;

    -- Lock the active membership rows so a concurrent leave/removal cannot race call creation.
    perform 1 from public.conversation_members cm
     where cm.conversation_id = p_conversation_id
       and cm.membership_state = 'active'
     for share;

    select count(*)::integer into v_member_count
    from public.conversation_members cm
    where cm.conversation_id = p_conversation_id
      and cm.membership_state = 'active'
      and cm.user_id in (v_user_id, v_callee_id);

    if v_member_count <> 2 or exists (
        select 1 from public.conversation_members cm
        where cm.conversation_id = p_conversation_id
          and cm.membership_state = 'active'
          and cm.user_id not in (v_user_id, v_callee_id)
    ) then
        raise exception 'Both direct conversation members must be active' using errcode = '42501';
    end if;

    v_low_id := least(v_user_id, v_callee_id);
    v_high_id := greatest(v_user_id, v_callee_id);
    perform pg_advisory_xact_lock(hashtextextended(v_low_id::text, 0));
    perform pg_advisory_xact_lock(hashtextextended(v_high_id::text, 0));

    -- Retrying the same client-generated call ID returns the original server row.
    select c.id, c.conversation_id into v_call_id, v_existing_conversation_id
      from public.audio_calls c
     where c.caller_id = v_user_id and c.client_call_id = p_client_call_id;
    if v_call_id is not null then
        if v_existing_conversation_id = p_conversation_id then
            return v_call_id;
        end if;
        raise exception 'Client call ID was already used for another conversation' using errcode = '22023';
    end if;

    if exists (
        select 1 from public.audio_calls c
        where c.status in ('ringing', 'connecting', 'connected', 'reconnecting')
          and (c.caller_id in (v_user_id, v_callee_id)
               or c.callee_id in (v_user_id, v_callee_id))
    ) then
        raise exception 'One of the participants is already in an audio call' using errcode = '55P03';
    end if;

    insert into public.audio_calls (conversation_id, caller_id, callee_id, client_call_id)
    values (p_conversation_id, v_user_id, v_callee_id, p_client_call_id)
    returning id into v_call_id;
    return v_call_id;
end;
$function$;

create or replace function public.respond_audio_call(p_call_id uuid, p_action text)
returns text
language plpgsql
security definer
set search_path = ''
as $function$
declare
    v_user_id uuid := auth.uid();
    v_call public.audio_calls%rowtype;
    v_next_status text;
begin
    if v_user_id is null then
        raise exception 'Authentication required' using errcode = '28000';
    end if;
    if p_action is null or p_action not in ('accept', 'reject', 'cancel', 'timeout', 'connected', 'reconnecting', 'end', 'fail') then
        raise exception 'Unsupported call action' using errcode = '22023';
    end if;

    select * into v_call from public.audio_calls where id = p_call_id for update;
    if not found or v_user_id not in (v_call.caller_id, v_call.callee_id) then
        raise exception 'Call not found or access denied' using errcode = '42501';
    end if;

    v_next_status := v_call.status;
    -- State RPCs are safe to retry after a lost HTTP response.
    if p_action = 'accept' and v_user_id = v_call.callee_id and v_call.status = 'connecting' then
        return v_call.status;
    elsif p_action = 'reject' and v_user_id = v_call.callee_id and v_call.status = 'rejected' then
        return v_call.status;
    elsif p_action = 'cancel' and v_user_id = v_call.caller_id and v_call.status = 'cancelled' then
        return v_call.status;
    elsif p_action = 'timeout' and v_user_id = v_call.callee_id and v_call.status = 'missed' then
        return v_call.status;
    elsif p_action = 'connected' and v_call.status = 'connected' then
        return v_call.status;
    elsif p_action = 'reconnecting' and v_call.status = 'reconnecting' then
        return v_call.status;
    elsif p_action = 'end' and v_call.status = 'ended' then
        return v_call.status;
    elsif p_action = 'fail' and v_call.status = 'failed' then
        return v_call.status;
    end if;

    if p_action = 'accept' and v_user_id = v_call.callee_id and v_call.status = 'ringing' then
        v_next_status := 'connecting';
    elsif p_action = 'reject' and v_user_id = v_call.callee_id and v_call.status = 'ringing' then
        v_next_status := 'rejected';
    elsif p_action = 'cancel' and v_user_id = v_call.caller_id and v_call.status = 'ringing' then
        v_next_status := 'cancelled';
    elsif p_action = 'timeout' and v_user_id = v_call.callee_id
          and v_call.status = 'ringing' and now() >= v_call.expires_at then
        v_next_status := 'missed';
    elsif p_action = 'connected' and v_call.status in ('connecting', 'reconnecting') then
        v_next_status := 'connected';
    elsif p_action = 'reconnecting' and v_call.status = 'connected' then
        v_next_status := 'reconnecting';
    elsif p_action = 'end' and v_call.status in ('connecting', 'connected', 'reconnecting') then
        v_next_status := 'ended';
    elsif p_action = 'fail' and v_call.status in ('ringing', 'connecting', 'connected', 'reconnecting') then
        v_next_status := 'failed';
    else
        raise exception 'Invalid or stale audio call transition' using errcode = '22023';
    end if;

    update public.audio_calls
    set status = v_next_status,
        updated_at = now(),
        accepted_at = case when v_next_status = 'connecting' and p_action = 'accept'
                           then now() else accepted_at end,
        ended_at = case when v_next_status in ('rejected', 'cancelled', 'missed', 'ended', 'failed')
                        then now() else null end
    where id = p_call_id;
    return v_next_status;
end;
$function$;

create or replace function public.publish_audio_call_signal(
    p_call_id uuid, p_client_signal_id uuid, p_signal_type text, p_payload jsonb
)
returns uuid
language plpgsql
security definer
set search_path = ''
as $function$
declare
    v_user_id uuid := auth.uid();
    v_call public.audio_calls%rowtype;
    v_signal_id uuid;
    v_existing_type text;
    v_existing_payload jsonb;
begin
    if v_user_id is null then
        raise exception 'Authentication required' using errcode = '28000';
    end if;
    if p_client_signal_id is null
       or p_signal_type is null
       or p_signal_type not in ('offer', 'answer', 'ice_candidate', 'ice_complete')
       or p_payload is null or jsonb_typeof(p_payload) <> 'object'
       or octet_length(p_payload::text) > 16384 then
        raise exception 'Invalid audio call signal payload' using errcode = '22023';
    end if;

    select * into v_call from public.audio_calls where id = p_call_id for share;
    if not found or v_user_id not in (v_call.caller_id, v_call.callee_id) then
        raise exception 'Call not found or access denied' using errcode = '42501';
    end if;

    select s.id, s.signal_type, s.payload
      into v_signal_id, v_existing_type, v_existing_payload
      from public.audio_call_signals s
     where s.call_id = p_call_id
       and s.sender_id = v_user_id
       and s.client_signal_id = p_client_signal_id;
    if v_signal_id is not null then
        if v_existing_type = p_signal_type and v_existing_payload = p_payload then
            return v_signal_id;
        end if;
        raise exception 'Client signal ID was already used for different signal data' using errcode = '22023';
    end if;

    if p_signal_type = 'offer' then
        if v_user_id <> v_call.caller_id or v_call.status <> 'ringing' then
            raise exception 'Only the caller may publish an offer while ringing' using errcode = '42501';
        end if;
    elsif p_signal_type = 'answer' then
        if v_user_id <> v_call.callee_id or v_call.status <> 'connecting' then
            raise exception 'Only the callee may publish an answer after accepting' using errcode = '42501';
        end if;
    elsif v_call.status not in ('ringing', 'connecting', 'connected', 'reconnecting') then
        raise exception 'Call is no longer active' using errcode = '22023';
    end if;

    insert into public.audio_call_signals (call_id, client_signal_id, sender_id, signal_type, payload)
    values (p_call_id, p_client_signal_id, v_user_id, p_signal_type, p_payload)
    returning id into v_signal_id;
    return v_signal_id;
end;
$function$;

revoke all on function public.create_audio_call(uuid, uuid) from public, anon;
revoke all on function public.respond_audio_call(uuid, text) from public, anon;
revoke all on function public.publish_audio_call_signal(uuid, uuid, text, jsonb) from public, anon;
grant execute on function public.create_audio_call(uuid, uuid) to authenticated;
grant execute on function public.respond_audio_call(uuid, text) to authenticated;
grant execute on function public.publish_audio_call_signal(uuid, uuid, text, jsonb) to authenticated;

do $publication$
begin
    if not exists (select 1 from pg_publication_tables
        where pubname = 'supabase_realtime' and schemaname = 'public' and tablename = 'audio_calls') then
        execute 'alter publication supabase_realtime add table public.audio_calls';
    end if;
    if not exists (select 1 from pg_publication_tables
        where pubname = 'supabase_realtime' and schemaname = 'public' and tablename = 'audio_call_signals') then
        execute 'alter publication supabase_realtime add table public.audio_call_signals';
    end if;
end;
$publication$;

commit;
