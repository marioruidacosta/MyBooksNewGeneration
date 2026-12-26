-- pgTAP tests for "Did not finish": the reader stays in "Friends who have this book"; earlier posts stay, no new ones.
begin;
create extension if not exists pgtap with schema extensions;
select * from no_plan();

insert into auth.users (id, email, aud, role) values
  ('11111111-1111-1111-1111-111111111111', 'ana@test.local', 'authenticated', 'authenticated'),
  ('22222222-2222-2222-2222-222222222222', 'bruno@test.local', 'authenticated', 'authenticated'),
  ('33333333-3333-3333-3333-333333333333', 'carla@test.local', 'authenticated', 'authenticated'),
  ('44444444-4444-4444-4444-444444444444', 'dora@test.local', 'authenticated', 'authenticated');
insert into profiles (id, username, display_name, visibility) values
  ('11111111-1111-1111-1111-111111111111', 'ana', 'Ana', 'friends'),
  ('22222222-2222-2222-2222-222222222222', 'bruno', 'Bruno', 'friends'),
  ('33333333-3333-3333-3333-333333333333', 'carla', 'Carla', 'friends'),
  ('44444444-4444-4444-4444-444444444444', 'dora', 'Dora', 'friends');
insert into friendships (requester, addressee, status) values
  ('11111111-1111-1111-1111-111111111111', '22222222-2222-2222-2222-222222222222', 'accepted'),
  ('22222222-2222-2222-2222-222222222222', '33333333-3333-3333-3333-333333333333', 'accepted'),
  ('22222222-2222-2222-2222-222222222222', '44444444-4444-4444-4444-444444444444', 'accepted');
insert into shared_books (id, owner, isbn, title, status) values
  ('cccccccc-0000-0000-0000-000000000001', '33333333-3333-3333-3333-333333333333', '9780441013593', 'Dune', 'to_buy'),
  ('dddddddd-0000-0000-0000-000000000001', '44444444-4444-4444-4444-444444444444', '9780441013593', 'Dune', 'to_read');

create function pg_temp.act_as(uid uuid) returns void language sql as $$
  select set_config('request.jwt.claims', json_build_object('sub', uid::text, 'role', 'authenticated')::text, true);
$$;
create function pg_temp.kinds(book uuid) returns text[] language sql as $$
  select coalesce(array_agg(kind::text order by id), '{}') from person_activity(auth.uid(), null, null, 50) where book_id = book;
$$;
create function pg_temp.publish(status text, rating int, review text) returns void language sql as $$
  select publish_book(jsonb_build_object('id', 'aaaaaaaa-0000-0000-0000-000000000001', 'isbn', '9780441013593',
    'title', 'Dune', 'status', status, 'rating', rating, 'progress', 40, 'review', review));
$$;

set local role authenticated;
select pg_temp.act_as('11111111-1111-1111-1111-111111111111');
select lives_ok($$select pg_temp.publish('reading', 4, 'Slow start.')$$, 'publish_reading');
select is(pg_temp.kinds('aaaaaaaa-0000-0000-0000-000000000001'), array['started', 'rated', 'reviewed'], 'posts_before');

select lives_ok($$select pg_temp.publish('did_not_finish', 4, 'Slow start.')$$, 'publish_did_not_finish');
select lives_ok($$select pg_temp.publish('did_not_finish', 2, 'Gave up.')$$, 'publish_new_score_and_review');
select is(pg_temp.kinds('aaaaaaaa-0000-0000-0000-000000000001'), array['started', 'rated', 'reviewed'],
  'earlier_posts_stay_and_none_is_added');

select pg_temp.act_as('22222222-2222-2222-2222-222222222222');
select results_eq(
  $$select username, status::text, rating, review from friends_with_book('9780441013593')$$,
  $$values ('dora'::text, 'to_read'::text, null::int, ''::text), ('ana', 'did_not_finish', 2, 'Gave up.'), ('carla', 'to_buy', null, '')$$,
  'stays_in_friends_with_book_before_to_buy');
select is_empty($$select 1 from friends_reading() where username = 'ana'$$, 'leaves_friends_reading');

-- Taking the review away takes its post away; writing it again while not finished posts nothing.
select pg_temp.act_as('11111111-1111-1111-1111-111111111111');
select lives_ok($$select pg_temp.publish('did_not_finish', 2, '')$$, 'review_removed');
select lives_ok($$select pg_temp.publish('did_not_finish', 2, 'Again.')$$, 'review_written_again');
select is(pg_temp.kinds('aaaaaaaa-0000-0000-0000-000000000001'), array['started', 'rated'], 'review_post_gone_not_repeated');

-- Another status: sharing goes on as usual.
select lives_ok($$select pg_temp.publish('reading', 5, 'Again.')$$, 'publish_reading_again');
select is(pg_temp.kinds('aaaaaaaa-0000-0000-0000-000000000001'), array['started', 'rated', 'started', 'rated'], 'posts_again');

-- A book first shared as not finished: listed, with no post.
select lives_ok($$select publish_book('{"id":"aaaaaaaa-0000-0000-0000-000000000002","isbn":"9789722039994","title":"Os Maias",
  "status":"did_not_finish","rating":1,"review":"No."}'::jsonb)$$, 'publish_new_as_not_finished');
select is(pg_temp.kinds('aaaaaaaa-0000-0000-0000-000000000002'), '{}'::text[], 'new_as_not_finished_posts_nothing');

select * from finish();
rollback;
