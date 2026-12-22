-- pgTAP tests for Brainshelf day posts (2026122103_brainshelf_day_posts.sql). Run with `supabase test db` (CI only).
begin;
create extension if not exists pgtap with schema extensions;
select * from no_plan();

-- ana posts; bruno is her friend; carla doesn't share her activity. Days relative to today (UTC): today has all six
-- games, yesterday five (no Books Quiz), two days ago ana left one game unfinished, three days ago she only practised.
insert into auth.users (id, email, aud, role) values
  ('a1111111-1111-1111-1111-111111111111', 'ana@test.local', 'authenticated', 'authenticated'),
  ('b2222222-2222-2222-2222-222222222222', 'bruno@test.local', 'authenticated', 'authenticated'),
  ('c3333333-3333-3333-3333-333333333333', 'carla@test.local', 'authenticated', 'authenticated');
insert into profiles (id, username, display_name, visibility) values
  ('a1111111-1111-1111-1111-111111111111', 'ana', 'Ana', 'friends'),
  ('b2222222-2222-2222-2222-222222222222', 'bruno', 'Bruno', 'friends'),
  ('c3333333-3333-3333-3333-333333333333', 'carla', 'Carla', 'friends');
update profiles set share_activity = false where id = 'c3333333-3333-3333-3333-333333333333';
insert into friendships (requester, addressee, status) values
  ('a1111111-1111-1111-1111-111111111111', 'b2222222-2222-2222-2222-222222222222', 'accepted');

create temp table d as select (now() at time zone 'utc')::date as today;
grant select on d to authenticated;

insert into brainshelf.puzzles (date, kind, difficulty, public, secret)
select (select today from d) - k.back, k.kind, 1, '{}', '{}'
from (values (0, 'secret_rule'), (0, 'glyph'), (0, 'bridge'), (0, 'first_line'), (0, 'shelf_order'), (0, 'books_quiz'),
             (1, 'secret_rule'), (1, 'glyph'), (1, 'bridge'), (1, 'first_line'), (1, 'shelf_order'),
             (2, 'glyph'), (2, 'bridge'), (3, 'glyph')) as k(back, kind);

-- Inserted out of display order on purpose.
insert into brainshelf.attempts (user_id, date, kind, practice, status, score)
select 'a1111111-1111-1111-1111-111111111111', (select today from d) - a.back, a.kind, a.practice, a.status, a.score
from (values
  (0, 'books_quiz', false, 'solved', 60), (0, 'glyph', false, 'failed', 20), (0, 'secret_rule', false, 'solved', 10),
  (0, 'shelf_order', false, 'solved', 50), (0, 'bridge', false, 'gave_up', 30), (0, 'first_line', false, 'solved', 40),
  (1, 'secret_rule', false, 'solved', 5), (1, 'glyph', false, 'solved', 5), (1, 'bridge', false, 'solved', 5),
  (1, 'first_line', false, 'solved', 5), (1, 'shelf_order', false, 'solved', 5),
  (2, 'glyph', false, 'solved', 5), (2, 'bridge', false, 'playing', 0),
  (3, 'glyph', true, 'solved', 5)
) as a(back, kind, practice, status, score);
insert into brainshelf.attempts (user_id, date, kind, practice, status, score)
select 'c3333333-3333-3333-3333-333333333333', today, 'glyph', false, 'solved', 5 from d;

create function pg_temp.act_as(uid uuid) returns void language sql as $$
  select set_config('request.jwt.claims', json_build_object('sub', uid::text, 'role', 'authenticated')::text, true);
$$;

set local role authenticated;
select pg_temp.act_as('a1111111-1111-1111-1111-111111111111');
create temp table posted as select publish_brainshelf_day((select today from d)) as id;

reset role;
select is(
  (select summary from activities where id = (select id from posted)),
  jsonb_build_object('date', to_char((select today from d), 'YYYY-MM-DD'),
    'number', (select today from d) - date '2026-12-12' + 1,
    'marks', jsonb_build_array('solved', 'failed', 'gave_up', 'solved', 'solved', 'solved'),
    'score', 210, 'streak', 2),
  'publish_works_for_a_finished_day');

set local role authenticated;
select pg_temp.act_as('a1111111-1111-1111-1111-111111111111');
select is(publish_brainshelf_day((select today from d)), (select id from posted), 'posting_twice_returns_the_same_entry');
create temp table posted_yesterday as select publish_brainshelf_day((select today - 1 from d)) as id;
select throws_ok($$select publish_brainshelf_day((select today - 2 from d))$$, 'P0001', 'not_finished', 'refuses_an_unfinished_day');
select throws_ok($$select publish_brainshelf_day((select today - 3 from d))$$, 'P0001', 'not_finished', 'refuses_a_practice_day');
select throws_ok($$select publish_brainshelf_day((select today - 9 from d))$$, 'P0001', 'not_finished', 'refuses_a_day_without_puzzles');

select pg_temp.act_as('c3333333-3333-3333-3333-333333333333');
select throws_ok($$select publish_brainshelf_day((select today from d))$$, 'P0403', 'sharing_off', 'refuses_sharing_off');

select set_config('request.jwt.claims', '', true);
select throws_ok($$select publish_brainshelf_day((select today from d))$$, '42501', null, 'refuses_signed_out');

reset role;
select is(jsonb_array_length((select summary from activities where id = (select id from posted_yesterday)) -> 'marks'),
  5, 'five_puzzle_day');
select is((select count(*)::int from activities
  where actor = 'a1111111-1111-1111-1111-111111111111' and kind = 'brainshelf_day'
    and summary->>'date' = to_char((select today from d), 'YYYY-MM-DD')), 1, 'posting_twice_keeps_one_row');

set local role authenticated;
select pg_temp.act_as('b2222222-2222-2222-2222-222222222222');
select is_empty($$select 1 from feed_v2('friends') where kind = 'brainshelf_day'$$, 'feed_v2_hides_it');
select is_empty($$select 1 from person_activity_v2('a1111111-1111-1111-1111-111111111111') where kind = 'brainshelf_day'$$,
  'person_activity_v2_hides_it');
select is_empty($$select 1 from activity_entry_v2((select id from posted))$$, 'activity_entry_v2_hides_it');
select is((select count(*)::int from feed_v3('friends') where kind = 'brainshelf_day'), 2, 'feed_v3_shows_it');
select is((select count(*)::int from person_activity_v3('a1111111-1111-1111-1111-111111111111') where kind = 'brainshelf_day'),
  2, 'person_activity_v3_shows_it');
select is((select review_summary->>'score' from activity_entry_v3((select id from posted))), '210', 'activity_entry_v3_shows_it');

select * from finish();
rollback;
