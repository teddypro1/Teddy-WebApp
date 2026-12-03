create or replace function public.list_my_conversations_with_receipts()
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
    last_seen_at timestamptz,
    last_message_id uuid,
    last_message_client_message_id uuid,
    last_message_recipient_count bigint,
    last_message_delivered_count bigint,
    last_message_read_count bigint
)
language sql
stable
set search_path = ''
as $function$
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
        up.last_seen_at,
        latest.id,
        latest.client_message_id,
        coalesce(receipt.recipient_count, 0)::bigint,
        coalesce(receipt.delivered_count, 0)::bigint,
        coalesce(receipt.read_count, 0)::bigint
    from public.conversations c
    join public.conversation_members mine
      on mine.conversation_id = c.id
     and mine.user_id = (select auth.uid())
     and mine.membership_state = 'active'
    join lateral (
        select cm.user_id
        from public.conversation_members cm
        where cm.conversation_id = c.id
          and cm.user_id <> (select auth.uid())
          and cm.membership_state = 'active'
        order by cm.joined_at asc
        limit 1
    ) peer on true
    join public.profiles p on p.id = peer.user_id
    left join lateral (
        select m.id, m.client_message_id, m.body, m.sender_id, m.created_at
        from public.messages m
        where m.conversation_id = c.id
          and m.deleted_at is null
          and not exists (
              select 1 from public.message_deletions md
              where md.message_id = m.id and md.user_id = (select auth.uid())
          )
        order by m.created_at desc, m.id desc
        limit 1
    ) latest on true
    left join lateral (
        select
            count(*) as recipient_count,
            count(*) filter (where mr.delivered_at is not null) as delivered_count,
            count(*) filter (where mr.read_at is not null) as read_count
        from public.message_receipts mr
        where mr.conversation_id = c.id
          and mr.message_id = latest.id
    ) receipt on true
    left join lateral (
        select count(*) as total
        from public.message_receipts mr
        join public.messages m on m.id = mr.message_id
        where mr.conversation_id = c.id
          and mr.user_id = (select auth.uid())
          and mr.read_at is null
          and m.sender_id <> (select auth.uid())
          and m.deleted_at is null
          and not exists (
              select 1 from public.message_deletions md
              where md.message_id = m.id and md.user_id = (select auth.uid())
          )
    ) unread on true
    left join public.user_presence up on up.user_id = peer.user_id
    where c.conversation_type = 'direct'
    order by coalesce(latest.created_at, c.last_message_at, c.created_at) desc;
$function$;

revoke all on function public.list_my_conversations_with_receipts() from public, anon;
grant execute on function public.list_my_conversations_with_receipts() to authenticated;
