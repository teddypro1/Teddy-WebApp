-- Scheduled admin push queue, private dispatch RPCs, and public notification image bucket.
-- The scheduler shared secret is provisioned separately in Supabase Vault (not stored in git).
create table if not exists public.scheduled_push_notifications (
  id uuid primary key default gen_random_uuid(),
  admin_user_id uuid not null references auth.users(id) on delete cascade,
  title text not null check (char_length(title) between 1 and 100),
  body text not null check (char_length(body) between 1 and 500),
  audience text not null check (audience in ('all_users','selected_users')),
  recipient_emails text[] not null default '{}',
  image_url text,
  scheduled_at timestamptz not null,
  timezone text not null default 'Asia/Dhaka',
  status text not null default 'pending' check (status in ('pending','processing','sent','failed','cancelled')),
  attempts integer not null default 0,
  total_devices integer not null default 0,
  sent_count integer not null default 0,
  failed_count integer not null default 0,
  last_error text,
  created_at timestamptz not null default now(),
  claimed_at timestamptz,
  sent_at timestamptz,
  history_id uuid references public.notification_history(id) on delete set null,
  constraint scheduled_push_recipient_limit check (audience <> 'selected_users' or cardinality(recipient_emails) between 1 and 100),
  constraint scheduled_push_image_url_https check (image_url is null or image_url ~ '^https://')
);
create index if not exists scheduled_push_due_idx on public.scheduled_push_notifications (scheduled_at, created_at) where status = 'pending';
create index if not exists scheduled_push_admin_idx on public.scheduled_push_notifications (admin_user_id, created_at desc);
alter table public.scheduled_push_notifications enable row level security;
revoke all on public.scheduled_push_notifications from anon, authenticated;
grant all on public.scheduled_push_notifications to service_role;
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('notification-images', 'notification-images', true, 1048576, array['image/jpeg','image/png','image/bmp'])
on conflict (id) do update set public = excluded.public, file_size_limit = excluded.file_size_limit, allowed_mime_types = excluded.allowed_mime_types;
create or replace function public.verify_scheduled_push_worker_secret(candidate text)
returns boolean language sql security definer set search_path = ''
as $$
  select candidate is not null and candidate = (
    select decrypted_secret from vault.decrypted_secrets where name = 'scheduled_push_worker_secret' limit 1
  );
$$;
revoke all on function public.verify_scheduled_push_worker_secret(text) from public, anon, authenticated;
grant execute on function public.verify_scheduled_push_worker_secret(text) to service_role;
create or replace function public.claim_scheduled_push_notifications(batch_size integer default 10)
returns setof public.scheduled_push_notifications language plpgsql security definer set search_path = ''
as $$
begin
  return query
  with due as (
    select id from public.scheduled_push_notifications
    where status = 'pending' and scheduled_at <= now()
    order by scheduled_at, created_at for update skip locked
    limit greatest(1, least(coalesce(batch_size, 10), 25))
  )
  update public.scheduled_push_notifications s
  set status = 'processing', claimed_at = now(), attempts = attempts + 1
  from due where s.id = due.id returning s.*;
end;
$$;
revoke all on function public.claim_scheduled_push_notifications(integer) from public, anon, authenticated;
grant execute on function public.claim_scheduled_push_notifications(integer) to service_role;
create or replace function public.cancel_scheduled_push_notification(notification_id uuid, requesting_admin_id uuid)
returns boolean language plpgsql security definer set search_path = ''
as $$
declare changed integer;
begin
  update public.scheduled_push_notifications set status = 'cancelled'
  where id = notification_id and admin_user_id = requesting_admin_id and status = 'pending';
  get diagnostics changed = row_count;
  return changed = 1;
end;
$$;
revoke all on function public.cancel_scheduled_push_notification(uuid, uuid) from public, anon, authenticated;
grant execute on function public.cancel_scheduled_push_notification(uuid, uuid) to service_role;

-- Requires scheduled_push_worker_secret to be provisioned in Vault before applying this migration.
select cron.schedule(
  'scheduled-admin-push-dispatch',
  '30 seconds',
  $$
  select net.http_post(
    url := 'https://axklmzuepqcbxsbxvtdn.supabase.co/functions/v1/scheduled-push-admin',
    headers := jsonb_build_object(
      'Content-Type', 'application/json',
      'x-scheduler-secret', (
        select decrypted_secret
        from vault.decrypted_secrets
        where name = 'scheduled_push_worker_secret'
      )
    ),
    body := jsonb_build_object('trigger', 'cron'),
    timeout_milliseconds := 10000
  );
  $$
);
