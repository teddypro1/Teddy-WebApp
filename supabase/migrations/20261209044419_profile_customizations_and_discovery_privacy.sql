begin;

create table if not exists public.profile_customizations (
    user_id uuid primary key references auth.users(id) on delete cascade,
    cover_url text,
    website_url text,
    instagram_url text,
    facebook_url text,
    github_url text,
    is_discoverable boolean not null default true,
    show_bio boolean not null default true,
    show_social_links boolean not null default true,
    theme_accent text not null default 'emerald',
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    constraint profile_customizations_theme_accent_check
        check (theme_accent in ('emerald', 'ocean', 'violet', 'rose')),
    constraint profile_customizations_cover_url_check
        check (cover_url is null or (char_length(cover_url) <= 2048 and cover_url ~* '^https://')),
    constraint profile_customizations_website_url_check
        check (website_url is null or (char_length(website_url) <= 500 and website_url ~* '^https?://')),
    constraint profile_customizations_instagram_url_check
        check (instagram_url is null or (char_length(instagram_url) <= 500 and instagram_url ~* '^https?://')),
    constraint profile_customizations_facebook_url_check
        check (facebook_url is null or (char_length(facebook_url) <= 500 and facebook_url ~* '^https?://')),
    constraint profile_customizations_github_url_check
        check (github_url is null or (char_length(github_url) <= 500 and github_url ~* '^https?://'))
);

alter table public.profile_customizations enable row level security;
revoke all on table public.profile_customizations from anon, public;
grant select, insert, update, delete on table public.profile_customizations to authenticated;

drop policy if exists profile_customizations_owner_all on public.profile_customizations;
create policy profile_customizations_owner_all
    on public.profile_customizations
    for all
    to authenticated
    using ((select auth.uid()) = user_id)
    with check ((select auth.uid()) = user_id);

drop function if exists public.search_public_profiles(text, integer);

create function public.search_public_profiles(
    search_query text,
    result_limit integer default 20
)
returns table (
    id uuid,
    full_name text,
    username text,
    bio text,
    avatar_url text,
    cover_url text,
    website_url text,
    instagram_url text,
    facebook_url text,
    github_url text
)
language plpgsql
stable
security definer
set search_path = ''
as $function$
declare
    normalized_query text;
    safe_limit integer;
begin
    if auth.uid() is null then
        raise exception 'Authentication required' using errcode = '42501';
    end if;

    normalized_query := lower(btrim(coalesce(search_query, '')));
    if char_length(normalized_query) < 2 then return; end if;
    if char_length(normalized_query) > 30 then normalized_query := left(normalized_query, 30); end if;
    safe_limit := greatest(1, least(coalesce(result_limit, 20), 20));

    return query
    select
        p.id,
        p.full_name,
        p.username,
        case when coalesce(c.show_bio, true) then p.bio else ''::text end,
        p.avatar_url,
        c.cover_url,
        case when coalesce(c.show_social_links, true) then c.website_url else null::text end,
        case when coalesce(c.show_social_links, true) then c.instagram_url else null::text end,
        case when coalesce(c.show_social_links, true) then c.facebook_url else null::text end,
        case when coalesce(c.show_social_links, true) then c.github_url else null::text end
    from public.profiles p
    left join public.profile_customizations c on c.user_id = p.id
    where p.id <> auth.uid()
      and p.username is not null
      and p.username <> ''
      and coalesce(c.is_discoverable, true)
      and strpos(lower(p.username), normalized_query) > 0
    order by case when lower(p.username) = normalized_query then 0 else 1 end, lower(p.username)
    limit safe_limit;
end;
$function$;

revoke all on function public.search_public_profiles(text, integer) from public;
revoke all on function public.search_public_profiles(text, integer) from anon;
revoke all on function public.search_public_profiles(text, integer) from authenticated;
grant execute on function public.search_public_profiles(text, integer) to authenticated;

comment on table public.profile_customizations is
    'Owner-controlled profile cover, social links, discovery/privacy preferences, and profile accent theme.';
comment on function public.search_public_profiles(text, integer) is
    'Authenticated username discovery. Respects per-user discoverability, bio visibility, and social-link visibility preferences.';

commit;
