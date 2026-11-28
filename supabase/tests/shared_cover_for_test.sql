-- pgTAP tests for the cover photo suggested to a book without a cover.
begin;
create extension if not exists pgtap with schema extensions;
select * from no_plan();

-- ana and bruno are friends (friends-only); carla is public; dora is friends-only; eve is public and blocked ana.
insert into auth.users (id, email, aud, role) values
  ('11111111-1111-1111-1111-111111111111', 'ana@test.local', 'authenticated', 'authenticated'),
  ('22222222-2222-2222-2222-222222222222', 'bruno@test.local', 'authenticated', 'authenticated'),
  ('33333333-3333-3333-3333-333333333333', 'carla@test.local', 'authenticated', 'authenticated'),
  ('44444444-4444-4444-4444-444444444444', 'dora@test.local', 'authenticated', 'authenticated'),
  ('55555555-5555-5555-5555-555555555555', 'eve@test.local', 'authenticated', 'authenticated');
insert into profiles (id, username, display_name, visibility) values
  ('11111111-1111-1111-1111-111111111111', 'ana', 'Ana', 'friends'),
  ('22222222-2222-2222-2222-222222222222', 'bruno', 'Bruno', 'friends'),
  ('33333333-3333-3333-3333-333333333333', 'carla', 'Carla', 'public'),
  ('44444444-4444-4444-4444-444444444444', 'dora', 'Dora', 'friends'),
  ('55555555-5555-5555-5555-555555555555', 'eve', 'Eve', 'public');
insert into friendships (requester, addressee, status) values
  ('11111111-1111-1111-1111-111111111111', '22222222-2222-2222-2222-222222222222', 'accepted');
insert into blocks (blocker, blocked) values
  ('55555555-5555-5555-5555-555555555555', '11111111-1111-1111-1111-111111111111');

-- The newest visible photo is bruno's; carla's is older; dora (not visible) and eve (blocked) are newer still;
-- a catalogue link is no photo.
insert into shared_books (id, owner, isbn, title, status, cover_url, updated_at) values
  ('aaaaaaaa-0000-0000-0000-000000000001', '11111111-1111-1111-1111-111111111111', '9789726084884', 'Book', 'read',
   'shared-covers/11111111-1111-1111-1111-111111111111/aaaaaaaa-0000-0000-0000-000000000001.jpg', now() + interval '1 hour'),
  ('bbbbbbbb-0000-0000-0000-000000000001', '22222222-2222-2222-2222-222222222222', '9789726084884', 'Book', 'read',
   'shared-covers/22222222-2222-2222-2222-222222222222/bbbbbbbb-0000-0000-0000-000000000001.jpg', now() - interval '1 day'),
  ('cccccccc-0000-0000-0000-000000000001', '33333333-3333-3333-3333-333333333333', '9789726084884', 'Book', 'read',
   'shared-covers/33333333-3333-3333-3333-333333333333/cccccccc-0000-0000-0000-000000000001.jpg', now() - interval '3 days'),
  ('dddddddd-0000-0000-0000-000000000001', '44444444-4444-4444-4444-444444444444', '9789726084884', 'Book', 'read',
   'shared-covers/44444444-4444-4444-4444-444444444444/dddddddd-0000-0000-0000-000000000001.jpg', now()),
  ('eeeeeeee-0000-0000-0000-000000000001', '55555555-5555-5555-5555-555555555555', '9789726084884', 'Book', 'read',
   'shared-covers/55555555-5555-5555-5555-555555555555/eeeeeeee-0000-0000-0000-000000000001.jpg', now()),
  ('cccccccc-0000-0000-0000-000000000002', '33333333-3333-3333-3333-333333333333', '9780441013593', 'Dune', 'read',
   'https://covers.openlibrary.org/b/id/1-M.jpg', now());

create function pg_temp.act_as(uid uuid) returns void language sql as $$
  select set_config('request.jwt.claims', json_build_object('sub', uid::text, 'role', 'authenticated')::text, true);
$$;

set local role authenticated;
select pg_temp.act_as('11111111-1111-1111-1111-111111111111');

select is(
  shared_cover_for('9789726084884'),
  'shared-covers/22222222-2222-2222-2222-222222222222/bbbbbbbb-0000-0000-0000-000000000001.jpg',
  'the_newest_photo_of_a_visible_reader_not_mine');
select is(shared_cover_for('9780441013593'), null, 'a_catalogue_link_is_no_photo');
select is(shared_cover_for('0000000000000'), null, 'unknown_isbn_has_none');

-- Signed out: nothing.
select set_config('request.jwt.claims', '', true);
select is(shared_cover_for('9789726084884'), null, 'signed_out_gets_none');

reset role;
select ok(not has_function_privilege('anon', 'shared_cover_for(text)', 'execute'), 'anon_cannot_call');

select * from finish();
rollback;
