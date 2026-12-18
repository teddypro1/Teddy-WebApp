-- Keep message and read-receipt state changes atomic with their push outbox rows.
-- If the outbox insert fails, roll back the originating write instead of silently
-- accepting a message/read state that can never be dispatched.

create or replace function messaging_private.enqueue_message_push()
returns trigger
language plpgsql
security definer
set search_path = ''
as $function$
declare
  v_id uuid;
begin
  if new.deleted_at is null then
    insert into public.chat_push_outbox (kind, message_id, conversation_id)
    values ('chat_message', new.id, new.conversation_id)
    on conflict (message_id) where kind = 'chat_message' do nothing
    returning id into v_id;

    if v_id is not null then
      perform messaging_private.post_chat_push(v_id);
    end if;
  end if;

  return new;
end;
$function$;

create or replace function messaging_private.enqueue_read_sync_push()
returns trigger
language plpgsql
security definer
set search_path = ''
as $function$
declare
  r record;
  v_id uuid;
begin
  for r in
    select n.user_id, n.conversation_id, max(m.created_at) as read_up_to
      from new_rows n
      join old_rows o
        on o.message_id = n.message_id
       and o.user_id = n.user_id
      join public.messages m on m.id = n.message_id
     where o.read_at is null
       and n.read_at is not null
     group by n.user_id, n.conversation_id
  loop
    insert into public.chat_push_outbox (kind, user_id, conversation_id, read_up_to)
    values ('chat_read', r.user_id, r.conversation_id, r.read_up_to)
    returning id into v_id;

    perform messaging_private.post_chat_push(v_id);
  end loop;

  return null;
end;
$function$;
