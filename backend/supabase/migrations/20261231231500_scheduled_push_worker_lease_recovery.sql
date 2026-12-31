create or replace function public.claim_scheduled_push_notifications(batch_size integer default 10)
returns setof public.scheduled_push_notifications
language plpgsql
security definer
set search_path = ''
as $$
begin
  update public.scheduled_push_notifications
  set status = 'failed',
      last_error = 'Dispatch worker lease expired before completion; review before resending.'
  where status = 'processing'
    and claimed_at < now() - interval '10 minutes';

  return query
  with due as (
    select id
    from public.scheduled_push_notifications
    where status = 'pending'
      and scheduled_at <= now()
    order by scheduled_at, created_at
    for update skip locked
    limit greatest(1, least(coalesce(batch_size, 10), 25))
  )
  update public.scheduled_push_notifications s
  set status = 'processing',
      claimed_at = now(),
      attempts = attempts + 1
  from due
  where s.id = due.id
  returning s.*;
end;
$$;
revoke all on function public.claim_scheduled_push_notifications(integer) from public, anon, authenticated;
grant execute on function public.claim_scheduled_push_notifications(integer) to service_role;