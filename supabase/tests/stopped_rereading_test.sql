-- pgTAP tests for "Stop" while reading a book again: it goes back to Read with its old finish date, which isn't a new finish.
begin;
create extension if not exists pgtap with schema extensions;
select * from no_plan();

insert into auth.users (id, email, aud, role) values
  ('11111111-1111-1111-1111-111111111111', 'ana@test.local', 'authenticated', 'authenticated');
insert into profiles (id, username, display_name, visibility) values
  ('11111111-1111-1111-1111-111111111111', 'ana', 'Ana', 'friends');

create function pg_temp.act_as(uid uuid) returns void language sql as $$
  select set_config('request.jwt.claims', json_build_object('sub', uid::text, 'role', 'authenticated')::text, true);
$$;
create function pg_temp.kinds(book uuid) returns text[] language sql as $$
  select coalesce(array_agg(kind::text order by id), '{}') from person_activity(auth.uid(), null, null, 50) where book_id = book;
$$;
-- [finished]: how long ago the book was finished; null sends no date, as the apps before this did.
create function pg_temp.publish(n int, status text, finished interval default null, rating int default null) returns void language sql as $$
  select publish_book(jsonb_build_object('id', ('aaaaaaaa-0000-0000-0000-00000000000' || n), 'title', 'Dune', 'status', status, 'rating', rating)
    || case when finished is null then '{}'::jsonb
       else jsonb_build_object('finished_on', floor(extract(epoch from now() - finished) * 1000)::bigint) end);
$$;

set local role authenticated;
select pg_temp.act_as('11111111-1111-1111-1111-111111111111');

select lives_ok($$select pg_temp.publish(1, 'reading')$$, 'start_again');
select lives_ok($$select pg_temp.publish(1, 'read', '30 days')$$, 'stop');
select is(pg_temp.kinds('aaaaaaaa-0000-0000-0000-000000000001'), array['started'], 'stop_posts_no_finish');
reset role;
select is((select status::text from shared_books where id = 'aaaaaaaa-0000-0000-0000-000000000001'), 'read', 'the_shared_copy_is_read_again');
set local role authenticated;
select lives_ok($$select pg_temp.publish(1, 'read', '30 days', 4)$$, 'score_it_afterwards');
select is(pg_temp.kinds('aaaaaaaa-0000-0000-0000-000000000001'), array['started', 'rated'], 'a_later_change_posts_no_finish_either');

-- Finished on the day it was started: the date is that day's midnight, before the start.
select lives_ok($$select pg_temp.publish(2, 'reading')$$, 'start');
select lives_ok($$select pg_temp.publish(2, 'read', '23 hours')$$, 'finish_the_same_day');
select is(pg_temp.kinds('aaaaaaaa-0000-0000-0000-000000000002'), array['started', 'finished'], 'finished_the_same_day_is_posted');

-- An app that sends no date posts as before.
select lives_ok($$select pg_temp.publish(3, 'reading')$$, 'start_older_app');
select lives_ok($$select pg_temp.publish(3, 'read')$$, 'finish_older_app');
select is(pg_temp.kinds('aaaaaaaa-0000-0000-0000-000000000003'), array['started', 'finished'], 'without_a_date_it_is_posted');

-- Never seen being read: an old finish date is posted as before.
select lives_ok($$select pg_temp.publish(4, 'read', '30 days')$$, 'finish_without_a_start');
select is(pg_temp.kinds('aaaaaaaa-0000-0000-0000-000000000004'), array['finished'], 'without_a_start_it_is_posted');

select throws_ok(
  $$select publish_book('{"id":"aaaaaaaa-0000-0000-0000-000000000005","title":"Dune","status":"read","finished_on":"soon"}'::jsonb)$$,
  '22023', 'invalid book', 'a_bad_date_is_refused');

select * from finish();
rollback;
