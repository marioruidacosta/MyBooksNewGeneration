-- pgTAP tests for a club that reads several books at once, and for putting a reading off.
begin;
create extension if not exists pgtap with schema extensions;
select * from no_plan();

-- Everything here is one transaction, so now() never moves: where order matters, times are set by hand.
insert into auth.users (id, email, aud, role) values
  ('11111111-1111-1111-1111-111111111111', 'ana@test.local', 'authenticated', 'authenticated'),
  ('22222222-2222-2222-2222-222222222222', 'bruno@test.local', 'authenticated', 'authenticated'),
  ('33333333-3333-3333-3333-333333333333', 'carla@test.local', 'authenticated', 'authenticated'),
  ('44444444-4444-4444-4444-444444444444', 'duarte@test.local', 'authenticated', 'authenticated');
insert into profiles (id, username, display_name, avatar_path) values
  ('11111111-1111-1111-1111-111111111111', 'ana', 'Ana', '11111111-1111-1111-1111-111111111111/a.jpg'),
  ('22222222-2222-2222-2222-222222222222', 'bruno', 'Bruno', null),
  ('33333333-3333-3333-3333-333333333333', 'carla', 'Carla', null),
  ('44444444-4444-4444-4444-444444444444', 'duarte', 'Duarte', null);
insert into friendships (requester, addressee, status)
  select '11111111-1111-1111-1111-111111111111', id, 'accepted' from profiles where username in ('bruno', 'carla', 'duarte');

create function pg_temp.id_of(who text) returns uuid language sql security definer as $$
  select id from public.profiles where username = who;
$$;
create function pg_temp.act_as(who text) returns void language sql as $$
  select set_config('request.jwt.claims', json_build_object('sub', pg_temp.id_of(who)::text, 'role', 'authenticated')::text, true);
$$;
-- Runs [q] past the closed tables: only to prepare or look at what the apps can't.
create function pg_temp.root(q text) returns text language plpgsql security definer as $$
declare r text;
begin
  if q ~* '^\s*select' then execute q into r; else execute q; end if;
  return r;
end;
$$;
create function pg_temp.keep(name text, value text) returns void language sql as $$ select set_config('test.' || name, value, true); $$;
create function pg_temp.kept(name text) returns bigint language sql as $$ select current_setting('test.' || name)::bigint; $$;
create function pg_temp.book(title text) returns jsonb language sql as $$
  select jsonb_build_object('title', title, 'authors', 'John Williams', 'pages', 288);
$$;
create function pg_temp.friends(variadic who text[]) returns uuid[] language sql as $$
  select array_agg(pg_temp.id_of(w)) from unnest(who) w;
$$;
-- The reading of [title] on the club's page, as the caller sees it.
create function pg_temp.reading(title text) returns jsonb language sql as $$
  select r from jsonb_array_elements(club_page(pg_temp.kept('c')) -> 'readings') r where r -> 'book' ->> 'title' = title;
$$;
-- "reading 47" for a member in the reading of [title]; null when they aren't in it.
create function pg_temp.progress(title text, who text) returns text language sql as $$
  select nullif(concat_ws(' ', p ->> 'kind', p ->> 'percent'), '') from (select pg_temp.reading(title) -> 'progress' -> pg_temp.id_of(who)::text as p) x;
$$;
-- The titles in one of the page's lists, in its order.
create function pg_temp.titles(list text) returns text language sql as $$
  select coalesce(string_agg(b -> 'book' ->> 'title', ', ' order by n), '')
  from jsonb_array_elements(club_page(pg_temp.kept('c')) -> list) with ordinality x (b, n);
$$;
create function pg_temp.copy(who text, copy text, status text, percent int default null) returns void language sql security definer as $$
  insert into public.library_books (owner, id, title, status, progress_percent) values (pg_temp.id_of(who), copy, copy, status, percent)
  on conflict (owner, id) do update set status = excluded.status, progress_percent = excluded.progress_percent, deleted = false;
$$;

set local role authenticated;

select pg_temp.act_as('ana');
select pg_temp.keep('c', start_club('Tuesdays', pg_temp.friends('bruno', 'carla'))::text);
select is(club_page(pg_temp.kept('c')) -> 'readings', '[]'::jsonb, 'no_book: an empty list');
select is(my_clubs() -> 'clubs' -> 0 -> 'books', '[]'::jsonb, 'my_clubs: no books');
select pg_temp.act_as('bruno');
select is(my_clubs() -> 'invitations' -> 0 -> 'by' ->> 'username', 'ana', 'my_clubs: who invited, for their picture');
select isnt(my_clubs() -> 'invitations' -> 0 -> 'by' ->> 'avatar_path', null, 'my_clubs: with the picture');
select answer_club_invitation(pg_temp.kept('c'), true);
select pg_temp.act_as('carla');
select answer_club_invitation(pg_temp.kept('c'), true);

-- Two books at once ----------------------------------------------------------------------------
select pg_temp.act_as('ana');
select pg_temp.keep('stoner', start_club_book(pg_temp.kept('c'), p_book => pg_temp.book('Stoner'), p_finish => '2027-01-31')::text);
select pg_temp.keep('emma', start_club_book(pg_temp.kept('c'), p_book => pg_temp.book('Emma'))::text);
select is(pg_temp.titles('readings'), 'Stoner, Emma', 'two_at_once: both, in the order they started');
select is(pg_temp.titles('earlier'), '', 'two_at_once: neither moves away');
select is(pg_temp.reading('Stoner') ->> 'finish_by', '2027-01-31', 'two_at_once: each has its date');
select is(pg_temp.reading('Emma') -> 'finish_by', 'null'::jsonb, 'two_at_once: or none');
select isnt(pg_temp.reading('Emma') ->> 'started_at', null, 'two_at_once: and the day it started');
select pg_temp.root(format($$update club_books set started_at = now() - interval '1 day' where id = %s$$, pg_temp.kept('emma')));
select is(pg_temp.titles('readings'), 'Emma, Stoner', 'two_at_once: the order is the day, not the id');
select is(club_page(pg_temp.kept('c')) -> 'current' -> 'book' ->> 'title', 'Stoner', 'older_apps: the newest is the current book');
select is(my_clubs() -> 'clubs' -> 0 ->> 'title', 'Stoner', 'older_apps: also in the list of clubs');
select pg_temp.root(format($$update club_books set started_at = now() - interval '2 days' where id = %s$$, pg_temp.kept('stoner')));
select is(jsonb_array_length(my_clubs() -> 'clubs'), 1, 'my_clubs: one row, however many books');
select is((select string_agg(b ->> 'title', ', ' order by n) from jsonb_array_elements(my_clubs() -> 'clubs' -> 0 -> 'books') with ordinality x (b, n)),
  'Stoner, Emma', 'my_clubs: the books, in the same order');
select ok(my_clubs() -> 'clubs' -> 0 -> 'books' -> 0 ? 'cover_url', 'my_clubs: with their covers');
select is(jsonb_array_length(my_clubs() -> 'clubs' -> 0 -> 'people'), 3, 'my_clubs: the members, for their pictures');
select ok(my_clubs() -> 'clubs' -> 0 -> 'people' -> 0 ? 'avatar_path', 'my_clubs: with the picture');
select is(start_club_book(pg_temp.kept('c'), p_book => pg_temp.book('Stoner')), pg_temp.kept('stoner'), 'twice: a book being read stays as it is');
select is(jsonb_array_length(club_page(pg_temp.kept('c')) -> 'readings'), 2, 'twice: and is not read twice');
select throws_ok($$select pg_temp.root('insert into club_books (club, state, book_key, title, started_at) select club, state, book_key, title, now() from club_books where title = ''Emma''')$$,
  '23505', null, 'twice: nor by any other way');
select is(suggest_club_book(pg_temp.kept('c'), pg_temp.book('Emma')), false, 'suggest: a book being read');
select is(suggest_club_book(pg_temp.kept('c'), pg_temp.book('Stoner')), false, 'suggest: nor the other');

-- Progress, book by book -------------------------------------------------------------------------
select pg_temp.copy('ana', 'a-stoner', 'READING', 47);
select open_club_book(pg_temp.kept('stoner'), 'a-stoner');
select is(pg_temp.progress('Stoner', 'ana'), 'reading 47', 'progress: in the book she opened');
select is(pg_temp.progress('Emma', 'ana'), 'unopened', 'progress: not in the other');
select is(pg_temp.reading('Stoner') -> 'mine' ->> 'percent', '47', 'progress: her own beside the book');
select is(pg_temp.reading('Stoner') ->> 'copy', 'a-stoner', 'progress: from this copy');
select is(pg_temp.reading('Stoner') ->> 'opened', 'true', 'progress: opened');
select is(pg_temp.reading('Emma') ->> 'opened', 'false', 'progress: the other is not');
select is(club_page(pg_temp.kept('c')) -> 'members' -> 0 -> 'progress' ->> 'kind', 'unopened', 'older_apps: progress in the newest book');
select pg_temp.act_as('bruno');
select pg_temp.copy('bruno', 'b-stoner', 'READING', 12), pg_temp.copy('bruno', 'b-emma', 'READING', 31);
select open_club_book(pg_temp.kept('stoner'), 'b-stoner'), open_club_book(pg_temp.kept('emma'), 'b-emma');
select pg_temp.root(format($$insert into library_prefs (owner, id, value) values (%L, 'share_excluded.b-emma', '1')$$, pg_temp.id_of('bruno')));
select is(pg_temp.reading('Emma') ->> 'excluded', 'true', 'private: he sees that this one is');
select is(pg_temp.reading('Stoner') ->> 'excluded', 'false', 'private: and that one is not');
select is(pg_temp.progress('Emma', 'bruno'), 'reading 31', 'private: he sees his own');
select pg_temp.act_as('ana');
select is(pg_temp.progress('Emma', 'bruno'), 'hidden', 'private: hidden from the others, in that book');
select is(pg_temp.progress('Stoner', 'bruno'), 'reading 12', 'private: not in the other');
select pg_temp.act_as('bruno');
select show_club_progress(pg_temp.kept('emma'), true);
select is(pg_temp.reading('Emma') ->> 'shown', 'true', 'private: he chose to show it');
select pg_temp.act_as('ana');
select is(pg_temp.progress('Emma', 'bruno'), 'reading 31', 'private: shown once he chooses to');
select block_user(pg_temp.id_of('bruno'));
select is(pg_temp.progress('Emma', 'bruno') || ', ' || pg_temp.progress('Stoner', 'bruno'), 'hidden, hidden', 'blocked: hidden in every book');
select is(pg_temp.progress('Stoner', 'carla'), 'unopened', 'unopened: nothing to hide');
delete from blocks where blocker = pg_temp.id_of('ana');
select invite_to_club(pg_temp.kept('c'), pg_temp.friends('duarte'));
select is(pg_temp.progress('Stoner', 'duarte'), null, 'invited: not in any reading yet');
select throws_ok(format('select _club_seen_progress(%s, %L, %L)', pg_temp.kept('emma'), pg_temp.id_of('bruno'), pg_temp.id_of('bruno')), '42501', null, 'closed: the inner function');

-- Reading it later ---------------------------------------------------------------------------------
select pg_temp.act_as('bruno');
select throws_ok($$select read_club_book_later(pg_temp.kept('stoner'))$$, 'P0002', null, 'later: only the organiser');
select pg_temp.act_as('duarte');
select throws_ok($$select read_club_book_later(pg_temp.kept('stoner'))$$, 'P0002', null, 'later: not someone only invited');
select throws_ok($$select read_club_book_later(-1)$$, 'P0002', null, 'later: the same answer for no book');
select pg_temp.act_as('ana');
select suggest_club_book(pg_temp.kept('c'), pg_temp.book('Solaris'));
select read_club_book_later(pg_temp.kept('stoner'));
select is(pg_temp.titles('readings'), 'Emma', 'later: it is no longer being read');
select is(pg_temp.titles('earlier'), '', 'later: nor an earlier book');
select ok(pg_temp.titles('suggestions') like '%Stoner%', 'later: it is a suggestion again');
select is((select s -> 'by' ->> 'username' from jsonb_array_elements(club_page(pg_temp.kept('c')) -> 'suggestions') s where s -> 'book' ->> 'title' = 'Stoner'),
  'ana', 'later: by the organiser');
select is(pg_temp.root(format($$select status || ' ' || progress_percent from library_books where owner = %L and id = 'b-stoner'$$, pg_temp.id_of('bruno'))),
  'READING 12', 'later: nobody''s library changes');
select throws_ok($$select read_club_book_later(pg_temp.kept('stoner'))$$, 'P0002', null, 'later: only a book being read');
select is(start_club_book(pg_temp.kept('c'), p_suggestion => pg_temp.kept('stoner')), pg_temp.kept('stoner'), 'later: it can start again');
select is(pg_temp.reading('Stoner') -> 'finish_by', 'null'::jsonb, 'later: without the old date');
select is(pg_temp.progress('Stoner', 'bruno'), 'unopened', 'later: everybody opens it again first');
select is(pg_temp.titles('readings'), 'Emma, Stoner', 'later: and it starts today');
select finish_club_book(pg_temp.kept('stoner'));
select is(pg_temp.titles('readings') || ' / ' || pg_temp.titles('earlier'), 'Emma / Stoner', 'finish: only that one ends');
select throws_ok($$select read_club_book_later(pg_temp.kept('stoner'))$$, 'P0002', null, 'later: not an earlier book');

-- Five at a time -------------------------------------------------------------------------------------
select start_club_book(pg_temp.kept('c'), p_book => pg_temp.book('Book ' || g)) from generate_series(2, 5) g;
select is(jsonb_array_length(club_page(pg_temp.kept('c')) -> 'readings'), 5, 'five: five at once');
select throws_ok($$select start_club_book(pg_temp.kept('c'), p_book => pg_temp.book('Book 6'))$$, 'P0429', null, 'five: not a sixth');
select throws_ok(format('select start_club_book(%s, p_suggestion => %s)', pg_temp.kept('c'),
  (select s ->> 'id' from jsonb_array_elements(club_page(pg_temp.kept('c')) -> 'suggestions') s limit 1)), 'P0429', null, 'five: nor from a suggestion');
select is(pg_temp.titles('suggestions'), 'Solaris', 'five: the suggestion stays');
select is(start_club_book(pg_temp.kept('c'), p_book => pg_temp.book('Emma')), pg_temp.kept('emma'), 'five: one of the five again is no sixth');
select finish_club_book(pg_temp.kept('emma'));
select lives_ok($$select start_club_book(pg_temp.kept('c'), p_book => pg_temp.book('Book 6'))$$, 'five: there is room after one ends');

select pg_temp.root($$update club_members set joined_at = now() - interval '3 days' where state = 'joined'$$);
select pg_temp.act_as('bruno');
select is((select count(*) from club_news(now() - interval '1 hour') where kind = 'started'), 5::bigint, 'news: every book that started');

reset role;
set local role anon;
select throws_ok($$select read_club_book_later(1)$$, '42501', null, 'anon_refused: read it later');

select * from finish();
rollback;
