begin;

create table if not exists public.messaging_admin_suggestion_views (
    user_id uuid primary key references auth.users(id) on delete cascade,
    viewed_at timestamptz not null default now()
);

alter table public.messaging_admin_suggestion_views enable row level security;
revoke all on table public.messaging_admin_suggestion_views from public, anon, authenticated;

create or replace function public.claim_new_user_admin_contact_suggestion()
returns boolean
language plpgsql
security definer
set search_path = ''
as $function$
declare
    v_user_id uuid := auth.uid();
    v_profile_created_at timestamptz;
    v_inserted integer;
begin
    if v_user_id is null then
        raise exception 'Authentication required' using errcode = '42501';
    end if;

    select p.created_at
      into v_profile_created_at
      from public.profiles p
     where p.id = v_user_id;

    -- Only accounts created from the rollout date onward are eligible.
    if v_profile_created_at is null
       or v_profile_created_at < timestamptz '2026-12-09 00:00:00+00' then
        return false;
    end if;

    insert into public.messaging_admin_suggestion_views (user_id)
    values (v_user_id)
    on conflict (user_id) do nothing;

    get diagnostics v_inserted = row_count;
    return v_inserted = 1;
end;
$function$;

revoke all on function public.claim_new_user_admin_contact_suggestion() from public;
revoke all on function public.claim_new_user_admin_contact_suggestion() from anon;
revoke all on function public.claim_new_user_admin_contact_suggestion() from authenticated;
grant execute on function public.claim_new_user_admin_contact_suggestion() to authenticated;

comment on table public.messaging_admin_suggestion_views is
    'Server-side one-time display record for the new-account Admin contact suggestion in Chat List.';

comment on function public.claim_new_user_admin_contact_suggestion() is
    'Atomically claims the one-time Admin contact suggestion for accounts created on or after 2026-12-09 UTC.';

commit;
