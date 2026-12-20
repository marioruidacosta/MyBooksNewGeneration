-- pgTAP tests for Brainshelf inside Libravio (2026122001_brainshelf.sql). Run with `supabase test db` (CI only).
begin;
create extension if not exists pgtap with schema extensions;
select plan(9);

-- ana is the caller (public). bruno public, carla friends-only and ana's friend, dora friends-only stranger,
-- eve public but blocked by ana, frank has no community profile. Each solved today's Glyph.
insert into auth.users (id, email, aud, role) values
  ('a1111111-1111-1111-1111-111111111111', 'ana@test.local', 'authenticated', 'authenticated'),
  ('b2222222-2222-2222-2222-222222222222', 'bruno@test.local', 'authenticated', 'authenticated'),
  ('c3333333-3333-3333-3333-333333333333', 'carla@test.local', 'authenticated', 'authenticated'),
  ('d4444444-4444-4444-4444-444444444444', 'dora@test.local', 'authenticated', 'authenticated'),
  ('e5555555-5555-5555-5555-555555555555', 'eve@test.local', 'authenticated', 'authenticated'),
  ('f6666666-6666-6666-6666-666666666666', 'frank@test.local', 'authenticated', 'authenticated');
insert into profiles (id, username, display_name, visibility) values
  ('a1111111-1111-1111-1111-111111111111', 'ana', 'Ana', 'public'),
  ('b2222222-2222-2222-2222-222222222222', 'bruno', 'Bruno', 'public'),
  ('c3333333-3333-3333-3333-333333333333', 'carla', 'Carla', 'friends'),
  ('d4444444-4444-4444-4444-444444444444', 'dora', 'Dora', 'friends'),
  ('e5555555-5555-5555-5555-555555555555', 'eve', 'Eve', 'public');
insert into friendships (requester, addressee, status) values
  ('a1111111-1111-1111-1111-111111111111', 'c3333333-3333-3333-3333-333333333333', 'accepted');
insert into blocks (blocker, blocked) values
  ('a1111111-1111-1111-1111-111111111111', 'e5555555-5555-5555-5555-555555555555');
insert into brainshelf.puzzles (date, kind, difficulty, public, secret) values
  ((now() at time zone 'utc')::date, 'glyph', 1, '{}', '{}');
insert into brainshelf.attempts (user_id, date, kind, practice, status, score)
select u.id, (now() at time zone 'utc')::date, 'glyph', false, 'solved', s
from (values
  ('a1111111-1111-1111-1111-111111111111'::uuid, 50), ('b2222222-2222-2222-2222-222222222222'::uuid, 60),
  ('c3333333-3333-3333-3333-333333333333'::uuid, 70), ('d4444444-4444-4444-4444-444444444444'::uuid, 80),
  ('e5555555-5555-5555-5555-555555555555'::uuid, 90), ('f6666666-6666-6666-6666-666666666666'::uuid, 40)
) as u(id, s);

create function pg_temp.act_as(uid uuid) returns void language sql as $$
  select set_config('request.jwt.claims', json_build_object('sub', uid::text, 'role', 'authenticated')::text, true);
$$;

set local role authenticated;
select pg_temp.act_as('a1111111-1111-1111-1111-111111111111');

select is(array(select username from brainshelf_board_today() order by rank), array['carla', 'bruno', 'ana'],
  'board_shows_own_public_and_friends');
select is((select count(*)::int from brainshelf_board_all_time()
  where username in ('dora', 'eve') or user_id = 'f6666666-6666-6666-6666-666666666666'), 0,
  'board_hides_stranger_blocked_and_profileless');
select is((select today_rank from brainshelf_my_stats()), 3, 'ranks_count_only_visible_rows');

select pg_temp.act_as('f6666666-6666-6666-6666-666666666666');
select is((select today_score from brainshelf_my_stats()), 40, 'my_stats_works_without_profile');

select throws_ok('select * from brainshelf.attempts', '42501', null, 'clients_cannot_read_tables');

reset role;
set local role anon;
select throws_ok('select * from brainshelf_board_today()', '42501', null, 'anon_cannot_call_board');

reset role;
delete from auth.users where id = 'b2222222-2222-2222-2222-222222222222';
select is((select count(*)::int from brainshelf.attempts where user_id = 'b2222222-2222-2222-2222-222222222222'), 0,
  'deleting_user_deletes_attempts');

select lives_ok($$insert into brainshelf.puzzles (date, kind, difficulty, public, secret)
  values ('2026-12-21', 'books_quiz', 1, '{}', '{}')$$, 'books_quiz_is_a_kind');
select throws_ok($$insert into brainshelf.puzzles (date, kind, difficulty, public, secret)
  values ('2026-12-21', 'chess', 1, '{}', '{}')$$, '23514', null, 'unknown_kind_is_refused');

select * from finish();
rollback;
