begin;

create table if not exists public.user_presence (
    user_id uuid primary key references auth.users(id) on delete cascade,
    is_online boolean not null default false,
    last_seen_at timestamptz,
    updated_at timestamptz not null default now()
);

alter table public.user_presence enable row level security;

drop policy if exists messaging_presence_shared_conversation_select on public.user_presence;
create policy messaging_presence_shared_conversation_select
    on public.user_presence
    for select to authenticated
    using (
        user_id = (select auth.uid())
        or exists (
            select 1
            from public.conversation_members mine
            join public.conversation_members peer
              on peer.conversation_id = mine.conversation_id
            where mine.user_id = (select auth.uid())
              and mine.membership_state = 'active'
              and peer.user_id = user_presence.user_id
              and peer.membership_state = 'active'
        )
    );

drop policy if exists messaging_presence_own_insert on public.user_presence;
create policy messaging_presence_own_insert
    on public.user_presence
    for insert to authenticated
    with check (user_id = (select auth.uid()));

drop policy if exists messaging_presence_own_update on public.user_presence;
create policy messaging_presence_own_update
    on public.user_presence
    for update to authenticated
    using (user_id = (select auth.uid()))
    with check (user_id = (select auth.uid()));

grant select, insert, update on public.user_presence to authenticated;

create or replace function public.set_my_presence(p_is_online boolean)
returns void
language plpgsql
security definer
set search_path = ''
as $function$
declare
    v_user_id uuid := auth.uid();
begin
    if v_user_id is null then
        raise exception 'Authentication required' using errcode = '28000';
    end if;

    insert into public.user_presence (user_id, is_online, last_seen_at, updated_at)
    values (
        v_user_id,
        coalesce(p_is_online, false),
        case when coalesce(p_is_online, false) then null else now() end,
        now()
    )
    on conflict (user_id) do update
       set is_online = excluded.is_online,
           last_seen_at = case
               when excluded.is_online then public.user_presence.last_seen_at
               else now()
           end,
           updated_at = now();
end;
$function$;

revoke all on function public.set_my_presence(boolean) from public, anon;
grant execute on function public.set_my_presence(boolean) to authenticated;

create or replace function public.list_my_conversations()
returns table (
    conversation_id uuid,
    other_user_id uuid,
    display_name text,
    username text,
    avatar_url text,
    last_message_body text,
    last_message_sender_id uuid,
    last_message_at timestamptz,
    unread_count bigint,
    is_online boolean,
    last_seen_at timestamptz
)
language plpgsql
stable
security definer
set search_path = ''
as $function$
declare
    v_user_id uuid := auth.uid();
begin
    if v_user_id is null then
        raise exception 'Authentication required' using errcode = '28000';
    end if;

    return query
    select
        c.id,
        peer.user_id,
        coalesce(nullif(btrim(p.full_name), ''), 'Teddy user'),
        p.username,
        p.avatar_url,
        latest.body,
        latest.sender_id,
        coalesce(latest.created_at, c.last_message_at),
        coalesce(unread.total, 0)::bigint,
        coalesce(up.is_online and up.updated_at > now() - interval '90 seconds', false),
        up.last_seen_at
    from public.conversations c
    join public.conversation_members mine
      on mine.conversation_id = c.id
     and mine.user_id = v_user_id
     and mine.membership_state = 'active'
    join lateral (
        select cm.user_id
        from public.conversation_members cm
        where cm.conversation_id = c.id
          and cm.user_id <> v_user_id
          and cm.membership_state = 'active'
        order by cm.joined_at asc
        limit 1
    ) peer on true
    join public.profiles p on p.id = peer.user_id
    left join lateral (
        select m.body, m.sender_id, m.created_at
        from public.messages m
        where m.conversation_id = c.id
          and m.deleted_at is null
          and not exists (
              select 1 from public.message_deletions md
              where md.message_id = m.id and md.user_id = v_user_id
          )
        order by m.created_at desc, m.id desc
        limit 1
    ) latest on true
    left join lateral (
        select count(*) as total
        from public.message_receipts mr
        join public.messages m on m.id = mr.message_id
        where mr.conversation_id = c.id
          and mr.user_id = v_user_id
          and mr.read_at is null
          and m.sender_id <> v_user_id
          and m.deleted_at is null
          and not exists (
              select 1 from public.message_deletions md
              where md.message_id = m.id and md.user_id = v_user_id
          )
    ) unread on true
    left join public.user_presence up on up.user_id = peer.user_id
    where c.conversation_type = 'direct'
    order by coalesce(latest.created_at, c.last_message_at, c.created_at) desc;
end;
$function$;

revoke all on function public.list_my_conversations() from public, anon;
grant execute on function public.list_my_conversations() to authenticated;

drop policy if exists messaging_user_channel_receive on realtime.messages;
create policy messaging_user_channel_receive
    on realtime.messages
    for select to authenticated
    using (
        extension in ('broadcast', 'presence')
        and (select realtime.topic()) = 'messaging:user:' || (select auth.uid())::text
    );

drop policy if exists messaging_user_channel_send on realtime.messages;
create policy messaging_user_channel_send
    on realtime.messages
    for insert to authenticated
    with check (
        extension in ('broadcast', 'presence')
        and (select realtime.topic()) = 'messaging:user:' || (select auth.uid())::text
    );

do $publication$
begin
    if not exists (
        select 1 from pg_publication_tables
        where pubname = 'supabase_realtime'
          and schemaname = 'public'
          and tablename = 'user_presence'
    ) then
        alter publication supabase_realtime add table public.user_presence;
    end if;
end;
$publication$;

commit;
