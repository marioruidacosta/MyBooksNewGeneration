-- pgTAP tests for activity_entry_v2: one entry, for who may see its actor's activity.
begin;
create extension if not exists pgtap with schema extensions;
select * from no_plan();

-- bruno publishes; ana is his friend; eve is a stranger (bruno's profile is for friends only).
insert into auth.users (id, email, aud, role) values
  ('11111111-1111-1111-1111-111111111111', 'ana@test.local', 'authenticated', 'authenticated'),
  ('22222222-2222-2222-2222-222222222222', 'bruno@test.local', 'authenticated', 'authenticated'),
  ('55555555-5555-5555-5555-555555555555', 'eve@test.local', 'authenticated', 'authenticated');
insert into profiles (id, username, display_name, visibility) values
  ('11111111-1111-1111-1111-111111111111', 'ana', 'Ana', 'friends'),
  ('22222222-2222-2222-2222-222222222222', 'bruno', 'Bruno', 'friends'),
  ('55555555-5555-5555-5555-555555555555', 'eve', 'Eve', 'public');
insert into friendships (requester, addressee, status) values
  ('11111111-1111-1111-1111-111111111111', '22222222-2222-2222-2222-222222222222', 'accepted');

create function pg_temp.act_as(uid uuid) returns void language sql as $$
  select set_config('request.jwt.claims', json_build_object('sub', uid::text, 'role', 'authenticated')::text, true);
$$;

set local role authenticated;
select pg_temp.act_as('22222222-2222-2222-2222-222222222222');
create temp table published as select publish_year_review(2026, '{"v":1,"year":2026,"books":3}'::jsonb) as id;

select pg_temp.act_as('11111111-1111-1111-1111-111111111111');
select results_eq(
  $$select username, review_year from activity_entry_v2((select id from published))$$,
  $$values ('bruno'::text, 2026)$$,
  'a_friend_gets_the_entry');
select is_empty($$select 1 from activity_entry_v2(-1)$$, 'no_such_entry_no_row');

select pg_temp.act_as('55555555-5555-5555-5555-555555555555');
select is_empty($$select 1 from activity_entry_v2((select id from published))$$, 'a_stranger_gets_nothing');

select * from finish();
rollback;
