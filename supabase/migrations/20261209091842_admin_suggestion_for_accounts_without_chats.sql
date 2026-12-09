begin;

create or replace function public.claim_new_user_admin_contact_suggestion()
returns boolean
language plpgsql
security invoker
set search_path = ''
as $function$
declare
    v_user_id uuid := auth.uid();
    v_has_active_conversation boolean;
    v_inserted integer;
begin
    if v_user_id is null then
        raise exception 'Authentication required' using errcode = '42501';
    end if;

    -- The feature is for accounts that have not joined any conversation,
    -- regardless of when their account was created.
    select exists (
        select 1
          from public.conversation_members cm
         where cm.user_id = v_user_id
           and cm.membership_state = 'active'
    )
    into v_has_active_conversation;

    -- Claim once for every account evaluated. Users with an existing
    -- conversation are marked as evaluated but are not shown the card.
    insert into public.messaging_admin_suggestion_views (user_id)
    values (v_user_id)
    on conflict (user_id) do nothing;

    get diagnostics v_inserted = row_count;

    return v_inserted = 1 and not v_has_active_conversation;
end;
$function$;

comment on function public.claim_new_user_admin_contact_suggestion() is
    'Authenticated invoker RPC. Shows the Admin contact suggestion once to any account with no active conversation, regardless of account creation date.';

commit;
