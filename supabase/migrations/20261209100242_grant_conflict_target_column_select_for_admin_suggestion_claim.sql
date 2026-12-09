begin;
grant select (user_id) on table public.messaging_admin_suggestion_views to authenticated;
commit;