begin;

create or replace function messaging_private.has_any_conversation_history()
returns boolean
language sql
stable
security definer
set search_path = ''
as $function$
    select exists (
        select 1
          from public.conversation_members cm
         where cm.user_id = (select auth.uid())
    );
$function$;

revoke all on function messaging_private.has_any_conversation_history() from public;
revoke all on function messaging_private.has_any_conversation_history() from anon;
grant execute on function messaging_private.has_any_conversation_history() to authenticated;

create or replace function public.claim_new_user_admin_contact_suggestion()
returns boolean
language plpgsql
security invoker
set search_path = ''
as $function$
declare
    v_user_id uuid := auth.uid();
    v_has_conversation_history boolean;
    v_inserted integer;
begin
    if v_user_id is null then
        raise exception 'Authentication required' using errcode = '42501';
    end if;

    select messaging_private.has_any_conversation_history()
      into v_has_conversation_history;

    insert into public.messaging_admin_suggestion_views (user_id)
    values (v_user_id)
    on conflict (user_id) do nothing;

    get diagnostics v_inserted = row_count;

    return v_inserted = 1 and not v_has_conversation_history;
end;
$function$;

comment on function messaging_private.has_any_conversation_history() is
    'Private helper: returns whether the authenticated user has ever had a conversation membership, including inactive memberships.';

comment on function public.claim_new_user_admin_contact_suggestion() is
    'Authenticated invoker RPC. Shows the Admin contact suggestion once to any account with no conversation history, regardless of account creation date.';

commit;
