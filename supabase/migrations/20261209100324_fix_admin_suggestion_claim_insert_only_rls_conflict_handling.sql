begin;

create or replace function public.claim_admin_contact_suggestion()
returns jsonb
language plpgsql
security invoker
set search_path = ''
as $function$
declare
    v_user_id uuid := auth.uid();
    v_admin_user_id uuid;
    v_has_conversation_history boolean;
    v_inserted integer := 0;
begin
    if v_user_id is null then
        raise exception 'Authentication required' using errcode = '42501';
    end if;

    select messaging_private.get_verified_admin_user_id()
      into v_admin_user_id;

    if v_admin_user_id is null then
        return jsonb_build_object('admin_user_id', null, 'should_show_suggestion', false);
    end if;

    if v_user_id = v_admin_user_id then
        return jsonb_build_object('admin_user_id', v_admin_user_id, 'should_show_suggestion', false);
    end if;

    select messaging_private.has_any_conversation_history()
      into v_has_conversation_history;

    begin
        insert into public.messaging_admin_suggestion_views (user_id)
        values (v_user_id);
        v_inserted := 1;
    exception
        when unique_violation then
            v_inserted := 0;
    end;

    return jsonb_build_object(
        'admin_user_id', v_admin_user_id,
        'should_show_suggestion', (v_inserted = 1 and not v_has_conversation_history)
    );
end;
$function$;

revoke select (user_id) on table public.messaging_admin_suggestion_views from authenticated;

commit;