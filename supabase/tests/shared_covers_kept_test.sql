-- pgTAP tests for the covers of shared books: links that come late, photos whose copy comes late, and copies nothing uses.
begin;
create extension if not exists pgtap with schema extensions;
select * from no_plan();

insert into auth.users (id, email, aud, role) values
  ('11111111-1111-1111-1111-111111111111', 'ana@test.local', 'authenticated', 'authenticated'),
  ('22222222-2222-2222-2222-222222222222', 'bruno@test.local', 'authenticated', 'authenticated');
insert into profiles (id, username, display_name, visibility) values
  ('11111111-1111-1111-1111-111111111111', 'ana', 'Ana', 'friends'),
  ('22222222-2222-2222-2222-222222222222', 'bruno', 'Bruno', 'friends');

create function pg_temp.act_as(uid uuid) returns void language sql as $$
  select set_config('request.jwt.claims', json_build_object('sub', uid::text, 'role', 'authenticated')::text, true);
$$;
create function pg_temp.book(n int) returns uuid language sql as $$
  select ('aaaaaaaa-0000-0000-0000-' || lpad(n::text, 12, '0'))::uuid;
$$;
create function pg_temp.copy_of(n int, reader text default '11111111-1111-1111-1111-111111111111') returns text language sql as $$
  select reader || '/' || pg_temp.book(n) || '.jpg';
$$;
-- A new cover in the reader's own library, as an app saves it.
create function pg_temp.save_cover(n int, cover text) returns jsonb language sql as $$
  select sync_push(jsonb_build_array(jsonb_build_object('table', 'books', 'id', pg_temp.book(n)::text,
    'fields', jsonb_build_object('title', 'Dune', 'cover_url', cover),
    'times', jsonb_build_object('title', 1, 'cover_url',
      (select coalesce(max((l.field_times ->> 'cover_url')::bigint), 0) + 1 from library_books l where l.id = pg_temp.book(n)::text)))));
$$;
create function pg_temp.publish(n int, cover text) returns void language sql as $$
  select publish_book(jsonb_build_object('id', pg_temp.book(n), 'title', 'Dune', 'status', 'read', 'cover_url', cover));
$$;
create function pg_temp.shared_cover(n int) returns text language sql security definer as $$
  select s.cover_url from public.shared_books s where s.id = pg_temp.book(n);
$$;

insert into shared_books (id, owner, title, status, cover_url, updated_at)
select pg_temp.book(n), '11111111-1111-1111-1111-111111111111', 'Dune', 'read', null, now() - interval '3 days'
from generate_series(1, 4) n;

set local role authenticated;
select pg_temp.act_as('11111111-1111-1111-1111-111111111111');

-- A link found after sharing.
select is(jsonb_array_length(pg_temp.save_cover(1, 'https://covers.openlibrary.org/b/id/1-M.jpg') -> 'applied'), 1, 'a_link_is_saved');
select is(pg_temp.shared_cover(1), 'https://covers.openlibrary.org/b/id/1-M.jpg', 'a_link_found_later_reaches_the_shared_book');
reset role;
select is((select s.updated_at from shared_books s where s.id = pg_temp.book(1)), now() - interval '3 days', 'a_late_link_is_no_reading_change');
select is((select count(*)::int from activities a where a.book = pg_temp.book(1)), 0, 'a_late_link_adds_no_feed_entry');
set local role authenticated;

select is(jsonb_array_length(pg_temp.save_cover(1, null) -> 'applied'), 1, 'the_cover_is_removed');
select is(pg_temp.shared_cover(1), null, 'a_removed_cover_leaves_the_shared_book');

select is(jsonb_array_length(pg_temp.save_cover(1, 'https://covers.openlibrary.org/b/id/1-M.jpg') -> 'applied'), 1, 'a_link_again');
select is(jsonb_array_length(pg_temp.save_cover(1, 'https://shop.example/dune.jpg') -> 'applied'), 1, 'a_link_from_another_website');
select is(pg_temp.shared_cover(1), null, 'a_link_the_community_refuses_leaves_no_cover');

-- A photo needs its public copy, which only an app can make.
select is(jsonb_array_length(pg_temp.save_cover(2, 'https://covers.openlibrary.org/b/id/2-M.jpg') -> 'applied'), 1, 'a_link_before_the_photo');
select is(jsonb_array_length(pg_temp.save_cover(2, 'photo') -> 'applied'), 1, 'a_photo_is_saved');
select is(pg_temp.shared_cover(2), 'https://covers.openlibrary.org/b/id/2-M.jpg', 'a_photo_leaves_the_shared_cover_until_its_copy_comes');
select lives_ok($$select pg_temp.publish(2, null)$$, 'publish_without_the_copy');
select is(pg_temp.shared_cover(2), 'https://covers.openlibrary.org/b/id/2-M.jpg', 'a_publish_without_its_photo_keeps_the_cover_there_was');
select lives_ok($$select pg_temp.publish(2, 'shared-covers/' || pg_temp.copy_of(2))$$, 'publish_with_the_copy');
select is(pg_temp.shared_cover(2), 'shared-covers/' || pg_temp.copy_of(2), 'the_copy_replaces_the_cover_there_was');
-- That copy is there and shows the photo as it is: a publish without it (from a device without the photo) keeps it.
reset role;
insert into storage.objects (bucket_id, name) values ('shared-covers', pg_temp.copy_of(2));
set local role authenticated;
select lives_ok($$select pg_temp.publish(2, null)$$, 'publish_from_a_device_without_the_photo');
select is(pg_temp.shared_cover(2), 'shared-covers/' || pg_temp.copy_of(2), 'a_copy_that_shows_the_photo_stays');
-- Replaced since, perhaps because it showed too much: the old picture isn't kept.
reset role;
update library_books set field_times = jsonb_set(field_times, '{cover_url}', to_jsonb((extract(epoch from now()) * 1000)::bigint + 60000)) where id = pg_temp.book(2)::text;
set local role authenticated;
select lives_ok($$select pg_temp.publish(2, null)$$, 'publish_after_a_new_photo_whose_copy_failed');
select is(pg_temp.shared_cover(2), null, 'the_picture_from_before_a_new_photo_goes');

-- Without a cover in the library a publish without one takes the shared cover away.
reset role;
update shared_books set cover_url = 'https://covers.openlibrary.org/b/id/3-M.jpg' where id = pg_temp.book(3);
set local role authenticated;
select is(jsonb_array_length(pg_temp.save_cover(3, null) -> 'applied'), 1, 'a_book_without_cover');
select lives_ok($$select pg_temp.publish(3, null)$$, 'publish_without_cover');
select is(pg_temp.shared_cover(3), null, 'a_publish_of_a_book_without_cover_takes_it_away');

-- A device that doesn't know the book's link yet doesn't take it away.
select is(jsonb_array_length(pg_temp.save_cover(3, 'https://covers.openlibrary.org/b/id/3-M.jpg') -> 'applied'), 1, 'a_link_found_elsewhere');
select lives_ok($$select pg_temp.publish(3, null)$$, 'publish_by_a_device_that_does_not_know_it');
select is(pg_temp.shared_cover(3), 'https://covers.openlibrary.org/b/id/3-M.jpg', 'the_librarys_link_stays');

-- A library id that is no uuid, and the same id in someone else's library, change nothing.
reset role;
update shared_books set cover_url = 'https://covers.openlibrary.org/b/id/4-M.jpg' where id = pg_temp.book(4);
set local role authenticated;
select is(jsonb_array_length(sync_push('[{"table":"books","id":"old-book-7","fields":{"cover_url":"https://covers.openlibrary.org/b/id/7-M.jpg"},"times":{"cover_url":5}}]') -> 'applied'), 1,
  'an_id_that_is_no_uuid_is_saved');
select pg_temp.act_as('22222222-2222-2222-2222-222222222222');
select is(jsonb_array_length(pg_temp.save_cover(4, 'https://covers.openlibrary.org/b/id/9-M.jpg') -> 'applied'), 1, 'someone_else_saves_the_same_id');
select is(pg_temp.shared_cover(4), 'https://covers.openlibrary.org/b/id/4-M.jpg', 'someone_elses_library_changes_nothing');

-- The one-time repair, as the migration runs it.
reset role;
insert into library_books (owner, id, title, cover_url) values
  ('11111111-1111-1111-1111-111111111111', pg_temp.book(5)::text, 'Dune', 'https://covers.openlibrary.org/b/id/5-M.jpg'),
  ('11111111-1111-1111-1111-111111111111', pg_temp.book(6)::text, 'Dune', 'https://shop.example/dune.jpg');
insert into shared_books (id, owner, title, status, updated_at)
select pg_temp.book(n), '11111111-1111-1111-1111-111111111111', 'Dune', 'read', now() - interval '3 days' from generate_series(5, 6) n;
update shared_books s set cover_url = allowed_cover_url(l.cover_url)
from library_books l
where s.cover_url is null and l.owner = s.owner and l.id = s.id::text and not l.deleted
  and allowed_cover_url(l.cover_url) is not null;
select is(pg_temp.shared_cover(5), 'https://covers.openlibrary.org/b/id/5-M.jpg', 'links_missing_until_now_are_repaired');
select is(pg_temp.shared_cover(6), null, 'other_links_are_not');

-- The shared books that lack their photo. 10: no cover. 11: the link from before the photo. 12: has its copy.
-- 13: "Don't share", with a public row left. 14: deleted from the library. 15: no photo. 16: bruno's. 17: its copy is
-- gone. 18: its copy is from before the photo it has now, as is that of 2 above.
insert into library_books (owner, id, title, cover_url, deleted)
select case when n = 16 then '22222222-2222-2222-2222-222222222222'::uuid else '11111111-1111-1111-1111-111111111111' end,
  pg_temp.book(n)::text, 'Dune', case when n = 15 then null else 'photo' end, n = 14
from generate_series(10, 18) n;
insert into library_prefs (owner, id, value) values
  ('11111111-1111-1111-1111-111111111111', 'share_excluded.' || pg_temp.book(13), '1');
insert into shared_books (id, owner, title, status, cover_url)
select pg_temp.book(n), case when n = 16 then '22222222-2222-2222-2222-222222222222'::uuid else '11111111-1111-1111-1111-111111111111' end,
  'Dune', 'read', case n when 11 then 'https://covers.openlibrary.org/b/id/11-M.jpg' when 12 then 'shared-covers/' || pg_temp.copy_of(12)
    when 17 then 'shared-covers/' || pg_temp.copy_of(17) when 18 then 'shared-covers/' || pg_temp.copy_of(18) end
from generate_series(10, 18) n;
insert into storage.objects (bucket_id, name) values ('shared-covers', pg_temp.copy_of(12)), ('shared-covers', pg_temp.copy_of(18));
update library_books set field_times = jsonb_build_object('cover_url', (extract(epoch from now()) * 1000)::bigint + case id when pg_temp.book(18)::text then 60000 else -60000 end)
where id in (pg_temp.book(12)::text, pg_temp.book(18)::text);
set local role authenticated;
select pg_temp.act_as('11111111-1111-1111-1111-111111111111');
select is((select array_agg(m order by m) from my_shared_books_missing_photo() m), array[pg_temp.book(2), pg_temp.book(10), pg_temp.book(11), pg_temp.book(17), pg_temp.book(18)],
  'books_missing_their_photo_are_listed');

reset role;
insert into library_books (owner, id, title, cover_url)
select '11111111-1111-1111-1111-111111111111', pg_temp.book(n)::text, 'Dune', 'photo' from generate_series(100, 130) n;
insert into shared_books (id, owner, title, status)
select pg_temp.book(n), '11111111-1111-1111-1111-111111111111', 'Dune', 'read' from generate_series(100, 130) n;
set local role authenticated;
select is((select count(*)::int from my_shared_books_missing_photo()), 20, 'at_most_20_at_a_time');

-- Photos replaced since a club or a year card got their copy, of books that aren't shared. 40: a club. 41: a year card.
-- 42: "Don't share", shown to a club. 43: a club, and not replaced. 44: used by nothing. 45: shared (the other list has it).
-- 46: a club ana has left. 47: bruno's.
reset role;
insert into library_books (owner, id, title, cover_url, field_times)
select case when n = 47 then '22222222-2222-2222-2222-222222222222'::uuid else '11111111-1111-1111-1111-111111111111' end,
  pg_temp.book(n)::text, 'Dune', 'photo', jsonb_build_object('cover_url', (extract(epoch from now()) * 1000)::bigint + case n when 43 then -60000 else 60000 end)
from generate_series(40, 47) n;
insert into storage.objects (bucket_id, name)
select 'shared-covers', pg_temp.copy_of(n, case when n = 47 then '22222222-2222-2222-2222-222222222222' else '11111111-1111-1111-1111-111111111111' end)
from generate_series(40, 47) n;
insert into library_prefs (owner, id, value) values
  ('11111111-1111-1111-1111-111111111111', 'share_excluded.' || pg_temp.book(42), '1');
insert into shared_books (id, owner, title, status, cover_url)
values (pg_temp.book(45), '11111111-1111-1111-1111-111111111111', 'Dune', 'read', 'shared-covers/' || pg_temp.copy_of(45));
insert into clubs (name) values ('Photos'), ('Photos left');
insert into club_members (club, person, state, joined_at)
select c.id, p, 'joined', now() from clubs c, unnest(array['11111111-1111-1111-1111-111111111111', '22222222-2222-2222-2222-222222222222']::uuid[]) p
where c.name = 'Photos';
insert into club_books (club, state, book_key, title, cover_url)
select c.id, 'earlier', 'dune' || n, 'Dune', 'shared-covers/' || pg_temp.copy_of(n, case when n = 47 then '22222222-2222-2222-2222-222222222222' else '11111111-1111-1111-1111-111111111111' end)
from clubs c, unnest(array[40, 42, 43, 45, 46, 47]) n where c.name = case when n = 46 then 'Photos left' else 'Photos' end;
insert into activities (actor, kind, year, summary) values ('11111111-1111-1111-1111-111111111111', 'year_review', 2025,
  jsonb_build_object('v', 1, 'mosaic', jsonb_build_array(jsonb_build_object('title', 'Dune', 'cover', 'shared-covers/' || pg_temp.copy_of(41)))));
set local role authenticated;
select is((select array_agg(m order by m) from my_outdated_photo_copies() m), array[pg_temp.book(40), pg_temp.book(41), pg_temp.book(42)],
  'replaced_photos_of_books_not_shared_are_listed');
reset role;
delete from storage.objects where bucket_id = 'shared-covers';
delete from club_books;
delete from activities;

-- The public copies nothing uses. 20: a shared book. 21: a club. 22: a year card. 23: nothing. 24: nothing yet, made today.
-- 25: nothing, made just now. 26: bruno's. 28: a club ana has left. 29: made today, and the cover is a link by now.
-- Those from 20 to 28 are photos in ana's library.
reset role;
insert into storage.objects (bucket_id, name, created_at, updated_at)
select 'shared-covers', pg_temp.copy_of(n, case when n = 26 then '22222222-2222-2222-2222-222222222222' else '11111111-1111-1111-1111-111111111111' end), t, t
from (select n, now() - case n when 24 then interval '2 hours' when 29 then interval '2 hours' when 25 then interval '5 seconds' else interval '2 days' end as t
      from generate_series(20, 29) n where n <> 27) o;
insert into library_books (owner, id, title, cover_url)
select '11111111-1111-1111-1111-111111111111', pg_temp.book(n)::text, 'Dune', case n when 29 then 'https://covers.openlibrary.org/b/id/29-M.jpg' else 'photo' end
from generate_series(20, 29) n;
insert into storage.objects (bucket_id, name, created_at, updated_at)
values ('covers', pg_temp.copy_of(27), now() - interval '2 days', now() - interval '2 days');
insert into shared_books (id, owner, title, status, cover_url)
values (pg_temp.book(20), '11111111-1111-1111-1111-111111111111', 'Dune', 'read', 'shared-covers/' || pg_temp.copy_of(20));
insert into clubs (name) values ('Readers'), ('Left');
insert into club_members (club, person, state, joined_at)
select c.id, '11111111-1111-1111-1111-111111111111', 'joined', now() from clubs c where c.name = 'Readers';
insert into club_books (club, state, book_key, title, cover_url)
select c.id, 'earlier', 'dune', 'Dune', 'shared-covers/' || pg_temp.copy_of(28) from clubs c where c.name = 'Left';
insert into club_books (club, state, book_key, title, cover_url)
select c.id, 'earlier', 'dune', 'Dune', 'shared-covers/' || pg_temp.copy_of(21) from clubs c where c.name = 'Readers';
insert into activities (actor, kind, year, summary) values ('11111111-1111-1111-1111-111111111111', 'year_review', 2026,
  jsonb_build_object('v', 1, 'mosaic', jsonb_build_array(jsonb_build_object('title', 'Dune', 'cover', 'shared-covers/' || pg_temp.copy_of(22)))));
set local role authenticated;
select is((select array_agg(c order by c) from my_unused_shared_covers() c), array[pg_temp.copy_of(23), pg_temp.copy_of(28), pg_temp.copy_of(29)], 'unused_copies_are_listed');

select lives_ok($$select set_share_activity(false)$$, 'sharing_off');
select is((select array_agg(c order by c) from my_unused_shared_covers() c),
  array[pg_temp.copy_of(20), pg_temp.copy_of(22), pg_temp.copy_of(23), pg_temp.copy_of(24), pg_temp.copy_of(28), pg_temp.copy_of(29)],
  'with_sharing_off_only_the_copies_of_my_clubs_stay');

select pg_temp.act_as('22222222-2222-2222-2222-222222222222');
select is((select array_agg(c order by c) from my_unused_shared_covers() c),
  array[pg_temp.copy_of(26, '22222222-2222-2222-2222-222222222222')], 'someone_elses_copies_are_never_listed');

reset role;
select ok(not has_function_privilege('anon', 'my_shared_books_missing_photo()', 'execute'), 'anon_cannot_list_missing_photos');
select ok(not has_function_privilege('anon', 'my_unused_shared_covers()', 'execute'), 'anon_cannot_list_unused_copies');
select ok(not has_function_privilege('anon', 'my_outdated_photo_copies()', 'execute'), 'anon_cannot_list_outdated_copies');
select ok(not has_function_privilege('authenticated', '_copy_is_current(text, jsonb)', 'execute'), 'nobody_asks_about_someone_elses_copy');

select * from finish();
rollback;
