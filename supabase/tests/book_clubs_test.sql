-- pgTAP tests for book clubs: friends only, the organiser decides, and progress only from a member's own linked copy.
begin;
create extension if not exists pgtap with schema extensions;
select * from no_plan();

-- Everything here is one transaction, so now() never moves: where order matters, times are set by hand. Bruno joins
-- before Carla but has the higher id, so that a tie can't pass for the right order.
insert into auth.users (id, email, aud, role) values
  ('11111111-1111-1111-1111-111111111111', 'ana@test.local', 'authenticated', 'authenticated'),
  ('33333333-3333-3333-3333-333333333333', 'bruno@test.local', 'authenticated', 'authenticated'),
  ('22222222-2222-2222-2222-222222222222', 'carla@test.local', 'authenticated', 'authenticated'),
  ('44444444-4444-4444-4444-444444444444', 'duarte@test.local', 'authenticated', 'authenticated'),
  ('55555555-5555-5555-5555-555555555555', 'eva@test.local', 'authenticated', 'authenticated');
insert into profiles (id, username, display_name, visibility) values
  ('11111111-1111-1111-1111-111111111111', 'ana', 'Ana', 'friends'),
  ('33333333-3333-3333-3333-333333333333', 'bruno', 'Bruno', 'friends'),
  ('22222222-2222-2222-2222-222222222222', 'carla', 'Carla', 'friends'),
  ('44444444-4444-4444-4444-444444444444', 'duarte', 'Duarte', 'friends'),
  ('55555555-5555-5555-5555-555555555555', 'eva', 'Eva', 'friends');
-- Sixteen more friends of Ana, for the limit of 15 people.
insert into auth.users (id, email, aud, role)
  select ('99999999-0000-0000-0000-0000000000' || lpad(g::text, 2, '0'))::uuid, 'f' || g || '@test.local', 'authenticated', 'authenticated'
  from generate_series(1, 16) g;
insert into profiles (id, username, display_name)
  select ('99999999-0000-0000-0000-0000000000' || lpad(g::text, 2, '0'))::uuid, 'friend_' || g, 'Friend ' || g from generate_series(1, 16) g;
insert into friendships (requester, addressee, status)
  select '11111111-1111-1111-1111-111111111111', id, 'accepted' from profiles where username like 'friend\_%' or username in ('bruno', 'carla');
insert into friendships (requester, addressee, status) values
  ('33333333-3333-3333-3333-333333333333', '44444444-4444-4444-4444-444444444444', 'accepted');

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
create function pg_temp.book(title text, isbn text default null) returns jsonb language sql as $$
  select jsonb_build_object('title', title, 'authors', 'John Williams', 'isbn', isbn, 'pages', 288);
$$;
create function pg_temp.friends(variadic who text[]) returns uuid[] language sql as $$
  select array_agg(pg_temp.id_of(w)) from unnest(who) w;
$$;
-- "reading 47" for a member of club 'c', as the caller sees it; null when they aren't listed.
create function pg_temp.progress(who text) returns text language sql as $$
  select concat_ws(' ', m -> 'progress' ->> 'kind', m -> 'progress' ->> 'percent')
  from jsonb_array_elements(club_page(pg_temp.kept('c')) -> 'members') m where m -> 'person' ->> 'username' = who;
$$;
create function pg_temp.mine() returns text language sql as $$
  select concat_ws(' ', p ->> 'kind', p ->> 'percent') from (select club_page(pg_temp.kept('c')) -> 'current' -> 'mine' as p) x;
$$;
create function pg_temp.copy(who text, copy text, status text, percent int default null, page int default null, pages int default null)
returns void language sql security definer as $$
  insert into public.library_books (owner, id, title, status, progress_percent, current_page, page_count)
  values (pg_temp.id_of(who), copy, 'Stoner', status, percent, page, pages)
  on conflict (owner, id) do update set status = excluded.status, progress_percent = excluded.progress_percent,
    current_page = excluded.current_page, page_count = excluded.page_count, deleted = false;
$$;
-- Changes when the club's row is locked in another transaction, a nested one included.
create function pg_temp.lock_of(club text) returns text language sql as $$
  select pg_temp.root(format('select xmax from clubs where name = %L', club));
$$;

set local role authenticated;

-- Starting ---------------------------------------------------------------------------------
select pg_temp.act_as('ana');
select pg_temp.keep('c', start_club('  The Tuesday Club ')::text);
select is(club_page(pg_temp.kept('c')) ->> 'name', 'The Tuesday Club', 'start: the name arrives trimmed');
select is(club_page(pg_temp.kept('c')) ->> 'organiser', 'true', 'start: who starts it is the organiser');
select is(club_page(pg_temp.kept('c')) -> 'current', 'null'::jsonb, 'start: no book is needed');
select is(jsonb_array_length(club_page(pg_temp.kept('c')) -> 'members'), 1, 'start: nobody else is needed');
select throws_ok($$select start_club('   ')$$, '22023', null, 'start: a blank name');
select throws_ok($$select start_club(repeat('x', 61))$$, '22023', null, 'start: a name of 61 characters');
select lives_ok($$select close_club(start_club(repeat('x', 60)))$$, 'start: a name of 60 characters');

-- Inviting ---------------------------------------------------------------------------------
select is(invite_to_club(pg_temp.kept('c'), pg_temp.friends('bruno', 'duarte', 'eva')), 1, 'invite_friends_only: only the friend');
select is(invite_to_club(pg_temp.kept('c'), pg_temp.friends('bruno')), 0, 'invite: an open invitation is not sent twice');
select block_user(pg_temp.id_of('friend_16'));
select is(invite_to_club(pg_temp.kept('c'), pg_temp.friends('friend_16')), 0, 'invite_blocked: nobody blocked');
select is(club_page(pg_temp.kept('c')) -> 'members' -> 1 ->> 'state', 'invited', 'invite: the organiser sees the open invitation');

select pg_temp.act_as('bruno');
select is(my_clubs() -> 'invitations' -> 0 ->> 'name', 'The Tuesday Club', 'invited_sees_little: the name');
select is(my_clubs() -> 'invitations' -> 0 ->> 'inviter', 'Ana', 'invited_sees_little: who invited');
select is(my_clubs() -> 'invitations' -> 0 ->> 'members', '1', 'invited_sees_little: how many members');
select is(my_clubs() -> 'clubs', '[]'::jsonb, 'invited_sees_little: it is not one of his clubs');
select throws_ok($$select club_page(pg_temp.kept('c'))$$, 'P0002', null, 'invited_sees_little: not the club page');
select throws_ok($$select suggest_club_book(pg_temp.kept('c'), pg_temp.book('Emma'))$$, 'P0002', null, 'invited: cannot suggest');

select answer_club_invitation(pg_temp.kept('c'), false);
select is(my_clubs() -> 'invitations', '[]'::jsonb, 'decline: the invitation goes');
select throws_ok($$select answer_club_invitation(pg_temp.kept('c'), true)$$, 'P0002', null, 'decline: it cannot be accepted later');
select pg_temp.act_as('ana');
select is(jsonb_array_length(club_page(pg_temp.kept('c')) -> 'members'), 1, 'decline: it disappears for the organiser too');
select is(invite_to_club(pg_temp.kept('c'), pg_temp.friends('bruno')), 0, 'decline: not asked again at once');
select throws_ok($$select remove_from_club(pg_temp.kept('c'), pg_temp.id_of('bruno'))$$, 'P0002', null, 'decline: removing does not shorten the 30 days');
select pg_temp.root($$update club_members set declined_at = now() - interval '31 days' where state = 'declined'$$);
select is(invite_to_club(pg_temp.kept('c'), pg_temp.friends('bruno', 'carla')), 2, 'decline: asked again after 30 days');
select remove_from_club(pg_temp.kept('c'), pg_temp.id_of('carla'));
select is(jsonb_array_length(club_page(pg_temp.kept('c')) -> 'members'), 2, 'take back: an open invitation can be taken back');
select invite_to_club(pg_temp.kept('c'), pg_temp.friends('carla'));

select pg_temp.act_as('carla');
select block_user(pg_temp.id_of('ana'));
select is(my_clubs() -> 'invitations', '[]'::jsonb, 'invitation_blocked: hidden after a block');
select throws_ok($$select answer_club_invitation(pg_temp.kept('c'), true)$$, 'P0002', null, 'invitation_blocked: cannot be accepted');
delete from blocks where blocker = pg_temp.id_of('carla');
-- A block ends the friendship too; they make up.
select pg_temp.root(format('insert into friendships (requester, addressee, status) values (%L, %L, ''accepted'')', pg_temp.id_of('ana'), pg_temp.id_of('carla')));
select answer_club_invitation(pg_temp.kept('c'), true);
select pg_temp.act_as('bruno');
select answer_club_invitation(pg_temp.kept('c'), true);
select is(my_clubs() -> 'clubs' -> 0 ->> 'name', 'The Tuesday Club', 'join: it is now his club');
select lives_ok($$select answer_club_invitation(pg_temp.kept('c'), true)$$, 'join: again, when the first answer got lost on the way');
select throws_ok($$select answer_club_invitation(pg_temp.kept('c'), false)$$, 'P0002', null, 'join: a member leaves with leave_club, not by declining');
select is(my_clubs() -> 'clubs' -> 0 ->> 'members', '3', 'join: three members');
select pg_temp.root(format($$update club_members set joined_at = now() - interval '1 day' * case person when %L then 3 when %L then 2 else 1 end$$,
  pg_temp.id_of('ana'), pg_temp.id_of('bruno')));
select is((select string_agg(m -> 'person' ->> 'username', ',') from jsonb_array_elements(club_page(pg_temp.kept('c')) -> 'members') m),
  'ana,bruno,carla', 'members: in the order they joined');

-- Only the organiser -------------------------------------------------------------------------
select throws_ok($$select invite_to_club(pg_temp.kept('c'), pg_temp.friends('duarte'))$$, 'P0002', null, 'invite_organiser_only');
select throws_ok($$select rename_club(pg_temp.kept('c'), 'Mine')$$, 'P0002', null, 'organiser_only: rename');
select throws_ok($$select remove_from_club(pg_temp.kept('c'), pg_temp.id_of('carla'))$$, 'P0002', null, 'organiser_only: remove');
select throws_ok($$select close_club(pg_temp.kept('c'))$$, 'P0002', null, 'organiser_only: close');
select throws_ok($$select start_club_book(pg_temp.kept('c'), p_book => pg_temp.book('Emma'))$$, 'P0002', null, 'start_organiser_only');
select is(club_page(pg_temp.kept('c')) ->> 'name', 'The Tuesday Club', 'organiser_only: nothing changed');
select is(club_page(pg_temp.kept('c')) ->> 'organiser', 'false', 'organiser_only: the page says he is not');
select pg_temp.act_as('ana');
select rename_club(pg_temp.kept('c'), ' Tuesdays ');
select is(club_page(pg_temp.kept('c')) ->> 'name', 'Tuesdays', 'rename: by the organiser');
select throws_ok($$select rename_club(pg_temp.kept('c'), ' ')$$, '22023', null, 'rename: a blank name');

-- Suggesting ---------------------------------------------------------------------------------
select pg_temp.act_as('bruno');
select is(suggest_club_book(pg_temp.kept('c'), pg_temp.book('Stoner', '9781590171998')), true, 'suggest: any member');
select pg_temp.act_as('carla');
select is(suggest_club_book(pg_temp.kept('c'), pg_temp.book('Stoner', '1590171993')), false, 'suggest: the same book by its ISBN-10 is listed once');
select is(jsonb_array_length(club_page(pg_temp.kept('c')) -> 'suggestions'), 1, 'suggest: one row');
select is(club_page(pg_temp.kept('c')) -> 'suggestions' -> 0 -> 'by' ->> 'username', 'bruno', 'suggest: by the first who did');
select is(club_page(pg_temp.kept('c')) -> 'suggestions' -> 0 -> 'book' ->> 'title', 'Stoner', 'suggest: its own copy of the book');
select throws_ok($$select suggest_club_book(pg_temp.kept('c'), '{"title": " "}')$$, '22023', null, 'suggest: a book needs a title');
select is(suggest_club_book(pg_temp.kept('c'), pg_temp.book('Cover') || '{"cover_url": "https://evil.example/x.jpg"}'), true, 'suggest: a cover from elsewhere');
select is((select s -> 'book' ->> 'cover_url' from jsonb_array_elements(club_page(pg_temp.kept('c')) -> 'suggestions') s where s -> 'book' ->> 'title' = 'Cover'),
  null, 'suggest: only covers from known addresses');
select pg_temp.keep('stoner', (select s ->> 'id' from jsonb_array_elements(club_page(pg_temp.kept('c')) -> 'suggestions') s where s -> 'book' ->> 'title' = 'Stoner'));
select pg_temp.keep('cover', (select s ->> 'id' from jsonb_array_elements(club_page(pg_temp.kept('c')) -> 'suggestions') s where s -> 'book' ->> 'title' = 'Cover'));
select throws_ok($$select remove_club_suggestion(pg_temp.kept('stoner'))$$, 'P0002', null, 'remove_suggestion: not someone else''s');
select lives_ok($$select remove_club_suggestion(pg_temp.kept('cover'))$$, 'remove_suggestion: one''s own');
select suggest_club_book(pg_temp.kept('c'), pg_temp.book('Emma'));
select pg_temp.keep('emma', (select s ->> 'id' from jsonb_array_elements(club_page(pg_temp.kept('c')) -> 'suggestions') s where s -> 'book' ->> 'title' = 'Emma'));
select pg_temp.act_as('ana');
select lives_ok($$select remove_club_suggestion(pg_temp.kept('emma'))$$, 'remove_suggestion: any, by the organiser');
select is(jsonb_array_length(club_page(pg_temp.kept('c')) -> 'suggestions'), 1, 'remove_suggestion: one is left');

-- The key is the one suggest_book uses.
select suggest_book(b, pg_temp.friends('bruno')) from (values
  (pg_temp.book('Stoner', '9781590171998')), (pg_temp.book('Augustus', '1590178211')), (pg_temp.book('Butcher', '978-1-59017-198-1')),
  (pg_temp.book('Os Lusíadas: canto I'))) v(b);
select is(pg_temp.root($$select count(*) from book_suggestions where book_key is distinct from _club_book_key(isbn, title, authors)$$), '0', 'same_key: as in suggest_book');
select is(pg_temp.root($$select count(*) from book_suggestions$$), '4', 'same_key: four were compared');

-- Starting a book ------------------------------------------------------------------------------
select is(start_club_book(pg_temp.kept('c'), p_suggestion => pg_temp.kept('stoner'), p_finish => '2027-01-31'), pg_temp.kept('stoner'), 'start_from_suggestion');
select is(club_page(pg_temp.kept('c')) -> 'suggestions', '[]'::jsonb, 'start_from_suggestion: it leaves the list');
select is(club_page(pg_temp.kept('c')) -> 'current' ->> 'finish_by', '2027-01-31', 'start_from_suggestion: with its date');
select is(club_page(pg_temp.kept('c')) -> 'current' -> 'book' ->> 'title', 'Stoner', 'start_from_suggestion: it is the current book');
select is(suggest_club_book(pg_temp.kept('c'), pg_temp.book('Stoner', '9781590171998')), false, 'suggest_current: the book being read');
select is(my_clubs() -> 'clubs' -> 0 ->> 'title', 'Stoner', 'my_clubs: the current book');

-- Progress -------------------------------------------------------------------------------------
select is(pg_temp.progress('bruno'), 'unopened', 'progress_unopened');
select pg_temp.copy('bruno', 'b-copy', 'READING', 47);
select is(pg_temp.progress('bruno'), 'unopened', 'progress_unopened: having the book is not enough');
select pg_temp.act_as('bruno');
select is(club_page(pg_temp.kept('c')) -> 'current' ->> 'opened', 'false', 'open: he has not yet');
select open_club_book(pg_temp.kept('stoner'));
select is(pg_temp.mine(), 'not_started', 'progress_no_copy');
select open_club_book(pg_temp.kept('stoner'), 'b-copy');
select is(club_page(pg_temp.kept('c')) -> 'current' ->> 'copy', 'b-copy', 'open: linked to his copy');
select is(pg_temp.mine(), 'reading 47', 'progress_reading: his own');
select is(my_clubs() -> 'clubs' -> 0 -> 'mine' ->> 'percent', '47', 'my_clubs: his own progress');
select open_club_book(pg_temp.kept('stoner'));
select is(club_page(pg_temp.kept('c')) -> 'current' ->> 'copy', 'b-copy', 'link_kept: opening again never clears it');
select pg_temp.copy('ana', 'a-copy', 'READ');
select throws_ok($$select open_club_book(pg_temp.kept('stoner'), 'a-copy')$$, '22023', null, 'progress_own_copy_only: not another person''s');
select pg_temp.act_as('ana');
select is(pg_temp.progress('bruno'), 'reading 47', 'progress_reading: a percentage');
select pg_temp.copy('bruno', 'b-copy', 'READING', null, 100, 300);
select is(pg_temp.progress('bruno'), 'reading 33', 'progress_reading: from the page');
select pg_temp.copy('bruno', 'b-copy', 'READING', null, 100, null);
select is(pg_temp.progress('bruno'), 'reading', 'progress_reading: a page without a page count is unknown');
select pg_temp.copy('bruno', 'b-copy', 'READING', null, 100, 0);
select is(pg_temp.progress('bruno'), 'reading', 'progress_reading: a page count of 0 is unknown');
select pg_temp.copy('bruno', 'b-copy', 'READING', 140);
select is(pg_temp.progress('bruno'), 'reading 100', 'progress_reading: at most 100');
select pg_temp.copy('bruno', 'b-copy', 'READ');
select is(pg_temp.progress('bruno'), 'finished 100', 'progress_finished');
select pg_temp.copy('bruno', 'b-copy', 'DID_NOT_FINISH', 40);
select is(pg_temp.progress('bruno'), 'stopped 40', 'progress_stopped');
select pg_temp.copy('bruno', 'b-copy', 'TO_READ');
select is(pg_temp.progress('bruno'), 'not_started', 'progress: To read');
select pg_temp.copy('bruno', 'b-copy', 'WISHLIST');
select is(pg_temp.progress('bruno'), 'not_started', 'progress: To buy');
select pg_temp.copy('bruno', 'b-copy', 'READING', 47);

select pg_temp.root(format($$update library_books set deleted = true where owner = %L$$, pg_temp.id_of('bruno')));
select is(pg_temp.progress('bruno'), 'not_started', 'progress_deleted_copy');
select pg_temp.act_as('bruno');
select is(club_page(pg_temp.kept('c')) -> 'current' -> 'copy', 'null'::jsonb, 'link_kept: a deleted copy is no copy');
select throws_ok($$select open_club_book(pg_temp.kept('stoner'), 'b-copy')$$, '22023', null, 'progress_own_copy_only: a deleted copy');
select pg_temp.copy('bruno', 'b-copy', 'READING', 47);

-- A book marked "Don't share this book".
select pg_temp.root(format($$insert into library_prefs (owner, id, value) values (%L, 'share_excluded.b-copy', '1')$$, pg_temp.id_of('bruno')));
select is(pg_temp.mine(), 'reading 47', 'progress_excluded: the reader sees his own');
select is(club_page(pg_temp.kept('c')) -> 'current' ->> 'excluded', 'true', 'progress_excluded: and that it is private');
select pg_temp.act_as('ana');
select is(pg_temp.progress('bruno'), 'hidden', 'progress_excluded: hidden from the others');
select pg_temp.act_as('bruno');
select show_club_progress(pg_temp.kept('stoner'), true);
select pg_temp.act_as('ana');
select is(pg_temp.progress('bruno'), 'reading 47', 'progress_excluded: shown once he chooses to');
select is(pg_temp.root($$select value from library_prefs where id = 'share_excluded.b-copy'$$), '1', 'progress_excluded: the setting is unchanged');
select pg_temp.act_as('bruno');
select pg_temp.copy('bruno', 'b-other', 'READING', 12);
select pg_temp.root(format($$insert into library_prefs (owner, id, value) values (%L, 'share_excluded.b-other', '1')$$, pg_temp.id_of('bruno')));
select open_club_book(pg_temp.kept('stoner'), 'b-other');
select pg_temp.act_as('ana');
select is(pg_temp.progress('bruno'), 'hidden', 'progress_excluded: choosing to show was for that copy only');
select pg_temp.act_as('bruno');
select open_club_book(pg_temp.kept('stoner'), 'b-copy');
select show_club_progress(pg_temp.kept('stoner'), true);
select show_club_progress(pg_temp.kept('stoner'), false);
select pg_temp.act_as('ana');
select is(pg_temp.progress('bruno'), 'hidden', 'progress_excluded: and can hide it again');
select pg_temp.root($$delete from library_prefs$$);

select pg_temp.root(format($$update profiles set share_activity = false where id = %L$$, pg_temp.id_of('bruno')));
select is(pg_temp.progress('bruno'), 'reading 47', 'progress_sharing_off: the club is a separate choice');

-- Blocks between members.
select pg_temp.act_as('bruno');
select block_user(pg_temp.id_of('carla'));
select is(pg_temp.progress('carla'), 'unopened', 'progress_blocked: not opened yet, as without a block');
delete from blocks where blocker = pg_temp.id_of('bruno');
select pg_temp.act_as('carla');
select pg_temp.copy('carla', 'c-copy', 'READING', 60);
select open_club_book(pg_temp.kept('stoner'), 'c-copy');
select is(pg_temp.progress('bruno'), 'reading 47', 'progress: members who are not friends see each other''s');
select block_user(pg_temp.id_of('bruno'));
select is(pg_temp.progress('bruno'), 'hidden', 'progress_blocked: who blocked');
select pg_temp.act_as('bruno');
select is(pg_temp.progress('carla'), 'hidden', 'progress_blocked: who was blocked');
select suggest_club_book(pg_temp.kept('c'), pg_temp.book('Augustus'));
select is(club_page(pg_temp.kept('c')) -> 'suggestions' -> 0 -> 'by' ->> 'username', 'bruno', 'suggestion_blocked: he sees his own name');
select pg_temp.act_as('carla');
select is(club_page(pg_temp.kept('c')) -> 'suggestions' -> 0 -> 'by', 'null'::jsonb, 'suggestion_blocked: without a name');
select pg_temp.act_as('ana');
select is(pg_temp.progress('bruno') || ', ' || pg_temp.progress('carla'), 'reading 47, reading 60', 'progress_blocked: the others see both');
select pg_temp.root($$delete from blocks where blocked = pg_temp.id_of('bruno')$$);

-- The next book --------------------------------------------------------------------------------
select is(start_club_book(pg_temp.kept('c'), p_suggestion => pg_temp.kept('stoner')), pg_temp.kept('stoner'), 'start_twice: the same suggestion');
select is(start_club_book(pg_temp.kept('c'), p_book => pg_temp.book('Stoner', '1590171993')), pg_temp.kept('stoner'), 'start_twice: the same book from the library');
select is(pg_temp.progress('bruno'), 'reading 47', 'start_twice: nobody goes back to unopened');
select set_club_finish_date(pg_temp.kept('stoner'), '2027-02-28');
select is(club_page(pg_temp.kept('c')) -> 'current' ->> 'finish_by', '2027-02-28', 'date: changed');
select set_club_finish_date(pg_temp.kept('stoner'), null);
select is(club_page(pg_temp.kept('c')) -> 'current' -> 'finish_by', 'null'::jsonb, 'date: cleared');
select pg_temp.act_as('bruno');
select throws_ok($$select set_club_finish_date(pg_temp.kept('stoner'), '2027-01-01')$$, 'P0002', null, 'organiser_only: the date');
select throws_ok($$select finish_club_book(pg_temp.kept('stoner'))$$, 'P0002', null, 'organiser_only: finish');
select pg_temp.act_as('ana');
select throws_ok($$select start_club_book(pg_temp.kept('c'))$$, '22023', null, 'start: which book?');
select pg_temp.keep('augustus', club_page(pg_temp.kept('c')) -> 'suggestions' -> 0 ->> 'id');
select is(start_club_book(pg_temp.kept('c'), p_book => pg_temp.book('Augustus')), pg_temp.kept('augustus'), 'start_from_library: uses up the suggestion');
select is(club_page(pg_temp.kept('c')) -> 'suggestions', '[]'::jsonb, 'start_from_library: it leaves the list');
select is(club_page(pg_temp.kept('c')) -> 'earlier', '[]'::jsonb, 'start_second: the first is still being read');
select is(club_page(pg_temp.kept('c')) -> 'current' -> 'book' ->> 'title', 'Augustus', 'start_second: older apps show the newest');
select is(pg_temp.progress('bruno'), 'unopened', 'start_second: everybody opens the new one first');
select finish_club_book(pg_temp.kept('stoner'));
select is(club_page(pg_temp.kept('c')) -> 'earlier' -> 0 -> 'book' ->> 'title', 'Stoner', 'finish_first: it is an earlier book');
select isnt(club_page(pg_temp.kept('c')) -> 'earlier' -> 0 ->> 'ended_at', null, 'finish_first: with the day it ended');
select is(club_page(pg_temp.kept('c')) -> 'current' -> 'book' ->> 'title', 'Augustus', 'finish_first: the other goes on');
select is(club_page(pg_temp.kept('c')) -> 'earlier' -> 0 -> 'progress', null, 'earlier_no_progress');
select throws_ok($$select start_club_book(pg_temp.kept('c'), p_suggestion => pg_temp.kept('stoner'))$$, 'P0002', null, 'start: an earlier book is not a suggestion');
select is(suggest_club_book(pg_temp.kept('c'), pg_temp.book('Stoner', '9781590171998')), true, 'suggest_current: an earlier book can be suggested again');
select finish_club_book(pg_temp.kept('augustus'));
select is(club_page(pg_temp.kept('c')) -> 'current', 'null'::jsonb, 'finish: no current book');
select is(jsonb_array_length(club_page(pg_temp.kept('c')) -> 'earlier'), 2, 'finish: it is an earlier book');
select is(my_clubs() -> 'clubs' -> 0 -> 'mine', 'null'::jsonb, 'my_clubs: no book, no progress');
select throws_ok($$select finish_club_book(pg_temp.kept('augustus'))$$, 'P0002', null, 'finish: only a book being read');

-- Leaving and coming back ------------------------------------------------------------------------
select pg_temp.keep('emma', start_club_book(pg_temp.kept('c'), p_book => pg_temp.book('Emma'))::text);
select pg_temp.act_as('bruno');
select pg_temp.root(format($$insert into library_prefs (owner, id, value) values (%L, 'share_excluded.b-copy', '1')$$, pg_temp.id_of('bruno')));
select open_club_book(pg_temp.kept('emma'), 'b-copy');
select show_club_progress(pg_temp.kept('emma'), true);
select leave_club(pg_temp.kept('c'));
select throws_ok($$select club_page(pg_temp.kept('c'))$$, 'P0002', null, 'leave: the club is gone for him');
select is(my_clubs() -> 'clubs', '[]'::jsonb, 'leave: and from his list');
select pg_temp.act_as('ana');
select is(pg_temp.progress('bruno'), null, 'leave: his progress is gone at once');
select is(invite_to_club(pg_temp.kept('c'), pg_temp.friends('bruno')), 1, 'leave: he can be invited again');
select pg_temp.act_as('bruno');
select answer_club_invitation(pg_temp.kept('c'), true);
select pg_temp.act_as('ana');
select is(pg_temp.progress('bruno'), 'unopened', 'rejoin: starts from nothing');
select pg_temp.act_as('bruno');
select open_club_book(pg_temp.kept('emma'), 'b-copy');
select pg_temp.act_as('ana');
select is(pg_temp.progress('bruno'), 'hidden', 'rejoin: a private book is private again');
select remove_from_club(pg_temp.kept('c'), pg_temp.id_of('bruno'));
select is(pg_temp.progress('bruno'), null, 'progress_removed: not listed');
select pg_temp.act_as('bruno');
select throws_ok($$select club_page(pg_temp.kept('c'))$$, 'P0002', null, 'progress_removed: the club is closed to him');
select pg_temp.act_as('ana');
select invite_to_club(pg_temp.kept('c'), pg_temp.friends('bruno', 'friend_1'));
select pg_temp.act_as('bruno');
select answer_club_invitation(pg_temp.kept('c'), true);
select pg_temp.root(format($$update club_members set joined_at = now() - interval '1 day' * case person when %L then 3 when %L then 2 else 1 end where state = 'joined'$$,
  pg_temp.id_of('ana'), pg_temp.id_of('bruno')));
select pg_temp.act_as('ana');
delete from friendships where addressee = pg_temp.id_of('bruno');
select is((select count(*) from jsonb_array_elements(club_page(pg_temp.kept('c')) -> 'members') m where m -> 'person' ->> 'username' = 'bruno'),
  1::bigint, 'unfriended: he stays in the club');

-- Strangers and clubs that don't exist: the same answer ---------------------------------------------
select pg_temp.act_as('eva');
select throws_ok(q, 'P0002', null, 'stranger: ' || q) from unnest(array[
  $$select club_page(pg_temp.kept('c'))$$, $$select club_page(-1)$$,
  $$select invite_to_club(pg_temp.kept('c'), pg_temp.friends('ana'))$$, $$select invite_to_club(-1, pg_temp.friends('ana'))$$,
  $$select answer_club_invitation(pg_temp.kept('c'), true)$$, $$select answer_club_invitation(-1, true)$$,
  $$select rename_club(pg_temp.kept('c'), 'x')$$, $$select rename_club(-1, 'x')$$,
  $$select remove_from_club(pg_temp.kept('c'), pg_temp.id_of('ana'))$$, $$select leave_club(pg_temp.kept('c'))$$, $$select leave_club(-1)$$,
  $$select close_club(pg_temp.kept('c'))$$, $$select close_club(-1)$$,
  $$select suggest_club_book(pg_temp.kept('c'), pg_temp.book('x'))$$, $$select suggest_club_book(-1, pg_temp.book('x'))$$,
  $$select start_club_book(pg_temp.kept('c'), p_book => pg_temp.book('x'))$$, $$select start_club_book(-1, p_book => pg_temp.book('x'))$$,
  $$select remove_club_suggestion(pg_temp.kept('emma'))$$, $$select remove_club_suggestion(-1)$$,
  $$select finish_club_book(pg_temp.kept('emma'))$$, $$select finish_club_book(-1)$$,
  $$select set_club_finish_date(pg_temp.kept('emma'), '2027-01-01')$$, $$select set_club_finish_date(-1, '2027-01-01')$$,
  $$select open_club_book(pg_temp.kept('emma'))$$, $$select open_club_book(-1)$$,
  $$select show_club_progress(pg_temp.kept('emma'), true)$$, $$select show_club_progress(-1, true)$$]) q;
select throws_ok('select * from ' || t, '42501', null, 'closed_tables: ' || t)
  from unnest(array['clubs', 'club_members', 'club_books', 'club_readers', 'club_notes']) t;
select throws_ok(format('select _club_progress(%s, %L)', pg_temp.kept('emma'), pg_temp.id_of('ana')), '42501', null, 'closed: the inner functions');
select throws_ok(format('select _club_copy_private(%L, %L)', pg_temp.id_of('ana'), 'a-copy'), '42501', null, 'closed: whether a book is private');

-- When the organiser goes -----------------------------------------------------------------------------
select pg_temp.act_as('ana');
select suggest_club_book(pg_temp.kept('c'), pg_temp.book('Nothing but the Night'));
select leave_club(pg_temp.kept('c'));
select pg_temp.act_as('bruno');
select is(club_page(pg_temp.kept('c')) ->> 'organiser', 'true', 'leave_organiser: the longest-standing member takes over');
select is((select count(*) from jsonb_array_elements(club_page(pg_temp.kept('c')) -> 'members') m where m ->> 'state' = 'invited'),
  1::bigint, 'leave_organiser: open invitations stay');
select is((select count(*) from jsonb_array_elements(club_page(pg_temp.kept('c')) -> 'suggestions') s where s -> 'by' ->> 'username' = 'ana'),
  2::bigint, 'leave: suggestions stay, with the name');
select pg_temp.act_as('friend_1');
select is(my_clubs() -> 'invitations' -> 0 ->> 'inviter', 'Ana', 'leave_organiser: an invitation still says who sent it');

-- Bruno, now the organiser, deletes his account: the club passes on, and the book he started stays.
select pg_temp.act_as('bruno');
select suggest_club_book(pg_temp.kept('c'), pg_temp.book('Persuasion'));
select suggest_club_book(pg_temp.kept('c'), pg_temp.book('Bread and Roses'));
select pg_temp.keep('persuasion', (select s ->> 'id' from jsonb_array_elements(club_page(pg_temp.kept('c')) -> 'suggestions') s where s -> 'book' ->> 'title' = 'Persuasion'));
select start_club_book(pg_temp.kept('c'), p_suggestion => pg_temp.kept('persuasion'));
select delete_my_account();
select pg_temp.act_as('carla');
select is(club_page(pg_temp.kept('c')) ->> 'organiser', 'true', 'delete_account: the club passes on in the same step');
select is(club_page(pg_temp.kept('c')) -> 'current' -> 'book' ->> 'title', 'Persuasion', 'delete_account: a started book stays');
select is((select count(*) from jsonb_array_elements(club_page(pg_temp.kept('c')) -> 'suggestions') s where s -> 'book' ->> 'title' = 'Bread and Roses'),
  0::bigint, 'delete_account: suggestions go');
select leave_club(pg_temp.kept('c'));
select is(pg_temp.root(format('select (select count(*) from clubs where id = %1$s) + (select count(*) from club_books where club = %1$s) + (select count(*) from club_members where club = %1$s)', pg_temp.kept('c'))),
  '0', 'leave_last: the club goes, invitations included');
select pg_temp.act_as('friend_1');
select is(my_clubs() -> 'invitations', '[]'::jsonb, 'leave_last: no invitation to a club that is gone');

-- Closing ---------------------------------------------------------------------------------------------
select pg_temp.act_as('ana');
select pg_temp.keep('c', start_club('Closing', pg_temp.friends('carla'))::text);
select pg_temp.act_as('carla');
select answer_club_invitation(pg_temp.kept('c'), true);
select pg_temp.act_as('ana');
select pg_temp.keep('emma', start_club_book(pg_temp.kept('c'), p_book => pg_temp.book('Emma'))::text);
select open_club_book(pg_temp.kept('emma'));
select close_club(pg_temp.kept('c'));
select is(pg_temp.root('select (select count(*) from clubs) + (select count(*) from club_members) + (select count(*) from club_books) + (select count(*) from club_readers)'),
  '0', 'close: everything goes');
select pg_temp.act_as('carla');
select throws_ok($$select club_page(pg_temp.kept('c'))$$, 'P0002', null, 'close: for everyone');

-- Limits -----------------------------------------------------------------------------------------------
select pg_temp.act_as('ana');
select pg_temp.keep('c', start_club('Full', array(select pg_temp.id_of('friend_' || g) from generate_series(1, 13) g))::text);
select is(jsonb_array_length(club_page(pg_temp.kept('c')) -> 'members'), 14, 'full: 14 people');
select throws_ok($$select invite_to_club(pg_temp.kept('c'), pg_temp.friends('friend_14', 'friend_15'))$$, 'P0429', null, 'full: the 16th person');
select is(jsonb_array_length(club_page(pg_temp.kept('c')) -> 'members'), 14, 'full: nobody from that call is invited');
select is(invite_to_club(pg_temp.kept('c'), pg_temp.friends('friend_14')), 1, 'full: the 15th person');
select suggest_club_book(pg_temp.kept('c'), pg_temp.book('Book ' || g)) from generate_series(1, 50) g;
select throws_ok($$select suggest_club_book(pg_temp.kept('c'), pg_temp.book('Book 51'))$$, 'P0429', null, 'fifty: the 51st open suggestion');
select pg_temp.act_as('friend_1');
select start_club('Club ' || g) from generate_series(1, 20) g;
select throws_ok($$select start_club('Club 21')$$, 'P0429', null, 'twenty_clubs: start');
select throws_ok($$select answer_club_invitation(pg_temp.kept('c'), true)$$, 'P0429', null, 'twenty_clubs: join');
select lives_ok($$select answer_club_invitation(pg_temp.kept('c'), false)$$, 'twenty_clubs: no thanks still works');

-- Deleting an account locks every club it touches first, as all the functions do, so that the two can't wait for each
-- other. lives_ok runs in a transaction of its own, so a lock taken in it shows as another xmax on the club's row.
select pg_temp.root($$with c as (insert into clubs (name) values ('Suggested in'), ('Invited to'), ('Neither') returning id, name),
  m as (insert into club_members (club, person, state, joined_at, organiser) select id, pg_temp.id_of('ana'), 'joined', now(), true from c),
  i as (insert into club_members (club, person, state, invited_by) select id, pg_temp.id_of('friend_14'), 'invited', pg_temp.id_of('friend_15') from c where name = 'Invited to')
  insert into club_books (club, state, book_key, title, suggested_by) select id, 'suggested', 'k', 'Emma', pg_temp.id_of('friend_15') from c where name = 'Suggested in'$$);
select pg_temp.keep('suggested_lock', pg_temp.lock_of('Suggested in')), pg_temp.keep('invited_lock', pg_temp.lock_of('Invited to')),
  pg_temp.keep('neither_lock', pg_temp.lock_of('Neither'));
select pg_temp.act_as('friend_15');
select lives_ok($$select delete_my_account()$$, 'delete_account_locks: it is deleted');
select isnt(pg_temp.lock_of('Suggested in'), current_setting('test.suggested_lock'), 'delete_account_locks: a club with their suggestion');
select isnt(pg_temp.lock_of('Invited to'), current_setting('test.invited_lock'), 'delete_account_locks: a club they invited someone to');
select is(pg_temp.lock_of('Neither'), current_setting('test.neither_lock'), 'delete_account_locks: no other club');

-- Signed in without a user (no sub) is refused; anon has no execute right.
select set_config('request.jwt.claims', '{"role":"authenticated"}', true);
select throws_ok($$select my_clubs()$$, '28000', null, 'anon_refused: no user');
reset role;
set local role anon;
select throws_ok($$select my_clubs()$$, '42501', null, 'anon_refused: no execute right');
select throws_ok($$select club_page(1)$$, '42501', null, 'anon_refused: the club page');

reset role;
select * from finish();
rollback;
