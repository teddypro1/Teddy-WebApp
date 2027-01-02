create table if not exists public.daily_life_entries (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  entry_date date not null,
  stage text not null default 'draft' check (stage in ('draft','in_progress','completed')),
  payload jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint daily_life_entries_user_date_key unique (user_id, entry_date),
  constraint daily_life_entries_payload_object check (jsonb_typeof(payload) = 'object')
);
create index if not exists daily_life_entries_user_date_idx
  on public.daily_life_entries (user_id, entry_date desc);
alter table public.daily_life_entries enable row level security;
revoke all on table public.daily_life_entries from anon, authenticated;
grant select, insert, update, delete on public.daily_life_entries to authenticated;
drop policy if exists "Users can read their own daily life entries" on public.daily_life_entries;
create policy "Users can read their own daily life entries"
  on public.daily_life_entries for select to authenticated
  using ((select auth.uid()) = user_id);
drop policy if exists "Users can create their own daily life entries" on public.daily_life_entries;
create policy "Users can create their own daily life entries"
  on public.daily_life_entries for insert to authenticated
  with check ((select auth.uid()) = user_id);
drop policy if exists "Users can update their own daily life entries" on public.daily_life_entries;
create policy "Users can update their own daily life entries"
  on public.daily_life_entries for update to authenticated
  using ((select auth.uid()) = user_id)
  with check ((select auth.uid()) = user_id);
drop policy if exists "Users can delete their own daily life entries" on public.daily_life_entries;
create policy "Users can delete their own daily life entries"
  on public.daily_life_entries for delete to authenticated
  using ((select auth.uid()) = user_id);
create or replace function public.set_daily_life_entry_updated_at()
returns trigger language plpgsql set search_path = pg_catalog
as $$
begin
  new.updated_at = now();
  return new;
end;
$$;
drop trigger if exists daily_life_entries_updated_at on public.daily_life_entries;
create trigger daily_life_entries_updated_at
before update on public.daily_life_entries
for each row execute function public.set_daily_life_entry_updated_at();
