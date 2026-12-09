begin;

alter table public.messaging_admin_suggestion_views
    add column if not exists dismissed_at timestamptz;

create or replace function messaging_private.claim_admin_contact_suggestion()
returns jsonb
language plpgsql
security definer
set search_path = ''
as $function$
declare
    v_user_id uuid := auth.uid();
    v_admin_user_id uuid;
    v_has_conversation_history boolean;
    v_dismissed_at timestamptz;
begin
    if v_user_id is null then
        raise exception 'Authentication required' using errcode = '42501';
    end if;

    select messaging_private.get_verified_admin_user_id()
      into v_admin_user_id;

    if v_admin_user_id is null or v_user_id = v_admin_user_id then
        return jsonb_build_object('admin_user_id', v_admin_user_id, 'should_show_suggestion', false);
    end if;

    select messaging_private.has_any_conversation_history()
      into v_has_conversation_history;

    insert into public.messaging_admin_suggestion_views (user_id)
    values (v_user_id)
    on conflict (user_id) do nothing;

    select v.dismissed_at
      into v_dismissed_at
      from public.messaging_admin_suggestion_views v
     where v.user_id = v_user_id;

    return jsonb_build_object(
        'admin_user_id', v_admin_user_id,
        'should_show_suggestion',
            (not v_has_conversation_history and v_dismissed_at is null)
    );
end;
$function$;

revoke all on function messaging_private.claim_admin_contact_suggestion() from public;
revoke all on function messaging_private.claim_admin_contact_suggestion() from anon;
grant execute on function messaging_private.claim_admin_contact_suggestion() to authenticated;

create or replace function messaging_private.dismiss_admin_contact_suggestion()
returns boolean
language plpgsql
security definer
set search_path = ''
as $function$
declare
    v_user_id uuid := auth.uid();
begin
    if v_user_id is null then
        raise exception 'Authentication required' using errcode = '42501';
    end if;

    update public.messaging_admin_suggestion_views
       set dismissed_at = coalesce(dismissed_at, now())
     where user_id = v_user_id;

    return found;
end;
$function$;

revoke all on function messaging_private.dismiss_admin_contact_suggestion() from public;
revoke all on function messaging_private.dismiss_admin_contact_suggestion() from anon;
grant execute on function messaging_private.dismiss_admin_contact_suggestion() to authenticated;

create or replace function public.claim_admin_contact_suggestion()
returns jsonb
language sql
security invoker
set search_path = ''
as $function$
    select messaging_private.claim_admin_contact_suggestion();
$function$;

revoke all on function public.claim_admin_contact_suggestion() from public;
revoke all on function public.claim_admin_contact_suggestion() from anon;
grant execute on function public.claim_admin_contact_suggestion() to authenticated;

create or replace function public.dismiss_admin_contact_suggestion()
returns boolean
language sql
security invoker
set search_path = ''
as $function$
    select messaging_private.dismiss_admin_contact_suggestion();
$function$;

revoke all on function public.dismiss_admin_contact_suggestion() from public;
revoke all on function public.dismiss_admin_contact_suggestion() from anon;
grant execute on function public.dismiss_admin_contact_suggestion() to authenticated;

commit;