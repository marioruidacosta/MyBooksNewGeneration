-- A session now ends after 90 days without activity instead of 7: a break from reading no longer signs anyone out.
-- The nightly job (end-idle-sessions) stays as it is: it calls the function without a limit, so it takes the new one.

-- Run by the job only, as its owner: nobody can call it through the API.
create or replace function public.end_idle_sessions(idle interval default interval '90 days')
returns integer
language plpgsql
set search_path = ''
as $$
declare
  ended integer;
begin
  -- A wrong argument must not sign everyone out.
  if idle < interval '1 day' then
    raise exception 'end_idle_sessions: % is too short', idle;
  end if;
  -- auth.sessions keeps refreshed_at in UTC, without a time zone. Its refresh tokens go with it (on delete cascade).
  delete from auth.sessions s
  where greatest(s.refreshed_at, s.updated_at at time zone 'utc', s.created_at at time zone 'utc')
    < (now() at time zone 'utc') - idle;
  get diagnostics ended = row_count;
  return ended;
end;
$$;

revoke all on function public.end_idle_sessions(interval) from public, anon, authenticated, service_role;
